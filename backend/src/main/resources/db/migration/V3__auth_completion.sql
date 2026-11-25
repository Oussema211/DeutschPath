-- =====================================================================================
-- Google sign-in and password reset
-- =====================================================================================

-- Accounts created with Google have no password until the student sets one.
ALTER TABLE users ALTER COLUMN password_hash DROP NOT NULL;

-- Stable Google account id ("sub" claim). Emails can change; the subject never does.
ALTER TABLE users ADD COLUMN google_subject VARCHAR(255);
CREATE UNIQUE INDEX users_google_subject_uq ON users (google_subject) WHERE google_subject IS NOT NULL;

-- Look-ups used by the send cooldown and code verification.
CREATE INDEX IF NOT EXISTS email_verification_tokens_user_type_idx
    ON email_verification_tokens (user_id, token_type, created_at DESC);
