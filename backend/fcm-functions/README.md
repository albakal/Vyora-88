# VYORA Push Notifications Cloud Functions (FCM v2)

This directory contains the server-side Firebase Cloud Functions v2 triggers for VYORA (`tikto-514706-13d4b`) bound to the Firestore database `ai-studio-android-vyora-09b7e2be-39f1-49bc-910d-92eb9b4daa3f`.

## Triggers
1. `onNotificationCreated` (`notifications/{notifId}`): Dispatches high-priority FCM Android data payloads for private messages, follower videos, live broadcasts, followers/friends, likes/comments/interactions, and live gifts.
2. `onVyoraPrivateChatMessageCreated` (`vyora_private_chats/{chatId}/messages/{messageId}`): Dispatches isolated `vyora_chat_private` high-priority FCM pushes strictly for Vyora Chat private rooms without mixing into platform messages.

## Deploy Instructions (Blaze Plan Required)
```bash
cd backend/fcm-functions
npm install
firebase deploy --only functions --project tikto-514706-13d4b
```
