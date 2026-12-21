-- Email verification and password reset.
-- Additive only: nothing is dropped or rewritten except flagging the accounts that already exist as verified.

ALTER TABLE user_auth ADD COLUMN IF NOT EXISTS email_verified BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE user_auth ADD COLUMN IF NOT EXISTS email_verified_at TIMESTAMP WITH TIME ZONE;

-- Every account that exists when this migration runs (customers and the bootstrap administrator alike)
-- is treated as verified, so nobody who could order yesterday is locked out today.
-- Accounts created afterwards start unverified (the column default).
UPDATE user_auth
SET email_verified = TRUE,
    email_verified_at = COALESCE(email_verified_at, now())
WHERE email_verified = FALSE;

-- Single-use, time-limited tokens e-mailed to users. Only the SHA-256 hash of a token is stored;
-- the raw token exists only in the e-mail that was sent.
CREATE TABLE IF NOT EXISTS email_token (
    id           BIGSERIAL PRIMARY KEY,
    user_id      BIGINT       NOT NULL REFERENCES user_auth (id),
    purpose      VARCHAR(20)  NOT NULL,
    token_hash   VARCHAR(64)  NOT NULL,
    new_email    VARCHAR(254),
    expires_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    used_at      TIMESTAMP WITH TIME ZONE,
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    requested_ip VARCHAR(45),
    CONSTRAINT ck_email_token_purpose CHECK (purpose IN ('VERIFY_EMAIL', 'RESET_PASSWORD', 'CHANGE_EMAIL')),
    CONSTRAINT ck_email_token_change_has_email CHECK (purpose <> 'CHANGE_EMAIL' OR new_email IS NOT NULL)
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_email_token_hash ON email_token (token_hash);
-- resend limits and "latest token" lookups
CREATE INDEX IF NOT EXISTS idx_email_token_user_purpose ON email_token (user_id, purpose, created_at DESC);
-- the clean-up job
CREATE INDEX IF NOT EXISTS idx_email_token_expires ON email_token (expires_at);
