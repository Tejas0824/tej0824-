import { getGenerativeModel, Schema } from "https://www.gstatic.com/firebasejs/12.1.0/firebase-ai.js";
import { ITEM_CATEGORIES } from "./firebase-service.js";

const PRIMARY_MODEL = "gemini-4-hydrogen";
const FALLBACK_MODEL = "gemini-3.5-flash-lite";
const PRIMARY_TIMEOUT_MS = 25000;
const FALLBACK_TIMEOUT_MS = 35000;

const CATEGORY_ENUM = ITEM_CATEGORIES.map((c) => c.id);

function withTimeout(promise, ms) {
  let timer;
  const timeoutPromise = new Promise((_, reject) => {
    timer = setTimeout(() => {
      const err = new Error("AI request timed out.");
      err.isTimeout = true;
      reject(err);
    }, ms);
  });
  return Promise.race([promise, timeoutPromise]).finally(() => clearTimeout(timer));
}

function isTransientError(err) {
  if (!err) return false;
  if (err.isTimeout) return true;
  const msg = String(err.message || err).toLowerCase();
  if (msg.includes("app check") || /\b(400|401|403)\b/.test(msg)) {
    return false;
  }
  return (
    /\b(429|503|504)\b/.test(msg) ||
    msg.includes("overloaded") ||
    msg.includes("unavailable") ||
    msg.includes("quota") ||
    msg.includes("rate limit") ||
    msg.includes("resource_exhausted")
  );
}

async function runStreamedJsonWithFallback(ai, schema, maxOutputTokens, promptParts) {
  const makeModel = (modelName, thinkingLevel) =>
    getGenerativeModel(ai, {
      model: modelName,
      generationConfig: {
        responseMimeType: "application/json",
        responseSchema: schema,
        maxOutputTokens,
        thinkingConfig: { thinkingLevel }
      }
    });

  const execute = async (model) => {
    const result = await model.generateContentStream(promptParts);
    let buffer = "";
    for await (const chunk of result.stream) {
      const delta = chunk.text();
      if (delta) buffer += delta;
    }
    return buffer;
  };

  try {
    return await withTimeout(execute(makeModel(PRIMARY_MODEL, "LOW")), PRIMARY_TIMEOUT_MS);
  } catch (err) {
    if (!isTransientError(err)) throw err;
    console.warn("Primary AI model failed transiently; failing over to flash-lite:", err);
    return await withTimeout(execute(makeModel(FALLBACK_MODEL, "MINIMAL")), FALLBACK_TIMEOUT_MS);
  }
}

// --- Agent 1: Vision & Intake Detective ---

const visionSchema = Schema.object({
  properties: {
    suggestedTitle: Schema.string({ description: "Concise 3-6 word item title" }),
    category: Schema.enumString({ enum: CATEGORY_ENUM, description: "Best matching category" }),
    primaryColor: Schema.string({ description: "Dominant physical color" }),
    secondaryColors: Schema.string({ description: "Secondary colors or material finish" }),
    distinctiveMarks: Schema.string({ description: "Scratches, stickers, logos, or identifying traits" }),
    visualSummary: Schema.string({ description: "2-sentence forensic summary for cross-matching" }),
    tags: Schema.array({ items: Schema.string(), description: "Up to 8 lowercase keywords" })
  }
});

export async function analyzeItemPhoto(ai, { base64Image, mimeType, userNotes, reportType }) {
  const parts = [];
  if (base64Image) {
    parts.push({
      inlineData: {
        data: base64Image,
        mimeType: mimeType || "image/jpeg"
      }
    });
  }
  parts.push(
    [
      "You are the Vision Intake Detective for a university Lost & Found AI recovery platform.",
      `Inspect the uploaded image (if present) and student notes for this ${reportType} report.`,
      `Student notes: "${(userNotes || "No additional notes provided.").trim()}"`,
      "Extract accurate forensic attributes without fabricating invisible serial numbers."
    ].join("\n")
  );

  const jsonStr = await runStreamedJsonWithFallback(ai, visionSchema, 4096, parts);
  if (!jsonStr.trim()) throw new Error("Vision AI returned an empty response.");
  const data = JSON.parse(jsonStr);

  return {
    suggestedTitle: String(data.suggestedTitle || "").trim().slice(0, 100),
    category: CATEGORY_ENUM.includes(data.category) ? data.category : "OTHER",
    primaryColor: String(data.primaryColor || "Unknown").trim().slice(0, 45),
    secondaryColors: String(data.secondaryColors || "").trim().slice(0, 75),
    distinctiveMarks: String(data.distinctiveMarks || "").trim().slice(0, 450),
    visualSummary: String(data.visualSummary || "").trim().slice(0, 900),
    tags: Array.isArray(data.tags)
      ? data.tags.map((t) => String(t).trim().slice(0, 30)).filter(Boolean).slice(0, 8)
      : []
  };
}

// --- Agent 2: Autonomous Cross-Campus Matchmaker ---

const matchSchema = Schema.object({
  properties: {
    matches: Schema.array({
      description: "Ranked matches with confidenceScore >= 55 (up to 4)",
      items: Schema.object({
        properties: {
          candidateReportId: Schema.string({ description: "Exact document ID of matching candidate" }),
          confidenceScore: Schema.integer({ description: "Overall match percentage 0..100" }),
          reasoning: Schema.string({ description: "Clear 2-sentence forensic comparison" }),
          matchedAttributes: Schema.array({ items: Schema.string(), description: "3-5 short attribute chips" }),
          verificationQuestions: Schema.array({
            items: Schema.string(),
            description: "Exactly 3 fair ownership verification questions without spoiling hidden marks"
          })
        }
      })
    })
  }
});

export async function discoverMatches(ai, sourceReport, candidates) {
  if (!candidates.length) return [];

  const candidateBlock = candidates
    .slice(0, 15)
    .map(
      (c) => `ID: ${c.id}
Type: ${c.reportType}
Title: ${c.title}
Category: ${c.category}
Colors: ${c.primaryColor}${c.secondaryColors ? ` / ${c.secondaryColors}` : ""}
Marks: ${c.distinctiveMarks || "None noted"}
Location: ${c.campusLocation} (${c.buildingZone})
Time: ${c.eventTimeLabel}
Description: ${c.description}
Visual Summary: ${c.aiVisualSummary || ""}
Tags: ${(c.aiTags || []).join(", ")}`
    )
    .join("\n\n");

  const prompt = `You are the Autonomous Matchmaker Agent for Lost & Found Detective at a university campus.
Compare the SOURCE report against the CANDIDATE opposite-type reports by analyzing category, physical characteristics, colors, distinctive marks, visual summaries, campus proximity, and timestamps.

SOURCE REPORT (${sourceReport.reportType}):
ID: ${sourceReport.id}
Title: ${sourceReport.title}
Category: ${sourceReport.category}
Colors: ${sourceReport.primaryColor}${sourceReport.secondaryColors ? ` / ${sourceReport.secondaryColors}` : ""}
Marks: ${sourceReport.distinctiveMarks || "None noted"}
Location: ${sourceReport.campusLocation} (${sourceReport.buildingZone})
Time: ${sourceReport.eventTimeLabel}
Description: ${sourceReport.description}
Visual Summary: ${sourceReport.aiVisualSummary || ""}
Tags: ${(sourceReport.aiTags || []).join(", ")}

CANDIDATE REPORTS:
${candidateBlock}

Return only realistic matches with confidenceScore >= 55, sorted highest confidence first.
For each match, write 3 concise ownership verification questions that confirm real ownership without spoiling unique identifying details.`;

  const jsonStr = await runStreamedJsonWithFallback(ai, matchSchema, 6144, prompt);
  if (!jsonStr.trim()) return [];
  const parsed = JSON.parse(jsonStr);
  const validIds = new Set(candidates.map((c) => c.id));

  return (parsed.matches || [])
    .filter((m) => validIds.has(m.candidateReportId) && Number(m.confidenceScore) >= 55)
    .slice(0, 4)
    .map((m) => ({
      candidateReportId: m.candidateReportId,
      confidenceScore: Math.max(0, Math.min(100, Math.round(Number(m.confidenceScore) || 0))),
      reasoning: String(m.reasoning || "Strong semantic and spatial alignment detected.").slice(0, 1000),
      matchedAttributes: Array.isArray(m.matchedAttributes)
        ? m.matchedAttributes.map((a) => String(a).trim().slice(0, 50)).filter(Boolean).slice(0, 6)
        : [],
      verificationQuestions:
        Array.isArray(m.verificationQuestions) && m.verificationQuestions.length
          ? m.verificationQuestions.map((q) => String(q).trim().slice(0, 220)).filter(Boolean).slice(0, 3)
          : [
              "Describe one distinctive mark, sticker, or wear pattern on this item.",
              "Approximately what time and campus area were you last with this item?"
            ]
    }))
    .sort((a, b) => b.confidenceScore - a.confidenceScore);
}

// --- Agent 3: Zero-Trust Ownership Verification Judge ---

const verificationSchema = Schema.object({
  properties: {
    verdict: Schema.enumString({ enum: ["VERIFIED", "NEEDS_REVIEW", "REJECTED"] }),
    score: Schema.integer({ description: "Ownership consistency score 0..100" }),
    feedback: Schema.string({ description: "Concise 2-sentence explanation of the verdict" })
  }
});

export async function judgeOwnership(ai, lostReport, foundReport, matchCase, answers) {
  const qa = (matchCase.verificationQuestions || [])
    .map((q, i) => `Q${i + 1}: ${q}\nClaimant Answer: ${(answers[i] || "").trim() || "(No answer)"}`)
    .join("\n\n");

  const prompt = `You are the Zero-Trust Ownership Verification Judge Agent for Lost & Found Detective.
Evaluate whether the claimant's answers demonstrate legitimate ownership.

LOST ITEM RECORD:
Title: ${lostReport?.title || matchCase.lostItemTitle}
Description: ${lostReport?.description || "N/A"}
Color: ${lostReport?.primaryColor || "N/A"} / ${lostReport?.secondaryColors || ""}
Marks: ${lostReport?.distinctiveMarks || "N/A"}
Location: ${lostReport?.campusLocation || matchCase.lostLocation}
Visual Summary: ${lostReport?.aiVisualSummary || ""}

FOUND ITEM RECORD:
Title: ${foundReport?.title || matchCase.foundItemTitle}
Description: ${foundReport?.description || "N/A"}
Color: ${foundReport?.primaryColor || "N/A"} / ${foundReport?.secondaryColors || ""}
Marks: ${foundReport?.distinctiveMarks || "N/A"}
Location: ${foundReport?.campusLocation || matchCase.foundLocation}
Visual Summary: ${foundReport?.aiVisualSummary || ""}

VERIFICATION Q&A:
${qa}

Scoring rubric:
- 75..100 -> VERIFIED
- 45..74 -> NEEDS_REVIEW
- 0..44 -> REJECTED`;

  const jsonStr = await runStreamedJsonWithFallback(ai, verificationSchema, 4096, prompt);
  if (!jsonStr.trim()) throw new Error("Ownership verification judge returned an empty response.");
  const data = JSON.parse(jsonStr);
  const allowed = ["VERIFIED", "NEEDS_REVIEW", "REJECTED"];

  return {
    verdict: allowed.includes(data.verdict) ? data.verdict : "NEEDS_REVIEW",
    score: Math.max(0, Math.min(100, Math.round(Number(data.score) || 50))),
    feedback: String(data.feedback || "Ownership answers evaluated against item records.").slice(0, 1000)
  };
}

// --- Agent 4: Streaming AI Recovery Coordinator ---

export async function streamRecoveryPlan(ai, matchCase, onChunk) {
  const prompt = `You are the AI Recovery Coordinator Agent for a university Lost & Found Detective platform.
Draft a concise, executive 4-line safe campus handoff plan for this case:
- Lost Item: ${matchCase.lostItemTitle} (Lost near ${matchCase.lostLocation})
- Found Item: ${matchCase.foundItemTitle} (Found near ${matchCase.foundLocation})
- Recovery PIN: ${matchCase.handoffCode || "Pending verification"}
- Selected Spot: ${matchCase.handoffLocation || "Recommend a staffed campus security or library desk"}

Include: 1) Best staffed public handoff location, 2) Quick PIN check step, 3) Reminder to confirm recovery in-app for chain-of-custody closure. Keep under 90 words, crisp plain text.`;

  const runStream = async (modelName, thinkingLevel) => {
    const model = getGenerativeModel(ai, {
      model: modelName,
      generationConfig: {
        maxOutputTokens: 1024,
        thinkingConfig: { thinkingLevel }
      }
    });
    const res = await model.generateContentStream(prompt);
    let full = "";
    for await (const chunk of res.stream) {
      const delta = chunk.text();
      if (delta) {
        full += delta;
        onChunk(full);
      }
    }
    return full;
  };

  let receivedPrimary = false;
  try {
    return await withTimeout(
      runStream(PRIMARY_MODEL, "LOW").then((txt) => {
        if (txt) receivedPrimary = true;
        return txt;
      }),
      PRIMARY_TIMEOUT_MS
    );
  } catch (err) {
    if (receivedPrimary || !isTransientError(err)) throw err;
    return await withTimeout(runStream(FALLBACK_MODEL, "MINIMAL"), FALLBACK_TIMEOUT_MS);
  }
}

// --- Client-Side Image Optimization (Matches Android <= 170KB Thumbnail Budget) ---

export function compressPhotoForWeb(file) {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onerror = () => reject(new Error("Could not read selected image."));
    reader.onload = () => {
      const img = new Image();
      img.onerror = () => reject(new Error("Invalid image format."));
      img.onload = () => {
        const makeResized = (maxDim, quality) => {
          const maxSide = Math.max(img.width, img.height);
          const scale = maxSide > maxDim ? maxDim / maxSide : 1;
          const canvas = document.createElement("canvas");
          canvas.width = Math.max(1, Math.round(img.width * scale));
          canvas.height = Math.max(1, Math.round(img.height * scale));
          const ctx = canvas.getContext("2d");
          ctx.drawImage(img, 0, 0, canvas.width, canvas.height);
          const dataUrl = canvas.toDataURL("image/jpeg", quality);
          return {
            dataUrl,
            base64: dataUrl.split(",")[1] || ""
          };
        };

        const aiPayload = makeResized(1024, 0.82);
        const thumb = makeResized(360, 0.65);

        resolve({
          previewDataUrl: aiPayload.dataUrl,
          aiBase64: aiPayload.base64,
          thumbnailBase64: thumb.base64.length <= 170000 ? thumb.base64 : null,
          mimeType: "image/jpeg"
        });
      };
      img.src = String(reader.result);
    };
    reader.readAsDataURL(file);
  });
}
