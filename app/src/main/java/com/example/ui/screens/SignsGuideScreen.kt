package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.TrafficSignType
import com.example.ui.components.RoadSignGraphic
import com.example.ui.theme.CarolinaBlue
import com.example.ui.theme.PureWhite
import com.example.ui.theme.TarHeelNavy

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SignsGuideScreen(
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Scaffold(
    modifier = modifier.fillMaxSize(),
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    topBar = {
      TopAppBar(
        title = { Text("NC Signs & Key Numbers") },
        windowInsets = WindowInsets(0, 0, 0, 0),
        navigationIcon = {
          IconButton(onClick = onBack, modifier = Modifier.testTag("signs_back_button")) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = "Back",
            )
          }
        },
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = TarHeelNavy,
          ),
      )
    },
  ) { innerPadding ->
    LazyColumn(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        Card(
          shape = MaterialTheme.shapes.large,
          colors = CardDefaults.cardColors(containerColor = TarHeelNavy),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = "High-Yield Handbook Numbers (Dec 2026)",
              style = MaterialTheme.typography.titleLarge,
              color = PureWhite,
            )
            val facts =
              listOf(
                "BAC Rules (Ch. 2, pp. 31–33): 0.08% Adult • 0.04% CMV • Any alcohol/drugs Under 21",
                "Speed Limits (Ch. 4, pp. 47, 53, 63): 25 Unpaved • 35 City • 45 School Bus • 55 Rural • 70 Interstate",
                "DMV Points (Ch. 3, p. 34): 12 pts in 3 yrs suspends • 5 pts School Bus/Aggressive",
                "Headlights (Ch. 4, pp. 65, 71, 73): High 200 ft / Low 75 ft • Sunset–sunrise, <=400 ft visibility, & wipers",
                "Passing & Cushion (Ch. 4, pp. 53–55): 2-second rule • 500 ft sight on curves/hills • >=2 ft passing",
                "App Mock Practice: 25 Qs balanced across all 8 topics • 80% (20/25) target",
              )
            facts.forEach { fact ->
              Text(
                text = "• $fact",
                style = MaterialTheme.typography.bodySmall,
                color = PureWhite.copy(alpha = 0.92f),
              )
            }
          }
        }
      }

      item {
        Text(
          text = "Handbook Traffic Signs (Ch. 5, pp. 83–87)",
          style = MaterialTheme.typography.titleLarge,
          color = TarHeelNavy,
          modifier = Modifier.padding(top = 4.dp),
        )
      }

      items(TrafficSignType.entries) { sign ->
        OutlinedCard(
          shape = MaterialTheme.shapes.medium,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            RoadSignGraphic(
              signType = sign,
              size = 74.dp,
              showTextOnBlankShape = true,
            )
            Column(
              modifier = Modifier.weight(1f),
              verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
              Text(
                text = sign.label,
                style = MaterialTheme.typography.titleSmall,
                color = TarHeelNavy,
              )
              Text(
                text = sign.shapeAndColor,
                style = MaterialTheme.typography.labelSmall,
                color = CarolinaBlue,
              )
              Text(
                text = sign.meaning,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }
  }
}
