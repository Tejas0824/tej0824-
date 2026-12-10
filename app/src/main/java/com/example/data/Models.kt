package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.io.ByteArrayOutputStream
import kotlin.math.max

enum class ReportType(val label: String) {
    LOST("Lost"),
    FOUND("Found");

    companion object {
        fun fromRaw(raw: String?): ReportType =
            entries.firstOrNull { it.name == raw } ?: LOST
    }
}

enum class ItemCategory(val label: String) {
    ID_CARD("ID Card"),
    ELECTRONICS("Electronics"),
    WALLET("Wallet"),
    BOOKS("Books"),
    ACCESSORIES("Accessories"),
    KEYS("Keys"),
    BAG("Bag"),
    OTHER("Other");

    companion object {
        fun fromRaw(raw: String?): ItemCategory =
            entries.firstOrNull { it.name == raw } ?: OTHER
    }
}

enum class ReportStatus(val label: String) {
    OPEN("Open"),
    MATCHED("Matched"),
    RECOVERED("Recovered");

    companion object {
        fun fromRaw(raw: String?): ReportStatus =
            entries.firstOrNull { it.name == raw } ?: OPEN
    }
}

enum class VerificationVerdict(val label: String) {
    PENDING("Pending"),
    VERIFIED("Verified"),
    NEEDS_REVIEW("Needs Review"),
    REJECTED("Not Matched");

    companion object {
        fun fromRaw(raw: String?): VerificationVerdict =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class MatchCaseStatus(val label: String) {
    POTENTIAL_MATCH("Potential Match"),
    VERIFICATION_PENDING("Verifying"),
    VERIFIED_OWNERSHIP("Verified Owner"),
    HANDOFF_SCHEDULED("Handoff Scheduled"),
    RECOVERED("Recovered"),
    DISMISSED("Dismissed");

    companion object {
        fun fromRaw(raw: String?): MatchCaseStatus =
            entries.firstOrNull { it.name == raw } ?: POTENTIAL_MATCH
    }
}

enum class AlertType(val label: String) {
    MATCH_FOUND("Match Discovered"),
    VERIFICATION_UPDATE("Ownership Check"),
    HANDOFF_UPDATE("Recovery Update"),
    SYSTEM("System");

    companion object {
        fun fromRaw(raw: String?): AlertType =
            entries.firstOrNull { it.name == raw } ?: SYSTEM
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val campusAffiliation: String? = null,
    val reportsCount: Long = 0L,
    val recoveriesCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserNotification(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val body: String = "",
    val alertType: String = AlertType.SYSTEM.name,
    val relatedCaseId: String? = null,
    val seen: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CampusReport(
    @DocumentId val id: String = "",
    val reporterUid: String = "",
    val reporterAlias: String = "",
    val reportType: String = ReportType.LOST.name,
    val title: String = "",
    val description: String = "",
    val category: String = ItemCategory.OTHER.name,
    val primaryColor: String = "",
    val secondaryColors: String? = null,
    val distinctiveMarks: String? = null,
    val campusLocation: String = "",
    val buildingZone: String = "",
    val eventTimeLabel: String = "",
    val aiVisualSummary: String? = null,
    val aiTags: List<String> = emptyList(),
    val thumbnailBase64: String? = null,
    val status: String = ReportStatus.OPEN.name,
    val visibility: String = "CAMPUS",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MatchCase(
    @DocumentId val id: String = "",
    val createdByUid: String = "",
    val participantUids: List<String> = emptyList(),
    val lostReportId: String = "",
    val foundReportId: String = "",
    val lostItemTitle: String = "",
    val foundItemTitle: String = "",
    val lostLocation: String = "",
    val foundLocation: String = "",
    val category: String = ItemCategory.OTHER.name,
    val confidenceScore: Long = 0L,
    val aiMatchReasoning: String = "",
    val matchedAttributes: List<String> = emptyList(),
    val verificationQuestions: List<String> = emptyList(),
    val verificationAnswers: List<String> = emptyList(),
    val verificationVerdict: String = VerificationVerdict.PENDING.name,
    val verificationAiScore: Long = 0L,
    val verificationAiFeedback: String = "",
    val status: String = MatchCaseStatus.POTENTIAL_MATCH.name,
    val handoffLocation: String = "",
    val handoffTimeSlot: String = "",
    val handoffCode: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RecoveryMessage(
    @DocumentId val id: String = "",
    val senderUid: String = "",
    val senderAlias: String = "",
    val senderRole: String = "STUDENT",
    val participantUids: List<String> = emptyList(),
    val text: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

// --- AI Agent Structured Result Models ---

data class AiVisionAnalysis(
    val suggestedTitle: String,
    val category: ItemCategory,
    val primaryColor: String,
    val secondaryColors: String,
    val distinctiveMarks: String,
    val visualSummary: String,
    val tags: List<String>
)

data class AiMatchCandidate(
    val candidateReportId: String,
    val confidenceScore: Int,
    val reasoning: String,
    val matchedAttributes: List<String>,
    val verificationQuestions: List<String>
)

data class AiVerificationJudgment(
    val verdict: VerificationVerdict,
    val score: Int,
    val feedback: String
)

// --- Safe Photo Decoding & Thumbnail Compression ---

object ImageEncodingUtils {
    fun decodeScaledBitmap(context: Context, uri: Uri, maxDimension: Int = 1024): Bitmap? {
        return try {
            val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOptions)
            }
            val origW = boundsOptions.outWidth
            val origH = boundsOptions.outHeight
            if (origW <= 0 || origH <= 0) return null

            var sampleSize = 1
            while (max(origW / sampleSize, origH / sampleSize) > maxDimension * 2) {
                sampleSize *= 2
            }

            val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val rawBitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: return null

            val maxSide = max(rawBitmap.width, rawBitmap.height)
            if (maxSide <= maxDimension) {
                rawBitmap
            } else {
                val scale = maxDimension.toFloat() / maxSide.toFloat()
                val targetW = (rawBitmap.width * scale).toInt().coerceAtLeast(1)
                val targetH = (rawBitmap.height * scale).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(rawBitmap, targetW, targetH, true)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun compressToBase64Thumbnail(bitmap: Bitmap): String? {
        return try {
            val maxSide = max(bitmap.width, bitmap.height)
            val thumb = if (maxSide > 360) {
                val scale = 360f / maxSide.toFloat()
                Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * scale).toInt().coerceAtLeast(1),
                    (bitmap.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                bitmap
            }
            val out = ByteArrayOutputStream()
            thumb.compress(Bitmap.CompressFormat.JPEG, 65, out)
            val bytes = out.toByteArray()
            val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
            if (encoded.length <= 170_000) encoded else null
        } catch (_: Exception) {
            null
        }
    }

    fun decodeBase64ToBitmap(base64: String?): Bitmap? {
        if (base64.isNullOrBlank()) return null
        return try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }
}
