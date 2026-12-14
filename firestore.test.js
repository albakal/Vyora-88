const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const DATABASE_ID = "ai-studio-android-vyora-09b7e2be-39f1-49bc-910d-92eb9b4daa3f";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";
const ADMIN_EMAIL = "mahmoudomran324@gmail.com";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastTimestamp() {
  return new Date(Date.now() - 2000);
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

function dbFor(ctx) {
  return ctx.firestore({ databaseId: DATABASE_ID });
}

test("Unauthenticated user cannot read profiles, videos, wallets, or earn_program", async () => {
  const unauth = dbFor(testEnv.unauthenticatedContext());
  await assertFails(unauth.collection("profiles").doc(ALICE_UID).get());
  await assertFails(unauth.collection("videos").where("status", "==", "active").get());
  await assertFails(unauth.collection("wallets").doc(ALICE_UID).get());
  await assertFails(unauth.collection("earn_program").doc(ALICE_UID).get());
});

test("PII isolation: user private info cannot be read or written by another user", async () => {
  const alice = dbFor(testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }));
  const bob = dbFor(testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }));

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("private").doc("info").set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("private").doc("info").get());
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("private").doc("info").get());
  await assertFails(
    bob.collection("users").doc(ALICE_UID).collection("private").doc("info").set({
      userId: ALICE_UID,
      email: "spoof@example.com",
      createdAt: pastTimestamp(),
    })
  );
});

test("Email spoofing test: unverified admin email is rejected on admin actions", async () => {
  const spoofAdmin = dbFor(
    testEnv.authenticatedContext("spoof_1", { email: ADMIN_EMAIL, email_verified: false })
  );
  await assertFails(
    spoofAdmin.collection("admin_settings").doc("global").set({
      pointValueUsd: 0.01,
      minWithdrawalUsd: 10.0,
      rewardsEnabled: true,
      maxVideoDurationSec: 180,
      watchWheelEnabled: true,
      watchWheelCycleSec: 30,
      watchWheelPointsPerCycle: 5,
      watchWheelDailyCapCycles: 60,
      updatedAt: pastTimestamp(),
    })
  );

  const realAdmin = dbFor(
    testEnv.authenticatedContext("admin_1", { email: ADMIN_EMAIL, email_verified: true })
  );
  await assertFails(
    realAdmin.collection("admin_settings").doc("global").set({
      pointValueUsd: 0.01,
      minWithdrawalUsd: 10.0,
      rewardsEnabled: true,
      maxVideoDurationSec: 180,
      watchWheelEnabled: true,
      watchWheelCycleSec: 30,
      watchWheelPointsPerCycle: 5,
      watchWheelDailyCapCycles: 60,
      r2SignerBaseUrl: "http://insecure.workers.dev",
      updatedBy: "admin_1",
      updatedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    realAdmin.collection("admin_settings").doc("global").set({
      pointValueUsd: 0.01,
      minWithdrawalUsd: 10.0,
      rewardsEnabled: true,
      maxVideoDurationSec: 180,
      watchWheelEnabled: true,
      watchWheelCycleSec: 30,
      watchWheelPointsPerCycle: 5,
      watchWheelDailyCapCycles: 60,
      r2SignerBaseUrl: "https://vyora-r2-signer.example.workers.dev",
      storageBackend: "cloudinary",
      cloudinaryCloudName: "demo_vyora_cloud",
      cloudinaryUploadPreset: "vyora_unsigned",
      apkDownloadUrl: "https://github.com/albakal/Vyora-88/releases/download/Vyora_APK/VYORA.apk",
      updatedBy: "admin_1",
      updatedAt: pastTimestamp(),
    })
  );
  await assertFails(
    realAdmin.collection("admin_settings").doc("global").set({
      pointValueUsd: 0.01,
      minWithdrawalUsd: 10.0,
      rewardsEnabled: true,
      maxVideoDurationSec: 180,
      watchWheelEnabled: true,
      watchWheelCycleSec: 30,
      watchWheelPointsPerCycle: 5,
      watchWheelDailyCapCycles: 60,
      apkDownloadUrl: "http://insecure.example.com/VYORA.apk",
      updatedBy: "admin_1",
      updatedAt: pastTimestamp(),
    })
  );
  await assertFails(
    realAdmin.collection("admin_settings").doc("global").set({
      pointValueUsd: 0.01,
      minWithdrawalUsd: 10.0,
      rewardsEnabled: true,
      maxVideoDurationSec: 180,
      watchWheelEnabled: true,
      watchWheelCycleSec: 30,
      watchWheelPointsPerCycle: 5,
      watchWheelDailyCapCycles: 60,
      storageBackend: "invalid_backend",
      updatedBy: "admin_1",
      updatedAt: pastTimestamp(),
    })
  );
});

test("Profile creation & avatar update succeed for owner and block shadow privilege escalation", async () => {
  const alice = dbFor(testEnv.authenticatedContext(ALICE_UID));
  const bob = dbFor(testEnv.authenticatedContext(BOB_UID));

  await assertFails(
    alice.collection("profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      username: "alice",
      isPrivate: false,
      isBanned: false,
      followersCount: 1000,
      followingCount: 0,
      likesCount: 0,
      createdAt: pastTimestamp(),
    })
  );

  await assertFails(
    alice.collection("profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      username: "alice",
      isPrivate: false,
      isBanned: false,
      followersCount: 0,
      followingCount: 0,
      likesCount: 0,
      ghostAdmin: true,
      createdAt: pastTimestamp(),
    })
  );

  await assertSucceeds(
    alice.collection("profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      username: "alice",
      displayName: "Alice",
      bio: "",
      avatarUrl: "",
      isPrivate: false,
      isBanned: false,
      followersCount: 0,
      followingCount: 0,
      likesCount: 0,
      interests: [],
      language: "ar",
      themeMode: "dark",
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  await assertSucceeds(
    alice.collection("profiles").doc(ALICE_UID).update({
      avatarUrl: "https://firebasestorage.googleapis.com/v0/b/test/o/avatar.jpg",
      updatedAt: pastTimestamp(),
    })
  );

  await assertFails(
    bob.collection("profiles").doc(ALICE_UID).update({
      avatarUrl: "https://evil.example/a.jpg",
      updatedAt: pastTimestamp(),
    })
  );
});

test("Videos: publish, active query alignment, batch like atomicity, and owner delete", async () => {
  const alice = dbFor(testEnv.authenticatedContext(ALICE_UID));
  const bob = dbFor(testEnv.authenticatedContext(BOB_UID));

  await assertSucceeds(
    alice.collection("videos").doc("vid_1").set({
      userId: ALICE_UID,
      creatorUsername: "alice",
      creatorAvatarUrl: "",
      videoUrl: "https://firebasestorage.googleapis.com/v0/b/test/o/v1.mp4",
      thumbnailUrl: "https://firebasestorage.googleapis.com/v0/b/test/o/t1.jpg",
      caption: "Hello #vyora",
      hashtags: ["vyora"],
      soundId: "",
      soundTitle: "Original Sound",
      durationSec: 15,
      viewsCount: 0,
      likesCount: 0,
      commentsCount: 0,
      sharesCount: 0,
      bookmarksCount: 0,
      status: "active",
      contentHash: "abc123",
      fileSizeBytes: 1024,
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Unfiltered list must fail (rules are not filters)
  await assertFails(bob.collection("videos").get());
  // Filtered active feed must succeed for any signed-in user
  await assertSucceeds(bob.collection("videos").where("status", "==", "active").get());

  // Atomic batch like as Bob
  const likeBatch = bob.batch();
  likeBatch.set(bob.collection("videos").doc("vid_1").collection("likes").doc(BOB_UID), {
    userId: BOB_UID,
    videoId: "vid_1",
    createdAt: pastTimestamp(),
  });
  likeBatch.update(bob.collection("videos").doc("vid_1"), {
    likesCount: 1,
    updatedAt: pastTimestamp(),
  });
  await assertSucceeds(likeBatch.commit());

  // Forged like increment without like doc fails
  await assertFails(
    bob.collection("videos").doc("vid_1").update({
      likesCount: 2,
      updatedAt: pastTimestamp(),
    })
  );

  // Bob cannot delete Alice's video; Alice can
  await assertFails(bob.collection("videos").doc("vid_1").delete());
  await assertSucceeds(alice.collection("videos").doc("vid_1").delete());
});

test("Conversations & notifications enforce participant and recipient isolation", async () => {
  const alice = dbFor(testEnv.authenticatedContext(ALICE_UID));
  const bob = dbFor(testEnv.authenticatedContext(BOB_UID));
  const charlie = dbFor(testEnv.authenticatedContext("charlie_789"));

  const convId = `${ALICE_UID}_${BOB_UID}`;
  await assertSucceeds(
    alice.collection("conversations").doc(convId).set({
      participantIds: [ALICE_UID, BOB_UID],
      lastMessage: "Hi",
      lastMessageType: "text",
      lastSenderId: ALICE_UID,
      lastMessageAt: pastTimestamp(),
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  await assertFails(charlie.collection("conversations").doc(convId).get());
  await assertFails(alice.collection("conversations").get());
  await assertSucceeds(
    bob.collection("conversations").where("participantIds", "array-contains", BOB_UID).get()
  );

  await assertSucceeds(
    alice.collection("notifications").doc("n1").set({
      recipientId: BOB_UID,
      actorId: ALICE_UID,
      actorUsername: "alice",
      actorAvatarUrl: "",
      type: "like",
      targetId: "vid_1",
      message: "Liked your video",
      isRead: false,
      createdAt: pastTimestamp(),
    })
  );
  await assertFails(charlie.collection("notifications").where("recipientId", "==", BOB_UID).get());
  await assertSucceeds(bob.collection("notifications").where("recipientId", "==", BOB_UID).get());
});

test("Earn With Us prevents client self-approval and blocks wallet balance inflation", async () => {
  const alice = dbFor(testEnv.authenticatedContext(ALICE_UID));

  await assertFails(
    alice.collection("earn_program").doc(ALICE_UID).set({
      userId: ALICE_UID,
      referralCode: "VY123456",
      personalVideosCount: 0,
      invitedFriendsCount: 0,
      completedFriendsCount: 0,
      status: "approved",
      isDeviceEligible: true,
      suspiciousFlag: false,
      updatedAt: pastTimestamp(),
    })
  );

  await assertSucceeds(
    alice.collection("earn_program").doc(ALICE_UID).set({
      userId: ALICE_UID,
      username: "alice",
      referralCode: "VY123456",
      personalVideosCount: 0,
      invitedFriendsCount: 0,
      completedFriendsCount: 0,
      status: "in_progress",
      isDeviceEligible: true,
      suspiciousFlag: false,
      updatedAt: pastTimestamp(),
    })
  );

  await assertFails(
    alice.collection("wallets").doc(ALICE_UID).set({
      userId: ALICE_UID,
      points: 999999,
      balanceUsd: 9999.0,
      totalEarnedUsd: 9999.0,
      updatedAt: pastTimestamp(),
    })
  );
});

test("Video comment replies validate optional parentCommentId/replyToUsername and block oversized values", async () => {
  const alice = dbFor(testEnv.authenticatedContext(ALICE_UID));
  const bob = dbFor(testEnv.authenticatedContext(BOB_UID));

  await assertSucceeds(
    alice.collection("videos").doc("vid_reply_1").set({
      userId: ALICE_UID,
      creatorUsername: "alice",
      videoUrl: "https://cdn.vyora.example/v.mp4",
      durationSec: 15,
      viewsCount: 0,
      likesCount: 0,
      commentsCount: 0,
      sharesCount: 0,
      bookmarksCount: 0,
      status: "active",
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  await assertSucceeds(
    bob.collection("videos").doc("vid_reply_1").collection("comments").doc("c_root").set({
      videoId: "vid_reply_1",
      userId: BOB_UID,
      username: "bob",
      avatarUrl: "",
      text: "Great clip!",
      createdAt: pastTimestamp(),
    })
  );

  await assertSucceeds(
    alice.collection("videos").doc("vid_reply_1").collection("comments").doc("c_child").set({
      videoId: "vid_reply_1",
      userId: ALICE_UID,
      username: "alice",
      avatarUrl: "",
      text: "Thanks Bob!",
      parentCommentId: "c_root",
      replyToUsername: "bob",
      createdAt: pastTimestamp(),
    })
  );

  await assertFails(
    alice.collection("videos").doc("vid_reply_1").collection("comments").doc("c_bad").set({
      videoId: "vid_reply_1",
      userId: ALICE_UID,
      username: "alice",
      text: "Too long replyToUsername",
      parentCommentId: "c_root",
      replyToUsername: "x".repeat(55),
      createdAt: pastTimestamp(),
    })
  );
});

test("WebRTC live peer signaling enforces host and viewer-only access", async () => {
  const alice = dbFor(testEnv.authenticatedContext(ALICE_UID));
  const bob = dbFor(testEnv.authenticatedContext(BOB_UID));
  const charlie = dbFor(testEnv.authenticatedContext("charlie_789"));

  await assertSucceeds(
    alice.collection("live_streams").doc("stream_webrtc_1").set({
      hostId: ALICE_UID,
      hostUsername: "alice",
      hostAvatarUrl: "",
      channelName: "vyora_alice_1",
      title: "Alice Live",
      isActive: true,
      viewerCount: 1,
      likesCount: 0,
      startedAt: pastTimestamp(),
    })
  );

  // Bob creates his own peer signaling slot
  await assertSucceeds(
    bob.collection("live_streams").doc("stream_webrtc_1").collection("peers").doc(BOB_UID).set({
      viewerId: BOB_UID,
      viewerUsername: "bob",
      status: "waiting",
      offerSdp: "",
      answerSdp: "",
      hostCandidates: [],
      viewerCandidates: [],
      updatedAt: pastTimestamp(),
    })
  );

  // Charlie cannot read or tamper with Bob's signaling slot
  await assertFails(
    charlie.collection("live_streams").doc("stream_webrtc_1").collection("peers").doc(BOB_UID).get()
  );
  await assertFails(
    charlie.collection("live_streams").doc("stream_webrtc_1").collection("peers").doc(BOB_UID).update({
      answerSdp: "spoof_sdp",
      status: "connected",
      updatedAt: pastTimestamp(),
    })
  );

  // Host (Alice) posts SDP offer & ICE candidate
  await assertSucceeds(
    alice.collection("live_streams").doc("stream_webrtc_1").collection("peers").doc(BOB_UID).update({
      offerSdp: "v=0\no=- 123 2 IN IP4 127.0.0.1",
      status: "offered",
      updatedAt: pastTimestamp(),
    })
  );

  // Viewer (Bob) posts SDP answer & ICE candidate
  await assertSucceeds(
    bob.collection("live_streams").doc("stream_webrtc_1").collection("peers").doc(BOB_UID).update({
      answerSdp: "v=0\no=- 456 2 IN IP4 127.0.0.1",
      status: "connected",
      viewerCandidates: ["0||0||candidate:1 1 udp 2122260223 192.0.2.1 54321 typ host"],
      updatedAt: pastTimestamp(),
    })
  );

  // Clean disconnect delete works by viewer or host
  await assertSucceeds(
    bob.collection("live_streams").doc("stream_webrtc_1").collection("peers").doc(BOB_UID).delete()
  );
});

test("Live replay video with isLiveReplay=true publishes cleanly and is visible to others", async () => {
  const alice = dbFor(testEnv.authenticatedContext(ALICE_UID));
  const bob = dbFor(testEnv.authenticatedContext(BOB_UID));

  await assertSucceeds(
    alice.collection("videos").doc("vid_live_replay_1").set({
      userId: ALICE_UID,
      creatorUsername: "alice",
      creatorAvatarUrl: "",
      videoUrl: "https://cdn.vyora.example/live_replay.mp4",
      thumbnailUrl: "https://cdn.vyora.example/live_replay.jpg",
      caption: "My Live Replay #live",
      hashtags: ["live"],
      soundId: "",
      soundTitle: "Live Broadcast - alice",
      durationSec: 42,
      viewsCount: 0,
      likesCount: 0,
      commentsCount: 0,
      sharesCount: 0,
      bookmarksCount: 0,
      status: "active",
      contentHash: "hash_live_1",
      fileSizeBytes: 204800,
      isLiveReplay: true,
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  await assertSucceeds(
    bob.collection("videos").where("status", "==", "active").where("userId", "==", ALICE_UID).get()
  );
});

test("Live stream paid gifts enforce atomic wallet debit, host credit, and block spoofing", async () => {
  const firebaseCompat = require("/usr/local/lib/node_modules/@firebase/rules-unit-testing/node_modules/firebase/compat/app").default;
  require("/usr/local/lib/node_modules/@firebase/rules-unit-testing/node_modules/firebase/compat/firestore");
  const increment = (n) => firebaseCompat.firestore.FieldValue.increment(n);
  const alice = dbFor(testEnv.authenticatedContext(ALICE_UID)); // host
  const bob = dbFor(testEnv.authenticatedContext(BOB_UID));     // viewer/sender

  await assertSucceeds(
    alice.collection("wallets").doc(ALICE_UID).set({
      userId: ALICE_UID,
      points: 0,
      balanceUsd: 0.0,
      totalEarnedUsd: 0.0,
      updatedAt: pastTimestamp(),
    })
  );

  await assertSucceeds(
    bob.collection("wallets").doc(BOB_UID).set({
      userId: BOB_UID,
      points: 200,
      balanceUsd: 2.0,
      totalEarnedUsd: 2.0,
      updatedAt: pastTimestamp(),
    })
  );

  await assertSucceeds(
    alice.collection("live_streams").doc("stream_gift_1").set({
      hostId: ALICE_UID,
      hostUsername: "alice",
      hostAvatarUrl: "",
      channelName: "vyora_alice_gift",
      title: "Gift Live",
      isActive: true,
      viewerCount: 2,
      likesCount: 0,
      giftsCount: 0,
      giftsPointsTotal: 0,
      startedAt: pastTimestamp(),
    })
  );

  // Forging host wallet credit without matching gift doc must fail
  await assertFails(
    bob.collection("wallets").doc(ALICE_UID).update({
      points: increment(100),
      balanceUsd: increment(1.0),
      totalEarnedUsd: increment(1.0),
      lastGiftStreamId: "stream_gift_1",
      lastGiftId: "fake_gift",
      updatedAt: pastTimestamp(),
    })
  );

  // Self-gift (host -> host) must fail
  const selfBatch = alice.batch();
  selfBatch.set(alice.collection("live_streams").doc("stream_gift_1").collection("gifts").doc("self_g1"), {
    streamId: "stream_gift_1",
    giftId: "spark",
    giftName: "Spark",
    giftEmoji: "✨",
    pointsCost: 5,
    amountUsd: 0.05,
    grossAmountUsd: 0.05,
    hostSharePercent: 75,
    hostPointsEarned: 4,
    hostAmountUsd: 0.0375,
    appSharePercent: 25,
    appPointsEarned: 1,
    appAmountUsd: 0.0125,
    senderId: ALICE_UID,
    senderUsername: "alice",
    hostId: ALICE_UID,
    createdAt: pastTimestamp(),
  });
  await assertFails(selfBatch.commit());

  // Valid atomic paid gift from Bob -> Alice (100 pts / $1.00, 75% host = 75 pts, 25% app = 25 pts)
  const giftId = "gift_valid_1";
  const validBatch = bob.batch();
  const streamRef = bob.collection("live_streams").doc("stream_gift_1");
  const giftRef = streamRef.collection("gifts").doc(giftId);
  const bobWalletRef = bob.collection("wallets").doc(BOB_UID);
  const bobTxRef = bobWalletRef.collection("transactions").doc("tx_send_1");
  const aliceWalletRef = bob.collection("wallets").doc(ALICE_UID);
  const aliceTxRef = aliceWalletRef.collection("transactions").doc("tx_recv_1");
  const appRevRef = bob.collection("app_revenue").doc(giftId);

  validBatch.set(giftRef, {
    streamId: "stream_gift_1",
    giftId: "firework",
    giftName: "Firework",
    giftEmoji: "🎆",
    pointsCost: 100,
    amountUsd: 1.00,
    grossAmountUsd: 1.00,
    hostSharePercent: 75,
    hostPointsEarned: 75,
    hostAmountUsd: 0.75,
    appSharePercent: 25,
    appPointsEarned: 25,
    appAmountUsd: 0.25,
    senderId: BOB_UID,
    senderUsername: "bob",
    hostId: ALICE_UID,
    createdAt: pastTimestamp(),
  });
  validBatch.update(bobWalletRef, {
    points: 100,
    balanceUsd: 1.00,
    updatedAt: pastTimestamp(),
  });
  validBatch.set(bobTxRef, {
    userId: BOB_UID,
    type: "live_gift_sent",
    pointsDelta: -100,
    amountDelta: -1.00,
    description: "Sent Firework to @alice",
    streamId: "stream_gift_1",
    giftId,
    status: "completed",
    createdAt: pastTimestamp(),
  });
  validBatch.update(aliceWalletRef, {
    points: increment(75),
    balanceUsd: increment(0.75),
    totalEarnedUsd: increment(0.75),
    lastGiftStreamId: "stream_gift_1",
    lastGiftId: giftId,
    updatedAt: pastTimestamp(),
  });
  validBatch.set(aliceTxRef, {
    userId: ALICE_UID,
    type: "live_gift_received",
    pointsDelta: 75,
    amountDelta: 0.75,
    description: "Gift Firework (75% share) from @bob",
    streamId: "stream_gift_1",
    giftId,
    status: "completed",
    createdAt: pastTimestamp(),
  });
  validBatch.set(appRevRef, {
    giftId,
    streamId: "stream_gift_1",
    senderId: BOB_UID,
    hostId: ALICE_UID,
    grossPoints: 100,
    hostPoints: 75,
    appPointsEarned: 25,
    appSharePercent: 25,
    amountUsd: 0.25,
    createdAt: pastTimestamp(),
  });
  validBatch.update(streamRef, {
    giftsCount: 1,
    giftsPointsTotal: 100,
  });

  await assertSucceeds(validBatch.commit());

  // Sending a gift costing more than remaining wallet balance (150 > 100 -> negative) must fail
  const negativeBatch = bob.batch();
  negativeBatch.set(streamRef.collection("gifts").doc("gift_neg_1"), {
    streamId: "stream_gift_1",
    giftId: "crown",
    giftName: "Crown",
    giftEmoji: "👑",
    pointsCost: 150,
    amountUsd: 1.50,
    grossAmountUsd: 1.50,
    hostSharePercent: 75,
    hostPointsEarned: 113,
    hostAmountUsd: 1.125,
    appSharePercent: 25,
    appPointsEarned: 37,
    appAmountUsd: 0.375,
    senderId: BOB_UID,
    senderUsername: "bob",
    hostId: ALICE_UID,
    createdAt: pastTimestamp(),
  });
  negativeBatch.update(bobWalletRef, {
    points: -50,
    balanceUsd: -0.50,
    updatedAt: pastTimestamp(),
  });
  await assertFails(negativeBatch.commit());

  // Replaying same giftId to credit host again must fail
  await assertFails(
    bob.collection("wallets").doc(ALICE_UID).update({
      points: increment(75),
      balanceUsd: increment(0.75),
      totalEarnedUsd: increment(0.75),
      lastGiftStreamId: "stream_gift_1",
      lastGiftId: giftId,
      updatedAt: pastTimestamp(),
    })
  );
});

test("Top-up requests, trending songs, gift catalog, and app_revenue enforce zero-trust permissions", async () => {
  const admin = dbFor(testEnv.authenticatedContext("admin_1", { email: ADMIN_EMAIL, email_verified: true }));
  const bob = dbFor(testEnv.authenticatedContext(BOB_UID));
  const alice = dbFor(testEnv.authenticatedContext(ALICE_UID));

  // Admin manages trending_songs & gift_catalog; non-admin cannot create
  await assertFails(
    bob.collection("trending_songs").doc("song_1").set({
      title: "Unauthorized Track",
      artist: "Bob",
      audioUrl: "https://example.com/a.mp3",
      durationSec: 30,
      trendRank: 1,
      usesCount: 0,
      isActive: true,
      createdAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    admin.collection("trending_songs").doc("song_1").set({
      title: "Cairo Nights Trend",
      artist: "VYORA Hits",
      audioUrl: "https://archive.org/download/sample/song.mp3",
      genre: "Trending",
      durationSec: 35,
      trendRank: 1,
      usesCount: 10,
      isActive: true,
      isFeatured: true,
      addedBy: "admin_1",
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(bob.collection("trending_songs").where("isActive", "==", true).get());

  await assertSucceeds(
    admin.collection("gift_catalog").doc("spark_5").set({
      nameAr: "شرارة",
      nameEn: "Spark",
      emoji: "✨",
      pointsCost: 5,
      accentHex: 0xFF22D3EE,
      sortOrder: 1,
      isActive: true,
      updatedBy: "admin_1",
      updatedAt: pastTimestamp(),
    })
  );
  await assertFails(
    bob.collection("gift_catalog").doc("hacked").set({
      nameAr: "مزيف",
      nameEn: "Fake",
      emoji: "💎",
      pointsCost: 1,
      isActive: true,
    })
  );
  await assertSucceeds(bob.collection("gift_catalog").where("isActive", "==", true).get());

  // User creates Vodafone Cash topup_request, cannot self-approve, admin approves
  await assertSucceeds(
    bob.collection("topup_requests").doc("topup_1").set({
      userId: BOB_UID,
      username: "bob",
      method: "vodafone_cash",
      amountEgp: 50.0,
      amountUsd: 1.0,
      pointsRequested: 100,
      senderReference: "01012345678",
      status: "pending",
      reviewedBy: "",
      reviewNote: "",
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );
  await assertFails(
    bob.collection("topup_requests").doc("topup_1").update({
      status: "approved",
      reviewedBy: BOB_UID,
      updatedAt: pastTimestamp(),
    })
  );
  await assertFails(alice.collection("topup_requests").doc("topup_1").get());
  await assertSucceeds(
    admin.collection("topup_requests").doc("topup_1").update({
      status: "approved",
      reviewedBy: "admin_1",
      reviewNote: "Verified Vodafone Cash",
      updatedAt: pastTimestamp(),
    })
  );

  // Non-admin cannot list app_revenue
  await assertFails(bob.collection("app_revenue").get());
  await assertSucceeds(admin.collection("app_revenue").get());
});

test("Host can kick viewer from live stream and kicked viewer cannot rejoin peer slot", async () => {
  const alice = dbFor(testEnv.authenticatedContext(ALICE_UID));
  const bob = dbFor(testEnv.authenticatedContext(BOB_UID));
  const streamRef = alice.collection("live_streams").doc("stream_kick_1");

  await assertSucceeds(
    streamRef.set({
      hostId: ALICE_UID,
      hostUsername: "alice",
      hostAvatarUrl: "",
      channelName: "vyora_alice_kick",
      title: "Live Party",
      isActive: true,
      viewerCount: 2,
      likesCount: 0,
      giftsCount: 0,
      giftsPointsTotal: 0,
      kickedUserIds: [],
      startedAt: pastTimestamp(),
    })
  );

  // Bob creates peer slot before being kicked
  await assertSucceeds(
    bob.collection("live_streams").doc("stream_kick_1").collection("peers").doc(BOB_UID).set({
      viewerId: BOB_UID,
      viewerUsername: "bob",
      status: "waiting",
      offerSdp: "",
      answerSdp: "",
      hostCandidates: [],
      viewerCandidates: [],
      updatedAt: pastTimestamp(),
    })
  );

  // Viewer cannot update kickedUserIds
  await assertFails(
    bob.collection("live_streams").doc("stream_kick_1").update({
      kickedUserIds: [ALICE_UID],
    })
  );

  // Host kicks Bob and deletes Bob's peer slot
  await assertSucceeds(
    streamRef.update({
      kickedUserIds: [BOB_UID],
      viewerCount: 1,
    })
  );
  await assertSucceeds(
    alice.collection("live_streams").doc("stream_kick_1").collection("peers").doc(BOB_UID).delete()
  );

  // Kicked viewer is blocked from re-creating peer slot
  await assertFails(
    bob.collection("live_streams").doc("stream_kick_1").collection("peers").doc(BOB_UID).set({
      viewerId: BOB_UID,
      viewerUsername: "bob",
      status: "waiting",
      offerSdp: "",
      answerSdp: "",
      hostCandidates: [],
      viewerCandidates: [],
      updatedAt: pastTimestamp(),
    })
  );
});

test("Creators can fan-out reverse-timestamp video and live notifications to followers", async () => {
  const alice = dbFor(testEnv.authenticatedContext(ALICE_UID));
  const bob = dbFor(testEnv.authenticatedContext(BOB_UID));

  // Reverse-timestamp style notification IDs pass isValidId and allow fan-out
  await assertSucceeds(
    alice.collection("notifications").doc("8230000000000_video123abc").set({
      recipientId: BOB_UID,
      actorId: ALICE_UID,
      actorUsername: "alice",
      actorAvatarUrl: "",
      type: "video",
      targetId: "vid_123",
      message: "published a new video",
      isRead: false,
      createdAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    alice.collection("notifications").doc("8229999999999_live123abc").set({
      recipientId: BOB_UID,
      actorId: ALICE_UID,
      actorUsername: "alice",
      actorAvatarUrl: "",
      type: "live",
      targetId: "stream_123",
      message: "started a LIVE broadcast",
      isRead: false,
      createdAt: pastTimestamp(),
    })
  );

  // Spoofing another actorId fails
  await assertFails(
    bob.collection("notifications").doc("8229999999998_spoof").set({
      recipientId: BOB_UID,
      actorId: ALICE_UID,
      type: "video",
      targetId: "vid_999",
      message: "spoofed",
      isRead: false,
      createdAt: pastTimestamp(),
    })
  );

  await assertSucceeds(bob.collection("notifications").where("recipientId", "==", BOB_UID).get());
});

test("Super Admin assigns moderator specialties cleanly and moderators cannot exceed specialties or escalate role", async () => {
  const superAdmin = dbFor(testEnv.authenticatedContext("admin_1", { email: ADMIN_EMAIL, email_verified: true }));
  const alice = dbFor(testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }));
  const bob = dbFor(testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }));

  // Alice (regular user) cannot assign roles
  await assertFails(
    alice.collection("admins").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      role: "super_admin",
      permissions: ["users", "reports", "finance", "earn", "trends_gifts", "settings"],
      assignedBy: ALICE_UID,
      updatedAt: pastTimestamp(),
    })
  );

  // Super Admin assigns Alice as Moderator with only ['reports', 'trends_gifts']
  await assertSucceeds(
    superAdmin.collection("admins").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      username: "alice",
      displayName: "Alice Mod",
      role: "moderator",
      permissions: ["reports", "trends_gifts"],
      assignedBy: "admin_1",
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Bob submits a report and a topup_request
  await assertSucceeds(
    bob.collection("reports").doc("rep_mod_1").set({
      reporterId: BOB_UID,
      targetType: "video",
      targetId: "vid_mod_1",
      reason: "Spam",
      details: "Test spam report",
      status: "pending",
      reviewedBy: "",
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    bob.collection("topup_requests").doc("topup_mod_1").set({
      userId: BOB_UID,
      username: "bob",
      method: "instapay",
      amountEgp: 100.0,
      amountUsd: 2.0,
      pointsRequested: 200,
      senderReference: "bob@instapay",
      status: "pending",
      reviewedBy: "",
      reviewNote: "",
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Moderator Alice can list dashboard collections and perform permitted actions ('reports', 'trends_gifts')
  await assertSucceeds(alice.collection("reports").get());
  await assertSucceeds(
    alice.collection("reports").doc("rep_mod_1").update({
      status: "approved",
      reviewedBy: ALICE_UID,
      updatedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    alice.collection("trending_songs").doc("song_dua_1").set({
      title: "دعاء الفرج",
      artist: "المنشد",
      audioUrl: "https://archive.org/download/sample/dua.mp3",
      genre: "Supplications",
      durationSec: 40,
      trendRank: 1,
      usesCount: 0,
      isActive: true,
      isFeatured: true,
      addedBy: ALICE_UID,
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Moderator Alice is BLOCKED from actions outside her specialties ('finance', 'settings')
  await assertFails(
    alice.collection("topup_requests").doc("topup_mod_1").update({
      status: "approved",
      reviewedBy: ALICE_UID,
      reviewNote: "Unauthorized finance override",
      updatedAt: pastTimestamp(),
    })
  );
  await assertFails(
    alice.collection("admin_settings").doc("global").set({
      pointValueUsd: 0.01,
      minWithdrawalUsd: 10.0,
      rewardsEnabled: true,
      maxVideoDurationSec: 180,
      watchWheelEnabled: true,
      watchWheelCycleSec: 30,
      watchWheelPointsPerCycle: 5,
      watchWheelDailyCapCycles: 60,
      vodafoneCashNumber: "01099999999",
      updatedBy: ALICE_UID,
      updatedAt: pastTimestamp(),
    })
  );

  // Moderator Alice CANNOT escalate her own role or add another moderator
  await assertFails(
    alice.collection("admins").doc(ALICE_UID).update({
      role: "super_admin",
      permissions: ["users", "reports", "finance", "earn", "trends_gifts", "settings"],
    })
  );
  await assertFails(
    alice.collection("admins").doc(BOB_UID).set({
      userId: BOB_UID,
      email: "bob@example.com",
      role: "moderator",
      permissions: ["finance"],
      assignedBy: ALICE_UID,
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );
});

test("Users can update own interests list while blue verification badge is strictly admin/users-moderator only", async () => {
  const superAdmin = dbFor(testEnv.authenticatedContext("admin_1", { email: ADMIN_EMAIL, email_verified: true }));
  const alice = dbFor(testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }));
  const bob = dbFor(testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }));

  // Alice cannot self-verify on initial profile creation
  await assertFails(
    alice.collection("profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      username: "alice",
      displayName: "Alice",
      bio: "",
      avatarUrl: "",
      isPrivate: false,
      isBanned: false,
      isVerified: true,
      followersCount: 0,
      followingCount: 0,
      likesCount: 0,
      interests: [],
      language: "ar",
      themeMode: "dark",
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Alice creates valid profile with isVerified=false
  await assertSucceeds(
    alice.collection("profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      username: "alice",
      displayName: "Alice",
      bio: "",
      avatarUrl: "",
      isPrivate: false,
      isBanned: false,
      isVerified: false,
      followersCount: 0,
      followingCount: 0,
      likesCount: 0,
      interests: [],
      language: "ar",
      themeMode: "dark",
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Alice can pick her interests from the list and save them
  await assertSucceeds(
    alice.collection("profiles").doc(ALICE_UID).update({
      interests: ["comedy", "music", "tech", "gaming"],
      updatedAt: pastTimestamp(),
    })
  );

  // Alice CANNOT grant herself the blue verification badge
  await assertFails(
    alice.collection("profiles").doc(ALICE_UID).update({
      isVerified: true,
      updatedAt: pastTimestamp(),
    })
  );

  // Moderator without 'users' specialty (only 'reports') CANNOT verify users
  await assertSucceeds(
    superAdmin.collection("admins").doc(BOB_UID).set({
      userId: BOB_UID,
      email: "bob@example.com",
      role: "moderator",
      permissions: ["reports"],
      assignedBy: "admin_1",
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );
  await assertFails(
    bob.collection("profiles").doc(ALICE_UID).update({
      isVerified: true,
      updatedAt: pastTimestamp(),
    })
  );

  // Super Admin grants blue badge to Alice, and Users-specialty moderator can toggle it too
  await assertSucceeds(
    superAdmin.collection("profiles").doc(ALICE_UID).update({
      isVerified: true,
      updatedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    superAdmin.collection("admins").doc(BOB_UID).update({
      permissions: ["users"],
      updatedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    bob.collection("profiles").doc(ALICE_UID).update({
      isVerified: false,
      updatedAt: pastTimestamp(),
    })
  );
});

test("Support tickets enforce ownership, AI-to-human handoff, and moderator reply roles", async () => {
  const superAdmin = dbFor(testEnv.authenticatedContext("admin_1", { email: ADMIN_EMAIL, email_verified: true }));
  const alice = dbFor(testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }));
  const bob = dbFor(testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }));

  await assertSucceeds(
    superAdmin.collection("admins").doc(BOB_UID).set({
      userId: BOB_UID,
      email: "bob@example.com",
      role: "moderator",
      permissions: ["reports"],
      assignedBy: "admin_1",
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  await assertSucceeds(
    alice.collection("support_tickets").doc("ticket_1").set({
      userId: ALICE_UID,
      username: "alice",
      displayName: "Alice",
      subject: "Wallet top-up question",
      status: "open",
      handledByHuman: false,
      assignedModeratorId: "",
      assignedModeratorName: "",
      lastMessage: "How long does top-up take?",
      lastSenderRole: "user",
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  await assertSucceeds(
    alice.collection("support_tickets").doc("ticket_1").collection("messages").doc("m1").set({
      ticketId: "ticket_1",
      senderId: ALICE_UID,
      senderName: "Alice",
      senderRole: "user",
      text: "How long does top-up take?",
      createdAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    alice.collection("support_tickets").doc("ticket_1").collection("messages").doc("m2").set({
      ticketId: "ticket_1",
      senderId: ALICE_UID,
      senderName: "VYORA AI",
      senderRole: "ai",
      text: "Top-ups are usually approved shortly after review.",
      createdAt: pastTimestamp(),
    })
  );

  await assertFails(
    alice.collection("support_tickets").doc("ticket_1").collection("messages").doc("m_spoof").set({
      ticketId: "ticket_1",
      senderId: ALICE_UID,
      senderName: "Fake Mod",
      senderRole: "moderator",
      text: "Approved",
      createdAt: pastTimestamp(),
    })
  );

  await assertSucceeds(
    bob.collection("support_tickets").doc("ticket_1").update({
      status: "human_active",
      handledByHuman: true,
      assignedModeratorId: BOB_UID,
      assignedModeratorName: "Mod Bob",
      lastMessage: "Hi Alice, checking your top-up now.",
      lastSenderRole: "moderator",
      updatedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    bob.collection("support_tickets").doc("ticket_1").collection("messages").doc("m3").set({
      ticketId: "ticket_1",
      senderId: BOB_UID,
      senderName: "Mod Bob",
      senderRole: "moderator",
      text: "Hi Alice, checking your top-up now.",
      createdAt: pastTimestamp(),
    })
  );

  await assertFails(
    alice.collection("support_tickets").doc("ticket_1").collection("messages").doc("m4_ai").set({
      ticketId: "ticket_1",
      senderId: ALICE_UID,
      senderName: "VYORA AI",
      senderRole: "ai",
      text: "AI trying to override human",
      createdAt: pastTimestamp(),
    })
  );
});

test("Ad campaigns require atomic wallet deduction with non-negative balance", async () => {
  const superAdmin = dbFor(testEnv.authenticatedContext("admin_1", { email: ADMIN_EMAIL, email_verified: true }));
  const alice = dbFor(testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }));
  const bob = dbFor(testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }));

  await assertSucceeds(
    superAdmin.collection("wallets").doc(ALICE_UID).set({
      userId: ALICE_UID,
      points: 200,
      balanceUsd: 2.0,
      totalEarnedUsd: 2.0,
      updatedAt: pastTimestamp(),
    })
  );

  await assertFails(
    alice.collection("ad_campaigns").doc("ad_free").set({
      userId: ALICE_UID,
      username: "alice",
      title: "Free Ad Attempt",
      details: "Trying to skip payment",
      mediaType: "template_image",
      mediaUrl: "template://neon_sale",
      templateId: "neon_sale",
      adType: "banner",
      ctaUrl: "",
      pointsCost: 50,
      amountUsd: 0.5,
      status: "active",
      impressionsCount: 0,
      clicksCount: 0,
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  const batch = alice.batch();
  batch.update(alice.collection("wallets").doc(ALICE_UID), {
    points: 100,
    balanceUsd: 1.0,
    updatedAt: pastTimestamp(),
  });
  batch.set(alice.collection("ad_campaigns").doc("ad_1"), {
    userId: ALICE_UID,
    username: "alice",
    title: "Summer Creator Drops",
    details: "50% off merch today",
    mediaType: "template_image",
    mediaUrl: "template://neon_sale",
    templateId: "neon_sale",
    adType: "interstitial",
    ctaUrl: "https://vyora.example/promo",
    pointsCost: 100,
    amountUsd: 1.0,
    status: "active",
    impressionsCount: 0,
    clicksCount: 0,
    createdAt: pastTimestamp(),
    updatedAt: pastTimestamp(),
  });
  batch.set(alice.collection("wallets").doc(ALICE_UID).collection("transactions").doc("tx_ad_1"), {
    userId: ALICE_UID,
    type: "ad_spend",
    pointsDelta: -100,
    amountDelta: -1.0,
    description: "Ad campaign: Summer Creator Drops",
    status: "completed",
    createdAt: pastTimestamp(),
  });
  await assertSucceeds(batch.commit());

  await assertSucceeds(bob.collection("ad_campaigns").doc("ad_1").get());
  await assertSucceeds(
    bob.collection("ad_campaigns").doc("ad_1").update({
      impressionsCount: 1,
      updatedAt: pastTimestamp(),
    })
  );

  const overBudgetBatch = alice.batch();
  overBudgetBatch.update(alice.collection("wallets").doc(ALICE_UID), {
    points: -50,
    balanceUsd: 0.0,
    updatedAt: pastTimestamp(),
  });
  overBudgetBatch.set(alice.collection("ad_campaigns").doc("ad_over"), {
    userId: ALICE_UID,
    username: "alice",
    title: "Too Expensive",
    details: "Over budget ad",
    mediaType: "template_image",
    mediaUrl: "template://gold_luxury",
    templateId: "gold_luxury",
    adType: "interstitial",
    ctaUrl: "",
    pointsCost: 150,
    amountUsd: 1.5,
    status: "active",
    impressionsCount: 0,
    clicksCount: 0,
    createdAt: pastTimestamp(),
    updatedAt: pastTimestamp(),
  });
  await assertFails(overBudgetBatch.commit());
});

test("Ad campaigns support user edit/delete, until-balance-depleted spend, uploaded images, and admin full control", async () => {
  const superAdmin = dbFor(testEnv.authenticatedContext("admin_1", { email: ADMIN_EMAIL, email_verified: true }));
  const alice = dbFor(testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }));
  const bob = dbFor(testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }));

  await assertSucceeds(
    superAdmin.collection("wallets").doc(ALICE_UID).set({
      userId: ALICE_UID,
      points: 100,
      balanceUsd: 1.0,
      totalEarnedUsd: 1.0,
      updatedAt: pastTimestamp(),
    })
  );

  // Alice creates an "until_balance_depleted" uploaded image ad with 4 pts budget and costPerImpression = 2
  const createBatch = alice.batch();
  createBatch.update(alice.collection("wallets").doc(ALICE_UID), {
    points: 96,
    balanceUsd: 0.96,
    updatedAt: pastTimestamp(),
  });
  createBatch.set(alice.collection("ad_campaigns").doc("ad_dep_1"), {
    userId: ALICE_UID,
    username: "alice",
    title: "Flash Product Photo",
    details: "Uploaded photo ad",
    mediaType: "image",
    mediaUrl: "https://cdn.example/ad_photo.jpg",
    templateId: "",
    adType: "interstitial",
    ctaUrl: "https://vyora.example/shop",
    budgetMode: "until_balance_depleted",
    durationDays: 0,
    expiresAtMs: 0,
    pointsCost: 4,
    pointsRemaining: 4,
    pointsSpentTotal: 0,
    costPerImpression: 2,
    amountUsd: 0.04,
    status: "active",
    impressionsCount: 0,
    clicksCount: 0,
    createdAt: pastTimestamp(),
    updatedAt: pastTimestamp(),
  });
  await assertSucceeds(createBatch.commit());

  // Owner edits title, details, and status cleanly without modifying pointsRemaining
  await assertSucceeds(
    alice.collection("ad_campaigns").doc("ad_dep_1").update({
      title: "Updated Photo Ad",
      details: "Updated offer copy",
      status: "active",
      updatedAt: pastTimestamp(),
    })
  );

  // Owner CANNOT inflate pointsRemaining for free
  await assertFails(
    alice.collection("ad_campaigns").doc("ad_dep_1").update({
      pointsRemaining: 9999,
      updatedAt: pastTimestamp(),
    })
  );

  // Bob views the ad -> deducts 2 pts leaving 2 pts remaining (still active)
  await assertSucceeds(
    bob.collection("ad_campaigns").doc("ad_dep_1").update({
      impressionsCount: 1,
      pointsRemaining: 2,
      pointsSpentTotal: 2,
      status: "active",
      updatedAt: pastTimestamp(),
    })
  );

  // Second impression -> deducts 2 pts leaving 0 pts -> status flips to "depleted"
  await assertSucceeds(
    bob.collection("ad_campaigns").doc("ad_dep_1").update({
      impressionsCount: 2,
      pointsRemaining: 0,
      pointsSpentTotal: 4,
      status: "depleted",
      updatedAt: pastTimestamp(),
    })
  );

  // Admin has full control over ads (reactivate + adjust budget/duration)
  await assertSucceeds(
    superAdmin.collection("ad_campaigns").doc("ad_dep_1").update({
      pointsRemaining: 50,
      status: "active",
      updatedAt: pastTimestamp(),
    })
  );

  // Non-owner Bob cannot delete Alice's ad, whereas Alice (and Admin) can
  await assertFails(bob.collection("ad_campaigns").doc("ad_dep_1").delete());
  await assertSucceeds(alice.collection("ad_campaigns").doc("ad_dep_1").delete());
});

test("Sounds: extracted video sound trend creation, single usesCount increment, and tamper denial", async () => {
  const alice = dbFor(testEnv.authenticatedContext(ALICE_UID));
  const bob = dbFor(testEnv.authenticatedContext(BOB_UID));

  await assertSucceeds(
    alice.collection("sounds").doc("ext_snd_1").set({
      title: "Trend Sound @bob",
      artist: "@bob",
      audioUrl: "https://res.cloudinary.com/demo/video/upload/v1/sound.m4a",
      coverUrl: "https://res.cloudinary.com/demo/image/upload/v1/cover.jpg",
      sourceVideoId: "vid_123",
      sourceCreatorUsername: "bob",
      durationSec: 18,
      isLicensed: true,
      creatorId: ALICE_UID,
      usesCount: 1,
      createdAt: pastTimestamp(),
    })
  );

  // Bob joins the extracted trend sound -> allowed +1 increment on usesCount
  await assertSucceeds(
    bob.collection("sounds").doc("ext_snd_1").update({
      usesCount: 2,
    })
  );

  // Non-owner Bob cannot overwrite sound title/audioUrl or jump usesCount arbitrarily
  await assertFails(
    bob.collection("sounds").doc("ext_snd_1").update({
      usesCount: 999,
    })
  );
  await assertFails(
    bob.collection("sounds").doc("ext_snd_1").update({
      title: "Hijacked Title",
    })
  );
});

test("Batched support ticket + initial user message creation succeeds and hands off to AI/moderator", async () => {
  const alice = dbFor(testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }));
  const bob = dbFor(testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }));
  const superAdmin = dbFor(testEnv.authenticatedContext("admin_1", { email: ADMIN_EMAIL, email_verified: true }));

  await assertSucceeds(
    superAdmin.collection("admins").doc(BOB_UID).set({
      userId: BOB_UID,
      email: "bob@example.com",
      role: "moderator",
      permissions: ["reports"],
      assignedBy: "admin_1",
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  const ticketRef = alice.collection("support_tickets").doc("tkt_batch_1");
  const msgRef = ticketRef.collection("messages").doc("msg_batch_1");
  const createBatch = alice.batch();
  createBatch.set(ticketRef, {
    userId: ALICE_UID,
    username: "alice",
    displayName: "Alice",
    subject: "Help with video upload",
    status: "open",
    handledByHuman: false,
    assignedModeratorId: "",
    assignedModeratorName: "",
    lastMessage: "Video compression fails?",
    lastSenderRole: "user",
    createdAt: pastTimestamp(),
    updatedAt: pastTimestamp(),
  });
  createBatch.set(msgRef, {
    ticketId: "tkt_batch_1",
    senderId: ALICE_UID,
    senderName: "Alice",
    senderRole: "user",
    text: "Video compression fails?",
    createdAt: pastTimestamp(),
  });
  await assertSucceeds(createBatch.commit());

  await assertSucceeds(ticketRef.collection("messages").get());

  // AI reply batch succeeds before moderator handoff
  const aiBatch = alice.batch();
  aiBatch.set(ticketRef.collection("messages").doc("ai_batch_1"), {
    ticketId: "tkt_batch_1",
    senderId: ALICE_UID,
    senderName: "VYORA AI",
    senderRole: "ai",
    text: "Try a shorter clip or check storage pool status.",
    createdAt: pastTimestamp(),
  });
  aiBatch.update(ticketRef, {
    status: "ai_replied",
    lastMessage: "Try a shorter clip or check storage pool status.",
    lastSenderRole: "ai",
    updatedAt: pastTimestamp(),
  });
  await assertSucceeds(aiBatch.commit());

  // Moderator Bob joins and replies
  const bobTicketRef = bob.collection("support_tickets").doc("tkt_batch_1");
  const modBatch = bob.batch();
  modBatch.set(bobTicketRef.collection("messages").doc("mod_batch_1"), {
    ticketId: "tkt_batch_1",
    senderId: BOB_UID,
    senderName: "Mod Bob",
    senderRole: "moderator",
    text: "I am checking your ticket now.",
    createdAt: pastTimestamp(),
  });
  modBatch.update(bobTicketRef, {
    handledByHuman: true,
    assignedModeratorId: BOB_UID,
    assignedModeratorName: "Mod Bob",
    status: "human_active",
    lastMessage: "I am checking your ticket now.",
    lastSenderRole: "moderator",
    updatedAt: pastTimestamp(),
  });
  await assertSucceeds(modBatch.commit());

  // AI reply is blocked once handledByHuman == true
  await assertFails(
    alice.collection("support_tickets").doc("tkt_batch_1").collection("messages").doc("ai_blocked_1").set({
      ticketId: "tkt_batch_1",
      senderId: ALICE_UID,
      senderName: "VYORA AI",
      senderRole: "ai",
      text: "Blocked AI reply",
      createdAt: pastTimestamp(),
    })
  );
});

test("Storage pools allow admin setup, creator telemetry increments & auto-full marking, and block credential tampering", async () => {
  const superAdmin = dbFor(testEnv.authenticatedContext("admin_1", { email: ADMIN_EMAIL, email_verified: true }));
  const alice = dbFor(testEnv.authenticatedContext(ALICE_UID));

  await assertFails(
    alice.collection("storage_pools").doc("pool_unauth").set({
      label: "Unauthorized Pool",
      provider: "supabase",
      endpointUrl: "https://evil.supabase.co",
      anonKey: "k",
      bucketName: "b",
      usedBytes: 0,
      capacityBytes: 1000000000,
      filesCount: 0,
      status: "active",
      priority: 1,
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  await assertSucceeds(
    superAdmin.collection("storage_pools").doc("pool_supa_1").set({
      label: "Supabase Free 1GB",
      provider: "supabase",
      cloudName: "",
      uploadPreset: "",
      endpointUrl: "https://demo.supabase.co",
      anonKey: "public_anon_key_demo",
      bucketName: "vyora-media",
      usedBytes: 0,
      capacityBytes: 1000000000,
      filesCount: 0,
      status: "active",
      priority: 1,
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  await assertSucceeds(alice.collection("storage_pools").get());

  // Creator reports upload bytes and marks full when quota exhausted
  await assertSucceeds(
    alice.collection("storage_pools").doc("pool_supa_1").update({
      usedBytes: 1000000000,
      filesCount: 1,
      status: "full",
      updatedAt: pastTimestamp(),
    })
  );

  // Non-admin cannot change endpointUrl or decrement usedBytes
  await assertFails(
    alice.collection("storage_pools").doc("pool_supa_1").update({
      endpointUrl: "https://hijack.supabase.co",
      updatedAt: pastTimestamp(),
    })
  );
  await assertFails(
    alice.collection("storage_pools").doc("pool_supa_1").update({
      usedBytes: 0,
      filesCount: 1,
      status: "full",
      updatedAt: pastTimestamp(),
    })
  );
});

test("Agencies system enforces admin creation, admin-only join approval, gift commission atomicity, bonus idempotency, and payout review", async () => {
  const firebaseCompat = require("/usr/local/lib/node_modules/@firebase/rules-unit-testing/node_modules/firebase/compat/app").default;
  require("/usr/local/lib/node_modules/@firebase/rules-unit-testing/node_modules/firebase/compat/firestore");
  const increment = (n) => firebaseCompat.firestore.FieldValue.increment(n);

  const superAdmin = dbFor(testEnv.authenticatedContext("admin_1", { email: ADMIN_EMAIL, email_verified: true }));
  const manager = dbFor(testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }));
  const host = dbFor(testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }));
  const viewer = dbFor(testEnv.authenticatedContext("viewer_999", { email: "v@example.com", email_verified: true }));

  // Seed profiles & wallets
  await assertSucceeds(manager.collection("profiles").doc(ALICE_UID).set({
    userId: ALICE_UID, username: "alice_mgr", displayName: "Alice Mgr",
    isPrivate: false, isBanned: false, followersCount: 0, followingCount: 0, likesCount: 0,
    createdAt: pastTimestamp(), updatedAt: pastTimestamp(),
  }));
  await assertSucceeds(host.collection("profiles").doc(BOB_UID).set({
    userId: BOB_UID, username: "bob_host", displayName: "Bob Host",
    isPrivate: false, isBanned: false, followersCount: 0, followingCount: 0, likesCount: 0,
    createdAt: pastTimestamp(), updatedAt: pastTimestamp(),
  }));
  await assertSucceeds(superAdmin.collection("wallets").doc(BOB_UID).set({
    userId: BOB_UID, points: 0, balanceUsd: 0.0, totalEarnedUsd: 0.0, updatedAt: pastTimestamp(),
  }));
  await assertSucceeds(superAdmin.collection("wallets").doc("viewer_999").set({
    userId: "viewer_999", points: 500, balanceUsd: 5.0, totalEarnedUsd: 5.0, updatedAt: pastTimestamp(),
  }));

  // Non-admin cannot create an agency or invite code
  await assertFails(manager.collection("agencies").doc("ag_1").set({
    name: "Fake Agency", inviteCode: "AGFAKE11", status: "active", managerUserId: ALICE_UID,
    commissionPercent: 10, membersCount: 0, totalLiveSeconds: 0, totalGiftPoints: 0,
    totalCommissionPoints: 0, totalBonusPoints: 0, totalEarnedPoints: 0,
    availableBalancePoints: 0, pendingPayoutPoints: 0, totalPaidOutPoints: 0,
    createdAt: pastTimestamp(), updatedAt: pastTimestamp(),
  }));

  // SuperAdmin creates Agency + Code Map
  await assertSucceeds(superAdmin.collection("agencies").doc("ag_1").set({
    name: "Nile Stars Agency", description: "Top live creators", inviteCode: "AGNILE01",
    status: "active", managerUserId: ALICE_UID, managerUsername: "alice_mgr", managerDisplayName: "Alice Mgr",
    commissionPercent: 10, bonusPercent: 5, flatBonusPoints: 200, minMonthlyHours: 10, minActiveHosts: 1, minMonthlyGiftPoints: 50,
    useCustomBonusRules: true, membersCount: 0, totalLiveSeconds: 0, monthKey: "2026-11",
    monthLiveSeconds: 0, monthGiftPoints: 0, totalGiftPoints: 0, totalCommissionPoints: 0,
    totalBonusPoints: 0, totalEarnedPoints: 0, availableBalancePoints: 0, pendingPayoutPoints: 0, totalPaidOutPoints: 0,
    createdBy: "admin_1", createdAt: pastTimestamp(), updatedAt: pastTimestamp(),
  }));
  await assertSucceeds(superAdmin.collection("agency_codes").doc("AGNILE01").set({
    code: "AGNILE01", agencyId: "ag_1", agencyName: "Nile Stars Agency", status: "active",
    createdAt: pastTimestamp(), updatedAt: pastTimestamp(),
  }));

  // Host looks up invite code and sends join request
  await assertSucceeds(host.collection("agency_codes").doc("AGNILE01").get());
  await assertSucceeds(host.collection("agency_join_requests").doc(`ag_1_${BOB_UID}`).set({
    agencyId: "ag_1", agencyName: "Nile Stars Agency", inviteCode: "AGNILE01",
    managerUserId: ALICE_UID, hostUserId: BOB_UID, hostUsername: "bob_host", hostDisplayName: "Bob Host",
    hostAvatarUrl: "", note: "Daily live streamer", status: "pending", reviewedBy: "", reviewNote: "",
    createdAt: pastTimestamp(), updatedAt: pastTimestamp(),
  }));

  // Neither host nor agency manager can self-approve join request or directly create membership
  await assertFails(host.collection("agency_join_requests").doc(`ag_1_${BOB_UID}`).update({
    status: "approved", reviewedBy: BOB_UID, reviewNote: "self", updatedAt: pastTimestamp(),
  }));
  await assertFails(manager.collection("agency_join_requests").doc(`ag_1_${BOB_UID}`).update({
    status: "approved", reviewedBy: ALICE_UID, reviewNote: "mgr", updatedAt: pastTimestamp(),
  }));
  await assertFails(manager.collection("agency_members").doc(BOB_UID).set({
    agencyId: "ag_1", agencyName: "Nile Stars Agency", managerUserId: ALICE_UID,
    hostUserId: BOB_UID, hostUsername: "bob_host", status: "active",
    liveSecondsTotal: 0, liveSessionsCount: 0, totalGiftsCount: 0, totalGiftPoints: 0,
    hostEarningsPoints: 0, agencyCommissionPoints: 0,
  }));

  // Admin approves join request and links host atomically
  const approveBatch = superAdmin.batch();
  approveBatch.update(superAdmin.collection("agency_join_requests").doc(`ag_1_${BOB_UID}`), {
    status: "approved", reviewedBy: "admin_1", reviewNote: "Welcome!", updatedAt: pastTimestamp(),
  });
  approveBatch.set(superAdmin.collection("agency_members").doc(BOB_UID), {
    agencyId: "ag_1", agencyName: "Nile Stars Agency", managerUserId: ALICE_UID,
    hostUserId: BOB_UID, hostUsername: "bob_host", hostDisplayName: "Bob Host", hostAvatarUrl: "",
    status: "active", liveSecondsTotal: 0, liveSessionsCount: 0, monthKey: "2026-11",
    monthLiveSeconds: 0, monthGiftPoints: 0, totalGiftsCount: 0, totalGiftPoints: 0,
    hostEarningsPoints: 0, agencyCommissionPoints: 0, lastLiveAtMs: 0,
    joinedAt: pastTimestamp(), updatedAt: pastTimestamp(),
  });
  approveBatch.update(superAdmin.collection("agencies").doc("ag_1"), {
    membersCount: 1, updatedAt: pastTimestamp(),
  });
  approveBatch.update(superAdmin.collection("profiles").doc(BOB_UID), {
    agencyId: "ag_1", agencyName: "Nile Stars Agency", agencyRole: "host", updatedAt: pastTimestamp(),
  });
  await assertSucceeds(approveBatch.commit());

  // Host starts live, then accumulates live broadcast duration on stream end
  await assertSucceeds(host.collection("live_streams").doc("stream_ag_1").set({
    hostId: BOB_UID, hostUsername: "bob_host", hostAvatarUrl: "", channelName: "vy_bob_1",
    title: "Agency Stream", isActive: true, viewerCount: 1, likesCount: 0, giftsCount: 0, giftsPointsTotal: 0,
    startedAt: pastTimestamp(),
  }));

  // Viewer sends 100-pt gift -> atomically updates host wallet + agency + member + agency_ledger
  const giftId = "gift_ag_100";
  const giftBatch = viewer.batch();
  const streamRef = viewer.collection("live_streams").doc("stream_ag_1");
  giftBatch.set(streamRef.collection("gifts").doc(giftId), {
    streamId: "stream_ag_1", giftId: "firework", giftName: "Firework", giftEmoji: "🎆",
    pointsCost: 100, amountUsd: 1.0, grossAmountUsd: 1.0,
    hostSharePercent: 75, hostPointsEarned: 75, hostAmountUsd: 0.75,
    appSharePercent: 25, appPointsEarned: 25, appAmountUsd: 0.25,
    senderId: "viewer_999", senderUsername: "viewer", hostId: BOB_UID, createdAt: pastTimestamp(),
  });
  giftBatch.update(viewer.collection("wallets").doc("viewer_999"), {
    points: 400, balanceUsd: 4.0, updatedAt: pastTimestamp(),
  });
  giftBatch.set(viewer.collection("wallets").doc("viewer_999").collection("transactions").doc("tx_v_1"), {
    userId: "viewer_999", type: "live_gift_sent", pointsDelta: -100, amountDelta: -1.0,
    streamId: "stream_ag_1", giftId, status: "completed", createdAt: pastTimestamp(),
  });
  giftBatch.update(viewer.collection("wallets").doc(BOB_UID), {
    points: increment(75), balanceUsd: increment(0.75), totalEarnedUsd: increment(0.75),
    lastGiftStreamId: "stream_ag_1", lastGiftId: giftId, updatedAt: pastTimestamp(),
  });
  giftBatch.set(viewer.collection("wallets").doc(BOB_UID).collection("transactions").doc("tx_h_1"), {
    userId: BOB_UID, type: "live_gift_received", pointsDelta: 75, amountDelta: 0.75,
    streamId: "stream_ag_1", giftId, status: "completed", createdAt: pastTimestamp(),
  });
  giftBatch.set(viewer.collection("app_revenue").doc(giftId), {
    giftId, streamId: "stream_ag_1", senderId: "viewer_999", hostId: BOB_UID,
    grossPoints: 100, hostPoints: 75, appPointsEarned: 25, appSharePercent: 25, amountUsd: 0.25,
    createdAt: pastTimestamp(),
  });
  giftBatch.update(streamRef, { giftsCount: 1, giftsPointsTotal: 100 });
  giftBatch.update(viewer.collection("agency_members").doc(BOB_UID), {
    monthKey: "2026-11", monthGiftPoints: 100, totalGiftsCount: 1, totalGiftPoints: 100,
    hostEarningsPoints: 75, agencyCommissionPoints: 10,
    lastGiftStreamId: "stream_ag_1", lastGiftId: giftId, updatedAt: pastTimestamp(),
  });
  giftBatch.update(viewer.collection("agencies").doc("ag_1"), {
    monthKey: "2026-11", monthGiftPoints: 100, totalGiftPoints: 100,
    totalCommissionPoints: 10, totalEarnedPoints: 10, availableBalancePoints: 10,
    lastGiftStreamId: "stream_ag_1", lastGiftId: giftId, updatedAt: pastTimestamp(),
  });
  giftBatch.set(viewer.collection("agency_ledger").doc(giftId), {
    agencyId: "ag_1", agencyName: "Nile Stars Agency", managerUserId: ALICE_UID,
    type: "commission", monthKey: "2026-11", hostUserId: BOB_UID, hostUsername: "bob_host",
    senderId: "viewer_999", streamId: "stream_ag_1", giftId, grossPoints: 100, ratePercent: 10,
    pointsAmount: 10, amountUsd: 0.1, description: "Gift commission 10%", status: "credited",
    createdBy: "viewer_999", createdAt: pastTimestamp(),
  });
  await assertSucceeds(giftBatch.commit());

  // Host records live broadcast seconds (e.g. 1800s) atomically on member + agency
  const liveDurBatch = host.batch();
  liveDurBatch.update(host.collection("agency_members").doc(BOB_UID), {
    liveSecondsTotal: 1800, liveSessionsCount: 1, monthKey: "2026-11", monthLiveSeconds: 1800,
    lastLiveAtMs: Date.now(), updatedAt: pastTimestamp(),
  });
  liveDurBatch.update(host.collection("agencies").doc("ag_1"), {
    totalLiveSeconds: 1800, monthKey: "2026-11", monthLiveSeconds: 1800, updatedAt: pastTimestamp(),
  });
  await assertSucceeds(liveDurBatch.commit());

  // Manager can read ledger & members, and submit payout request deducting availableBalancePoints atomically
  await assertSucceeds(manager.collection("agency_ledger").where("managerUserId", "==", ALICE_UID).get());
  await assertSucceeds(manager.collection("agency_members").where("managerUserId", "==", ALICE_UID).get());

  // Forging payout without deducting availableBalancePoints fails
  await assertFails(manager.collection("agency_payout_requests").doc("pay_spoof").set({
    agencyId: "ag_1", agencyName: "Nile Stars Agency", managerUserId: ALICE_UID, managerUsername: "alice_mgr",
    pointsRequested: 10, amountUsd: 0.1, method: "wallet_transfer", accountDetails: ALICE_UID,
    status: "pending", reviewedBy: "", reviewNote: "", createdAt: pastTimestamp(), updatedAt: pastTimestamp(),
  }));

  // Valid payout request succeeds
  const payBatch = manager.batch();
  payBatch.update(manager.collection("agencies").doc("ag_1"), {
    availableBalancePoints: 0, pendingPayoutPoints: 10, updatedAt: pastTimestamp(),
  });
  payBatch.set(manager.collection("agency_payout_requests").doc("pay_1"), {
    agencyId: "ag_1", agencyName: "Nile Stars Agency", managerUserId: ALICE_UID, managerUsername: "alice_mgr",
    pointsRequested: 10, amountUsd: 0.1, method: "wallet_transfer", accountDetails: ALICE_UID,
    status: "pending", reviewedBy: "", reviewNote: "", createdAt: pastTimestamp(), updatedAt: pastTimestamp(),
  });
  await assertSucceeds(payBatch.commit());

  // Manager cannot self-approve own payout; SuperAdmin approves & credits wallet
  await assertFails(manager.collection("agency_payout_requests").doc("pay_1").update({
    status: "approved", reviewedBy: ALICE_UID, reviewNote: "self", updatedAt: pastTimestamp(),
  }));
  await assertSucceeds(superAdmin.collection("agency_payout_requests").doc("pay_1").update({
    status: "approved", reviewedBy: "admin_1", reviewNote: "Paid to wallet", updatedAt: pastTimestamp(),
  }));
});

test("Community replies library, private WhatsApp config, and gateway top-up webhook security rules", async () => {
  const superAdmin = dbFor(testEnv.authenticatedContext("admin_1", { email: ADMIN_EMAIL, email_verified: true }));
  const alice = dbFor(testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }));

  // Admin creates active & inactive FAQ items
  await assertSucceeds(superAdmin.collection("support_faq").doc("faq_wallet").set({
    category: "wallet",
    questionAr: "كيف أشحن رصيد المحفظة؟",
    questionEn: "How do I top up?",
    answerAr: "اختر الشحن الفوري عبر البوابة المعتمدة أو التحويل.",
    answerEn: "Use instant gateway or local transfer.",
    keywords: ["شحن", "محفظة", "topup"],
    isActive: true,
    sortOrder: 1,
    hitCount: 0,
    updatedBy: "admin_1",
    createdAt: pastTimestamp(),
    updatedAt: pastTimestamp(),
  }));
  await assertSucceeds(superAdmin.collection("support_faq").doc("faq_draft").set({
    category: "general",
    questionAr: "مسودة مخفية",
    questionEn: "Hidden draft",
    answerAr: "لا يجب أن يراها المستخدم العادي",
    answerEn: "Hidden",
    keywords: [],
    isActive: false,
    sortOrder: 2,
    hitCount: 0,
    updatedBy: "admin_1",
    createdAt: pastTimestamp(),
    updatedAt: pastTimestamp(),
  }));

  // Regular user can read active FAQ, cannot read inactive FAQ or write FAQ
  await assertSucceeds(alice.collection("support_faq").doc("faq_wallet").get());
  await assertFails(alice.collection("support_faq").doc("faq_draft").get());
  await assertFails(alice.collection("support_faq").doc("faq_hack").set({
    category: "wallet", questionAr: "سؤال", answerAr: "جواب", isActive: true,
    createdAt: pastTimestamp(), updatedAt: pastTimestamp(),
  }));

  // Private admin WhatsApp config is completely locked from regular users
  await assertSucceeds(superAdmin.collection("admin_private_config").doc("support").set({
    rawWhatsappTarget: "+201000000001",
    maskedLabel: "دعم واتساب المباشر",
    updatedBy: "admin_1",
    updatedAt: pastTimestamp(),
  }));
  await assertFails(alice.collection("admin_private_config").doc("support").get());
  await assertFails(alice.collection("admin_private_config").doc("support").set({
    rawWhatsappTarget: "+201111111111", updatedAt: pastTimestamp(),
  }));

  // User creates support ticket & records library reply + WhatsApp handoff suggestion
  await assertSucceeds(alice.collection("support_tickets").doc("tk_lib_1").set({
    userId: ALICE_UID,
    username: "alice",
    displayName: "Alice",
    subject: "مشكلة خاصة بالبث",
    status: "open",
    handledByHuman: false,
    whatsappHandoffSuggested: false,
    matchedFaqId: "",
    lastMessage: "لدي استفسار خارج المكتبة",
    lastSenderRole: "user",
    createdAt: pastTimestamp(),
    updatedAt: pastTimestamp(),
  }));
  await assertSucceeds(alice.collection("support_tickets").doc("tk_lib_1").collection("messages").doc("msg_lib_1").set({
    ticketId: "tk_lib_1",
    senderId: ALICE_UID,
    senderName: "مكتبة الدعم",
    senderRole: "library",
    text: "لم نجد إجابة مطابقة — يمكنك التحويل إلى واتساب الدعم.",
    matchedFaqId: "",
    whatsappHandoffSuggested: true,
    createdAt: pastTimestamp(),
  }));
  await assertSucceeds(alice.collection("support_tickets").doc("tk_lib_1").update({
    status: "whatsapp_handoff",
    lastMessage: "لم نجد إجابة مطابقة — يمكنك التحويل إلى واتساب الدعم.",
    lastSenderRole: "library",
    whatsappHandoffSuggested: true,
    matchedFaqId: "",
    updatedAt: pastTimestamp(),
  }));

  // User cannot forge webhookVerified=true or status=approved on topup_requests
  await assertFails(alice.collection("topup_requests").doc("topup_spoof").set({
    userId: ALICE_UID,
    username: "alice",
    method: "auto_gateway",
    amountEgp: 100,
    amountUsd: 2,
    pointsRequested: 200,
    senderReference: "paymob:spoof",
    gatewayProvider: "paymob",
    webhookVerified: true,
    status: "pending",
    createdAt: pastTimestamp(),
    updatedAt: pastTimestamp(),
  }));
});

test("User stories creation, viewer tracking, and deletion security rules", async () => {
  const alice = dbFor(testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }));
  const bob = dbFor(testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }));
  const expires = Date.now() + 24 * 60 * 60 * 1000;

  // Alice creates a valid story
  await assertSucceeds(alice.collection("stories").doc("st_1").set({
    userId: ALICE_UID,
    username: "alice",
    avatarUrl: "",
    mediaUrl: "https://example.com/story1.mp4",
    thumbnailUrl: "https://example.com/story1.jpg",
    mediaType: "video",
    caption: "Share to VYORA story",
    sourceVideoId: "vid_1",
    durationSec: 15,
    expiresAtMs: expires,
    viewerIds: [],
    createdAt: pastTimestamp(),
  }));

  // Bob cannot spoof a story owned by Alice
  await assertFails(bob.collection("stories").doc("st_spoof").set({
    userId: ALICE_UID,
    username: "alice",
    mediaUrl: "https://example.com/spoof.mp4",
    mediaType: "video",
    expiresAtMs: expires,
    viewerIds: [],
    createdAt: pastTimestamp(),
  }));

  // Bob can read Alice's story and mark only himself as viewer
  await assertSucceeds(bob.collection("stories").doc("st_1").get());
  await assertSucceeds(bob.collection("stories").doc("st_1").update({
    viewerIds: [BOB_UID],
  }));

  // Bob cannot alter Alice's story caption or delete her story
  await assertFails(bob.collection("stories").doc("st_1").update({ caption: "hacked" }));
  await assertFails(bob.collection("stories").doc("st_1").delete());

  // Alice can delete her own story
  await assertSucceeds(alice.collection("stories").doc("st_1").delete());
});

test("Global admin theme updates and ad http/https CTA URLs enforce admin-only theme writes", async () => {
  const superAdmin = dbFor(testEnv.authenticatedContext("admin_1", { email: ADMIN_EMAIL, email_verified: true }));
  const alice = dbFor(testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }));

  await assertSucceeds(
    superAdmin.collection("admin_settings").doc("global").set({
      pointValueUsd: 0.01,
      minWithdrawalUsd: 10.0,
      rewardsEnabled: true,
      maxVideoDurationSec: 180,
      watchWheelEnabled: true,
      watchWheelCycleSec: 30,
      watchWheelPointsPerCycle: 5,
      watchWheelDailyCapCycles: 60,
      activeThemeId: "vyora_default",
      updatedBy: "admin_1",
      updatedAt: pastTimestamp(),
    })
  );

  // Admin can activate seasonal themes (e.g., ramadan) and future custom theme IDs
  await assertSucceeds(
    superAdmin.collection("admin_settings").doc("global").update({
      activeThemeId: "ramadan",
      updatedBy: "admin_1",
      updatedAt: pastTimestamp(),
    })
  );

  // Any signed-in user can read global theme setting
  const aliceSnap = await assertSucceeds(alice.collection("admin_settings").doc("global").get());
  if (aliceSnap.data().activeThemeId !== "ramadan") {
    throw new Error("Expected activeThemeId to be ramadan");
  }

  // Non-admin cannot change global app theme; invalid theme ID format rejected
  await assertFails(
    alice.collection("admin_settings").doc("global").update({
      activeThemeId: "halloween",
      updatedBy: ALICE_UID,
      updatedAt: pastTimestamp(),
    })
  );
  await assertFails(
    superAdmin.collection("admin_settings").doc("global").update({
      activeThemeId: "INVALID THEME!",
      updatedBy: "admin_1",
      updatedAt: pastTimestamp(),
    })
  );

  // Ad campaign accepts both https:// and http:// CTA URLs, rejects javascript:
  await assertSucceeds(
    superAdmin.collection("ad_campaigns").doc("ad_http_1").set({
      userId: "admin_1",
      username: "vyora_admin",
      title: "App Promo",
      details: "Download our app now",
      mediaType: "template_image",
      mediaUrl: "",
      templateId: "neon_sale",
      adType: "banner",
      ctaUrl: "http://example.com/download",
      budgetMode: "fixed_duration",
      durationDays: 3,
      expiresAtMs: Date.now() + 86400000,
      pointsRemaining: 0,
      pointsSpentTotal: 0,
      costPerImpression: 1,
      pointsCost: 50,
      amountUsd: 0.5,
      status: "active",
      impressionsCount: 0,
      clicksCount: 0,
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );
  await assertFails(
    superAdmin.collection("ad_campaigns").doc("ad_xss_1").set({
      userId: "admin_1",
      username: "vyora_admin",
      title: "Bad Link",
      details: "XSS",
      mediaType: "template_image",
      mediaUrl: "",
      templateId: "neon_sale",
      adType: "banner",
      ctaUrl: "javascript:alert(1)",
      budgetMode: "fixed_duration",
      durationDays: 1,
      expiresAtMs: Date.now() + 86400000,
      pointsRemaining: 0,
      pointsSpentTotal: 0,
      costPerImpression: 1,
      pointsCost: 50,
      amountUsd: 0.5,
      status: "active",
      impressionsCount: 0,
      clicksCount: 0,
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );
});

test("VYORA Channels enforce atomic wallet purchase, owner program updates, free Quran Radio invariant, and channel gifts", async () => {
  const firebaseCompat = require("/usr/local/lib/node_modules/@firebase/rules-unit-testing/node_modules/firebase/compat/app").default;
  require("/usr/local/lib/node_modules/@firebase/rules-unit-testing/node_modules/firebase/compat/firestore");
  const increment = (n) => firebaseCompat.firestore.FieldValue.increment(n);

  const superAdmin = dbFor(testEnv.authenticatedContext("admin_1", { email: ADMIN_EMAIL, email_verified: true }));
  const alice = dbFor(testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }));
  const bob = dbFor(testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }));

  // Seed wallets for Alice and Bob
  await assertSucceeds(superAdmin.collection("wallets").doc(ALICE_UID).set({
    userId: ALICE_UID, points: 2000, balanceUsd: 20.0, totalEarnedUsd: 20.0, updatedAt: pastTimestamp(),
  }));
  await assertSucceeds(superAdmin.collection("wallets").doc(BOB_UID).set({
    userId: BOB_UID, points: 500, balanceUsd: 5.0, totalEarnedUsd: 5.0, updatedAt: pastTimestamp(),
  }));

  // Admin creates standalone free Quran Radio channel + a channel package + channel settings
  await assertSucceeds(superAdmin.collection("admin_settings").doc("global").set({
    pointValueUsd: 0.01,
    minWithdrawalUsd: 10.0,
    rewardsEnabled: true,
    maxVideoDurationSec: 180,
    watchWheelEnabled: true,
    watchWheelCycleSec: 30,
    watchWheelPointsPerCycle: 5,
    watchWheelDailyCapCycles: 60,
    channelPurchaseEnabled: true,
    defaultChannelPricePoints: 1000,
    defaultChannelFeatures: ["اسم قناة خاص", "إدارة جدول البرامج"],
    quranRadioEnabled: true,
    quranRadioTitle: "إذاعة القرآن الكريم",
    quranRadioStreamUrl: "https://n0a.radiojar.com/8s5u5tpdtwzuv",
    channelPaymentNotes: "الدفع متاح عبر فودافون كاش أو إنستاباي أو البطاقة البنكية",
    updatedBy: "admin_1",
    updatedAt: pastTimestamp(),
  }));

  await assertSucceeds(superAdmin.collection("channel_packages").doc("pkg_standard").set({
    nameAr: "الباقة الأساسية",
    nameEn: "Standard Package",
    descriptionAr: "قناة باسمك مع جدول برامج كامل",
    pricePoints: 1000,
    features: ["بث مباشر", "جدول برامج"],
    services: ["ربط البث"],
    benefits: ["انتشار أكبر"],
    isActive: true,
    sortOrder: 1,
    updatedAt: pastTimestamp(),
  }));

  // Non-admin cannot create channel package
  await assertFails(alice.collection("channel_packages").doc("pkg_hack").set({
    nameAr: "باقة مجانية", pricePoints: 1, isActive: true, sortOrder: 1, updatedAt: pastTimestamp(),
  }));

  // Quran Radio invariant: non-admin cannot create, modify, or paywall quran_radio
  await assertFails(alice.collection("vyora_channels").doc("quran_radio").set({
    name: "Hijacked Quran", category: "quran_radio", ownerUserId: ALICE_UID,
    isQuranRadio: true, isFree: true, streamUrl: "https://example.com/audio.mp3",
    isLive: true, viewerCount: 0, isActive: true, isVisible: true, pricePointsPaid: 0,
    createdAt: pastTimestamp(), updatedAt: pastTimestamp(),
  }));
  await assertSucceeds(superAdmin.collection("vyora_channels").doc("quran_radio").set({
    name: "إذاعة القرآن الكريم", category: "quran_radio", ownerUserId: "",
    isQuranRadio: true, isFree: true, streamUrl: "https://n0a.radiojar.com/8s5u5tpdtwzuv",
    isLive: true, viewerCount: 0, operatingHours: "24/7",
    isActive: true, isVisible: true, pricePointsPaid: 0, giftsCount: 0, giftsPointsTotal: 0,
    createdAt: pastTimestamp(), updatedAt: pastTimestamp(),
  }));
  await assertFails(alice.collection("vyora_channels").doc("quran_radio").update({
    isFree: false, pricePointsPaid: 500,
  }));

  // Free channel creation without wallet deduction fails
  await assertFails(alice.collection("vyora_channels").doc("ch_free_fail").set({
    name: "قناة بدون دفع", category: "broadcaster", ownerUserId: ALICE_UID, ownerUsername: "alice",
    isQuranRadio: false, isFree: false, isLive: false, viewerCount: 0,
    isActive: true, isVisible: true, pricePointsPaid: 1000, giftsCount: 0, giftsPointsTotal: 0,
    createdAt: pastTimestamp(), updatedAt: pastTimestamp(),
  }));

  // Alice purchases a channel with atomic wallet deduction (2000 -> 1000)
  const buyBatch = alice.batch();
  buyBatch.update(alice.collection("wallets").doc(ALICE_UID), {
    points: 1000, balanceUsd: 10.0, updatedAt: pastTimestamp(),
  });
  buyBatch.set(alice.collection("wallets").doc(ALICE_UID).collection("transactions").doc("tx_ch_buy_1"), {
    userId: ALICE_UID, type: "channel_purchase", pointsDelta: -1000, amountDelta: -10.0,
    description: "شراء قناة: قناة أليس", channelId: "ch_alice_1", status: "completed",
    createdAt: pastTimestamp(),
  });
  buyBatch.set(alice.collection("vyora_channels").doc("ch_alice_1"), {
    name: "قناة أليس", description: "برامج يومية ومنوعات", category: "broadcaster",
    ownerUserId: ALICE_UID, ownerUsername: "alice", ownerDisplayName: "Alice",
    isQuranRadio: false, isFree: false, streamUrl: "", isLive: false, activeLiveStreamId: "",
    viewerCount: 0, operatingHours: "6م - 12ص", upcomingBroadcastNote: "انتظرونا الليلة",
    upcomingStartAtLabel: "09:00 م", programs: [], isActive: true, isVisible: true,
    packageId: "pkg_standard", pricePointsPaid: 1000, giftsCount: 0, giftsPointsTotal: 0,
    createdAt: pastTimestamp(), updatedAt: pastTimestamp(),
  });
  await assertSucceeds(buyBatch.commit());

  // Alice (owner) can update her channel programs, working hours, upcoming broadcast note, and smart link metadata
  await assertSucceeds(alice.collection("vyora_channels").doc("ch_alice_1").update({
    operatingHours: "يومياً 5م - 1ص",
    upcomingBroadcastNote: "حلقة خاصة اليوم",
    programs: [{ id: "p1", title: "سهرة مع الجمهور", scheduleDays: "يومياً", startTime: "08:00 م", endTime: "10:00 م", description: "دردشة" }],
    smartSlug: "alice-tv-ch1",
    smartLinkUrl: "https://vyora-edge.workers.dev/channel/alice-tv-ch1?cid=ch_alice_1",
    updatedAt: pastTimestamp(),
  }));

  // Bob (non-owner) cannot edit Alice's programs, smart link, toggle visibility, or delete the channel
  await assertFails(bob.collection("vyora_channels").doc("ch_alice_1").update({
    name: "قناة مسروقة", updatedAt: pastTimestamp(),
  }));
  await assertFails(bob.collection("vyora_channels").doc("ch_alice_1").update({
    smartLinkUrl: "https://evil.workers.dev/channel/hijack", updatedAt: pastTimestamp(),
  }));
  await assertFails(bob.collection("vyora_channels").doc("ch_alice_1").delete());

  // Bob (viewer) can join/leave channel viewer presence (+1 / -1)
  await assertSucceeds(bob.collection("vyora_channels").doc("ch_alice_1").update({
    viewerCount: 1,
  }));

  // Bob sends a direct 100-pt gift inside Alice's channel -> atomically updates Alice wallet, app_revenue, and channel stats
  const giftId = "ch_gift_100";
  const giftBatch = bob.batch();
  const chRef = bob.collection("vyora_channels").doc("ch_alice_1");
  giftBatch.set(chRef.collection("gifts").doc(giftId), {
    channelId: "ch_alice_1", giftId: "diamond", giftName: "ماسة", giftEmoji: "💎",
    pointsCost: 100, amountUsd: 1.0, grossAmountUsd: 1.0,
    hostSharePercent: 75, hostPointsEarned: 75, hostAmountUsd: 0.75,
    appSharePercent: 25, appPointsEarned: 25, appAmountUsd: 0.25,
    senderId: BOB_UID, senderUsername: "bob", hostId: ALICE_UID, createdAt: pastTimestamp(),
  });
  giftBatch.update(bob.collection("wallets").doc(BOB_UID), {
    points: 400, balanceUsd: 4.0, updatedAt: pastTimestamp(),
  });
  giftBatch.set(bob.collection("wallets").doc(BOB_UID).collection("transactions").doc("tx_ch_gift_b"), {
    userId: BOB_UID, type: "channel_gift_sent", pointsDelta: -100, amountDelta: -1.0,
    channelId: "ch_alice_1", giftId, status: "completed", createdAt: pastTimestamp(),
  });
  giftBatch.update(bob.collection("wallets").doc(ALICE_UID), {
    points: increment(75), balanceUsd: increment(0.75), totalEarnedUsd: increment(0.75),
    lastGiftChannelId: "ch_alice_1", lastGiftId: giftId, updatedAt: pastTimestamp(),
  });
  giftBatch.set(bob.collection("wallets").doc(ALICE_UID).collection("transactions").doc("tx_ch_gift_a"), {
    userId: ALICE_UID, type: "channel_gift_received", pointsDelta: 75, amountDelta: 0.75,
    channelId: "ch_alice_1", giftId, status: "completed", createdAt: pastTimestamp(),
  });
  giftBatch.set(bob.collection("app_revenue").doc(giftId), {
    giftId, streamId: "", channelId: "ch_alice_1", senderId: BOB_UID, hostId: ALICE_UID,
    grossPoints: 100, hostPoints: 75, appPointsEarned: 25, appSharePercent: 25, amountUsd: 0.25,
    createdAt: pastTimestamp(),
  });
  giftBatch.update(chRef, { giftsCount: 1, giftsPointsTotal: 100 });
  await assertSucceeds(giftBatch.commit());

  // Channel owner can link a live internet foreign movies or sports HTTPS stream in Channel Management
  await assertSucceeds(alice.collection("vyora_channels").doc("ch_alice_1").update({
    category: "foreign_movies",
    externalStreamEnabled: true,
    externalStreamType: "foreign_movies",
    externalStreamLabel: "سينما أفلام أجنبي مباشر",
    streamUrl: "https://cdn.example.com/movies/live/index.m3u8",
    isLive: true,
    updatedAt: pastTimestamp(),
  }));

  // Insecure non-HTTPS stream URL must be rejected
  await assertFails(alice.collection("vyora_channels").doc("ch_alice_1").update({
    externalStreamEnabled: true,
    externalStreamType: "sports",
    streamUrl: "http://insecure.example.com/sports/live.m3u8",
    updatedAt: pastTimestamp(),
  }));

  // Non-owner cannot hijack external stream URL on Alice's channel
  await assertFails(bob.collection("vyora_channels").doc("ch_alice_1").update({
    externalStreamEnabled: true,
    externalStreamType: "sports",
    streamUrl: "https://evil.example.com/stream.m3u8",
    updatedAt: pastTimestamp(),
  }));

  // Admin can create or update a dedicated Sports Channel linked to an online live stream
  await assertSucceeds(superAdmin.collection("vyora_channels").doc("ch_sports_1").set({
    name: "فيورا سبورت المباشرة",
    description: "تغطية رياضية ومباريات مباشرة",
    category: "sports",
    ownerUserId: ALICE_UID,
    ownerUsername: "alice",
    ownerDisplayName: "Alice",
    isQuranRadio: false,
    isFree: false,
    streamUrl: "https://cdn.example.com/sports/channel1.m3u8",
    externalStreamEnabled: true,
    externalStreamType: "sports",
    externalStreamLabel: "القناة الرياضية 1",
    isLive: true,
    activeLiveStreamId: "",
    viewerCount: 0,
    operatingHours: "24/7",
    isActive: true,
    isVisible: true,
    pricePointsPaid: 0,
    giftsCount: 0,
    giftsPointsTotal: 0,
    createdAt: pastTimestamp(),
    updatedAt: pastTimestamp(),
  }));
});

test("VYORA TV enforces encrypted stream protection, paid subscriptions, owner isolation, short_video limit, ads split, ticker block, and earnings transfer", async () => {
  const firebaseCompat = require("/usr/local/lib/node_modules/@firebase/rules-unit-testing/node_modules/firebase/compat/app").default;
  require("/usr/local/lib/node_modules/@firebase/rules-unit-testing/node_modules/firebase/compat/firestore");
  const increment = (n) => firebaseCompat.firestore.FieldValue.increment(n);

  const superAdmin = dbFor(testEnv.authenticatedContext("admin_1", { email: ADMIN_EMAIL, email_verified: true }));
  const alice = dbFor(testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }));
  const bob = dbFor(testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }));
  const charlie = dbFor(testEnv.authenticatedContext("charlie_789", { email: "charlie@example.com", email_verified: true }));

  await assertSucceeds(superAdmin.collection("wallets").doc(ALICE_UID).set({
    userId: ALICE_UID, points: 500, balanceUsd: 5.0, totalEarnedUsd: 5.0, updatedAt: pastTimestamp(),
  }));
  await assertSucceeds(superAdmin.collection("wallets").doc(BOB_UID).set({
    userId: BOB_UID, points: 600, balanceUsd: 6.0, totalEarnedUsd: 6.0, updatedAt: pastTimestamp(),
  }));

  // Admin creates an encrypted VYORA TV channel owned by Alice
  const tvRef = superAdmin.collection("vyora_channels").doc("tv_alice_enc");
  await assertSucceeds(tvRef.set({
    name: "VYORA TV Alice Cinema",
    description: "Encrypted cinema channel",
    category: "foreign_movies",
    ownerUserId: ALICE_UID,
    ownerUsername: "alice",
    ownerDisplayName: "Alice",
    logoUrl: "https://cdn.example.com/logo.png",
    logoPosition: "top_end",
    logoSize: "medium",
    isQuranRadio: false,
    isFree: false,
    streamUrl: "",
    externalStreamEnabled: true,
    externalStreamType: "foreign_movies",
    externalStreamLabel: "Cinema VIP",
    broadcastMode: "auto_cinema",
    currentMovieId: "",
    isPlayingScheduledMovie: false,
    isLive: false,
    activeLiveStreamId: "",
    viewerCount: 0,
    operatingHours: "24/7",
    isActive: true,
    isVisible: true,
    isEncrypted: true,
    subscriptionPricePoints: 100,
    subscriptionDurationDays: 30,
    totalSubscribersCount: 0,
    totalSubscriptionRevenuePoints: 0,
    adRevenueSharePercent: 70,
    totalAdImpressions: 0,
    totalAdClicks: 0,
    totalAdRevenuePoints: 0,
    availableEarningsPoints: 0,
    withdrawnEarningsPoints: 0,
    newsTickerEnabled: true,
    newsTickerSpeed: "medium",
    tickerBlockedByAdmin: false,
    canManageNewsTicker: true,
    canUseEncryption: true,
    canRunAds: true,
    canUploadMovies: true,
    isSuspendedByAdmin: false,
    suspensionReason: "",
    pinnedNotificationText: "",
    pinnedNotificationAtMs: 0,
    pricePointsPaid: 1000,
    giftsCount: 0,
    giftsPointsTotal: 0,
    createdAt: pastTimestamp(),
    updatedAt: pastTimestamp(),
  }));

  // Owner (Alice) saves protected stream URL inside /protected/stream_config
  await assertSucceeds(alice.collection("vyora_channels").doc("tv_alice_enc").collection("protected").doc("stream_config").set({
    channelId: "tv_alice_enc",
    streamUrl: "https://vip.cdn.example.com/alice/secret.m3u8",
    backupStreamUrl: "",
    updatedBy: ALICE_UID,
    updatedAt: pastTimestamp(),
  }));

  // Bob (non-owner, non-subscriber) cannot read /protected/stream_config or /movies
  await assertFails(bob.collection("vyora_channels").doc("tv_alice_enc").collection("protected").doc("stream_config").get());

  // Short video (> 20 minutes / 1200s) must fail; <= 1200s succeeds for owner
  const nowMs = Date.now();
  await assertFails(alice.collection("vyora_channels").doc("tv_alice_enc").collection("movies").doc("short_too_long").set({
    channelId: "tv_alice_enc",
    ownerUserId: ALICE_UID,
    title: "Long Short Clip",
    sourceType: "short_video",
    mediaUrl: "https://cdn.example.com/short_bad.mp4",
    durationSec: 1205,
    scheduledStartAtMs: nowMs,
    scheduledEndAtMs: nowMs + 1205000,
    status: "scheduled",
    createdAt: pastTimestamp(),
    updatedAt: pastTimestamp(),
  }));
  await assertSucceeds(alice.collection("vyora_channels").doc("tv_alice_enc").collection("movies").doc("mov_1").set({
    channelId: "tv_alice_enc",
    ownerUserId: ALICE_UID,
    title: "Big Buck Bunny",
    sourceType: "external_licensed",
    mediaUrl: "https://archive.org/download/BigBuckBunny/bbb.mp4",
    posterUrl: "https://archive.org/download/BigBuckBunny/bbb.jpg",
    licenseAttribution: "Blender Foundation CC-BY",
    durationSec: 600,
    scheduledStartAtMs: nowMs,
    scheduledEndAtMs: nowMs + 600000,
    status: "scheduled",
    createdAt: pastTimestamp(),
    updatedAt: pastTimestamp(),
  }));

  // Bob still cannot read movies until subscribed
  await assertFails(bob.collection("vyora_channels").doc("tv_alice_enc").collection("movies").doc("mov_1").get());

  // Bob subscribes atomically (100 pts: 80 owner, 20 platform)
  const subBatch = bob.batch();
  const subLedgerId = "sub_bob_1";
  subBatch.update(bob.collection("wallets").doc(BOB_UID), {
    points: 500, balanceUsd: 5.0, updatedAt: pastTimestamp(),
  });
  subBatch.set(bob.collection("wallets").doc(BOB_UID).collection("transactions").doc("tx_sub_bob"), {
    userId: BOB_UID, type: "channel_subscription", pointsDelta: -100, amountDelta: -1.0,
    channelId: "tv_alice_enc", description: "Subscription", status: "completed", createdAt: pastTimestamp(),
  });
  subBatch.set(bob.collection("vyora_channels").doc("tv_alice_enc").collection("subscriptions").doc(BOB_UID), {
    channelId: "tv_alice_enc", userId: BOB_UID, username: "bob", pricePointsPaid: 100,
    ownerPointsEarned: 80, appPointsEarned: 20,
    startedAtMs: nowMs, expiresAtMs: nowMs + 30 * 86400000, isActive: true, updatedAt: pastTimestamp(),
  });
  subBatch.set(bob.collection("vyora_channels").doc("tv_alice_enc").collection("ledger").doc(subLedgerId), {
    channelId: "tv_alice_enc", ownerUserId: ALICE_UID, type: "subscription_income",
    referenceId: BOB_UID, grossPoints: 100, ownerSharePercent: 80, ownerPoints: 80, platformPoints: 20,
    description: "Channel subscription", createdAt: pastTimestamp(),
  });
  subBatch.set(bob.collection("app_revenue").doc(subLedgerId), {
    giftId: subLedgerId, channelId: "tv_alice_enc", senderId: BOB_UID, hostId: ALICE_UID,
    grossPoints: 100, hostPoints: 80, appPointsEarned: 20, appSharePercent: 20, amountUsd: 0.2,
    sourceType: "channel_subscription", createdAt: pastTimestamp(),
  });
  subBatch.update(bob.collection("vyora_channels").doc("tv_alice_enc"), {
    totalSubscribersCount: 1,
    totalSubscriptionRevenuePoints: 100,
    availableEarningsPoints: 80,
    updatedAt: pastTimestamp(),
  });
  await assertSucceeds(subBatch.commit());

  // Now subscribed Bob can read /protected/stream_config and /movies, while Charlie still cannot
  await assertSucceeds(bob.collection("vyora_channels").doc("tv_alice_enc").collection("protected").doc("stream_config").get());
  await assertSucceeds(bob.collection("vyora_channels").doc("tv_alice_enc").collection("movies").doc("mov_1").get());
  await assertFails(charlie.collection("vyora_channels").doc("tv_alice_enc").collection("protected").doc("stream_config").get());

  // Alice creates a channel ad; Bob cannot modify or delete Alice's ad, and only increments impression
  await assertSucceeds(alice.collection("vyora_channels").doc("tv_alice_enc").collection("ads").doc("ad_ch_1").set({
    channelId: "tv_alice_enc", ownerUserId: ALICE_UID, title: "Channel Sponsor", bodyText: "Offer inside Alice TV",
    mediaType: "text", mediaUrl: "", placement: "banner", ctaUrl: "https://example.com/offer",
    startAtMs: nowMs, endAtMs: nowMs + 86400000, displayDurationSec: 10, maxRepeats: 3,
    repeatIntervalSec: 120, isActive: true, impressionsCount: 0, clicksCount: 0, earnedPoints: 0, ownerSharePercent: 70,
    createdAt: pastTimestamp(), updatedAt: pastTimestamp(),
  }));
  await assertFails(bob.collection("vyora_channels").doc("tv_alice_enc").collection("ads").doc("ad_ch_1").delete());

  // Bob records 1 ad impression (1 pt gross -> 1 pt owner)
  const adImpBatch = bob.batch();
  adImpBatch.update(bob.collection("vyora_channels").doc("tv_alice_enc").collection("ads").doc("ad_ch_1"), {
    impressionsCount: 1, earnedPoints: 1, updatedAt: pastTimestamp(),
  });
  adImpBatch.update(bob.collection("vyora_channels").doc("tv_alice_enc"), {
    totalAdImpressions: 1, totalAdRevenuePoints: 1, availableEarningsPoints: 81, updatedAt: pastTimestamp(),
  });
  adImpBatch.set(bob.collection("vyora_channels").doc("tv_alice_enc").collection("ledger").doc("ad_imp_1"), {
    channelId: "tv_alice_enc", ownerUserId: ALICE_UID, type: "ad_revenue",
    referenceId: "ad_ch_1", grossPoints: 1, ownerSharePercent: 70, ownerPoints: 1, platformPoints: 0,
    description: "Ad impression", createdAt: pastTimestamp(),
  });
  await assertSucceeds(adImpBatch.commit());

  // Alice can add channel news; Admin can block ticker and Alice is then blocked from writing news
  await assertSucceeds(alice.collection("vyora_tv_news").doc("news_alice_1").set({
    channelId: "tv_alice_enc", authorId: ALICE_UID, text: "Breaking movie premiere tonight!",
    isActive: true, startAtMs: 0, endAtMs: 0, priority: 1,
    createdAt: pastTimestamp(), updatedAt: pastTimestamp(),
  }));
  await assertFails(alice.collection("vyora_tv_news").doc("news_global_hack").set({
    channelId: "global", authorId: ALICE_UID, text: "Fake Global News",
    isActive: true, startAtMs: 0, endAtMs: 0, priority: 1,
    createdAt: pastTimestamp(), updatedAt: pastTimestamp(),
  }));
  await assertSucceeds(superAdmin.collection("vyora_channels").doc("tv_alice_enc").update({
    tickerBlockedByAdmin: true, updatedAt: pastTimestamp(),
  }));
  await assertFails(alice.collection("vyora_tv_news").doc("news_alice_2").set({
    channelId: "tv_alice_enc", authorId: ALICE_UID, text: "Bypassed block",
    isActive: true, startAtMs: 0, endAtMs: 0, priority: 1,
    createdAt: pastTimestamp(), updatedAt: pastTimestamp(),
  }));

  // Alice transfers 81 availableEarningsPoints atomically to her wallet
  const txPayoutId = "payout_tx_1";
  const payoutBatch = alice.batch();
  payoutBatch.update(alice.collection("vyora_channels").doc("tv_alice_enc"), {
    availableEarningsPoints: 0, withdrawnEarningsPoints: 81, updatedAt: pastTimestamp(),
  });
  payoutBatch.set(alice.collection("vyora_channels").doc("tv_alice_enc").collection("ledger").doc(txPayoutId), {
    channelId: "tv_alice_enc", ownerUserId: ALICE_UID, type: "payout_withdrawal",
    referenceId: "wallet", grossPoints: 81, ownerSharePercent: 100, ownerPoints: 81, platformPoints: 0,
    description: "Transfer to wallet", createdAt: pastTimestamp(),
  });
  payoutBatch.update(alice.collection("wallets").doc(ALICE_UID), {
    points: increment(81), balanceUsd: increment(0.81), totalEarnedUsd: increment(0.81),
    lastChannelPayoutChannelId: "tv_alice_enc", lastChannelPayoutTxId: txPayoutId, updatedAt: pastTimestamp(),
  });
  payoutBatch.set(alice.collection("wallets").doc(ALICE_UID).collection("transactions").doc(txPayoutId), {
    userId: ALICE_UID, type: "channel_earnings_transfer", pointsDelta: 81, amountDelta: 0.81,
    channelId: "tv_alice_enc", giftId: txPayoutId, description: "Channel earnings transfer", status: "completed",
    createdAt: pastTimestamp(),
  });
  await assertSucceeds(payoutBatch.commit());

  // Multi-live link & TV program scheduling for owner; owner cannot set adminConflictOverride=true
  await assertSucceeds(alice.collection("vyora_channels").doc("tv_alice_enc").collection("movies").doc("live_link_1").set({
    channelId: "tv_alice_enc", ownerUserId: ALICE_UID, title: "Sports Live Match",
    sourceType: "live_stream_link", mediaKind: "live", mediaUrl: "https://live.example.com/match1.m3u8",
    durationSec: 5400, scheduledStartAtMs: nowMs + 7200000, scheduledEndAtMs: nowMs + 12600000,
    status: "scheduled", adminConflictOverride: false, createdAt: pastTimestamp(), updatedAt: pastTimestamp(),
  }));
  await assertSucceeds(alice.collection("vyora_channels").doc("tv_alice_enc").collection("movies").doc("prog_1").set({
    channelId: "tv_alice_enc", ownerUserId: ALICE_UID, title: "Evening News Bulletin",
    sourceType: "program", mediaKind: "program", mediaUrl: "",
    durationSec: 1800, scheduledStartAtMs: nowMs + 12600000, scheduledEndAtMs: nowMs + 14400000,
    status: "scheduled", adminConflictOverride: false, createdAt: pastTimestamp(), updatedAt: pastTimestamp(),
  }));
  await assertFails(alice.collection("vyora_channels").doc("tv_alice_enc").collection("movies").doc("prog_override").set({
    channelId: "tv_alice_enc", ownerUserId: ALICE_UID, title: "Bypass Override",
    sourceType: "program", mediaKind: "program", mediaUrl: "",
    durationSec: 1800, scheduledStartAtMs: nowMs + 12600000, scheduledEndAtMs: nowMs + 14400000,
    status: "scheduled", adminConflictOverride: true, createdAt: pastTimestamp(), updatedAt: pastTimestamp(),
  }));

  // Admin disables canUploadMovies for Alice -> cloud_uploaded fails for Alice while external_licensed still works
  await assertSucceeds(superAdmin.collection("vyora_channels").doc("tv_alice_enc").update({
    canUploadMovies: false, updatedAt: pastTimestamp(),
  }));
  await assertFails(alice.collection("vyora_channels").doc("tv_alice_enc").collection("movies").doc("cloud_blocked").set({
    channelId: "tv_alice_enc", ownerUserId: ALICE_UID, title: "Owner Cloud Upload",
    sourceType: "cloud_uploaded", mediaKind: "movie", mediaUrl: "https://cdn.example.com/owner_mov.mp4",
    durationSec: 3600, scheduledStartAtMs: nowMs + 20000000, scheduledEndAtMs: nowMs + 23600000,
    status: "scheduled", createdAt: pastTimestamp(), updatedAt: pastTimestamp(),
  }));
  await assertSucceeds(alice.collection("vyora_channels").doc("tv_alice_enc").collection("movies").doc("lib_allowed").set({
    channelId: "tv_alice_enc", ownerUserId: ALICE_UID, title: "Sintel",
    sourceType: "external_licensed", mediaKind: "movie", mediaUrl: "https://archive.org/download/Sintel/sintel-2048-stereo_512kb.mp4",
    durationSec: 888, scheduledStartAtMs: nowMs + 20000000, scheduledEndAtMs: nowMs + 20888000,
    status: "scheduled", createdAt: pastTimestamp(), updatedAt: pastTimestamp(),
  }));

  // Owner can configure VYORA TV bumper duration (3..60s) and daily/weekly programs list, while invalid range fails
  await assertSucceeds(alice.collection("vyora_channels").doc("tv_alice_enc").update({
    bumperDurationSec: 15,
    programs: [
      {
        id: "prog_1",
        title: "برنامج أفلام الرعب",
        description: "سهرة سينمائية",
        posterUrl: "https://cdn.example.com/posters/horror.jpg",
        startTimeLabel: "20:00",
        endTimeLabel: "21:30",
        scheduleDays: "يومياً",
        recurringDays: [1, 2, 3, 4, 5, 6, 7],
        durationMinutes: 90,
        sortOrder: 0,
        isAutoEnabled: true,
      },
    ],
    updatedAt: pastTimestamp(),
  }));
  await assertFails(alice.collection("vyora_channels").doc("tv_alice_enc").update({
    bumperDurationSec: 120,
    updatedAt: pastTimestamp(),
  }));
  await assertFails(bob.collection("vyora_channels").doc("tv_alice_enc").update({
    bumperDurationSec: 10,
    updatedAt: pastTimestamp(),
  }));
});

test("Profile followers visibility, comment emoji reactions (like/heart/angry/support), and comment report moderation", async () => {
  const alice = dbFor(testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }));
  const bob = dbFor(testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }));
  const charlie = dbFor(testEnv.authenticatedContext("charlie_789", { email: "charlie@example.com", email_verified: true }));
  const superAdmin = dbFor(testEnv.authenticatedContext("admin_1", { email: ADMIN_EMAIL, email_verified: true }));

  // Setup public Alice profile and private Bob profile
  await assertSucceeds(
    alice.collection("profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      username: "alice",
      displayName: "Alice",
      bio: "",
      avatarUrl: "",
      isPrivate: false,
      isBanned: false,
      followersCount: 0,
      followingCount: 0,
      likesCount: 0,
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    bob.collection("profiles").doc(BOB_UID).set({
      userId: BOB_UID,
      username: "bob",
      displayName: "Bob",
      bio: "",
      avatarUrl: "",
      isPrivate: true,
      isBanned: false,
      followersCount: 0,
      followingCount: 0,
      likesCount: 0,
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Alice follows Charlie/Bob style edge on Alice's public followers & Bob's private followers
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("followers").doc("charlie_789").set({
      userId: "charlie_789",
      username: "charlie",
      avatarUrl: "",
      createdAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    bob.collection("users").doc(BOB_UID).collection("followers").doc("charlie_789").set({
      userId: "charlie_789",
      username: "charlie",
      avatarUrl: "",
      createdAt: pastTimestamp(),
    })
  );

  // Followers list is strictly owner-only even when profile is public; other users (and even admins reading followers subcollection) cannot read followers list
  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("followers").get());
  await assertFails(charlie.collection("users").doc(ALICE_UID).collection("followers").get());
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("followers").get());
  await assertFails(charlie.collection("users").doc(BOB_UID).collection("followers").get());
  await assertSucceeds(bob.collection("users").doc(BOB_UID).collection("followers").get());

  // Video & comment setup
  await assertSucceeds(
    alice.collection("videos").doc("vid_react_1").set({
      userId: ALICE_UID,
      creatorUsername: "alice",
      videoUrl: "https://cdn.vyora.example/v.mp4",
      durationSec: 15,
      viewsCount: 0,
      likesCount: 0,
      commentsCount: 0,
      sharesCount: 0,
      bookmarksCount: 0,
      status: "active",
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    bob.collection("videos").doc("vid_react_1").collection("comments").doc("c_react_1").set({
      videoId: "vid_react_1",
      userId: BOB_UID,
      username: "bob",
      avatarUrl: "",
      text: "Check out this comment!",
      likeCount: 0,
      heartCount: 0,
      angryCount: 0,
      supportCount: 0,
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    bob.collection("videos").doc("vid_react_1").update({
      commentsCount: 1,
      updatedAt: pastTimestamp(),
    })
  );

  // Charlie reacts with 'support' then switches to 'heart' atomically
  await assertSucceeds(
    charlie.collection("videos").doc("vid_react_1").collection("comments").doc("c_react_1")
      .collection("reactions").doc("charlie_789").set({
        userId: "charlie_789",
        videoId: "vid_react_1",
        commentId: "c_react_1",
        type: "support",
        createdAt: pastTimestamp(),
        updatedAt: pastTimestamp(),
      })
  );
  await assertSucceeds(
    charlie.collection("videos").doc("vid_react_1").collection("comments").doc("c_react_1").update({
      supportCount: 1,
      updatedAt: pastTimestamp(),
    })
  );
  // Switch support -> heart
  await assertSucceeds(
    charlie.collection("videos").doc("vid_react_1").collection("comments").doc("c_react_1")
      .collection("reactions").doc("charlie_789").update({
        userId: "charlie_789",
        videoId: "vid_react_1",
        commentId: "c_react_1",
        type: "heart",
        updatedAt: pastTimestamp(),
      })
  );
  await assertSucceeds(
    charlie.collection("videos").doc("vid_react_1").collection("comments").doc("c_react_1").update({
      supportCount: 0,
      heartCount: 1,
      updatedAt: pastTimestamp(),
    })
  );

  // Reject invalid reaction type and inflated delta
  await assertFails(
    charlie.collection("videos").doc("vid_react_1").collection("comments").doc("c_react_1")
      .collection("reactions").doc("charlie_789").update({
        userId: "charlie_789",
        videoId: "vid_react_1",
        commentId: "c_react_1",
        type: "invalid_emoji",
        updatedAt: pastTimestamp(),
      })
  );
  await assertFails(
    charlie.collection("videos").doc("vid_react_1").collection("comments").doc("c_react_1").update({
      likeCount: 5,
      updatedAt: pastTimestamp(),
    })
  );
  // Cannot tamper with comment text on reaction update
  await assertFails(
    charlie.collection("videos").doc("vid_react_1").collection("comments").doc("c_react_1").update({
      text: "Hacked",
      likeCount: 1,
      updatedAt: pastTimestamp(),
    })
  );

  // Charlie flags Bob's comment -> submits report with comment metadata
  await assertSucceeds(
    charlie.collection("reports").doc("rep_comment_1").set({
      reporterId: "charlie_789",
      targetType: "comment",
      targetId: "c_react_1",
      videoId: "vid_react_1",
      targetUserId: BOB_UID,
      targetUsername: "bob",
      commentText: "Check out this comment!",
      reason: "Harassment or hate speech",
      details: "[video:vid_react_1] Abusive comment",
      status: "pending",
      reviewedBy: "",
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Charlie cannot delete Bob's comment or approve the report
  await assertFails(
    charlie.collection("videos").doc("vid_react_1").collection("comments").doc("c_react_1").delete()
  );
  await assertFails(
    charlie.collection("reports").doc("rep_comment_1").update({
      status: "approved",
      reviewedBy: "charlie_789",
      updatedAt: pastTimestamp(),
    })
  );

  // Admin/Moderator deletes reported comment, decrements commentsCount, and resolves report
  await assertSucceeds(
    superAdmin.collection("videos").doc("vid_react_1").collection("comments").doc("c_react_1").delete()
  );
  await assertSucceeds(
    superAdmin.collection("videos").doc("vid_react_1").update({
      commentsCount: 0,
      updatedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    superAdmin.collection("reports").doc("rep_comment_1").update({
      status: "approved",
      reviewedBy: "admin_1",
      updatedAt: pastTimestamp(),
    })
  );
});

test("Smart Cloud Storage Governance: 7d live replays, 48h channel movies, core asset immunity, pool reclaim, and audit logs", async () => {
  const alice = dbFor(testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }));
  const bob = dbFor(testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }));
  const superAdmin = dbFor(testEnv.authenticatedContext("admin_1", { email: ADMIN_EMAIL, email_verified: true }));

  const nowMs = Date.now();
  const sevenDaysMs = 7 * 24 * 60 * 60 * 1000;
  const twoDaysMs = 2 * 24 * 60 * 60 * 1000;

  // 1. Live replay video with explicit 7-day replayExpiresAtMs + regular permanent video
  await assertSucceeds(
    alice.collection("videos").doc("vid_live_7d").set({
      userId: ALICE_UID,
      creatorUsername: "alice",
      videoUrl: "https://cdn.vyora.example/live_7d.mp4",
      thumbnailUrl: "https://cdn.vyora.example/live_7d.jpg",
      caption: "Live stream replay #live",
      durationSec: 45,
      viewsCount: 0,
      likesCount: 0,
      commentsCount: 0,
      sharesCount: 0,
      bookmarksCount: 0,
      status: "active",
      isLiveReplay: true,
      replayExpiresAtMs: nowMs + sevenDaysMs,
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  await assertSucceeds(
    alice.collection("videos").doc("vid_perm_1").set({
      userId: ALICE_UID,
      creatorUsername: "alice",
      videoUrl: "https://cdn.vyora.example/perm_video.mp4",
      durationSec: 20,
      viewsCount: 0,
      likesCount: 0,
      commentsCount: 0,
      sharesCount: 0,
      bookmarksCount: 0,
      status: "active",
      isLiveReplay: false,
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // 2. CloudMediaAsset tracking for protected published video vs temp channel video
  await assertSucceeds(
    alice.collection("cloud_media_assets").doc("ast_perm_1").set({
      ownerUserId: ALICE_UID,
      classification: "published_content",
      status: "active",
      mediaUrl: "https://cdn.vyora.example/perm_video.mp4",
      objectKey: "videos/perm_video.mp4",
      provider: "worker_s3",
      poolId: "pool_smart_1",
      contentHash: "hash_perm_1",
      originalBytes: 12000000,
      compressedBytes: 4000000,
      savedBytes: 8000000,
      deduplicatedHits: 0,
      linkedEntityType: "video",
      linkedEntityId: "vid_perm_1",
      isProtectedFlag: true,
      createdAtMs: nowMs,
      updatedAtMs: nowMs,
    })
  );

  await assertSucceeds(
    alice.collection("cloud_media_assets").doc("ast_core_logo").set({
      ownerUserId: ALICE_UID,
      classification: "permanent_core",
      status: "active",
      mediaUrl: "https://cdn.vyora.example/logo.png",
      objectKey: "logos/logo.png",
      provider: "worker_s3",
      poolId: "pool_smart_1",
      contentHash: "hash_logo_1",
      originalBytes: 300000,
      compressedBytes: 120000,
      savedBytes: 180000,
      linkedEntityType: "channel_logo",
      linkedEntityId: "ch_smart_1",
      isProtectedFlag: true,
      createdAtMs: nowMs,
      updatedAtMs: nowMs,
    })
  );

  // IMMUNITY CHECK: Even owner or admin CANNOT mark published video asset as deleted while videos/vid_perm_1 exists,
  // and CANNOT delete or trash permanent_core assets!
  await assertFails(
    alice.collection("cloud_media_assets").doc("ast_perm_1").update({
      status: "deleted",
      updatedAtMs: nowMs + 1000,
    })
  );
  await assertFails(
    superAdmin.collection("cloud_media_assets").doc("ast_core_logo").update({
      status: "deleted",
      updatedAtMs: nowMs + 1000,
    })
  );
  await assertFails(
    superAdmin.collection("cloud_media_assets").doc("ast_core_logo").delete()
  );

  // Once user explicitly removes videos/vid_perm_1, marking ast_perm_1 deleted succeeds cleanly
  await assertSucceeds(alice.collection("videos").doc("vid_perm_1").delete());
  await assertSucceeds(
    alice.collection("cloud_media_assets").doc("ast_perm_1").update({
      status: "deleted",
      deletedAtMs: nowMs + 2000,
      updatedAtMs: nowMs + 2000,
    })
  );

  // Non-owner Bob cannot read or mutate Alice's cloud assets
  await assertFails(bob.collection("cloud_media_assets").doc("ast_core_logo").get());
  await assertFails(
    bob.collection("cloud_media_assets").doc("ast_core_logo").update({
      deduplicatedHits: 99,
    })
  );

  // 3. Channel movie with retainUntilMs + playback telemetry & 48h cap
  await assertSucceeds(
    superAdmin.collection("vyora_channels").doc("ch_smart_1").set({
      name: "Smart TV",
      category: "foreign_movies",
      ownerUserId: ALICE_UID,
      isLive: false,
      viewerCount: 0,
      isActive: true,
      isVisible: true,
      canUploadMovies: true,
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    alice.collection("vyora_channels").doc("ch_smart_1").collection("movies").doc("mov_smart_1").set({
      channelId: "ch_smart_1",
      ownerUserId: ALICE_UID,
      title: "Short Broadcast Clip",
      sourceType: "short_video",
      mediaUrl: "https://cdn.vyora.example/ch_clip.mp4",
      durationSec: 600,
      scheduledStartAtMs: nowMs + 60000,
      scheduledEndAtMs: nowMs + 660000,
      status: "scheduled",
      assetId: "ast_ch_1",
      retainUntilMs: nowMs + twoDaysMs,
      playbackVerifiedSuccess: false,
      playbackCompletedAtMs: 0,
      playbackRetryCount: 0,
      lastPlaybackError: "",
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // 4. Storage pool increment & reclaim decrement + full -> active recovery
  await assertSucceeds(
    superAdmin.collection("storage_pools").doc("pool_smart_1").set({
      label: "Smart Pool 1",
      provider: "worker_s3",
      endpointUrl: "https://worker.vyora.example",
      usedBytes: 9000000000,
      capacityBytes: 10000000000,
      filesCount: 25,
      status: "full",
      priority: 1,
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    alice.collection("storage_pools").doc("pool_smart_1").update({
      usedBytes: 8500000000,
      filesCount: 24,
      status: "active",
      updatedAt: pastTimestamp(),
    })
  );

  // 5. Storage cleanup audit log create (owner-only read, immutable after create)
  await assertSucceeds(
    alice.collection("storage_cleanup_logs").doc("cln_smart_1").set({
      triggeredBy: "workmanager_24h",
      triggeredByUid: ALICE_UID,
      startedAtMs: nowMs,
      completedAtMs: nowMs + 1200,
      scannedCount: 10,
      deletedCount: 3,
      freedBytes: 5000000,
      failedCount: 0,
      skippedProtectedCount: 7,
      trashPurgedCount: 1,
      channelTempPurgedCount: 1,
      liveExpiredPurgedCount: 1,
      tempOrphansPurgedCount: 0,
      localCacheFreedBytes: 240000,
      errorSamples: [],
      createdAt: pastTimestamp(),
    })
  );
  await assertFails(bob.collection("storage_cleanup_logs").doc("cln_smart_1").get());
  await assertFails(
    alice.collection("storage_cleanup_logs").doc("cln_smart_1").update({ deletedCount: 99 })
  );
  await assertFails(alice.collection("storage_cleanup_logs").doc("cln_smart_1").delete());

  // 6. VYORA backup pool & immutable storage_operation_logs
  await assertSucceeds(
    superAdmin.collection("storage_pools").doc("pool_vyora_backup").set({
      label: "VYORA Cloud Backup",
      provider: "vyora_backup",
      endpointUrl: "https://vyora-b2.workers.dev/v1/backup-storage",
      usedBytes: 0,
      capacityBytes: 10000000000,
      filesCount: 0,
      status: "active",
      priority: 2,
      alertThresholdPercent: 85,
      lastHealthStatus: "healthy",
      lastHealthError: "",
      lastHealthCheckAtMs: nowMs,
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    alice.collection("storage_operation_logs").doc("oplog_1").set({
      actorUid: ALICE_UID,
      eventType: "failover_switch",
      severity: "warning",
      poolId: "pool_smart_1",
      provider: "worker_s3",
      targetPoolId: "pool_vyora_backup",
      targetProvider: "vyora_backup",
      category: "video",
      visibility: "public",
      fileSizeBytes: 5000000,
      httpCode: 429,
      message: "Switched upload to backup pool after threshold/full",
      createdAtMs: nowMs,
      createdAt: pastTimestamp(),
    })
  );
  await assertFails(bob.collection("storage_operation_logs").doc("oplog_1").get());
  await assertSucceeds(superAdmin.collection("storage_operation_logs").doc("oplog_1").get());
  await assertFails(
    alice.collection("storage_operation_logs").doc("oplog_1").update({ message: "tampered" })
  );
  await assertFails(alice.collection("storage_operation_logs").doc("oplog_1").delete());
});

test("Channel-isolated live broadcast supports gifts, clean broadcaster close, and schedule sortOrder batch", async () => {
  const firebaseCompat = require("/usr/local/lib/node_modules/@firebase/rules-unit-testing/node_modules/firebase/compat/app").default;
  require("/usr/local/lib/node_modules/@firebase/rules-unit-testing/node_modules/firebase/compat/firestore");
  const increment = (n) => firebaseCompat.firestore.FieldValue.increment(n);

  const superAdmin = dbFor(testEnv.authenticatedContext("admin_1", { email: ADMIN_EMAIL, email_verified: true }));
  const alice = dbFor(testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }));
  const bob = dbFor(testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }));
  const nowMs = Date.now();

  await assertSucceeds(
    alice.collection("wallets").doc(ALICE_UID).set({
      userId: ALICE_UID,
      points: 0,
      balanceUsd: 0.0,
      totalEarnedUsd: 0.0,
      updatedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    bob.collection("wallets").doc(BOB_UID).set({
      userId: BOB_UID,
      points: 300,
      balanceUsd: 3.0,
      totalEarnedUsd: 3.0,
      updatedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    superAdmin.collection("vyora_channels").doc("ch_tv_live_1").set({
      name: "VYORA Prime",
      category: "entertainment",
      ownerUserId: ALICE_UID,
      isLive: false,
      broadcastMode: "auto_cinema",
      viewerCount: 0,
      bumperDurationSec: 10,
      programs: [],
      isActive: true,
      isVisible: true,
      canUploadMovies: true,
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // 1. Owner starts an isolated channel live broadcast
  const streamRef = alice.collection("live_streams").doc("stream_ch_only_1");
  await assertSucceeds(
    streamRef.set({
      hostId: ALICE_UID,
      hostUsername: "alice",
      hostAvatarUrl: "",
      channelName: "vyora_ch_only_1",
      title: "VYORA Prime Live",
      isActive: true,
      viewerCount: 1,
      likesCount: 0,
      giftsCount: 0,
      giftsPointsTotal: 0,
      kickedUserIds: [],
      coHostIds: [],
      coHostNames: {},
      coHostAvatars: {},
      speakerRequestIds: [],
      speakerRequestNames: {},
      channelId: "ch_tv_live_1",
      isChannelLive: true,
      startedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    alice.collection("vyora_channels").doc("ch_tv_live_1").update({
      isLive: true,
      activeLiveStreamId: "stream_ch_only_1",
      broadcastMode: "live_override",
      updatedAt: pastTimestamp(),
    })
  );

  // 2. Viewer sends paid gift inside isolated channel live stream
  const giftId = "ch_live_gift_1";
  const bobStreamRef = bob.collection("live_streams").doc("stream_ch_only_1");
  const giftBatch = bob.batch();
  giftBatch.set(bobStreamRef.collection("gifts").doc(giftId), {
    streamId: "stream_ch_only_1",
    giftId: "rocket",
    giftName: "Rocket",
    giftEmoji: "🚀",
    pointsCost: 100,
    amountUsd: 1.0,
    grossAmountUsd: 1.0,
    hostSharePercent: 75,
    hostPointsEarned: 75,
    hostAmountUsd: 0.75,
    appSharePercent: 25,
    appPointsEarned: 25,
    appAmountUsd: 0.25,
    senderId: BOB_UID,
    senderUsername: "bob",
    hostId: ALICE_UID,
    createdAt: pastTimestamp(),
  });
  giftBatch.update(bob.collection("wallets").doc(BOB_UID), {
    points: 200,
    balanceUsd: 2.0,
    updatedAt: pastTimestamp(),
  });
  giftBatch.update(bob.collection("wallets").doc(ALICE_UID), {
    points: increment(75),
    balanceUsd: increment(0.75),
    totalEarnedUsd: increment(0.75),
    lastGiftStreamId: "stream_ch_only_1",
    lastGiftId: giftId,
    updatedAt: pastTimestamp(),
  });
  giftBatch.set(bob.collection("app_revenue").doc(giftId), {
    giftId,
    streamId: "stream_ch_only_1",
    senderId: BOB_UID,
    hostId: ALICE_UID,
    grossPoints: 100,
    hostPoints: 75,
    appPointsEarned: 25,
    appSharePercent: 25,
    amountUsd: 0.25,
    createdAt: pastTimestamp(),
  });
  giftBatch.update(bobStreamRef, {
    giftsCount: 1,
    giftsPointsTotal: 100,
  });
  await assertSucceeds(giftBatch.commit());

  // 3. Broadcaster closes channel live stream cleanly and returns channel to auto_cinema
  await assertSucceeds(
    streamRef.update({
      isActive: false,
      endedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    alice.collection("vyora_channels").doc("ch_tv_live_1").update({
      isLive: false,
      activeLiveStreamId: "",
      broadcastMode: "auto_cinema",
      updatedAt: pastTimestamp(),
    })
  );

  // 4. Unified schedule batch with sortOrder + synced programs & bumperDurationSec
  await assertSucceeds(
    alice.collection("vyora_channels").doc("ch_tv_live_1").collection("movies").doc("mov_ord_1").set({
      channelId: "ch_tv_live_1",
      ownerUserId: ALICE_UID,
      title: "Classic Opening Film",
      description: "Rolling TV item",
      posterUrl: "https://archive.org/services/img/BigBuckBunny_124",
      mediaUrl: "https://archive.org/download/BigBuckBunny_124/Content/big_buck_bunny_720p_surround.mp4",
      backupMediaUrl: "",
      mediaKind: "movie",
      sourceType: "external_licensed",
      licenseAttribution: "CC-BY",
      durationSec: 600,
      scheduledStartAtMs: nowMs,
      scheduledEndAtMs: nowMs + 600000,
      status: "scheduled",
      adminConflictOverride: false,
      sortOrder: 1,
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  const schedBatch = alice.batch();
  schedBatch.update(alice.collection("vyora_channels").doc("ch_tv_live_1").collection("movies").doc("mov_ord_1"), {
    title: "Classic Opening Film HD",
    description: "Reordered first",
    posterUrl: "https://archive.org/services/img/BigBuckBunny_124",
    mediaUrl: "https://archive.org/download/BigBuckBunny_124/Content/big_buck_bunny_720p_surround.mp4",
    durationSec: 600,
    scheduledStartAtMs: nowMs + 1000,
    scheduledEndAtMs: nowMs + 601000,
    status: "scheduled",
    sortOrder: 2,
    updatedAt: pastTimestamp(),
  });
  schedBatch.update(alice.collection("vyora_channels").doc("ch_tv_live_1"), {
    programs: [
      {
        id: "mov_ord_1",
        title: "Classic Opening Film HD",
        scheduleDays: "يومياً",
        startTime: "12:00",
        endTime: "12:10",
        description: "Reordered first",
        posterUrl: "https://archive.org/services/img/BigBuckBunny_124",
        startAtMs: nowMs + 1000,
        endAtMs: nowMs + 601000,
        durationMinutes: 10,
        recurringDays: ["daily"],
        sortOrder: 0,
        isAutoEnabled: true,
      },
    ],
    bumperDurationSec: 12,
    upcomingStartAtLabel: "12:00",
    upcomingBroadcastNote: "Classic Opening Film HD",
    updatedAt: pastTimestamp(),
  });
  await assertSucceeds(schedBatch.commit());
});

test("Permanent Cascade Deletion: video subcollections, chat messages, and cloud_media_assets cleanup", async () => {
  const alice = dbFor(testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }));
  const charlie = dbFor(testEnv.authenticatedContext("charlie_789", { email: "charlie@example.com", email_verified: true }));
  const superAdmin = dbFor(testEnv.authenticatedContext("admin_1", { email: ADMIN_EMAIL, email_verified: true }));
  const nowMs = Date.now();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("vyora_admins").doc("admin_1").set({
      uid: "admin_1",
      email: ADMIN_EMAIL,
      role: "super_admin",
      permissions: ["users", "videos", "reports", "settings"],
      isActive: true,
    });
    await db.collection("videos").doc("vid_cascade_1").set({
      id: "vid_cascade_1",
      userId: ALICE_UID,
      creatorUsername: "alice",
      videoUrl: "https://res.cloudinary.com/demo/video/upload/v1/vyora/videos/alice/v1.mp4",
      thumbnailUrl: "https://res.cloudinary.com/demo/image/upload/v1/vyora/thumbnails/alice/t1.jpg",
      caption: "Cascade test",
      durationSec: 12,
      status: "active",
      likesCount: 1,
      commentsCount: 1,
      sharesCount: 0,
      viewsCount: 1,
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    });
    await db.collection("videos").doc("vid_cascade_1").collection("likes").doc(BOB_UID).set({
      userId: BOB_UID,
      videoId: "vid_cascade_1",
      createdAt: pastTimestamp(),
    });
    await db.collection("videos").doc("vid_cascade_1").collection("comments").doc("c_cascade_1").set({
      id: "c_cascade_1",
      videoId: "vid_cascade_1",
      userId: BOB_UID,
      username: "bob",
      text: "Nice",
      likeCount: 1,
      heartCount: 0,
      angryCount: 0,
      supportCount: 0,
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    });
    await db.collection("videos").doc("vid_cascade_1").collection("comments").doc("c_cascade_1").collection("reactions").doc(BOB_UID).set({
      userId: BOB_UID,
      videoId: "vid_cascade_1",
      commentId: "c_cascade_1",
      type: "like",
      createdAt: pastTimestamp(),
    });
    await db.collection("cloud_media_assets").doc("ast_cascade_1").set({
      id: "ast_cascade_1",
      ownerUserId: ALICE_UID,
      classification: "published_content",
      status: "active",
      mediaUrl: "https://res.cloudinary.com/demo/video/upload/v1/vyora/videos/alice/v1.mp4",
      objectKey: "vyora/videos/alice/v1",
      provider: "cloudinary",
      linkedEntityType: "video",
      linkedEntityId: "vid_cascade_1",
      isProtectedFlag: true,
      createdAtMs: nowMs,
      updatedAtMs: nowMs,
    });
    await db.collection("conversations").doc(`${ALICE_UID}_${BOB_UID}`).set({
      participantIds: [ALICE_UID, BOB_UID],
      lastSenderId: ALICE_UID,
      lastMessage: "Photo",
      lastMessageType: "image",
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    });
    await db.collection("conversations").doc(`${ALICE_UID}_${BOB_UID}`).collection("messages").doc("msg_del_1").set({
      senderId: ALICE_UID,
      participantIds: [ALICE_UID, BOB_UID],
      type: "image",
      text: "",
      mediaUrl: "https://res.cloudinary.com/demo/image/upload/v1/vyora/chat_media/alice/img1.jpg",
      audioDurationMs: 0,
      readBy: [ALICE_UID],
      createdAt: pastTimestamp(),
    });
  });

  // Non-owner Charlie cannot delete Alice's video subcollections, chat messages, or cloud assets
  await assertFails(charlie.collection("videos").doc("vid_cascade_1").collection("likes").doc(BOB_UID).delete());
  await assertFails(charlie.collection("conversations").doc(`${ALICE_UID}_${BOB_UID}`).collection("messages").doc("msg_del_1").delete());
  await assertFails(charlie.collection("cloud_media_assets").doc("ast_cascade_1").delete());

  // While video still exists, even Alice cannot delete its linked cloud_media_assets doc
  await assertFails(alice.collection("cloud_media_assets").doc("ast_cascade_1").delete());

  // Alice cascade-deletes reactions, comment, like, then video, then permanently deletes cloud_media_assets doc
  await assertSucceeds(
    alice.collection("videos").doc("vid_cascade_1").collection("comments").doc("c_cascade_1").collection("reactions").doc(BOB_UID).delete()
  );
  await assertSucceeds(alice.collection("videos").doc("vid_cascade_1").collection("comments").doc("c_cascade_1").delete());
  await assertSucceeds(alice.collection("videos").doc("vid_cascade_1").collection("likes").doc(BOB_UID).delete());
  await assertSucceeds(alice.collection("videos").doc("vid_cascade_1").delete());
  await assertSucceeds(alice.collection("cloud_media_assets").doc("ast_cascade_1").delete());

  // Conversation owner deletes messages + parent conversation cleanly
  await assertSucceeds(alice.collection("conversations").doc(`${ALICE_UID}_${BOB_UID}`).collection("messages").doc("msg_del_1").delete());
  await assertSucceeds(alice.collection("conversations").doc(`${ALICE_UID}_${BOB_UID}`).delete());
  await assertSucceeds(superAdmin.collection("videos").doc("nonexistent_admin_check").get());
});

test("Channel producers, isolated 7-day content studio drafts, audio call-ins, and 6M/12M channel plans", async () => {
  const superAdmin = dbFor(testEnv.authenticatedContext("admin_1", { email: ADMIN_EMAIL, email_verified: true }));
  const alice = dbFor(testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }));
  const bob = dbFor(testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }));
  const charlie = dbFor(testEnv.authenticatedContext("charlie_789", { email: "charlie@example.com", email_verified: true }));
  const nowMs = Date.now();
  const sevenDaysMs = 7 * 24 * 60 * 60 * 1000;

  // Seed admin_settings/global with 6M/12M pricing and APK prompt settings
  await assertSucceeds(
    superAdmin.collection("admin_settings").doc("global").set({
      pointValueUsd: 0.01,
      usdToEgpRate: 50,
      minWithdrawalUsd: 10,
      rewardsEnabled: true,
      maxVideoDurationSec: 180,
      watchWheelEnabled: true,
      watchWheelCycleSec: 45,
      watchWheelPointsPerCycle: 10,
      watchWheelDailyCapCycles: 20,
      hostGiftSharePercent: 75,
      verificationFeePoints: 500,
      channelPurchaseEnabled: true,
      defaultChannelPricePoints: 1000,
      channelPrice6MonthsPoints: 1000,
      channelPrice12MonthsPoints: 1800,
      apkDownloadUrl: "https://vyora.app/latest.apk",
      appUpdatePromptEnabled: true,
      appUpdateMessage: "New VYORA update ready",
      appUpdateUpdatedAtMs: nowMs,
      updatedBy: "admin_1",
      updatedAt: pastTimestamp(),
    })
  );

  // Alice purchases a 6-month (180d) channel
  await assertSucceeds(
    superAdmin.collection("wallets").doc(ALICE_UID).set({
      userId: ALICE_UID,
      points: 1200,
      balanceUsd: 12.0,
      totalEarnedUsd: 12.0,
      updatedAt: pastTimestamp(),
    })
  );
  const buyBatch = alice.batch();
  buyBatch.update(alice.collection("wallets").doc(ALICE_UID), {
    points: 200,
    balanceUsd: 2.0,
    updatedAt: pastTimestamp(),
  });
  buyBatch.set(alice.collection("vyora_channels").doc("ch_prod_6m"), {
    name: "VYORA Studio TV",
    category: "broadcaster",
    ownerUserId: ALICE_UID,
    isLive: false,
    viewerCount: 0,
    isActive: true,
    isVisible: true,
    pricePointsPaid: 1000,
    subscriptionMonths: 6,
    channelExpiresAtMs: nowMs + 180 * 86400000,
    producerUids: [],
    canUploadMovies: true,
    createdAt: pastTimestamp(),
    updatedAt: pastTimestamp(),
  });
  await assertSucceeds(buyBatch.commit());

  // Non-owner cannot appoint themselves as producer
  await assertFails(
    bob.collection("vyora_channels").doc("ch_prod_6m").collection("producers").doc(BOB_UID).set({
      userId: BOB_UID,
      channelId: "ch_prod_6m",
      roleTitle: "Unauthorized",
      specialty: "None",
      canAddPrograms: true,
      canEditSchedule: true,
      canStartLive: true,
      addedByUid: BOB_UID,
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Alice appoints Bob with canAddPrograms + canStartLive (canEditSchedule = false)
  const addProdBatch = alice.batch();
  addProdBatch.set(alice.collection("vyora_channels").doc("ch_prod_6m").collection("producers").doc(BOB_UID), {
    userId: BOB_UID,
    channelId: "ch_prod_6m",
    username: "bob",
    displayName: "Bob Producer",
    avatarUrl: "",
    roleTitle: "مقدم برامج",
    specialty: "بث ومحتوى",
    canAddPrograms: true,
    canEditSchedule: false,
    canStartLive: true,
    addedByUid: ALICE_UID,
    createdAt: pastTimestamp(),
    updatedAt: pastTimestamp(),
  });
  addProdBatch.update(alice.collection("vyora_channels").doc("ch_prod_6m"), {
    producerUids: [BOB_UID],
    updatedAt: pastTimestamp(),
  });
  await assertSucceeds(addProdBatch.commit());

  // Charlie (unprivileged) cannot create a channel live stream or schedule movie or read drafts
  await assertFails(
    charlie.collection("live_streams").doc("stream_charlie_fail").set({
      hostId: "charlie_789",
      hostUsername: "charlie",
      channelName: "ch_fail",
      title: "Unauthorized Live",
      isActive: true,
      viewerCount: 1,
      likesCount: 0,
      channelId: "ch_prod_6m",
      isChannelLive: true,
      startedAt: pastTimestamp(),
    })
  );
  await assertFails(
    charlie.collection("vyora_channels").doc("ch_prod_6m").collection("movies").doc("mov_c_fail").set({
      channelId: "ch_prod_6m",
      ownerUserId: ALICE_UID,
      title: "Bad Program",
      mediaUrl: "https://vyora.app/v.mp4",
      sourceType: "cloud_uploaded",
      durationSec: 60,
      scheduledStartAtMs: nowMs + 60000,
      scheduledEndAtMs: nowMs + 120000,
      status: "scheduled",
    })
  );

  // Bob (active producer) CAN save an isolated 7-day Content Prep draft and add a program
  await assertSucceeds(
    bob.collection("vyora_channels").doc("ch_prod_6m").collection("content_drafts").doc("cdft_1").set({
      channelId: "ch_prod_6m",
      ownerUserId: ALICE_UID,
      createdByUid: BOB_UID,
      createdByName: "Bob Producer",
      title: "Intro Montage",
      draftType: "video_montage",
      mediaUrl: "https://vyora.app/montage.mp4",
      thumbnailUrl: "",
      audioUrl: "",
      audioTitle: "",
      photoUrls: [],
      durationSec: 45,
      retentionDays: 7,
      expiresAtMs: nowMs + sevenDaysMs,
      assetId: "ast_d1",
      status: "saved",
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    bob.collection("vyora_channels").doc("ch_prod_6m").collection("content_drafts").doc("cdft_montage_1").set({
      channelId: "ch_prod_6m",
      ownerUserId: ALICE_UID,
      createdByUid: BOB_UID,
      createdByName: "Bob Producer",
      title: "Full Movie Assembly",
      draftType: "assembled_montage",
      mediaUrl: "https://vyora.app/full-movie.mp4",
      thumbnailUrl: "",
      audioUrl: "",
      audioTitle: "قالب فيلم",
      photoUrls: [],
      durationSec: 240,
      retentionDays: 7,
      expiresAtMs: nowMs + sevenDaysMs,
      assetId: "ast_d2",
      status: "saved",
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );
  await assertFails(
    charlie.collection("vyora_channels").doc("ch_prod_6m").collection("content_drafts").doc("cdft_1").get()
  );
  await assertSucceeds(
    bob.collection("vyora_channels").doc("ch_prod_6m").collection("movies").doc("mov_bob_1").set({
      channelId: "ch_prod_6m",
      ownerUserId: ALICE_UID,
      title: "Morning Show",
      mediaUrl: "https://vyora.app/montage.mp4",
      sourceType: "cloud_uploaded",
      durationSec: 45,
      scheduledStartAtMs: nowMs + 60000,
      scheduledEndAtMs: nowMs + 105000,
      status: "scheduled",
      createdBy: BOB_UID,
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Bob (canStartLive=true) starts isolated channel live with audio call-in support
  await assertSucceeds(
    bob.collection("live_streams").doc("stream_bob_ch_1").set({
      hostId: BOB_UID,
      hostUsername: "bob",
      channelName: "vyora_ch_prod_1",
      title: "Studio Talk Show",
      isActive: true,
      viewerCount: 1,
      likesCount: 0,
      giftsCount: 0,
      giftsPointsTotal: 0,
      kickedUserIds: [],
      coHostIds: [],
      coHostNames: {},
      coHostAvatars: {},
      speakerRequestIds: [],
      speakerRequestNames: {},
      audioOnlySpeakerIds: [],
      audioRequestIds: [],
      allowAudioCallIns: true,
      hostAskingAudioInput: true,
      channelId: "ch_prod_6m",
      isChannelLive: true,
      startedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    bob.collection("vyora_channels").doc("ch_prod_6m").update({
      isLive: true,
      activeLiveStreamId: "stream_bob_ch_1",
      viewerCount: 1,
      updatedAt: pastTimestamp(),
    })
  );

  // Viewer Charlie requests an audio call-in -> Host Bob approves as audioOnlySpeaker -> Charlie self-disconnects cleanly
  await assertSucceeds(
    charlie.collection("live_streams").doc("stream_bob_ch_1").update({
      speakerRequestIds: ["charlie_789"],
      speakerRequestNames: { charlie_789: "charlie" },
      audioRequestIds: ["charlie_789"],
    })
  );
  await assertSucceeds(
    bob.collection("live_streams").doc("stream_bob_ch_1").update({
      coHostIds: ["charlie_789"],
      coHostNames: { charlie_789: "charlie" },
      coHostAvatars: { charlie_789: "" },
      audioOnlySpeakerIds: ["charlie_789"],
      speakerRequestIds: [],
      speakerRequestNames: {},
      audioRequestIds: [],
    })
  );
  await assertSucceeds(
    charlie.collection("live_streams").doc("stream_bob_ch_1").update({
      coHostIds: [],
      coHostNames: {},
      coHostAvatars: {},
      audioOnlySpeakerIds: [],
    })
  );

  // Host toggles allowAudioCallIns = false -> subsequent audio request blocked
  await assertSucceeds(
    bob.collection("live_streams").doc("stream_bob_ch_1").update({
      allowAudioCallIns: false,
      hostAskingAudioInput: false,
    })
  );
  await assertFails(
    charlie.collection("live_streams").doc("stream_bob_ch_1").update({
      speakerRequestIds: ["charlie_789"],
      speakerRequestNames: { charlie_789: "charlie" },
      audioRequestIds: ["charlie_789"],
    })
  );

  // Alice revokes Bob's producer access
  const delProdBatch = alice.batch();
  delProdBatch.delete(alice.collection("vyora_channels").doc("ch_prod_6m").collection("producers").doc(BOB_UID));
  delProdBatch.update(alice.collection("vyora_channels").doc("ch_prod_6m"), {
    producerUids: [],
    updatedAt: pastTimestamp(),
  });
  await assertSucceeds(delProdBatch.commit());
});

test("Admin demo data seeder creates/updates/deletes categorized seed users & videos while non-admin is blocked", async () => {
  const admin = dbFor(
    testEnv.authenticatedContext("admin_1", { email: ADMIN_EMAIL, email_verified: true })
  );
  const alice = dbFor(
    testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true })
  );

  // Regular user cannot create a seeded demo user or seeded demo video with inflated metrics
  await assertFails(
    alice.collection("profiles").doc("seed_user_sports_arena").set({
      userId: "seed_user_sports_arena",
      username: "kora_arena",
      displayName: "ملعب الرياضة",
      isPrivate: false,
      isBanned: false,
      isVerified: true,
      followersCount: 41500,
      followingCount: 63,
      likesCount: 265000,
      interests: ["sports", "fitness"],
      seedTag: "vyora_demo_seed",
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );
  await assertFails(
    alice.collection("videos").doc("seed_video_sports_1").set({
      userId: "seed_user_sports_arena",
      creatorUsername: "kora_arena",
      videoUrl: "https://archive.org/download/BasketBall_201504/BasketBall.mp4",
      durationSec: 22,
      viewsCount: 53400,
      likesCount: 8100,
      commentsCount: 420,
      sharesCount: 740,
      bookmarksCount: 990,
      status: "active",
      category: "sports",
      seedTag: "vyora_demo_seed",
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Admin can inject categorized demo creator and demo video
  const createdTs = pastTimestamp();
  await assertSucceeds(
    admin.collection("profiles").doc("seed_user_sports_arena").set({
      userId: "seed_user_sports_arena",
      username: "kora_arena",
      displayName: "ملعب الرياضة",
      bio: "لقطات كرة القدم والسلة",
      avatarUrl: "",
      isPrivate: false,
      isBanned: false,
      isVerified: true,
      accountStatus: "active",
      statusReason: "",
      deactivatedAtMs: 0,
      deletionScheduledAtMs: 0,
      followersCount: 41500,
      followingCount: 63,
      likesCount: 265000,
      interests: ["sports", "fitness"],
      language: "ar",
      themeMode: "dark",
      seedTag: "vyora_demo_seed",
      createdAt: createdTs,
      updatedAt: pastTimestamp(),
    })
  );

  await assertSucceeds(
    admin.collection("videos").doc("seed_video_sports_1").set({
      userId: "seed_user_sports_arena",
      creatorUsername: "kora_arena",
      creatorAvatarUrl: "",
      videoUrl: "https://archive.org/download/BasketBall_201504/BasketBall.mp4",
      thumbnailUrl: "https://archive.org/services/img/BasketBall_201504",
      caption: "أجمل أهداف ولقطات السلة #رياضة",
      hashtags: ["رياضة"],
      category: "sports",
      soundId: "",
      soundTitle: "هتاف المدرجات",
      durationSec: 22,
      viewsCount: 53400,
      likesCount: 8100,
      commentsCount: 420,
      sharesCount: 740,
      bookmarksCount: 990,
      status: "active",
      contentHash: "",
      fileSizeBytes: 0,
      isLiveReplay: false,
      seedTag: "vyora_demo_seed",
      createdAt: createdTs,
      updatedAt: pastTimestamp(),
    })
  );

  // Regular user can publish their own video with explicit category and read seeded videos
  await assertSucceeds(
    alice.collection("videos").doc("alice_vid_tech_1").set({
      userId: ALICE_UID,
      creatorUsername: "alice",
      creatorAvatarUrl: "",
      videoUrl: "https://download.samplelib.com/mp4/sample-15s.mp4",
      thumbnailUrl: "",
      caption: "تحديث تقني سريع #تكنولوجيا",
      hashtags: ["تكنولوجيا"],
      category: "tech",
      soundId: "",
      soundTitle: "Original Sound",
      durationSec: 15,
      viewsCount: 0,
      likesCount: 0,
      commentsCount: 0,
      sharesCount: 0,
      bookmarksCount: 0,
      status: "active",
      contentHash: "",
      fileSizeBytes: 0,
      isLiveReplay: false,
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Admin can query and delete seeded docs cleanly
  await assertSucceeds(
    admin.collection("videos").where("seedTag", "==", "vyora_demo_seed").get()
  );
  await assertSucceeds(
    admin.collection("profiles").where("seedTag", "==", "vyora_demo_seed").get()
  );
  await assertSucceeds(admin.collection("videos").doc("seed_video_sports_1").delete());
  await assertSucceeds(admin.collection("profiles").doc("seed_user_sports_arena").delete());
});

test("Direct Video Repost, Split-Screen Duet metadata, and Admin Content Safety Filter toggle", async () => {
  const alice = dbFor(testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }));
  const bob = dbFor(testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }));
  const admin = dbFor(testEnv.authenticatedContext("admin_1", { email: ADMIN_EMAIL, email_verified: true }));

  // 1. Admin enables sensitive content safety filter while allowing swimwear mode
  await assertSucceeds(
    admin.collection("admin_settings").doc("global").set({
      contentSafetyFilterEnabled: true,
      allowSwimwearMode: true,
      updatedBy: "admin_1",
      updatedAt: pastTimestamp(),
    })
  );
  // Regular user cannot toggle safety filter
  await assertFails(
    alice.collection("admin_settings").doc("global").update({
      contentSafetyFilterEnabled: false,
      updatedAt: pastTimestamp(),
    })
  );

  // 2. Alice publishes original video and Bob creates a Split-Screen Duet referencing Alice
  await assertSucceeds(
    alice.collection("videos").doc("vid_orig_duet").set({
      userId: ALICE_UID,
      creatorUsername: "alice",
      videoUrl: "https://cdn.vyora.example/orig.mp4",
      durationSec: 20,
      viewsCount: 0,
      likesCount: 0,
      commentsCount: 0,
      sharesCount: 0,
      bookmarksCount: 0,
      repostsCount: 0,
      status: "active",
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  await assertSucceeds(
    bob.collection("videos").doc("vid_bob_duet").set({
      userId: BOB_UID,
      creatorUsername: "bob",
      videoUrl: "https://cdn.vyora.example/duet.mp4",
      durationSec: 20,
      viewsCount: 0,
      likesCount: 0,
      commentsCount: 0,
      sharesCount: 0,
      bookmarksCount: 0,
      repostsCount: 0,
      duetSourceVideoId: "vid_orig_duet",
      duetSourceUsername: "alice",
      duetLayout: "side_by_side",
      status: "active",
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // 3. Bob atomically reposts Alice's video (+1) and Charlie can read Bob's reposts list on Bob's profile
  const repostBatch = bob.batch();
  repostBatch.set(bob.collection("users").doc(BOB_UID).collection("reposts").doc("vid_orig_duet"), {
    userId: BOB_UID,
    videoId: "vid_orig_duet",
    createdAt: pastTimestamp(),
  });
  repostBatch.update(bob.collection("videos").doc("vid_orig_duet"), {
    repostsCount: 1,
    updatedAt: pastTimestamp(),
  });
  await assertSucceeds(repostBatch.commit());
  await assertSucceeds(alice.collection("users").doc(BOB_UID).collection("reposts").get());

  // Tampering repostsCount without matching edge fails, and deleting another user's repost fails
  await assertFails(
    alice.collection("videos").doc("vid_orig_duet").update({
      repostsCount: 99,
      updatedAt: pastTimestamp(),
    })
  );
  await assertFails(
    alice.collection("users").doc(BOB_UID).collection("reposts").doc("vid_orig_duet").delete()
  );

  // Bob atomically removes repost (-1)
  const unpostBatch = bob.batch();
  unpostBatch.delete(bob.collection("users").doc(BOB_UID).collection("reposts").doc("vid_orig_duet"));
  unpostBatch.update(bob.collection("videos").doc("vid_orig_duet"), {
    repostsCount: 0,
    updatedAt: pastTimestamp(),
  });
  await assertSucceeds(unpostBatch.commit());
});

test("Vyora Chat public rooms allow text-only shared messages and reject media; in-chat presence enforces owner writes", async () => {
  const unauth = dbFor(testEnv.unauthenticatedContext());
  const alice = dbFor(testEnv.authenticatedContext(ALICE_UID));
  const bob = dbFor(testEnv.authenticatedContext(BOB_UID));

  // Unauthenticated access fails
  await assertFails(unauth.collection("vyora_chat_rooms").doc("room_global").collection("messages").get());
  await assertFails(unauth.collection("vyora_chat_presence").get());

  // Alice sends valid text message to shared public room
  await assertSucceeds(
    alice.collection("vyora_chat_rooms").doc("room_global").collection("messages").doc("msg_1").set({
      roomId: "room_global",
      senderId: ALICE_UID,
      senderName: "زهور الورد",
      senderAvatarUrl: "https://cdn.vyora.example/alice.jpg",
      type: "text",
      text: "أهلاً بكم جميعاً في غرفة الورد!",
      createdAt: pastTimestamp(),
    })
  );

  // Bob can read messages in the shared room
  await assertSucceeds(
    bob.collection("vyora_chat_rooms").doc("room_global").collection("messages").get()
  );

  // Image, video, or audio messages in public rooms MUST fail
  await assertFails(
    alice.collection("vyora_chat_rooms").doc("room_global").collection("messages").doc("msg_img").set({
      roomId: "room_global",
      senderId: ALICE_UID,
      senderName: "زهور الورد",
      senderAvatarUrl: "",
      type: "image",
      text: "[Photo]",
      createdAt: pastTimestamp(),
    })
  );
  await assertFails(
    alice.collection("vyora_chat_rooms").doc("room_global").collection("messages").doc("msg_vid").set({
      roomId: "room_global",
      senderId: ALICE_UID,
      senderName: "زهور الورد",
      senderAvatarUrl: "",
      type: "video",
      text: "[Video]",
      mediaUrl: "https://cdn.vyora.example/v.mp4",
      createdAt: pastTimestamp(),
    })
  );

  // Spoofing another senderId in public room fails
  await assertFails(
    bob.collection("vyora_chat_rooms").doc("room_global").collection("messages").doc("msg_spoof").set({
      roomId: "room_global",
      senderId: ALICE_UID,
      senderName: "Fake Alice",
      senderAvatarUrl: "",
      type: "text",
      text: "Spoof",
      createdAt: pastTimestamp(),
    })
  );

  // Bob cannot delete Alice's message; Alice can delete her own
  await assertFails(bob.collection("vyora_chat_rooms").doc("room_global").collection("messages").doc("msg_1").delete());
  await assertSucceeds(alice.collection("vyora_chat_rooms").doc("room_global").collection("messages").doc("msg_1").delete());

  // Real in-chat presence: Alice writes her own presence; Bob can list/read; Bob cannot forge Alice's presence
  await assertSucceeds(
    alice.collection("vyora_chat_presence").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "زهور الورد",
      username: "alice",
      avatarUrl: "https://cdn.vyora.example/alice.jpg",
      isVerified: false,
      inChat: true,
      currentRoomId: "room_global",
      lastActiveMs: Date.now(),
      updatedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(bob.collection("vyora_chat_presence").get());
  await assertFails(
    bob.collection("vyora_chat_presence").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Hijacked",
      username: "alice",
      avatarUrl: "",
      isVerified: false,
      inChat: true,
      currentRoomId: "room_global",
      lastActiveMs: Date.now(),
      updatedAt: pastTimestamp(),
    })
  );
});

test("Friend requests & mutual friends list enforce zero-trust validation and mutual accept", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = dbFor(ctx);
    await adminDb.collection("profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      username: "alice",
      displayName: "Alice",
      createdAt: pastTimestamp(),
    });
    await adminDb.collection("profiles").doc(BOB_UID).set({
      userId: BOB_UID,
      username: "bob",
      displayName: "Bob",
      createdAt: pastTimestamp(),
    });
  });

  const alice = dbFor(testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }));
  const bob = dbFor(testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }));
  const charlie = dbFor(testEnv.authenticatedContext("charlie_789", { email: "charlie@example.com", email_verified: true }));

  const reqId = `${ALICE_UID}_${BOB_UID}`;

  // Spoofed requester or self-friend request fails
  await assertFails(
    bob.collection("friend_requests").doc(reqId).set({
      requesterId: ALICE_UID,
      targetId: BOB_UID,
      status: "pending",
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );
  await assertFails(
    alice.collection("friend_requests").doc(`${ALICE_UID}_${ALICE_UID}`).set({
      requesterId: ALICE_UID,
      targetId: ALICE_UID,
      status: "pending",
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Alice sends valid friend request to Bob
  await assertSucceeds(
    alice.collection("friend_requests").doc(reqId).set({
      requesterId: ALICE_UID,
      requesterUsername: "alice",
      requesterDisplayName: "Alice",
      requesterAvatarUrl: "",
      targetId: BOB_UID,
      targetUsername: "bob",
      targetDisplayName: "Bob",
      targetAvatarUrl: "",
      status: "pending",
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Unrelated third party cannot read or respond
  await assertFails(charlie.collection("friend_requests").doc(reqId).get());
  await assertFails(
    charlie.collection("friend_requests").doc(reqId).update({
      status: "accepted",
      updatedAt: pastTimestamp(),
    })
  );

  // Direct forge of Alice's friends list by Bob without atomic accept fails
  await assertFails(
    bob.collection("users").doc(ALICE_UID).collection("friends").doc(BOB_UID).set({
      userId: BOB_UID,
      username: "bob",
      displayName: "Bob",
      avatarUrl: "",
      createdAt: pastTimestamp(),
    })
  );

  // Bob accepts friend request atomically via batch writing both mutual friend docs
  const acceptBatch = bob.batch();
  acceptBatch.update(bob.collection("friend_requests").doc(reqId), {
    status: "accepted",
    updatedAt: pastTimestamp(),
  });
  acceptBatch.set(bob.collection("users").doc(BOB_UID).collection("friends").doc(ALICE_UID), {
    userId: ALICE_UID,
    username: "alice",
    displayName: "Alice",
    avatarUrl: "",
    createdAt: pastTimestamp(),
  });
  acceptBatch.set(bob.collection("users").doc(ALICE_UID).collection("friends").doc(BOB_UID), {
    userId: BOB_UID,
    username: "bob",
    displayName: "Bob",
    avatarUrl: "",
    createdAt: pastTimestamp(),
  });
  await assertSucceeds(acceptBatch.commit());

  // Unrelated user cannot read Alice's friends
  await assertFails(charlie.collection("users").doc(ALICE_UID).collection("friends").get());

  // Alice can unfriend Bob from both sides
  const removeBatch = alice.batch();
  removeBatch.delete(alice.collection("users").doc(ALICE_UID).collection("friends").doc(BOB_UID));
  removeBatch.delete(alice.collection("users").doc(BOB_UID).collection("friends").doc(ALICE_UID));
  await assertSucceeds(removeBatch.commit());
});

test("FCM tokens subcollection enforces strict owner isolation", async () => {
  const alice = dbFor(testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }));
  const bob = dbFor(testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }));

  const aliceTokenRef = alice.collection("users").doc(ALICE_UID).collection("fcm_tokens").doc("tok_hash_1");
  await assertSucceeds(
    aliceTokenRef.set({
      userId: ALICE_UID,
      token: "fcm_valid_token_string_1234567890",
      platform: "android",
      updatedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(aliceTokenRef.get());

  // Bob cannot read or overwrite or delete Alice's FCM token
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("fcm_tokens").doc("tok_hash_1").get());
  await assertFails(
    bob.collection("users").doc(ALICE_UID).collection("fcm_tokens").doc("tok_hash_2").set({
      userId: BOB_UID,
      token: "fcm_spoofed_token_1234567890",
      platform: "android",
      updatedAt: pastTimestamp(),
    })
  );
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("fcm_tokens").doc("tok_hash_1").delete());

  // Owner can unregister token
  await assertSucceeds(aliceTokenRef.delete());
});

test("Vyora Chat cloud rooms, rank 1-20 anti-self-promotion, and vyora_ranks admin config", async () => {
  const alice = dbFor(testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }));
  const superAdmin = dbFor(testEnv.authenticatedContext("admin_1", { email: ADMIN_EMAIL, email_verified: true }));

  // Alice creates her profile & Vyora Chat profile (rank defaults to 1)
  await assertSucceeds(
    alice.collection("profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      username: "alice",
      displayName: "Alice",
      bio: "",
      avatarUrl: "",
      isPrivate: false,
      isBanned: false,
      isVerified: false,
      followersCount: 0,
      followingCount: 0,
      likesCount: 0,
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Alice cannot self-promote vyoraRank on /profiles
  await assertFails(
    alice.collection("profiles").doc(ALICE_UID).update({
      vyoraRank: 15,
      updatedAt: pastTimestamp(),
    })
  );

  // Alice registers in Vyora Chat with age
  await assertSucceeds(
    alice.collection("vyora_chat_profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      name: "Alice",
      pseudonym: "RoseAlice",
      birthdate: "1998-05-10",
      age: 28,
      avatarUri: "",
      selectedRoomId: "room_global",
      updatedAt: pastTimestamp(),
    })
  );

  // Alice cannot self-promote rank on vyora_chat_profiles
  await assertFails(
    alice.collection("vyora_chat_profiles").doc(ALICE_UID).update({
      rank: 20,
      updatedAt: pastTimestamp(),
    })
  );

  // Admin sets Alice to Rank 14; Rank 25 fails bounds check
  await assertFails(
    superAdmin.collection("profiles").doc(ALICE_UID).update({
      vyoraRank: 25,
      updatedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    superAdmin.collection("profiles").doc(ALICE_UID).update({
      vyoraRank: 14,
      updatedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    superAdmin.collection("vyora_chat_profiles").doc(ALICE_UID).update({
      rank: 14,
      updatedAt: pastTimestamp(),
    })
  );

  // Admin manages vyora_ranks config & creates cloud rooms; Alice can read but cannot write
  await assertFails(
    alice.collection("admin_settings").doc("vyora_ranks").set({
      ranks: { "1": { rank: 1, titleAr: "عضو" } },
      updatedBy: ALICE_UID,
      updatedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    superAdmin.collection("admin_settings").doc("vyora_ranks").set({
      ranks: {
        "1": { rank: 1, titleAr: "زائر جديد", canChangePseudonym: false, canChangeAvatar: false },
        "8": { rank: 8, titleAr: "نجم صاعد", canChangePseudonym: true, canChangeAvatar: false },
        "10": { rank: 10, titleAr: "نجم متألق", canChangePseudonym: true, canChangeAvatar: true },
      },
      updatedBy: "admin_1",
      updatedAt: pastTimestamp(),
    })
  );

  await assertFails(
    alice.collection("vyora_chat_rooms").doc("room_vip_test").set({
      name: "غرفة غير مصرح بها",
      thumbnailUrl: "",
      type: "public",
      createdBy: ALICE_UID,
      minRank: 1,
      isActive: true,
      createdAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    superAdmin.collection("vyora_chat_rooms").doc("room_riyadh").set({
      name: "غرفة الرياض 🌹",
      thumbnailUrl: "",
      type: "country",
      createdBy: "admin_1",
      minRank: 1,
      isActive: true,
      createdAt: pastTimestamp(),
    })
  );
  await assertSucceeds(alice.collection("vyora_chat_rooms").doc("room_riyadh").get());
  await assertFails(alice.collection("vyora_chat_rooms").doc("room_riyadh").delete());
  await assertSucceeds(superAdmin.collection("vyora_chat_rooms").doc("room_riyadh").delete());
});

test("Isolated vyora_private_chats and vyora_chat_reports enforce strict participant/admin rules", async () => {
  const alice = dbFor(testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }));
  const bob = dbFor(testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }));
  const charlie = dbFor(testEnv.authenticatedContext("charlie_789", { email: "charlie@example.com", email_verified: true }));
  const superAdmin = dbFor(testEnv.authenticatedContext("admin_1", { email: ADMIN_EMAIL, email_verified: true }));

  const chatId = `${ALICE_UID}_${BOB_UID}`;
  const chatRefAlice = alice.collection("vyora_private_chats").doc(chatId);

  // Deterministic pre-create get succeeds for participant, fails for outsider
  await assertSucceeds(chatRefAlice.get());
  await assertFails(charlie.collection("vyora_private_chats").doc(chatId).get());

  // Alice creates isolated private chat + first message atomically
  const nowMs = Date.now();
  const txBatch = alice.batch();
  txBatch.set(chatRefAlice, {
    participantIds: [ALICE_UID, BOB_UID],
    participantNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
    participantAvatars: { [ALICE_UID]: "", [BOB_UID]: "" },
    lastMessage: "🌹 أهلاً",
    lastMessageId: "msg_1",
    lastMessageType: "text",
    lastSenderId: ALICE_UID,
    lastMessageAtMs: nowMs,
    unreadCounts: { [ALICE_UID]: 0, [BOB_UID]: 1 },
    clearedAtMsBy: { [ALICE_UID]: 0, [BOB_UID]: 0 },
    lastMessageAt: pastTimestamp(),
    createdAt: pastTimestamp(),
    updatedAt: pastTimestamp(),
  });
  txBatch.set(chatRefAlice.collection("messages").doc("msg_1"), {
    chatId,
    senderId: ALICE_UID,
    senderName: "Alice",
    senderAvatarUrl: "",
    participantIds: [ALICE_UID, BOB_UID],
    type: "text",
    text: "🌹 أهلاً",
    mediaUrl: "",
    audioDurationMs: 0,
    createdAtMs: nowMs,
    readBy: [ALICE_UID],
    createdAt: pastTimestamp(),
  });
  await assertSucceeds(txBatch.commit());

  // Bob can read and mark read / clear chat for himself
  await assertSucceeds(bob.collection("vyora_private_chats").doc(chatId).collection("messages").doc("msg_1").get());
  await assertSucceeds(
    bob.collection("vyora_private_chats").doc(chatId).update({
      unreadCounts: { [ALICE_UID]: 0, [BOB_UID]: 0 },
      clearedAtMsBy: { [ALICE_UID]: 0, [BOB_UID]: nowMs + 10 },
      updatedAt: pastTimestamp(),
    })
  );

  // Non-participant Charlie cannot read, send, update, or delete
  await assertFails(charlie.collection("vyora_private_chats").doc(chatId).get());
  await assertFails(
    charlie.collection("vyora_private_chats").doc(chatId).collection("messages").doc("msg_hack").set({
      chatId,
      senderId: "charlie_789",
      participantIds: [ALICE_UID, "charlie_789"],
      type: "text",
      text: "hacked",
      createdAtMs: nowMs,
      readBy: ["charlie_789"],
      createdAt: pastTimestamp(),
    })
  );
  await assertFails(alice.collection("vyora_private_chats").doc(chatId).collection("messages").doc("msg_1").delete());

  // Moderation reports: self-report fails, valid report succeeds, non-admin cannot resolve, admin resolves
  await assertFails(
    alice.collection("vyora_chat_reports").doc("rep_self").set({
      reporterId: ALICE_UID,
      reportedUserId: ALICE_UID,
      reason: "test",
      status: "pending",
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    alice.collection("vyora_chat_reports").doc("rep_bob_1").set({
      reporterId: ALICE_UID,
      reporterUsername: "alice",
      reportedUserId: BOB_UID,
      reportedUsername: "bob",
      chatId,
      reason: "إزعاج ومضايقة",
      details: "Spam messages",
      status: "pending",
      reviewedBy: "",
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );
  await assertFails(bob.collection("vyora_chat_reports").doc("rep_bob_1").get());
  await assertFails(
    charlie.collection("vyora_chat_reports").doc("rep_bob_1").update({
      status: "resolved",
      reviewedBy: "charlie_789",
      updatedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    superAdmin.collection("vyora_chat_reports").doc("rep_bob_1").update({
      status: "resolved",
      reviewedBy: "admin_1",
      updatedAt: pastTimestamp(),
    })
  );
});

test("Multi-viewer composite WebRTC peer slots allow pre-create checks, concurrent viewers, sessionNonce resets, and isolate third parties", async () => {
  const alice = dbFor(testEnv.authenticatedContext(ALICE_UID));
  const bob = dbFor(testEnv.authenticatedContext(BOB_UID));
  const charlie = dbFor(testEnv.authenticatedContext("charlie_789"));
  const eve = dbFor(testEnv.authenticatedContext("eve_999"));

  await assertSucceeds(
    alice.collection("live_streams").doc("stream_multi_1").set({
      hostId: ALICE_UID,
      hostUsername: "alice",
      hostAvatarUrl: "",
      channelName: "vyora_alice_multi",
      title: "Multi Viewer Live",
      isActive: true,
      viewerCount: 1,
      likesCount: 0,
      coHostIds: [],
      startedAt: pastTimestamp(),
    })
  );

  const bobDocId = `${ALICE_UID}__${BOB_UID}`;
  const charlieDocId = `${ALICE_UID}__charlie_789`;
  const bobPeerRef = bob.collection("live_streams").doc("stream_multi_1").collection("peers").doc(bobDocId);
  const charliePeerRef = charlie.collection("live_streams").doc("stream_multi_1").collection("peers").doc(charlieDocId);

  // Pre-create get() returns null cleanly instead of permission denied
  await assertSucceeds(bobPeerRef.get());
  await assertFails(eve.collection("live_streams").doc("stream_multi_1").collection("peers").doc(bobDocId).get());

  // Concurrent viewers create independent signaling docs with sessionNonce
  await assertSucceeds(
    bobPeerRef.set({
      broadcasterId: ALICE_UID,
      viewerId: BOB_UID,
      viewerUsername: "bob",
      sessionNonce: "nonce_bob_1",
      status: "waiting",
      offerSdp: "",
      answerSdp: "",
      hostCandidates: [],
      viewerCandidates: [],
      updatedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    charliePeerRef.set({
      broadcasterId: ALICE_UID,
      viewerId: "charlie_789",
      viewerUsername: "charlie",
      sessionNonce: "nonce_charlie_1",
      status: "waiting",
      offerSdp: "",
      answerSdp: "",
      hostCandidates: [],
      viewerCandidates: [],
      updatedAt: pastTimestamp(),
    })
  );

  // Host offers to both concurrently, viewers answer & exchange TURN/STUN candidates
  await assertSucceeds(
    alice.collection("live_streams").doc("stream_multi_1").collection("peers").doc(bobDocId).update({
      offerSdp: "v=0\no=- 1 2 IN IP4 127.0.0.1",
      status: "offered",
      hostCandidates: ["0||0||candidate:1 1 udp 16777295 35.1.1.1 50000 typ relay raddr 10.0.0.1 rport 50000"],
      updatedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    alice.collection("live_streams").doc("stream_multi_1").collection("peers").doc(charlieDocId).update({
      offerSdp: "v=0\no=- 2 2 IN IP4 127.0.0.1",
      status: "offered",
      hostCandidates: ["0||0||candidate:2 1 udp 16777295 35.1.1.1 50002 typ relay raddr 10.0.0.1 rport 50002"],
      updatedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    bobPeerRef.update({
      answerSdp: "v=0\no=- 11 2 IN IP4 127.0.0.1",
      status: "connected",
      viewerCandidates: ["0||0||candidate:3 1 udp 16777295 52.2.2.2 60000 typ relay"],
      updatedAt: pastTimestamp(),
    })
  );

  // Reconnect/reset with a fresh sessionNonce by Bob succeeds
  await assertSucceeds(
    bobPeerRef.set({
      broadcasterId: ALICE_UID,
      viewerId: BOB_UID,
      viewerUsername: "bob",
      sessionNonce: "nonce_bob_2",
      status: "waiting",
      offerSdp: "",
      answerSdp: "",
      hostCandidates: [],
      viewerCandidates: [],
      updatedAt: pastTimestamp(),
    })
  );

  // Eve cannot overwrite or delete Bob's signaling doc
  await assertFails(eve.collection("live_streams").doc("stream_multi_1").collection("peers").doc(bobDocId).delete());
});

test("VYORA TV producer with canStartLive=true can toggle instant live override fields cleanly", async () => {
  const superAdmin = dbFor(testEnv.authenticatedContext("admin_1", { email: ADMIN_EMAIL, email_verified: true }));
  const alice = dbFor(testEnv.authenticatedContext(ALICE_UID));
  const bob = dbFor(testEnv.authenticatedContext(BOB_UID));
  const nowMs = Date.now();

  await assertSucceeds(
    superAdmin.collection("vyora_channels").doc("ch_override_test").set({
      id: "ch_override_test",
      ownerUserId: ALICE_UID,
      ownerUsername: "alice",
      name: "Vyora Override TV",
      description: "Live + Cinema",
      category: "entertainment",
      isQuranRadio: false,
      isFree: false,
      isActive: true,
      isVisible: true,
      isSuspendedByAdmin: false,
      isLive: false,
      activeLiveStreamId: "",
      viewerCount: 0,
      status: "active",
      channelExpiresAtMs: nowMs + 90 * 86400000,
      producerUids: [BOB_UID],
      broadcastMode: "auto_schedule",
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    alice.collection("vyora_channels").doc("ch_override_test").collection("producers").doc(BOB_UID).set({
      userId: BOB_UID,
      channelId: "ch_override_test",
      roleTitle: "Live Broadcaster",
      canAddPrograms: false,
      canEditSchedule: false,
      canStartLive: true,
      addedByUid: ALICE_UID,
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Producer Bob switches channel to live_override and starts broadcast
  await assertSucceeds(
    bob.collection("live_streams").doc("stream_tv_override").set({
      hostId: BOB_UID,
      hostUsername: "bob",
      channelName: "vyora_tv_override",
      title: "Breaking Live",
      isActive: true,
      viewerCount: 1,
      likesCount: 0,
      channelId: "ch_override_test",
      isChannelLive: true,
      startedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    bob.collection("vyora_channels").doc("ch_override_test").update({
      broadcastMode: "live_override",
      isLive: true,
      isPlayingScheduledMovie: false,
      currentMovieId: "",
      activeLiveStreamId: "stream_tv_override",
      viewerCount: 1,
      updatedAt: pastTimestamp(),
    })
  );

  // Producer Bob cannot hijack ownerUserId or status
  await assertFails(
    bob.collection("vyora_channels").doc("ch_override_test").update({
      ownerUserId: BOB_UID,
      updatedAt: pastTimestamp(),
    })
  );
});

test("Vyora Chat public room & private chat messages support replies, @mentions, and safe like/unlike toggles", async () => {
  const alice = dbFor(testEnv.authenticatedContext(ALICE_UID));
  const bob = dbFor(testEnv.authenticatedContext(BOB_UID));
  const charlie = dbFor(testEnv.authenticatedContext("charlie_789"));

  // 1. Public room original message + reply + mention (including @المبرمج)
  const roomMessages = alice.collection("vyora_chat_rooms").doc("room_global").collection("messages");
  await assertSucceeds(
    roomMessages.doc("pub_1").set({
      roomId: "room_global",
      senderId: ALICE_UID,
      senderName: "زهور الورد",
      senderAvatarUrl: "",
      type: "text",
      text: "أهلاً بالجميع في غرفة الورد!",
      replyToMessageId: "",
      replyToSenderName: "",
      replyToText: "",
      replyToType: "text",
      mentionedUserIds: [],
      mentionedNames: [],
      likedBy: [],
      createdAt: pastTimestamp(),
    })
  );

  // Reject creating a message with pre-stuffed likedBy
  await assertFails(
    bob.collection("vyora_chat_rooms").doc("room_global").collection("messages").doc("pub_fake_like").set({
      roomId: "room_global",
      senderId: BOB_UID,
      senderName: "Bob",
      senderAvatarUrl: "",
      type: "text",
      text: "Fake likes",
      likedBy: [ALICE_UID],
      createdAt: pastTimestamp(),
    })
  );

  // Bob swipes/replies to pub_1 and mentions Alice & المبرمج
  await assertSucceeds(
    bob.collection("vyora_chat_rooms").doc("room_global").collection("messages").doc("pub_reply_1").set({
      roomId: "room_global",
      senderId: BOB_UID,
      senderName: "باسم",
      senderAvatarUrl: "",
      type: "text",
      text: "أهلاً @زهور الورد و @المبرمج!",
      replyToMessageId: "pub_1",
      replyToSenderName: "زهور الورد",
      replyToText: "أهلاً بالجميع في غرفة الورد!",
      replyToType: "text",
      mentionedUserIds: [ALICE_UID, "__vyora_developer__"],
      mentionedNames: ["زهور الورد", "المبرمج"],
      likedBy: [],
      createdAt: pastTimestamp(),
    })
  );

  // Bob likes pub_1, then Alice also likes pub_1, then Bob unlikes and re-likes pub_1
  await assertSucceeds(
    bob.collection("vyora_chat_rooms").doc("room_global").collection("messages").doc("pub_1").update({
      likedBy: [BOB_UID],
    })
  );
  await assertSucceeds(
    alice.collection("vyora_chat_rooms").doc("room_global").collection("messages").doc("pub_1").update({
      likedBy: [BOB_UID, ALICE_UID],
    })
  );
  // Bob cannot remove Alice's like or spoof Charlie's like
  await assertFails(
    bob.collection("vyora_chat_rooms").doc("room_global").collection("messages").doc("pub_1").update({
      likedBy: [BOB_UID],
    })
  );
  await assertFails(
    bob.collection("vyora_chat_rooms").doc("room_global").collection("messages").doc("pub_1").update({
      likedBy: [BOB_UID, ALICE_UID, "charlie_789"],
    })
  );
  // Bob cannot alter text alongside a like update
  await assertFails(
    bob.collection("vyora_chat_rooms").doc("room_global").collection("messages").doc("pub_1").update({
      likedBy: [ALICE_UID],
      text: "Tampered text",
    })
  );
  // Bob unlikes pub_1 cleanly (preserving Alice's like) and re-likes it
  await assertSucceeds(
    bob.collection("vyora_chat_rooms").doc("room_global").collection("messages").doc("pub_1").update({
      likedBy: [ALICE_UID],
    })
  );
  await assertSucceeds(
    bob.collection("vyora_chat_rooms").doc("room_global").collection("messages").doc("pub_1").update({
      likedBy: [ALICE_UID, BOB_UID],
    })
  );

  // 2. Isolated vyora_private_chats replies, @mentions, and likes/unlikes
  const chatId = `${ALICE_UID}_${BOB_UID}`;
  const chatRef = alice.collection("vyora_private_chats").doc(chatId);
  const nowMs = Date.now();
  const batch = alice.batch();
  batch.set(chatRef, {
    participantIds: [ALICE_UID, BOB_UID],
    participantNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
    participantAvatars: { [ALICE_UID]: "", [BOB_UID]: "" },
    lastMessage: "مرحبا",
    lastMessageId: "priv_1",
    lastMessageType: "text",
    lastSenderId: ALICE_UID,
    lastMessageAtMs: nowMs,
    unreadCounts: { [ALICE_UID]: 0, [BOB_UID]: 1 },
    clearedAtMsBy: { [ALICE_UID]: 0, [BOB_UID]: 0 },
    lastMessageAt: pastTimestamp(),
    createdAt: pastTimestamp(),
    updatedAt: pastTimestamp(),
  });
  batch.set(chatRef.collection("messages").doc("priv_1"), {
    chatId,
    senderId: ALICE_UID,
    senderName: "Alice",
    senderAvatarUrl: "",
    participantIds: [ALICE_UID, BOB_UID],
    type: "text",
    text: "مرحبا بك في الشات الخاص",
    mediaUrl: "",
    audioDurationMs: 0,
    replyToMessageId: "",
    replyToSenderName: "",
    replyToText: "",
    replyToType: "text",
    mentionedUserIds: [],
    mentionedNames: [],
    likedBy: [],
    createdAtMs: nowMs,
    readBy: [ALICE_UID],
    createdAt: pastTimestamp(),
  });
  await assertSucceeds(batch.commit());

  // Bob sends reply with @mention to priv_1
  await assertSucceeds(
    bob.collection("vyora_private_chats").doc(chatId).collection("messages").doc("priv_reply_1").set({
      chatId,
      senderId: BOB_UID,
      senderName: "Bob",
      senderAvatarUrl: "",
      participantIds: [ALICE_UID, BOB_UID],
      type: "text",
      text: "شكراً @Alice، ننتظر @المبرمج",
      mediaUrl: "",
      audioDurationMs: 0,
      replyToMessageId: "priv_1",
      replyToSenderName: "Alice",
      replyToText: "مرحبا بك في الشات الخاص",
      replyToType: "text",
      mentionedUserIds: [ALICE_UID, "__vyora_developer__"],
      mentionedNames: ["Alice", "المبرمج"],
      likedBy: [],
      createdAtMs: nowMs + 10,
      readBy: [BOB_UID],
      createdAt: pastTimestamp(),
    })
  );

  // Bob likes priv_1, unlikes priv_1, re-likes priv_1
  const bobPrivMsgRef = bob.collection("vyora_private_chats").doc(chatId).collection("messages").doc("priv_1");
  await assertSucceeds(bobPrivMsgRef.update({ likedBy: [BOB_UID] }));
  await assertSucceeds(bobPrivMsgRef.update({ likedBy: [] }));
  await assertSucceeds(bobPrivMsgRef.update({ likedBy: [BOB_UID] }));

  // Bob cannot add Alice's UID or modify message text; outsider Charlie cannot update likedBy
  await assertFails(bobPrivMsgRef.update({ likedBy: [BOB_UID, ALICE_UID] }));
  await assertFails(charlie.collection("vyora_private_chats").doc(chatId).collection("messages").doc("priv_1").update({ likedBy: ["charlie_789"] }));
});

test("Vyora Chat public messages with createdAtMs, message editing in public/private chats, and vyora_chat_profiles save with country", async () => {
  const alice = dbFor(testEnv.authenticatedContext(ALICE_UID));
  const bob = dbFor(testEnv.authenticatedContext(BOB_UID));
  const nowMs = Date.now();

  // 1. Public message with createdAtMs succeeds (fixes disappearing messages)
  const pubRef = alice.collection("vyora_chat_rooms").doc("room_global").collection("messages").doc("pub_edit_1");
  await assertSucceeds(
    pubRef.set({
      roomId: "room_global",
      senderId: ALICE_UID,
      senderName: "زهور الورد",
      senderAvatarUrl: "",
      type: "text",
      text: "مرحبا هذه رسالتي الأولى",
      replyToMessageId: "",
      replyToSenderName: "",
      replyToText: "",
      replyToType: "text",
      mentionedUserIds: [],
      mentionedNames: [],
      likedBy: [],
      createdAtMs: nowMs,
      createdAt: pastTimestamp(),
    })
  );

  // 2. Sender edits own public message cleanly; other user cannot edit it
  await assertSucceeds(
    pubRef.update({
      text: "تم تعديل النص بنجاح",
      isEdited: true,
      editedAtMs: nowMs + 5000,
      updatedAt: pastTimestamp(),
    })
  );
  await assertFails(
    bob.collection("vyora_chat_rooms").doc("room_global").collection("messages").doc("pub_edit_1").update({
      text: "تعديل غير مصرح",
      isEdited: true,
      editedAtMs: nowMs + 6000,
      updatedAt: pastTimestamp(),
    })
  );

  // 3. Private message edit by sender succeeds; peer cannot edit sender's message
  const chatId = `${ALICE_UID}_${BOB_UID}`;
  const chatRef = alice.collection("vyora_private_chats").doc(chatId);
  const batch = alice.batch();
  batch.set(chatRef, {
    participantIds: [ALICE_UID, BOB_UID],
    participantNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
    participantAvatars: { [ALICE_UID]: "", [BOB_UID]: "" },
    lastMessage: "مرحبا",
    lastMessageId: "priv_edit_1",
    lastMessageType: "text",
    lastSenderId: ALICE_UID,
    lastMessageAtMs: nowMs,
    unreadCounts: { [ALICE_UID]: 0, [BOB_UID]: 1 },
    clearedAtMsBy: { [ALICE_UID]: 0, [BOB_UID]: 0 },
    lastMessageAt: pastTimestamp(),
    createdAt: pastTimestamp(),
    updatedAt: pastTimestamp(),
  });
  batch.set(chatRef.collection("messages").doc("priv_edit_1"), {
    chatId,
    senderId: ALICE_UID,
    senderName: "Alice",
    senderAvatarUrl: "",
    participantIds: [ALICE_UID, BOB_UID],
    type: "text",
    text: "رسالة خاصة قبل التعديل",
    mediaUrl: "",
    audioDurationMs: 0,
    replyToMessageId: "",
    replyToSenderName: "",
    replyToText: "",
    replyToType: "text",
    mentionedUserIds: [],
    mentionedNames: [],
    likedBy: [],
    createdAtMs: nowMs,
    readBy: [ALICE_UID],
    createdAt: pastTimestamp(),
  });
  await assertSucceeds(batch.commit());

  await assertSucceeds(
    chatRef.collection("messages").doc("priv_edit_1").update({
      text: "رسالة خاصة بعد التعديل",
      isEdited: true,
      editedAtMs: nowMs + 8000,
      updatedAt: pastTimestamp(),
    })
  );
  await assertFails(
    bob.collection("vyora_private_chats").doc(chatId).collection("messages").doc("priv_edit_1").update({
      text: "تعديل غير مصرح",
      isEdited: true,
      editedAtMs: nowMs + 9000,
      updatedAt: pastTimestamp(),
    })
  );

  // 4. Vyora Chat profile create & update with country field succeeds; non-owner blocked & rank tamper blocked
  const aliceProfileRef = alice.collection("vyora_chat_profiles").doc(ALICE_UID);
  await assertSucceeds(
    aliceProfileRef.set({
      userId: ALICE_UID,
      name: "أليس فيورا",
      pseudonym: "rose_alice",
      birthdate: "1998-05-12",
      age: 27,
      country: "مصر",
      avatarUri: "",
      selectedRoomId: "room_global",
      updatedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    aliceProfileRef.update({
      name: "أليس المعدلة",
      country: "السعودية",
      age: 28,
      updatedAt: pastTimestamp(),
    })
  );
  await assertFails(
    aliceProfileRef.update({
      rank: 20,
      updatedAt: pastTimestamp(),
    })
  );
  await assertFails(
    bob.collection("vyora_chat_profiles").doc(ALICE_UID).update({
      name: "Bob Hijack",
      updatedAt: pastTimestamp(),
    })
  );
});

test("Private chat isolation blocks participantIds injection, moderator snooping, and readBy forgery", async () => {
  const superAdmin = dbFor(testEnv.authenticatedContext("admin_1", { email: ADMIN_EMAIL, email_verified: true }));
  const alice = dbFor(testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }));
  const bob = dbFor(testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }));
  const charlie = dbFor(testEnv.authenticatedContext("charlie_789", { email: "charlie@example.com", email_verified: true }));
  const moderator = dbFor(testEnv.authenticatedContext("mod_chat_1", { email: "mod@example.com", email_verified: true }));
  const nowMs = Date.now();

  await assertSucceeds(
    superAdmin.collection("admins").doc("mod_chat_1").set({
      userId: "mod_chat_1",
      email: "mod@example.com",
      role: "moderator",
      permissions: ["reports", "users"],
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // 1. Classic /conversations: Alice & Bob create valid conversation and message
  const convId = `${ALICE_UID}_${BOB_UID}`;
  await assertSucceeds(
    alice.collection("conversations").doc(convId).set({
      participantIds: [ALICE_UID, BOB_UID],
      lastMessage: "مرحبا",
      lastMessageType: "text",
      lastSenderId: ALICE_UID,
      lastMessageAt: pastTimestamp(),
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(
    alice.collection("conversations").doc(convId).collection("messages").doc("m_ok_1").set({
      senderId: ALICE_UID,
      participantIds: [ALICE_UID, BOB_UID],
      type: "text",
      text: "رسالة سرية بين أليس وبوب",
      mediaUrl: "",
      audioDurationMs: 0,
      readBy: [ALICE_UID],
      createdAt: pastTimestamp(),
    })
  );

  // Non-deterministic conversation ID is blocked
  await assertFails(
    alice.collection("conversations").doc("custom_conv_hack").set({
      participantIds: [ALICE_UID, BOB_UID],
      lastMessage: "hi",
      lastMessageType: "text",
      lastSenderId: ALICE_UID,
      lastMessageAt: pastTimestamp(),
      createdAt: pastTimestamp(),
      updatedAt: pastTimestamp(),
    })
  );

  // Participant injection: Bob CANNOT add Charlie to participantIds inside Alice/Bob's conversation
  await assertFails(
    bob.collection("conversations").doc(convId).collection("messages").doc("m_inject_1").set({
      senderId: BOB_UID,
      participantIds: [BOB_UID, "charlie_789"],
      type: "text",
      text: "Leaked to Charlie",
      mediaUrl: "",
      audioDurationMs: 0,
      readBy: [BOB_UID],
      createdAt: pastTimestamp(),
    })
  );

  // Moderator cannot get or delete private conversations; Super Admin can get
  await assertFails(moderator.collection("conversations").doc(convId).get());
  await assertFails(moderator.collection("conversations").doc(convId).delete());
  await assertFails(moderator.collection("conversations").doc(convId).collection("messages").doc("m_ok_1").get());
  await assertSucceeds(superAdmin.collection("conversations").doc(convId).get());

  // Legitimate readBy update succeeds; shrinking or missing own UID fails
  await assertFails(
    bob.collection("conversations").doc(convId).collection("messages").doc("m_ok_1").update({
      readBy: [BOB_UID],
    })
  );
  await assertSucceeds(
    bob.collection("conversations").doc(convId).collection("messages").doc("m_ok_1").update({
      readBy: [ALICE_UID, BOB_UID],
    })
  );

  // 2. Isolated /vyora_private_chats: same strict isolation
  const privChatId = `${ALICE_UID}_${BOB_UID}`;
  const privRef = alice.collection("vyora_private_chats").doc(privChatId);
  const privBatch = alice.batch();
  privBatch.set(privRef, {
    participantIds: [ALICE_UID, BOB_UID],
    participantNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
    participantAvatars: { [ALICE_UID]: "", [BOB_UID]: "" },
    lastMessage: "خاص جداً",
    lastMessageId: "pm_ok_1",
    lastMessageType: "text",
    lastSenderId: ALICE_UID,
    lastMessageAtMs: nowMs,
    unreadCounts: { [ALICE_UID]: 0, [BOB_UID]: 1 },
    clearedAtMsBy: { [ALICE_UID]: 0, [BOB_UID]: 0 },
    lastMessageAt: pastTimestamp(),
    createdAt: pastTimestamp(),
    updatedAt: pastTimestamp(),
  });
  privBatch.set(privRef.collection("messages").doc("pm_ok_1"), {
    chatId: privChatId,
    senderId: ALICE_UID,
    senderName: "Alice",
    senderAvatarUrl: "",
    participantIds: [ALICE_UID, BOB_UID],
    type: "text",
    text: "خاص جداً",
    mediaUrl: "",
    audioDurationMs: 0,
    createdAtMs: nowMs,
    readBy: [ALICE_UID],
    createdAt: pastTimestamp(),
  });
  await assertSucceeds(privBatch.commit());

  // Bob cannot inject Charlie into participantIds of pm_inject_1 inside vyora_private_chats
  await assertFails(
    bob.collection("vyora_private_chats").doc(privChatId).collection("messages").doc("pm_inject_1").set({
      chatId: privChatId,
      senderId: BOB_UID,
      senderName: "Bob",
      senderAvatarUrl: "",
      participantIds: [BOB_UID, "charlie_789"],
      type: "text",
      text: "Leaked message",
      mediaUrl: "",
      audioDurationMs: 0,
      createdAtMs: nowMs + 1,
      readBy: [BOB_UID],
      createdAt: pastTimestamp(),
    })
  );

  // Charlie & Moderator cannot get/list/delete vyora_private_chats or its messages
  await assertFails(charlie.collection("vyora_private_chats").doc(privChatId).get());
  await assertFails(charlie.collection("vyora_private_chats").doc(privChatId).collection("messages").get());
  await assertFails(moderator.collection("vyora_private_chats").doc(privChatId).get());
  await assertFails(moderator.collection("vyora_private_chats").doc(privChatId).delete());
  await assertFails(moderator.collection("vyora_private_chats").doc(privChatId).collection("messages").doc("pm_ok_1").delete());

  // Bob marks pm_ok_1 read validly; invalid readBy shrink fails
  await assertFails(
    bob.collection("vyora_private_chats").doc(privChatId).collection("messages").doc("pm_ok_1").update({
      readBy: [BOB_UID],
    })
  );
  await assertSucceeds(
    bob.collection("vyora_private_chats").doc(privChatId).collection("messages").doc("pm_ok_1").update({
      readBy: [ALICE_UID, BOB_UID],
    })
  );
});






