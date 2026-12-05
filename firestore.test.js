const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_uid_1";
const ADMIN_EMAIL = "principal@school.in";
const TEACHER_UID = "teacher_uid_2";
const TEACHER_EMAIL = "teacher@school.in";
const OUTSIDER_UID = "outsider_uid_3";
const OUTSIDER_EMAIL = "stranger@gmail.com";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function verifiedAuth(uid, email) {
  return testEnv
    .authenticatedContext(uid, { email, email_verified: true })
    .firestore();
}

function unverifiedAuth(uid, email) {
  return testEnv
    .authenticatedContext(uid, { email, email_verified: false })
    .firestore();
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

async function seedBootstrappedSchool() {
  const past = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("staff").doc(ADMIN_EMAIL).set({
      email: ADMIN_EMAIL,
      role: "admin",
      name: "प्राचार्य",
      uid: ADMIN_UID,
      createdAt: past,
    });
    await db.collection("staff").doc(TEACHER_EMAIL).set({
      email: TEACHER_EMAIL,
      role: "teacher",
      name: "शिक्षक",
      uid: TEACHER_UID,
      createdAt: past,
    });
    await db.collection("school").doc("main").set({
      name: "शासकीय उच्चतर माध्यमिक शाला पिपलोद खास",
      callTime: "12:00",
      callsEnabled: true,
      skipSunday: true,
      holidays: ["2026-08-15"],
      retryCount: 2,
      retryGapMin: 15,
      scriptTemplate:
        "नमस्ते, मैं {school} से बोल रहा हूँ। आपका {relation} {student} आज स्कूल नहीं {verb}। कृपया बताइए, इसका क्या कारण है?",
      updatedAt: past,
      updatedBy: ADMIN_EMAIL,
    });
    await db.collection("classes").doc("class_9").set({
      grade: 9,
      hasSections: true,
      createdAt: past,
    });
    await db
      .collection("classes")
      .doc("class_9")
      .collection("sections")
      .doc("sec_a")
      .set({
        name: "A",
        createdAt: past,
      });
  });
}

test("Unauthenticated users cannot read or write any collection", async () => {
  await seedBootstrappedSchool();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("school").doc("main").get());
  await assertFails(unauthDb.collection("staff").get());
  await assertFails(unauthDb.collection("students").get());
  await assertFails(unauthDb.collection("absences").get());
  await assertFails(
    unauthDb.collection("students").doc("s1").set({ name: "Hack" })
  );
});

test("First user to sign in can atomically bootstrap admin, school/main, and classes", async () => {
  const adminDb = verifiedAuth(ADMIN_UID, ADMIN_EMAIL);
  const now = new Date(Date.now() - 1000);
  const batch = adminDb.batch();
  batch.set(adminDb.collection("staff").doc(ADMIN_EMAIL), {
    email: ADMIN_EMAIL,
    role: "admin",
    name: "प्राचार्य",
    uid: ADMIN_UID,
    createdAt: now,
  });
  batch.set(adminDb.collection("school").doc("main"), {
    name: "शासकीय उच्चतर माध्यमिक शाला पिपलोद खास",
    callTime: "12:00",
    callsEnabled: true,
    skipSunday: true,
    holidays: [],
    retryCount: 2,
    retryGapMin: 15,
    scriptTemplate: "नमस्ते {school}",
    updatedAt: now,
    updatedBy: ADMIN_EMAIL,
  });
  batch.set(adminDb.collection("classes").doc("class_9"), {
    grade: 9,
    hasSections: true,
    createdAt: now,
  });
  await assertSucceeds(batch.commit());
});

test("Non-staff signed-in user and unverified email are denied all reads/writes", async () => {
  await seedBootstrappedSchool();
  const outsiderDb = verifiedAuth(OUTSIDER_UID, OUTSIDER_EMAIL);
  await assertFails(outsiderDb.collection("school").doc("main").get());
  await assertFails(outsiderDb.collection("students").get());
  await assertFails(outsiderDb.collection("absences").get());
  await assertFails(
    outsiderDb.collection("staff").doc(OUTSIDER_EMAIL).set({
      email: OUTSIDER_EMAIL,
      role: "admin",
      name: "Attacker",
      createdAt: new Date(Date.now() - 1000),
    })
  );

  // Email spoofing test: matching admin email with email_verified: false must fail
  const spoofDb = unverifiedAuth("spoof_uid", ADMIN_EMAIL);
  await assertFails(spoofDb.collection("school").doc("main").get());
  await assertFails(spoofDb.collection("students").get());
});

test("Teacher cannot edit school settings, staff list, or delete classes, but can manage sections, students, and absences", async () => {
  await seedBootstrappedSchool();
  const teacherDb = verifiedAuth(TEACHER_UID, TEACHER_EMAIL);
  const now = new Date(Date.now() - 1000);

  // Denied for teacher:
  await assertFails(
    teacherDb.collection("school").doc("main").update({
      callTime: "13:00",
      updatedAt: now,
      updatedBy: TEACHER_EMAIL,
    })
  );
  await assertFails(
    teacherDb.collection("staff").doc("new@school.in").set({
      email: "new@school.in",
      role: "teacher",
      name: "New",
      createdAt: now,
    })
  );
  await assertFails(
    teacherDb.collection("staff").doc(TEACHER_EMAIL).update({
      role: "admin",
      updatedAt: now,
    })
  );
  await assertFails(teacherDb.collection("classes").doc("class_9").delete());

  // Allowed for teacher: sections, students, absences, callRuns
  await assertSucceeds(
    teacherDb
      .collection("classes")
      .doc("class_9")
      .collection("sections")
      .doc("sec_b")
      .set({ name: "B", createdAt: now })
  );

  await assertSucceeds(
    teacherDb.collection("students").doc("stu_1").set({
      name: "राहुल वर्मा",
      gender: "boy",
      guardianName: "रमेश वर्मा",
      guardianPhone: "+919876543210",
      rollNo: "12",
      grade: 9,
      sectionId: "sec_a",
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject invalid phone format or ghost field `id`
  await assertFails(
    teacherDb.collection("students").doc("stu_bad").set({
      id: "stu_bad",
      name: "Bad",
      gender: "boy",
      guardianPhone: "9876543210",
      grade: 9,
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    teacherDb.collection("absences").doc("2026-12-04_stu_1").set({
      date: "2026-12-04",
      studentId: "stu_1",
      studentName: "राहुल वर्मा",
      gender: "boy",
      guardianPhone: "+919876543210",
      grade: 9,
      sectionId: "sec_a",
      markedBy: TEACHER_EMAIL,
      markedAt: now,
      callStatus: "none",
      attempts: 0,
    })
  );

  await assertSucceeds(
    teacherDb.collection("callRuns").doc("2026-12-04").set({
      status: "queued",
      requestedBy: TEACHER_EMAIL,
      totalCalls: 1,
      updatedAt: now,
    })
  );

  // Undo absence (delete)
  await assertSucceeds(
    teacherDb.collection("absences").doc("2026-12-04_stu_1").delete()
  );
});

test("Admin can manage staff, school settings, and future timestamp is rejected", async () => {
  await seedBootstrappedSchool();
  const adminDb = verifiedAuth(ADMIN_UID, ADMIN_EMAIL);
  const now = new Date(Date.now() - 1000);
  const future = new Date(Date.now() + 60000);

  await assertSucceeds(
    adminDb.collection("staff").doc("newteacher@school.in").set({
      email: "newteacher@school.in",
      role: "teacher",
      name: "सुनीता शर्मा",
      createdAt: now,
    })
  );

  await assertSucceeds(
    adminDb.collection("school").doc("main").update({
      callTime: "12:30",
      retryCount: 3,
      updatedAt: now,
      updatedBy: ADMIN_EMAIL,
    })
  );

  // Reject future timestamp
  await assertFails(
    adminDb.collection("school").doc("main").update({
      callTime: "13:00",
      updatedAt: future,
      updatedBy: ADMIN_EMAIL,
    })
  );
});
