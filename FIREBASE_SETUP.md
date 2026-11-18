# VYORA Cloud & Media Backend Setup

VYORA uses:
1. **Firebase Authentication (Google Sign-In)** + **Cloud Firestore** (named database `ai-studio-android-vyora-09b7e2be-39f1-49bc-910d-92eb9b4daa3f`) in project **`tikto-514706-13d4b`**.
2. **Backblaze B2 Private Bucket (10 GB Free, No Credit Card) + Cloudflare Worker Edge CDN** (`backend/cloudflare-r2-worker/`) for videos, thumbnails, avatars, chat media, and sounds via short-lived **AWS SigV4 Presigned PUT URLs** and **Edge-cached `/cdn/*` Range `206` streaming**.

## 1. Automated Firebase Provisioning & Rules
- `app/google-services.json` is provisioned for package **`com.aistudio.vyora.m9x7kp`** (`tikto-514706-13d4b`) with SHA-1 `8B:0B:3F:38:64:F2:4C:D7:E1:DE:4A:4A:56:52:00:08:33:89:43:0D` and SHA-256 `F2:C2:F7:BF:A8:D2:7D:5D:A7:A9:D8:EF:5B:69:C7:44:E4:CC:6B:83:73:F0:45:94:56:B7:3B:BE:E5:6C:51:42`.
- Firestore security rules (`/firestore.rules`) are deployed to `ai-studio-android-vyora-09b7e2be-39f1-49bc-910d-92eb9b4daa3f`.
- **Firebase Storage is NOT required** (all media uploads route through the signed Worker backend).

## 2. Backblaze B2 Private Storage + Cloudflare Worker CDN (No Credit Card)
- Follow [`backend/cloudflare-r2-worker/CLOUDFLARE_R2_SETUP.md`](./backend/cloudflare-r2-worker/CLOUDFLARE_R2_SETUP.md) to deploy the free Cloudflare Worker connected to a **Private Backblaze B2 bucket** (`vyora-media`).
- Keep `B2_KEY_ID`, `B2_APPLICATION_KEY`, and `ALERT_WEBHOOK_URL` exclusively in Cloudflare Worker Secrets (`npx wrangler secret put ...`), never in the Android APK.
- Once deployed, paste the Worker HTTPS URL into **Admin Dashboard -> Config -> R2 Signed URL Worker** — **no APK rebuild required**.

## 3. Automatic Referral Invite Links
- Links use `https://vyora.app/invite?ref=<CODE>` and `vyora://invite?ref=<CODE>`.

## 4. Optional Live Video Broadcast (Agora)
- Add `AGORA_APP_ID` in AI Studio **Secrets** if you want multi-viewer Agora RTC video streaming alongside Firebase live rooms and chat.
