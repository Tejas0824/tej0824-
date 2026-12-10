package com.example.ui

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AiVisionAnalysis
import com.example.data.ImageEncodingUtils
import com.example.data.ItemCategory
import com.example.data.ReportType
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralLost
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanElectric
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.NavyAbyss
import com.example.ui.theme.NavyMidnight
import com.example.ui.theme.NavyOutline
import com.example.ui.theme.NavySurface
import com.example.ui.theme.OnCoralContainer
import com.example.ui.theme.OnCyanContainer
import com.example.ui.theme.OnEmeraldContainer
import com.example.viewmodel.AiTaskState

private val CAMPUS_ZONES = listOf(
    "Main Library",
    "Student Union",
    "Engineering Hall",
    "Science Center",
    "North Quad",
    "Dining Commons",
    "Sports Complex",
    "Residence Halls"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReportComposerScreen(
    initialReportType: ReportType,
    visionState: AiTaskState,
    lastVisionResult: AiVisionAnalysis?,
    onAnalyzePhoto: (Bitmap?, String, ReportType) -> Unit,
    onSubmitReport: (
        reportType: ReportType,
        title: String,
        description: String,
        category: ItemCategory,
        primaryColor: String,
        secondaryColors: String,
        distinctiveMarks: String,
        campusLocation: String,
        buildingZone: String,
        eventTimeLabel: String,
        aiVisualSummary: String,
        aiTags: List<String>,
        thumbnailBase64: String?
    ) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current

    var reportType by remember(initialReportType) { mutableStateOf(initialReportType) }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(ItemCategory.ELECTRONICS) }
    var primaryColor by remember { mutableStateOf("") }
    var secondaryColors by remember { mutableStateOf("") }
    var distinctiveMarks by remember { mutableStateOf("") }
    var campusLocation by remember { mutableStateOf("") }
    var buildingZone by remember { mutableStateOf(CAMPUS_ZONES.first()) }
    var eventTimeLabel by remember { mutableStateOf("Today, just now") }
    var aiVisualSummary by remember { mutableStateOf("") }
    var aiTags by remember { mutableStateOf<List<String>>(emptyList()) }
    var pickedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var thumbnailBase64 by remember { mutableStateOf<String?>(null) }
    var validationError by remember { mutableStateOf<String?>(null) }

    // Apply Gemini Vision AI results automatically when available
    LaunchedEffect(lastVisionResult) {
        val res = lastVisionResult ?: return@LaunchedEffect
        if (res.suggestedTitle.isNotBlank()) title = res.suggestedTitle
        category = res.category
        if (res.primaryColor.isNotBlank()) primaryColor = res.primaryColor
        if (res.secondaryColors.isNotBlank()) secondaryColors = res.secondaryColors
        if (res.distinctiveMarks.isNotBlank()) distinctiveMarks = res.distinctiveMarks
        if (res.visualSummary.isNotBlank()) {
            aiVisualSummary = res.visualSummary
            if (description.isBlank()) description = res.visualSummary
        }
        if (res.tags.isNotEmpty()) aiTags = res.tags
    }

    // Zero-permission Android Photo Picker (Google Play Policy compliant)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val scaled = ImageEncodingUtils.decodeScaledBitmap(context, uri, maxDimension = 1024)
            pickedBitmap = scaled
            thumbnailBase64 = scaled?.let { ImageEncodingUtils.compressToBase64Thumbnail(it) }
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = NavySurface,
        unfocusedContainerColor = NavySurface,
        focusedBorderColor = CyanElectric,
        unfocusedBorderColor = NavyOutline
    )

    Scaffold(
        containerColor = NavyAbyss,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (reportType == ReportType.LOST) "Report Lost Item" else "Report Found Item",
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("composer_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = NavyMidnight,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Report Type Switcher
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TypeTogglePill(
                    label = "I Lost Something",
                    selected = reportType == ReportType.LOST,
                    activeBg = CoralContainer,
                    activeBorder = CoralLost,
                    activeText = OnCoralContainer,
                    onClick = { reportType = ReportType.LOST },
                    modifier = Modifier.weight(1f)
                )
                TypeTogglePill(
                    label = "I Found Something",
                    selected = reportType == ReportType.FOUND,
                    activeBg = EmeraldContainer,
                    activeBorder = EmeraldBright,
                    activeText = OnEmeraldContainer,
                    onClick = { reportType = ReportType.FOUND },
                    modifier = Modifier.weight(1f)
                )
            }

            // 2. Photo Upload + Vision AI Intake Scanner Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = NavySurface,
                border = BorderStroke(1.dp, CyanElectric.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = CyanElectric,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Vision AI Evidence Intake",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(NavyMidnight)
                            .clickable {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                            .testTag("pick_photo_box")
                    ) {
                        val bmp = pickedBitmap
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Selected item photograph",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.Default.AddPhotoAlternate,
                                    contentDescription = "Add Photo",
                                    tint = CyanElectric,
                                    modifier = Modifier.size(38.dp)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Tap to attach item photograph",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Zero-permission secure photo picker",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            val notesCombined = listOf(title, description, distinctiveMarks)
                                .filter { it.isNotBlank() }
                                .joinToString(". ")
                            onAnalyzePhoto(pickedBitmap, notesCombined, reportType)
                        },
                        enabled = visionState !is AiTaskState.Running &&
                            (pickedBitmap != null || description.isNotBlank() || title.isNotBlank()),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, CyanElectric.copy(alpha = 0.65f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CyanElectric),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("analyze_photo_ai_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (pickedBitmap != null) {
                                "Analyze Photo & Auto-Fill with Vision AI"
                            } else {
                                "Auto-Structure Description with AI"
                            },
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    AiStatusBanner(state = visionState)
                }
            }

            // 3. Item Details Form
            OutlinedTextField(
                value = title,
                onValueChange = { title = it; validationError = null },
                label = { Text("Item Title *") },
                placeholder = { Text("e.g., Navy AirPods Pro Case or Campus ID Card") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("report_title_input")
            )

            Text(
                text = "Category",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ItemCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        leadingIcon = {
                            Icon(
                                imageVector = categoryIcon(cat),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(cat.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CyanContainer,
                            selectedLabelColor = OnCyanContainer
                        )
                    )
                }
            }

            OutlinedTextField(
                value = description,
                onValueChange = { description = it; validationError = null },
                label = { Text("Detailed Description *") },
                placeholder = { Text("Describe shape, brand, case, contents, or condition...") },
                minLines = 3,
                maxLines = 5,
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("report_description_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = primaryColor,
                    onValueChange = { primaryColor = it },
                    label = { Text("Primary Color *") },
                    placeholder = { Text("e.g., Midnight Blue") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("report_color_input")
                )
                OutlinedTextField(
                    value = secondaryColors,
                    onValueChange = { secondaryColors = it },
                    label = { Text("Accent / Material") },
                    placeholder = { Text("e.g., Silver matte") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = distinctiveMarks,
                onValueChange = { distinctiveMarks = it },
                label = { Text("Distinctive Marks (Used for Ownership Verification)") },
                placeholder = { Text("Stickers, scratches, engraving, keychain charm...") },
                singleLine = false,
                maxLines = 3,
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("report_marks_input")
            )

            OutlinedTextField(
                value = campusLocation,
                onValueChange = { campusLocation = it; validationError = null },
                label = { Text("Specific Campus Location *") },
                placeholder = { Text("e.g., Science Library 3rd Floor Study Table 12") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("report_location_input")
            )

            Text(
                text = "Campus Zone",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CAMPUS_ZONES.forEach { zone ->
                    FilterChip(
                        selected = buildingZone == zone,
                        onClick = { buildingZone = zone },
                        label = { Text(zone, style = MaterialTheme.typography.bodySmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CyanContainer,
                            selectedLabelColor = OnCyanContainer
                        )
                    )
                }
            }

            OutlinedTextField(
                value = eventTimeLabel,
                onValueChange = { eventTimeLabel = it },
                label = { Text("When was it ${reportType.label.lowercase()}?") },
                placeholder = { Text("e.g., Today around 2:30 PM") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )

            if (aiTags.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    aiTags.forEach { tag ->
                        Surface(
                            color = CyanContainer.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "#$tag",
                                style = MaterialTheme.typography.labelSmall,
                                color = OnCyanContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            if (validationError != null) {
                Text(
                    text = validationError.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = CoralLost
                )
            }

            Button(
                onClick = {
                    when {
                        title.trim().length < 2 -> validationError = "Please enter an item title (at least 2 characters)."
                        description.trim().length < 4 -> validationError = "Please provide a brief description (at least 4 characters)."
                        campusLocation.trim().length < 2 -> validationError = "Please specify where on campus the item was ${reportType.label.lowercase()}."
                        else -> {
                            onSubmitReport(
                                reportType,
                                title.trim(),
                                description.trim(),
                                category,
                                primaryColor.trim().ifBlank { "Unspecified" },
                                secondaryColors.trim(),
                                distinctiveMarks.trim(),
                                campusLocation.trim(),
                                buildingZone,
                                eventTimeLabel.trim().ifBlank { "Just now" },
                                aiVisualSummary.trim(),
                                aiTags,
                                thumbnailBase64
                            )
                        }
                    }
                },
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyanElectric,
                    contentColor = NavyAbyss
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("submit_report_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Submit & Auto-Scan for AI Matches",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun TypeTogglePill(
    label: String,
    selected: Boolean,
    activeBg: androidx.compose.ui.graphics.Color,
    activeBorder: androidx.compose.ui.graphics.Color,
    activeText: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) activeBg else NavySurface,
        border = BorderStroke(1.dp, if (selected) activeBorder else NavyOutline),
        modifier = modifier
            .height(48.dp)
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = if (selected) activeText else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}
