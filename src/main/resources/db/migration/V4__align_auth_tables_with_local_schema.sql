-- Align the authentication tables with the local schema definition.
-- V1-V3 are applied first; this migration adjusts only users, social_accounts,
-- and refresh_tokens. Existing data must be empty before this reset workflow.

-- users: birth is optional and phone_number is required.
ALTER TABLE public.users
    ALTER COLUMN birth DROP NOT NULL;

ALTER TABLE public.users
    ADD COLUMN IF NOT EXISTS phone_number varchar(11);

ALTER TABLE public.users
    ALTER COLUMN phone_number SET NOT NULL;

-- The target users schema does not require deleted_at exactly when status is DELETED.
ALTER TABLE public.users
    DROP CONSTRAINT IF EXISTS users_check;

-- Match provider values and the unique constraint name in the target schema.
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conrelid = 'public.social_accounts'::regclass
          AND conname = 'social_accounts_provider_check'
    ) THEN
        ALTER TABLE public.social_accounts
            ADD CONSTRAINT social_accounts_provider_check
            CHECK (provider IN ('KAKAO', 'GOOGLE'));
    END IF;

    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conrelid = 'public.social_accounts'::regclass
          AND conname = 'uq_social_accounts_provider_user'
    ) AND EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conrelid = 'public.social_accounts'::regclass
          AND conname = 'social_accounts_provider_provider_user_id_key'
    ) THEN
        ALTER TABLE public.social_accounts
            RENAME CONSTRAINT social_accounts_provider_provider_user_id_key
            TO uq_social_accounts_provider_user;
    END IF;
END
$$;

-- Align the listed index names. The supplied schema has no expiry index.
DO $$
BEGIN
    IF to_regclass('public.ix_users_base_role') IS NOT NULL THEN
        DROP INDEX public.ix_users_base_role;
    END IF;

    IF to_regclass('public.ix_social_accounts_user_id') IS NULL
       AND to_regclass('public.ix_social_accounts_user') IS NOT NULL THEN
        ALTER INDEX public.ix_social_accounts_user
            RENAME TO ix_social_accounts_user_id;
    END IF;

    IF to_regclass('public.ix_refresh_tokens_user_id') IS NULL
       AND to_regclass('public.ix_refresh_tokens_user') IS NOT NULL THEN
        ALTER INDEX public.ix_refresh_tokens_user
            RENAME TO ix_refresh_tokens_user_id;
    END IF;

    IF to_regclass('public.ix_refresh_tokens_family_id') IS NULL
       AND to_regclass('public.ix_refresh_tokens_family') IS NOT NULL THEN
        ALTER INDEX public.ix_refresh_tokens_family
            RENAME TO ix_refresh_tokens_family_id;
    END IF;

    IF to_regclass('public.ix_refresh_tokens_expiry') IS NOT NULL THEN
        DROP INDEX public.ix_refresh_tokens_expiry;
    END IF;
END
$$;
