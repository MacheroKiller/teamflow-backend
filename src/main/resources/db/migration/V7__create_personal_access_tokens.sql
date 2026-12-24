-- The token itself is never stored: only its hash, and its last characters so
-- that its owner can tell it apart.
CREATE TABLE personal_access_tokens (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
    name VARCHAR(60) NOT NULL,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    last_characters VARCHAR(4) NOT NULL,
    scope VARCHAR(20) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at TIMESTAMPTZ NOT NULL,
    last_used_at TIMESTAMPTZ,
    revoked_at TIMESTAMPTZ,
    CONSTRAINT chk_personal_access_token_scope CHECK (scope IN ('READ', 'READ_WRITE'))
);

CREATE INDEX idx_personal_access_tokens_user_id ON personal_access_tokens (user_id);
