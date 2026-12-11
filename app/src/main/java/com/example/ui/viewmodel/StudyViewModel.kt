package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.PermitRepository
import com.example.data.local.QuestionWithProgress
import com.example.domain.SM2Scheduler
import com.example.model.AnkiRating
import com.example.model.HandbookCategory
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch

data class StudyUiState(
  val isLoading: Boolean = true,
  val selectedCategory: HandbookCategory? = null,
  val queue: List<QuestionWithProgress> = emptyList(),
  val currentIndex: Int = 0,
  val isFlipped: Boolean = false,
  val reviewedInSession: Int = 0,
  val againInSession: Int = 0,
  val dueRemainingInDeck: Int = 0,
  val totalInCategory: Int = 0,
  val isSessionComplete: Boolean = false,
  val includeAheadMode: Boolean = false,
) {
  val currentCard: QuestionWithProgress?
    get() = queue.getOrNull(currentIndex)

  fun intervalPreviews(): Map<AnkiRating, String> {
    val progress = currentCard?.progress
    return AnkiRating.entries.associateWith { rating ->
      SM2Scheduler.previewIntervalLabel(progress, rating)
    }
  }
}

class StudyViewModel(
  private val repository: PermitRepository,
  private val nowMillisProvider: () -> Long = { System.currentTimeMillis() },
) : ViewModel() {

  private val _uiState = MutableStateFlow(StudyUiState())
  val uiState: StateFlow<StudyUiState> = _uiState.asStateFlow()

  private var loadJob: Job? = null
  private var pendingPersistJob: Job? = null
  private val activePersistJobs = mutableSetOf<Job>()

  init {
    loadDeck(category = null, includeAhead = false)
  }

  fun selectCategory(category: HandbookCategory?) {
    loadDeck(category = category, includeAhead = false)
  }

  fun studyAllAhead() {
    loadDeck(category = _uiState.value.selectedCategory, includeAhead = true)
  }

  fun startSessionWithCategory(category: HandbookCategory?) {
    loadDeck(category = category, includeAhead = false)
  }

  fun refreshIfSessionComplete() {
    val state = _uiState.value
    if (!state.isLoading && state.isSessionComplete) {
      loadDeck(category = state.selectedCategory, includeAhead = false)
    }
  }

  suspend fun cancelPendingPersistAndWait() {
    loadJob?.cancel()
    val jobs = synchronized(activePersistJobs) { activePersistJobs.toList() }
    jobs.forEach { it.cancel() }
    jobs.joinAll()
    pendingPersistJob = null
  }

  private fun loadDeck(category: HandbookCategory?, includeAhead: Boolean) {
    loadJob?.cancel()
    loadJob =
      viewModelScope.launch {
        _uiState.update { it.copy(isLoading = true, selectedCategory = category) }
        pendingPersistJob?.join()
        repository.ensureSeeded()
        val all = repository.questionsWithProgress.first()
        val now = nowMillisProvider()
        val filtered =
          if (category == null) all else all.filter { it.question.category == category }

        val dueItems =
          filtered
            .filter {
              val p = it.progress
              p == null || p.dueTimestamp <= now
            }
            .sortedWith(
              compareByDescending<QuestionWithProgress> { it.progress?.lapses ?: 0 }
                .thenBy { it.progress?.dueTimestamp ?: 0L }
            )

        val queue = if (includeAhead) filtered.shuffled() else dueItems

        _uiState.value =
          StudyUiState(
            isLoading = false,
            selectedCategory = category,
            queue = queue,
            currentIndex = 0,
            isFlipped = false,
            reviewedInSession = 0,
            againInSession = 0,
            dueRemainingInDeck = dueItems.size,
            totalInCategory = filtered.size,
            isSessionComplete = queue.isEmpty(),
            includeAheadMode = includeAhead,
          )
      }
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
    val updatedProgress =
      SM2Scheduler.schedule(card.progress, card.question.id, rating, now)
    val updatedCard = card.copy(progress = updatedProgress)

    val wasDue = card.progress == null || card.progress.dueTimestamp <= now
    val mutableQueue = state.queue.toMutableList()
    val nextIndex = state.currentIndex + 1

    // Anki-style: "Again" re-inserts the card a few slots later in this session
    if (rating == AnkiRating.AGAIN) {
      val insertPos = (state.currentIndex + 4).coerceAtMost(mutableQueue.size)
      mutableQueue.add(insertPos, updatedCard)
    }

    val nextDueRemaining =
      when {
        !wasDue && rating == AnkiRating.AGAIN -> state.dueRemainingInDeck + 1
        wasDue && rating != AnkiRating.AGAIN -> (state.dueRemainingInDeck - 1).coerceAtLeast(0)
        else -> state.dueRemainingInDeck
      }

    val isDone = nextIndex >= mutableQueue.size
    _uiState.update {
      it.copy(
        queue = mutableQueue,
        currentIndex = nextIndex,
        isFlipped = false,
        reviewedInSession = it.reviewedInSession + 1,
        againInSession = if (rating == AnkiRating.AGAIN) it.againInSession + 1 else it.againInSession,
        dueRemainingInDeck = nextDueRemaining,
        isSessionComplete = isDone,
      )
    }

    val previousPersist = pendingPersistJob
    val newJob =
      viewModelScope.launch {
        previousPersist?.join()
        repository.recordAnkiReview(card.question.id, rating, now)
      }
    synchronized(activePersistJobs) { activePersistJobs.add(newJob) }
    newJob.invokeOnCompletion { synchronized(activePersistJobs) { activePersistJobs.remove(newJob) } }
    pendingPersistJob = newJob
  }
}
