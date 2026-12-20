-- LOCAL COMPOSE ONLY. V4 requires phone_number for legacy synthetic dev accounts.
-- Never fabricate a real user's phone. Abort if any other legacy row needs backfill.
BEGIN;
ALTER TABLE users ADD COLUMN IF NOT EXISTS phone_number varchar(11);
UPDATE users SET phone_number='01000' || user_id::text
WHERE user_id BETWEEN 900001 AND 900005 AND email LIKE '%@example.com' AND phone_number IS NULL;
DO $$ BEGIN
    IF EXISTS (SELECT 1 FROM users WHERE phone_number IS NULL) THEN
        RAISE EXCEPTION 'Legacy users need an actual phone backfill before V4. No data was deleted.';
    END IF;
END $$;
COMMIT;
