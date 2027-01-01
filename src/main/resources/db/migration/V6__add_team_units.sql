-- TEAM 조직 유형을 허용하고 부서별 팀을 등록한다.
ALTER TABLE public.community_units
    DROP CONSTRAINT IF EXISTS community_units_unit_type_check;

ALTER TABLE public.community_units
    ADD CONSTRAINT community_units_unit_type_check
    CHECK (unit_type IN ('NEWCOMER', 'CELL', 'MINISTRY', 'INTERCESSION', 'TEAM'));

INSERT INTO public.community_units (unit_type, name, description, status)
VALUES
    ('TEAM', '예배팀',       '예배부', 'ACTIVE'),
    ('TEAM', '미디어팀',     '예배부', 'ACTIVE'),
    ('TEAM', '영상팀',       '예배부', 'ACTIVE'),
    ('TEAM', '드라마팀',     '문화부', 'ACTIVE'),
    ('TEAM', '오케스트라팀', '문화부', 'ACTIVE'),
    ('TEAM', '콰이어팀',     '문화부', 'ACTIVE'),
    ('TEAM', '워십팀',       '문화부', 'ACTIVE'),
    ('TEAM', '전도팀',       '선교부', 'ACTIVE'),
    ('TEAM', '해외선교팀',   '선교부', 'ACTIVE'),
    ('TEAM', '환경선교팀',   '선교부', 'ACTIVE'),
    ('TEAM', '구제사역팀',   '선교부', 'ACTIVE'),
    ('TEAM', '새가족팀',     '사역부', 'ACTIVE'),
    ('TEAM', 'SNS팀',        '사역부', 'ACTIVE'),
    ('TEAM', '굿즈팀',       '사역부', 'ACTIVE'),
    ('TEAM', '중보기도팀',   '사역부', 'ACTIVE'),
    ('TEAM', 'IT팀',         '사역부', 'ACTIVE');
