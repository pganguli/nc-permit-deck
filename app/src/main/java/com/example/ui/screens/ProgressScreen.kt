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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.ExamMode
import com.example.model.HandbookCategory
import com.example.ui.theme.AgainRed
import com.example.ui.theme.CarolinaBlue
import com.example.ui.theme.GoodGreen
import com.example.ui.theme.HardAmber
import com.example.ui.theme.TarHeelNavy
import com.example.ui.viewmodel.ProgressUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProgressScreen(
  uiState: ProgressUiState,
  onStudyCategory: (HandbookCategory) -> Unit,
  onDrillCategory: (HandbookCategory) -> Unit,
  onResetProgress: () -> Unit,
  modifier: Modifier = Modifier,
) {
  if (uiState.isLoading) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      CircularProgressIndicator(color = CarolinaBlue)
    }
    return
  }

  var showResetDialog by rememberSaveable { mutableStateOf(false) }
  var selectedCategory by rememberSaveable { mutableStateOf<HandbookCategory?>(null) }
  val selectedCategoryMastery =
    selectedCategory?.let { cat -> uiState.categoryMasteries.firstOrNull { it.category == cat } }
  val formatter = remember { SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()) }

  if (showResetDialog) {
    AlertDialog(
      onDismissRequest = { showResetDialog = false },
      title = { Text("Reset Progress?") },
      text = { Text("Clears flashcard intervals, weak-topic stats, and mock exam history.") },
      confirmButton = {
        Button(
          onClick = {
            showResetDialog = false
            onResetProgress()
          },
          colors = ButtonDefaults.buttonColors(containerColor = AgainRed),
        ) {
          Text("Reset")
        }
      },
      dismissButton = {
        TextButton(onClick = { showResetDialog = false }) { Text("Cancel") }
      },
    )
  }

  selectedCategoryMastery?.let { mastery ->
    ModalBottomSheet(onDismissRequest = { selectedCategory = null }) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          text = mastery.category.title,
          style = MaterialTheme.typography.headlineSmall,
          color = TarHeelNavy,
        )
        Text(
          text =
            "${mastery.category.handbookChapter} • Mastered ${mastery.masteredCards}/${mastery.totalCards}",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Button(
          onClick = {
            val cat = mastery.category
            selectedCategory = null
            onStudyCategory(cat)
          },
          modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
          colors = ButtonDefaults.buttonColors(containerColor = CarolinaBlue),
        ) {
          Text("Study Flashcards")
        }
        OutlinedButton(
          onClick = {
            val cat = mastery.category
            selectedCategory = null
            onDrillCategory(cat)
          },
          modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
        ) {
          Text("Take 10-Question Drill")
        }
        Spacer(modifier = Modifier.height(20.dp))
      }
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
          text = "Progress",
          style = MaterialTheme.typography.headlineLarge,
          color = TarHeelNavy,
        )
        Text(
          text = "Tap any topic below to review cards or drill weak areas.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    // Clean 3-Metric Summary Card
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
            value = uiState.overallAccuracyPct?.let { "$it%" } ?: "--",
            label = "Accuracy",
          )
          StatColumn(
            value = "${uiState.totalReviewed}/${uiState.totalCards}",
            label = "Studied",
          )
          StatColumn(
            value = "${uiState.weakTopicCount}",
            label = "Weak Topics",
            highlight = uiState.weakTopicCount > 0,
          )
        }
      }
    }

    // Grouped Topic Breakdown (no repetitive per-row button clutter)
    item {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "Topics (Weakest First)",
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
              if (index > 0) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
              }
              Column(
                modifier =
                  Modifier.fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { selectedCategory = mastery.category }
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .testTag("progress_category_${mastery.category.name}"),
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
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                  ) {
                    Text(
                      text =
                        when {
                          mastery.needsAttention ->
                            "Needs focus (${mastery.accuracyPct ?: mastery.masteryPct}%)"
                          mastery.accuracyPct != null -> "${mastery.accuracyPct}%"
                          else -> "${mastery.masteryPct}%"
                        },
                      style = MaterialTheme.typography.labelMedium,
                      color =
                        when {
                          mastery.needsAttention -> HardAmber
                          mastery.masteryPct >= 80 -> GoodGreen
                          else -> CarolinaBlue
                        },
                    )
                    Icon(
                      imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                      contentDescription = "Options for ${mastery.category.title}",
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
                LinearProgressIndicator(
                  progress = { mastery.masteryPct / 100f },
                  modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                  color =
                    when {
                      mastery.needsAttention -> HardAmber
                      mastery.masteryPct >= 80 -> GoodGreen
                      else -> CarolinaBlue
                    },
                  trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
              }
            }
          }
        }
      }
    }

    // Recent Mock Exams
    item {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "Recent Mock Exams",
          style = MaterialTheme.typography.titleMedium,
          color = TarHeelNavy,
        )

        if (uiState.examAttempts.isEmpty()) {
          Text(
            text = "No mock exams completed yet.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          OutlinedCard(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            colors =
              CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
          ) {
            Column {
              uiState.examAttempts.take(5).forEachIndexed { index, attempt ->
                if (index > 0) {
                  HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                }
                val pct =
                  if (attempt.totalQuestions > 0) (attempt.correctCount * 100) / attempt.totalQuestions
                  else 0
                val passed =
                  attempt.totalQuestions > 0 && (attempt.correctCount * 100) >= (attempt.totalQuestions * 80)
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text =
                        when (attempt.mode) {
                          ExamMode.OFFICIAL_25 -> "Official 25-Q Exam"
                          ExamMode.WEAK_TOPIC_DRILL -> "Weak-Topic Drill"
                          ExamMode.CATEGORY_DRILL ->
                            "Drill: ${attempt.categoryFilter?.shortTitle ?: "Topic"}"
                        },
                      style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                      text = formatter.format(Date(attempt.timestamp)),
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  Text(
                    text = "${attempt.correctCount}/${attempt.totalQuestions} ($pct%)",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (passed) GoodGreen else AgainRed,
                    fontWeight = FontWeight.Bold,
                  )
                }
              }
            }
          }
        }
      }
    }

    item {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        TextButton(
          onClick = { showResetDialog = true },
          modifier = Modifier.heightIn(min = 48.dp).testTag("reset_progress_button"),
        ) {
          Text("Reset All Progress", color = AgainRed)
        }
      }
    }
  }
}

@Composable
private fun StatColumn(
  value: String,
  label: String,
  highlight: Boolean = false,
) {
  Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Text(
      text = value,
      style = MaterialTheme.typography.headlineSmall,
      color = if (highlight) HardAmber else TarHeelNavy,
      fontWeight = FontWeight.Bold,
    )
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}
