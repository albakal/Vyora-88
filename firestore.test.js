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
    giftId: "rose",
    giftName: "Rose",
    giftEmoji: "🌹",
    pointsCost: 10,
    amountUsd: 0.10,
    senderId: ALICE_UID,
    senderUsername: "alice",
    hostId: ALICE_UID,
    createdAt: pastTimestamp(),
  });
  await assertFails(selfBatch.commit());

  // Valid atomic paid gift from Bob -> Alice (50 pts / $0.50)
  const giftId = "gift_valid_1";
  const validBatch = bob.batch();
  const streamRef = bob.collection("live_streams").doc("stream_gift_1");
  const giftRef = streamRef.collection("gifts").doc(giftId);
  const bobWalletRef = bob.collection("wallets").doc(BOB_UID);
  const bobTxRef = bobWalletRef.collection("transactions").doc("tx_send_1");
  const aliceWalletRef = bob.collection("wallets").doc(ALICE_UID);
  const aliceTxRef = aliceWalletRef.collection("transactions").doc("tx_recv_1");

  validBatch.set(giftRef, {
    streamId: "stream_gift_1",
    giftId: "mic",
    giftName: "Golden Mic",
    giftEmoji: "🎤",
    pointsCost: 50,
    amountUsd: 0.50,
    senderId: BOB_UID,
    senderUsername: "bob",
    hostId: ALICE_UID,
    createdAt: pastTimestamp(),
  });
  validBatch.update(bobWalletRef, {
    points: 150,
    balanceUsd: 1.50,
    updatedAt: pastTimestamp(),
  });
  validBatch.set(bobTxRef, {
    userId: BOB_UID,
    type: "live_gift_sent",
    pointsDelta: -50,
    amountDelta: -0.50,
    description: "Sent Golden Mic to @alice",
    streamId: "stream_gift_1",
    giftId,
    status: "completed",
    createdAt: pastTimestamp(),
  });
  validBatch.update(aliceWalletRef, {
    points: increment(50),
    balanceUsd: increment(0.50),
    totalEarnedUsd: increment(0.50),
    lastGiftStreamId: "stream_gift_1",
    lastGiftId: giftId,
    updatedAt: pastTimestamp(),
  });
  validBatch.set(aliceTxRef, {
    userId: ALICE_UID,
    type: "live_gift_received",
    pointsDelta: 50,
    amountDelta: 0.50,
    description: "Gift Golden Mic from @bob",
    streamId: "stream_gift_1",
    giftId,
    status: "completed",
    createdAt: pastTimestamp(),
  });
  validBatch.update(streamRef, {
    giftsCount: 1,
    giftsPointsTotal: 50,
  });

  await assertSucceeds(validBatch.commit());

  // Replaying same giftId to credit host again must fail
  await assertFails(
    bob.collection("wallets").doc(ALICE_UID).update({
      points: increment(50),
      balanceUsd: increment(0.50),
      totalEarnedUsd: increment(0.50),
      lastGiftStreamId: "stream_gift_1",
      lastGiftId: giftId,
      updatedAt: pastTimestamp(),
    })
  );
});


