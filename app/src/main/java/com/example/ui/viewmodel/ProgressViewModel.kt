package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.PermitRepository
import com.example.data.local.ExamAttemptEntity
import com.example.model.CategoryMastery
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

import kotlin.math.roundToInt

data class ProgressUiState(
  val isLoading: Boolean = true,
  val categoryMasteries: List<CategoryMastery> = emptyList(),
  val examAttempts: List<ExamAttemptEntity> = emptyList(),
  val totalReviewed: Int = 0,
  val totalCards: Int = 0,
  val overallAccuracyPct: Int? = null,
  val weakTopicCount: Int = 0,
)

class ProgressViewModel(
  private val repository: PermitRepository,
  private val nowMillisProvider: () -> Long = { System.currentTimeMillis() },
) : ViewModel() {

  private var resetJob: Job? = null

  init {
    viewModelScope.launch { repository.ensureSeeded() }
  }

  val uiState: StateFlow<ProgressUiState> =
    combine(
        repository.questionsWithProgress,
        repository.examAttempts,
      ) { questions, attempts ->
        if (questions.isEmpty()) {
          return@combine ProgressUiState(isLoading = true, examAttempts = attempts)
        }
        val masteries =
          PermitRepository.computeCategoryMasteries(questions, nowMillisProvider())
            .sortedWith(
              compareByDescending<CategoryMastery> { it.needsAttention }
                .thenBy { it.accuracyPct ?: 101 }
                .thenBy { it.masteryPct }
            )
        val totalCorrect = masteries.sumOf { it.totalCorrect }
        val totalIncorrect = masteries.sumOf { it.totalIncorrect }
        val totalAns = totalCorrect + totalIncorrect
        val accuracy =
          if (totalAns > 0) ((totalCorrect * 100.0) / totalAns).roundToInt() else null

        ProgressUiState(
          isLoading = false,
          categoryMasteries = masteries,
          examAttempts = attempts,
          totalReviewed = masteries.sumOf { it.reviewedCards },
          totalCards = questions.size,
          overallAccuracyPct = accuracy,
          weakTopicCount = masteries.count { it.needsAttention },
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ProgressUiState(),
      )

  fun resetAllProgress(
    beforeClear: suspend () -> Unit = {},
    onCompleted: () -> Unit = {},
  ) {
    if (resetJob?.isActive == true) return
    resetJob =
      viewModelScope.launch {
        beforeClear()
        repository.resetAllProgress()
        onCompleted()
      }
  }
}
