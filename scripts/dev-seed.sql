-- Synthetic data for the local Compose postgres service only. Never run against a shared DB.
BEGIN;
INSERT INTO users(user_id,name,email,birth,phone_number,base_role_id,status)
SELECT sample.id,sample.name,sample.email,DATE '2000-01-01','01000' || sample.id::text,r.role_id,'ACTIVE'
FROM (VALUES
    (900001,'개발 셀원','dev-member@example.com','LAY'),
    (900002,'개발 작성자','dev-author@example.com','LAY'),
    (900003,'개발 리더','dev-leader@example.com','LAY'),
    (900004,'개발 사역자','dev-clergy@example.com','CLERGY'),
    (900005,'개발 중보기도자','dev-intercessor@example.com','LAY'),
    (900006,'개발 부리더','dev-assistant@example.com','LAY')
) AS sample(id,name,email,role) JOIN roles r ON r.code=sample.role
ON CONFLICT DO NOTHING;

INSERT INTO clergy_profiles(user_id,position,ministry_area)
VALUES (900004,'PASTOR','YOUTH') ON CONFLICT DO NOTHING;

INSERT INTO community_units(unit_id,unit_type,name,cell_category,status) VALUES
    (900001,'CELL','개발용 셀','A','ACTIVE'),
    (900002,'MINISTRY','개발용 IT사역팀',NULL,'ACTIVE'),
    (900003,'INTERCESSION','개발용 중보기도팀',NULL,'ACTIVE')
ON CONFLICT DO NOTHING;

INSERT INTO unit_memberships(unit_id,user_id,joined_at) VALUES
    (900001,900001,'2020-01-01'),(900001,900002,'2020-01-01'),(900001,900003,'2020-01-01'),
    (900002,900001,'2020-01-02'),(900002,900002,'2020-01-02'),(900002,900003,'2020-01-02'),
    (900003,900005,'2020-01-01'),(900001,900005,'2020-01-01'),(900001,900006,'2020-01-01')
ON CONFLICT DO NOTHING;

INSERT INTO user_roles(user_id,role_id,unit_id,assigned_at)
SELECT 900003,role_id,900001,TIMESTAMPTZ '2020-01-01' FROM roles WHERE code='CELL_LEADER'
ON CONFLICT DO NOTHING;
INSERT INTO user_roles(user_id,role_id,unit_id,assigned_at)
SELECT 900003,role_id,900002,TIMESTAMPTZ '2020-01-01' FROM roles WHERE code='MINISTRY_LEADER'
ON CONFLICT DO NOTHING;

INSERT INTO user_roles(user_id,role_id,unit_id,assigned_at)
SELECT 900006,role_id,900001,TIMESTAMPTZ '2020-01-01' FROM roles WHERE code='CELL_ASSISTANT'
ON CONFLICT DO NOTHING;

INSERT INTO prayer_posts(prayer_id,author_id,title,content,visibility,target_unit_id,intercession_unit_id,term,ends_on)
VALUES
    (900001,900002,'가족의 건강을 위해 기도해주세요','프론트 API 연동을 위한 개발용 예시입니다.','UNIT_MEMBERS',900001,NULL,'SHORT',(CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Seoul')::date+60),
    (900002,900001,'함께 섬기는 기쁨을 위해','내 글 수정 화면에서 사용할 개발용 예시입니다.','UNIT_MEMBERS',900002,NULL,'MEDIUM',(CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Seoul')::date+182),
    (900003,900002,'중보기도 요청 예시','중보기도팀·사역자·작성자만 조회할 수 있어요.','INTERCESSION',NULL,900003,'SHORT',(CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Seoul')::date+60),
    (900004,900001,'개인 기도 예시','내 기도제목에서만 조회되는 개발용 예시입니다.','PRIVATE',NULL,NULL,'LONG',(CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Seoul')::date+365)
ON CONFLICT DO NOTHING;
INSERT INTO prayer_post_categories(prayer_id,category) VALUES
    (900001,'건강'),(900001,'가족'),(900002,'신앙'),(900003,'관계'),(900004,'신앙')
ON CONFLICT DO NOTHING;
COMMIT;
