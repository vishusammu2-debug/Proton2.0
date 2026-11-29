# PROTON 2.0 — Database Structure & Testing Instructions

## 1. On-Device Room Database (`proton_local_db`)
- `chat_messages`: Conversation history, detected primary/secondary language, mixed-language flag, confidence, and offline bookmark flag.
- `saved_notes`: Offline saved AI and trading educational notes.
- `watchlist_symbols`: NSE/BSE symbols saved by the user.
- `paper_positions` & `paper_orders`: Virtual ₹1,00,000 paper trading holdings and order ledger.
- `reels_items`: Authorized public/CC streams and user-imported Photo Picker videos.
- `local_users`: PBKDF2-HMAC-SHA256 salted password hashes, verification status, and preview trial timestamps.
- `upi_orders`: Unique order IDs (`PROTON-...`) and merchant verification status.

## 2. Running Automated Unit & Robolectric Tests
```bash
gradle :app:testDebugUnitTest
```
Includes:
- `ProtonCoreUnitTest`: Tests all 17 Indian languages, Uttara Kannada dialect, Kanglish/Hinglish code-switching, low-confidence clarification, RSI/MACD/EMA/SMA/ATR/Support-Resistance math, PBKDF2 password hashing, input validators, and `PhoneActionRouter`.
- `ExampleRobolectricTest`: Launches `MainActivity`, taps the Floating Neural Core sphere, submits a Uttara Kannada query (`ಎಂಥಾ ಮಾರಾಯ್ರೆ`), and verifies UI rendering.
