const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_student_01";
const BOB_UID = "bob_student_02";
const CHARLIE_UID = "charlie_outsider_03";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msAgo = 5000) {
  return new Date(Date.now() - msAgo);
}

function makeReportPayload(uid, reportType = "LOST", overrides = {}) {
  const ts = pastDate(8000);
  return {
    reporterUid: uid,
    reporterAlias: uid === ALICE_UID ? "Alice" : "Bob",
    reportType,
    title: reportType === "LOST" ? "Midnight Blue AirPods Pro Case" : "Found Wireless Earbuds Case",
    description: "Matte midnight blue silicone case with a small silver star sticker on the hinge.",
    category: "ELECTRONICS",
    primaryColor: "Blue",
    secondaryColors: "Silver",
    distinctiveMarks: "Silver star sticker on back hinge",
    campusLocation: "Science Library 3rd Floor",
    buildingZone: "North Quad",
    eventTimeLabel: "Today, 2:15 PM",
    aiVisualSummary: "Compact oval charging case in matte navy silicone sleeve.",
    aiTags: ["airpods", "earbuds", "blue", "star-sticker"],
    status: "OPEN",
    visibility: "CAMPUS",
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function makeMatchCasePayload(createdByUid, participantUids, lostReportId, foundReportId, overrides = {}) {
  const ts = pastDate(5000);
  return {
    createdByUid,
    participantUids,
    lostReportId,
    foundReportId,
    lostItemTitle: "Midnight Blue AirPods Pro Case",
    foundItemTitle: "Found Wireless Earbuds Case",
    lostLocation: "Science Library 3rd Floor",
    foundLocation: "Science Library Lobby Desk",
    category: "ELECTRONICS",
    confidenceScore: 92,
    aiMatchReasoning: "Strong visual, color, and spatial proximity match within Science Library.",
    matchedAttributes: ["Category: Electronics", "Color: Blue", "Same Building"],
    verificationQuestions: [
      "What small decorative sticker is attached to the back of the case?",
      "Which brand or model of earbuds is inside?",
      "What floor were you studying on before misplacing it?",
    ],
    verificationAnswers: [],
    verificationVerdict: "PENDING",
    verificationAiScore: 0,
    verificationAiFeedback: "",
    status: "POTENTIAL_MATCH",
    handoffLocation: "",
    handoffTimeSlot: "",
    handoffCode: "",
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

// --- 1. UNAUTHENTICATED DENIAL ---

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("campus_reports").where("visibility", "==", "CAMPUS").get());
  await assertFails(unauthDb.collection("campus_reports").doc("rep_unauth").set(makeReportPayload(ALICE_UID)));
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("match_cases").where("participantUids", "array-contains", ALICE_UID).get());
});

// --- 2. PRIVATE USER PROFILES & NOTIFICATIONS (PII ISOLATION) ---

test("User profile enforces owner-only PII isolation and blocks ghost fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Lin",
      email: "alice@campus.edu",
      campusAffiliation: "Computer Science",
      reportsCount: 0,
      recoveriesCount: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Owner can read and partial-update
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      reportsCount: 1,
      updatedAt: pastDate(1000),
    })
  );

  // Cross-user PII read/write denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Hijacked" }));
  await assertFails(aliceDb.collection("users").get());

  // Shadow update with ghost field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastDate(1000),
    })
  );

  // Tampered future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Future Alice",
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("User notifications are strictly owner-scoped and wildcard-listable", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Empty collection list succeeds for owner (wildcard isolated)
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("notifications").get());

  // Create notification
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("notifications").doc("notif_1").set({
      userId: ALICE_UID,
      title: "High-Confidence Match (92%)",
      body: "AI Detective spotted a matching wireless earbuds case at Science Library.",
      alertType: "MATCH_FOUND",
      relatedCaseId: "case_1",
      seen: false,
      createdAt: pastDate(2000),
    })
  );

  // Mark seen succeeds; tampering body fails
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("notifications").doc("notif_1").update({ seen: true })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("notifications").doc("notif_1").update({
      seen: true,
      title: "Tampered",
    })
  );

  // Bob cannot read or list Alice's notifications
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("notifications").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("notifications").doc("notif_1").get());
});

// --- 3. CAMPUS REPORTS (QUERY ALIGNMENT, OWNERSHIP, TERMINAL LOCK) ---

test("Campus reports support filtered campus discovery, owner edits, and terminal lock", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("campus_reports").doc("rep_lost_1").set(makeReportPayload(ALICE_UID, "LOST"))
  );

  // Reject extra @DocumentId 'id' field in payload
  await assertFails(
    aliceDb.collection("campus_reports").doc("rep_bad_id").set(
      makeReportPayload(ALICE_UID, "LOST", { id: "rep_bad_id" })
    )
  );

  // Reject identity spoofing
  await assertFails(
    bobDb.collection("campus_reports").doc("rep_spoof").set(makeReportPayload(ALICE_UID, "FOUND"))
  );

  // Filtered Kotlin queries succeed; unfiltered list query fails
  await assertSucceeds(bobDb.collection("campus_reports").where("visibility", "==", "CAMPUS").get());
  await assertSucceeds(aliceDb.collection("campus_reports").where("reporterUid", "==", ALICE_UID).get());
  await assertFails(bobDb.collection("campus_reports").get());

  // Bob cannot edit or delete Alice's report
  await assertFails(
    bobDb.collection("campus_reports").doc("rep_lost_1").update({
      status: "MATCHED",
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(bobDb.collection("campus_reports").doc("rep_lost_1").delete());

  // Alice can transition OPEN -> RECOVERED, then terminal state locks further updates
  await assertSucceeds(
    aliceDb.collection("campus_reports").doc("rep_lost_1").update({
      status: "RECOVERED",
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    aliceDb.collection("campus_reports").doc("rep_lost_1").update({
      title: "Cannot edit recovered report",
      updatedAt: pastDate(500),
    })
  );
});

// --- 4. MATCH CASES & RECOVERY MESSAGES (PARTICIPANT ISOLATION + PARENT GATE) ---

test("Match cases enforce report existence, participant isolation, action updates, and recovery chat", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();

  // Seed lost & found reports
  await assertSucceeds(
    aliceDb.collection("campus_reports").doc("rep_lost_1").set(makeReportPayload(ALICE_UID, "LOST"))
  );
  await assertSucceeds(
    bobDb.collection("campus_reports").doc("rep_found_1").set(makeReportPayload(BOB_UID, "FOUND"))
  );

  // Orphan match case referencing nonexistent report fails
  await assertFails(
    aliceDb.collection("match_cases").doc("case_orphan").set(
      makeMatchCasePayload(ALICE_UID, [ALICE_UID, BOB_UID], "rep_lost_1", "missing_report")
    )
  );

  // Valid match case succeeds
  await assertSucceeds(
    aliceDb.collection("match_cases").doc("case_1").set(
      makeMatchCasePayload(ALICE_UID, [ALICE_UID, BOB_UID], "rep_lost_1", "rep_found_1")
    )
  );

  // Participant filtered queries succeed; outsider and unfiltered fail
  await assertSucceeds(
    aliceDb.collection("match_cases").where("participantUids", "array-contains", ALICE_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("match_cases").where("participantUids", "array-contains", BOB_UID).get()
  );
  await assertFails(charlieDb.collection("match_cases").doc("case_1").get());
  await assertFails(aliceDb.collection("match_cases").get());

  // Action 1: Verification submission & AI verdict
  await assertSucceeds(
    aliceDb.collection("match_cases").doc("case_1").update({
      verificationAnswers: ["Silver star sticker", "AirPods Pro 2", "3rd floor quiet zone"],
      verificationVerdict: "VERIFIED",
      verificationAiScore: 95,
      verificationAiFeedback: "All three ownership traits match the found item record.",
      status: "VERIFIED_OWNERSHIP",
      handoffCode: "LFD-482910",
      updatedAt: pastDate(1000),
    })
  );

  // Action 2: Schedule handoff
  await assertSucceeds(
    bobDb.collection("match_cases").doc("case_1").update({
      handoffLocation: "Student Union Info Desk",
      handoffTimeSlot: "Today 4:30 PM",
      status: "HANDOFF_SCHEDULED",
      updatedAt: pastDate(800),
    })
  );

  // Recovery chat messages: participants succeed, outsider denied, append-only enforced
  await assertSucceeds(
    aliceDb.collection("match_cases").doc("case_1").collection("messages").doc("msg_1").set({
      senderUid: ALICE_UID,
      senderAlias: "Alice",
      senderRole: "STUDENT",
      participantUids: [ALICE_UID, BOB_UID],
      text: "On my way to the Student Union Info Desk with code LFD-482910!",
      createdAt: pastDate(700),
    })
  );
  await assertSucceeds(
    bobDb.collection("match_cases").doc("case_1").collection("messages")
      .where("participantUids", "array-contains", BOB_UID).get()
  );
  await assertFails(
    charlieDb.collection("match_cases").doc("case_1").collection("messages").doc("msg_bad").set({
      senderUid: CHARLIE_UID,
      senderAlias: "Charlie",
      senderRole: "STUDENT",
      participantUids: [ALICE_UID, CHARLIE_UID],
      text: "Sneaking in",
      createdAt: pastDate(600),
    })
  );
  await assertFails(
    aliceDb.collection("match_cases").doc("case_1").collection("messages").doc("msg_1").update({ text: "Edited" })
  );

  // Action 3: Complete recovery -> terminal lock blocks subsequent mutations
  await assertSucceeds(
    aliceDb.collection("match_cases").doc("case_1").update({
      status: "RECOVERED",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    bobDb.collection("match_cases").doc("case_1").update({
      status: "DISMISSED",
      updatedAt: pastDate(400),
    })
  );
});
