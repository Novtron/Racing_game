const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_racer_1";
const BOB_UID = "bob_racer_2";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProfile(uid, ts) {
  return {
    userId: uid,
    driverName: "Bill Racer",
    coins: 1500,
    gems: 25,
    trophies: 120,
    cupsWon: 2,
    totalDistanceMeters: 1450,
    selectedVehicleId: "hill_climber",
    driverColorIndex: 0,
    driverHelmetIndex: 1,
    equippedPart: "none",
    unlockedParts: ["wings"],
    chestWinsCounter: 2,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validVehicle(vehicleId, ts) {
  return {
    vehicleId,
    unlocked: true,
    engineLevel: 3,
    gripLevel: 2,
    suspensionLevel: 2,
    drivetrainLevel: 1,
    paintIndex: 0,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validStageRecord(stageId, ts) {
  return {
    stageId,
    bestDistanceMeters: 640,
    bestCupRank: 1,
    coinsEarnedBest: 1250,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validRaceHistory(ts) {
  return {
    mode: "cup",
    stageId: "countryside",
    vehicleId: "hill_climber",
    distanceMeters: 420,
    coinsCollected: 850,
    flipsCount: 3,
    cupPosition: 1,
    trophiesDelta: 100,
    finishReason: "finished",
    createdAt: ts,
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

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, now))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("vehicles").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("stageRecords").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("raceHistory").get()
  );
});

test("Owner can create, read, and partially update PlayerProfile; rejects ghost fields & immutable changes", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const updated = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, created))
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  // Partial update mirroring GameRepository
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      coins: 2400,
      trophies: 220,
      cupsWon: 3,
      chestWinsCounter: 3,
      updatedAt: updated,
    })
  );

  // Reject ghost field (Shadow Update Test)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      coins: 9999,
      isAdmin: true,
      updatedAt: updated,
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: updated,
      updatedAt: updated,
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      coins: 2500,
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject invalid vehicle enum
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      selectedVehicleId: "rocket_ship",
      updatedAt: updated,
    })
  );

  // Reject listing /users collection
  await assertFails(aliceDb.collection("users").get());
});

test("Cross-user isolation: Alice cannot access Bob's profile or subcollections", async () => {
  const created = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(BOB_UID).set(validProfile(BOB_UID, created));
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("vehicles")
      .doc("hill_climber")
      .set(validVehicle("hill_climber", created));
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("stageRecords")
      .doc("countryside")
      .set(validStageRecord("countryside", created));
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("raceHistory")
      .doc("race_1")
      .set(validRaceHistory(created));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).update({ coins: 0, updatedAt: created })
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("vehicles").get()
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("stageRecords").get()
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("raceHistory").get()
  );
});

test("Owner can CRUD vehicles, stageRecords, and create/list immutable raceHistory", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const updated = new Date(Date.now() - 1000);

  // Vehicles
  const vehicleRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("vehicles")
    .doc("hill_climber");
  await assertSucceeds(vehicleRef.set(validVehicle("hill_climber", created)));
  await assertSucceeds(
    vehicleRef.update({ engineLevel: 5, gripLevel: 4, updatedAt: updated })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("vehicles").get()
  );
  // Reject level > 20
  await assertFails(
    vehicleRef.update({ engineLevel: 25, updatedAt: updated })
  );

  // Stage records
  const stageRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("stageRecords")
    .doc("countryside");
  await assertSucceeds(stageRef.set(validStageRecord("countryside", created)));
  await assertSucceeds(
    stageRef.update({ bestDistanceMeters: 980, updatedAt: updated })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("stageRecords").get()
  );

  // Race history (create + list succeeds, update fails)
  const raceRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("raceHistory")
    .doc("race_001");
  await assertSucceeds(raceRef.set(validRaceHistory(created)));
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("raceHistory")
      .orderBy("createdAt", "desc")
      .limit(20)
      .get()
  );
  await assertFails(raceRef.update({ coinsCollected: 999999 }));
});
