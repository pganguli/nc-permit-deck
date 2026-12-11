package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.ExamAttemptEntity
import com.example.domain.isPassingScore
import com.example.domain.scorePercent
import com.example.model.CategoryMastery
import com.example.model.ExamMode
import com.example.model.HandbookCategory
import com.example.ui.theme.AgainRed
import com.example.ui.theme.BrandAccent
import com.example.ui.theme.GoodGreen
import com.example.ui.theme.HardAmber
import com.example.ui.theme.TarHeelNavy
import com.example.ui.viewmodel.AnkiExportState
import com.example.ui.viewmodel.ProgressUiState
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProgressScreen(
  uiState: ProgressUiState,
  onStudyCategory: (HandbookCategory) -> Unit,
  onDrillCategory: (HandbookCategory) -> Unit,
  onResetProgress: () -> Unit,
  modifier: Modifier = Modifier,
  exportState: AnkiExportState = AnkiExportState.Idle,
  onExportToAnki: (() -> Unit)? = null,
) {
  // Hoisted above the loading early-return so dialog/sheet state survives a reload.
  var showResetDialog by rememberSaveable { mutableStateOf(false) }
  var selectedCategoryId by rememberSaveable { mutableStateOf<String?>(null) }
  val formatter = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }

  if (uiState.isLoading) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      CircularProgressIndicator(color = BrandAccent)
    }
    return
  }

  if (showResetDialog) {
    AlertDialog(
      onDismissRequest = { showResetDialog = false },
      title = { Text(stringResource(R.string.progress_reset_title)) },
      text = { Text(stringResource(R.string.progress_reset_body)) },
      confirmButton = {
        Button(
          onClick = {
            showResetDialog = false
            onResetProgress()
          },
          colors = ButtonDefaults.buttonColors(containerColor = AgainRed),
        ) {
          Text(stringResource(R.string.progress_reset_confirm))
        }
      },
      dismissButton = {
        TextButton(onClick = { showResetDialog = false }) { Text(stringResource(R.string.action_cancel)) }
      },
    )
  }

  selectedCategoryId
    ?.let { id -> uiState.categoryMasteries.firstOrNull { it.category.id == id } }
    ?.let { mastery ->
      ModalBottomSheet(onDismissRequest = { selectedCategoryId = null }) {
        CategorySheet(
          mastery = mastery,
          onStudy = {
            selectedCategoryId = null
            onStudyCategory(mastery.category)
          },
          onDrill = {
            selectedCategoryId = null
            onDrillCategory(mastery.category)
          },
        )
      }
    }

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(20.dp),
    verticalArrangement = Arrangement.spacedBy(20.dp),
  ) {
    item {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = stringResource(R.string.progress_title),
          style = MaterialTheme.typography.headlineLarge,
          color = TarHeelNavy,
        )
        Text(
          text = stringResource(R.string.progress_subtitle),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    item {
      OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp, horizontal = 12.dp),
          horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
          StatColumn(
            value = uiState.overallAccuracyPct?.let { "$it%" } ?: "—",
            label = stringResource(R.string.progress_stat_accuracy),
          )
          StatColumn(
            value = "${uiState.totalReviewed}/${uiState.totalCards}",
            label = stringResource(R.string.progress_stat_studied),
          )
          StatColumn(
            value = "${uiState.weakTopicCount}",
            label = stringResource(R.string.progress_stat_weak),
            highlight = uiState.weakTopicCount > 0,
          )
        }
      }
    }

    item {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = stringResource(R.string.progress_topics_title),
          style = MaterialTheme.typography.titleMedium,
          color = TarHeelNavy,
        )
        OutlinedCard(
          modifier = Modifier.fillMaxWidth(),
          shape = MaterialTheme.shapes.large,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
          Column {
            uiState.categoryMasteries.forEachIndexed { index, mastery ->
              if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
              TopicRow(mastery, uiState.passPercent) { selectedCategoryId = mastery.category.id }
            }
          }
        }
      }
    }

    item {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = stringResource(R.string.progress_recent_title),
          style = MaterialTheme.typography.titleMedium,
          color = TarHeelNavy,
        )
        if (uiState.examAttempts.isEmpty()) {
          Text(
            text = stringResource(R.string.progress_no_exams),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          OutlinedCard(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
          ) {
            Column {
              uiState.examAttempts.take(5).forEachIndexed { index, attempt ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                AttemptRow(
                  attempt = attempt,
                  dateText = formatter.format(Date(attempt.timestamp)),
                  passPercent = uiState.passPercent,
                  topicTitle = uiState.categoriesById[attempt.categoryFilter]?.shortTitle,
                )
              }
            }
          }
        }
      }
    }

    if (onExportToAnki != null) {
      item { AnkiExportCard(exportState = exportState, onExport = onExportToAnki) }
    }

    item {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        TextButton(
          onClick = { showResetDialog = true },
          modifier = Modifier.heightIn(min = 48.dp).testTag("reset_progress_button"),
        ) {
          Text(stringResource(R.string.progress_reset_all), color = AgainRed)
        }
      }
    }
  }
}

@Composable
private fun AnkiExportCard(exportState: AnkiExportState, onExport: () -> Unit) {
  OutlinedCard(
    modifier = Modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.large,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Text(
        text = stringResource(R.string.progress_export_title),
        style = MaterialTheme.typography.titleMedium,
        color = TarHeelNavy,
      )
      Text(
        text = stringResource(R.string.progress_export_body),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (exportState == AnkiExportState.Failed) {
        Text(
          text = stringResource(R.string.progress_export_failed),
          style = MaterialTheme.typography.bodySmall,
          color = AgainRed,
        )
      }
      OutlinedButton(
        onClick = onExport,
        enabled = exportState != AnkiExportState.Working,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("export_anki_button"),
      ) {
        Text(
          stringResource(
            if (exportState == AnkiExportState.Working) R.string.progress_export_working
            else R.string.progress_export_action
          )
        )
      }
    }
  }
}

@Composable
private fun CategorySheet(mastery: CategoryMastery, onStudy: () -> Unit, onDrill: () -> Unit) {
  Column(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text(text = mastery.category.title, style = MaterialTheme.typography.headlineSmall, color = TarHeelNavy)
    Text(
      text =
        stringResource(
          R.string.progress_sheet_summary,
          mastery.category.source,
          mastery.masteredCards,
          mastery.totalCards,
        ),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.height(4.dp))
    Button(
      onClick = onStudy,
      modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
      colors = ButtonDefaults.buttonColors(containerColor = BrandAccent),
    ) {
      Text(stringResource(R.string.home_study_flashcards))
    }
    OutlinedButton(onClick = onDrill, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) {
      Text(stringResource(R.string.progress_take_drill))
    }
    Spacer(modifier = Modifier.height(20.dp))
  }
}

@Composable
private fun TopicRow(mastery: CategoryMastery, passPercent: Int, onClick: () -> Unit) {
  val color =
    when {
      mastery.needsAttention -> HardAmber
      mastery.masteryPct >= passPercent -> GoodGreen
      else -> BrandAccent
    }
  Column(
    modifier =
      Modifier.fillMaxWidth()
        .heightIn(min = 48.dp)
        .clickable(onClick = onClick)
        .padding(horizontal = 16.dp, vertical = 14.dp)
        .testTag("progress_category_${mastery.category.id}"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = mastery.category.title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.weight(1f),
      )
      Text(
        text =
          when {
            mastery.needsAttention ->
              stringResource(R.string.progress_needs_focus, mastery.accuracyPct ?: mastery.masteryPct)
            mastery.accuracyPct != null -> stringResource(R.string.progress_exam_accuracy, mastery.accuracyPct)
            else -> stringResource(R.string.progress_memory, mastery.masteryPct)
          },
        style = MaterialTheme.typography.labelMedium,
        color = color,
      )
      Icon(
        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    LinearProgressIndicator(
      progress = { mastery.masteryPct / 100f },
      modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
      color = color,
      trackColor = MaterialTheme.colorScheme.surfaceVariant,
    )
  }
}

@Composable
private fun AttemptRow(
  attempt: ExamAttemptEntity,
  dateText: String,
  passPercent: Int,
  /** Short title of the drilled topic, for topic drills. */
  topicTitle: String?,
) {
  val pct = scorePercent(attempt.correctCount, attempt.totalQuestions)
  val passed = isPassingScore(attempt.correctCount, attempt.totalQuestions, passPercent)
  Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text =
          when (attempt.mode) {
            ExamMode.OFFICIAL_25 -> stringResource(R.string.mode_knowledge_test)
            ExamMode.SIGNS_TEST -> stringResource(R.string.mode_signs_test)
            ExamMode.WEAK_TOPIC_DRILL -> stringResource(R.string.mode_weak_drill)
            ExamMode.CATEGORY_DRILL ->
              stringResource(
                R.string.mode_topic_drill,
                topicTitle ?: stringResource(R.string.mode_topic_fallback),
              )
          },
        style = MaterialTheme.typography.titleSmall,
      )
      Text(
        text =
          if (attempt.answeredCount < attempt.totalQuestions)
            stringResource(R.string.progress_attempt_partial, dateText, attempt.answeredCount, attempt.totalQuestions)
          else dateText,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Text(
      text = stringResource(R.string.exam_score, attempt.correctCount, attempt.totalQuestions, pct),
      style = MaterialTheme.typography.labelLarge,
      color = if (passed) GoodGreen else AgainRed,
      fontWeight = FontWeight.Bold,
    )
  }
}

@Composable
private fun StatColumn(value: String, label: String, highlight: Boolean = false) {
  Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Text(
      text = value,
      style = MaterialTheme.typography.headlineSmall,
      color = if (highlight) HardAmber else TarHeelNavy,
      fontWeight = FontWeight.Bold,
    )
    Text(text = label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
  }
}
