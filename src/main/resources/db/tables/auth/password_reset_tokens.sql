-- One-time tokens for the forgot-password flow (see PasswordResetService).
-- Only a SHA-256 hash of the emailed token is stored. A token is single-use (used_at) and
-- short-lived (expires_at); requesting a new one invalidates the user's outstanding tokens.
CREATE TABLE IF NOT EXISTS auth.password_reset_tokens (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id BIGINT NOT NULL,
    token_hash TEXT UNIQUE NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    used_at TIMESTAMPTZ DEFAULT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_user_password_reset_tokens FOREIGN KEY (user_id) REFERENCES auth.users (id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_auth_password_reset_tokens_user_id ON auth.password_reset_tokens (user_id);
