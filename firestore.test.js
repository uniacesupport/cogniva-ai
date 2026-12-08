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

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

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

test("Unauthenticated user cannot read or write any user collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 1000);
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("sessions").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Unauthorized",
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Owner can create and partially update profile and tutoring sessions, rejecting immutable edits and ghost fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const updated = new Date(Date.now() - 1000);

  // UserProfile create & partial update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Scholar",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Ghost field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Scholar",
      isAdmin: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // TutoringSession create (no @DocumentId `id` field, optional null fields omitted)
  const sessionRef = aliceDb.collection("users").doc(ALICE_UID).collection("sessions").doc("sess_101");
  await assertSucceeds(
    sessionRef.set({
      userId: ALICE_UID,
      title: "Chain Rule Guided Study",
      rawInputText: "Differentiate y = (3x^2 + 1)^5",
      confirmedProblemText: "Differentiate y = (3x^2 + 1)^5",
      givenSummary: "Composite polynomial",
      requiredSummary: "dy/dx",
      missingInfoNotes: "None",
      discipline: "Mathematics",
      topic: "Differential Calculus",
      subtopic: "Composite Functions",
      activeKnowledgeComponentId: "kc_math_chain_rule",
      sessionState: "WAITING_FOR_STUDENT",
      currentStepIndex: 0,
      totalSteps: 3,
      extractionStatus: "VERIFIED",
      aiCapabilityStatus: "VERIFIED",
      independentCompleted: false,
      hintsUsedCount: 0,
      clarificationCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update preserving createdAt & userId
  await assertSucceeds(
    sessionRef.update({
      sessionState: "CLARIFICATION_REQUESTED",
      pausedFromState: "WAITING_FOR_STUDENT",
      pausedStepIndex: 0,
      clarificationCount: 1,
      updatedAt: updated,
    })
  );

  // Reject mutating immutable createdAt
  await assertFails(
    sessionRef.update({
      createdAt: updated,
      updatedAt: updated,
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("sessions").doc("sess_future").set({
      userId: ALICE_UID,
      title: "Future Test",
      discipline: "Mathematics",
      topic: "Algebra",
      sessionState: "WAITING_FOR_STUDENT",
      currentStepIndex: 0,
      totalSteps: 2,
      extractionStatus: "VERIFIED",
      aiCapabilityStatus: "VERIFIED",
      independentCompleted: false,
      hintsUsedCount: 0,
      clarificationCount: 0,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("DialogueTurn, LearningAttempt, and CustomKnowledge rules enforce ownership and verification bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 2000);

  // DialogueTurn valid write
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("sessions")
      .doc("sess_101")
      .collection("dialogue")
      .doc("turn_1")
      .set({
        userId: ALICE_UID,
        sessionId: "sess_101",
        role: "TUTOR",
        messageType: "SOCRATIC_PROMPT",
        content: "What is the inner function?",
        stepIndex: 0,
        knowledgeComponentId: "kc_math_chain_rule",
        verificationStatus: "VERIFIED",
        sampleGuidance: false,
        createdAt: created,
        updatedAt: created,
      })
  );

  // LearningAttempt valid write
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("attempts").doc("att_1").set({
      userId: ALICE_UID,
      sessionId: "sess_101",
      knowledgeComponentId: "kc_math_chain_rule",
      conceptName: "Chain Rule",
      discipline: "Mathematics",
      topic: "Differential Calculus",
      eligibleIndependent: true,
      correct: true,
      usedHint: false,
      maxHintLevel: 0,
      clarificationRequested: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // CustomKnowledge cannot falsely claim VERIFIED status from client
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("customKnowledge").doc("kc_spoof").set({
      userId: ALICE_UID,
      course: "MATH 101",
      discipline: "Mathematics",
      topic: "Calculus",
      conceptName: "Fake Theorem",
      definition: "Spoofed",
      verificationStatus: "VERIFIED",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("customKnowledge").doc("kc_valid").set({
      userId: ALICE_UID,
      course: "MATH 101",
      discipline: "Mathematics",
      topic: "Calculus",
      conceptName: "Lecturer Lemma",
      definition: "Class note lemma",
      verificationStatus: "UNVERIFIED",
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("Cross-user access is strictly denied across all subcollections", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const past = new Date(Date.now() - 5000);
    await ctx.firestore().collection("users").doc(BOB_UID).collection("sessions").doc("bob_sess").set({
      userId: BOB_UID,
      title: "Bob Private Session",
      discipline: "Physics",
      topic: "Mechanics",
      sessionState: "WAITING_FOR_STUDENT",
      currentStepIndex: 0,
      totalSteps: 2,
      extractionStatus: "VERIFIED",
      aiCapabilityStatus: "VERIFIED",
      independentCompleted: false,
      hintsUsedCount: 0,
      clarificationCount: 0,
      createdAt: past,
      updatedAt: past,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("sessions").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("sessions").doc("bob_sess").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("sessions").doc("bob_sess").update({
      title: "Hijacked",
    })
  );
});
