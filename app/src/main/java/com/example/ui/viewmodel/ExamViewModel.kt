package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.PermitRepository
import com.example.data.local.ExamAttemptEntity
import com.example.data.local.QuestionEntity
import com.example.domain.ExamGenerator
import com.example.model.ExamMode
import com.example.model.HandbookCategory
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch

enum class ExamPhase {
  LOBBY,
  IN_PROGRESS,
  COMPLETED,
}

data class ExamCategoryStat(
  val category: HandbookCategory,
  val total: Int,
  val correct: Int,
) {
  val pct: Int
    get() = if (total == 0) 0 else (correct * 100) / total
}

data class ExamUiState(
  val phase: ExamPhase = ExamPhase.LOBBY,
  val mode: ExamMode = ExamMode.OFFICIAL_25,
  val categoryFilter: HandbookCategory? = null,
  val timerEnabled: Boolean = true,
  val totalDurationSeconds: Int = 1800,
  val remainingSeconds: Int = 1800,
  val questions: List<QuestionEntity> = emptyList(),
  val currentIndex: Int = 0,
  val selectedOptionIndex: Int? = null,
  val isAnswerLocked: Boolean = false,
  val answers: Map<String, Int> = emptyMap(),
  val timeExpired: Boolean = false,
  val showMissedOnlyInReview: Boolean = false,
) {
  val currentQuestion: QuestionEntity?
    get() = questions.getOrNull(currentIndex)

  val correctCount: Int
    get() = questions.count { q -> answers[q.id] == q.correctIndex }

  val answeredCount: Int
    get() = answers.size

  val passed: Boolean
    get() {
      if (questions.isEmpty()) return false
      return (correctCount * 100) >= (questions.size * 80)
    }

  val categoryBreakdown: List<ExamCategoryStat>
    get() =
      questions
        .groupBy { it.category }
        .map { (cat, list) ->
          ExamCategoryStat(
            category = cat,
            total = list.size,
            correct = list.count { answers[it.id] == it.correctIndex },
          )
        }
        .sortedBy { it.pct }

  val missedQuestions: List<QuestionEntity>
    get() = questions.filter { q -> answers[q.id] != q.correctIndex }
}

class ExamViewModel(
  private val repository: PermitRepository,
  private val nowMillisProvider: () -> Long = { System.currentTimeMillis() },
  private val nanoTimeProvider: () -> Long = { System.nanoTime() },
) : ViewModel() {

  private val _uiState = MutableStateFlow(ExamUiState())
  val uiState: StateFlow<ExamUiState> = _uiState.asStateFlow()

  private var timerJob: Job? = null
  private var startExamJob: Job? = null
  private var pendingAnswerPersistJob: Job? = null
  private var pendingAttemptPersistJob: Job? = null
  private val activePersistJobs = mutableSetOf<Job>()
  private var examStartNanos: Long = 0L

  fun startOfficialExam() {
    startExam(mode = ExamMode.OFFICIAL_25, category = null, timerEnabled = true)
  }

  fun startWeakTopicDrill(category: HandbookCategory? = null, timerEnabled: Boolean = true) {
    val mode = if (category == null) ExamMode.WEAK_TOPIC_DRILL else ExamMode.CATEGORY_DRILL
    startExam(mode = mode, category = category, timerEnabled = timerEnabled)
  }

  private fun startExam(
    mode: ExamMode,
    category: HandbookCategory?,
    timerEnabled: Boolean,
  ) {
    timerJob?.cancel()
    startExamJob?.cancel()
    startExamJob =
      viewModelScope.launch {
        pendingAnswerPersistJob?.join()
        pendingAttemptPersistJob?.join()
        repository.ensureSeeded()
        val allItems = repository.questionsWithProgress.first()
        val questions =
          when (mode) {
            ExamMode.OFFICIAL_25 -> ExamGenerator.generateOfficial25(allItems)
            ExamMode.WEAK_TOPIC_DRILL ->
              ExamGenerator.generateWeakTopicDrill(allItems, targetCategory = null, count = 10)
            ExamMode.CATEGORY_DRILL ->
              ExamGenerator.generateWeakTopicDrill(allItems, targetCategory = category, count = 10)
          }

        if (questions.isEmpty()) {
          _uiState.value = ExamUiState()
          return@launch
        }

        val duration = if (mode == ExamMode.OFFICIAL_25) 30 * 60 else 10 * 60
        examStartNanos = nanoTimeProvider()

        _uiState.value =
          ExamUiState(
            phase = ExamPhase.IN_PROGRESS,
            mode = mode,
            categoryFilter = category,
            timerEnabled = timerEnabled,
            totalDurationSeconds = duration,
            remainingSeconds = duration,
            questions = questions,
            currentIndex = 0,
            selectedOptionIndex = null,
            isAnswerLocked = false,
            answers = emptyMap(),
            timeExpired = false,
            showMissedOnlyInReview = false,
          )

        if (timerEnabled) {
          startCountdown()
        }
      }
  }

  private fun startCountdown() {
    timerJob?.cancel()
    timerJob =
      viewModelScope.launch {
        val startNanos = examStartNanos
        val durationSec = _uiState.value.totalDurationSeconds
        while (_uiState.value.phase == ExamPhase.IN_PROGRESS) {
          delay(500L)
          val elapsedSec =
            ((nanoTimeProvider() - startNanos).coerceAtLeast(0L) / 1_000_000_000L)
              .coerceAtMost(durationSec.toLong())
              .toInt()
          val nextRemaining = (durationSec - elapsedSec).coerceAtLeast(0)
          _uiState.update { state ->
            if (state.phase != ExamPhase.IN_PROGRESS) state
            else state.copy(remainingSeconds = nextRemaining)
          }
          if (_uiState.value.phase == ExamPhase.IN_PROGRESS && nextRemaining == 0) {
            finishExam(expired = true)
            break
          }
        }
      }
  }

  fun selectAnswer(optionIndex: Int) {
    val state = _uiState.value
    if (state.phase != ExamPhase.IN_PROGRESS || state.isAnswerLocked) return
    val question = state.currentQuestion ?: return
    if (optionIndex !in 0..3) return

    val isCorrect = optionIndex == question.correctIndex
    val updatedAnswers = state.answers + (question.id to optionIndex)

    _uiState.update {
      it.copy(
        selectedOptionIndex = optionIndex,
        isAnswerLocked = true,
        answers = updatedAnswers,
      )
    }

    val now = nowMillisProvider()
    val previousJob = pendingAnswerPersistJob
    val newJob =
      viewModelScope.launch {
        previousJob?.join()
        repository.recordExamAnswerResult(question.id, isCorrect, now)
      }
    synchronized(activePersistJobs) { activePersistJobs.add(newJob) }
    newJob.invokeOnCompletion { synchronized(activePersistJobs) { activePersistJobs.remove(newJob) } }
    pendingAnswerPersistJob = newJob
  }

  fun nextQuestion() {
    val state = _uiState.value
    if (state.phase != ExamPhase.IN_PROGRESS || !state.isAnswerLocked) return
    if (state.currentIndex + 1 >= state.questions.size) {
      finishExam(expired = false)
    } else {
      _uiState.update {
        it.copy(
          currentIndex = it.currentIndex + 1,
          selectedOptionIndex = null,
          isAnswerLocked = false,
        )
      }
    }
  }

  fun finishEarly() {
    finishExam(expired = false)
  }

  private fun finishExam(expired: Boolean) {
    timerJob?.cancel()
    val state = _uiState.value
    if (state.phase != ExamPhase.IN_PROGRESS) return

    val elapsed =
      if (state.timerEnabled) {
        (state.totalDurationSeconds - state.remainingSeconds).coerceAtLeast(1)
      } else {
        ((nanoTimeProvider() - examStartNanos).coerceAtLeast(0L) / 1_000_000_000L)
          .toInt()
          .coerceAtLeast(1)
      }

    val weakestInRun =
      state.categoryBreakdown.firstOrNull { it.correct < it.total }?.category

    _uiState.update {
      it.copy(
        phase = ExamPhase.COMPLETED,
        timeExpired = expired,
      )
    }

    if (state.answeredCount > 0 || expired) {
      val now = nowMillisProvider()
      val previousAttemptJob = pendingAttemptPersistJob
      val answerJob = pendingAnswerPersistJob
      val newAttemptJob =
        viewModelScope.launch {
          previousAttemptJob?.join()
          answerJob?.join()
          repository.saveExamAttempt(
            ExamAttemptEntity(
              mode = state.mode,
              totalQuestions = state.questions.size,
              correctCount = state.correctCount,
              durationSeconds = elapsed,
              timestamp = now,
              weakestCategory = weakestInRun,
              categoryFilter = state.categoryFilter,
            )
          )
        }
      synchronized(activePersistJobs) { activePersistJobs.add(newAttemptJob) }
      newAttemptJob.invokeOnCompletion {
        synchronized(activePersistJobs) { activePersistJobs.remove(newAttemptJob) }
      }
      pendingAttemptPersistJob = newAttemptJob
    }
  }

  fun toggleMissedFilter() {
    _uiState.update { it.copy(showMissedOnlyInReview = !it.showMissedOnlyInReview) }
  }

  fun returnToLobby() {
    timerJob?.cancel()
    startExamJob?.cancel()
    _uiState.value = ExamUiState()
  }

  suspend fun cancelPendingPersistAndWait() {
    timerJob?.cancel()
    startExamJob?.cancel()
    val jobs = synchronized(activePersistJobs) { activePersistJobs.toList() }
    jobs.forEach { it.cancel() }
    jobs.joinAll()
    pendingAnswerPersistJob = null
    pendingAttemptPersistJob = null
    _uiState.value = ExamUiState()
  }

  override fun onCleared() {
    super.onCleared()
    timerJob?.cancel()
    startExamJob?.cancel()
  }
}
