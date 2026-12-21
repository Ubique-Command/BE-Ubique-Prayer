-- 가입 전 유비크원 명단, 유비크원별 소속 및 역할 정보를 담는 테이블 생성
ALTER TABLE public.users
    ADD COLUMN IF NOT EXISTS name_suffix varchar(10);

CREATE TABLE public.users_roster (
    user_name varchar(100) NOT NULL,
    user_name_suffix varchar(10),
    phone_number varchar(11),
    birth date,
    gender varchar(20) NOT NULL,

    CONSTRAINT uq_users_roster_person
        UNIQUE NULLS NOT DISTINCT
        (user_name, user_name_suffix, phone_number),

    CONSTRAINT chk_users_roster_phone
        CHECK (phone_number ~ '^01[0-9]{8,9}$')
);

CREATE TABLE public.unit_memberships_roster (
    user_name varchar(100) NOT NULL,
    user_name_suffix varchar(10),
    unit_id bigint NOT NULL,

    CONSTRAINT uq_unit_memberships_roster_unit
        UNIQUE NULLS NOT DISTINCT
        (user_name, user_name_suffix, unit_id)
);

CREATE TABLE public.user_roles_roster (
    user_name varchar(100) NOT NULL,
    user_name_suffix varchar(10),
    unit_id bigint NOT NULL,
    code varchar(50) NOT NULL,

    CONSTRAINT uq_user_roles_roster_role
        UNIQUE NULLS NOT DISTINCT
         (user_name, user_name_suffix, unit_id, code)
);