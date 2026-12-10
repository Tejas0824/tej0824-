package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.MatchCase
import com.example.data.MatchCaseStatus
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanElectric
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.NavyMidnight
import com.example.ui.theme.NavyOutline
import com.example.ui.theme.NavySurface
import com.example.ui.theme.OnCyanContainer
import com.example.viewmodel.UiState

@Composable
fun MatchesScreen(
    matchCasesState: UiState<List<MatchCase>>,
    onOpenCase: (MatchCase) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "matches_header") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "AI MATCH INVESTIGATIONS",
                    style = MaterialTheme.typography.labelSmall,
                    color = CyanElectric
                )
                Text(
                    text = "Discovered Matches & Recovery",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Verify ownership through AI security questions and coordinate a safe campus pickup.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        when (matchCasesState) {
            UiState.Loading -> {
                item(key = "loading_cases") {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp)
                    ) {
                        CircularProgressIndicator(color = CyanElectric)
                    }
                }
            }
            is UiState.Error -> {
                item(key = "error_cases") {
                    EmptyDetectiveCard(
                        icon = Icons.Default.AutoAwesome,
                        title = "Could not load match cases",
                        subtitle = matchCasesState.message
                    )
                }
            }
            is UiState.Success -> {
                val activeAndPast = matchCasesState.data.filter {
                    it.status != MatchCaseStatus.DISMISSED.name
                }
                if (activeAndPast.isEmpty()) {
                    item(key = "empty_cases") {
                        EmptyDetectiveCard(
                            icon = Icons.Default.CompareArrows,
                            title = "No AI Matches Yet",
                            subtitle = "Post a Lost or Found report on the Radar tab and tap \"Scan with AI Detective\" to cross-match across campus submissions."
                        )
                    }
                } else {
                    items(activeAndPast, key = { it.id }) { matchCase ->
                        MatchCaseCard(
                            matchCase = matchCase,
                            onClick = { onOpenCase(matchCase) }
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MatchCaseCard(
    matchCase: MatchCase,
    onClick: () -> Unit
) {
    val status = MatchCaseStatus.fromRaw(matchCase.status)

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = NavySurface,
        border = BorderStroke(
            1.dp,
            if (status == MatchCaseStatus.RECOVERED) {
                EmeraldBright.copy(alpha = 0.5f)
            } else {
                CyanElectric.copy(alpha = 0.35f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("match_case_card_${matchCase.id}")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ConfidenceScoreRing(score = matchCase.confidenceScore.toInt(), size = 58.dp)
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    MatchStatusPill(status)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = matchCase.lostItemTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Matched with: ${matchCase.foundItemTitle}",
                        style = MaterialTheme.typography.bodySmall,
                        color = CyanElectric,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Open Case",
                    tint = CyanElectric,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = matchCase.aiMatchReasoning,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.LocationOn,
                    contentDescription = null,
                    tint = CyanElectric.copy(alpha = 0.8f),
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "${matchCase.lostLocation}  ↔  ${matchCase.foundLocation}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (matchCase.matchedAttributes.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    matchCase.matchedAttributes.take(4).forEach { attr ->
                        Surface(
                            color = NavyMidnight,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, NavyOutline)
                        ) {
                            Text(
                                text = attr,
                                style = MaterialTheme.typography.labelSmall,
                                color = OnCyanContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            if (matchCase.handoffCode.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = CyanContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Key,
                            contentDescription = null,
                            tint = CyanElectric,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Verified Recovery PIN: ${matchCase.handoffCode}",
                            style = MaterialTheme.typography.labelMedium,
                            color = CyanElectric,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
