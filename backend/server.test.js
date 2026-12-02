const test = require("node:test");
const assert = require("node:assert/strict");
const crypto = require("node:crypto");
const {
  PBKDF2_ITERATIONS,
  hashSecret,
  verifySecret,
  verifyWebhookSignature,
  issueAuthToken,
  verifyAuthToken,
  isValidEmail,
  isAllowedOtpChannel
} = require("./security");

test("verifyWebhookSignature rejects mismatched-length signatures without throwing RangeError", () => {
  const secret = "test-webhook-secret-32-bytes-minimum";
  const body = Buffer.from(JSON.stringify({ orderId: "PROTON-1", status: "CAPTURED" }), "utf8");

  assert.equal(verifyWebhookSignature(body, "short", secret), false);
  assert.equal(verifyWebhookSignature(body, "a".repeat(128), secret), false);
  assert.equal(verifyWebhookSignature(body, "", secret), false);
  assert.equal(verifyWebhookSignature(body, null, secret), false);

  const validSig = crypto.createHmac("sha256", secret).update(body).digest("hex");
  assert.equal(verifyWebhookSignature(body, validSig, secret), true);
});

test("hashSecret enforces >= 100,000 PBKDF2 iterations and verifySecret checks constantly", () => {
  assert.ok(PBKDF2_ITERATIONS >= 100_000);
  const salt = crypto.randomBytes(16).toString("hex");
  const hash = hashSecret("ProtonPass#2026", salt);
  assert.equal(verifySecret("ProtonPass#2026", salt, hash), true);
  assert.equal(verifySecret("WrongPass#2026", salt, hash), false);
  assert.equal(verifySecret("ProtonPass#2026", salt, "not-even-same-length"), false);
});

test("issueAuthToken and verifyAuthToken enforce HMAC integrity and expiry", () => {
  const secret = crypto.randomBytes(32).toString("hex");
  const token = issueAuthToken("usr_123", "user@example.com", secret, 60_000);
  const verified = verifyAuthToken(`Bearer ${token}`, secret);
  assert.deepEqual(verified, { userId: "usr_123", email: "user@example.com" });

  // Tamper payload
  const [payload, sig] = token.split(".");
  const tamperedPayload = Buffer.from(JSON.stringify({ sub: "usr_admin", email: "a@b.c", exp: Date.now() + 60_000 })).toString("base64url");
  assert.equal(verifyAuthToken(`Bearer ${tamperedPayload}.${sig}`, secret), null);
  assert.equal(verifyAuthToken("Bearer invalid", secret), null);

  // Expired token
  const expired = issueAuthToken("usr_123", "user@example.com", secret, -1000);
  assert.equal(verifyAuthToken(`Bearer ${expired}`, secret), null);
});

test("OTP channel and email validation enforce allowlists", () => {
  assert.equal(isValidEmail("customer@proton.in"), true);
  assert.equal(isValidEmail("invalid@@domain"), false);
  assert.equal(isAllowedOtpChannel("email"), true);
  assert.equal(isAllowedOtpChannel("SMS"), true);
  assert.equal(isAllowedOtpChannel("telegram"), false);
});
