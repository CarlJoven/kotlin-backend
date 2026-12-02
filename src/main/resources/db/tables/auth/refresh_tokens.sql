-- Refresh tokens for the cookie-based refresh flow (see AuthService).
-- Only a SHA-256 hash of the cookie value is stored. Tokens are single-use: each refresh
-- revokes the presented row and inserts a new one in the same family, linked via replaced_by.
-- Presenting an already-rotated token after the grace period revokes the whole family.
CREATE TABLE IF NOT EXISTS auth.refresh_tokens (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id BIGINT NOT NULL,
    family_id UUID NOT NULL,
    token_hash TEXT UNIQUE NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ DEFAULT NULL,
    -- Set when the token was rotated (as opposed to revoked by logout or reuse detection).
    replaced_by BIGINT REFERENCES auth.refresh_tokens (id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_user_refresh_tokens FOREIGN KEY (user_id) REFERENCES auth.users (id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_auth_refresh_tokens_family_id ON auth.refresh_tokens (family_id);

CREATE INDEX IF NOT EXISTS idx_auth_refresh_tokens_user_id ON auth.refresh_tokens (user_id);
