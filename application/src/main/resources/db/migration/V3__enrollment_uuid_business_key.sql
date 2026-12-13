-- Preserve applied V1/V2 and all existing enrollment rows. Duplicate business
-- keys deliberately stop the migration; resolve them explicitly, never delete here.
ALTER TABLE enrollments RENAME COLUMN id TO legacy_id;
ALTER TABLE enrollments DROP CONSTRAINT enrollments_pkey;
ALTER TABLE enrollments ADD COLUMN id UUID NOT NULL DEFAULT gen_random_uuid();
ALTER TABLE enrollments ADD PRIMARY KEY (id);
ALTER TABLE enrollments ADD COLUMN business_key VARCHAR(255);
UPDATE enrollments SET business_key = user_id::text || ':' || course_id::text;
ALTER TABLE enrollments ALTER COLUMN business_key SET NOT NULL;
ALTER TABLE enrollments ADD CONSTRAINT enrollments_business_key_unique UNIQUE (business_key);
ALTER TABLE enrollments ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
