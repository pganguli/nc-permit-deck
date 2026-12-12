package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import com.example.data.local.QuestionWithProgress
import com.example.model.ExamMode
import com.example.ui.screens.ExamActions
import com.example.ui.screens.MockExamScreen
import com.example.ui.screens.StudyScreen
import com.example.ui.viewmodel.ExamPhase
import com.example.ui.viewmodel.ExamUiState
import com.example.ui.viewmodel.StudyUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AnswerRevealTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `next card never shows its answer, even mid-animation`() {
    val cards = NC_QUESTIONS.filter { it.signType == null }.take(2).map { QuestionWithProgress(it, null) }
    val (first, second) = cards.map { it.question }
    var state by
      mutableStateOf(
        StudyUiState(isLoading = false, categories = NC.categories, queue = cards, isFlipped = true)
      )
    compose.setContent {
      StudyScreen(
        uiState = state,
        onSelectCategory = {},
        onFlipCard = {},
        onRateCard = {},
        onStudyAhead = {},
        onLearnMoreNew = {},
      )
    }
    compose.onNodeWithText(first.flashcardAnswer).assertExists()

    // Rating a card advances the index and un-flips in one update. Check as soon as the next card
    // is drawn, while an exit animation would still be running.
    compose.mainClock.autoAdvance = false
    state = state.copy(currentIndex = 1, isFlipped = false)
    compose.advanceUntilShown(second.flashcardPrompt)

    compose.onNodeWithText(second.flashcardAnswer).assertDoesNotExist()
    compose.onNodeWithText(second.explanation).assertDoesNotExist()
  }

  @Test
  fun `drill hides the next question's explanation, even mid-animation`() {
    val questions = NC_QUESTIONS.filter { it.signType == null }.take(2)
    val (first, second) = questions
    var state by
      mutableStateOf(
        ExamUiState(
          phase = ExamPhase.IN_PROGRESS,
          mode = ExamMode.WEAK_TOPIC_DRILL,
          timerEnabled = false,
          questions = questions,
          answers = mapOf(first.id to first.correctIndex),
        )
      )
    val noop = {}
    val actions =
      ExamActions(
        onStartOfficialExam = noop,
        onStartSignsTest = noop,
        onStartWeakDrill = { _, _ -> },
        onSelectAnswer = {},
        onNextQuestion = noop,
        onPreviousQuestion = noop,
        onGoToQuestion = {},
        onToggleFlag = noop,
        onSubmit = noop,
        onAbandon = noop,
        onToggleMissedFilter = noop,
        onReturnToLobby = noop,
      )
    compose.setContent { MockExamScreen(uiState = state, actions = actions, bank = NC) }
    compose.onNodeWithText(first.explanation).assertExists()

    compose.mainClock.autoAdvance = false
    state = state.copy(currentIndex = 1)
    compose.advanceUntilShown(second.questionText)

    compose.onNodeWithText(second.explanation).assertDoesNotExist()
  }
}

/** Steps frame by frame until [text] is on screen; fails if that takes longer than ~100 ms. */
private fun ComposeContentTestRule.advanceUntilShown(text: String) {
  repeat(6) {
    mainClock.advanceTimeByFrame()
    if (onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()) return
  }
  throw AssertionError("\"$text\" never appeared")
}
