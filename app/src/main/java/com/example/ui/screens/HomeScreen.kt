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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Traffic
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.PASSING_SCORE_PERCENT
import com.example.model.CategoryMastery
import com.example.model.HandbookCategory
import com.example.ui.theme.BrandAccent
import com.example.ui.theme.CarolinaBlueContainer
import com.example.ui.theme.GoodGreen
import com.example.ui.theme.HardAmber
import com.example.ui.theme.HardAmberBg
import com.example.ui.theme.TarHeelNavy
import com.example.ui.viewmodel.HomeUiState
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import java.util.TimeZone

@Composable
fun HomeScreen(
  uiState: HomeUiState,
  examInProgress: Boolean,
  onStartStudy: (HandbookCategory?) -> Unit,
  onStartOfficialExam: () -> Unit,
  onResumeExam: () -> Unit,
  onStartWeakDrill: (HandbookCategory?) -> Unit,
  onOpenSignsGuide: () -> Unit,
  onSetTestDate: (Long?) -> Unit,
  modifier: Modifier = Modifier,
) {
  if (uiState.isLoading) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      CircularProgressIndicator(color = BrandAccent)
    }
    return
  }

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(20.dp),
    verticalArrangement = Arrangement.spacedBy(20.dp),
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineLarge,
            color = TarHeelNavy,
          )
          Text(
            text =
              if (uiState.readinessPct == null) stringResource(R.string.home_readiness_none)
              else
                pluralStringResource(
                  R.plurals.home_readiness_basis,
                  uiState.readinessTestCount,
                  uiState.readinessTestCount,
                  PASSING_SCORE_PERCENT,
                ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Spacer(modifier = Modifier.width(16.dp))
        ReadinessRing(readinessPct = uiState.readinessPct)
      }
    }

    item {
      TestDateRow(
        testDateMillis = uiState.testDateMillis,
        daysUntilTest = uiState.daysUntilTest,
        onSetTestDate = onSetTestDate,
      )
    }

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
              if (uiState.reviewsDueCount + uiState.newCardsTodayCount == 0)
                stringResource(R.string.home_caught_up)
              else
                stringResource(
                  R.string.home_cards_today,
                  pluralStringResource(R.plurals.reviews_count, uiState.reviewsDueCount, uiState.reviewsDueCount),
                  pluralStringResource(R.plurals.new_count, uiState.newCardsTodayCount, uiState.newCardsTodayCount),
                ),
            style = MaterialTheme.typography.titleMedium,
            color = TarHeelNavy,
          )
          Button(
            onClick = { onStartStudy(null) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("start_due_study_button"),
            colors = ButtonDefaults.buttonColors(containerColor = BrandAccent),
            shape = MaterialTheme.shapes.medium,
          ) {
            Icon(Icons.Filled.Style, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.home_study_flashcards), fontWeight = FontWeight.SemiBold)
          }
          if (examInProgress) {
            Button(
              onClick = onResumeExam,
              modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("resume_exam_button"),
              colors = ButtonDefaults.buttonColors(containerColor = TarHeelNavy),
              shape = MaterialTheme.shapes.medium,
            ) {
              Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(8.dp))
              Text(stringResource(R.string.home_resume_test), fontWeight = FontWeight.SemiBold)
            }
          } else {
            OutlinedButton(
              onClick = onStartOfficialExam,
              modifier =
                Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("start_official_exam_button"),
              border = BorderStroke(1.dp, TarHeelNavy),
              colors = ButtonDefaults.outlinedButtonColors(contentColor = TarHeelNavy),
              shape = MaterialTheme.shapes.medium,
            ) {
              Icon(Icons.Filled.Quiz, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(8.dp))
              Text(stringResource(R.string.home_take_practice_test), fontWeight = FontWeight.SemiBold)
            }
          }
        }
      }
    }

    uiState.topWeakCategory?.let { topWeak ->
      item { WeakTopicCallout(topWeak) { onStartWeakDrill(topWeak.category) } }
    }

    item {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = stringResource(R.string.home_study_by_topic),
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
            SignsGuideRow(onOpenSignsGuide)
            uiState.categoryMasteries.forEach { mastery ->
              HorizontalDivider(color = MaterialTheme.colorScheme.outline)
              CategoryRow(mastery) { onStartStudy(mastery.category) }
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TestDateRow(
  testDateMillis: Long?,
  daysUntilTest: Int?,
  onSetTestDate: (Long?) -> Unit,
) {
  var showPicker by rememberSaveable { mutableStateOf(false) }
  val dateText =
    remember(testDateMillis) {
      testDateMillis?.let { DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it)) }
    }

  Surface(
    onClick = { showPicker = true },
    shape = MaterialTheme.shapes.medium,
    color = CarolinaBlueContainer,
    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("test_date_row"),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Icon(Icons.Filled.Event, contentDescription = null, tint = TarHeelNavy)
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text =
            when {
              dateText == null -> stringResource(R.string.home_test_date_unset)
              daysUntilTest == null -> stringResource(R.string.home_test_date_past, dateText)
              daysUntilTest == 0 -> stringResource(R.string.home_test_date_today)
              else -> pluralStringResource(R.plurals.home_test_date_days, daysUntilTest, daysUntilTest, dateText)
            },
          style = MaterialTheme.typography.titleSmall,
          color = TarHeelNavy,
        )
        Text(
          text = stringResource(R.string.home_test_date_hint),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }

  if (showPicker) {
    val todayUtc = remember { utcMidnightOfLocalToday() }
    val pickerState =
      rememberDatePickerState(
        initialSelectedDateMillis = testDateMillis?.let(::localMidnightToUtcMidnight),
        selectableDates =
          object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= todayUtc
          },
      )
    DatePickerDialog(
      onDismissRequest = { showPicker = false },
      confirmButton = {
        TextButton(
          onClick = {
            showPicker = false
            onSetTestDate(pickerState.selectedDateMillis?.let(::utcMidnightToLocalNoon))
          }
        ) {
          Text(stringResource(R.string.action_save))
        }
      },
      dismissButton = {
        Row {
          if (testDateMillis != null) {
            TextButton(
              onClick = {
                showPicker = false
                onSetTestDate(null)
              }
            ) {
              Text(stringResource(R.string.action_clear))
            }
          }
          TextButton(onClick = { showPicker = false }) { Text(stringResource(R.string.action_cancel)) }
        }
      },
    ) {
      DatePicker(state = pickerState)
    }
  }
}

// The Material date picker works in UTC midnights; the app stores local midnights.
private fun utcMidnightToLocalNoon(utcMidnight: Long): Long {
  val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcMidnight }
  return Calendar.getInstance()
    .apply {
      clear()
      set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH), 12, 0)
    }
    .timeInMillis
}

private fun localMidnightToUtcMidnight(localMillis: Long): Long {
  val local = Calendar.getInstance().apply { timeInMillis = localMillis }
  return Calendar.getInstance(TimeZone.getTimeZone("UTC"))
    .apply {
      clear()
      set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
    }
    .timeInMillis
}

private fun utcMidnightOfLocalToday(): Long = localMidnightToUtcMidnight(System.currentTimeMillis())

@Composable
private fun WeakTopicCallout(topWeak: CategoryMastery, onClick: () -> Unit) {
  Surface(
    onClick = onClick,
    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("drill_weak_topics_button"),
    shape = MaterialTheme.shapes.medium,
    color = HardAmberBg,
    border = BorderStroke(1.dp, HardAmber.copy(alpha = 0.5f)),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text =
            topWeak.accuracyPct?.let { stringResource(R.string.home_needs_focus_accuracy, it) }
              ?: stringResource(R.string.home_needs_focus),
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
        text = stringResource(R.string.home_drill_action),
        style = MaterialTheme.typography.labelLarge,
        color = TarHeelNavy,
      )
      Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = TarHeelNavy)
    }
  }
}

@Composable
private fun SignsGuideRow(onOpen: () -> Unit) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .heightIn(min = 48.dp)
        .clickable(onClick = onOpen)
        .padding(horizontal = 16.dp, vertical = 14.dp)
        .testTag("open_signs_guide_card"),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Surface(color = CarolinaBlueContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.size(36.dp)) {
      Box(contentAlignment = Alignment.Center) {
        Icon(Icons.Filled.Traffic, contentDescription = null, tint = TarHeelNavy, modifier = Modifier.size(20.dp))
      }
    }
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = stringResource(R.string.home_signs_guide),
        style = MaterialTheme.typography.titleSmall,
        color = TarHeelNavy,
      )
      Text(
        text = stringResource(R.string.home_signs_guide_subtitle),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Icon(
      Icons.AutoMirrored.Filled.KeyboardArrowRight,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun CategoryRow(mastery: CategoryMastery, onClick: () -> Unit) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .heightIn(min = 48.dp)
        .clickable(onClick = onClick)
        .padding(horizontal = 16.dp, vertical = 14.dp)
        .testTag("home_category_${mastery.category.name}"),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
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
    Text(
      text =
        stringResource(
          R.string.home_category_counts,
          pluralStringResource(R.plurals.due_count, mastery.dueCards, mastery.dueCards),
          pluralStringResource(R.plurals.new_count, mastery.newCards, mastery.newCards),
        ),
      style = MaterialTheme.typography.labelMedium,
      color = BrandAccent,
    )
    Icon(
      imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun ReadinessRing(readinessPct: Int?) {
  // Theme colors are composable reads, so capture them before entering the DrawScope.
  val track = CarolinaBlueContainer
  val arc = if ((readinessPct ?: 0) >= PASSING_SCORE_PERCENT) GoodGreen else BrandAccent
  val description =
    readinessPct?.let { stringResource(R.string.home_readiness_cd, it) }
      ?: stringResource(R.string.home_readiness_none)
  Box(
    modifier = Modifier.size(64.dp).semantics { contentDescription = description },
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val stroke = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
      drawArc(color = track, startAngle = 0f, sweepAngle = 360f, useCenter = false, style = stroke)
      if (readinessPct != null) {
        drawArc(
          color = arc,
          startAngle = -90f,
          sweepAngle = readinessPct / 100f * 360f,
          useCenter = false,
          style = stroke,
        )
      }
    }
    Text(
      text = readinessPct?.let { "$it%" } ?: "—",
      style = MaterialTheme.typography.labelLarge,
      color = TarHeelNavy,
      fontWeight = FontWeight.Bold,
    )
  }
}
