package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.PermitRepository
import com.example.data.local.ExamAttemptEntity
import com.example.model.CategoryMastery
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
  val isLoading: Boolean = true,
  val totalCards: Int = 0,
  val dueCardsCount: Int = 0,
  val masteredCardsCount: Int = 0,
  val overallReadinessPct: Int = 0,
  val categoryMasteries: List<CategoryMastery> = emptyList(),
  val weakestCategories: List<CategoryMastery> = emptyList(),
  val recentExams: List<ExamAttemptEntity> = emptyList(),
)

class HomeViewModel(
  private val repository: PermitRepository,
  private val nowMillisProvider: () -> Long = { System.currentTimeMillis() },
) : ViewModel() {

  init {
    viewModelScope.launch { repository.ensureSeeded() }
  }

  val uiState: StateFlow<HomeUiState> =
    combine(
        repository.questionsWithProgress,
        repository.examAttempts,
      ) { questions, attempts ->
        if (questions.isEmpty()) {
          return@combine HomeUiState(isLoading = true, recentExams = attempts.take(3))
        }
        val now = nowMillisProvider()
        val masteries = PermitRepository.computeCategoryMasteries(questions, now)
        val total = questions.size
        val due =
          questions.count {
            val p = it.progress
            p == null || p.dueTimestamp <= now
          }
        val mastered = masteries.sumOf { it.masteredCards }
        val readiness =
          if (masteries.isEmpty()) 0
          else (masteries.sumOf { it.masteryPct } / masteries.size)
        val weakest =
          masteries
            .filter { it.needsAttention }
            .sortedBy { it.accuracyPct ?: it.masteryPct }
            .ifEmpty { masteries.sortedBy { it.masteryPct }.take(2) }
            .take(3)

        HomeUiState(
          isLoading = false,
          totalCards = total,
          dueCardsCount = due,
          masteredCardsCount = mastered,
          overallReadinessPct = readiness,
          categoryMasteries = masteries,
          weakestCategories = weakest,
          recentExams = attempts.take(3),
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState(),
      )
}

class PermitViewModelFactory(private val repository: PermitRepository) : ViewModelProvider.Factory {
  @Suppress("UNCHECKED_CAST")
  override fun <T : ViewModel> create(modelClass: Class<T>): T {
    return when {
      modelClass.isAssignableFrom(HomeViewModel::class.java) -> HomeViewModel(repository) as T
      modelClass.isAssignableFrom(StudyViewModel::class.java) -> StudyViewModel(repository) as T
      modelClass.isAssignableFrom(ExamViewModel::class.java) -> ExamViewModel(repository) as T
      modelClass.isAssignableFrom(ProgressViewModel::class.java) ->
        ProgressViewModel(repository) as T
      else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
  }
}
