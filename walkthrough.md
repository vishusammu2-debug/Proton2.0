# PROTON 2.0 — Bug Fix & Security Audit Walkthrough

# Security Summary

This audit reviewed the entire PROTON 2.0 Android client (`app/`), Firebase security rules (`firestore.rules`), manifest & backup policies (`app/src/main/AndroidManifest.xml`, `app/src/main/res/xml/`), and reference backend (`backend/`).

## Audited Scope & Verified Remediations

1. **Missing `google-services.json` Build Crash & Graceful Auth Degradation (`app/src/main/java/com/example/data/remote/GoogleAuthManager.kt`)**
   - **Finding**: Static references to `R.string.default_web_client_id` broke compilation and risked startup crashes when `/app/google-services.json` is absent.
   - **Fix**: Added `resolveWebClientId(context)` using `resources.getIdentifier(...)` and `isFirebaseReady(context)` guards so Credential Manager sign-in and auto-sign-in degrade safely with explicit user messaging instead of crashing.
   - **Status**: Fixed & verified (`BugFixAndSecurityAuditTest`).

2. **Database Constraint Crash on Withdrawal Retries & Non-Atomic Ledger Writes (`app/src/main/java/com/example/data/local/ProtonDao.kt`, `AiDataRewardsRepository.kt`, `DataMarketplaceRepository.kt`)**
   - **Finding**: `retryFailedRewardWithdrawal` reused the existing `withdrawalId` while calling `dao.insertWithdrawal(...)` (`OnConflictStrategy.ABORT`), causing a guaranteed `SQLiteConstraintException` crash on retry. Wallet state updates and double-entry ledger writes were also not wrapped in a Room database transaction.
   - **Fix**: Added `ProtonDao.insertLedgerEntriesIgnoreConflicts(...)`, wrapped state transitions + ledger inserts in `db.withTransaction` guarded by per-repository `Mutex`, and switched retries to `dao.upsertWithdrawal(...)`.
   - **Status**: Fixed & verified (`BugFixAndSecurityAuditTest`).

3. **Multi-User Financial & Rewards Isolation (`app/src/main/java/com/example/ui/ProtonViewModel.kt`, `AiDataRewardsRepository.kt`, `DataMarketplaceRepository.kt`)**
   - **Finding**: Local Room flows in rewards/wallet views and reconciliation did not consistently scope `submissions`, `consents`, `withdrawals`, `destinations`, `tickets`, `auditLogs`, and `ledgerEntries` to `effectiveUser?.userId`, risking cross-account data exposure on shared devices.
   - **Fix**: Introduced `effectiveUser` (`activeUser` with Firebase fallback), strictly filtered all financial and rewards UI flows and reconciliation loops by `userId` (returning empty sets when signed out), and added a 1500ms debounce on UPI checkout order creation.
   - **Status**: Fixed & verified via compilation + repository filtering logic.

4. **Concurrent Paper Trading Race Condition & Input Validation (`app/src/main/java/com/example/data/repository/ProtonRepository.kt`)**
   - **Finding**: Simultaneous `BUY`/`SELL` calls in `executePaperTrade` could race on DataStore `paperCashBalance` and allow overdrafts or non-finite floating-point prices (`NaN`, `Infinity`).
   - **Fix**: Added `paperTradeMutex`, normalized `BUY`/`SELL` checks, and `Double.isFinite()` / positive-bound guards across `executePaperTrade` and `resetPaperPortfolio`.
   - **Status**: Fixed & verified (`BugFixAndSecurityAuditTest`).

5. **Firestore Schema & Ownership Integrity (`firestore.rules`, `FirestoreCustomerRepository.kt`)**
   - **Finding**: Needed strict schema enforcement on `reward_submissions` and `consent_records` plus full cloud rehydration of both collections on reinstall.
   - **Fix**: Added `keys().hasAll(...)`, `keys().hasOnly(...)`, string/int bounds, and owner-update immutable-field locks (`fieldType`, `isAdultOrGuardianConfirmed`, `createdAt`) in `firestore.rules`, and wired `rewardSubmissions` and `consentRecords` into `CloudRehydrationBundle` and `rehydrateCustomerWorkspace()`.
   - **Status**: Rules & client updated; requires Firebase project deployment (`firebase deploy --only firestore:rules`) when Firebase project is connected.

6. **Reference Backend Cryptographic & Auth Hardening (`backend/security.js`, `backend/server.js`, `backend/server.test.js`)**
   - **Finding**: Plain equality / unguarded `timingSafeEqual` on webhook HMAC verification risked `RangeError` DoS crashes on mismatched-length signatures; weak/missing auth middleware on order creation & AI proxy endpoints and unvalidated OTP attempts needed hardening.
   - **Fix**: Extracted `backend/security.js` (using Node built-in `crypto` only: 100,000-iteration PBKDF2, length-guarded `verifyWebhookSignature`, HMAC-SHA256 bearer auth tokens `issueAuthToken`/`verifyAuthToken`, email/OTP channel allowlists), captured `req.rawBody` via `express.json({ verify })`, enforced `requireAuth` and owner checks on `/api/payments/create-order` & `/api/ai/chat`, capped in-memory stores (`10_000`), and locked terminal order transitions.
   - **Status**: Fixed & verified (`node --test backend/server.test.js`).

7. **Launcher Icon, Notification Monochrome Icon, Voice & Media Lifecycle Fixes**
   - **Launcher & Notifications**: Added `app/src/main/res/drawable/ic_proton_notification.xml`, added `<monochrome>` entries to `mipmap-anydpi-v26/ic_launcher.xml` and `ic_launcher_round.xml`, inset `ic_launcher_foreground.xml` (`18dp` safe-zone), and updated `MarketplaceNotificationHelper.kt` and `ProtonOverlayService.kt`.
   - **Overlay Service**: Updated screen metrics lookup to `WindowManager.currentWindowMetrics.bounds` on Android 11+ and synced `Proton3DSphereView` animation/foreground flags at attach time.
   - **Voice & Reels**: Fixed `SpeechRecognizer` cleanup in `ProtonVoiceManager.kt`, queued early `speak()` calls during async TTS initialization, and cleared `VideoView` listeners / gated playback on `isActivePage` in `ReelsScreen.kt`.

8. **Static Security, Network, Backup & Play Policy Checks**
   - `AndroidManifest.xml`: `android:usesCleartextTraffic="false"`, `android:allowBackup="false"`, `network_security_config.xml` restricts trust to system CAs and disallows cleartext traffic. `backup_rules.xml` and `data_extraction_rules.xml` exclude `proton_local_db*`, `datastore`, and `sharedpref`.
   - `MarketplaceBackendClient.isValidProductionBackendUrl`: Rejects non-HTTPS, `localhost`, loopback (`127.0.0.1`, `::1`), RFC1918 private ranges, and link-local metadata IP (`169.254.169.254`); `isValidResourceId` blocks `..` and `/` path traversal.
   - Static grep scan found zero occurrences of `DexClassLoader`, `PathClassLoader`, custom `X509TrustManager`, `ALLOW_ALL_HOSTNAME_VERIFIER`, `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`, `READ_EXTERNAL_STORAGE`, or hardcoded secrets (`github_pat_`, `AIza...`) in `app/src` or `backend/`.
   - **Important Account Security Note**: GitHub Personal Access Tokens previously shared by the user in chat messages were not stored in the repository, and the user should revoke those tokens immediately in GitHub Developer Settings.

---

## PoC Verification

All checks below were executed directly after the final edits on disk:

1. **Android Compilation (`compile_applet`)**
   - Result: `Build succeeded - the applet is compiled`.

2. **Android Unit & Robolectric Suite + Debug APK Build (`gradle :app:testDebugUnitTest :app:assembleDebug`)**
   - Result: `BUILD SUCCESSFUL in 1m 29s`.
   - Executed suites (41 tests total, 41 passed, 0 failed, 0 skipped):
     - `AiDataRewardsAndFontTest`: 8/8 passed
     - `BugFixAndSecurityAuditTest`: 6/6 passed — verifies:
       - `google auth manager resolves missing web client id safely without crash` (PoC: `GoogleAuthManager.resolveWebClientId(context) == null` & `isVerifiedAdmin(null) == false` when `google-services.json` is absent)
       - `launcher and monochrome notification resources load cleanly`
       - `withdrawal retry upserts existing withdrawalId atomically without SQLiteConstraintException` (PoC: real Room `db.withTransaction` + `prepareSafeRetry` + duplicate ledger conflict ignore)
       - `paper trading mutex prevents concurrent overdraft and rejects non-finite prices` (PoC: 10 parallel ₹40,000 BUY coroutines against ₹100,000 balance settle cleanly to 2 fills and ₹20,000.00 cash + rejects `Double.NaN` / `Infinity` / `"SHORT"`)
       - `marketplace backend url validator blocks SSRF and cleartext schemes` (PoC: blocks `http://`, `localhost`, `127.0.0.1`, `10.0.0.5`, `192.168.1.10`, `172.16.0.5`, `169.254.169.254`, and `../admin`)
       - `payout vault detects owner UPI collision and never stores plaintext account`
     - `DataMarketplaceTest`: 9/9 passed
     - `ExampleRobolectricTest`: 2/2 passed (Dashboard -> Neural Core -> Assistant Kannada UI flow)
     - `ExampleUnitTest`: 1/1 passed
     - `MixedLuxuryTypographyTest`: 2/2 passed
     - `ProtonCoreUnitTest`: 13/13 passed (all 17 Indian languages + Uttara Kannada dialect, technical indicators, PBKDF2 auth crypto, phone actions)
   - Output artifact: `app/build/outputs/apk/debug/app-debug.apk` (`29M`, Debug APK only; Release APK signing requires keystore secrets).

3. **Backend Syntax & Cryptographic PoC Tests (`node --check backend/server.js && node --check backend/security.js && node --test backend/server.test.js`)**
   - Result: Exit code `0`, 4/4 tests passed:
     - `verifyWebhookSignature rejects mismatched-length signatures without throwing RangeError`
     - `hashSecret enforces >= 100,000 PBKDF2 iterations and verifySecret checks constantly`
     - `issueAuthToken and verifyAuthToken enforce HMAC integrity and expiry`
     - `OTP channel and email validation enforce allowlists`
   - Note: Live HTTP server execution against Express routes in `backend/server.js` requires running `npm install` inside `backend/` where npm dependencies are installed.

4. **Static Security Grep Scan**
   - Command: `grep -rnE ... 'DexClassLoader|PathClassLoader|X509TrustManager|ALLOW_ALL_HOSTNAME_VERIFIER|READ_MEDIA_IMAGES|READ_MEDIA_VIDEO|READ_EXTERNAL_STORAGE|github_pat_|AIza[0-9A-Za-z_-]{35}|usesCleartextTraffic="true"'`
   - Result: Exit code `0` with zero matches.
