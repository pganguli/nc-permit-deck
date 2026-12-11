package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Traffic
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.HandbookCategory
import com.example.ui.theme.CarolinaBlue
import com.example.ui.theme.CarolinaBlueContainer
import com.example.ui.theme.GoodGreen
import com.example.ui.theme.HardAmber
import com.example.ui.theme.HardAmberBg
import com.example.ui.theme.PureWhite
import com.example.ui.theme.TarHeelNavy
import com.example.ui.viewmodel.HomeUiState

@Composable
fun HomeScreen(
  uiState: HomeUiState,
  onStartStudy: (HandbookCategory?) -> Unit,
  onStartOfficialExam: () -> Unit,
  onStartWeakDrill: (HandbookCategory?) -> Unit,
  onOpenSignsGuide: () -> Unit,
  modifier: Modifier = Modifier,
) {
  if (uiState.isLoading) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      CircularProgressIndicator(color = CarolinaBlue)
    }
    return
  }

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
    verticalArrangement = Arrangement.spacedBy(20.dp),
  ) {
    // Clean Editorial Header + Readiness Ring
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = "NC Permit Deck",
            style = MaterialTheme.typography.headlineLarge,
            color = TarHeelNavy,
          )
          Text(
            text = "${uiState.masteredCardsCount} of ${uiState.totalCards} handbook rules mastered",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Spacer(modifier = Modifier.width(16.dp))
        ReadinessRing(readinessPct = uiState.overallReadinessPct)
      }
    }

    // Primary Action Card — Simple 2-button choice
    item {
      Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
      ) {
        Column(
          modifier = Modifier.padding(20.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(
            text =
              if (uiState.dueCardsCount > 0) "${uiState.dueCardsCount} flashcards ready for review"
              else "You're caught up on today's reviews",
            style = MaterialTheme.typography.titleMedium,
            color = TarHeelNavy,
          )
          Button(
            onClick = { onStartStudy(null) },
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 52.dp)
                .testTag("start_due_study_button"),
            colors = ButtonDefaults.buttonColors(containerColor = CarolinaBlue),
            shape = MaterialTheme.shapes.medium,
          ) {
            Icon(Icons.Filled.Style, contentDescription = null, modifier = Modifier.size(18.dp))
            Text("  Study Flashcards", fontWeight = FontWeight.SemiBold)
          }
          OutlinedButton(
            onClick = onStartOfficialExam,
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 50.dp)
                .testTag("start_official_exam_button"),
            border = BorderStroke(1.dp, TarHeelNavy.copy(alpha = 0.35f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = TarHeelNavy),
            shape = MaterialTheme.shapes.medium,
          ) {
            Icon(Icons.Filled.Quiz, contentDescription = null, modifier = Modifier.size(18.dp))
            Text("  Take 25-Question Mock Exam", fontWeight = FontWeight.SemiBold)
          }
        }
      }
    }

    // Single Weakest Topic Callout (only shown cleanly as 1 compact row)
    val topWeak = uiState.weakestCategories.firstOrNull { it.needsAttention }
    if (topWeak != null) {
      item {
        Surface(
          modifier =
            Modifier.fillMaxWidth()
              .heightIn(min = 48.dp)
              .clickable { onStartWeakDrill(topWeak.category) }
              .testTag("drill_weak_topics_button"),
          shape = MaterialTheme.shapes.medium,
          color = HardAmberBg,
          border = BorderStroke(1.dp, HardAmber.copy(alpha = 0.35f)),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(
                text = "NEEDS FOCUS • ${topWeak.accuracyPct ?: topWeak.masteryPct}%",
                style = MaterialTheme.typography.labelSmall,
                color = HardAmber,
              )
              Text(
                text = topWeak.category.title,
                style = MaterialTheme.typography.titleSmall,
                color = TarHeelNavy,
              )
            }
            Text(
              text = "Drill 10 Qs",
              style = MaterialTheme.typography.labelLarge,
              color = TarHeelNavy,
            )
            Icon(
              imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
              contentDescription = null,
              tint = TarHeelNavy,
            )
          }
        }
      }
    }

    // Grouped Handbook Topics & Signs List (1 calm container instead of 9 separate cards)
    item {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "Study by Handbook Topic",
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
            // Signs Reference Row
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .heightIn(min = 48.dp)
                  .clickable { onOpenSignsGuide() }
                  .padding(horizontal = 16.dp, vertical = 14.dp)
                  .testTag("open_signs_guide_card"),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Surface(
                  color = CarolinaBlueContainer,
                  shape = RoundedCornerShape(10.dp),
                  modifier = Modifier.size(36.dp),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(
                      imageVector = Icons.Filled.Traffic,
                      contentDescription = null,
                      tint = TarHeelNavy,
                      modifier = Modifier.size(20.dp),
                    )
                  }
                }
                Column {
                  Text(
                    text = "Road Signs & Key Numbers",
                    style = MaterialTheme.typography.titleSmall,
                    color = TarHeelNavy,
                  )
                  Text(
                    text = "Visual sign guide & quick facts",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
              Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Open signs guide",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }

            uiState.categoryMasteries.forEach { mastery ->
              HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f))
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { onStartStudy(mastery.category) }
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .testTag("home_category_${mastery.category.name}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = mastery.category.title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    text = mastery.category.handbookChapter,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Text(
                    text = "${mastery.dueCards} due",
                    style = MaterialTheme.typography.labelMedium,
                    color = CarolinaBlue,
                  )
                  Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Study ${mastery.category.title}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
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
private fun ReadinessRing(readinessPct: Int) {
  Box(modifier = Modifier.size(64.dp), contentAlignment = Alignment.Center) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val stroke = 6.dp.toPx()
      drawArc(
        color = CarolinaBlueContainer,
        startAngle = 0f,
        sweepAngle = 360f,
        useCenter = false,
        style = Stroke(width = stroke, cap = StrokeCap.Round),
      )
      drawArc(
        color = if (readinessPct >= 80) GoodGreen else CarolinaBlue,
        startAngle = -90f,
        sweepAngle = (readinessPct / 100f) * 360f,
        useCenter = false,
        style = Stroke(width = stroke, cap = StrokeCap.Round),
      )
    }
    Text(
      text = "$readinessPct%",
      style = MaterialTheme.typography.labelLarge,
      color = TarHeelNavy,
      fontWeight = FontWeight.Bold,
    )
  }
}
