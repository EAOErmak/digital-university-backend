-- Credentials live next to the user row. They are NOT mapped into the User entity,
-- so GET /user/... can never return a password hash.
ALTER TABLE users ADD COLUMN password_hash VARCHAR(255);
ALTER TABLE users ADD COLUMN auth_provider VARCHAR(20) NOT NULL DEFAULT 'LOCAL';

ALTER TABLE users ADD CONSTRAINT users_auth_provider_known
    CHECK (auth_provider IN ('LOCAL', 'GOOGLE'));

ALTER TABLE users ADD CONSTRAINT users_email_unique UNIQUE (email);
