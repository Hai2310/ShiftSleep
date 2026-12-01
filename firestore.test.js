const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "nurse_alice_01";
const BOB_UID = "nurse_bob_02";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validUserProfile(uid, ts) {
  return {
    userId: uid,
    displayName: "Alex RN",
    role: "Registered Nurse (12h)",
    shiftPattern: "12h Nights",
    timezone: "America/New_York",
    targetSleepMin: 480,
    commuteMin: 25,
    prepMin: 45,
    windDownMin: 30,
    caffeineBufferMin: 480,
    planTier: "free",
    referralCode: "RN7K2P",
    proBonusDays: 0,
    onboardingCompleted: true,
    notifyMainSleep: true,
    notifyPreShiftNap: true,
    notifyWakeAlarm: true,
    notifyCaffeineCutoff: true,
    healthConnectEnabled: false,
    sunglassesReminder: true,
    paywallVariant: "A",
    paywallTriggerCount: 0,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validShift(uid, ts) {
  const start = Date.now();
  return {
    userId: uid,
    startEpochMs: start,
    endEpochMs: start + 12 * 3600 * 1000,
    shiftType: "night",
    source: "template",
    timezone: "America/New_York",
    unitLabel: "ICU Night",
    createdAt: ts,
    updatedAt: ts,
  };
}

function validSleepLog(uid, ts) {
  const end = Date.now();
  return {
    userId: uid,
    startEpochMs: end - 360 * 60 * 1000,
    endEpochMs: end,
    durationMin: 360,
    source: "day_sleep",
    alertnessRating: 4,
    drowsyDrivingFlag: false,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validNapSession(uid, ts) {
  const end = Date.now();
  return {
    userId: uid,
    plannedMin: 90,
    actualMin: 88,
    startedEpochMs: end - 88 * 60 * 1000,
    endedEpochMs: end,
    alertnessAfter: 4,
    soundType: "brown_noise",
    createdAt: ts,
    updatedAt: ts,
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

test("Unauthenticated users cannot read or write profiles, shifts, logs, naps, or buddy groups", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = new Date(Date.now() - 2000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validUserProfile(ALICE_UID, ts)));
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("shifts").get());
  await assertFails(unauthDb.collection("buddy_groups").doc("ICU7PM").get());
  await assertFails(unauthDb.collection("buddy_groups").get());
});

test("User profile: owner create, partial update, shadow-field rejection, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validUserProfile(ALICE_UID, created))
  );

  // Partial update allowed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      targetSleepMin: 450,
      commuteMin: 30,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost/shadow field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp spoofing
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      commuteMin: 20,
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject cross-user read and write
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      commuteMin: 90,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Shifts, sleep_logs, and nap_sessions subcollections: owner CRUD & cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  // Shifts
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("shifts").doc("shift_1").set(validShift(ALICE_UID, ts))
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("shifts").get()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("shifts").doc("shift_1").update({
      shiftType: "day",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // Reject @DocumentId "id" key in body
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("shifts").doc("shift_2").set({
      ...validShift(ALICE_UID, ts),
      id: "shift_2",
    })
  );
  // Cross-user denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("shifts").get());

  // Sleep logs
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("sleep_logs").doc("log_1").set(validSleepLog(ALICE_UID, ts))
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("sleep_logs").get()
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("sleep_logs").get());

  // Nap sessions
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("nap_sessions").doc("nap_1").set(validNapSession(ALICE_UID, ts))
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("nap_sessions").get()
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("nap_sessions").get());
});

test("Buddy groups: create, invite-code join, member streak sync, scoped list, unfiltered list denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 8000);

  await assertSucceeds(
    aliceDb.collection("buddy_groups").doc("ICU7PM").set({
      name: "ICU 7P-7A Crew",
      inviteCode: "ICU7PM",
      createdBy: ALICE_UID,
      streakDays: 1,
      memberUids: [ALICE_UID],
      memberCount: 1,
      lastSyncDate: "2026-11-30",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Scoped list matches rule
  await assertSucceeds(
    aliceDb.collection("buddy_groups").where("memberUids", "array-contains", ALICE_UID).get()
  );

  // Unfiltered list rejected
  await assertFails(aliceDb.collection("buddy_groups").get());
  await assertFails(bobDb.collection("buddy_groups").get());

  // Bob looks up group by invite code and joins atomically
  await assertSucceeds(bobDb.collection("buddy_groups").doc("ICU7PM").get());
  await assertSucceeds(
    bobDb.collection("buddy_groups").doc("ICU7PM").update({
      memberUids: [ALICE_UID, BOB_UID],
      memberCount: 2,
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Bob as member can sync streak
  await assertSucceeds(
    bobDb.collection("buddy_groups").doc("ICU7PM").update({
      streakDays: 2,
      lastSyncDate: "2026-12-01",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Bob cannot delete Alice's group or hijack createdBy
  await assertFails(bobDb.collection("buddy_groups").doc("ICU7PM").delete());
  await assertFails(
    bobDb.collection("buddy_groups").doc("ICU7PM").update({
      createdBy: BOB_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
