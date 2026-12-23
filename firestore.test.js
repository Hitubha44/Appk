const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_owner_1";
const BOB_UID = "bob_other_2";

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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

function makeDevicePayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    name: "Pixel 8 Pro",
    model: "Google Pixel 8 Pro",
    androidVersion: "Android 15",
    role: "SHARING",
    online: true,
    authorized: true,
    batteryPercent: 84,
    charging: true,
    networkType: "Wi-Fi",
    lastSeenAt: now,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function makePairingPayload(uid, code = "842916", overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    pairingCode: code,
    hostDeviceId: "dev_host_1",
    hostDeviceName: "Pixel 8 Pro",
    targetRole: "SHARING",
    hostApproved: false,
    scannerApproved: false,
    status: "WAITING",
    expiresAtMs: Date.now() + 300000,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test("Unauthenticated users cannot read or write any collection", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("devices").get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("devices").doc("dev_1").set(makeDevicePayload(ALICE_UID)));
  await assertFails(db.collection("users").doc(ALICE_UID).collection("pairingSessions").doc("pair_842916").set(makePairingPayload(ALICE_UID)));
});

test("Cross-user isolation: Bob cannot read, modify, or revoke Alice's devices or pairing sessions", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).collection("devices").doc("dev_alice").set(makeDevicePayload(ALICE_UID));
    await db.collection("users").doc(ALICE_UID).collection("pairingSessions").doc("pair_842916").set(makePairingPayload(ALICE_UID));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("devices").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("devices").doc("dev_alice").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("devices").doc("dev_alice").delete());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("pairingSessions").doc("pair_842916").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("pairingSessions").doc("pair_842916").update({
    hostApproved: true,
    updatedAt: new Date(Date.now() - 500),
  }));
});

test("Device CRUD: owner can register, heartbeat update, revoke, and delete; invalid payloads rejected", async () => {
  const db = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ref = db.collection("users").doc(ALICE_UID).collection("devices").doc("dev_host_1");

  await assertSucceeds(ref.set(makeDevicePayload(ALICE_UID)));
  await assertSucceeds(db.collection("users").doc(ALICE_UID).collection("devices").get());

  // Valid heartbeat partial update
  await assertSucceeds(ref.update({
    batteryPercent: 79,
    charging: false,
    online: true,
    lastSeenAt: new Date(Date.now() - 500),
    updatedAt: new Date(Date.now() - 500),
  }));

  // Valid revoke toggle
  await assertSucceeds(ref.update({
    authorized: false,
    online: false,
    updatedAt: new Date(Date.now() - 400),
  }));

  // Reject ghost field / @DocumentId id field
  await assertFails(
    db.collection("users").doc(ALICE_UID).collection("devices").doc("dev_bad_1").set(
      makeDevicePayload(ALICE_UID, { id: "dev_bad_1" })
    )
  );

  // Reject out-of-range batteryPercent
  await assertFails(ref.update({
    batteryPercent: 150,
    updatedAt: new Date(Date.now() - 300),
  }));

  // Reject future timestamp
  await assertFails(ref.update({
    updatedAt: new Date(Date.now() + 60000),
  }));

  // Delete succeeds for owner
  await assertSucceeds(ref.delete());
});

test("Dual-device pairing enforces BOTH approvals and locks terminal state", async () => {
  const db = testEnv.authenticatedContext(ALICE_UID).firestore();
  const pairRef = db.collection("users").doc(ALICE_UID).collection("pairingSessions").doc("pair_842916");

  // Cannot skip straight to APPROVED on create
  await assertFails(pairRef.set(makePairingPayload(ALICE_UID, "842916", { status: "APPROVED", hostApproved: true, scannerApproved: true })));

  // Valid initial create
  await assertSucceeds(pairRef.set(makePairingPayload(ALICE_UID, "842916")));

  // Scanner cannot approve straight to APPROVED before host approves
  await assertFails(pairRef.update({
    scannerDeviceId: "dev_scan_2",
    scannerDeviceName: "Galaxy S24",
    scannerApproved: true,
    status: "APPROVED",
    updatedAt: new Date(Date.now() - 500),
  }));

  // Step 1: Scanner scans & approves -> SCANNED
  await assertSucceeds(pairRef.update({
    scannerDeviceId: "dev_scan_2",
    scannerDeviceName: "Galaxy S24",
    scannerApproved: true,
    status: "SCANNED",
    updatedAt: new Date(Date.now() - 500),
  }));

  // Step 2: Host explicitly approves -> APPROVED (both true!)
  await assertSucceeds(pairRef.update({
    hostApproved: true,
    status: "APPROVED",
    updatedAt: new Date(Date.now() - 400),
  }));

  // Terminal state locking: no further updates allowed after APPROVED
  await assertFails(pairRef.update({
    status: "REJECTED",
    updatedAt: new Date(Date.now() - 300),
  }));
});

test("User profile & immutable activity logs obey schema and ownership rules", async () => {
  const db = testEnv.authenticatedContext(ALICE_UID).firestore();
  const profileRef = db.collection("users").doc(ALICE_UID);
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(profileRef.set({
    userId: ALICE_UID,
    displayName: "Alice Owner",
    preferredRole: "VIEWER",
    createdAt: now,
    updatedAt: now,
  }));

  await assertSucceeds(profileRef.update({
    displayName: "Alice Updated",
    updatedAt: new Date(Date.now() - 500),
  }));

  // Cannot list /users collection
  await assertFails(db.collection("users").get());

  // Activity log create succeeds, update is forbidden (immutable audit trail)
  const logRef = profileRef.collection("activityLogs").doc("log_1");
  await assertSucceeds(logRef.set({
    userId: ALICE_UID,
    title: "Device paired",
    deviceName: "Galaxy S24",
    detail: "Approved by both devices.",
    category: "PAIRING",
    outcome: "ALLOWED",
    createdAt: now,
  }));
  await assertFails(logRef.update({ title: "Tampered" }));
});

test("WebRTC streamSessions require authorized paired devices, enforce terminal locking, and isolate ICE candidates", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);

  // Seed two authorized devices and one revoked device
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).collection("devices").doc("dev_viewer").set(
      makeDevicePayload(ALICE_UID, { role: "VIEWER", name: "Viewer Phone" })
    );
    await db.collection("users").doc(ALICE_UID).collection("devices").doc("dev_sharer").set(
      makeDevicePayload(ALICE_UID, { role: "SHARING", name: "Sharer Phone" })
    );
    await db.collection("users").doc(ALICE_UID).collection("devices").doc("dev_revoked").set(
      makeDevicePayload(ALICE_UID, { authorized: false, name: "Revoked Phone" })
    );
  });

  const baseSession = {
    userId: ALICE_UID,
    viewerDeviceId: "dev_viewer",
    viewerDeviceName: "Viewer Phone",
    sharerDeviceId: "dev_sharer",
    sharerDeviceName: "Sharer Phone",
    status: "REQUESTED",
    qualityPreset: "AUTO",
    createdAt: now,
    updatedAt: now,
  };

  const sessionRef = aliceDb.collection("users").doc(ALICE_UID).collection("streamSessions").doc("sess_101");

  // Unpaired/revoked device DENIED
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("streamSessions").doc("sess_bad_1").set({
      ...baseSession,
      sharerDeviceId: "dev_revoked",
    })
  );

  // Same device DENIED
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("streamSessions").doc("sess_bad_2").set({
      ...baseSession,
      sharerDeviceId: "dev_viewer",
    })
  );

  // Valid request between two authorized devices SUCCEEDS
  await assertSucceeds(sessionRef.set(baseSession));

  // Cross-user Bob DENIED
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("streamSessions").doc("sess_101").get());

  // Offer -> CONNECTING
  await assertSucceeds(sessionRef.update({
    offerSdp: "v=0\r\no=- 123 2 IN IP4 127.0.0.1\r\n",
    status: "CONNECTING",
    updatedAt: new Date(Date.now() - 500),
  }));

  // Answer -> LIVE
  await assertSucceeds(sessionRef.update({
    answerSdp: "v=0\r\no=- 456 2 IN IP4 127.0.0.1\r\n",
    status: "LIVE",
    updatedAt: new Date(Date.now() - 400),
  }));

  // ICE candidate create succeeds, update is forbidden
  const candRef = sessionRef.collection("offerCandidates").doc("cand_1");
  await assertSucceeds(candRef.set({
    userId: ALICE_UID,
    sdpMid: "0",
    sdpMLineIndex: 0,
    candidate: "candidate:1 1 UDP 2122260223 192.0.2.1 54400 typ host",
    createdAt: now,
  }));
  await assertFails(candRef.update({ candidate: "tampered" }));
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("streamSessions").doc("sess_101").collection("offerCandidates").get());

  // Stop session -> STOPPED (terminal)
  await assertSucceeds(sessionRef.update({
    status: "STOPPED",
    updatedAt: new Date(Date.now() - 200),
  }));

  // Cannot reopen after STOPPED
  await assertFails(sessionRef.update({
    status: "LIVE",
    updatedAt: new Date(Date.now() - 100),
  }));
});

