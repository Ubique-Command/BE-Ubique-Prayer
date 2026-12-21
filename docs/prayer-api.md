<!--
목적: 기도 화면용 API 계약, 인증 연결과 V2 스키마 변경을 안내한다.
대상: 프런트엔드·백엔드 개발자.
관리: API·정책 변경 시 코드·마이그레이션·통합 테스트와 함께 갱신한다.
-->

# 기도 화면 API (2026-12-05)

현재 FE의 목록·작성·수정·다른 사람 상세·받은 마음 화면을 위한 백엔드다. FE 기도 화면은 실제 API를 호출하며 로컬 인증·연동 방법은 FE/docs/api-integration.md를 따른다. 상위 v3 기획과 사용자의 후속 답변을 반영하며, 이 문서가 아래 항목에 관해 기존 design.md/database.md의 V1 설명보다 우선한다.

## 적용 정책

- 사역자는 `CLERGY`로 판단하며 나만 보기 외 공유 글을 조회한다. 역할은 토큰의 주장 대신 활성 사용자·DB 역할에서 확인한다.
- 조회 시점의 활성 조직·현재 소속·역할로 판단한다. 새 구성원·리더도 과거 글을 볼 수 있다. 탈퇴·역할 종료·조직 비활성화는 다음 조회부터 반영한다. 작성자는 조직 이동 이후에도 자신의 글을 볼 수 있다.
- 나만 보기는 본인 상세·`mine=true` 목록에만 포함한다. 일반 함께 기도 목록과 응답 소식에서는 제외한다.
- 조직 공개는 활성 새신자/셀/사역팀 중 본인의 현재 소속 하나를 선택한다. 사용자가 팀장·부팀장 역할 추가를 확정하여 V3에 `MINISTRY_LEADER`·`MINISTRY_ASSISTANT`를 추가했다. 셀의 리더 공개에는 CELL_LEADER/CELL_ASSISTANT, 사역팀에는 MINISTRY_LEADER/MINISTRY_ASSISTANT만 적용한다. 모두 해당 조직의 현재 구성원이어야 한다. 팀장 정원·겸임 제한은 별도 미결정이며 셀의 정원 제약을 자동 적용하지 않는다.
- PRIVATE/INTERCESSION은 `targetUnitId=null`이다. 중보기도 공개는 서버에서 설정한 활성 INTERCESSION 조직으로만 전달한다. 게시 셀 소속이라는 이유로 중보기도 글을 열람할 수 없다.
- 본인만 수정·응답/근황 기록 가능. 수정은 `version`을 받아 충돌을 방지하며 공개 대상이 확대·교체되면 `confirmAudienceExpansion=true`가 필요하다.
- 기도는 글·사용자·KST 날짜당 1회, 취소 API 없음. 본인 글에는 반응·받은 마음을 남길 수 없다. 자정은 당일 잠금만 풀고 누적 횟수와 내가 기도한 이력은 유지한다.
- 받은 마음은 별도 테이블의 실명 비공개 메시지다. 작성자만 목록·내용을 조회한다. 사역자는 공유 글의 받은 마음 **숫자**만 볼 수 있다. 기존 익명 댓글은 API로 노출하지 않는다.
- 보내는 사람은 인증 사용자에서, 그룹은 작성자와 현재 겹치는 셀 → 팀 순으로 서버가 결정한다. 공유 그룹이 없으면 사역자/중보기도팀/소속 그룹 없음으로 표시한다. 클라이언트가 보낸 이름·소속을 신뢰하지 않는다.
- 카테고리 복수 선택은 고정 7개 중 하나 이상, 기타는 추가 문구 40자 필수. 제목 40자, 내용은 빈 문자열 허용·1,000자, 받은 마음 300자, 응답/근황 500자다. 현재 FE와 같이 Java/JS UTF-16 길이를 검증한다.
- 기도 기간 SHORT/MEDIUM/LONG은 최초 작성 KST 날짜 + 60/182/365일이며 수정 시 최초 작성일을 기준으로 재계산한다. 만료 후 차단·연장·보관은 후속 범위다.
- 글 삭제는 기존 Soft Delete와 최신 영구 삭제 기획의 충돌이 있어 이번 API에서 제공하지 않는다. 가입 정보·달란트·파일·푸시·전체 OAuth 로그인/Refresh Token 발급도 이번 범위 밖이다.

## 인증 연결

모든 `/api/prayers` 요청은 검증된 서비스 인증이 필요하다. 임의 user-id 헤더, 요청 본문의 작성자 ID, 숫자로 된 사용자 이름으로 인증하지 않는다.

선택적으로 서비스 RS256 JWT 검증기를 다음 환경변수(또는 로컬 .env)로 켤 수 있다. 활성화하면 공개 키·issuer·audience를 모두 설정해야 하며 잘못된 설정은 시작 시 실패한다.

```properties
PRAYER_AUTH_ENABLED=true
PRAYER_AUTH_PUBLIC_KEY_LOCATION=file:/run/secrets/service-public.pem
PRAYER_AUTH_ISSUER=https://<service-token-issuer>
PRAYER_AUTH_AUDIENCE=<service-api-audience>
PRAYER_INTERCESSION_UNIT_ID=<active-intercession-unit-id>
```

PEM은 X.509 공개 키(`BEGIN PUBLIC KEY`)다. 서명·issuer·audience·만료/시작 시각을 검증하고, `exp`와 양의 정수 `sub`(서비스 users.user_id)를 요구한다. 외부 카카오/구글 토큰을 서비스 토큰으로 직접 받지 않는다. PRAYER_AUTH_ENABLED가 true가 아니면 토큰 인증기를 켜지 않으며 비인증 API 접근은 차단된다. 소셜 로그인·서비스 토큰 발급자는 후속 구현이 필요하다.

별도 인증 어댑터를 구현한다면 검증 완료 후 `PrayerPrincipal(userId)`를 Authentication의 principal로 전달한다. 서버 역할은 요청마다 DB에서 확인한다. 세션은 STATELESS로 유지한다. Spring Security의 Resource Server가 Bearer 인증 요청에 적용하는 CSRF 처리를 사용하며, 그 외 요청의 기본 CSRF 보호는 유지한다.

`PRAYER_INTERCESSION_UNIT_ID` 미설정/비활성/잘못된 조직 유형이면 options의 `intercessionAvailable=false`, 중보기도 저장은 `409 INTERCESSION_NOT_CONFIGURED`다. 클라이언트가 임의 수신 팀을 지정하지 않는다.

CORS는 `PRAYER_CORS_ALLOWED_ORIGINS`의 명시적 origin 목록으로 설정한다(기본 빈 목록). 로컬 실행은 [로컬 연동 환경](local-development.md)의 compose.dev.yaml에서 localhost:3000/127.0.0.1:3000을 허용한다. 배포 도메인은 별도 설정해야 한다.

## 엔드포인트

| 메서드 | 경로 | 목적 |
| --- | --- | --- |
| GET | `/api/prayers/options` | 카테고리·기간·범위·내 활성 그룹·중보기도 가능 여부 |
| GET | `/api/prayers` | 권한 적용 목록·필터·페이지 |
| GET | `/api/prayers/answer-news` | 내가 기도한 글의 응답 소식, 전체 개수와 최근 최대 5개 |
| POST | `/api/prayers` | 작성, 201 및 Location |
| GET | `/api/prayers/{id}` | 상세와 응답/근황 타임라인 |
| PUT | `/api/prayers/{id}` | 본인 글 전체 수정, version 필요 |
| POST | `/api/prayers/{id}/prayers` | 오늘 기도, 중복은 added=false인 200 |
| POST | `/api/prayers/{id}/hearts` | 받은 마음 보내기, 201 |
| GET | `/api/prayers/{id}/hearts` | 작성자 전용 받은 마음 목록 |
| POST | `/api/prayers/{id}/updates` | 작성자의 응답·근황 기록, 201 |

목록 쿼리: `unitId`(조직 ID), `categories=건강,가족`(OR), `term=SHORT`, `onlyPrayed`, `mine`, `page`(0부터), `size`(1~50, 기본 20). 권한을 SQL에서 적용한 후 개수 계산·페이지 처리를 한다. 일반 정렬은 기도 중 먼저, onlyPrayed에서는 응답 먼저이며 같은 상태는 작성일·ID 내림차순이다. 조직 필터에서 중보기도는 수신 팀 ID로 필터링한다.

작성/수정 예시:

```json
{
  "title": "아버지의 건강을 위해",
  "body": "",
  "categories": ["건강", "가족"],
  "otherCategory": "",
  "term": "SHORT",
  "visibility": "UNIT_MEMBERS",
  "targetUnitId": 10,
  "version": 0,
  "confirmAudienceExpansion": false
}
```

POST에서는 version을 생략할 수 있다. PUT은 마지막 조회의 version을 전달한다. FE의 `private/leaders/cell/intercession`은 `PRIVATE/UNIT_LEADERS/UNIT_MEMBERS/INTERCESSION`, `short/medium/long`은 `SHORT/MEDIUM/LONG`으로 변환한다. 이름이 같은 그룹이 있을 수 있으므로 문자열 그룹 이름 대신 options의 ID를 사용한다.

받은 마음은 `{"message":"함께 기도해요"}`, 응답/근황은 `{"type":"ANSWER","content":"감사합니다"}` 또는 `NOTE`다.

성공 응답은 `{ "data": ... }`, 페이지는 data 안에 `{ "items": [], "total": 0, "page": 0, "size": 20 }`다. 상세는 `{ "data": { "post": { ... }, "updates": [] } }`다. Post는 카테고리·공개 범위·대상 ID·작성자·기간 종료일·남은 날짜·누적 기도 수·hasPrayed·prayedToday·version을 포함한다. heartCount는 작성자/사역자 외에는 null이다. 기도자 이름 목록과 받은 마음 내용은 일반 응답에 포함하지 않는다.

도메인/입력 오류는 `{ "error": { "code": "...", "message": "..." } }`다. 미인증/보안 필터 오류는 Spring Security 응답을 따른다. 권한 없는 글과 없는/삭제된 글의 상세·반응·마음 전송은 동일한 404, 열람 가능한 타인 글의 수정·받은 마음 목록은 403, 유효성 오류는 400, 수정 충돌·확인 필요·미설정 정책은 409다.

## V2·V3 스키마

`V1__initial_schema.sql`은 변경하지 않는다. V2는 다음을 추가한다.

- prayer_posts: term, other_category, ends_on, version. 기존 글은 SHORT·작성일(KST)+60일로 보완하며 제목과 내용을 잘라내지 않는다.
- prayer_post_categories: prayer_id/category PK. 기존 글의 카테고리를 추측하지 않고 비워 둔다. 다음 수정부터 하나 이상 요구한다.
- prayer_reactions: prayed_on 추가, 기존 created_at을 KST 날짜로 변환, PK를 prayer_id/user_id/prayed_on으로 확장. 기존 기도 이력 보존.
- prayer_hearts: 실명 sender FK·서버 계산 sender_group·message·created_at. 메시지는 일반 댓글과 분리한다.
- prayer_updates: ANSWER/NOTE·content·created_at. ANSWER 기록과 부모 상태 변경은 한 트랜잭션이다.

V3는 확정된 사역팀 팀장·부팀장 역할을 초기 데이터로 추가한다. 역할 배정/회수 어드민 API는 이번 범위 밖이며 현재는 관리자가 DB에서 관리한다.

현재 업무 테이블은 14개다. 가입 사용자 정보 등 V1의 다른 구조는 이번 변경에서 수정하지 않았다. 공개 범위별 NULL 조합·입력 길이·카테고리 필수와 작성자 소속 검증은 이 API에서 강제한다. 동시 기도 요청은 부모 글 잠금과 날짜별 UNIQUE/ON CONFLICT로 중복을 막고, 수정에는 버전 충돌 검사를 적용한다.

## 관리자 인증 및 커뮤니티 조직 관리

`app.admin.enabled=true`일 때 `POST /api/admin/login`은 `{ "username": "...", "password": "..." }`를 받고 관리자 전용 access token을 반환한다. `GET /api/admin/community-units`는 `ROLE_ADMIN` 전용이며 `unitId`, `name`, `cellCategory`, `unitType`, `status`, `description`을 포함한 전체 조직 목록을 반환한다. `POST /api/admin/community-units`는 같은 유형의 활성 조직 중복을 거부하며 조직을 추가한다. 셀은 S/A/B/C 분류가 필수이고 그 외 유형은 분류를 비운다. `POST /api/admin/community-units/import`는 `multipart/form-data`의 `file` 필드로 UTF-8 CSV를 받는다. 헤더는 `unitType,name,cellCategory,description`이며 유형은 `NEWCOMER`, `CELL`, `MINISTRY`, `INTERCESSION` 코드로 지정한다. 모든 행을 검증하고 한 트랜잭션으로 저장하며 파일 크기는 2MB 이하이다. 셀 수정은 기존 `POST /api/community-units/cells/modify`를 관리자 토큰으로 호출한다. `DELETE /api/community-units/cells/{unitId}`는 활성 셀을 `INACTIVE`로 바꾸며 소속·기도글 참조를 보존한다. 삭제는 셀 타입과 활성 상태를 확인하고, 다른 조직이나 이미 비활성인 셀에는 404를 반환한다.

## 검증

JDK 21과 Docker를 준비한 후 `./gradlew build`를 실행한다. Testcontainers가 개발 DB와 분리된 PostgreSQL을 생성한다. 테스트는 인증 우회 방지, 공개 범위별 권한, 최신 소속 반영, 작성·수정·필터·페이징, 받은 마음 비공개, 공개 확대 확인·수정 충돌, KST 자정·누적·동시 요청, 응답 소식 권한과 입력 오류를 검증한다.

[Spring Security JWT 검증](https://docs.spring.io/spring-security/reference/servlet/oauth2/resource-server/jwt.html), [JPA 잠금](https://docs.spring.io/spring-data/jpa/reference/jpa/locking.html)을 참고했다.

검증 결과(2026-12-05): Java 21 컨테이너에서 `./gradlew build` 성공, Testcontainers PostgreSQL 테스트 23개 통과(실패·오류 0), 배포용 `docker build` 성공. V1→V2/V3 데이터 보존, 실제 RS256 서명·필수 클레임 검증, 사역팀 리더/부리더 권한 종료도 확인했다. 로컬 Compose 개발 DB에는 V1~V3를 적용하고 합성 데이터를 추가했다. 외부 공용·운영 DB에는 적용하거나 배포하지 않았다.

## 역할별 하단 메뉴와 셀 조회

`GET /api/prayers/options`에 `viewer: {userId, name, navigationRole}`을 추가했다. navigationRole은 CLERGY, CELL_LEADER, INTERCESSOR, MEMBER 중 하나다. 사역자를 우선하고, 현재 활성 셀 소속과 유효한 CELL_LEADER/CELL_ASSISTANT 역할이 있으면 CELL_LEADER, 그 외 활성 중보기도팀 소속은 INTERCESSOR로 판정한다. 메뉴 분류는 접근 권한의 대체 수단이 아니다.

- MEMBER/INTERCESSOR: 홈 · 내 기도 · 나
- CELL_LEADER: 홈 · 내 기도 · 내 셀 · 나
- CLERGY: 홈 · 셀 현황 · 내 기도 · 나

`GET /api/prayers/cells`는 리더·부리더의 현재 담당 셀 또는 사역자의 활성 셀 목록을 반환한다. 응답은 `{id,name,members,prayers,prayedThisWeek,answered}` 배열이다. 가입 완료한 활성 사용자만 인원에 집계하며, 임시 명단은 포함하지 않는다. 기도 집계는 UNIT_MEMBERS/UNIT_LEADERS만 대상으로 하고 PRIVATE/INTERCESSION은 제외한다. 이번 주는 KST 월요일 기준이다.

`GET /api/prayers/cells/{unitId}/members`는 같은 셀 범위 권한을 다시 확인한 뒤 `{userId,name,role,prayers}` 배열을 반환한다. 전화번호·이메일·생년월일·기도 본문은 제공하지 않는다. 일반 셀원·중보기도팀의 셀 조회는 403, 리더의 담당 외 셀 접근은 404다.

기존 User·회원가입·로그인·JWT 구현은 변경하지 않고 기도 계층에서 기존 인증 객체를 사용한다.

### v4 홈 탭과 조회 범위

options의 `viewer.canViewIntercession`은 복수 역할의 중보기도 탭 노출 여부를 나타내며, `feedGroups`는 홈에서 선택 가능한 그룹이다. 사역자는 활성 셀·사역팀, 일반 사용자는 현재 소속 그룹을 받는다.

목록의 `scope=GROUP`은 셀·팀 공유 글, `scope=INTERCESSION`은 중보기도 글만 조회한다. 중보기도 범위는 중보기도팀·사역자에게만 허용한다. `groupType=CELL|MINISTRY`, `unitId`로 그룹을 좁힐 수 있다. 내가 기도한 탭은 `onlyPrayed=true`로 조회하며 선택 그룹으로 제한하지 않는다. `status=OPEN|ANSWERED`는 내 기도 상태 필터이고 생략 시 전체다. 모든 필터는 기존 서버 접근 권한 조건과 함께 적용한다.
