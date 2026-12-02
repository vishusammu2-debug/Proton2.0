const express = require("express");
const crypto = require("crypto");
const helmet = require("helmet");
const rateLimit = require("express-rate-limit");
const {
  hashSecret,
  verifySecret,
  verifyWebhookSignature,
  issueAuthToken,
  verifyAuthToken,
  isValidEmail,
  isAllowedOtpChannel
} = require("./security");

const app = express();
app.use(helmet());
app.use(
  express.json({
    limit: "256kb",
    verify: (req, _res, buf) => {
      req.rawBody = buf;
    }
  })
);

const limiter = rateLimit({
  windowMs: 60 * 1000,
  max: 30,
  standardHeaders: true,
  legacyHeaders: false
});
app.use(limiter);

// Secrets MUST come from environment variables — never hardcode static keys
const GEMINI_API_KEY = process.env.GEMINI_API_KEY || "";
const PAYMENT_WEBHOOK_SECRET = process.env.PAYMENT_WEBHOOK_SECRET || "";
const VERIFIED_MERCHANT_UPI = process.env.VERIFIED_MERCHANT_UPI || "";
const AUTH_TOKEN_SECRET = process.env.AUTH_TOKEN_SECRET || crypto.randomBytes(32).toString("hex");

const MAX_STORE_ENTRIES = 10_000;

// In-memory store placeholder (replace with PostgreSQL / Firestore Admin SDK in production)
const users = new Map();
const otpStore = new Map();
const orders = new Map();

function enforceStoreCapacity(map) {
  if (map.size >= MAX_STORE_ENTRIES) {
    const oldestKey = map.keys().next().value;
    if (oldestKey !== undefined) {
      map.delete(oldestKey);
    }
  }
}

function requireAuth(req, res, next) {
  const session = verifyAuthToken(req.headers.authorization, AUTH_TOKEN_SECRET);
  if (!session) {
    return res.status(401).json({ error: "Valid Bearer authentication token required" });
  }
  req.authUser = session;
  return next();
}

// 1. Account Registration + Login + 1-Month Server-Side Free Trial
app.post("/api/auth/register", (req, res) => {
  const { fullName, email, phone, password, deviceFingerprintHash } = req.body || {};
  if (
    typeof fullName !== "string" ||
    fullName.trim().length < 2 ||
    !isValidEmail(email) ||
    typeof phone !== "string" ||
    phone.trim().length < 8 ||
    typeof password !== "string" ||
    password.length < 8
  ) {
    return res.status(400).json({ error: "Invalid registration input" });
  }
  const normalizedEmail = email.trim().toLowerCase();
  if (users.has(normalizedEmail)) {
    return res.status(409).json({ error: "Account already exists" });
  }
  enforceStoreCapacity(users);
  const salt = crypto.randomBytes(16).toString("hex");
  const now = Date.now();
  const thirtyDaysMs = 30 * 24 * 60 * 60 * 1000;
  const user = {
    userId: `usr_${crypto.randomUUID()}`,
    fullName: fullName.trim().slice(0, 120),
    email: normalizedEmail,
    phone: phone.trim().slice(0, 32),
    passwordHash: hashSecret(password, salt),
    passwordSalt: salt,
    emailVerified: false,
    phoneVerified: false,
    deviceFingerprintHash: typeof deviceFingerprintHash === "string" ? deviceFingerprintHash.slice(0, 128) : null,
    trialStartMs: now,
    trialExpiryMs: now + thirtyDaysMs,
    premiumActive: false,
    premiumExpiryMs: null
  };
  users.set(normalizedEmail, user);
  const token = issueAuthToken(user.userId, user.email, AUTH_TOKEN_SECRET);
  return res.status(201).json({
    userId: user.userId,
    token,
    trialStartMs: user.trialStartMs,
    trialExpiryMs: user.trialExpiryMs,
    verificationStatus: "PENDING_OTP"
  });
});

app.post("/api/auth/login", (req, res) => {
  const { email, password } = req.body || {};
  if (!isValidEmail(email) || typeof password !== "string" || !password) {
    return res.status(400).json({ error: "Valid email and password required" });
  }
  const normalizedEmail = email.trim().toLowerCase();
  const user = users.get(normalizedEmail);
  if (!user || !verifySecret(password, user.passwordSalt, user.passwordHash)) {
    return res.status(401).json({ error: "Invalid credentials" });
  }
  const token = issueAuthToken(user.userId, user.email, AUTH_TOKEN_SECRET);
  return res.json({
    userId: user.userId,
    token,
    emailVerified: user.emailVerified,
    phoneVerified: user.phoneVerified,
    premiumActive: user.premiumActive
  });
});

// 2. OTP Generation & Constant-Time Verification with Cooldown, Expiry (5 min), and Attempt Limits
app.post("/api/auth/otp/request", (req, res) => {
  const { email, channel } = req.body || {};
  if (!isValidEmail(email) || !isAllowedOtpChannel(channel)) {
    return res.status(400).json({ error: "Valid email and supported channel (email/sms) required" });
  }
  const normalizedEmail = email.trim().toLowerCase();
  const normalizedChannel = channel.trim().toLowerCase();
  const key = `${normalizedEmail}:${normalizedChannel}`;
  const existing = otpStore.get(key);
  const now = Date.now();
  if (existing && now - existing.lastSentMs < 45_000) {
    return res.status(429).json({ error: "Resend cooldown active. Wait 45 seconds." });
  }
  enforceStoreCapacity(otpStore);
  const code = String(crypto.randomInt(100000, 999999));
  const salt = crypto.randomBytes(16).toString("hex");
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

app.post("/api/auth/otp/verify", (req, res) => {
  const { email, channel, code } = req.body || {};
  if (!isValidEmail(email) || !isAllowedOtpChannel(channel) || typeof code !== "string" || !/^\d{6}$/.test(code.trim())) {
    return res.status(400).json({ error: "Valid email, channel, and 6-digit OTP code required" });
  }
  const normalizedEmail = email.trim().toLowerCase();
  const normalizedChannel = channel.trim().toLowerCase();
  const key = `${normalizedEmail}:${normalizedChannel}`;
  const record = otpStore.get(key);
  if (!record) {
    return res.status(404).json({ error: "No active OTP request found" });
  }
  const now = Date.now();
  if (now > record.expiresAtMs) {
    otpStore.delete(key);
    return res.status(410).json({ error: "OTP expired. Request a fresh code." });
  }
  if (record.attempts >= 3) {
    return res.status(429).json({ error: "Maximum OTP verification attempts exceeded" });
  }
  record.attempts += 1;
  if (!verifySecret(code.trim(), record.salt, record.otpHash)) {
    return res.status(401).json({ error: "Invalid OTP code", attemptsRemaining: Math.max(0, 3 - record.attempts) });
  }
  otpStore.delete(key);
  const user = users.get(normalizedEmail);
  if (user) {
    if (normalizedChannel === "email") user.emailVerified = true;
    if (normalizedChannel === "sms") user.phoneVerified = true;
  }
  return res.json({ verified: true, channel: normalizedChannel });
});

// 3. Authenticated UPI Order Creation & Server-Side Webhook Verification
app.post("/api/payments/create-order", requireAuth, (req, res) => {
  const { userId } = req.body || {};
  if (userId && userId !== req.authUser.userId) {
    return res.status(403).json({ error: "Forbidden: cannot create orders for another account" });
  }
  if (!VERIFIED_MERCHANT_UPI) {
    return res.status(503).json({
      error: "Merchant UPI ID not yet verified with payment aggregator",
      status: "MERCHANT_VERIFICATION_REQUIRED"
    });
  }
  enforceStoreCapacity(orders);
  const orderId = `PROTON-${Date.now()}-${crypto.randomBytes(4).toString("hex").toUpperCase()}`;
  const order = {
    orderId,
    userId: req.authUser.userId,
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
  const rawPayload = req.rawBody || Buffer.from(JSON.stringify(req.body || {}), "utf8");
  if (!verifyWebhookSignature(rawPayload, sig, PAYMENT_WEBHOOK_SECRET)) {
    return res.status(401).json({ error: "Invalid webhook signature" });
  }
  const { orderId, status } = req.body || {};
  if (typeof orderId !== "string" || typeof status !== "string") {
    return res.status(400).json({ error: "Invalid webhook payload" });
  }
  const order = orders.get(orderId);
  if (!order) return res.status(404).json({ error: "Order not found" });

  // Terminal-state lock: prevent replay/downgrade of finalized orders
  if (order.status === "CONFIRMED" || order.status === "FAILED") {
    return res.json({ received: true, orderStatus: order.status, alreadyFinalized: true });
  }
  if (status !== "CAPTURED" && status !== "FAILED") {
    return res.status(400).json({ error: "Unsupported payment status" });
  }
  order.status = status === "CAPTURED" ? "CONFIRMED" : "FAILED";
  return res.json({ received: true, orderStatus: order.status });
});

// 4. Authenticated Gemini Secure Proxy Endpoint
app.post("/api/ai/chat", requireAuth, async (req, res) => {
  if (!GEMINI_API_KEY) {
    return res.status(503).json({ error: "GEMINI_API_KEY not configured on server" });
  }
  const { prompt, detectedLanguage } = req.body || {};
  if (typeof prompt !== "string" || prompt.trim().length === 0 || prompt.length > 4000) {
    return res.status(400).json({ error: "Invalid prompt" });
  }
  return res.json({
    note: "Forward prompt to Gemini REST/Vertex endpoint using server-side GEMINI_API_KEY",
    userId: req.authUser.userId,
    detectedLanguage: typeof detectedLanguage === "string" ? detectedLanguage.slice(0, 16) : "en"
  });
});

if (require.main === module) {
  const port = process.env.PORT || 8080;
  app.listen(port, () => {
    console.log(`PROTON 2.0 secure backend listening on port ${port}`);
  });
}

module.exports = { app, requireAuth, users, otpStore, orders };
