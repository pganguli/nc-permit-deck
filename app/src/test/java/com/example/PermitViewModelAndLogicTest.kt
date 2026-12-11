package com.example

import com.example.data.NcHandbookSeedData
import com.example.data.PermitRepository
import com.example.data.local.CardProgressEntity
import com.example.data.local.ExamAttemptEntity
import com.example.data.local.PermitDao
import com.example.data.local.QuestionEntity
import com.example.data.local.QuestionWithProgress
import com.example.model.AnkiRating
import com.example.model.ExamMode
import com.example.model.HandbookCategory
import com.example.ui.viewmodel.ExamPhase
import com.example.ui.viewmodel.ExamUiState
import com.example.ui.viewmodel.ExamViewModel
import com.example.ui.viewmodel.HomeViewModel
import com.example.ui.viewmodel.ProgressViewModel
import com.example.ui.viewmodel.StudyViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class FakePermitDao : PermitDao {
  private val questionsFlow = MutableStateFlow<List<QuestionEntity>>(emptyList())
  private val progressFlow = MutableStateFlow<Map<String, CardProgressEntity>>(emptyMap())
  private val attemptsFlow = MutableStateFlow<List<ExamAttemptEntity>>(emptyList())
  private var nextAttemptId = 1L
  var insertQuestionsCalls = 0
    private set

  override fun getAllQuestionsWithProgress(): Flow<List<QuestionWithProgress>> =
    combine(questionsFlow, progressFlow) { questions, progressMap ->
      questions
        .sortedWith(compareBy<QuestionEntity> { it.category }.thenBy { it.id })
        .map { q -> QuestionWithProgress(q, progressMap[q.id]) }
    }

  override suspend fun getAllQuestionsOnce(): List<QuestionEntity> = questionsFlow.value

  override suspend fun getQuestionCount(): Int = questionsFlow.value.size

  override suspend fun getProgressForQuestion(questionId: String): CardProgressEntity? =
    progressFlow.value[questionId]

  override suspend fun insertQuestions(questions: List<QuestionEntity>) {
    insertQuestionsCalls++
    val byId = questionsFlow.value.associateBy { it.id }.toMutableMap()
    questions.forEach { byId[it.id] = it }
    questionsFlow.value = byId.values.toList()
  }

  var simulatedWriteDelayMs: Long = 0L

  override suspend fun upsertCardProgress(progress: CardProgressEntity) {
    if (simulatedWriteDelayMs > 0L) kotlinx.coroutines.delay(simulatedWriteDelayMs)
    progressFlow.value = progressFlow.value + (progress.questionId to progress)
  }

  override fun getAllExamAttempts(): Flow<List<ExamAttemptEntity>> = attemptsFlow

  override suspend fun insertExamAttempt(attempt: ExamAttemptEntity): Long {
    if (simulatedWriteDelayMs > 0L) kotlinx.coroutines.delay(simulatedWriteDelayMs)
    val assignedId = if (attempt.id == 0L) nextAttemptId++ else attempt.id
    val stored = attempt.copy(id = assignedId)
    attemptsFlow.value = (listOf(stored) + attemptsFlow.value).sortedByDescending { it.timestamp }
    return assignedId
  }

  var clearAllAtomicCalls = 0
    private set

  override suspend fun clearAllCardProgress() {
    progressFlow.value = emptyMap()
  }

  override suspend fun clearAllExamAttempts() {
    attemptsFlow.value = emptyList()
  }

  override suspend fun clearAllProgressAndAttempts() {
    clearAllAtomicCalls++
    clearAllCardProgress()
    clearAllExamAttempts()
  }
}

@OptIn(ExperimentalCoroutinesApi::class)
class PermitViewModelAndLogicTest {

  private val testDispatcher = StandardTestDispatcher()

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun repository_ensureSeededIsIdempotentUnderConcurrencyAndExamMissMarksDue() =
    runTest(testDispatcher) {
      val dao = FakePermitDao()
      val repo = PermitRepository(dao)

      val jobs = List(5) { async { repo.ensureSeeded() } }
      jobs.awaitAll()

      assertEquals(1, dao.insertQuestionsCalls)
      assertEquals(80, dao.getQuestionCount())

      // Answer one question right, then miss it on an exam -> becomes due immediately with lapse
      repo.recordExamAnswerResult("lic_01", isCorrect = true, nowMillis = 1_000L)
      val afterCorrect = dao.getProgressForQuestion("lic_01")!!
      assertEquals(1, afterCorrect.totalCorrect)
      assertEquals(0, afterCorrect.lapses)

      repo.recordExamAnswerResult("lic_01", isCorrect = false, nowMillis = 2_000L)
      val afterMiss = dao.getProgressForQuestion("lic_01")!!
      assertEquals(1, afterMiss.totalIncorrect)
      assertEquals(1, afterMiss.lapses)
      assertEquals(0, afterMiss.repetitions)
      assertEquals(2_000L, afterMiss.dueTimestamp)
    }

  @Test
  fun repository_serializesConcurrentWritesAndAtomicReset() =
    runTest(testDispatcher) {
      val dao = FakePermitDao()
      val repo = PermitRepository(dao)
      repo.ensureSeeded()
      dao.simulatedWriteDelayMs = 15L

      val concurrentWrites =
        List(10) { idx ->
          async {
            if (idx % 2 == 0) {
              repo.recordAnkiReview("lic_01", AnkiRating.GOOD, nowMillis = 1_000L + idx)
            } else {
              repo.recordExamAnswerResult("lic_01", isCorrect = false, nowMillis = 1_000L + idx)
            }
          }
        }
      concurrentWrites.awaitAll()

      val progress = dao.getProgressForQuestion("lic_01")!!
      assertEquals(5, progress.totalCorrect)
      assertEquals(5, progress.totalIncorrect)

      repo.resetAllProgress()
      assertEquals(1, dao.clearAllAtomicCalls)
      assertNull(dao.getProgressForQuestion("lic_01"))
    }

  @Test
  fun studyViewModel_guardsUnflippedRatingReinsertsAgainAndAwaitsPersistBeforeReload() =
    runTest(testDispatcher) {
      val dao = FakePermitDao()
      val repo = PermitRepository(dao)
      var clock = 10_000L
      val vm = StudyViewModel(repo, nowMillisProvider = { clock })
      advanceUntilIdle()

      assertFalse(vm.uiState.value.isLoading)
      assertEquals(80, vm.uiState.value.queue.size)
      assertEquals(80, vm.uiState.value.dueRemainingInDeck)

      // Calling rateCard before flipping must do nothing
      vm.rateCard(AnkiRating.GOOD)
      assertEquals(0, vm.uiState.value.currentIndex)
      assertEquals(0, vm.uiState.value.reviewedInSession)

      // Narrow to SIGNS_MARKINGS (10 cards)
      vm.selectCategory(HandbookCategory.SIGNS_MARKINGS)
      advanceUntilIdle()
      assertEquals(10, vm.uiState.value.queue.size)
      assertEquals(10, vm.uiState.value.dueRemainingInDeck)

      // Card 0: Flip & rate AGAIN -> re-inserted later in session, dueRemainingInDeck stays 10
      val firstCardId = vm.uiState.value.currentCard!!.question.id
      vm.flipCard()
      assertTrue(vm.uiState.value.isFlipped)
      vm.rateCard(AnkiRating.AGAIN)
      assertFalse(vm.uiState.value.isFlipped)
      assertEquals(1, vm.uiState.value.currentIndex)
      assertEquals(1, vm.uiState.value.reviewedInSession)
      assertEquals(1, vm.uiState.value.againInSession)
      assertEquals(10, vm.uiState.value.dueRemainingInDeck)
      assertEquals(11, vm.uiState.value.queue.size)
      assertEquals(firstCardId, vm.uiState.value.queue[4].question.id)

      // Card 1: Flip & rate GOOD, then IMMEDIATELY reload SIGNS_MARKINGS without advanceUntilIdle()
      // Tests that loadDeck waits on pendingPersistJob before querying repository
      val secondCardId = vm.uiState.value.currentCard!!.question.id
      vm.flipCard()
      vm.rateCard(AnkiRating.GOOD)
      assertEquals(9, vm.uiState.value.dueRemainingInDeck)
      vm.selectCategory(HandbookCategory.SIGNS_MARKINGS)
      advanceUntilIdle()

      // secondCardId was scheduled +1 day, so only 9 due cards remain in SIGNS_MARKINGS
      assertEquals(9, vm.uiState.value.queue.size)
      assertTrue(vm.uiState.value.queue.none { it.question.id == secondCardId })

      // Rate remaining 9 cards EASY -> session completes
      repeat(9) {
        vm.flipCard()
        vm.rateCard(AnkiRating.EASY)
      }
      advanceUntilIdle()
      assertTrue(vm.uiState.value.isSessionComplete)
      assertEquals(0, vm.uiState.value.dueRemainingInDeck)

      // Miss a SIGNS_MARKINGS question in exam -> refreshIfSessionComplete surfaces it again!
      clock += 1_000L
      repo.recordExamAnswerResult(secondCardId, isCorrect = false, nowMillis = clock)
      vm.refreshIfSessionComplete()
      advanceUntilIdle()
      assertFalse(vm.uiState.value.isSessionComplete)
      assertEquals(listOf(secondCardId), vm.uiState.value.queue.map { it.question.id })

      // Study all ahead works even if all cards are caught up
      vm.flipCard()
      vm.rateCard(AnkiRating.GOOD)
      advanceUntilIdle()
      assertTrue(vm.uiState.value.isSessionComplete)

      vm.studyAllAhead()
      advanceUntilIdle()
      assertFalse(vm.uiState.value.isSessionComplete)
      assertTrue(vm.uiState.value.includeAheadMode)
      assertEquals(10, vm.uiState.value.queue.size)
      assertEquals(0, vm.uiState.value.dueRemainingInDeck)

      // Rating a non-due card AGAIN in Study Ahead makes it newly due (+1 dueRemainingInDeck)
      val aheadRetriedId = vm.uiState.value.currentCard!!.question.id
      vm.flipCard()
      vm.rateCard(AnkiRating.AGAIN)
      assertEquals(1, vm.uiState.value.dueRemainingInDeck)

      // Next 3 cards (indices 1, 2, 3) are not due -> dueRemainingInDeck stays 1
      repeat(3) {
        vm.flipCard()
        vm.rateCard(AnkiRating.GOOD)
      }
      assertEquals(1, vm.uiState.value.dueRemainingInDeck)

      // Index 4 is the re-inserted card (now due); rating it GOOD brings dueRemainingInDeck to 0
      assertEquals(aheadRetriedId, vm.uiState.value.currentCard!!.question.id)
      vm.flipCard()
      vm.rateCard(AnkiRating.GOOD)
      assertEquals(0, vm.uiState.value.dueRemainingInDeck)

      // Remaining 6 cards finish the ahead session cleanly
      repeat(6) {
        vm.flipCard()
        vm.rateCard(AnkiRating.GOOD)
      }
      advanceUntilIdle()
      assertEquals(0, vm.uiState.value.dueRemainingInDeck)
      assertTrue(vm.uiState.value.isSessionComplete)
    }

  @Test
  fun examViewModel_handlesScoringTimerExpirationZeroAnswerCancelAndPassBoundary() =
    runTest(testDispatcher) {
      val dao = FakePermitDao()
      val repo = PermitRepository(dao)
      var nowMillis = 50_000L
      var nowNanos = 0L
      val vm =
        ExamViewModel(
          repository = repo,
          nowMillisProvider = { nowMillis },
          nanoTimeProvider = { nowNanos },
        )

      // Pass boundary check on ExamUiState (cross-multiplication)
      val sampleQs = NcHandbookSeedData.allQuestions.take(3)
      // 2/3 = 66.6% -> fail; 20/25 = 80% -> pass
      assertFalse(
        ExamUiState(
            questions = sampleQs,
            answers = mapOf(
              sampleQs[0].id to sampleQs[0].correctIndex,
              sampleQs[1].id to sampleQs[1].correctIndex,
            ),
          )
          .passed
      )

      // Start timed official exam, finish immediately with 0 answers -> no empty 0% history saved
      vm.startOfficialExam()
      advanceTimeBy(1L)
      assertEquals(ExamPhase.IN_PROGRESS, vm.uiState.value.phase)
      assertEquals(25, vm.uiState.value.questions.size)
      vm.finishEarly()
      advanceUntilIdle()
      assertEquals(ExamPhase.COMPLETED, vm.uiState.value.phase)
      assertEquals(0, repo.examAttempts.first().size)

      // Start category drill with timer enabled and complete all 10 questions (8 right, 2 wrong = Pass)
      vm.startWeakTopicDrill(category = HandbookCategory.ALCOHOL_DWI, timerEnabled = true)
      advanceTimeBy(1L)
      assertEquals(ExamMode.CATEGORY_DRILL, vm.uiState.value.mode)
      assertEquals(10, vm.uiState.value.questions.size)

      for (i in 0 until 10) {
        val q = vm.uiState.value.currentQuestion!!
        // Calling nextQuestion before selecting an answer (or double-tapping) must not advance
        vm.nextQuestion()
        assertEquals(i, vm.uiState.value.currentIndex)

        // Invalid option index ignored
        vm.selectAnswer(99)
        assertFalse(vm.uiState.value.isAnswerLocked)

        val chosen = if (i < 8) q.correctIndex else (q.correctIndex + 1) % 4
        vm.selectAnswer(chosen)
        assertTrue(vm.uiState.value.isAnswerLocked)
        // Second click while locked ignored
        vm.selectAnswer((chosen + 1) % 4)
        assertEquals(chosen, vm.uiState.value.selectedOptionIndex)

        nowNanos += 5_000_000_000L // +5 seconds per question
        vm.nextQuestion()
        if (i < 9) {
          // Immediate second nextQuestion() before selecting next answer must be ignored
          vm.nextQuestion()
          assertEquals(i + 1, vm.uiState.value.currentIndex)
          assertFalse(vm.uiState.value.isAnswerLocked)
        }
      }
      advanceUntilIdle()

      val completed = vm.uiState.value
      assertEquals(ExamPhase.COMPLETED, completed.phase)
      assertFalse(completed.timeExpired)
      assertEquals(8, completed.correctCount)
      assertTrue(completed.passed)
      assertEquals(2, completed.missedQuestions.size)

      vm.toggleMissedFilter()
      assertTrue(vm.uiState.value.showMissedOnlyInReview)

      val attempts = repo.examAttempts.first()
      assertEquals(1, attempts.size)
      assertEquals(8, attempts.first().correctCount)
      assertEquals(HandbookCategory.ALCOHOL_DWI, attempts.first().weakestCategory)

      // Start another drill and let the 10-minute (600s) timer expire automatically
      nowNanos = 0L
      vm.startWeakTopicDrill(category = HandbookCategory.RULES_SPEED, timerEnabled = true)
      advanceTimeBy(1L)
      assertEquals(ExamPhase.IN_PROGRESS, vm.uiState.value.phase)

      nowNanos = 600_000_000_000L
      advanceTimeBy(600L)
      advanceUntilIdle()

      assertEquals(ExamPhase.COMPLETED, vm.uiState.value.phase)
      assertTrue(vm.uiState.value.timeExpired)
      assertEquals(0, vm.uiState.value.remainingSeconds)
      assertEquals(2, repo.examAttempts.first().size)

      vm.returnToLobby()
      assertEquals(ExamPhase.LOBBY, vm.uiState.value.phase)
    }

  @Test
  fun homeAndProgressViewModels_reflectReviewsExamsAndFullReset() =
    runTest(testDispatcher) {
      val dao = FakePermitDao()
      val repo = PermitRepository(dao)
      val clock = 100_000L

      val homeVm = HomeViewModel(repo, nowMillisProvider = { clock })
      val progressVm = ProgressViewModel(repo, nowMillisProvider = { clock })

      // Before seeding completes, both VMs must report isLoading = true rather than flashing 0/0
      assertTrue(homeVm.uiState.value.isLoading)
      assertTrue(progressVm.uiState.value.isLoading)

      val homeCollect = launch { homeVm.uiState.collect {} }
      val progressCollect = launch { progressVm.uiState.collect {} }
      advanceUntilIdle()

      assertFalse(homeVm.uiState.value.isLoading)
      assertFalse(progressVm.uiState.value.isLoading)
      assertEquals(80, homeVm.uiState.value.totalCards)
      assertEquals(80, homeVm.uiState.value.dueCardsCount)
      assertNull(progressVm.uiState.value.overallAccuracyPct)

      // Record misses in POINTS_PRIVILEGES & pass 1 mock exam
      repo.recordAnkiReview("pts_01", AnkiRating.AGAIN, clock)
      repo.recordAnkiReview("pts_02", AnkiRating.AGAIN, clock)
      repo.saveExamAttempt(
        ExamAttemptEntity(
          mode = ExamMode.OFFICIAL_25,
          totalQuestions = 25,
          correctCount = 21,
          durationSeconds = 600,
          timestamp = clock,
          weakestCategory = HandbookCategory.POINTS_PRIVILEGES,
        )
      )
      advanceUntilIdle()

      assertEquals(1, homeVm.uiState.value.recentExams.size)
      assertEquals(1, progressVm.uiState.value.weakTopicCount)
      assertEquals(2, progressVm.uiState.value.totalReviewed)
      assertEquals(0, progressVm.uiState.value.overallAccuracyPct)
      assertNotNull(progressVm.uiState.value.categoryMasteries.firstOrNull { it.needsAttention })

      var resetDone = false
      progressVm.resetAllProgress { resetDone = true }
      advanceUntilIdle()

      assertTrue(resetDone)
      assertEquals(0, progressVm.uiState.value.totalReviewed)
      assertEquals(0, progressVm.uiState.value.weakTopicCount)
      assertEquals(0, progressVm.uiState.value.examAttempts.size)
      assertEquals(80, homeVm.uiState.value.dueCardsCount)
      assertEquals(0, homeVm.uiState.value.overallReadinessPct)

      homeCollect.cancel()
      progressCollect.cancel()
    }

  @Test
  fun resetAllProgress_cancelsInFlightStudyAndExamWritesWithoutResurrection() =
    runTest(testDispatcher) {
      val dao = FakePermitDao()
      val repo = PermitRepository(dao)
      val studyVm = StudyViewModel(repo, nowMillisProvider = { 50_000L })
      val examVm = ExamViewModel(repo, nowMillisProvider = { 50_000L })
      val progressVm = ProgressViewModel(repo, nowMillisProvider = { 50_000L })
      val progressCollect = launch { progressVm.uiState.collect {} }
      advanceUntilIdle()

      // Enable slow DAO writes and queue multiple in-flight Study ratings + Exam finish simultaneously
      dao.simulatedWriteDelayMs = 200L
      studyVm.flipCard()
      studyVm.rateCard(AnkiRating.AGAIN)
      studyVm.flipCard()
      studyVm.rateCard(AnkiRating.GOOD)

      examVm.startWeakTopicDrill(category = HandbookCategory.LICENSING_GDL, timerEnabled = false)
      advanceTimeBy(1L)
      val q = examVm.uiState.value.currentQuestion!!
      examVm.selectAnswer(q.correctIndex)
      examVm.finishEarly()

      // Before those 200ms writes complete, fire Reset All Progress using the NavGraph beforeClear hook
      var resetDone = false
      progressVm.resetAllProgress(
        beforeClear = {
          studyVm.cancelPendingPersistAndWait()
          examVm.cancelPendingPersistAndWait()
        },
        onCompleted = {
          studyVm.selectCategory(null)
          resetDone = true
        },
      )
      advanceUntilIdle()

      assertTrue(resetDone)
      assertEquals(0, progressVm.uiState.value.totalReviewed)
      assertEquals(0, progressVm.uiState.value.examAttempts.size)
      assertEquals(ExamPhase.LOBBY, examVm.uiState.value.phase)
      assertEquals(80, studyVm.uiState.value.queue.size)
      assertFalse(studyVm.uiState.value.isSessionComplete)

      progressCollect.cancel()
    }

  @Test
  fun examViewModel_untimedDrillRecordsActualElapsedSecondsFromNanoClock() =
    runTest(testDispatcher) {
      val dao = FakePermitDao()
      val repo = PermitRepository(dao)
      var nowNanos = 10_000_000_000L
      val vm =
        ExamViewModel(
          repository = repo,
          nowMillisProvider = { 90_000L },
          nanoTimeProvider = { nowNanos },
        )

      vm.startWeakTopicDrill(category = HandbookCategory.EMERGENCIES_WEATHER, timerEnabled = false)
      advanceTimeBy(1L)
      assertEquals(ExamPhase.IN_PROGRESS, vm.uiState.value.phase)
      assertFalse(vm.uiState.value.timerEnabled)

      nowNanos += 42_000_000_000L
      val q = vm.uiState.value.currentQuestion!!
      vm.selectAnswer(q.correctIndex)
      vm.finishEarly()
      advanceUntilIdle()

      val attempts = repo.examAttempts.first()
      assertEquals(1, attempts.size)
      assertEquals(42, attempts.first().durationSeconds)
    }
}
