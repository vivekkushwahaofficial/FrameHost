
-- Store registered FrameHost user accounts.
CREATE TABLE user_accounts (

    -- Unique identifier for each account.
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    -- Store email in normalized lowercase form.
    email VARCHAR(255) NOT NULL UNIQUE,

    -- Store BCrypt or Argon2 password hash.
    -- NULL is allowed for Google-only accounts.
    password_hash VARCHAR(255),

    -- User's display name.
    display_name VARCHAR(100) NOT NULL,

    -- Account registration and verification status.
    account_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',

    -- Set only after successful email verification.
    email_verified_at TIMESTAMPTZ,

    -- Account creation timestamp.
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    -- Last account update timestamp.
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    -- Ensure email is lowercase and trimmed.
    CONSTRAINT chk_user_accounts_email
        CHECK (email = LOWER(BTRIM(email))),

    -- Restrict account status to supported values.
    CONSTRAINT chk_user_accounts_status
        CHECK (account_status IN ('PENDING', 'ACTIVE', 'DISABLED'))
);

-- Add an index for account status queries.
CREATE INDEX idx_user_accounts_status
    ON user_accounts(account_status);
