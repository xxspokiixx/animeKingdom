const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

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

test("Unauthenticated user: denied across profile, watchlist, preferences, and notifications", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 2000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Rogue",
      email: "rogue@example.com",
      lastActiveDevice: "Pixel",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("watchlist").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("preferences").doc("settings").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("notifications").get());
});

test("UserProfile: owner create/update succeed; cross-user & shadow/future timestamp fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      lastActiveDevice: "Google Pixel 9",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice K.",
      email: "alice@example.com",
      lastActiveDevice: "Pixel Tablet",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user access denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      lastActiveDevice: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Tampered future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      lastActiveDevice: "Future Phone",
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("WatchlistItem: Kotlin-aligned create, progress update, release alert toggle, and bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const docRef = aliceDb.collection("users").doc(ALICE_UID).collection("watchlist").doc("ANIME_ANIMEFLV_solo-leveling");

  await assertSucceeds(
    docRef.set({
      userId: ALICE_UID,
      mediaId: "solo-leveling",
      mediaType: "ANIME",
      source: "ANIMEFLV",
      title: "Solo Leveling",
      coverUrl: "https://example.com/cover.jpg",
      status: "WATCHING",
      progress: 4,
      totalCount: 12,
      latestKnownCount: 12,
      playbackPositionMs: 0,
      adultRated: false,
      notifyNewReleases: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial progress update
  await assertSucceeds(
    docRef.update({
      progress: 5,
      playbackPositionMs: 420000,
      status: "WATCHING",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Toggle release alert
  await assertSucceeds(
    docRef.update({
      notifyNewReleases: false,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // List query scoped to owner succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("watchlist").get()
  );

  // Reject @DocumentId `id` field in payload
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("watchlist").doc("bad_doc").set({
      id: "bad_doc",
      userId: ALICE_UID,
      mediaId: "bad",
      mediaType: "ANIME",
      source: "ANIMEFLV",
      title: "Bad",
      status: "WATCHING",
      progress: 0,
      totalCount: 1,
      latestKnownCount: 1,
      playbackPositionMs: 0,
      adultRated: false,
      notifyNewReleases: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject immutable createdAt overwrite
  await assertFails(
    docRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user list & delete denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("watchlist").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("watchlist").doc("ANIME_ANIMEFLV_solo-leveling").delete());
});

test("UserPreferences: create & action-based partial updates (speed, offline, biometric, parental PIN)", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const prefsRef = aliceDb.collection("users").doc(ALICE_UID).collection("preferences").doc("settings");

  await assertSucceeds(
    prefsRef.set({
      userId: ALICE_UID,
      playbackSpeed: 1.0,
      defaultSubtitleLang: "ES",
      subtitleFontScale: 1.0,
      offlineModeEnabled: false,
      biometricLockEnabled: false,
      parentalControlEnabled: false,
      maxAllowedRating: "MATURE",
      notifyNewEpisodes: true,
      notifyAccountActivity: true,
      notifyOfflineStatus: true,
      readerDirection: "VERTICAL",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Action: playback speed + subtitles
  await assertSucceeds(
    prefsRef.update({
      playbackSpeed: 1.5,
      defaultSubtitleLang: "EN",
      subtitleFontScale: 1.25,
      readerDirection: "PAGED",
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Action: offline mode toggle
  await assertSucceeds(
    prefsRef.update({
      offlineModeEnabled: true,
      updatedAt: new Date(Date.now() - 1500),
    })
  );

  // Action: biometric lock toggle
  await assertSucceeds(
    prefsRef.update({
      biometricLockEnabled: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Action: parental controls + PIN hash
  await assertSucceeds(
    prefsRef.update({
      parentalControlEnabled: true,
      parentalPinHash: "9f86d081884c7d659a2feaa0c55ad015a3bf4f1b2b0b822cd15d6c15b0f00a08",
      maxAllowedRating: "TEEN",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Action: appLanguage switch (EN <-> ES)
  await assertSucceeds(
    prefsRef.update({
      appLanguage: "ES",
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Reject unsupported language code
  await assertFails(
    prefsRef.update({
      appLanguage: "FR",
      updatedAt: new Date(Date.now() - 250),
    })
  );

  // Out-of-bounds playbackSpeed rejected
  await assertFails(
    prefsRef.update({
      playbackSpeed: 4.0,
      defaultSubtitleLang: "ES",
      subtitleFontScale: 1.0,
      readerDirection: "VERTICAL",
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("WatchlistItem: JKANIME source accepted", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("watchlist").doc("ANIME_JKANIME_one-piece").set({
      userId: ALICE_UID,
      mediaId: "one-piece",
      mediaType: "ANIME",
      source: "JKANIME",
      title: "One Piece",
      status: "WATCHING",
      progress: 1100,
      totalCount: 1122,
      latestKnownCount: 1122,
      playbackPositionMs: 0,
      adultRated: false,
      notifyNewReleases: true,
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("WatchlistItem: new manhwa sources accepted", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  for (const source of ["MANHWAWEB", "LECTORMANGAS", "KYUDENZONE", "MANGAKATANA"]) {
    await assertSucceeds(
      aliceDb.collection("users").doc(ALICE_UID).collection("watchlist").doc(`MANHWA_${source}_sample`).set({
        userId: ALICE_UID,
        mediaId: "sample",
        mediaType: "MANHWA",
        source,
        title: "Sample",
        status: "READING",
        progress: 0,
        totalCount: 1,
        latestKnownCount: 1,
        playbackPositionMs: 0,
        adultRated: false,
        notifyNewReleases: true,
        createdAt: created,
        updatedAt: created,
      })
    );
  }
});

test("AppNotification: create, mark read, list, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const notifRef = aliceDb.collection("users").doc(ALICE_UID).collection("notifications").doc("notif_1");

  await assertSucceeds(
    notifRef.set({
      userId: ALICE_UID,
      type: "NEW_EPISODE",
      title: "New Episode Available",
      message: "Solo Leveling Episode 13 released on AnimeFLV!",
      mediaId: "solo-leveling",
      read: false,
      deviceName: "Pixel 9",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    notifRef.update({
      read: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject changing immutable type field
  await assertFails(
    notifRef.update({
      type: "OFFLINE_STATUS",
      read: true,
      updatedAt: new Date(Date.now() - 200),
    })
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("notifications").get());
});
