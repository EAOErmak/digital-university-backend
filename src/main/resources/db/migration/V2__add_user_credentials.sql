ALTER TABLE users ADD COLUMN password_hash VARCHAR(255);

-- Existing duplicates must be resolved before this migration can succeed.
CREATE UNIQUE INDEX users_email_unique ON users (lower(btrim(email)));
UPDATE users SET email = lower(btrim(email));
