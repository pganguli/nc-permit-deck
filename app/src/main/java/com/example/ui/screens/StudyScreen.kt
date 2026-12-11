package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.model.AnkiRating
import com.example.model.HandbookCategory
import com.example.ui.components.RoadSignGraphic
import com.example.ui.theme.AgainRed
import com.example.ui.theme.AgainRedBg
import com.example.ui.theme.CarolinaBlue
import com.example.ui.theme.CarolinaBlueContainer
import com.example.ui.theme.EasySky
import com.example.ui.theme.EasySkyBg
import com.example.ui.theme.GoodGreen
import com.example.ui.theme.GoodGreenBg
import com.example.ui.theme.HardAmber
import com.example.ui.theme.HardAmberBg
import com.example.ui.theme.TarHeelNavy
import com.example.ui.viewmodel.StudyUiState

@Composable
fun StudyScreen(
  uiState: StudyUiState,
  onSelectCategory: (HandbookCategory?) -> Unit,
  onFlipCard: () -> Unit,
  onRateCard: (AnkiRating) -> Unit,
  onStudyAhead: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var showTopicMenu by rememberSaveable { mutableStateOf(false) }

  Column(
    modifier = modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 14.dp),
  ) {
    // Minimal Single-Row Header: Topic Dropdown + Card Counter
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box {
        Surface(
          onClick = { showTopicMenu = true },
          shape = RoundedCornerShape(50),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier.heightIn(min = 48.dp).testTag("study_topic_selector"),
        ) {
          Row(
            modifier = Modifier.padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = uiState.selectedCategory?.shortTitle ?: "All Due Topics",
              style = MaterialTheme.typography.labelLarge,
              color = TarHeelNavy,
            )
            Icon(
              imageVector = Icons.Filled.ArrowDropDown,
              contentDescription = "Choose topic",
              tint = TarHeelNavy,
            )
          }
        }
        DropdownMenu(
          expanded = showTopicMenu,
          onDismissRequest = { showTopicMenu = false },
        ) {
          DropdownMenuItem(
            text = { Text("All Due Topics") },
            onClick = {
              showTopicMenu = false
              onSelectCategory(null)
            },
          )
          HandbookCategory.entries.forEach { cat ->
            DropdownMenuItem(
              text = { Text(cat.title) },
              onClick = {
                showTopicMenu = false
                onSelectCategory(cat)
              },
            )
          }
        }
      }

      if (!uiState.isSessionComplete && uiState.queue.isNotEmpty()) {
        Text(
          text = "${uiState.currentIndex + 1} / ${uiState.queue.size}",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    Spacer(modifier = Modifier.height(10.dp))

    when {
      uiState.isLoading -> {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          CircularProgressIndicator(color = CarolinaBlue)
        }
      }

      uiState.isSessionComplete || uiState.currentCard == null -> {
        SessionCompleteView(
          reviewedCount = uiState.reviewedInSession,
          category = uiState.selectedCategory,
          onStudyAhead = onStudyAhead,
          onResetFilter = { onSelectCategory(null) },
        )
      }

      else -> {
        val item = uiState.currentCard!!
        val previews = uiState.intervalPreviews()
        val progressFraction =
          (uiState.currentIndex.toFloat() / uiState.queue.size.coerceAtLeast(1)).coerceIn(0f, 1f)

        LinearProgressIndicator(
          progress = { progressFraction },
          modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
          color = CarolinaBlue,
          trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Spacious, Clean Flashcard
        val cardScrollState = rememberScrollState()
        LaunchedEffect(uiState.currentIndex, item.question.id) {
          cardScrollState.scrollTo(0)
        }
        OutlinedCard(
          modifier =
            Modifier.fillMaxWidth()
              .weight(1f)
              .clickable { onFlipCard() }
              .testTag("anki_flashcard"),
          shape = MaterialTheme.shapes.extraLarge,
          colors = OutlinedCardDefaults(),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
          Column(
            modifier =
              Modifier.fillMaxSize()
                .verticalScroll(cardScrollState)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
          ) {
            Text(
              text = item.question.handbookSection,
              style = MaterialTheme.typography.labelMedium,
              color = CarolinaBlue,
            )

            item.question.signType?.let { sign ->
              Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                contentAlignment = Alignment.Center,
              ) {
                RoadSignGraphic(
                  signType = sign,
                  size = 120.dp,
                  showTextOnBlankShape = false,
                )
              }
            }

            Text(
              text = item.question.flashcardPrompt,
              style = MaterialTheme.typography.headlineSmall,
              color = MaterialTheme.colorScheme.onSurface,
            )

            AnimatedVisibility(
              visible = uiState.isFlipped,
              enter = fadeIn(),
              exit = fadeOut(),
            ) {
              Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                Surface(
                  color = CarolinaBlueContainer.copy(alpha = 0.55f),
                  shape = MaterialTheme.shapes.medium,
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Text(
                    text = item.question.flashcardAnswer,
                    style = MaterialTheme.typography.titleMedium,
                    color = TarHeelNavy,
                    modifier = Modifier.padding(16.dp),
                  )
                }
                Text(
                  text = item.question.explanation,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (!uiState.isFlipped) {
          Button(
            onClick = onFlipCard,
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 54.dp)
                .testTag("flip_card_button"),
            colors = ButtonDefaults.buttonColors(containerColor = TarHeelNavy),
            shape = MaterialTheme.shapes.medium,
          ) {
            Text(
              text = "Show Answer",
              style = MaterialTheme.typography.titleMedium,
            )
          }
        } else {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            AnkiRatingButton(
              label = "Again",
              interval = previews[AnkiRating.AGAIN] ?: "<1m",
              containerColor = AgainRedBg,
              contentColor = AgainRed,
              onClick = { onRateCard(AnkiRating.AGAIN) },
              modifier = Modifier.weight(1f).testTag("anki_again_button"),
            )
            AnkiRatingButton(
              label = "Hard",
              interval = previews[AnkiRating.HARD] ?: "12h",
              containerColor = HardAmberBg,
              contentColor = HardAmber,
              onClick = { onRateCard(AnkiRating.HARD) },
              modifier = Modifier.weight(1f).testTag("anki_hard_button"),
            )
            AnkiRatingButton(
              label = "Good",
              interval = previews[AnkiRating.GOOD] ?: "1d",
              containerColor = GoodGreenBg,
              contentColor = GoodGreen,
              onClick = { onRateCard(AnkiRating.GOOD) },
              modifier = Modifier.weight(1f).testTag("anki_good_button"),
            )
            AnkiRatingButton(
              label = "Easy",
              interval = previews[AnkiRating.EASY] ?: "4d",
              containerColor = EasySkyBg,
              contentColor = EasySky,
              onClick = { onRateCard(AnkiRating.EASY) },
              modifier = Modifier.weight(1f).testTag("anki_easy_button"),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun OutlinedCardDefaults() =
  androidx.compose.material3.CardDefaults.outlinedCardColors(
    containerColor = MaterialTheme.colorScheme.surface
  )

@Composable
private fun AnkiRatingButton(
  label: String,
  interval: String,
  containerColor: Color,
  contentColor: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    onClick = onClick,
    modifier = modifier.heightIn(min = 56.dp),
    shape = RoundedCornerShape(14.dp),
    color = containerColor,
    border = BorderStroke(1.dp, contentColor.copy(alpha = 0.25f)),
  ) {
    Column(
      modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = contentColor,
        fontWeight = FontWeight.Bold,
      )
      Text(
        text = interval,
        style = MaterialTheme.typography.labelSmall,
        color = contentColor.copy(alpha = 0.85f),
      )
    }
  }
}

@Composable
private fun SessionCompleteView(
  reviewedCount: Int,
  category: HandbookCategory?,
  onStudyAhead: () -> Unit,
  onResetFilter: () -> Unit,
) {
  Box(
    modifier = Modifier.fillMaxSize().padding(12.dp),
    contentAlignment = Alignment.Center,
  ) {
    OutlinedCard(
      shape = MaterialTheme.shapes.extraLarge,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      colors = OutlinedCardDefaults(),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.CheckCircle,
          contentDescription = "Deck complete",
          tint = GoodGreen,
          modifier = Modifier.size(52.dp),
        )
        Text(
          text = if (reviewedCount > 0) "Session Complete" else "All Caught Up",
          style = MaterialTheme.typography.headlineMedium,
          color = TarHeelNavy,
          textAlign = TextAlign.Center,
        )
        Text(
          text =
            if (reviewedCount > 0) "You reviewed $reviewedCount cards in this session."
            else "No due cards left in ${category?.title ?: "your deck"} right now.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Button(
          onClick = onStudyAhead,
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("study_ahead_button"),
          colors = ButtonDefaults.buttonColors(containerColor = CarolinaBlue),
        ) {
          Icon(imageVector = Icons.Filled.Refresh, contentDescription = null)
          Text("  Practice All Cards")
        }
        if (category != null) {
          Button(
            onClick = onResetFilter,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = TarHeelNavy),
          ) {
            Text("Back to All Topics")
          }
        }
      }
    }
  }
}
