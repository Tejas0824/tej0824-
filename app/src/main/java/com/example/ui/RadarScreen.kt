package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CampusReport
import com.example.data.ItemCategory
import com.example.data.MatchCase
import com.example.data.MatchCaseStatus
import com.example.data.ReportStatus
import com.example.data.ReportType
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralLost
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanElectric
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.IndigoSoft
import com.example.ui.theme.NavyAbyss
import com.example.ui.theme.NavyMidnight
import com.example.ui.theme.NavyOutline
import com.example.ui.theme.NavySurface
import com.example.ui.theme.NavySurfaceVariant
import com.example.ui.theme.OnCoralContainer
import com.example.ui.theme.OnCyanContainer
import com.example.ui.theme.OnEmeraldContainer
import com.example.viewmodel.AiTaskState
import com.example.viewmodel.UiState

private enum class RadarFilter(val label: String) {
    ALL("All Campus"),
    LOST("Lost"),
    FOUND("Found"),
    MINE("My Reports")
}

@Composable
fun RadarScreen(
    reportsState: UiState<List<CampusReport>>,
    matchCasesState: UiState<List<MatchCase>>,
    matchScanState: AiTaskState,
    currentUserId: String,
    userAlias: String,
    onOpenComposer: (ReportType) -> Unit,
    onRunAiScan: (CampusReport) -> Unit,
    onOpenMatchesTab: () -> Unit,
    onDismissScanBanner: () -> Unit
) {
    var selectedFilter by remember { mutableStateOf(RadarFilter.ALL) }
    var selectedCategory by remember { mutableStateOf<ItemCategory?>(null) }
    var searchQuery by remember { mutableStateOf("") }

    val allReports = (reportsState as? UiState.Success)?.data.orEmpty()
    val allCases = (matchCasesState as? UiState.Success)?.data.orEmpty()

    val openLostCount = allReports.count {
        it.reportType == ReportType.LOST.name && it.status != ReportStatus.RECOVERED.name
    }
    val openFoundCount = allReports.count {
        it.reportType == ReportType.FOUND.name && it.status != ReportStatus.RECOVERED.name
    }
    val activeMatchesCount = allCases.count {
        it.status != MatchCaseStatus.DISMISSED.name && it.status != MatchCaseStatus.RECOVERED.name
    }
    val recoveredCount = allCases.count { it.status == MatchCaseStatus.RECOVERED.name }

    val filteredReports = remember(allReports, selectedFilter, selectedCategory, searchQuery, currentUserId) {
        allReports.filter { report ->
            val typeOk = when (selectedFilter) {
                RadarFilter.ALL -> true
                RadarFilter.LOST -> report.reportType == ReportType.LOST.name
                RadarFilter.FOUND -> report.reportType == ReportType.FOUND.name
                RadarFilter.MINE -> report.reporterUid == currentUserId
            }
            val catOk = selectedCategory == null || report.category == selectedCategory!!.name
            val q = searchQuery.trim().lowercase()
            val queryOk = q.isEmpty() ||
                report.title.lowercase().contains(q) ||
                report.description.lowercase().contains(q) ||
                report.campusLocation.lowercase().contains(q) ||
                report.primaryColor.lowercase().contains(q) ||
                report.aiTags.any { it.lowercase().contains(q) }
            typeOk && catOk && queryOk
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Futuristic Hero Intelligence Banner
        item(key = "hero_banner") {
            HeroRadarHeader(
                userAlias = userAlias,
                openLostCount = openLostCount,
                openFoundCount = openFoundCount,
                activeMatchesCount = activeMatchesCount,
                recoveredCount = recoveredCount,
                onOpenMatchesTab = onOpenMatchesTab
            )
        }

        // 2. Quick Report Lost / Report Found Actions
        item(key = "quick_actions") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                QuickReportActionCard(
                    title = "Report Lost",
                    subtitle = "Scan & trace missing item",
                    accent = CoralLost,
                    container = CoralContainer.copy(alpha = 0.72f),
                    contentColor = OnCoralContainer,
                    onClick = { onOpenComposer(ReportType.LOST) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("report_lost_button")
                )
                QuickReportActionCard(
                    title = "Report Found",
                    subtitle = "Log found campus item",
                    accent = EmeraldBright,
                    container = EmeraldContainer.copy(alpha = 0.72f),
                    contentColor = OnEmeraldContainer,
                    onClick = { onOpenComposer(ReportType.FOUND) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("report_found_button")
                )
            }
        }

        // 3. Live AI Match Scan Banner
        if (matchScanState != AiTaskState.Idle) {
            item(key = "ai_scan_banner") {
                Box(modifier = Modifier.fillMaxWidth()) {
                    AiStatusBanner(state = matchScanState)
                    if (matchScanState !is AiTaskState.Running) {
                        IconButton(
                            onClick = onDismissScanBanner,
                            modifier = Modifier.align(Alignment.TopEnd)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Dismiss scan status",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // 4. Search + Filter Controls
        item(key = "search_filters") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            "Search items, colors, buildings, or AI tags...",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search",
                            tint = CyanElectric
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Clear search"
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = NavySurface,
                        unfocusedContainerColor = NavySurface,
                        focusedBorderColor = CyanElectric,
                        unfocusedBorderColor = NavyOutline
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("campus_search_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RadarFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = selectedFilter == filter,
                            onClick = { selectedFilter = filter },
                            label = {
                                Text(
                                    text = filter.label,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanContainer,
                                selectedLabelColor = CyanElectric,
                                containerColor = NavySurface
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selectedFilter == filter,
                                borderColor = NavyOutline,
                                selectedBorderColor = CyanElectric.copy(alpha = 0.7f)
                            )
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("All Categories", style = MaterialTheme.typography.bodySmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = NavySurfaceVariant,
                            selectedLabelColor = MaterialTheme.colorScheme.onSurface
                        )
                    )
                    ItemCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                            leadingIcon = {
                                Icon(
                                    imageVector = categoryIcon(cat),
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                            },
                            label = { Text(cat.label, style = MaterialTheme.typography.bodySmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanContainer,
                                selectedLabelColor = OnCyanContainer
                            )
                        )
                    }
                }
            }
        }

        // 5. Campus Feed List
        when (reportsState) {
            UiState.Loading -> {
                item(key = "loading_reports") {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp)
                    ) {
                        CircularProgressIndicator(color = CyanElectric)
                    }
                }
            }
            is UiState.Error -> {
                item(key = "error_reports") {
                    EmptyDetectiveCard(
                        icon = Icons.Default.Radar,
                        title = "Could not load Campus Radar",
                        subtitle = reportsState.message
                    )
                }
            }
            is UiState.Success -> {
                if (filteredReports.isEmpty()) {
                    item(key = "empty_reports") {
                        EmptyDetectiveCard(
                            icon = Icons.Default.Radar,
                            title = if (allReports.isEmpty()) "Campus Radar is Clear" else "No matching reports",
                            subtitle = if (allReports.isEmpty()) {
                                "Submit a Lost or Found item with a photo and let our AI Detective agents scan for campus matches automatically."
                            } else {
                                "Try adjusting your filter chips or search terms."
                            }
                        )
                    }
                } else {
                    items(filteredReports, key = { it.id }) { report ->
                        CampusReportCard(
                            report = report,
                            isOwner = report.reporterUid == currentUserId,
                            isScanning = matchScanState is AiTaskState.Running,
                            onRunAiScan = { onRunAiScan(report) }
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun HeroRadarHeader(
    userAlias: String,
    openLostCount: Int,
    openFoundCount: Int,
    activeMatchesCount: Int,
    recoveredCount: Int,
    onOpenMatchesTab: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = NavySurface,
        border = BorderStroke(1.dp, CyanElectric.copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_hero_radar_1796884917776),
                contentDescription = "Campus AI Radar background",
                contentScale = ContentScale.Crop,
                alpha = 0.34f,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(NavyAbyss.copy(alpha = 0.2f), NavySurface.copy(alpha = 0.96f))
                        )
                    )
            )

            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(EmeraldBright, CircleShape)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "DETECTIVE AGENTS ONLINE",
                                style = MaterialTheme.typography.labelSmall,
                                color = CyanElectric
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Campus Radar, $userAlias",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (activeMatchesCount > 0) {
                        Surface(
                            color = CyanElectric,
                            shape = CircleShape,
                            modifier = Modifier.clickable(onClick = onOpenMatchesTab)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = NavyAbyss,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "$activeMatchesCount Match${if (activeMatchesCount == 1) "" else "es"}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = NavyAbyss,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TelemetryTile("LOST", openLostCount.toString(), CoralLost, Modifier.weight(1f))
                    TelemetryTile("FOUND", openFoundCount.toString(), EmeraldBright, Modifier.weight(1f))
                    TelemetryTile("MATCHES", activeMatchesCount.toString(), CyanElectric, Modifier.weight(1f))
                    TelemetryTile("SAVED", recoveredCount.toString(), IndigoSoft, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun TelemetryTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = NavyMidnight.copy(alpha = 0.84f),
        border = BorderStroke(1.dp, NavyOutline.copy(alpha = 0.7f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = accent,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun QuickReportActionCard(
    title: String,
    subtitle: String,
    accent: Color,
    container: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = container,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.AddCircleOutline,
                contentDescription = title,
                tint = accent,
                modifier = Modifier.size(26.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = contentColor,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CampusReportCard(
    report: CampusReport,
    isOwner: Boolean,
    isScanning: Boolean,
    onRunAiScan: () -> Unit
) {
    val type = ReportType.fromRaw(report.reportType)
    val category = ItemCategory.fromRaw(report.category)
    val status = ReportStatus.fromRaw(report.status)

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = NavySurface,
        border = BorderStroke(1.dp, NavyOutline.copy(alpha = 0.8f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("campus_report_card_${report.id}")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                ReportThumbnailBox(
                    thumbnailBase64 = report.thumbnailBase64,
                    category = category,
                    size = 68.dp
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ReportTypeBadge(type)
                        ReportStatusPill(status)
                        if (isOwner) {
                            Surface(
                                color = NavySurfaceVariant,
                                shape = CircleShape
                            ) {
                                Text(
                                    text = "YOU",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyanElectric,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = report.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "${category.label} • Posted by ${report.reporterAlias}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = report.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Metadata chips row
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MetaInlineItem(
                    icon = Icons.Default.LocationOn,
                    text = "${report.campusLocation} (${report.buildingZone})"
                )
                MetaInlineItem(
                    icon = Icons.Default.Palette,
                    text = report.primaryColor + if (!report.secondaryColors.isNullOrBlank()) " / ${report.secondaryColors}" else ""
                )
                MetaInlineItem(
                    icon = Icons.Default.Schedule,
                    text = report.eventTimeLabel
                )
            }

            if (report.aiTags.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    report.aiTags.take(5).forEach { tag ->
                        Surface(
                            color = NavyMidnight,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, NavyOutline.copy(alpha = 0.7f))
                        ) {
                            Text(
                                text = "#$tag",
                                style = MaterialTheme.typography.labelSmall,
                                color = CyanElectric.copy(alpha = 0.9f),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            if (status != ReportStatus.RECOVERED) {
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onRunAiScan,
                    enabled = !isScanning,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CyanElectric.copy(alpha = 0.55f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CyanElectric),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .testTag("run_ai_scan_button_${report.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (type == ReportType.LOST) {
                            "Scan Found Items with AI Detective"
                        } else {
                            "Scan Lost Reports with AI Detective"
                        },
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            } else {
                Spacer(modifier = Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Verified,
                        contentDescription = null,
                        tint = EmeraldBright,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Item successfully reunited with owner",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmeraldBright
                    )
                }
            }
        }
    }
}

@Composable
private fun MetaInlineItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = CyanElectric.copy(alpha = 0.8f),
            modifier = Modifier.size(14.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
