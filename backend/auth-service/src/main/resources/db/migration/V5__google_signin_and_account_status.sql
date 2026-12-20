-- Sign in with Google and account lifecycle. Additive: existing users stay LOCAL/ACTIVE with their passwords.

ALTER TABLE user_auth
    ADD COLUMN auth_provider VARCHAR(10) NOT NULL DEFAULT 'LOCAL',
    ADD COLUMN google_subject VARCHAR(64),
    ADD COLUMN avatar_url VARCHAR(1000),
    ADD COLUMN status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
    ADD COLUMN deactivated_at TIMESTAMP WITH TIME ZONE,
    ADD COLUMN last_login_at TIMESTAMP WITH TIME ZONE,
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

-- Google-only accounts have no password until the user sets one.
ALTER TABLE user_auth ALTER COLUMN password DROP NOT NULL;

ALTER TABLE user_auth ADD CONSTRAINT chk_user_auth_provider CHECK (auth_provider IN ('LOCAL', 'GOOGLE'));
ALTER TABLE user_auth ADD CONSTRAINT chk_user_auth_status CHECK (status IN ('ACTIVE', 'DEACTIVATED'));
-- A local account must always have a password; only Google accounts may lack one.
ALTER TABLE user_auth ADD CONSTRAINT chk_user_auth_password
    CHECK (password IS NOT NULL OR auth_provider = 'GOOGLE');

CREATE UNIQUE INDEX uq_user_auth_google_subject ON user_auth (google_subject) WHERE google_subject IS NOT NULL;
CREATE INDEX idx_user_auth_status ON user_auth (status);
