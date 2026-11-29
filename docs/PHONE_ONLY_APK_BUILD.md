# PROTON 2.0 — Phone-Only APK Build, Permissions & Release Signing Guide

## 1. Phone-Only APK Building (No PC Required)

### Option A: GitHub Actions on Your Phone Browser (Recommended for Realme C53)
1. Push this project to a private GitHub repository using your phone browser or Termux (`git push`).
2. The included `.github/workflows/android.yml` workflow automatically runs tests and builds `PROTON-2.0-debug.apk` (and `PROTON-2.0.apk` when signing secrets are set).
3. Download the generated APK from the GitHub Actions Artifacts tab (or GitHub Releases on version tags like `v1.0.0`) onto your Realme C53 and install it.

### Option B: Termux Directly on Android 15 (ARM64)
1. Install Termux from F-Droid.
2. Run:
   ```bash
   pkg update && pkg upgrade -y
   pkg install openjdk-17 git gradle -y
   ```
3. Clone your repo and build:
   ```bash
   gradle :app:assembleDebug
   ```
4. Output APK path: `app/build/outputs/apk/debug/app-debug.apk`.

## 2. Release APK Signing Instructions
1. Generate an upload keystore (`my-upload-key.jks`) with `keytool -genkeypair -v -keystore my-upload-key.jks -keyalg RSA -keysize 2048 -validity 10000 -alias upload`.
2. Export environment variables securely (never commit passwords to git):
   - `KEYSTORE_PATH=/path/to/my-upload-key.jks`
   - `STORE_PASSWORD=...`
   - `KEY_PASSWORD=...`
3. Build signed release APK/AAB:
   ```bash
   gradle :app:assembleRelease
   gradle :app:bundleRelease
   ```

## 3. Android 15 (Realme C53) Permissions Guide
- `INTERNET` / `ACCESS_NETWORK_STATE`: Normal install-time permissions for delayed Yahoo Finance NSE/BSE charts and authorized streams.
- `RECORD_AUDIO`: Requested only when tapping the Voice Mic button. Never records in the background.
- `SYSTEM_ALERT_WINDOW`: Optional overlay permission requested via system Settings only when enabling the Floating Neural Core bubble.
- `FOREGROUND_SERVICE` & `FOREGROUND_SERVICE_SPECIAL_USE`: Displays a persistent notification with a Stop button whenever the floating bubble is active.
- Zero-permission **Android Photo Picker** (`PickVisualMedia`) is used to import user videos into Reels without broad storage permissions.

## 4. Connecting Live Cloud Services
- **Gemini Live AI**: Accept Firebase Setup in AI Studio (or connect `backend/server.js` with `GEMINI_API_KEY` in server env).
- **Email/SMS OTP & Trial Anti-Reinstall**: Deploy `backend/server.js` + PostgreSQL (`backend/database_schema.sql`) or Firebase Auth.
- **UPI Merchant Payments (`9980536289-1@naviaxis`)**: Register as a verified merchant on an RBI-approved payment aggregator (e.g., Razorpay/Cashfree/PayU), confirm commercial authorization for `9980536289-1@naviaxis`, and set `PAYMENT_WEBHOOK_SECRET` on the backend.
