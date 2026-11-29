-- PROTON 2.0 PostgreSQL / SQL Reference Schema
CREATE TABLE users (
    user_id TEXT PRIMARY KEY,
    full_name TEXT NOT NULL,
    email TEXT UNIQUE NOT NULL,
    phone TEXT NOT NULL,
    password_hash TEXT NOT NULL,
    password_salt TEXT NOT NULL,
    email_verified BOOLEAN NOT NULL DEFAULT FALSE,
    phone_verified BOOLEAN NOT NULL DEFAULT FALSE,
    device_fingerprint_hash TEXT,
    trial_start_ms BIGINT NOT NULL,
    trial_expiry_ms BIGINT NOT NULL,
    premium_active BOOLEAN NOT NULL DEFAULT FALSE,
    premium_expiry_ms BIGINT,
    created_at_ms BIGINT NOT NULL
);

CREATE TABLE otp_challenges (
    challenge_id TEXT PRIMARY KEY,
    user_id TEXT NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    channel TEXT NOT NULL CHECK (channel IN ('EMAIL', 'SMS')),
    otp_hash TEXT NOT NULL,
    otp_salt TEXT NOT NULL,
    attempts INT NOT NULL DEFAULT 0,
    expires_at_ms BIGINT NOT NULL,
    created_at_ms BIGINT NOT NULL
);

CREATE TABLE upi_orders (
    order_id TEXT PRIMARY KEY,
    user_id TEXT NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    beneficiary_upi_id TEXT NOT NULL,
    amount_inr INT NOT NULL CHECK (amount_inr = 5),
    duration_months INT NOT NULL CHECK (duration_months = 6),
    gateway_reference_id TEXT,
    status TEXT NOT NULL CHECK (status IN ('PENDING', 'CONFIRMED', 'FAILED')),
    created_at_ms BIGINT NOT NULL
);
