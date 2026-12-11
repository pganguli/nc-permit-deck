package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.InMemorySettingsStore
import com.example.data.PermitRepository
import com.example.data.SettingsStore
import com.example.data.local.QuestionWithProgress
import com.example.domain.IntervalPreview
import com.example.domain.FsrsScheduler
import com.example.domain.isDue
import com.example.domain.isExamMissedNew
import com.example.domain.isNew
import com.example.domain.isReviewDue
import com.example.domain.NEW_CARDS_PER_DAY
import com.example.domain.newCardsAllowedToday
import com.example.domain.startOfLocalDay
import com.example.model.AnkiRating
import com.example.model.HandbookCategory
import kotlin.random.Random
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** How many cards later an "Again" card reappears within the same session (Anki-style). */
private const val AGAIN_REINSERT_OFFSET = 4

data class StudyUiState(
  val isLoading: Boolean = true,
  /** The bank's topics, for the topic picker. */
  val categories: List<HandbookCategory> = emptyList(),
  val selectedCategory: HandbookCategory? = null,
  val queue: List<QuestionWithProgress> = emptyList(),
  val currentIndex: Int = 0,
  val isFlipped: Boolean = false,
  val reviewedInSession: Int = 0,
  val againInSession: Int = 0,
  /** Cards in the queue still due (reviews + today's new cards). */
  val dueRemainingInDeck: Int = 0,
  /** Never-studied cards held back today by the daily new-card limit. */
  val newCardsHeldBack: Int = 0,
  val isSessionComplete: Boolean = false,
  val includeAheadMode: Boolean = false,
  /** Interval each rating would give the current card, computed when the card is shown. */
  val intervalPreviews: Map<AnkiRating, IntervalPreview> = emptyMap(),
) {
  val currentCard: QuestionWithProgress?
    get() = queue.getOrNull(currentIndex)
}

class StudyViewModel(
  private val repository: PermitRepository,
  private val settings: SettingsStore = InMemorySettingsStore(),
  private val nowMillisProvider: () -> Long = System::currentTimeMillis,
  private val random: Random = Random.Default,
) : ViewModel() {

  private val _uiState = MutableStateFlow(StudyUiState(categories = repository.bank.categories))
  val uiState: StateFlow<StudyUiState> = _uiState.asStateFlow()

  private var loadJob: Job? = null
  private val persistQueue = SerialJobQueue(viewModelScope)

  /** New cards unlocked beyond the daily limit by studying ahead, and the day they apply to. */
  private var extraNewCards = 0
  private var extraNewCardsDay = 0L

  init {
    loadDeck(category = null, includeAhead = false)
  }

  fun selectCategory(category: HandbookCategory?) {
    loadDeck(category = category, includeAhead = false)
  }

  /**
   * Studies ahead: unlocks another day's batch of new cards now, for learners on a tight deadline.
   * They're scheduled normally, so tomorrow's reviews grow accordingly.
   */
  fun learnMoreNewCards() {
    extraNewCards = extraNewCardsToday() + NEW_CARDS_PER_DAY
    extraNewCardsDay = startOfLocalDay(nowMillisProvider())
    loadDeck(category = _uiState.value.selectedCategory, includeAhead = false)
  }

  private fun extraNewCardsToday(): Int =
    if (extraNewCardsDay == startOfLocalDay(nowMillisProvider())) extraNewCards else 0

  fun studyAllAhead() {
    loadDeck(category = _uiState.value.selectedCategory, includeAhead = true)
  }

  /** Re-queries the deck when returning to a finished session, so newly due cards show up. */
  fun refreshIfSessionComplete() {
    val state = _uiState.value
    if (!state.isLoading && state.isSessionComplete) {
      loadDeck(category = state.selectedCategory, includeAhead = false)
    }
  }

  /** Drops unsaved reviews; used right before wiping all progress. */
  suspend fun cancelPendingPersistAndWait() {
    loadJob?.cancel()
    persistQueue.cancelAndJoinAll()
  }

  /** Latest time a card may be scheduled: the day before the learner's test, if one is set. */
  private fun dueCap(): Long? =
    settings.testDateMillis.value?.let { it - FsrsScheduler.MILLIS_PER_DAY }

  private fun previewsFor(card: QuestionWithProgress?, now: Long): Map<AnkiRating, IntervalPreview> =
    if (card == null) emptyMap()
    else AnkiRating.entries.associateWith { FsrsScheduler.preview(card.progress, it, now, dueCap()) }

  private fun loadDeck(category: HandbookCategory?, includeAhead: Boolean) {
    loadJob?.cancel()
    loadJob =
      viewModelScope.launch {
        _uiState.update { it.copy(isLoading = true, selectedCategory = category) }
        // Make sure ratings from the previous session are persisted before re-reading.
        persistQueue.awaitIdle()
        repository.ensureSeeded()
        val all = repository.questionsWithProgress.first()
        val now = nowMillisProvider()
        val filtered = if (category == null) all else all.filter { it.question.category == category.id }

        // Reviews first (most-lapsed, then most overdue), including cards missed in exams.
        val reviews =
          filtered
            .filter { it.progress.isReviewDue(now) || it.progress.isExamMissedNew }
            .sortedWith(
              compareByDescending<QuestionWithProgress> { it.progress?.lapses ?: 0 }
                .thenBy { it.progress?.dueTimestamp ?: 0L }
            )
        val reviewIds = reviews.map { it.question.id }.toSet()
        // The daily limit counts cards introduced across all topics, not just this one.
        val allowance = newCardsAllowedToday(all.map { it.progress }, now, extraNewCardsToday())
        val newCandidates =
          interleaveByCategory(filtered.filter { it.progress.isNew && it.question.id !in reviewIds })
        val newToday = newCandidates.take(allowance)

        val queue =
          if (includeAhead) interleaveByCategory(filtered.shuffled(random)) else reviews + newToday

        _uiState.value =
          StudyUiState(
            isLoading = false,
            categories = repository.bank.categories,
            selectedCategory = category,
            queue = queue,
            dueRemainingInDeck = reviews.size + newToday.size,
            newCardsHeldBack = if (includeAhead) 0 else newCandidates.size - newToday.size,
            isSessionComplete = queue.isEmpty(),
            includeAheadMode = includeAhead,
            intervalPreviews = previewsFor(queue.firstOrNull(), now),
          )
      }
  }

  /** Round-robins across topics so a session mixes subjects instead of doing one at a time. */
  private fun interleaveByCategory(items: List<QuestionWithProgress>): List<QuestionWithProgress> {
    val buckets = items.groupBy { it.question.category }.values.map { ArrayDeque(it) }
    val out = ArrayList<QuestionWithProgress>(items.size)
    while (out.size < items.size) {
      buckets.forEach { bucket -> bucket.removeFirstOrNull()?.let(out::add) }
    }
    return out
  }

  fun flipCard() {
    val state = _uiState.value
    if (state.isLoading || state.isSessionComplete || state.currentCard == null) return
    _uiState.update { it.copy(isFlipped = !it.isFlipped) }
  }

  fun rateCard(rating: AnkiRating) {
    val state = _uiState.value
    if (state.isLoading || !state.isFlipped || state.isSessionComplete) return
    val card = state.currentCard ?: return

    val now = nowMillisProvider()
    val cap = dueCap()
    val isAgain = rating == AnkiRating.AGAIN
    val wasDue = card.progress.isDue(now)

    val queue = state.queue.toMutableList()
    if (isAgain) {
      val updatedCard =
        card.copy(progress = FsrsScheduler.schedule(card.progress, card.question.id, rating, now, cap))
      queue.add((state.currentIndex + AGAIN_REINSERT_OFFSET).coerceAtMost(queue.size), updatedCard)
    }

    val nextDueRemaining =
      when {
        !wasDue && isAgain -> state.dueRemainingInDeck + 1
        wasDue && !isAgain -> (state.dueRemainingInDeck - 1).coerceAtLeast(0)
        else -> state.dueRemainingInDeck
      }
    val nextIndex = state.currentIndex + 1

    _uiState.update {
      it.copy(
        queue = queue,
        currentIndex = nextIndex,
        isFlipped = false,
        reviewedInSession = it.reviewedInSession + 1,
        againInSession = it.againInSession + if (isAgain) 1 else 0,
        dueRemainingInDeck = nextDueRemaining,
        isSessionComplete = nextIndex >= queue.size,
        intervalPreviews = previewsFor(queue.getOrNull(nextIndex), now),
      )
    }

    persistQueue.enqueue { repository.recordAnkiReview(card.question.id, rating, now, cap) }
  }
}
