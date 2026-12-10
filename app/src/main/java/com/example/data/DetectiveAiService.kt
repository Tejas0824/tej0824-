package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "DetectiveAiService"
private const val PRIMARY_MODEL_NAME = "gemini-4-hydrogen"
private const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class DetectiveAiService {

    private val categoryNames = ItemCategory.entries.map { it.name }

    // --- 1. Vision & Intake Detective Agent Schema ---
    private val visionAnalysisSchema = Schema.obj(
        properties = mapOf(
            "suggestedTitle" to Schema.string("Concise 3-6 word item title"),
            "category" to Schema.enumeration(categoryNames, "Best matching item category"),
            "primaryColor" to Schema.string("Dominant visible or described color"),
            "secondaryColors" to Schema.string("Secondary accent colors or material finish"),
            "distinctiveMarks" to Schema.string("Visible scratches, stickers, logos, straps, or identifying details"),
            "visualSummary" to Schema.string("2-sentence forensic physical summary for cross-matching"),
            "tags" to Schema.array(Schema.string(), "Up to 8 lowercase searchable keywords")
        )
    )

    private fun visionConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = visionAnalysisSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryVisionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL_NAME,
            generationConfig = visionConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackVisionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL_NAME,
            generationConfig = visionConfig(ThinkingLevel.MINIMAL)
        )
    }

    // --- 2. Autonomous Matchmaker Agent Schema ---
    private val matchDiscoverySchema = Schema.obj(
        properties = mapOf(
            "matches" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "candidateReportId" to Schema.string("Exact document ID of the matching candidate report"),
                        "confidenceScore" to Schema.integer("Match confidence percentage from 0 to 100"),
                        "reasoning" to Schema.string("Clear 2-sentence explanation comparing visual traits, colors, location, and timing"),
                        "matchedAttributes" to Schema.array(Schema.string(), "3-5 short attribute chips that match"),
                        "verificationQuestions" to Schema.array(
                            Schema.string(),
                            "Exactly 3 fair ownership verification questions a real owner could answer without revealing the exact secret"
                        )
                    )
                ),
                description = "Ranked list of potential matches with confidence >= 55 (up to 4 matches)"
            )
        )
    )

    private fun matchConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = matchDiscoverySchema
        maxOutputTokens = 6144
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryMatchModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL_NAME,
            generationConfig = matchConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackMatchModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL_NAME,
            generationConfig = matchConfig(ThinkingLevel.MINIMAL)
        )
    }

    // --- 3. Ownership Verification Judge Agent Schema ---
    private val verificationSchema = Schema.obj(
        properties = mapOf(
            "verdict" to Schema.enumeration(
                listOf("VERIFIED", "NEEDS_REVIEW", "REJECTED"),
                "Final ownership judgment"
            ),
            "score" to Schema.integer("Ownership match score from 0 to 100"),
            "feedback" to Schema.string("Concise 2-sentence justification explaining why ownership was verified or needs clarification")
        )
    )

    private fun verificationConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = verificationSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryVerificationModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL_NAME,
            generationConfig = verificationConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackVerificationModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL_NAME,
            generationConfig = verificationConfig(ThinkingLevel.MINIMAL)
        )
    }

    // --- 4. Recovery Coordinator Streaming Agent ---
    private fun coordinatorConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 1024
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryCoordinatorModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL_NAME,
            generationConfig = coordinatorConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackCoordinatorModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL_NAME,
            generationConfig = coordinatorConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun analyzeItemPhoto(
        bitmap: Bitmap?,
        userNotes: String,
        reportType: ReportType
    ): AiVisionAnalysis {
        val promptContent = content {
            if (bitmap != null) {
                image(bitmap)
            }
            text(
                """
                You are the Vision Intake Detective for a university Lost & Found AI recovery platform.
                Inspect the uploaded item image (if provided) and the student's notes for this ${reportType.name} report.
                Student notes: "${userNotes.ifBlank { "No additional notes provided." }}"
                Extract structured forensic details accurately without fabricating invisible serial numbers.
                """.trimIndent()
            )
        }

        val jsonStr = runWithFallback(primaryVisionModel, fallbackVisionModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(promptContent).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonStr.isBlank()) {
            throw IllegalStateException("AI Vision analysis returned an empty response.")
        }

        val json = JSONObject(jsonStr)
        val tagsArray = json.optJSONArray("tags")
        val tags = mutableListOf<String>()
        if (tagsArray != null) {
            for (i in 0 until minOf(tagsArray.length(), 8)) {
                val tag = tagsArray.optString(i).trim()
                if (tag.isNotBlank()) tags.add(tag.take(30))
            }
        }

        return AiVisionAnalysis(
            suggestedTitle = json.optString("suggestedTitle").trim().take(100),
            category = ItemCategory.fromRaw(json.optString("category")),
            primaryColor = json.optString("primaryColor").trim().take(45).ifBlank { "Unknown" },
            secondaryColors = json.optString("secondaryColors").trim().take(75),
            distinctiveMarks = json.optString("distinctiveMarks").trim().take(450),
            visualSummary = json.optString("visualSummary").trim().take(900),
            tags = tags
        )
    }

    suspend fun discoverMatches(
        sourceReport: CampusReport,
        candidates: List<CampusReport>
    ): List<AiMatchCandidate> {
        if (candidates.isEmpty()) return emptyList()

        val candidateSummaries = candidates.take(15).joinToString("\n\n") { c ->
            """
            ID: ${c.id}
            Type: ${c.reportType}
            Title: ${c.title}
            Category: ${c.category}
            Colors: ${c.primaryColor}${if (!c.secondaryColors.isNullOrBlank()) " / ${c.secondaryColors}" else ""}
            Marks: ${c.distinctiveMarks.orEmpty().ifBlank { "None noted" }}
            Location: ${c.campusLocation} (${c.buildingZone})
            Time: ${c.eventTimeLabel}
            Description: ${c.description}
            Visual Summary: ${c.aiVisualSummary.orEmpty()}
            Tags: ${c.aiTags.joinToString(", ")}
            """.trimIndent()
        }

        val prompt = """
            You are the Autonomous Matchmaker Agent for Lost & Found Detective at a university campus.
            Compare the SOURCE report against the CANDIDATE opposite-type reports by analyzing:
            - Item category and physical characteristics
            - Colors, distinctive marks, and visual summaries
            - Campus location proximity and building zones
            - Event timestamps and plausibility

            SOURCE REPORT (${sourceReport.reportType}):
            ID: ${sourceReport.id}
            Title: ${sourceReport.title}
            Category: ${sourceReport.category}
            Colors: ${sourceReport.primaryColor}${if (!sourceReport.secondaryColors.isNullOrBlank()) " / ${sourceReport.secondaryColors}" else ""}
            Marks: ${sourceReport.distinctiveMarks.orEmpty().ifBlank { "None noted" }}
            Location: ${sourceReport.campusLocation} (${sourceReport.buildingZone})
            Time: ${sourceReport.eventTimeLabel}
            Description: ${sourceReport.description}
            Visual Summary: ${sourceReport.aiVisualSummary.orEmpty()}
            Tags: ${sourceReport.aiTags.joinToString(", ")}

            CANDIDATE REPORTS:
            $candidateSummaries

            Return only realistic matches with confidenceScore >= 55, sorted highest confidence first.
            For each match, write 3 concise ownership verification questions that test knowledge of the item without spoiling unique details.
        """.trimIndent()

        val jsonStr = runWithFallback(primaryMatchModel, fallbackMatchModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonStr.isBlank()) return emptyList()

        val root = JSONObject(jsonStr)
        val matchesArray = root.optJSONArray("matches") ?: return emptyList()
        val validIds = candidates.map { it.id }.toSet()
        val results = mutableListOf<AiMatchCandidate>()

        for (i in 0 until minOf(matchesArray.length(), 4)) {
            val item = matchesArray.optJSONObject(i) ?: continue
            val candidateId = item.optString("candidateReportId").trim()
            if (candidateId !in validIds) continue

            val score = item.optInt("confidenceScore", 0).coerceIn(0, 100)
            if (score < 55) continue

            val reasoning = item.optString("reasoning").trim().take(1000)
                .ifBlank { "Strong semantic and contextual alignment detected across item attributes." }

            val attrsJson = item.optJSONArray("matchedAttributes")
            val attrs = mutableListOf<String>()
            if (attrsJson != null) {
                for (j in 0 until minOf(attrsJson.length(), 6)) {
                    val attr = attrsJson.optString(j).trim()
                    if (attr.isNotBlank()) attrs.add(attr.take(50))
                }
            }

            val qJson = item.optJSONArray("verificationQuestions")
            val questions = mutableListOf<String>()
            if (qJson != null) {
                for (j in 0 until minOf(qJson.length(), 3)) {
                    val q = qJson.optString(j).trim()
                    if (q.isNotBlank()) questions.add(q.take(220))
                }
            }
            if (questions.isEmpty()) {
                questions.add("Describe one distinctive mark, sticker, or wear pattern on the item.")
                questions.add("Approximately what time and room were you last near this area?")
            }

            results.add(
                AiMatchCandidate(
                    candidateReportId = candidateId,
                    confidenceScore = score,
                    reasoning = reasoning,
                    matchedAttributes = attrs,
                    verificationQuestions = questions
                )
            )
        }
        return results.sortedByDescending { it.confidenceScore }
    }

    suspend fun judgeOwnership(
        lostReport: CampusReport?,
        foundReport: CampusReport?,
        matchCase: MatchCase,
        answers: List<String>
    ): AiVerificationJudgment {
        val qaPairs = matchCase.verificationQuestions.mapIndexed { idx, q ->
            val ans = answers.getOrNull(idx).orEmpty().ifBlank { "(No answer)" }
            "Q${idx + 1}: $q\nClaimant Answer: $ans"
        }.joinToString("\n\n")

        val prompt = """
            You are the Zero-Trust Ownership Verification Judge Agent for Lost & Found Detective.
            Evaluate whether the claimant's answers prove legitimate ownership of the matched item.

            LOST ITEM RECORD:
            Title: ${lostReport?.title ?: matchCase.lostItemTitle}
            Description: ${lostReport?.description ?: "N/A"}
            Color: ${lostReport?.primaryColor ?: "N/A"} / ${lostReport?.secondaryColors.orEmpty()}
            Distinctive Marks: ${lostReport?.distinctiveMarks.orEmpty()}
            Location: ${lostReport?.campusLocation ?: matchCase.lostLocation}
            Visual Summary: ${lostReport?.aiVisualSummary.orEmpty()}

            FOUND ITEM RECORD:
            Title: ${foundReport?.title ?: matchCase.foundItemTitle}
            Description: ${foundReport?.description ?: "N/A"}
            Color: ${foundReport?.primaryColor ?: "N/A"} / ${foundReport?.secondaryColors.orEmpty()}
            Distinctive Marks: ${foundReport?.distinctiveMarks.orEmpty()}
            Location: ${foundReport?.campusLocation ?: matchCase.foundLocation}
            Visual Summary: ${foundReport?.aiVisualSummary.orEmpty()}

            VERIFICATION Q&A:
            $qaPairs

            Scoring rubric:
            - 75..100 -> VERIFIED (specific consistent details align cleanly)
            - 45..74 -> NEEDS_REVIEW (partially consistent or slightly vague, recommend quick visual check at campus desk)
            - 0..44 -> REJECTED (contradicts item traits or blank/evasive answers)
        """.trimIndent()

        val jsonStr = runWithFallback(primaryVerificationModel, fallbackVerificationModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonStr.isBlank()) {
            throw IllegalStateException("Ownership verification judge returned an empty response.")
        }

        val json = JSONObject(jsonStr)
        return AiVerificationJudgment(
            verdict = VerificationVerdict.fromRaw(json.optString("verdict")),
            score = json.optInt("score", 50).coerceIn(0, 100),
            feedback = json.optString("feedback").trim().take(1000)
                .ifBlank { "Ownership answers evaluated against item records." }
        )
    }

    fun streamRecoveryPlan(matchCase: MatchCase): Flow<String> = flow {
        val prompt = """
            You are the AI Recovery Coordinator Agent for a university Lost & Found Detective platform.
            Draft a concise, friendly 4-line safe campus handoff plan for this verified match:
            - Lost Item: ${matchCase.lostItemTitle} (Lost near ${matchCase.lostLocation})
            - Found Item: ${matchCase.foundItemTitle} (Found near ${matchCase.foundLocation})
            - Recovery PIN: ${matchCase.handoffCode.ifBlank { "Pending verification" }}
            - Scheduled Spot: ${matchCase.handoffLocation.ifBlank { "Recommend a busy well-lit campus desk between these two spots" }}

            Include: 1) Best safe public campus handoff point, 2) Quick verification step using the PIN, 3) Reminder to confirm recovery in-app. Keep under 90 words, plain clean text.
        """.trimIndent()

        val accumulated = StringBuilder()
        var emittedFromPrimary = false
        try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                primaryCoordinatorModel.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        emittedFromPrimary = true
                        accumulated.append(delta)
                        emit(accumulated.toString())
                    }
                }
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            if (emittedFromPrimary) throw e
            Log.w(TAG, "Primary coordinator timed out; falling back", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                fallbackCoordinatorModel.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        accumulated.append(delta)
                        emit(accumulated.toString())
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (emittedFromPrimary || !isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary coordinator transient error; falling back", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                fallbackCoordinatorModel.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        accumulated.append(delta)
                        emit(accumulated.toString())
                    }
                }
            }
        }
    }
}
