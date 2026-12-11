package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.QuestionEntity
import com.example.model.ExamMode
import com.example.model.HandbookCategory
import com.example.ui.components.RoadSignGraphic
import com.example.ui.theme.AgainRed
import com.example.ui.theme.AgainRedBg
import com.example.ui.theme.CarolinaBlue
import com.example.ui.theme.CarolinaBlueContainer
import com.example.ui.theme.GoodGreen
import com.example.ui.theme.GoodGreenBg
import com.example.ui.theme.HardAmber
import com.example.ui.theme.HardAmberBg
import com.example.ui.theme.PureWhite
import com.example.ui.theme.TarHeelNavy
import com.example.ui.viewmodel.ExamPhase
import com.example.ui.viewmodel.ExamUiState

@Composable
fun MockExamScreen(
  uiState: ExamUiState,
  onStartOfficialExam: () -> Unit,
  onStartWeakDrill: (HandbookCategory?, Boolean) -> Unit,
  onSelectAnswer: (Int) -> Unit,
  onNextQuestion: () -> Unit,
  onFinishEarly: () -> Unit,
  onToggleMissedFilter: () -> Unit,
  onReturnToLobby: () -> Unit,
  modifier: Modifier = Modifier,
) {
  when (uiState.phase) {
    ExamPhase.LOBBY ->
      ExamLobbyView(
        onStartOfficialExam = onStartOfficialExam,
        onStartWeakDrill = onStartWeakDrill,
        modifier = modifier,
      )
    ExamPhase.IN_PROGRESS ->
      ActiveExamView(
        uiState = uiState,
        onSelectAnswer = onSelectAnswer,
        onNextQuestion = onNextQuestion,
        onFinishEarly = onFinishEarly,
        modifier = modifier,
      )
    ExamPhase.COMPLETED ->
      ExamSummaryView(
        uiState = uiState,
        onToggleMissedFilter = onToggleMissedFilter,
        onDrillWeakest = { cat -> onStartWeakDrill(cat, uiState.timerEnabled) },
        onRetakeSameMode = {
          when (uiState.mode) {
            ExamMode.OFFICIAL_25 -> onStartOfficialExam()
            ExamMode.WEAK_TOPIC_DRILL -> onStartWeakDrill(null, uiState.timerEnabled)
            ExamMode.CATEGORY_DRILL -> onStartWeakDrill(uiState.categoryFilter, uiState.timerEnabled)
          }
        },
        onReturnToLobby = onReturnToLobby,
        modifier = modifier,
      )
  }
}

@Composable
private fun ExamLobbyView(
  onStartOfficialExam: () -> Unit,
  onStartWeakDrill: (HandbookCategory?, Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  var drillTimerEnabled by rememberSaveable { mutableStateOf(true) }
  var showTopicPicker by rememberSaveable { mutableStateOf(false) }

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(20.dp),
    verticalArrangement = Arrangement.spacedBy(18.dp),
  ) {
    item {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = "Mock Test",
          style = MaterialTheme.typography.headlineLarge,
          color = TarHeelNavy,
        )
        Text(
          text = "Timed practice with instant NC Handbook explanations.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    // Official 25-Question Exam
    item {
      Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = TarHeelNavy),
      ) {
        Column(
          modifier = Modifier.padding(20.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(
            text = "Official 25-Question Exam",
            style = MaterialTheme.typography.titleLarge,
            color = PureWhite,
          )
          Text(
            text = "30:00 timer • 20/25 (80%) to pass • All 8 topics",
            style = MaterialTheme.typography.bodySmall,
            color = PureWhite.copy(alpha = 0.85f),
          )
          Button(
            onClick = onStartOfficialExam,
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 50.dp)
                .testTag("lobby_start_official_exam"),
            colors = ButtonDefaults.buttonColors(containerColor = CarolinaBlue),
            shape = MaterialTheme.shapes.medium,
          ) {
            Text("Start Exam", fontWeight = FontWeight.SemiBold)
          }
        }
      }
    }

    // Weak-Topic Drill
    item {
      OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
      ) {
        Column(
          modifier = Modifier.padding(20.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(
            text = "Weak-Topic Drill (10 Questions)",
            style = MaterialTheme.typography.titleLarge,
            color = TarHeelNavy,
          )
          Text(
            text = "Focuses on your lowest-scoring and most-missed rules.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text("10-minute timer", style = MaterialTheme.typography.bodyMedium)
            Switch(
              checked = drillTimerEnabled,
              onCheckedChange = { drillTimerEnabled = it },
              modifier = Modifier.testTag("drill_timer_switch"),
            )
          }
          Button(
            onClick = { onStartWeakDrill(null, drillTimerEnabled) },
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("lobby_start_weak_drill"),
            colors = ButtonDefaults.buttonColors(containerColor = CarolinaBlue),
            shape = MaterialTheme.shapes.medium,
          ) {
            Text("Start Weak-Topic Drill", fontWeight = FontWeight.SemiBold)
          }
        }
      }
    }

    // Collapsible Specific Chapter Picker
    item {
      OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
      ) {
        Column {
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable { showTopicPicker = !showTopicPicker }
                .padding(horizontal = 18.dp, vertical = 16.dp)
                .testTag("lobby_topic_picker_header"),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column {
              Text(
                text = "Drill a Specific Chapter",
                style = MaterialTheme.typography.titleMedium,
                color = TarHeelNavy,
              )
              Text(
                text = "10 questions from any handbook section",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Icon(
              imageVector = if (showTopicPicker) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
              contentDescription = "Toggle chapters",
              tint = TarHeelNavy,
            )
          }

          AnimatedVisibility(visible = showTopicPicker) {
            Column {
              HandbookCategory.entries.forEach { category ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                Row(
                  modifier =
                    Modifier.fillMaxWidth()
                      .heightIn(min = 48.dp)
                      .clickable { onStartWeakDrill(category, drillTimerEnabled) }
                      .padding(horizontal = 18.dp, vertical = 14.dp)
                      .testTag("lobby_chapter_${category.name}"),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = category.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                  )
                  Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Start ${category.title} drill",
                    tint = CarolinaBlue,
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ActiveExamView(
  uiState: ExamUiState,
  onSelectAnswer: (Int) -> Unit,
  onNextQuestion: () -> Unit,
  onFinishEarly: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val question = uiState.currentQuestion ?: return
  var showExitConfirm by rememberSaveable { mutableStateOf(false) }

  BackHandler { showExitConfirm = true }

  if (showExitConfirm) {
    AlertDialog(
      onDismissRequest = { showExitConfirm = false },
      title = { Text("End Exam?") },
      text = {
        Text("You answered ${uiState.answeredCount} of ${uiState.questions.size} questions.")
      },
      confirmButton = {
        Button(
          onClick = {
            showExitConfirm = false
            onFinishEarly()
          }
        ) {
          Text("Finish")
        }
      },
      dismissButton = {
        TextButton(onClick = { showExitConfirm = false }) { Text("Keep Going") }
      },
    )
  }

  Column(
    modifier = modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "${uiState.currentIndex + 1} of ${uiState.questions.size}",
        style = MaterialTheme.typography.titleMedium,
        color = TarHeelNavy,
      )

      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
          color =
            when {
              !uiState.timerEnabled -> CarolinaBlueContainer
              uiState.remainingSeconds <= 60 -> AgainRedBg
              uiState.remainingSeconds <= 300 -> HardAmberBg
              else -> CarolinaBlueContainer
            },
          shape = RoundedCornerShape(8.dp),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.Timer,
              contentDescription = "Remaining time",
              tint =
                when {
                  !uiState.timerEnabled -> TarHeelNavy
                  uiState.remainingSeconds <= 60 -> AgainRed
                  uiState.remainingSeconds <= 300 -> HardAmber
                  else -> TarHeelNavy
                },
              modifier = Modifier.size(15.dp),
            )
            Text(
              text =
                if (uiState.timerEnabled) formatSeconds(uiState.remainingSeconds) else "Untimed",
              style = MaterialTheme.typography.labelLarge,
              color =
                when {
                  !uiState.timerEnabled -> TarHeelNavy
                  uiState.remainingSeconds <= 60 -> AgainRed
                  uiState.remainingSeconds <= 300 -> HardAmber
                  else -> TarHeelNavy
                },
              modifier = Modifier.testTag("exam_timer_text"),
            )
          }
        }
        TextButton(
          onClick = { showExitConfirm = true },
          modifier = Modifier.heightIn(min = 48.dp).testTag("exam_end_button"),
        ) {
          Text("End")
        }
      }
    }

    LinearProgressIndicator(
      progress = { (uiState.currentIndex + 1).toFloat() / uiState.questions.size.coerceAtLeast(1) },
      modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
      color = CarolinaBlue,
      trackColor = MaterialTheme.colorScheme.surfaceVariant,
    )

    val examScrollState = rememberScrollState()
    LaunchedEffect(uiState.currentIndex) { examScrollState.scrollTo(0) }

    Column(
      modifier = Modifier.weight(1f).verticalScroll(examScrollState),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      OutlinedCard(
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(20.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          question.signType?.let { sign ->
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
              RoadSignGraphic(signType = sign, size = 108.dp, showTextOnBlankShape = false)
            }
          }
          Text(
            text = question.questionText,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
      }

      val options = question.options()
      val letters = listOf("A", "B", "C", "D")
      options.forEachIndexed { idx, optionText ->
        val isSelected = uiState.selectedOptionIndex == idx
        val isCorrectOption = idx == question.correctIndex

        val borderColor =
          when {
            !uiState.isAnswerLocked -> MaterialTheme.colorScheme.outline
            isCorrectOption -> GoodGreen
            isSelected -> AgainRed
            else -> MaterialTheme.colorScheme.outline
          }

        val containerColor =
          when {
            !uiState.isAnswerLocked -> MaterialTheme.colorScheme.surface
            isCorrectOption -> GoodGreenBg
            isSelected -> AgainRedBg
            else -> MaterialTheme.colorScheme.surface
          }

        Surface(
          onClick = { onSelectAnswer(idx) },
          enabled = !uiState.isAnswerLocked,
          shape = MaterialTheme.shapes.medium,
          color = containerColor,
          border =
            BorderStroke(
              if (uiState.isAnswerLocked && (isCorrectOption || isSelected)) 1.5.dp else 1.dp,
              borderColor,
            ),
          modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp).testTag("exam_option_$idx"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Text(
              text = "${letters[idx]}.",
              style = MaterialTheme.typography.titleSmall,
              color =
                when {
                  uiState.isAnswerLocked && isCorrectOption -> GoodGreen
                  uiState.isAnswerLocked && isSelected -> AgainRed
                  else -> CarolinaBlue
                },
            )
            Text(
              text = optionText,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.weight(1f),
            )
            if (uiState.isAnswerLocked && isCorrectOption) {
              Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = "Correct option",
                tint = GoodGreen,
                modifier = Modifier.size(20.dp),
              )
            } else if (uiState.isAnswerLocked && isSelected) {
              Icon(
                imageVector = Icons.Filled.Cancel,
                contentDescription = "Wrong option",
                tint = AgainRed,
                modifier = Modifier.size(20.dp),
              )
            }
          }
        }
      }

      AnimatedVisibility(visible = uiState.isAnswerLocked) {
        val wasCorrect = uiState.selectedOptionIndex == question.correctIndex
        Surface(
          modifier = Modifier.fillMaxWidth().testTag("instant_explanation_card"),
          shape = MaterialTheme.shapes.medium,
          color = if (wasCorrect) GoodGreenBg else AgainRedBg,
          border =
            BorderStroke(
              1.dp,
              if (wasCorrect) GoodGreen.copy(alpha = 0.35f) else AgainRed.copy(alpha = 0.35f),
            ),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text =
                if (wasCorrect) "Correct • ${question.handbookSection}"
                else "Incorrect — ${question.handbookSection}",
              style = MaterialTheme.typography.labelLarge,
              color = if (wasCorrect) GoodGreen else AgainRed,
            )
            Text(
              text = question.explanation,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }
      }
    }

    if (uiState.isAnswerLocked) {
      Button(
        onClick = onNextQuestion,
        modifier =
          Modifier.fillMaxWidth()
            .heightIn(min = 52.dp)
            .testTag("exam_next_button"),
        colors = ButtonDefaults.buttonColors(containerColor = TarHeelNavy),
        shape = MaterialTheme.shapes.medium,
      ) {
        Text(
          text =
            if (uiState.currentIndex + 1 >= uiState.questions.size) "View Results"
            else "Next Question",
          fontWeight = FontWeight.SemiBold,
        )
      }
    }
  }
}

@Composable
private fun ExamSummaryView(
  uiState: ExamUiState,
  onToggleMissedFilter: () -> Unit,
  onDrillWeakest: (HandbookCategory?) -> Unit,
  onRetakeSameMode: () -> Unit,
  onReturnToLobby: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler { onReturnToLobby() }
  val total = uiState.questions.size.coerceAtLeast(1)
  val pct = (uiState.correctCount * 100) / total
  val weakestStat = uiState.categoryBreakdown.firstOrNull { it.correct < it.total }
  val reviewList: List<QuestionEntity> =
    if (uiState.showMissedOnlyInReview) uiState.missedQuestions else uiState.questions

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(20.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    item {
      Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors =
          CardDefaults.cardColors(
            containerColor = if (uiState.passed) GoodGreenBg else AgainRedBg,
          ),
        border =
          BorderStroke(
            1.dp,
            if (uiState.passed) GoodGreen.copy(alpha = 0.4f) else AgainRed.copy(alpha = 0.4f),
          ),
      ) {
        Column(
          modifier = Modifier.padding(20.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text =
              when {
                uiState.timeExpired -> "Time Expired"
                uiState.passed -> "Passed!"
                else -> "Keep Practicing (80% to Pass)"
              },
            style = MaterialTheme.typography.titleMedium,
            color = if (uiState.passed) GoodGreen else AgainRed,
          )
          Text(
            text = "${uiState.correctCount} / ${uiState.questions.size} ($pct%)",
            style = MaterialTheme.typography.displayLarge,
            color = TarHeelNavy,
          )
          Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            if (weakestStat != null) {
              Button(
                onClick = { onDrillWeakest(weakestStat.category) },
                modifier =
                  Modifier.weight(1f).heightIn(min = 48.dp).testTag("summary_drill_weakest_button"),
                colors = ButtonDefaults.buttonColors(containerColor = TarHeelNavy),
              ) {
                Text("Drill ${weakestStat.category.shortTitle}")
              }
            } else {
              Button(
                onClick = onRetakeSameMode,
                modifier =
                  Modifier.weight(1f).heightIn(min = 48.dp).testTag("summary_retake_button"),
                colors = ButtonDefaults.buttonColors(containerColor = CarolinaBlue),
              ) {
                Text(if (uiState.mode == ExamMode.OFFICIAL_25) "New Exam" else "New Drill")
              }
            }
            OutlinedButton(
              onClick = onReturnToLobby,
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("summary_done_button"),
            ) {
              Text("Done")
            }
          }
        }
      }
    }

    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Review Answers",
          style = MaterialTheme.typography.titleMedium,
          color = TarHeelNavy,
        )
        FilterChip(
          selected = uiState.showMissedOnlyInReview,
          onClick = onToggleMissedFilter,
          label = { Text("Missed (${uiState.missedQuestions.size})") },
        )
      }
    }

    items(reviewList, key = { it.id }) { q ->
      val chosen = uiState.answers[q.id]
      val isRight = chosen == q.correctIndex
      OutlinedCard(
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = "${q.handbookSection} • ${if (isRight) "Correct" else "Missed"}",
            style = MaterialTheme.typography.labelSmall,
            color = if (isRight) GoodGreen else AgainRed,
          )
          Text(text = q.questionText, style = MaterialTheme.typography.titleSmall)
          val opts = q.options()
          if (!isRight) {
            Text(
              text = "You picked: ${chosen?.let { opts.getOrNull(it) } ?: "None"}",
              style = MaterialTheme.typography.bodySmall,
              color = AgainRed,
            )
          }
          Text(
            text = "Answer: ${opts[q.correctIndex]}",
            style = MaterialTheme.typography.bodySmall,
            color = GoodGreen,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = q.explanation,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

private fun formatSeconds(totalSec: Int): String {
  val m = totalSec / 60
  val s = totalSec % 60
  return "%02d:%02d".format(m, s)
}
