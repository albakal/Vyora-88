const { initializeApp } = require("firebase-admin/app");
const { getFirestore } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");
const { onDocumentCreated } = require("firebase-functions/v2/firestore");
const logger = require("firebase-functions/logger");

initializeApp();

const DATABASE_ID = "ai-studio-android-vyora-09b7e2be-39f1-49bc-910d-92eb9b4daa3f";
const REGION = "us-central1";
const TTL_MS = 3600 * 1000;

const CHANNEL_MAP = {
  message: "vyora_ch_messages_v1",
  video: "vyora_ch_videos_v1",
  live: "vyora_ch_live_v1",
  follow: "vyora_ch_followers_v1",
  follow_request: "vyora_ch_followers_v1",
  friend_request: "vyora_ch_followers_v1",
  friend_accept: "vyora_ch_followers_v1",
  like: "vyora_ch_interactions_v1",
  comment: "vyora_ch_interactions_v1",
  comment_reaction: "vyora_ch_interactions_v1",
  share: "vyora_ch_interactions_v1",
  repost: "vyora_ch_interactions_v1",
  live_gift: "vyora_ch_gifts_v1",
  live_interaction: "vyora_ch_gifts_v1",
  live_request: "vyora_ch_gifts_v1",
  vyora_chat_private: "vyora_ch_vyora_chat_v1",
};

function sanitizeStr(value, maxLen = 400) {
  if (typeof value !== "string") return "";
  return value.trim().slice(0, maxLen);
}

function resolveBodyForType(type, actorUsername, message) {
  const actorLabel = actorUsername ? `@${actorUsername}` : "VYORA";
  if (message) {
    return `${actorLabel}: ${message}`.slice(0, 360);
  }
  switch (type) {
    case "message":
      return `${actorLabel} أرسل لك رسالة خاصة جديدة`;
    case "vyora_chat_private":
      return `${actorLabel} أرسل لك رسالة خاصة داخل دردشة فيورا`;
    case "video":
      return `${actorLabel} نشر فيديو جديد الآن`;
    case "live":
      return `${actorLabel} بدأ بثاً مباشراً الآن 🔴`;
    case "live_gift":
      return `${actorLabel} أرسل لك هدية في البث المباشر 🎁`;
    case "live_interaction":
      return `${actorLabel} تفاعل مع بثك المباشر`;
    case "follow":
    case "friend_request":
      return `${actorLabel} بدأ بمتابعتك / أرسل طلب صداقة`;
    default:
      return `${actorLabel} تفاعل معك على فيورا`;
  }
}

async function dispatchToRecipientTokens(db, recipientId, dataPayload) {
  if (!recipientId) return;
  const tokensSnap = await db
    .collection("users")
    .doc(recipientId)
    .collection("fcm_tokens")
    .limit(20)
    .get();

  if (tokensSnap.empty) {
    logger.info("No registered FCM tokens for recipient", { recipientId });
    return;
  }

  const tokenEntries = [];
  for (const doc of tokensSnap.docs) {
    const token = sanitizeStr(doc.get("token"), 1024);
    if (token) {
      tokenEntries.push({ ref: doc.ref, token });
    }
  }
  if (tokenEntries.length === 0) return;

  const messaging = getMessaging();
  // Data-only high-priority payload ensures VyoraFirebaseMessagingService.onMessageReceived
  // always executes whether foregrounded, backgrounded, swipe-killed, or screen-locked,
  // preserving per-category NotificationChannels, custom tones, sound toggles, and deep links.
  const multicastMessage = {
    tokens: tokenEntries.map((entry) => entry.token).slice(0, 500),
    data: dataPayload,
    android: {
      priority: "high",
      ttl: TTL_MS,
      directBootOk: true,
    },
  };

  const response = await messaging.sendEachForMulticast(multicastMessage);
  const invalidDeletes = [];
  response.responses.forEach((res, idx) => {
    if (!res.success && res.error) {
      const code = res.error.code || "";
      if (
        code === "messaging/registration-token-not-registered" ||
        code === "messaging/invalid-registration-token" ||
        code === "messaging/invalid-argument"
      ) {
        invalidDeletes.push(tokenEntries[idx].ref.delete().catch(() => null));
      } else {
        logger.warn("FCM delivery warning", {
          recipientId,
          code,
          message: res.error.message,
        });
      }
    }
  });
  if (invalidDeletes.length > 0) {
    await Promise.all(invalidDeletes);
  }
}

exports.onNotificationCreated = onDocumentCreated(
  {
    document: "notifications/{notifId}",
    database: DATABASE_ID,
    region: REGION,
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;

    const data = snap.data() || {};
    const recipientId = sanitizeStr(data.recipientId, 128);
    const actorId = sanitizeStr(data.actorId, 128);
    if (!recipientId || recipientId === actorId) return;

    const type = sanitizeStr(data.type, 40) || "general";
    const actorUsername = sanitizeStr(data.actorUsername, 60);
    const targetId = sanitizeStr(data.targetId, 128);
    const message = sanitizeStr(data.message, 320);
    const title = actorUsername ? `VYORA • @${actorUsername}` : "VYORA";
    const body = resolveBodyForType(type, actorUsername, message);
    const channelId = CHANNEL_MAP[type] || "vyora_ch_general_v1";

    const db = getFirestore(DATABASE_ID);
    await dispatchToRecipientTokens(db, recipientId, {
      notifId: sanitizeStr(event.params.notifId, 128),
      type,
      targetId,
      actorId,
      actorUsername,
      title,
      message,
      body,
      channelId,
    });
  }
);

exports.onVyoraPrivateChatMessageCreated = onDocumentCreated(
  {
    document: "vyora_private_chats/{chatId}/messages/{messageId}",
    database: DATABASE_ID,
    region: REGION,
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;

    const data = snap.data() || {};
    const senderId = sanitizeStr(data.senderId, 128);
    const senderName = sanitizeStr(data.senderName, 80) || "عضو فيورا";
    const msgType = sanitizeStr(data.type, 24) || "text";
    const rawText = sanitizeStr(data.text, 240);
    const participantIds = Array.isArray(data.participantIds) ? data.participantIds : [];

    const recipients = participantIds
      .map((id) => sanitizeStr(id, 128))
      .filter((id) => id && id !== senderId);
    if (recipients.length === 0) return;

    let preview = rawText;
    if (msgType === "image") preview = "📷 أرسل صورة في شات فيورا الخاص";
    else if (msgType === "video") preview = "🎬 أرسل فيديو في شات فيورا الخاص";
    else if (msgType === "audio") preview = "🎙️ أرسل رسالة صوتية في شات فيورا الخاص";
    else if (!preview) preview = "أرسل رسالة خاصة في شات فيورا";

    const db = getFirestore(DATABASE_ID);
    const chatId = sanitizeStr(event.params.chatId, 128);
    const messageId = sanitizeStr(event.params.messageId, 128);

    await Promise.all(
      recipients.map((recipientId) =>
        dispatchToRecipientTokens(db, recipientId, {
          notifId: `vc_${messageId}`,
          type: "vyora_chat_private",
          targetId: chatId,
          actorId: senderId,
          actorUsername: senderName,
          title: `🌹 شات فيورا • ${senderName}`,
          message: preview,
          body: preview,
          channelId: "vyora_ch_vyora_chat_v1",
        })
      )
    );
  }
);
