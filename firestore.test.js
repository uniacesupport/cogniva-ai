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
      tutoringMode: "WORKED_SOLUTION",
      updatedAt: updated,
    })
  );

  // Reject invalid tutoringMode
  await assertFails(
    sessionRef.update({
      tutoringMode: "AUTO_SOLVE_ALL",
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

  // LearningAttempt valid write (assistanceType omitted remains backward compatible)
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

  // LearningAttempt valid write with explicit assistanceType
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("attempts").doc("att_choice").set({
      userId: ALICE_UID,
      sessionId: "sess_101",
      knowledgeComponentId: "kc_math_chain_rule",
      conceptName: "Chain Rule",
      discipline: "Mathematics",
      topic: "Differential Calculus",
      eligibleIndependent: false,
      correct: true,
      usedHint: false,
      maxHintLevel: 0,
      clarificationRequested: false,
      assistanceType: "CHOICE_SCAFFOLD",
      createdAt: created,
      updatedAt: created,
    })
  );

  // LearningAttempt rejects invalid assistanceType value
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("attempts").doc("att_invalid_assist").set({
      userId: ALICE_UID,
      sessionId: "sess_101",
      knowledgeComponentId: "kc_math_chain_rule",
      conceptName: "Chain Rule",
      discipline: "Mathematics",
      topic: "Differential Calculus",
      eligibleIndependent: false,
      correct: false,
      usedHint: false,
      maxHintLevel: 0,
      clarificationRequested: false,
      assistanceType: "MAGIC_SHORTCUT",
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

test("Global STEM catalog enforces admin custom claim, soft delete, courseCount protection, and draft visibility", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const studentDb = testEnv.authenticatedContext(ALICE_UID, { admin: false }).firestore();
  const spoofedStudentDb = testEnv.authenticatedContext(BOB_UID, { role: "admin" }).firestore();
  const adminDb = testEnv.authenticatedContext("admin_01", { admin: true }).firestore();
  const past = new Date(Date.now() - 3000);
  const later = new Date(Date.now() - 1000);

  // Unauthenticated cannot read catalog or analytics
  await assertFails(unauthDb.collection("faculties").doc("fac_eng").get());
  await assertFails(unauthDb.collection("courses").doc("crs_thermo").get());
  await assertFails(unauthDb.collection("analytics").doc("crs_thermo").get());

  // Student (even with spoofed role claim, missing admin == true) cannot create faculty/dept/course
  await assertFails(
    studentDb.collection("faculties").doc("fac_eng").set({
      name: "Engineering",
      iconKey: "engineering",
      displayOrder: 0,
      isArchived: false,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(
    spoofedStudentDb.collection("faculties").doc("fac_eng").set({
      name: "Engineering",
      iconKey: "engineering",
      displayOrder: 0,
      isArchived: false,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Admin can create faculty, cannot hard-delete
  await assertSucceeds(
    adminDb.collection("faculties").doc("fac_eng").set({
      name: "Engineering",
      iconKey: "engineering",
      displayOrder: 0,
      isArchived: false,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(adminDb.collection("faculties").doc("fac_eng").delete());

  // Admin cannot set server-maintained courseCount on department
  await assertFails(
    adminDb.collection("departments").doc("dept_mech").set({
      facultyId: "fac_eng",
      name: "Mechanical Engineering",
      description: "Thermodynamics and mechanics",
      courseCount: 99,
      displayOrder: 0,
      isArchived: false,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Admin can create department without courseCount
  await assertSucceeds(
    adminDb.collection("departments").doc("dept_mech").set({
      facultyId: "fac_eng",
      name: "Mechanical Engineering",
      description: "Thermodynamics and mechanics",
      displayOrder: 0,
      isArchived: false,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(adminDb.collection("departments").doc("dept_mech").update({ courseCount: 5, updatedAt: later }));
  await assertFails(adminDb.collection("departments").doc("dept_mech").delete());

  // Signed-in students can read faculties & departments
  await assertSucceeds(studentDb.collection("faculties").doc("fac_eng").get());
  await assertSucceeds(studentDb.collection("departments").doc("dept_mech").get());

  // Admin creates a draft course (courseCode optional)
  const draftCourseRef = adminDb.collection("courses").doc("crs_thermo");
  await assertSucceeds(
    draftCourseRef.set({
      facultyId: "fac_eng",
      departmentId: "dept_mech",
      title: "Engineering Thermodynamics",
      academicLevel: "Undergraduate",
      description: "Laws of thermodynamics and cycles",
      creditUnits: 3,
      prerequisites: ["Calculus I"],
      learningObjectives: ["Apply First Law to closed systems"],
      coreTopics: ["First Law", "Entropy"],
      isPublished: false,
      isArchived: false,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Admin creates draft curriculum version
  const verRef = draftCourseRef.collection("curriculumVersions").doc("v1_draft");
  await assertSucceeds(
    verRef.set({
      courseId: "crs_thermo",
      versionNumber: 1,
      status: "draft",
      generatedBy: "gemini",
      modulesJson: '[{"id":"u1","unitNumber":1,"title":"Basics","skills":[]}]',
      createdAt: past,
    })
  );

  // Draft course and draft curriculum are hidden from students, visible to admin
  await assertFails(studentDb.collection("courses").doc("crs_thermo").get());
  await assertFails(studentDb.collection("courses").doc("crs_thermo").collection("curriculumVersions").doc("v1_draft").get());
  await assertSucceeds(adminDb.collection("courses").doc("crs_thermo").get());
  await assertSucceeds(adminDb.collection("courses").doc("crs_thermo").collection("curriculumVersions").doc("v1_draft").get());

  // Admin publishes version & course
  await assertSucceeds(verRef.update({ status: "published" }));
  await assertSucceeds(
    draftCourseRef.update({
      publishedVersionId: "v1_draft",
      isPublished: true,
      updatedAt: later,
    })
  );
  await assertFails(draftCourseRef.delete());

  // Now student can read published course & published version
  await assertSucceeds(studentDb.collection("courses").doc("crs_thermo").get());
  await assertSucceeds(studentDb.collection("courses").doc("crs_thermo").collection("curriculumVersions").doc("v1_draft").get());
});

test("Enrollments are owner-only and analytics are admin-read, server-write only", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const adminDb = testEnv.authenticatedContext("admin_01", { admin: true }).firestore();
  const past = new Date(Date.now() - 2000);

  // Owner enrollment allowed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("enrollments").doc("crs_thermo").set({
      courseId: "crs_thermo",
      curriculumVersionId: "v1_draft",
      enrolledAt: past,
    })
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("enrollments").doc("crs_thermo").get());

  // Cross-user enrollment denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("enrollments").doc("crs_thermo").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("enrollments").doc("crs_hijack").set({
      courseId: "crs_hijack",
      curriculumVersionId: "v1",
      enrolledAt: past,
    })
  );

  // Analytics: seed via disabled rules
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("analytics").doc("crs_thermo").set({
      totalEnrollments: 12,
      averageMasteryPercentage: 68.5,
      topMisconceptions: ["Sign convention for work"],
      updatedAt: past,
    });
  });

  // Student cannot read or write analytics; admin can read, cannot write
  await assertFails(aliceDb.collection("analytics").doc("crs_thermo").get());
  await assertFails(adminDb.collection("analytics").doc("crs_thermo").set({ totalEnrollments: 999 }));
  await assertSucceeds(adminDb.collection("analytics").doc("crs_thermo").get());
});

