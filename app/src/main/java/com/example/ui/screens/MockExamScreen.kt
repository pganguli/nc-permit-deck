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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.outlined.Flag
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.QuestionEntity
import com.example.model.ExamMode
import com.example.data.bank.QuestionBank
import com.example.ui.components.RoadSignGraphic
import com.example.ui.theme.AgainRed
import com.example.ui.theme.AgainRedBg
import com.example.ui.theme.BrandAccent
import com.example.ui.theme.CarolinaBlueContainer
import com.example.ui.theme.GoodGreen
import com.example.ui.theme.GoodGreenBg
import com.example.ui.theme.HardAmber
import com.example.ui.theme.HardAmberBg
import com.example.ui.theme.OnNavy
import com.example.ui.theme.TarHeelNavy
import com.example.ui.viewmodel.ExamPhase
import com.example.ui.viewmodel.ExamUiState
import java.util.Locale

/** User-facing callbacks for the exam tab, grouped to keep call sites readable. */
data class ExamActions(
  val onStartOfficialExam: () -> Unit,
  val onStartSignsTest: () -> Unit,
  /** Category id (null = weakest topics) and whether the timer runs. */
  val onStartWeakDrill: (String?, Boolean) -> Unit,
  val onSelectAnswer: (Int) -> Unit,
  val onNextQuestion: () -> Unit,
  val onPreviousQuestion: () -> Unit,
  val onGoToQuestion: (Int) -> Unit,
  val onToggleFlag: () -> Unit,
  val onSubmit: () -> Unit,
  val onAbandon: () -> Unit,
  val onToggleMissedFilter: () -> Unit,
  val onReturnToLobby: () -> Unit,
)

@Composable
fun MockExamScreen(
  uiState: ExamUiState,
  actions: ExamActions,
  bank: QuestionBank,
  modifier: Modifier = Modifier,
) {
  when (uiState.phase) {
    ExamPhase.LOBBY -> ExamLobbyView(actions = actions, bank = bank, modifier = modifier)
    ExamPhase.IN_PROGRESS -> ActiveExamView(uiState = uiState, actions = actions, modifier = modifier)
    ExamPhase.COMPLETED ->
      ExamSummaryView(
        uiState = uiState,
        bank = bank,
        onToggleMissedFilter = actions.onToggleMissedFilter,
        onDrillWeakest = { cat -> actions.onStartWeakDrill(cat, uiState.timerEnabled) },
        onRetakeSameMode = {
          when (uiState.mode) {
            ExamMode.OFFICIAL_25 -> actions.onStartOfficialExam()
            ExamMode.SIGNS_TEST -> actions.onStartSignsTest()
            ExamMode.WEAK_TOPIC_DRILL -> actions.onStartWeakDrill(null, uiState.timerEnabled)
            ExamMode.CATEGORY_DRILL ->
              actions.onStartWeakDrill(uiState.categoryFilter, uiState.timerEnabled)
          }
        },
        onReturnToLobby = actions.onReturnToLobby,
        modifier = modifier,
      )
  }
}

@Composable
private fun ExamLobbyView(actions: ExamActions, bank: QuestionBank, modifier: Modifier = Modifier) {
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
          text = stringResource(R.string.exam_lobby_title),
          style = MaterialTheme.typography.headlineLarge,
          color = TarHeelNavy,
        )
        Text(
          text = stringResource(R.string.exam_lobby_subtitle),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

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
            text = stringResource(R.string.exam_knowledge_title),
            style = MaterialTheme.typography.titleLarge,
            color = OnNavy,
          )
          Text(
            text =
              pluralStringResource(
                R.plurals.exam_knowledge_details,
                bank.exam.questionCount,
                bank.exam.questionCount,
                bank.categories.size,
                bank.exam.timeLimitMinutes,
                bank.exam.passPercent,
              ),
            style = MaterialTheme.typography.bodySmall,
            color = OnNavy,
          )
          Button(
            onClick = actions.onStartOfficialExam,
            modifier =
              Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("lobby_start_official_exam"),
            colors = ButtonDefaults.buttonColors(containerColor = BrandAccent),
            shape = MaterialTheme.shapes.medium,
          ) {
            Text(stringResource(R.string.exam_start_test), fontWeight = FontWeight.SemiBold)
          }
        }
      }
    }

    if (bank.exam.signsTest != null) item {
      LobbyCard(
        title = stringResource(R.string.exam_signs_title),
        details = stringResource(R.string.exam_signs_details),
      ) {
        Button(
          onClick = actions.onStartSignsTest,
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("lobby_start_signs_test"),
          colors = ButtonDefaults.buttonColors(containerColor = BrandAccent),
          shape = MaterialTheme.shapes.medium,
        ) {
          Text(stringResource(R.string.exam_start_signs_test), fontWeight = FontWeight.SemiBold)
        }
      }
    }

    item {
      LobbyCard(
        title = stringResource(R.string.exam_drill_title),
        details = stringResource(R.string.exam_drill_details),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(stringResource(R.string.exam_drill_timer), style = MaterialTheme.typography.bodyMedium)
          Switch(
            checked = drillTimerEnabled,
            onCheckedChange = { drillTimerEnabled = it },
            modifier = Modifier.testTag("drill_timer_switch"),
          )
        }
        Button(
          onClick = { actions.onStartWeakDrill(null, drillTimerEnabled) },
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("lobby_start_weak_drill"),
          colors = ButtonDefaults.buttonColors(containerColor = BrandAccent),
          shape = MaterialTheme.shapes.medium,
        ) {
          Text(stringResource(R.string.exam_start_drill), fontWeight = FontWeight.SemiBold)
        }
      }
    }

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
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = stringResource(R.string.exam_topic_title),
                style = MaterialTheme.typography.titleMedium,
                color = TarHeelNavy,
              )
              Text(
                text = stringResource(R.string.exam_topic_details),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Icon(
              imageVector = if (showTopicPicker) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
              contentDescription = stringResource(R.string.exam_topic_toggle),
              tint = TarHeelNavy,
            )
          }

          AnimatedVisibility(visible = showTopicPicker) {
            Column {
              bank.categories.forEach { category ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                Row(
                  modifier =
                    Modifier.fillMaxWidth()
                      .heightIn(min = 48.dp)
                      .clickable { actions.onStartWeakDrill(category.id, drillTimerEnabled) }
                      .padding(horizontal = 18.dp, vertical = 14.dp)
                      .testTag("lobby_chapter_${category.id}"),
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
                    contentDescription = null,
                    tint = BrandAccent,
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
private fun LobbyCard(
  title: String,
  details: String,
  content: @Composable () -> Unit,
) {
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
      Text(text = title, style = MaterialTheme.typography.titleLarge, color = TarHeelNavy)
      Text(
        text = details,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      content()
    }
  }
}

@Composable
private fun ActiveExamView(
  uiState: ExamUiState,
  actions: ExamActions,
  modifier: Modifier = Modifier,
) {
  var showEndDialog by rememberSaveable { mutableStateOf(false) }
  val question = uiState.currentQuestion ?: return

  BackHandler { showEndDialog = true }

  if (showEndDialog) {
    EndExamDialog(
      uiState = uiState,
      onSubmit = {
        showEndDialog = false
        actions.onSubmit()
      },
      onAbandon = {
        showEndDialog = false
        actions.onAbandon()
      },
      onDismiss = { showEndDialog = false },
    )
  }

  Column(
    modifier = modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    ExamHeader(uiState = uiState, onEnd = { showEndDialog = true })

    LinearProgressIndicator(
      progress = { (uiState.currentIndex + 1).toFloat() / uiState.questions.size.coerceAtLeast(1) },
      modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
      color = BrandAccent,
      trackColor = MaterialTheme.colorScheme.surfaceVariant,
    )

    if (!uiState.revealsFeedback) {
      QuestionNavigator(uiState = uiState, onGoTo = actions.onGoToQuestion)
    }

    val scrollState = rememberScrollState()
    LaunchedEffect(uiState.currentIndex) { scrollState.scrollTo(0) }

    Column(
      modifier = Modifier.weight(1f).verticalScroll(scrollState),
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

      question.options().forEachIndexed { idx, optionText ->
        AnswerOption(
          letter = 'A' + idx,
          text = optionText,
          isSelected = uiState.selectedOptionIndex == idx,
          isCorrect = idx == question.correctIndex,
          reveal = uiState.isAnswerLocked,
          enabled = !uiState.isAnswerLocked,
          onClick = { actions.onSelectAnswer(idx) },
          modifier = Modifier.testTag("exam_option_$idx"),
        )
      }

      // Keyed per question: otherwise Next collapses this while it already shows the next
      // question's explanation.
      key(uiState.currentIndex, question.id) {
        AnimatedVisibility(visible = uiState.isAnswerLocked) {
          val wasCorrect = uiState.selectedOptionIndex == question.correctIndex
          val (bg, fg) = if (wasCorrect) GoodGreenBg to GoodGreen else AgainRedBg to AgainRed
          Surface(
            modifier = Modifier.fillMaxWidth().testTag("instant_explanation_card"),
            shape = MaterialTheme.shapes.medium,
            color = bg,
            border = BorderStroke(1.dp, fg.copy(alpha = 0.4f)),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Text(
                text =
                  stringResource(
                    if (wasCorrect) R.string.exam_feedback_correct else R.string.exam_feedback_incorrect,
                    question.handbookSection,
                  ),
                style = MaterialTheme.typography.labelLarge,
                color = fg,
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
    }

    if (uiState.revealsFeedback) {
      if (uiState.isAnswerLocked) {
        Button(
          onClick = actions.onNextQuestion,
          modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("exam_next_button"),
          colors = ButtonDefaults.buttonColors(containerColor = TarHeelNavy),
          shape = MaterialTheme.shapes.medium,
        ) {
          Text(
            text =
              stringResource(
                if (uiState.isLastQuestion) R.string.exam_view_results else R.string.exam_next_question
              ),
            fontWeight = FontWeight.SemiBold,
          )
        }
      }
    } else {
      TestNavigationBar(
        uiState = uiState,
        actions = actions,
        onSubmitRequest = { showEndDialog = true },
      )
    }
  }
}

@Composable
private fun ExamHeader(uiState: ExamUiState, onEnd: () -> Unit) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = stringResource(R.string.exam_progress, uiState.currentIndex + 1, uiState.questions.size),
      style = MaterialTheme.typography.titleMedium,
      color = TarHeelNavy,
    )
    Row(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      val (timerBg, timerFg) =
        when {
          !uiState.timerEnabled -> CarolinaBlueContainer to TarHeelNavy
          uiState.remainingSeconds <= 60 -> AgainRedBg to AgainRed
          uiState.remainingSeconds <= 300 -> HardAmberBg to HardAmber
          else -> CarolinaBlueContainer to TarHeelNavy
        }
      Surface(color = timerBg, shape = RoundedCornerShape(8.dp)) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.Timer,
            contentDescription = null,
            tint = timerFg,
            modifier = Modifier.size(15.dp),
          )
          val timerLabel =
            if (uiState.timerEnabled) formatSeconds(uiState.remainingSeconds)
            else stringResource(R.string.exam_untimed)
          val timerDescription = stringResource(R.string.exam_time_remaining, timerLabel)
          Text(
            text = timerLabel,
            style = MaterialTheme.typography.labelLarge,
            color = timerFg,
            modifier =
              Modifier.testTag("exam_timer_text").semantics { contentDescription = timerDescription },
          )
        }
      }
      TextButton(onClick = onEnd, modifier = Modifier.heightIn(min = 48.dp).testTag("exam_end_button")) {
        Text(stringResource(R.string.exam_end))
      }
    }
  }
}

@Composable
private fun QuestionNavigator(uiState: ExamUiState, onGoTo: (Int) -> Unit) {
  val listState = rememberLazyListState()
  LaunchedEffect(uiState.currentIndex) {
    listState.animateScrollToItem((uiState.currentIndex - 3).coerceAtLeast(0))
  }
  LazyRow(
    state = listState,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    modifier = Modifier.fillMaxWidth().testTag("exam_question_navigator"),
  ) {
    itemsIndexed(uiState.questions, key = { _, q -> q.id }) { index, q ->
      val isCurrent = index == uiState.currentIndex
      val answered = q.id in uiState.answers
      val flagged = q.id in uiState.flagged
      val status =
        stringResource(
          when {
            flagged -> R.string.exam_nav_flagged
            answered -> R.string.exam_nav_answered
            else -> R.string.exam_nav_unanswered
          }
        )
      val description = stringResource(R.string.exam_nav_item, index + 1, status)
      Surface(
        onClick = { onGoTo(index) },
        shape = CircleShape,
        color =
          when {
            flagged -> HardAmberBg
            answered -> CarolinaBlueContainer
            else -> MaterialTheme.colorScheme.surface
          },
        border =
          BorderStroke(
            if (isCurrent) 2.dp else 1.dp,
            if (isCurrent) TarHeelNavy else MaterialTheme.colorScheme.outline,
          ),
        modifier = Modifier.size(40.dp).semantics { contentDescription = description },
      ) {
        Box(contentAlignment = Alignment.Center) {
          Text(
            text = "${index + 1}",
            style = MaterialTheme.typography.labelLarge,
            color = if (flagged) HardAmber else TarHeelNavy,
          )
        }
      }
    }
  }
}

@Composable
private fun TestNavigationBar(
  uiState: ExamUiState,
  actions: ExamActions,
  onSubmitRequest: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    OutlinedButton(
      onClick = actions.onPreviousQuestion,
      enabled = uiState.currentIndex > 0,
      modifier = Modifier.heightIn(min = 48.dp).testTag("exam_prev_button"),
    ) {
      Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = null)
      Text(stringResource(R.string.exam_previous))
    }
    OutlinedButton(
      onClick = actions.onToggleFlag,
      modifier = Modifier.heightIn(min = 48.dp).testTag("exam_flag_button"),
    ) {
      Icon(
        imageVector = if (uiState.isCurrentFlagged) Icons.Filled.Flag else Icons.Outlined.Flag,
        contentDescription = null,
        tint = if (uiState.isCurrentFlagged) HardAmber else TarHeelNavy,
      )
      Text(
        stringResource(if (uiState.isCurrentFlagged) R.string.exam_unflag else R.string.exam_flag)
      )
    }
    if (uiState.isLastQuestion) {
      Button(
        onClick = onSubmitRequest,
        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("exam_submit_button"),
        colors = ButtonDefaults.buttonColors(containerColor = TarHeelNavy),
      ) {
        Text(stringResource(R.string.exam_submit), fontWeight = FontWeight.SemiBold)
      }
    } else {
      Button(
        onClick = actions.onNextQuestion,
        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("exam_next_button"),
        colors = ButtonDefaults.buttonColors(containerColor = TarHeelNavy),
      ) {
        Text(stringResource(R.string.exam_next), fontWeight = FontWeight.SemiBold)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
      }
    }
  }
}

@Composable
private fun EndExamDialog(
  uiState: ExamUiState,
  onSubmit: () -> Unit,
  onAbandon: () -> Unit,
  onDismiss: () -> Unit,
) {
  val unanswered = uiState.unansweredCount
  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        stringResource(
          if (uiState.revealsFeedback) R.string.exam_end_drill_title else R.string.exam_submit_title
        )
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          pluralStringResource(
            R.plurals.exam_end_answered,
            uiState.questions.size,
            uiState.answeredCount,
            uiState.questions.size,
          )
        )
        if (unanswered > 0) {
          Text(pluralStringResource(R.plurals.exam_end_unanswered_warning, unanswered, unanswered))
        }
        if (uiState.flagged.isNotEmpty()) {
          Text(
            pluralStringResource(R.plurals.exam_end_flagged, uiState.flagged.size, uiState.flagged.size)
          )
        }
      }
    },
    confirmButton = {
      Button(onClick = onSubmit, modifier = Modifier.testTag("exam_dialog_submit")) {
        Text(stringResource(R.string.exam_submit))
      }
    },
    dismissButton = {
      Column(horizontalAlignment = Alignment.End) {
        TextButton(onClick = onDismiss) { Text(stringResource(R.string.exam_keep_going)) }
        TextButton(onClick = onAbandon, modifier = Modifier.testTag("exam_dialog_quit")) {
          Text(stringResource(R.string.exam_quit_without_saving), color = AgainRed)
        }
      }
    },
  )
}

@Composable
private fun AnswerOption(
  letter: Char,
  text: String,
  isSelected: Boolean,
  isCorrect: Boolean,
  reveal: Boolean,
  enabled: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val outline = MaterialTheme.colorScheme.outline
  val surface = MaterialTheme.colorScheme.surface
  val (container, border, accent) =
    when {
      reveal && isCorrect -> Triple(GoodGreenBg, GoodGreen, GoodGreen)
      reveal && isSelected -> Triple(AgainRedBg, AgainRed, AgainRed)
      isSelected -> Triple(CarolinaBlueContainer, TarHeelNavy, TarHeelNavy)
      else -> Triple(surface, outline, BrandAccent)
    }
  Surface(
    onClick = onClick,
    enabled = enabled,
    shape = MaterialTheme.shapes.medium,
    color = container,
    border = BorderStroke(if (isSelected || (reveal && isCorrect)) 2.dp else 1.dp, border),
    modifier = modifier.fillMaxWidth().heightIn(min = 54.dp),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(text = "$letter.", style = MaterialTheme.typography.titleSmall, color = accent)
      Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.weight(1f),
      )
      if (reveal && isCorrect) {
        Icon(
          imageVector = Icons.Filled.CheckCircle,
          contentDescription = stringResource(R.string.exam_correct_option),
          tint = GoodGreen,
          modifier = Modifier.size(20.dp),
        )
      } else if (reveal && isSelected) {
        Icon(
          imageVector = Icons.Filled.Cancel,
          contentDescription = stringResource(R.string.exam_wrong_option),
          tint = AgainRed,
          modifier = Modifier.size(20.dp),
        )
      }
    }
  }
}

@Composable
private fun ExamSummaryView(
  uiState: ExamUiState,
  bank: QuestionBank,
  onToggleMissedFilter: () -> Unit,
  /** Category id. */
  onDrillWeakest: (String) -> Unit,
  onRetakeSameMode: () -> Unit,
  onReturnToLobby: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler { onReturnToLobby() }
  val weakestCategory = bank.category(uiState.weakestCategory)
  val reviewList: List<QuestionEntity> =
    if (uiState.showMissedOnlyInReview) uiState.missedQuestions else uiState.questions
  val (resultBg, resultFg) = if (uiState.passed) GoodGreenBg to GoodGreen else AgainRedBg to AgainRed

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(20.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    item {
      Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = resultBg),
        border = BorderStroke(1.dp, resultFg.copy(alpha = 0.4f)),
      ) {
        Column(
          modifier = Modifier.padding(20.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text =
                if (uiState.passed) stringResource(R.string.exam_result_passed)
                else stringResource(R.string.exam_result_not_passed, uiState.passPercent),
              style = MaterialTheme.typography.titleMedium,
              color = resultFg,
              modifier = Modifier.testTag("summary_result_heading"),
            )
            if (uiState.timeExpired) {
              StatusChip(text = stringResource(R.string.exam_time_expired), color = HardAmber)
            }
          }
          Text(
            text =
              stringResource(
                R.string.exam_score,
                uiState.correctCount,
                uiState.questions.size,
                uiState.scorePct,
              ),
            style = MaterialTheme.typography.displayLarge,
            color = TarHeelNavy,
          )
          Text(
            text =
              stringResource(
                if (uiState.attemptSaved) R.string.exam_target_note else R.string.exam_not_saved_note
              ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            if (weakestCategory != null) {
              Button(
                onClick = { onDrillWeakest(weakestCategory.id) },
                modifier =
                  Modifier.weight(1f).heightIn(min = 48.dp).testTag("summary_drill_weakest_button"),
                colors = ButtonDefaults.buttonColors(containerColor = TarHeelNavy),
              ) {
                Text(stringResource(R.string.exam_drill_topic, weakestCategory.shortTitle))
              }
            } else {
              Button(
                onClick = onRetakeSameMode,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("summary_retake_button"),
                colors = ButtonDefaults.buttonColors(containerColor = BrandAccent),
              ) {
                Text(stringResource(R.string.exam_try_again))
              }
            }
            OutlinedButton(
              onClick = onReturnToLobby,
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("summary_done_button"),
            ) {
              Text(stringResource(R.string.exam_done))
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
          text = stringResource(R.string.exam_review_answers),
          style = MaterialTheme.typography.titleMedium,
          color = TarHeelNavy,
        )
        FilterChip(
          selected = uiState.showMissedOnlyInReview,
          onClick = onToggleMissedFilter,
          label = { Text(stringResource(R.string.exam_missed_filter, uiState.missedQuestions.size)) },
        )
      }
    }

    items(reviewList, key = { it.id }) { q -> ReviewItem(q, chosen = uiState.answers[q.id]) }
  }
}

@Composable
private fun ReviewItem(q: QuestionEntity, chosen: Int?) {
  val isRight = chosen == q.correctIndex
  val opts = q.options()
  OutlinedCard(
    shape = MaterialTheme.shapes.medium,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(16.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      q.signType?.let { RoadSignGraphic(signType = it, size = 56.dp, showTextOnBlankShape = false) }
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text =
            stringResource(
              if (isRight) R.string.exam_review_correct else R.string.exam_review_missed,
              q.handbookSection,
            ),
          style = MaterialTheme.typography.labelSmall,
          color = if (isRight) GoodGreen else AgainRed,
        )
        Text(text = q.questionText, style = MaterialTheme.typography.titleSmall)
        if (!isRight) {
          Text(
            text =
              stringResource(
                R.string.exam_you_picked,
                chosen?.let { opts.getOrNull(it) } ?: stringResource(R.string.exam_no_answer),
              ),
            style = MaterialTheme.typography.bodySmall,
            color = AgainRed,
          )
        }
        Text(
          text = stringResource(R.string.exam_answer, opts[q.correctIndex]),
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

@Composable
private fun StatusChip(text: String, color: Color) {
  Surface(
    shape = RoundedCornerShape(50),
    color = color.copy(alpha = 0.12f),
    border = BorderStroke(1.dp, color.copy(alpha = 0.5f)),
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelMedium,
      color = color,
      textAlign = TextAlign.Center,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
    )
  }
}

private fun formatSeconds(totalSec: Int): String =
  String.format(Locale.ROOT, "%02d:%02d", totalSec / 60, totalSec % 60)
