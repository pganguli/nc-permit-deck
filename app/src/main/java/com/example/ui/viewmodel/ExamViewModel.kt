package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.PermitRepository
import com.example.data.local.ExamAttemptEntity
import com.example.data.local.QuestionEntity
import com.example.domain.ExamGenerator
import com.example.domain.isPassingScore
import com.example.domain.scorePercent
import com.example.model.ExamMode
import kotlin.random.Random
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val DRILL_DURATION_SECONDS = 10 * 60
private const val TIMER_TICK_MS = 500L
private const val NANOS_PER_SECOND = 1_000_000_000L

enum class ExamPhase {
  LOBBY,
  IN_PROGRESS,
  COMPLETED,
}

data class ExamCategoryStat(
  /** Category id within the bank. */
  val category: String,
  val total: Int,
  val correct: Int,
) {
  val pct: Int
    get() = scorePercent(correct, total)
}

data class ExamUiState(
  val phase: ExamPhase = ExamPhase.LOBBY,
  val mode: ExamMode = ExamMode.OFFICIAL_25,
  /** Category id a topic drill is limited to. */
  val categoryFilter: String? = null,
  val timerEnabled: Boolean = true,
  val totalDurationSeconds: Int = 0,
  val remainingSeconds: Int = 0,
  /** The bank's practice pass mark. */
  val passPercent: Int = 80,
  val questions: List<QuestionEntity> = emptyList(),
  val currentIndex: Int = 0,
  /** Question id → chosen option index, in the shuffled order shown to the user. */
  val answers: Map<String, Int> = emptyMap(),
  /** Question ids the user marked to revisit (test-style modes only). */
  val flagged: Set<String> = emptySet(),
  val timeExpired: Boolean = false,
  /** Whether the finished attempt was recorded in history. */
  val attemptSaved: Boolean = false,
  val showMissedOnlyInReview: Boolean = false,
) {
  val currentQuestion: QuestionEntity?
    get() = questions.getOrNull(currentIndex)

  /** Drills reveal the answer immediately; test-style modes wait until submission. */
  val revealsFeedback: Boolean
    get() = !mode.isTestStyle

  val selectedOptionIndex: Int?
    get() = currentQuestion?.let { answers[it.id] }

  /** In drills an answer is final once chosen; in test-style modes it can be changed. */
  val isAnswerLocked: Boolean
    get() = revealsFeedback && selectedOptionIndex != null

  val isCurrentFlagged: Boolean
    get() = currentQuestion?.id in flagged

  val isLastQuestion: Boolean
    get() = currentIndex + 1 >= questions.size

  val correctCount: Int
    get() = questions.count { q -> answers[q.id] == q.correctIndex }

  val answeredCount: Int
    get() = answers.size

  val unansweredCount: Int
    get() = questions.size - answeredCount

  val scorePct: Int
    get() = scorePercent(correctCount, questions.size)

  val passed: Boolean
    get() = isPassingScore(correctCount, questions.size, passPercent)

  /** Per-category results, weakest first. */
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

  val weakestCategory: String?
    get() =
      if (mode == ExamMode.SIGNS_TEST) null
      else categoryBreakdown.firstOrNull { it.correct < it.total }?.category

  val missedQuestions: List<QuestionEntity>
    get() = questions.filter { q -> answers[q.id] != q.correctIndex }
}

class ExamViewModel(
  private val repository: PermitRepository,
  private val nowMillisProvider: () -> Long = System::currentTimeMillis,
  private val nanoTimeProvider: () -> Long = System::nanoTime,
  private val random: Random = Random.Default,
) : ViewModel() {

  private val bank = repository.bank
  private val lobbyState = ExamUiState(passPercent = bank.exam.passPercent)

  private val _uiState = MutableStateFlow(lobbyState)
  val uiState: StateFlow<ExamUiState> = _uiState.asStateFlow()

  private var timerJob: Job? = null
  private var startExamJob: Job? = null
  private val persistQueue = SerialJobQueue(viewModelScope)
  private var examStartNanos: Long = 0L

  val isInProgress: Boolean
    get() = _uiState.value.phase == ExamPhase.IN_PROGRESS

  fun startOfficialExam() {
    startExam(mode = ExamMode.OFFICIAL_25, category = null, timerEnabled = true)
  }

  fun startSignsTest() {
    startExam(mode = ExamMode.SIGNS_TEST, category = null, timerEnabled = false)
  }

  /** [category] is a category id; null drills the learner's weakest topics. */
  fun startWeakTopicDrill(category: String? = null, timerEnabled: Boolean = true) {
    val mode = if (category == null) ExamMode.WEAK_TOPIC_DRILL else ExamMode.CATEGORY_DRILL
    startExam(mode = mode, category = category, timerEnabled = timerEnabled)
  }

  private fun startExam(mode: ExamMode, category: String?, timerEnabled: Boolean) {
    stopActiveJobs()
    startExamJob =
      viewModelScope.launch {
        // Let earlier answers land first so question weighting sees the latest misses.
        persistQueue.awaitIdle()
        val questions =
          if (mode == ExamMode.SIGNS_TEST) {
            ExamGenerator.generateSignsTest(bank, random)
          } else {
            repository.ensureSeeded()
            val allItems = repository.questionsWithProgress.first()
            when (mode) {
              ExamMode.OFFICIAL_25 -> ExamGenerator.generateOfficial25(allItems, bank, random)
              else ->
                ExamGenerator.generateWeakTopicDrill(
                  allItems,
                  targetCategory = category,
                  nowMillis = nowMillisProvider(),
                  random = random,
                )
            }
          }

        if (questions.isEmpty()) {
          _uiState.value = lobbyState
          return@launch
        }

        val duration =
          if (mode == ExamMode.OFFICIAL_25) bank.exam.timeLimitMinutes * 60 else DRILL_DURATION_SECONDS
        examStartNanos = nanoTimeProvider()
        _uiState.value =
          lobbyState.copy(
            phase = ExamPhase.IN_PROGRESS,
            mode = mode,
            categoryFilter = category,
            timerEnabled = timerEnabled,
            totalDurationSeconds = duration,
            remainingSeconds = duration,
            questions = questions,
          )

        if (timerEnabled) startCountdown(duration)
      }
  }

  private fun elapsedSeconds(): Long =
    (nanoTimeProvider() - examStartNanos).coerceAtLeast(0L) / NANOS_PER_SECOND

  private fun startCountdown(durationSec: Int) {
    timerJob?.cancel()
    timerJob =
      viewModelScope.launch {
        while (_uiState.value.phase == ExamPhase.IN_PROGRESS) {
          delay(TIMER_TICK_MS)
          val remaining = (durationSec - elapsedSeconds()).coerceAtLeast(0L).toInt()
          _uiState.update { state ->
            if (state.phase != ExamPhase.IN_PROGRESS) state
            else state.copy(remainingSeconds = remaining)
          }
          if (remaining == 0) {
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
    if (optionIndex !in question.options().indices) return

    _uiState.update { it.copy(answers = it.answers + (question.id to optionIndex)) }

    // Drills give instant feedback, so record the result for spaced repetition right away.
    // Test-style modes record on submission, since answers can still change.
    if (state.revealsFeedback) {
      recordForSpacedRepetition(question, optionIndex == question.correctIndex)
    }
  }

  /** Drills: advance after answering (finishing on the last one). Tests: move freely. */
  fun nextQuestion() {
    val state = _uiState.value
    if (state.phase != ExamPhase.IN_PROGRESS) return
    if (state.revealsFeedback) {
      if (!state.isAnswerLocked) return
      if (state.isLastQuestion) {
        finishExam(expired = false)
        return
      }
    } else if (state.isLastQuestion) {
      return
    }
    _uiState.update { it.copy(currentIndex = it.currentIndex + 1) }
  }

  fun previousQuestion() {
    goToQuestion(_uiState.value.currentIndex - 1)
  }

  fun goToQuestion(index: Int) {
    val state = _uiState.value
    if (state.phase != ExamPhase.IN_PROGRESS || state.revealsFeedback) return
    if (index !in state.questions.indices) return
    _uiState.update { it.copy(currentIndex = index) }
  }

  fun toggleFlag() {
    val state = _uiState.value
    if (state.phase != ExamPhase.IN_PROGRESS || state.revealsFeedback) return
    val id = state.currentQuestion?.id ?: return
    _uiState.update { it.copy(flagged = if (id in it.flagged) it.flagged - id else it.flagged + id) }
  }

  /** Grades the exam now; unanswered questions count as wrong. */
  fun finishEarly() {
    finishExam(expired = false)
  }

  /** Leaves the exam without grading or recording it. */
  fun abandonExam() {
    if (_uiState.value.phase != ExamPhase.IN_PROGRESS) return
    returnToLobby()
  }

  private fun finishExam(expired: Boolean) {
    timerJob?.cancel()
    val state = _uiState.value
    if (state.phase != ExamPhase.IN_PROGRESS) return

    // An attempt with nothing answered says nothing about the learner; don't clutter history.
    val save = state.answeredCount > 0
    _uiState.update {
      it.copy(phase = ExamPhase.COMPLETED, timeExpired = expired, attemptSaved = save)
    }
    if (!save) return

    if (!state.revealsFeedback) {
      state.questions.forEach { q ->
        state.answers[q.id]?.let { recordForSpacedRepetition(q, it == q.correctIndex) }
      }
    }

    val elapsed =
      elapsedSeconds()
        .let { if (state.timerEnabled) it.coerceAtMost(state.totalDurationSeconds.toLong()) else it }
        .toInt()
        .coerceAtLeast(1)
    val attempt =
      ExamAttemptEntity(
        bankId = bank.id,
        mode = state.mode,
        totalQuestions = state.questions.size,
        correctCount = state.correctCount,
        answeredCount = state.answeredCount,
        durationSeconds = elapsed,
        timestamp = nowMillisProvider(),
        weakestCategory = state.weakestCategory,
        categoryFilter = state.categoryFilter,
      )
    persistQueue.enqueue { repository.saveExamAttempt(attempt) }
  }

  private fun recordForSpacedRepetition(question: QuestionEntity, isCorrect: Boolean) {
    if (ExamGenerator.isSyntheticSignQuestion(question.id)) return
    val now = nowMillisProvider()
    persistQueue.enqueue { repository.recordExamAnswerResult(question.id, isCorrect, now) }
  }

  fun toggleMissedFilter() {
    _uiState.update { it.copy(showMissedOnlyInReview = !it.showMissedOnlyInReview) }
  }

  fun returnToLobby() {
    stopActiveJobs()
    _uiState.value = lobbyState
  }

  /** Drops unsaved exam writes and resets to the lobby; used right before wiping all progress. */
  suspend fun cancelPendingPersistAndWait() {
    stopActiveJobs()
    persistQueue.cancelAndJoinAll()
    _uiState.value = lobbyState
  }

  private fun stopActiveJobs() {
    timerJob?.cancel()
    startExamJob?.cancel()
  }
}
