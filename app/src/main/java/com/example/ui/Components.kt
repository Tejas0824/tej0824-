package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Backpack
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.ImageEncodingUtils
import com.example.data.ItemCategory
import com.example.data.MatchCaseStatus
import com.example.data.ReportStatus
import com.example.data.ReportType
import com.example.ui.theme.AmberAlert
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralLost
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanElectric
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.IndigoContainer
import com.example.ui.theme.IndigoSoft
import com.example.ui.theme.NavyOutline
import com.example.ui.theme.NavySurface
import com.example.ui.theme.NavySurfaceVariant
import com.example.ui.theme.OnAmberContainer
import com.example.ui.theme.OnCoralContainer
import com.example.ui.theme.OnCyanContainer
import com.example.ui.theme.OnEmeraldContainer
import com.example.ui.theme.OnIndigoContainer
import com.example.viewmodel.AiTaskState
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Locale

fun categoryIcon(category: ItemCategory): ImageVector = when (category) {
    ItemCategory.ID_CARD -> Icons.Default.Badge
    ItemCategory.ELECTRONICS -> Icons.Default.Devices
    ItemCategory.WALLET -> Icons.Default.AccountBalanceWallet
    ItemCategory.BOOKS -> Icons.Default.MenuBook
    ItemCategory.ACCESSORIES -> Icons.Default.Watch
    ItemCategory.KEYS -> Icons.Default.Key
    ItemCategory.BAG -> Icons.Default.Backpack
    ItemCategory.OTHER -> Icons.Default.Category
}

fun formatTimestampShort(ts: Timestamp?): String {
    val date = (ts ?: Timestamp.now()).toDate()
    val formatter = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())
    return formatter.format(date)
}

@Composable
fun ReportTypeBadge(reportType: ReportType) {
    val isLost = reportType == ReportType.LOST
    val bg = if (isLost) CoralContainer else EmeraldContainer
    val fg = if (isLost) OnCoralContainer else OnEmeraldContainer
    val border = if (isLost) CoralLost.copy(alpha = 0.5f) else EmeraldBright.copy(alpha = 0.5f)
    Surface(
        color = bg,
        shape = CircleShape,
        border = BorderStroke(1.dp, border)
    ) {
        Text(
            text = if (isLost) "LOST" else "FOUND",
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun ReportStatusPill(status: ReportStatus) {
    val (bg, fg) = when (status) {
        ReportStatus.OPEN -> CyanContainer to OnCyanContainer
        ReportStatus.MATCHED -> AmberContainer to OnAmberContainer
        ReportStatus.RECOVERED -> EmeraldContainer to OnEmeraldContainer
    }
    Surface(color = bg, shape = CircleShape) {
        Text(
            text = status.label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun MatchStatusPill(status: MatchCaseStatus) {
    val (bg, fg) = when (status) {
        MatchCaseStatus.POTENTIAL_MATCH -> CyanContainer to OnCyanContainer
        MatchCaseStatus.VERIFICATION_PENDING -> AmberContainer to OnAmberContainer
        MatchCaseStatus.VERIFIED_OWNERSHIP -> IndigoContainer to OnIndigoContainer
        MatchCaseStatus.HANDOFF_SCHEDULED -> IndigoContainer to OnIndigoContainer
        MatchCaseStatus.RECOVERED -> EmeraldContainer to OnEmeraldContainer
        MatchCaseStatus.DISMISSED -> NavySurfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(color = bg, shape = CircleShape) {
        Text(
            text = status.label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun ConfidenceScoreRing(
    score: Int,
    size: Dp = 56.dp
) {
    val clamped = score.coerceIn(0, 100)
    val arcColor = when {
        clamped >= 80 -> EmeraldBright
        clamped >= 65 -> CyanElectric
        else -> AmberAlert
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(size)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 4.5.dp.toPx()
            drawArc(
                color = NavyOutline,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            drawArc(
                color = arcColor,
                startAngle = -90f,
                sweepAngle = 360f * (clamped / 100f),
                useCenter = false,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$clamped%",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = arcColor
            )
        }
    }
}

@Composable
fun ReportThumbnailBox(
    thumbnailBase64: String?,
    category: ItemCategory,
    modifier: Modifier = Modifier,
    size: Dp = 64.dp
) {
    val bitmap = remember(thumbnailBase64) {
        ImageEncodingUtils.decodeBase64ToBitmap(thumbnailBase64)
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = NavySurfaceVariant,
        border = BorderStroke(1.dp, NavyOutline),
        modifier = modifier.size(size)
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "${category.label} photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(14.dp))
            )
        } else {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Icon(
                    imageVector = categoryIcon(category),
                    contentDescription = category.label,
                    tint = CyanElectric.copy(alpha = 0.85f),
                    modifier = Modifier.size(size * 0.45f)
                )
            }
        }
    }
}

@Composable
fun AiStatusBanner(
    state: AiTaskState,
    modifier: Modifier = Modifier
) {
    when (state) {
        AiTaskState.Idle -> Unit
        is AiTaskState.Running -> {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = CyanContainer.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, CyanElectric.copy(alpha = 0.45f)),
                modifier = modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = CyanElectric,
                        strokeWidth = 2.2.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = state.statusLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = OnCyanContainer
                    )
                }
            }
        }
        is AiTaskState.Success -> {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = EmeraldContainer.copy(alpha = 0.78f),
                border = BorderStroke(1.dp, EmeraldBright.copy(alpha = 0.45f)),
                modifier = modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = EmeraldBright,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = OnEmeraldContainer
                    )
                }
            }
        }
        is AiTaskState.Error -> {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = CoralContainer.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, CoralLost.copy(alpha = 0.5f)),
                modifier = modifier.fillMaxWidth()
            ) {
                Text(
                    text = state.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = OnCoralContainer,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }
    }
}

@Composable
fun EmptyDetectiveCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = NavySurface,
        border = BorderStroke(1.dp, NavyOutline.copy(alpha = 0.7f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(56.dp)
                    .background(CyanElectric.copy(alpha = 0.14f), CircleShape)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = CyanElectric,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
