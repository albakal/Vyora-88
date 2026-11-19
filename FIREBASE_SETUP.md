# VYORA Cloud & Media Backend Setup

VYORA uses:
1. **Firebase Authentication (Google Sign-In)** + **Cloud Firestore** (named database `ai-studio-android-vyora-09b7e2be-39f1-49bc-910d-92eb9b4daa3f`) in project **`tikto-514706-13d4b`**.
2. **Cardless Media Storage (Choose Either Option in Admin Dashboard -> Config):**
   - **Recommended — Cloudinary Free Tier (Zero Credit Card, Zero Worker Needed):** 25 monthly credits (~25 GB storage/bandwidth, up to 100 MB per video, native MP4 Range `206` streaming & auto-thumbnails). Enter your Cloudinary **Cloud Name** and an **Unsigned Upload Preset** directly in **Admin Dashboard -> Config -> Cloudinary**.
   - **Alternative — S3-Compatible Signer Worker (`backend/cloudflare-r2-worker/`):** Connects to any cardless S3-compatible bucket (such as **Supabase Storage Free Tier** or **Backblaze B2 Private Bucket**) via a free Cloudflare Worker (`worker-single-file.mjs`).

## 1. Automated Firebase Provisioning & Rules
- `app/google-services.json` is provisioned for package **`com.aistudio.vyora.m9x7kp`** (`tikto-514706-13d4b`) with SHA-1 `8B:0B:3F:38:64:F2:4C:D7:E1:DE:4A:4A:56:52:00:08:33:89:43:0D` and SHA-256 `F2:C2:F7:BF:A8:D2:7D:5D:A7:A9:D8:EF:5B:69:C7:44:E4:CC:6B:83:73:F0:45:94:56:B7:3B:BE:E5:6C:51:42`.
- Firestore security rules (`/firestore.rules`) are deployed to `ai-studio-android-vyora-09b7e2be-39f1-49bc-910d-92eb9b4daa3f`.
- **Firebase Storage & Cloudflare R2 are NOT required** (so no credit card or Blaze billing upgrade is needed).

## 2. Optional Live Video Broadcast (Agora)
- Add `AGORA_APP_ID` in AI Studio **Secrets** if you want multi-viewer Agora RTC video streaming alongside Firebase live rooms and chat.
