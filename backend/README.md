# PROTON 2.0 Secure Reference Backend

## Setup
```bash
cd backend
npm install
export GEMINI_API_KEY="your_server_side_gemini_key"
export PAYMENT_WEBHOOK_SECRET="your_payment_gateway_webhook_secret"
export VERIFIED_MERCHANT_UPI="your_verified_merchant_vpa"
npm start
```

## Implemented Security Safeguards
- Private secrets (`GEMINI_API_KEY`, `PAYMENT_WEBHOOK_SECRET`) remain strictly on the server via `process.env` and are never embedded in the APK.
- Helmet security headers and per-IP rate limiting (`30 req/min`).
- PBKDF2-HMAC-SHA256 salted hashing for passwords and OTP challenges.
- Server-side 1-month trial timestamps (`trial_start_ms`, `trial_expiry_ms`) with optional device fingerprint hash to prevent reinstall resets.
- HMAC-SHA256 webhook signature verification for UPI payments (`₹5` / `6 months`) before activating Premium.
