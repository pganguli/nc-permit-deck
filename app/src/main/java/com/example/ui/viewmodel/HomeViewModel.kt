package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.InMemorySettingsStore
import com.example.data.PermitRepository
import com.example.data.SettingsStore
import com.example.data.local.ExamAttemptEntity
import com.example.domain.MasteryCalculator
import com.example.domain.FsrsScheduler
import com.example.domain.newCardsAllowedToday
import com.example.domain.scorePercent
import com.example.domain.startOfLocalDay
import com.example.model.CategoryMastery
import com.example.model.ExamMode
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** How many recent practice knowledge tests feed the readiness estimate. */
private const val READINESS_TEST_WINDOW = 3

/** A test counts toward readiness only if at least this share of it was answered. */
private const val READINESS_MIN_ANSWERED_PCT = 80

data class HomeUiState(
  val isLoading: Boolean = true,
  val totalCards: Int = 0,
  /** Studied flashcards due for review now. */
  val reviewsDueCount: Int = 0,
  /** New flashcards available today under the daily limit. */
  val newCardsTodayCount: Int = 0,
  val masteredCardsCount: Int = 0,
  /**
   * Average score of the most recent practice knowledge tests, or null until one is taken. This is
   * the best available predictor of passing; flashcard memory strength is shown separately.
   */
  val readinessPct: Int? = null,
  val readinessTestCount: Int = 0,
  val categoryMasteries: List<CategoryMastery> = emptyList(),
  /** The single weakest topic flagged as needing attention, if any. */
  val topWeakCategory: CategoryMastery? = null,
  /** The bank's practice pass mark. */
  val passPercent: Int = 80,
  val testDateMillis: Long? = null,
  /** Whole days until the test date (0 = today), or null if no date or it has passed. */
  val daysUntilTest: Int? = null,
)

class HomeViewModel(
  private val repository: PermitRepository,
  private val settings: SettingsStore = InMemorySettingsStore(),
  private val nowMillisProvider: () -> Long = System::currentTimeMillis,
) : ViewModel() {

  private val bank = repository.bank

  init {
    viewModelScope.launch { repository.ensureSeeded() }
  }

  val uiState: StateFlow<HomeUiState> =
    combine(repository.questionsWithProgress, repository.examAttempts, settings.testDateMillis) {
        questions,
        attempts,
        testDate ->
        if (questions.isEmpty()) return@combine HomeUiState(isLoading = true)
        val now = nowMillisProvider()
        val masteries =
          MasteryCalculator.compute(questions, bank.categories, bank.exam.passPercent, now)
        val newTotal = masteries.sumOf { it.newCards }
        val recentTests = recentKnowledgeTests(attempts)
        HomeUiState(
          isLoading = false,
          totalCards = questions.size,
          reviewsDueCount = masteries.sumOf { it.dueCards },
          newCardsTodayCount = minOf(newTotal, newCardsAllowedToday(questions.map { it.progress }, now)),
          masteredCardsCount = masteries.sumOf { it.masteredCards },
          readinessPct =
            recentTests.takeIf { it.isNotEmpty() }?.map { scorePercent(it.correctCount, it.totalQuestions) }?.average()?.toInt(),
          readinessTestCount = recentTests.size,
          categoryMasteries = masteries,
          topWeakCategory =
            masteries.filter { it.needsAttention }.minByOrNull { it.accuracyPct ?: it.masteryPct },
          passPercent = bank.exam.passPercent,
          testDateMillis = testDate,
          daysUntilTest = testDate?.let { daysUntil(it, now) },
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState(),
      )

  fun setTestDate(millis: Long?) {
    settings.setTestDate(millis?.let(::startOfLocalDay))
  }

  private fun recentKnowledgeTests(attempts: List<ExamAttemptEntity>): List<ExamAttemptEntity> =
    attempts
      .filter {
        it.mode == ExamMode.OFFICIAL_25 &&
          it.totalQuestions > 0 &&
          it.answeredCount * 100 >= it.totalQuestions * READINESS_MIN_ANSWERED_PCT
      }
      .sortedByDescending { it.timestamp }
      .take(READINESS_TEST_WINDOW)

  private fun daysUntil(testDate: Long, now: Long): Int? {
    val days = ((testDate - startOfLocalDay(now)) / FsrsScheduler.MILLIS_PER_DAY).toInt()
    return days.takeIf { it >= 0 }
  }
}
