package com.example

import com.example.data.InMemorySettingsStore
import com.example.data.PermitRepository
import com.example.data.local.CardProgressEntity
import com.example.data.local.ExamAttemptEntity
import com.example.data.local.PermitDao
import com.example.data.local.QuestionEntity
import com.example.data.local.QuestionWithProgress
import com.example.domain.NEW_CARDS_PER_DAY
import com.example.domain.FsrsScheduler
import com.example.model.AnkiRating
import com.example.model.ExamMode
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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.random.Random
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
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

  override fun getQuestionsWithProgress(bankId: String): Flow<List<QuestionWithProgress>> =
    combine(questionsFlow, progressFlow) { questions, progressMap ->
      questions
        .filter { it.bankId == bankId }
        .sortedWith(compareBy<QuestionEntity> { it.category }.thenBy { it.id })
        .map { q -> QuestionWithProgress(q, progressMap[q.id]) }
    }

  override suspend fun getProgressForQuestion(questionId: String): CardProgressEntity? =
    progressFlow.value[questionId]

  override suspend fun deleteQuestionsInBank(bankId: String) {
    questionsFlow.value = questionsFlow.value.filter { it.bankId != bankId }
  }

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

  override fun getExamAttempts(bankId: String): Flow<List<ExamAttemptEntity>> =
    attemptsFlow.map { list -> list.filter { it.bankId == bankId } }

  override suspend fun insertExamAttempt(attempt: ExamAttemptEntity): Long {
    if (simulatedWriteDelayMs > 0L) kotlinx.coroutines.delay(simulatedWriteDelayMs)
    val assignedId = if (attempt.id == 0L) nextAttemptId++ else attempt.id
    val stored = attempt.copy(id = assignedId)
    attemptsFlow.value = (listOf(stored) + attemptsFlow.value).sortedByDescending { it.timestamp }
    return assignedId
  }

  var clearAllAtomicCalls = 0
    private set

  override suspend fun clearCardProgress(idPrefix: String) {
    progressFlow.value = progressFlow.value.filterKeys { !it.startsWith(idPrefix) }
  }

  override suspend fun clearExamAttempts(bankId: String) {
    attemptsFlow.value = attemptsFlow.value.filter { it.bankId != bankId }
  }

  override suspend fun clearProgressAndAttempts(bankId: String, idPrefix: String) {
    clearAllAtomicCalls++
    clearCardProgress(idPrefix)
    clearExamAttempts(bankId)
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

  private val bankSize = NC_QUESTIONS.size
  private val signsCount =
    NC_QUESTIONS.count { it.category == "signs_markings" }

  @Test
  fun repository_ensureSeededIsIdempotentUnderConcurrencyAndExamMissMarksDue() =
    runTest(testDispatcher) {
      val dao = FakePermitDao()
      val repo = PermitRepository(dao, NC)

      List(5) { async { repo.ensureSeeded() } }.awaitAll()

      assertEquals(1, dao.insertQuestionsCalls)
      assertEquals(bankSize, repo.questionsWithProgress.first().size)

      repo.recordExamAnswerResult("us-nc/lic_01", isCorrect = true, nowMillis = 1_000L)
      val afterCorrect = dao.getProgressForQuestion("us-nc/lic_01")!!
      assertEquals(1, afterCorrect.examCorrect)
      assertEquals(0, afterCorrect.lapses)

      repo.recordExamAnswerResult("us-nc/lic_01", isCorrect = false, nowMillis = 2_000L)
      val afterMiss = dao.getProgressForQuestion("us-nc/lic_01")!!
      assertEquals(1, afterMiss.examIncorrect)
      assertEquals(1, afterMiss.lapses)
      assertEquals(0, afterMiss.repetitions)
      assertEquals(2_000L, afterMiss.dueTimestamp)
      assertEquals("Exam answers don't count as studying the flashcard", 0L, afterMiss.firstReviewedAt)

      // Flashcard self-ratings never touch exam accuracy.
      repo.recordAnkiReview("us-nc/lic_02", AnkiRating.GOOD, nowMillis = 3_000L)
      val rated = dao.getProgressForQuestion("us-nc/lic_02")!!
      assertEquals(0, rated.examCorrect + rated.examIncorrect)
      assertEquals(3_000L, rated.firstReviewedAt)
    }

  @Test
  fun repository_serializesConcurrentWritesAndAtomicReset() =
    runTest(testDispatcher) {
      val dao = FakePermitDao()
      val repo = PermitRepository(dao, NC)
      repo.ensureSeeded()
      dao.simulatedWriteDelayMs = 15L

      List(10) { idx ->
          async {
            if (idx % 2 == 0) repo.recordAnkiReview("us-nc/lic_01", AnkiRating.GOOD, nowMillis = 1_000L + idx)
            else repo.recordExamAnswerResult("us-nc/lic_01", isCorrect = false, nowMillis = 1_000L + idx)
          }
        }
        .awaitAll()

      val progress = dao.getProgressForQuestion("us-nc/lic_01")!!
      assertEquals(5, progress.totalCorrect)
      assertEquals(5, progress.totalIncorrect)

      repo.resetAllProgress()
      assertEquals(1, dao.clearAllAtomicCalls)
      assertNull(dao.getProgressForQuestion("us-nc/lic_01"))
    }

  @Test
  fun studyViewModel_studyAheadUnlocksAnotherBatchOfNewCards() =
    runTest(testDispatcher) {
      val repo = PermitRepository(FakePermitDao(), NC)
      val clock = 10 * FsrsScheduler.MILLIS_PER_DAY
      val vm = StudyViewModel(repo, nowMillisProvider = { clock }, random = Random(3))
      advanceUntilIdle()

      val firstBatch = vm.uiState.value.queue.map { it.question.id }
      repeat(firstBatch.size) {
        vm.flipCard()
        vm.rateCard(AnkiRating.GOOD)
      }
      advanceUntilIdle()
      assertTrue(vm.uiState.value.isSessionComplete)
      vm.refreshIfSessionComplete()
      advanceUntilIdle()
      assertTrue("Daily limit reached", vm.uiState.value.queue.isEmpty())
      assertEquals(bankSize - NEW_CARDS_PER_DAY, vm.uiState.value.newCardsHeldBack)

      vm.learnMoreNewCards()
      advanceUntilIdle()
      val secondBatch = vm.uiState.value.queue.map { it.question.id }
      assertEquals(NEW_CARDS_PER_DAY, secondBatch.size)
      assertTrue("Only never-studied cards", secondBatch.none { it in firstBatch })
      assertEquals(bankSize - 2 * NEW_CARDS_PER_DAY, vm.uiState.value.newCardsHeldBack)
    }

  @Test
  fun studyViewModel_limitsNewCardsInterleavesTopicsAndReinsertsAgain() =
    runTest(testDispatcher) {
      val dao = FakePermitDao()
      val repo = PermitRepository(dao, NC)
      var clock = 10 * FsrsScheduler.MILLIS_PER_DAY
      val vm = StudyViewModel(repo, nowMillisProvider = { clock }, random = Random(1))
      advanceUntilIdle()

      // Day one: only the daily allowance of new cards, mixed across topics.
      val state = vm.uiState.value
      assertFalse(state.isLoading)
      assertEquals(NEW_CARDS_PER_DAY, state.queue.size)
      assertEquals(bankSize - NEW_CARDS_PER_DAY, state.newCardsHeldBack)
      assertEquals(
        NC.categories.size,
        state.queue.take(NC.categories.size).map { it.question.category }.toSet().size,
      )

      // Rating before flipping does nothing.
      vm.rateCard(AnkiRating.GOOD)
      assertEquals(0, vm.uiState.value.reviewedInSession)

      vm.selectCategory(NC.category("signs_markings"))
      advanceUntilIdle()
      // A topic larger than the daily allowance is capped by it.
      assertEquals(minOf(signsCount, NEW_CARDS_PER_DAY), vm.uiState.value.queue.size)

      // AGAIN re-inserts the card 4 slots later.
      val firstCardId = vm.uiState.value.currentCard!!.question.id
      vm.flipCard()
      vm.rateCard(AnkiRating.AGAIN)
      assertEquals(1, vm.uiState.value.currentIndex)
      assertEquals(1, vm.uiState.value.againInSession)
      assertEquals(minOf(signsCount, NEW_CARDS_PER_DAY) + 1, vm.uiState.value.queue.size)
      assertEquals(firstCardId, vm.uiState.value.queue[4].question.id)

      // GOOD, then reload immediately: reload must wait for the write to land.
      val secondCardId = vm.uiState.value.currentCard!!.question.id
      vm.flipCard()
      vm.rateCard(AnkiRating.GOOD)
      vm.selectCategory(NC.category("signs_markings"))
      advanceUntilIdle()
      val reloaded = vm.uiState.value.queue.map { it.question.id }
      assertEquals(firstCardId, reloaded.first()) // lapsed review comes first
      assertTrue(secondCardId !in reloaded) // scheduled a day out
      // 1 lapsed review + whatever new-card allowance remains after the 2 cards just studied.
      assertEquals(1 + minOf(signsCount - 2, NEW_CARDS_PER_DAY - 2), reloaded.size)

      repeat(reloaded.size) {
        vm.flipCard()
        vm.rateCard(AnkiRating.EASY)
      }
      advanceUntilIdle()
      assertTrue(vm.uiState.value.isSessionComplete)

      // Missing it in an exam makes it due again; returning to Study surfaces it.
      clock += 1_000L
      repo.recordExamAnswerResult(secondCardId, isCorrect = false, nowMillis = clock)
      vm.refreshIfSessionComplete()
      advanceUntilIdle()
      assertEquals(listOf(secondCardId), vm.uiState.value.queue.map { it.question.id })

      vm.flipCard()
      vm.rateCard(AnkiRating.GOOD)
      advanceUntilIdle()
      assertTrue(vm.uiState.value.isSessionComplete)

      vm.studyAllAhead()
      advanceUntilIdle()
      assertTrue(vm.uiState.value.includeAheadMode)
      assertEquals(signsCount, vm.uiState.value.queue.size)
    }

  @Test
  fun studyViewModel_holdsBackNewCardsOnceTheDailyLimitIsUsed() =
    runTest(testDispatcher) {
      val repo = PermitRepository(FakePermitDao(), NC)
      val clock = 10 * FsrsScheduler.MILLIS_PER_DAY + 3_600_000L
      val vm = StudyViewModel(repo, nowMillisProvider = { clock })
      advanceUntilIdle()

      repeat(NEW_CARDS_PER_DAY) {
        vm.flipCard()
        vm.rateCard(AnkiRating.GOOD)
      }
      advanceUntilIdle()
      assertTrue(vm.uiState.value.isSessionComplete)

      vm.selectCategory(null)
      advanceUntilIdle()
      assertTrue("No new cards should be offered after the limit", vm.uiState.value.isSessionComplete)
      assertEquals(bankSize - NEW_CARDS_PER_DAY, vm.uiState.value.newCardsHeldBack)
    }

  @Test
  fun studyViewModel_testDateCapsScheduledReviews() =
    runTest(testDispatcher) {
      val repo = PermitRepository(FakePermitDao(), NC)
      val day = FsrsScheduler.MILLIS_PER_DAY
      val now = 50 * day
      val settings = InMemorySettingsStore(initialTestDate = now + 2 * day)
      val vm = StudyViewModel(repo, settings, nowMillisProvider = { now })
      advanceUntilIdle()

      val cardId = vm.uiState.value.currentCard!!.question.id
      vm.flipCard()
      vm.rateCard(AnkiRating.EASY) // normally 4 days out
      advanceUntilIdle()

      val due = repo.questionsWithProgress.first().first { it.question.id == cardId }.progress!!.dueTimestamp
      assertEquals("Due the day before the test", now + day, due)
    }

  @Test
  fun examViewModel_drillScoringTimerExpiryAndAbandon() =
    runTest(testDispatcher) {
      val repo = PermitRepository(FakePermitDao(), NC)
      var nowNanos = 0L
      val vm =
        ExamViewModel(repo, nowMillisProvider = { 50_000L }, nanoTimeProvider = { nowNanos }, random = Random(3))

      val sampleQs = NC_QUESTIONS.take(3)
      assertFalse(
        ExamUiState(
            questions = sampleQs,
            answers = mapOf(sampleQs[0].id to sampleQs[0].correctIndex, sampleQs[1].id to sampleQs[1].correctIndex),
          )
          .passed
      )

      // Submitting a knowledge test with nothing answered records nothing.
      vm.startOfficialExam()
      advanceTimeBy(1L)
      assertEquals(25, vm.uiState.value.questions.size)
      vm.finishEarly()
      advanceUntilIdle()
      assertEquals(ExamPhase.COMPLETED, vm.uiState.value.phase)
      assertFalse(vm.uiState.value.attemptSaved)
      assertEquals(0, repo.examAttempts.first().size)

      // Category drill: instant feedback, locked answers, 8/10 = pass.
      vm.startWeakTopicDrill(category = "alcohol_dwi", timerEnabled = true)
      advanceTimeBy(1L)
      assertEquals(ExamMode.CATEGORY_DRILL, vm.uiState.value.mode)
      assertTrue(vm.uiState.value.revealsFeedback)
      for (i in 0 until 10) {
        val q = vm.uiState.value.currentQuestion!!
        vm.nextQuestion() // can't advance before answering
        assertEquals(i, vm.uiState.value.currentIndex)
        vm.selectAnswer(99)
        assertFalse(vm.uiState.value.isAnswerLocked)
        val chosen = if (i < 8) q.correctIndex else (q.correctIndex + 1) % 4
        vm.selectAnswer(chosen)
        assertTrue(vm.uiState.value.isAnswerLocked)
        vm.selectAnswer((chosen + 1) % 4) // locked
        assertEquals(chosen, vm.uiState.value.selectedOptionIndex)
        nowNanos += 5_000_000_000L
        vm.nextQuestion()
      }
      advanceUntilIdle()
      val completed = vm.uiState.value
      assertEquals(ExamPhase.COMPLETED, completed.phase)
      assertEquals(8, completed.correctCount)
      assertTrue(completed.passed)
      assertTrue(completed.attemptSaved)
      assertEquals("alcohol_dwi", repo.examAttempts.first().single().weakestCategory)

      // Timer runs out with nothing answered: marked expired, but not saved.
      nowNanos = 0L
      vm.startWeakTopicDrill(category = "rules_speed", timerEnabled = true)
      advanceTimeBy(1L)
      nowNanos = 600_000_000_000L
      advanceTimeBy(600L)
      advanceUntilIdle()
      assertTrue(vm.uiState.value.timeExpired)
      assertEquals(0, vm.uiState.value.remainingSeconds)
      assertEquals(1, repo.examAttempts.first().size)

      // Abandoning a drill after answering discards the attempt.
      vm.startWeakTopicDrill(category = "vehicle_dmv", timerEnabled = false)
      advanceTimeBy(1L)
      vm.selectAnswer(0)
      vm.abandonExam()
      advanceUntilIdle()
      assertEquals(ExamPhase.LOBBY, vm.uiState.value.phase)
      assertEquals(1, repo.examAttempts.first().size)
    }

  @Test
  fun examViewModel_knowledgeTestIsTestStyle() =
    runTest(testDispatcher) {
      val dao = FakePermitDao()
      val repo = PermitRepository(dao, NC)
      val vm = ExamViewModel(repo, nowMillisProvider = { 70_000L }, random = Random(5))
      vm.startOfficialExam()
      advanceTimeBy(1L)
      val state = vm.uiState.value
      assertFalse(state.revealsFeedback)

      // Answers can be changed and are not locked or revealed.
      val q0 = state.currentQuestion!!
      vm.selectAnswer((q0.correctIndex + 1) % 4)
      assertFalse(vm.uiState.value.isAnswerLocked)
      vm.selectAnswer(q0.correctIndex)
      assertEquals(q0.correctIndex, vm.uiState.value.selectedOptionIndex)

      // Free navigation without answering, flagging, and jumping back.
      vm.nextQuestion()
      vm.nextQuestion()
      assertEquals(2, vm.uiState.value.currentIndex)
      vm.toggleFlag()
      assertTrue(vm.uiState.value.isCurrentFlagged)
      vm.previousQuestion()
      assertEquals(1, vm.uiState.value.currentIndex)
      vm.goToQuestion(24)
      vm.nextQuestion() // already last: stays put, doesn't submit
      assertEquals(ExamPhase.IN_PROGRESS, vm.uiState.value.phase)
      assertEquals(24, vm.uiState.value.currentIndex)

      // Nothing is written for spaced repetition until submission. (runCurrent, not
      // advanceUntilIdle: the running countdown would keep virtual time advancing forever.)
      runCurrent()
      assertNull(dao.getProgressForQuestion(q0.id))

      vm.finishEarly()
      advanceUntilIdle()
      assertEquals(1, vm.uiState.value.correctCount)
      assertFalse(vm.uiState.value.passed)
      assertEquals(1, dao.getProgressForQuestion(q0.id)!!.examCorrect)
      assertEquals(ExamMode.OFFICIAL_25, repo.examAttempts.first().single().mode)
    }

  @Test
  fun examViewModel_signsTestDoesNotTouchFlashcardProgress() =
    runTest(testDispatcher) {
      val dao = FakePermitDao()
      val repo = PermitRepository(dao, NC)
      val vm = ExamViewModel(repo, nowMillisProvider = { 80_000L }, random = Random(9))
      vm.startSignsTest()
      advanceTimeBy(1L)
      val state = vm.uiState.value
      assertEquals(ExamMode.SIGNS_TEST, state.mode)
      assertFalse(state.timerEnabled)
      assertTrue(state.questions.all { it.signType != null })
      state.questions.forEachIndexed { i, q ->
        vm.goToQuestion(i)
        vm.selectAnswer(q.correctIndex)
      }
      vm.finishEarly()
      advanceUntilIdle()
      assertTrue(vm.uiState.value.passed)
      assertNull(vm.uiState.value.weakestCategory)
      assertTrue(repo.questionsWithProgress.first().all { it.progress == null })
      assertEquals(ExamMode.SIGNS_TEST, repo.examAttempts.first().single().mode)
    }

  @Test
  fun homeAndProgressViewModels_reflectReviewsExamsAndFullReset() =
    runTest(testDispatcher) {
      val repo = PermitRepository(FakePermitDao(), NC)
      val clock = 100_000L
      val homeVm = HomeViewModel(repo, nowMillisProvider = { clock })
      val progressVm = ProgressViewModel(repo, nowMillisProvider = { clock })

      assertTrue(homeVm.uiState.value.isLoading)
      assertTrue(progressVm.uiState.value.isLoading)

      val homeCollect = launch { homeVm.uiState.collect {} }
      val progressCollect = launch { progressVm.uiState.collect {} }
      advanceUntilIdle()

      assertFalse(homeVm.uiState.value.isLoading)
      assertEquals(bankSize, homeVm.uiState.value.totalCards)
      assertEquals(0, homeVm.uiState.value.reviewsDueCount)
      assertEquals(NEW_CARDS_PER_DAY, homeVm.uiState.value.newCardsTodayCount)
      assertNull("No readiness until a practice test is taken", homeVm.uiState.value.readinessPct)
      assertNull(progressVm.uiState.value.overallAccuracyPct)

      repo.recordAnkiReview("us-nc/pts_01", AnkiRating.AGAIN, clock)
      repo.recordAnkiReview("us-nc/pts_02", AnkiRating.AGAIN, clock)
      repo.saveExamAttempt(
        ExamAttemptEntity(
          bankId = NC.id,
          mode = ExamMode.OFFICIAL_25,
          totalQuestions = 25,
          correctCount = 21,
          durationSeconds = 600,
          timestamp = clock,
        )
      )
      repo.saveExamAttempt(
        ExamAttemptEntity(
          bankId = NC.id,
          mode = ExamMode.WEAK_TOPIC_DRILL,
          totalQuestions = 10,
          correctCount = 2,
          durationSeconds = 60,
          timestamp = clock + 1,
        )
      )
      advanceUntilIdle()

      // Readiness comes only from practice knowledge tests (drills are excluded).
      assertEquals(84, homeVm.uiState.value.readinessPct)
      assertEquals(1, homeVm.uiState.value.readinessTestCount)

      // A test submitted after answering only a few questions doesn't drag readiness down.
      repo.saveExamAttempt(
        ExamAttemptEntity(
          bankId = NC.id,
          mode = ExamMode.OFFICIAL_25,
          totalQuestions = 25,
          correctCount = 1,
          answeredCount = 1,
          durationSeconds = 30,
          timestamp = clock + 2,
        )
      )
      advanceUntilIdle()
      assertEquals(84, homeVm.uiState.value.readinessPct)
      assertEquals(1, homeVm.uiState.value.readinessTestCount)
      assertEquals(2, homeVm.uiState.value.reviewsDueCount)
      assertEquals("points_privileges", homeVm.uiState.value.topWeakCategory?.category?.id)
      assertEquals(1, progressVm.uiState.value.weakTopicCount)
      assertEquals(2, progressVm.uiState.value.totalReviewed)
      assertNull("Self-ratings aren't exam accuracy", progressVm.uiState.value.overallAccuracyPct)

      var resetDone = false
      progressVm.resetAllProgress { resetDone = true }
      advanceUntilIdle()

      assertTrue(resetDone)
      assertEquals(0, progressVm.uiState.value.totalReviewed)
      assertEquals(0, progressVm.uiState.value.examAttempts.size)
      assertEquals(0, homeVm.uiState.value.reviewsDueCount)
      assertNull(homeVm.uiState.value.readinessPct)

      homeCollect.cancel()
      progressCollect.cancel()
    }

  @Test
  fun resetAllProgress_cancelsInFlightStudyAndExamWritesWithoutResurrection() =
    runTest(testDispatcher) {
      val dao = FakePermitDao()
      val repo = PermitRepository(dao, NC)
      val studyVm = StudyViewModel(repo, nowMillisProvider = { 50_000L })
      val examVm = ExamViewModel(repo, nowMillisProvider = { 50_000L })
      val progressVm = ProgressViewModel(repo, nowMillisProvider = { 50_000L })
      val progressCollect = launch { progressVm.uiState.collect {} }
      advanceUntilIdle()

      dao.simulatedWriteDelayMs = 200L
      studyVm.flipCard()
      studyVm.rateCard(AnkiRating.AGAIN)
      studyVm.flipCard()
      studyVm.rateCard(AnkiRating.GOOD)

      examVm.startWeakTopicDrill(category = "licensing_gdl", timerEnabled = false)
      advanceTimeBy(1L)
      val q = examVm.uiState.value.currentQuestion!!
      examVm.selectAnswer(q.correctIndex)
      examVm.finishEarly()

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
      assertEquals(NEW_CARDS_PER_DAY, studyVm.uiState.value.queue.size)
      assertFalse(studyVm.uiState.value.isSessionComplete)

      progressCollect.cancel()
    }

  @Test
  fun examViewModel_untimedDrillRecordsActualElapsedSecondsFromNanoClock() =
    runTest(testDispatcher) {
      val repo = PermitRepository(FakePermitDao(), NC)
      var nowNanos = 10_000_000_000L
      val vm = ExamViewModel(repo, nowMillisProvider = { 90_000L }, nanoTimeProvider = { nowNanos })

      vm.startWeakTopicDrill(category = "emergencies_weather", timerEnabled = false)
      advanceTimeBy(1L)
      assertFalse(vm.uiState.value.timerEnabled)

      nowNanos += 42_000_000_000L
      vm.selectAnswer(vm.uiState.value.currentQuestion!!.correctIndex)
      vm.finishEarly()
      advanceUntilIdle()

      assertEquals(42, repo.examAttempts.first().single().durationSeconds)
    }
}
