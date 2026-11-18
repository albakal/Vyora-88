# VYORA Firebase Backend Setup (`android-f945b`)

VYORA is configured for Firebase project **`android-f945b`** with package **`com.aistudio.vyora.kxpvqr`**, **Cloud Firestore** (`(default)` database), **Firebase Authentication (Google Sign-In)**, and **Firebase Storage** (`android-f945b.firebasestorage.app`).

## 1. Register Debug & Release SHA-1 / SHA-256 Fingerprints (Required for Google Sign-In)
In [Firebase Console (`android-f945b`)](https://console.firebase.google.com/project/android-f945b/settings/general):
1. Select the Android app **`com.aistudio.vyora.kxpvqr`**.
2. Under **SHA certificate fingerprints**, add the AI Studio debug keystore fingerprints:
   - **SHA-1:** `8B:0B:3F:38:64:F2:4C:D7:E1:DE:4A:4A:56:52:00:08:33:89:43:0D`
   - **SHA-256:** `F2:C2:F7:BF:A8:D2:7D:5D:A7:A9:D8:EF:5B:69:C7:44:E4:CC:6B:83:73:F0:45:94:56:B7:3B:BE:E5:6C:51:42`
3. Ensure **Google** is enabled under **Authentication → Sign-in method**.

## 2. Publish Firestore & Storage Security Rules
1. Open **Firestore Database** in `android-f945b`, create the **`(default)`** database if not already created, open the **Rules** tab, paste `/firestore.rules`, and click **Publish**.
2. Open **Storage** in `android-f945b`, click **Get Started** if needed, open the **Rules** tab, paste `/storage.rules`, and click **Publish**.

## 3. Automatic Referral Invite Links
- Links use `https://vyora.app/invite?ref=<CODE>` and `vyora://invite?ref=<CODE>`.
- Tapping an invite link automatically captures `?ref=` and attributes the invited friend upon Google Sign-In.

## 4. Optional Live Video Broadcast (Agora)
- Add `AGORA_APP_ID` in AI Studio **Secrets** (or GitHub Repository Secrets) if you want multi-viewer Agora RTC video streaming alongside Firebase live rooms and chat.

## 5. GitHub Actions APK Build (`build-apk.yml`)
- Copy the contents of `app/google-services.json` to GitHub Repository Secrets (`GOOGLE_SERVICES_JSON`) or commit `app/google-services.json` in your repo.
- On push to `main` or `master`, `.github/workflows/build-apk.yml` builds the APK and publishes it under GitHub Releases (`vyora-latest/VYORA.apk`).
