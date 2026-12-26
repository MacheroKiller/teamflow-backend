-- The confirmed email, always in lower case: it belongs to one account only. The one
-- that still waits for its code belongs to nobody, so several accounts can try it.
ALTER TABLE app_users
    ADD COLUMN email VARCHAR(254),
    ADD COLUMN pending_email VARCHAR(254),
    ADD CONSTRAINT ck_app_users_email_case CHECK (email = lower(email));

CREATE UNIQUE INDEX uq_app_users_email ON app_users (email);

-- One code for each purpose and subject: asking for another replaces it. An email
-- without an account gets a row too, without a user, so that it behaves the same.
CREATE TABLE email_codes (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    purpose VARCHAR(20) NOT NULL,
    -- The user, or the HMAC of the email: never the email itself.
    subject VARCHAR(80) NOT NULL,
    code_hmac BYTEA NOT NULL,
    user_id BIGINT REFERENCES app_users (id) ON DELETE CASCADE,
    -- Changing the password makes the codes from before useless.
    session_version INTEGER NOT NULL,
    attempts INTEGER NOT NULL DEFAULT 0,
    expires_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_email_codes UNIQUE (purpose, subject)
);

-- How many emails went out each day (UTC), to stay under the plan of the provider.
CREATE TABLE mail_days (
    day DATE PRIMARY KEY,
    sent INTEGER NOT NULL
);
