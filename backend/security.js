const crypto = require("crypto");

const PBKDF2_ITERATIONS = 100_000;
const PBKDF2_KEYLEN = 32;
const PBKDF2_DIGEST = "sha256";
const ALLOWED_OTP_CHANNELS = new Set(["email", "sms"]);
const EMAIL_REGEX = /^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$/;

function hashSecret(value, salt) {
  return crypto
    .pbkdf2Sync(String(value), String(salt), PBKDF2_ITERATIONS, PBKDF2_KEYLEN, PBKDF2_DIGEST)
    .toString("hex");
}

function verifySecret(value, salt, expectedHex) {
  if (typeof value !== "string" || typeof salt !== "string" || typeof expectedHex !== "string") {
    return false;
  }
  const actualHex = hashSecret(value, salt);
  const actualBuf = Buffer.from(actualHex, "hex");
  const expectedBuf = Buffer.from(expectedHex, "hex");
  if (actualBuf.length === 0 || actualBuf.length !== expectedBuf.length) {
    return false;
  }
  return crypto.timingSafeEqual(actualBuf, expectedBuf);
}

function verifyWebhookSignature(rawPayload, signatureHeader, webhookSecret) {
  if (!webhookSecret || typeof signatureHeader !== "string" || !signatureHeader) {
    return false;
  }
  const cleanSig = signatureHeader.trim();
  const payload = Buffer.isBuffer(rawPayload) ? rawPayload : Buffer.from(String(rawPayload || ""), "utf8");
  const expectedHex = crypto
    .createHmac("sha256", webhookSecret)
    .update(payload)
    .digest("hex");
  const sigBuf = Buffer.from(cleanSig, "utf8");
  const expectedBuf = Buffer.from(expectedHex, "utf8");
  if (sigBuf.length !== expectedBuf.length) {
    return false;
  }
  return crypto.timingSafeEqual(sigBuf, expectedBuf);
}

function issueAuthToken(userId, email, tokenSecret, ttlMs = 24 * 60 * 60 * 1000) {
  const payloadObj = {
    sub: String(userId),
    email: String(email),
    exp: Date.now() + ttlMs
  };
  const payloadB64 = Buffer.from(JSON.stringify(payloadObj), "utf8").toString("base64url");
  const sigB64 = crypto
    .createHmac("sha256", tokenSecret)
    .update(payloadB64)
    .digest("base64url");
  return `${payloadB64}.${sigB64}`;
}

function verifyAuthToken(authHeader, tokenSecret) {
  if (!tokenSecret || typeof authHeader !== "string") return null;
  const match = /^Bearer\s+([A-Za-z0-9_-]+\.[A-Za-z0-9_-]+)$/.exec(authHeader.trim());
  if (!match) return null;
  const [payloadB64, sigB64] = match[1].split(".");
  const expectedSigB64 = crypto
    .createHmac("sha256", tokenSecret)
    .update(payloadB64)
    .digest("base64url");
  const sigBuf = Buffer.from(sigB64, "utf8");
  const expBuf = Buffer.from(expectedSigB64, "utf8");
  if (sigBuf.length !== expBuf.length || !crypto.timingSafeEqual(sigBuf, expBuf)) {
    return null;
  }
  try {
    const parsed = JSON.parse(Buffer.from(payloadB64, "base64url").toString("utf8"));
    if (!parsed || typeof parsed.sub !== "string" || typeof parsed.exp !== "number") {
      return null;
    }
    if (Date.now() > parsed.exp) {
      return null;
    }
    return { userId: parsed.sub, email: String(parsed.email || "") };
  } catch (_err) {
    return null;
  }
}

function isValidEmail(email) {
  return typeof email === "string" && EMAIL_REGEX.test(email.trim());
}

function isAllowedOtpChannel(channel) {
  return typeof channel === "string" && ALLOWED_OTP_CHANNELS.has(channel.trim().toLowerCase());
}

module.exports = {
  PBKDF2_ITERATIONS,
  ALLOWED_OTP_CHANNELS,
  hashSecret,
  verifySecret,
  verifyWebhookSignature,
  issueAuthToken,
  verifyAuthToken,
  isValidEmail,
  isAllowedOtpChannel
};
