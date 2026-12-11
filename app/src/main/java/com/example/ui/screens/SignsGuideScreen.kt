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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.bank.SignText
import com.example.model.TrafficSignType
import com.example.ui.components.RoadSignGraphic
import com.example.ui.theme.BrandAccent
import com.example.ui.theme.OnNavy
import com.example.ui.theme.TarHeelNavy

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SignsGuideScreen(
  /** Signs with this bank's meanings, in display order. */
  signs: List<Pair<TrafficSignType, SignText>>,
  keyFacts: List<String>,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Scaffold(
    modifier = modifier.fillMaxSize(),
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    topBar = {
      TopAppBar(
        title = { Text(stringResource(R.string.signs_title)) },
        windowInsets = WindowInsets(0, 0, 0, 0),
        navigationIcon = {
          IconButton(onClick = onBack, modifier = Modifier.testTag("signs_back_button")) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = stringResource(R.string.action_back),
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
      if (keyFacts.isNotEmpty()) item {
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
              text = stringResource(R.string.signs_key_numbers_title),
              style = MaterialTheme.typography.titleLarge,
              color = OnNavy,
            )
            keyFacts.forEach { fact ->
              Text(
                text = "• $fact",
                style = MaterialTheme.typography.bodySmall,
                color = OnNavy,
              )
            }
          }
        }
      }

      item {
        Text(
          text = stringResource(R.string.signs_list_title),
          style = MaterialTheme.typography.titleLarge,
          color = TarHeelNavy,
          modifier = Modifier.padding(top = 4.dp),
        )
      }

      items(signs) { (sign, text) ->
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
                color = BrandAccent,
              )
              Text(
                text = text.meaning,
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
