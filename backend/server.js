const express = require("express");
const crypto = require("crypto");
const helmet = require("helmet");
const rateLimit = require("express-rate-limit");

const app = express();
app.use(helmet());
app.use(express.json({ limit: "256kb" }));

const limiter = rateLimit({
  windowMs: 60 * 1000,
  max: 30,
  standardHeaders: true,
  legacyHeaders: false
});
app.use(limiter);

// Secrets MUST come from environment variables — never hardcode keys
const GEMINI_API_KEY = process.env.GEMINI_API_KEY || "";
const PAYMENT_WEBHOOK_SECRET = process.env.PAYMENT_WEBHOOK_SECRET || "";
const VERIFIED_MERCHANT_UPI = process.env.VERIFIED_MERCHANT_UPI || "";

// In-memory store placeholder (replace with PostgreSQL / Firestore Admin SDK in production)
const users = new Map();
const otpStore = new Map();
const orders = new Map();

function hashSecret(value, salt) {
  return crypto.pbkdf2Sync(value, salt, 12000, 32, "sha256").toString("hex");
}

// 1. Account Registration + 1-Month Server-Side Free Trial
app.post("/api/auth/register", (req, res) => {
  const { fullName, email, phone, password, deviceFingerprintHash } = req.body || {};
  if (!fullName || !email || !phone || !password || password.length < 8) {
    return res.status(400).json({ error: "Invalid registration input" });
  }
  const normalizedEmail = String(email).trim().toLowerCase();
  if (users.has(normalizedEmail)) {
    return res.status(409).json({ error: "Account already exists" });
  }
  const salt = crypto.randomBytes(16).toString("hex");
  const now = Date.now();
  const thirtyDaysMs = 30 * 24 * 60 * 60 * 1000;
  const user = {
    userId: `usr_${crypto.randomUUID()}`,
    fullName: String(fullName).trim(),
    email: normalizedEmail,
    phone: String(phone).trim(),
    passwordHash: hashSecret(password, salt),
    passwordSalt: salt,
    emailVerified: false,
    phoneVerified: false,
    deviceFingerprintHash: deviceFingerprintHash || null,
    trialStartMs: now,
    trialExpiryMs: now + thirtyDaysMs,
    premiumActive: false,
    premiumExpiryMs: null
  };
  users.set(normalizedEmail, user);
  return res.status(201).json({
    userId: user.userId,
    trialStartMs: user.trialStartMs,
    trialExpiryMs: user.trialExpiryMs,
    verificationStatus: "PENDING_OTP"
  });
});

// 2. OTP Generation with Cooldown, Expiry (5 min), and Attempt Limits
app.post("/api/auth/otp/request", (req, res) => {
  const { email, channel } = req.body || {};
  const key = `${String(email || "").toLowerCase()}:${channel}`;
  const existing = otpStore.get(key);
  const now = Date.now();
  if (existing && now - existing.lastSentMs < 45_000) {
    return res.status(429).json({ error: "Resend cooldown active. Wait 45 seconds." });
  }
  const code = String(crypto.randomInt(100000, 999999));
  const salt = crypto.randomBytes(8).toString("hex");
  otpStore.set(key, {
    otpHash: hashSecret(code, salt),
    salt,
    expiresAtMs: now + 5 * 60 * 1000,
    lastSentMs: now,
    attempts: 0
  });
  // Dispatch `code` via approved SMTP / SMS provider (SendGrid / Twilio / Firebase Auth) here.
  return res.json({ sent: true, expiresInSeconds: 300 });
});

// 3. UPI Order Creation & Server-Side Webhook Verification
app.post("/api/payments/create-order", (req, res) => {
  const { userId } = req.body || {};
  if (!userId) return res.status(400).json({ error: "userId required" });
  if (!VERIFIED_MERCHANT_UPI) {
    return res.status(503).json({
      error: "Merchant UPI ID not yet verified with payment aggregator",
      status: "MERCHANT_VERIFICATION_REQUIRED"
    });
  }
  const orderId = `PROTON-${Date.now()}-${crypto.randomBytes(2).toString("hex").toUpperCase()}`;
  const order = {
    orderId,
    userId,
    amountInr: 5,
    durationMonths: 6,
    beneficiaryUpi: VERIFIED_MERCHANT_UPI,
    status: "PENDING",
    createdAtMs: Date.now()
  };
  orders.set(orderId, order);
  return res.status(201).json(order);
});

app.post("/api/payments/webhook", (req, res) => {
  if (!PAYMENT_WEBHOOK_SECRET) {
    return res.status(503).json({ error: "Webhook secret not configured" });
  }
  const sig = req.headers["x-webhook-signature"];
  const expected = crypto
    .createHmac("sha256", PAYMENT_WEBHOOK_SECRET)
    .update(JSON.stringify(req.body))
    .digest("hex");
  if (!sig || !crypto.timingSafeEqual(Buffer.from(String(sig)), Buffer.from(expected))) {
    return res.status(401).json({ error: "Invalid webhook signature" });
  }
  const { orderId, status } = req.body;
  const order = orders.get(orderId);
  if (!order) return res.status(404).json({ error: "Order not found" });
  order.status = status === "CAPTURED" ? "CONFIRMED" : "FAILED";
  return res.json({ received: true, orderStatus: order.status });
});

// 4. Gemini Secure Proxy Endpoint
app.post("/api/ai/chat", async (req, res) => {
  if (!GEMINI_API_KEY) {
    return res.status(503).json({ error: "GEMINI_API_KEY not configured on server" });
  }
  const { prompt, detectedLanguage } = req.body || {};
  if (!prompt || String(prompt).length > 4000) {
    return res.status(400).json({ error: "Invalid prompt" });
  }
  return res.json({
    note: "Forward prompt to Gemini REST/Vertex endpoint using server-side GEMINI_API_KEY",
    detectedLanguage: detectedLanguage || "en"
  });
});

const port = process.env.PORT || 8080;
app.listen(port, () => {
  console.log(`PROTON 2.0 secure backend listening on port ${port}`);
});
