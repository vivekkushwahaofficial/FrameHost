
-- Store hashed email verification tokens.
CREATE TABLE email_verification_tokens (

    -- Unique identifier for each verification token.
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    -- Associate the token with a registered account.
    account_id UUID NOT NULL,

    -- Store SHA-256 hash, never the original token.
    token_hash VARCHAR(64) NOT NULL UNIQUE,

    -- Token expiration timestamp.
    expires_at TIMESTAMPTZ NOT NULL,

    -- Set when the token is successfully consumed.
    consumed_at TIMESTAMPTZ,

    -- Token creation timestamp.
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    -- Ensure the associated account exists.
    CONSTRAINT fk_email_verification_account
        FOREIGN KEY (account_id)
        REFERENCES user_accounts(id)
        ON DELETE CASCADE
);

-- Find verification tokens belonging to an account.
CREATE INDEX idx_email_verification_account
    ON email_verification_tokens(account_id);

-- Find tokens that are still available for verification.
CREATE INDEX idx_email_verification_expiry
    ON email_verification_tokens(expires_at)
    WHERE consumed_at IS NULL;
