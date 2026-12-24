-- Addresses an account used to have. Orders, carts and payments are keyed by email in other services, so if anyone
-- could register an address after its owner moved away from it, they would see that person's old orders (name, phone,
-- delivery address). A released address stays reserved for the account that had it.

CREATE TABLE released_email (
    email       VARCHAR(254) PRIMARY KEY,
    user_id     BIGINT NOT NULL REFERENCES user_auth (id),
    released_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);
CREATE INDEX idx_released_email_user ON released_email (user_id);

-- Changes confirmed before this table existed, from the audit trail ("old -> new"). Addresses somebody has since
-- registered are left alone.
INSERT INTO released_email (email, user_id, released_at)
SELECT DISTINCT ON (lower(split_part(a.details, ' -> ', 1)))
       lower(split_part(a.details, ' -> ', 1)), a.user_id, a.created_at
FROM user_audit a
WHERE a.action = 'EMAIL_CHANGED'
  AND a.details LIKE '% -> %'
  AND length(split_part(a.details, ' -> ', 1)) BETWEEN 3 AND 254
  AND NOT EXISTS (SELECT 1 FROM user_auth u WHERE lower(u.email) = lower(split_part(a.details, ' -> ', 1)))
ORDER BY lower(split_part(a.details, ' -> ', 1)), a.created_at DESC;

-- ending all of one user's sessions looks them up by user (deleting expired ones already has its index)
CREATE INDEX IF NOT EXISTS idx_refresh_tokens_user ON refresh_tokens (user_id);
