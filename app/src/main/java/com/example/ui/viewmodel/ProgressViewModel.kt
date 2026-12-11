package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.PermitRepository
import com.example.data.local.ExamAttemptEntity
import com.example.domain.MasteryCalculator
import com.example.model.CategoryMastery
import com.example.model.HandbookCategory
import kotlin.math.roundToInt
import com.example.data.export.AnkiPackageExporter
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ProgressUiState(
  val isLoading: Boolean = true,
  /** Weakest topics first. */
  val categoryMasteries: List<CategoryMastery> = emptyList(),
  val examAttempts: List<ExamAttemptEntity> = emptyList(),
  val totalReviewed: Int = 0,
  val totalCards: Int = 0,
  val overallAccuracyPct: Int? = null,
  val weakTopicCount: Int = 0,
  /** The bank's practice pass mark. */
  val passPercent: Int = 80,
  val categoriesById: Map<String, HandbookCategory> = emptyMap(),
)

sealed interface AnkiExportState {
  data object Idle : AnkiExportState
  data object Working : AnkiExportState
  /** The package is ready to hand to the share sheet; call [ProgressViewModel.consumeExport]. */
  data class Ready(val file: File) : AnkiExportState
  data object Failed : AnkiExportState
}

class ProgressViewModel(
  private val repository: PermitRepository,
  private val nowMillisProvider: () -> Long = System::currentTimeMillis,
  /** Directory for generated export files (must be covered by the app's FileProvider). */
  private val exportDir: File? = null,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

  private var resetJob: Job? = null

  private val _exportState = MutableStateFlow<AnkiExportState>(AnkiExportState.Idle)
  val exportState: StateFlow<AnkiExportState> = _exportState.asStateFlow()

  /** Builds an Anki package of every flashcard for import into Anki or AnkiDroid. */
  fun exportToAnki() {
    val dir = exportDir ?: return
    if (_exportState.value == AnkiExportState.Working) return
    _exportState.value = AnkiExportState.Working
    viewModelScope.launch {
      _exportState.value =
        try {
          repository.ensureSeeded()
          val questions = repository.questionsWithProgress.first().map { it.question }
          val file =
            withContext(ioDispatcher) {
              AnkiPackageExporter(repository.bank, nowMillisProvider)
                .export(questions, File(dir, "${repository.bank.name} Permit Deck.apkg"), File(dir, "work"))
            }
          AnkiExportState.Ready(file)
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          AnkiExportState.Failed
        }
    }
  }

  fun consumeExport() {
    _exportState.value = AnkiExportState.Idle
  }

  init {
    viewModelScope.launch { repository.ensureSeeded() }
  }

  val uiState: StateFlow<ProgressUiState> =
    combine(repository.questionsWithProgress, repository.examAttempts) { questions, attempts ->
        if (questions.isEmpty()) {
          return@combine ProgressUiState(isLoading = true, examAttempts = attempts)
        }
        val masteries =
          MasteryCalculator.compute(
              questions,
              repository.bank.categories,
              repository.bank.exam.passPercent,
              nowMillisProvider(),
            )
            .sortedWith(
              compareByDescending<CategoryMastery> { it.needsAttention }
                .thenBy { it.accuracyPct ?: 101 }
                .thenBy { it.masteryPct }
            )
        // Objective accuracy: exam and drill answers only.
        val examCorrect = masteries.sumOf { it.examCorrect }
        val examAnswered = examCorrect + masteries.sumOf { it.examIncorrect }

        ProgressUiState(
          isLoading = false,
          categoryMasteries = masteries,
          examAttempts = attempts,
          totalReviewed = masteries.sumOf { it.reviewedCards },
          totalCards = questions.size,
          overallAccuracyPct =
            if (examAnswered > 0) (examCorrect * 100.0 / examAnswered).roundToInt() else null,
          weakTopicCount = masteries.count { it.needsAttention },
          passPercent = repository.bank.exam.passPercent,
          categoriesById = repository.bank.categoriesById,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ProgressUiState(),
      )

  /**
   * Wipes all card progress and exam history. [beforeClear] lets callers cancel other screens'
   * in-flight writes first, so nothing is resurrected after the wipe.
   */
  fun resetAllProgress(beforeClear: suspend () -> Unit = {}, onCompleted: () -> Unit = {}) {
    if (resetJob?.isActive == true) return
    resetJob =
      viewModelScope.launch {
        beforeClear()
        repository.resetAllProgress()
        onCompleted()
      }
  }
}
