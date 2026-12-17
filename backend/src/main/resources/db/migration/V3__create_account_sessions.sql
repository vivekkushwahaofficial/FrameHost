
-- Store authenticated sessions for registered accounts.
CREATE TABLE account_sessions (

    -- Unique identifier for each session.
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    -- Associate the session with a registered account.
    account_id UUID NOT NULL,

    -- Store SHA-256 hash of the session token, never the raw token.
    token_hash VARCHAR(64) NOT NULL UNIQUE,

    -- Session expiration timestamp.
    expires_at TIMESTAMPTZ NOT NULL,

    -- Set when the user logs out or the session is revoked.
    revoked_at TIMESTAMPTZ,

    -- Track the last successful session activity.
    last_used_at TIMESTAMPTZ,

    -- Session creation timestamp.
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    -- Ensure the associated account exists.
    CONSTRAINT fk_account_sessions_account
        FOREIGN KEY (account_id)
        REFERENCES user_accounts(id)
        ON DELETE CASCADE,

    -- Ensure token hashes contain exactly 64 characters.
    CONSTRAINT chk_account_sessions_token_hash
        CHECK (LENGTH(token_hash) = 64),

    -- Ensure expiration occurs after session creation.
    CONSTRAINT chk_account_sessions_expiry
        CHECK (expires_at > created_at)
);

-- Find sessions belonging to a particular account.
CREATE INDEX idx_account_sessions_account
    ON account_sessions(account_id);

-- Find active sessions belonging to an account.
CREATE INDEX idx_account_sessions_active
    ON account_sessions(account_id, expires_at)
    WHERE revoked_at IS NULL;

-- Find sessions that have expired.
CREATE INDEX idx_account_sessions_expiry
    ON account_sessions(expires_at);
