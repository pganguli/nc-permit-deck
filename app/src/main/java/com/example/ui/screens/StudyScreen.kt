package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.IntervalPreview
import com.example.domain.NEW_CARDS_PER_DAY
import com.example.model.AnkiRating
import com.example.model.HandbookCategory
import com.example.ui.components.RoadSignGraphic
import com.example.ui.theme.AgainRed
import com.example.ui.theme.AgainRedBg
import com.example.ui.theme.BrandAccent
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
  onLearnMoreNew: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 14.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      TopicSelector(
        categories = uiState.categories,
        selected = uiState.selectedCategory,
        onSelect = onSelectCategory,
      )
      if (!uiState.isSessionComplete && uiState.queue.isNotEmpty()) {
        Text(
          text = stringResource(R.string.study_position, uiState.currentIndex + 1, uiState.queue.size),
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    Spacer(modifier = Modifier.height(10.dp))

    val currentCard = uiState.currentCard
    when {
      uiState.isLoading -> {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          CircularProgressIndicator(color = BrandAccent)
        }
      }

      uiState.isSessionComplete || currentCard == null -> {
        SessionCompleteView(
          reviewedCount = uiState.reviewedInSession,
          newCardsHeldBack = uiState.newCardsHeldBack,
          category = uiState.selectedCategory,
          onStudyAhead = onStudyAhead,
          onLearnMoreNew = onLearnMoreNew,
          onResetFilter = { onSelectCategory(null) },
        )
      }

      else -> {
        val progressFraction =
          (uiState.currentIndex.toFloat() / uiState.queue.size.coerceAtLeast(1)).coerceIn(0f, 1f)
        LinearProgressIndicator(
          progress = { progressFraction },
          modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
          color = BrandAccent,
          trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
        if (uiState.includeAheadMode) {
          Text(
            text = stringResource(R.string.study_practice_mode_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
          )
        }

        Spacer(modifier = Modifier.height(16.dp))

        val cardScrollState = rememberScrollState()
        LaunchedEffect(uiState.currentIndex, currentCard.question.id) { cardScrollState.scrollTo(0) }
        OutlinedCard(
          onClick = onFlipCard,
          modifier = Modifier.fillMaxWidth().weight(1f).testTag("anki_flashcard"),
          shape = MaterialTheme.shapes.extraLarge,
          colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
          Column(
            modifier = Modifier.fillMaxSize().verticalScroll(cardScrollState).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
          ) {
            Text(
              text = currentCard.question.handbookSection,
              style = MaterialTheme.typography.labelMedium,
              color = BrandAccent,
            )
            currentCard.question.signType?.let { sign ->
              Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                contentAlignment = Alignment.Center,
              ) {
                RoadSignGraphic(signType = sign, size = 120.dp, showTextOnBlankShape = false)
              }
            }
            Text(
              text = currentCard.question.flashcardPrompt,
              style = MaterialTheme.typography.headlineSmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
            // Keyed per card: otherwise moving to the next card fades this out while it already
            // shows the next card's answer.
            key(uiState.currentIndex, currentCard.question.id) {
              AnimatedVisibility(visible = uiState.isFlipped, enter = fadeIn(), exit = fadeOut()) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                  HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                  Surface(
                    color = CarolinaBlueContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    Text(
                      text = currentCard.question.flashcardAnswer,
                      style = MaterialTheme.typography.titleMedium,
                      color = TarHeelNavy,
                      modifier = Modifier.padding(16.dp),
                    )
                  }
                  Text(
                    text = currentCard.question.explanation,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (!uiState.isFlipped) {
          Button(
            onClick = onFlipCard,
            modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp).testTag("flip_card_button"),
            colors = ButtonDefaults.buttonColors(containerColor = TarHeelNavy),
            shape = MaterialTheme.shapes.medium,
          ) {
            Text(text = stringResource(R.string.study_show_answer), style = MaterialTheme.typography.titleMedium)
          }
        } else {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AnkiRating.entries.forEach { rating ->
              val (container, content) = rating.colors()
              AnkiRatingButton(
                label = rating.label(),
                interval = uiState.intervalPreviews[rating]?.let { formatPreview(it) }.orEmpty(),
                containerColor = container,
                contentColor = content,
                onClick = { onRateCard(rating) },
                modifier = Modifier.weight(1f).testTag("anki_${rating.name.lowercase()}_button"),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun TopicSelector(
  categories: List<HandbookCategory>,
  selected: HandbookCategory?,
  onSelect: (HandbookCategory?) -> Unit,
) {
  var expanded by rememberSaveable { mutableStateOf(false) }
  Box {
    Surface(
      onClick = { expanded = true },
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
          text = selected?.shortTitle ?: stringResource(R.string.study_all_topics),
          style = MaterialTheme.typography.labelLarge,
          color = TarHeelNavy,
        )
        Icon(
          imageVector = Icons.Filled.ArrowDropDown,
          contentDescription = stringResource(R.string.study_choose_topic),
          tint = TarHeelNavy,
        )
      }
    }
    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
      DropdownMenuItem(
        text = { Text(stringResource(R.string.study_all_topics)) },
        onClick = {
          expanded = false
          onSelect(null)
        },
      )
      categories.forEach { cat ->
        DropdownMenuItem(
          text = { Text(cat.title) },
          onClick = {
            expanded = false
            onSelect(cat)
          },
        )
      }
    }
  }
}

@Composable
private fun AnkiRating.label(): String =
  stringResource(
    when (this) {
      AnkiRating.AGAIN -> R.string.rating_again
      AnkiRating.HARD -> R.string.rating_hard
      AnkiRating.GOOD -> R.string.rating_good
      AnkiRating.EASY -> R.string.rating_easy
    }
  )

@Composable
private fun AnkiRating.colors(): Pair<Color, Color> =
  when (this) {
    AnkiRating.AGAIN -> AgainRedBg to AgainRed
    AnkiRating.HARD -> HardAmberBg to HardAmber
    AnkiRating.GOOD -> GoodGreenBg to GoodGreen
    AnkiRating.EASY -> EasySkyBg to EasySky
  }

@Composable
private fun formatPreview(preview: IntervalPreview): String =
  when (preview) {
    IntervalPreview.LaterThisSession -> stringResource(R.string.interval_this_session)
    is IntervalPreview.Hours -> stringResource(R.string.interval_hours, preview.hours)
    is IntervalPreview.Days -> stringResource(R.string.interval_days, preview.days)
    is IntervalPreview.Months -> stringResource(R.string.interval_months, preview.months)
  }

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
    border = BorderStroke(1.dp, contentColor.copy(alpha = 0.4f)),
  ) {
    Column(
      modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      Text(text = label, style = MaterialTheme.typography.labelLarge, color = contentColor, fontWeight = FontWeight.Bold)
      Text(text = interval, style = MaterialTheme.typography.labelSmall, color = contentColor, textAlign = TextAlign.Center)
    }
  }
}

@Composable
private fun SessionCompleteView(
  reviewedCount: Int,
  newCardsHeldBack: Int,
  category: HandbookCategory?,
  onStudyAhead: () -> Unit,
  onLearnMoreNew: () -> Unit,
  onResetFilter: () -> Unit,
) {
  Box(modifier = Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.Center) {
    OutlinedCard(
      shape = MaterialTheme.shapes.extraLarge,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.CheckCircle,
          contentDescription = null,
          tint = GoodGreen,
          modifier = Modifier.size(52.dp),
        )
        Text(
          text =
            stringResource(if (reviewedCount > 0) R.string.study_session_complete else R.string.study_all_caught_up),
          style = MaterialTheme.typography.headlineMedium,
          color = TarHeelNavy,
          textAlign = TextAlign.Center,
        )
        Text(
          text =
            if (reviewedCount > 0)
              pluralStringResource(R.plurals.study_reviewed_count, reviewedCount, reviewedCount)
            else
              stringResource(
                R.string.study_nothing_due,
                category?.title ?: stringResource(R.string.study_your_deck),
              ),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )
        if (newCardsHeldBack > 0) {
          Text(
            text =
              pluralStringResource(
                R.plurals.study_new_limit_reached,
                newCardsHeldBack,
                NEW_CARDS_PER_DAY,
                newCardsHeldBack,
              ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag("study_new_limit_note"),
          )
        }
        Spacer(modifier = Modifier.height(6.dp))
        if (newCardsHeldBack > 0) {
          val batch = minOf(newCardsHeldBack, NEW_CARDS_PER_DAY)
          Button(
            onClick = onLearnMoreNew,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("study_learn_more_button"),
            colors = ButtonDefaults.buttonColors(containerColor = BrandAccent),
          ) {
            Text(pluralStringResource(R.plurals.study_learn_more, batch, batch))
          }
        }
        val practiceAllContent: @Composable RowScope.() -> Unit = {
          Icon(imageVector = Icons.Filled.Refresh, contentDescription = null)
          Spacer(Modifier.width(8.dp))
          Text(stringResource(R.string.study_practice_all))
        }
        val practiceAllModifier =
          Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("study_ahead_button")
        // "Learn more" is the main study-ahead action when new cards are waiting; cramming every
        // card is secondary then.
        if (newCardsHeldBack > 0) {
          OutlinedButton(onClick = onStudyAhead, modifier = practiceAllModifier, content = practiceAllContent)
        } else {
          Button(
            onClick = onStudyAhead,
            modifier = practiceAllModifier,
            colors = ButtonDefaults.buttonColors(containerColor = BrandAccent),
            content = practiceAllContent,
          )
        }
        if (category != null) {
          OutlinedButton(onClick = onResetFilter, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(stringResource(R.string.study_back_to_all))
          }
        }
      }
    }
  }
}
