<!--
목적: 인증·기도 통합, 임시 명단 적재와 로컬 DB 업그레이드 절차를 기록한다.
대상: BE 개발자와 명단 관리자.
관리: 마이그레이션·명단 연결·인증 응답이 바뀌면 함께 갱신한다.
-->

# 인증·기도 통합

## 1. 스키마와 로컬 DB

User·소셜 인증을 기준으로 기도 API를 통합했다. V1~V4 원본은 보존한다. V4는 `phone_number NOT NULL`을 요구하므로 V3에 사용자가 있으면 먼저 전화번호를 준비해야 한다. 실사용자의 누락 전화번호를 임의 생성하지 않는다. V4가 `public` 스키마를 명시하므로 현재 배포는 public 스키마만 지원한다.

로컬 Compose에서만 다음을 실행한다. 최초 전환 전에 `pg_dump`로 백업한다.

```sh
mkdir -p .local/backups
chmod 700 .local/backups
docker compose exec -T postgres sh -c 'exec pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB"' > .local/backups/pre-auth-upgrade.sql
chmod 600 .local/backups/pre-auth-upgrade.sql
docker compose exec -T postgres sh -c 'exec psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB"' < scripts/prepare-local-auth-upgrade.sql
docker compose up --build -d --wait --wait-timeout 180
```

준비 SQL은 900001~900005의 합성 개발 계정만 보완한다. 그 외 전화번호 누락 사용자가 있으면 트랜잭션을 취소한다. 기존 데이터·Flyway 이력을 삭제하거나 repair하지 않는다. 앱 시작 시 V4와 V5가 순서대로 적용된다. V5는 성별과 명단용 임시 테이블 3개를 추가한다. Redis는 가입 대기 티켓에 사용하며 Compose가 함께 시작한다.

현재 요청 범위는 로컬 DB다. Render에는 접속·반영하지 않는다. Render 전환 시에는 같은 Flyway 파일을 사용하되 기존 사용자 전화번호를 실제 명단으로 먼저 보완하고 별도 백업 후 실행한다.

## 2. 인증과 기도 API

인증 담당자의 기존 `SecurityConfig`, `JwtConfig`, `JwtTokenService`를 유지한다. JWT 발급·검증 정책은 수정하지 않는다. 기도 Controller가 기존 인증 결과인 `JwtAuthenticationToken`에서 user_id를 읽도록 맞췄다. 기도 API는 인증 여부·양수 subject·만료 필드를 확인하고 DB에서 활성 사용자와 소속·역할을 확인한다. 사용자 ID 헤더나 인증 사용자 이름만으로는 접근할 수 없다. 기존 RSA 설정 소스는 보존하며 로컬 Compose에서는 활성화하지 않는다.

기도 API의 활성 사용자 판단은 인증과 같은 `users.status='ACTIVE'` 기준이다. 조직·소속은 `name`, `cell_category`, 문자열 enum, `joined_at`/`ended_at` 스키마를 사용한다. 소속·역할이 바뀌면 기도 권한은 DB의 현재 소속·역할로 판정한다.

기존 `CorsConfig`와 인증 설정을 그대로 유지한다. 이번 원복 이후 CORS·쿠키·CSRF 정책은 변경하지 않는다.

`python3 scripts/dev-token.py`는 개인 `.env`의 JWT 설정으로 개발용 토큰을 갱신한다. 생성 파일과 키·토큰은 `.local/`에만 보관하고 출력하지 않는다.

## 3. 임시 명단

- `community_units`: 외부 셀 SQL의 이름을 중복 제거해 등록한다.
- `users_temp`: `temp_user_id`, 수입 건별 유일 `import_key`, 이름·생년월일·전화번호·성별, 연결된 실제 `user_id`, 연결 시각을 저장한다.
- `unit_memberships_temp`: 임시 사용자 ID와 기존 조직 ID를 연결한다.
- `user_roles_tmp`: 같은 임시 사용자·조직에 셀 리더/부리더 역할을 연결한다. 역할은 소속이 먼저 있어야 등록할 수 있다.

성별은 MALE/FEMALE/UNKNOWN 값이다. 전화번호는 숫자로 정규화한 10~11자리 한국 휴대전화 형식이다. 이름+전화번호 중복과 셀 리더 중복은 제약으로 차단한다. 공개 명단 조회·수정 API는 제공하지 않는다.

실제 명단은 관리자만 별도 SQL/CSV 도구로 적재한다. 개인 정보를 Git·채팅·로그에 올리지 않는다. `import_key`를 유지하고 `ON CONFLICT`를 사용해 중복 입력을 방지한다. 연결된 명단의 소속을 임의 갱신해 기존 사용자의 권한을 바꾸지 않는다.

합성 데이터 생성·적재:

```sh
python3 scripts/generate-roster-fixture.py --cells ../insert_community_units_35.sql
docker compose exec -T postgres sh -c 'exec psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB"' < .local/roster-fixture.sql
```

외부 셀 목록만 읽고 사용자 정보는 합성한다. 셀당 3명, 첫 사용자는 리더다. 현재 입력은 35셀/105명이다. 출력은 Git에서 제외된다. 셀·명단·소속·역할 모두 재실행 시 중복 생성하지 않는다. 실제 명단 DB에 합성 fixture를 실행하지 않는다.

현재는 임시 명단 테이블과 합성 데이터를 준비한 상태다. 사용자의 요청에 따라 기존 `UserAccount`, `UnitMembership`, `AuthService` 변경을 모두 원복했다. 따라서 가입 시 명단 조회·생년월일/성별 복사·소속/리더 자동 연결은 수행하지 않는다. 담당 개발자가 가입 완료 후 임시 ID와 실제 ID를 연결하는 연계 작업을 후속으로 진행해야 한다. 실제 명단을 이용한 권한 부여 전에는 검증된 연락처·중복 연결·역할 충돌을 확인하는 정책이 필요하다.

## 4. 성공 후 이동

- 기존 회원 카카오 로그인: HttpOnly Refresh Token 쿠키 + `/prayer-posts#accessToken=...` redirect.
- 신규 카카오 사용자: `/consent#signupTicket=...`로 먼저 이동한다.
- `POST /api/auth/signup`: 기존 JSON 계약을 유지하고 `redirectUrl`과 `Location`에 프론트 `/prayer-posts`를 반환한다.
- `POST /api/auth/signup?redirect=true`: 303 응답으로 `/prayer-posts#accessToken=...`에 이동한다.

fetch/Axios로 받은 redirect는 화면 탐색을 자동 수행하지 않는다. FE는 JSON의 redirectUrl을 사용해 이동하고 fragment 토큰을 메모리로 옮긴 뒤 주소에서 제거해야 한다. 현재 FE의 `/home` 고정 이동은 이 BE 작업 범위에서 수정하지 않는다.

## 검증

기존 기도 권한·반응·조회 테스트를 기존 인증의 HS256 토큰에 맞췄다. 임시 PostgreSQL에서 스키마 업그레이드와 기존 인증 객체로 기도 API 접근을 검증한다. 회원가입 응답의 redirect 변경을 검증한다. 기존 요청에 따라 `PrayerApplicationTests`와 CI의 테스트 실행 제외 설정은 유지한다. 개발 검증은 `./gradlew test bootJar --no-daemon --console=plain`으로 별도 실행한다. 원복한 인증 모듈의 기존 동작 문제는 별도로 구분해 보고한다.

## auth 원복 이후 호환성 확인 (2026-12-20)

현재 auth·JWT·SecurityConfig를 유지하고 prayer 테스트의 삭제된 staging 테이블 초기화 참조를 제거했다. 공용 CORS는 명시된 FE origin에 한해서 credential 요청을 허용하며 `/api/auth/**`, `/api/community-units/**`에도 적용한다. fresh PostgreSQL의 V1~V4에서 PrayerApiTests 18개와 bootJar를 검증했고 PrayerApplicationTests 10개는 기존 요청대로 스킵했다.

로컬 개발 DB에는 V5 적용 이력이 남아 있지만 현재 소스에는 V5 파일이 없다. 이 상태에서 재기동하면 Flyway 이력 불일치가 발생할 수 있으므로 이번에는 컨테이너를 재배포하지 않았다. 적용 이력을 삭제하거나 검증을 끄지 않는다. 기존 적용된 V5 원본 복구 또는 DB 이력에 대한 별도 정리가 필요하다. auth 엔티티의 UnitMembership.ended_at 매핑도 auth 담당자 확인이 필요하다.
