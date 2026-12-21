<!--
목적: 최신 조직 통합 DB 명세와 실제 스키마 반영 범위를 공유한다.
대상: 기획 담당자와 백엔드·프런트엔드 개발자.
관리: 설계 변경 시 Flyway SQL·테스트와 함께 갱신하며 제안·미결정을 구분한다.
-->

> **2026-12-05 갱신:** 아래 11개 표는 V1 기준 기록이다. V3에서 팀장·부팀장 역할이 확정되어 추가되었으며, 아래 제안 표시는 당시 기록이다. V2의 현재 업무 테이블은 14개이며, 변경 필드·날짜별 기도 PK·받은 마음·응답/근황과 최신 권한 정책은 [기도 API 및 V2 명세](prayer-api.md)를 우선한다. V1 SQL은 변경하지 않았다.

> **DBMS:** PostgreSQL
>
>
> **수정안 전체 테이블:** 11개
>
> **로그인 방식:** 소셜 로그인 전용
>
> **명명 기준:** 셀·사역팀·중보기도팀을 `community_units`로 통합하고 조직 식별자는 `unit_id` 사용
>
> **공개 방식:** 기도글마다 공개 범위 하나, 게시 대상 조직 최대 하나 선택
>
> **문서 상태:** 변경된 기획과 제안 구조를 반영한 검토용 명세. 미결정 항목은 별도 표시
>

# 공통 설계 기준

| **구분** | **설명** |
| --- | --- |
| `O` | 필수 (`NOT NULL`) |
| `X` | 선택 (`NULL` 허용) |
| `△` | 조건부 필수 |
| PK | 별도 표시가 없는 `bigint` PK는 자동 생성 |
| FK | 다른 테이블의 PK를 참조하는 외래 키 |
| 테이블명 | SQL 명령어·예약어와 혼동하기 쉬운 이름을 피하고 본 문서의 이름으로 통일 |
| 조직 명칭 | DB 식별자는 `unit` 사용 |
| `created_at` | 기본값 `CURRENT_TIMESTAMP` |
| `updated_at` | 애플리케이션에서 갱신 |
| 시각 정보 | `timestamptz` 사용 |
| 상태값 | `varchar` + `CHECK` 제약조건 적용 |
| 삭제 방식 | 사용자·기도 게시글·댓글은 Soft Delete 적용 |
| 선택적 관계 | 해당 관계가 적용되지 않는 경우 NULL 허용 |
| 종료·삭제 시각 | `ended_at`, `deleted_at`의 NULL은 미종료·미삭제 상태를 의미 |
| 인증 | 소셜 로그인만 제공하며 일반 로그인 인증 테이블은 두지 않음 |
| 공개 범위 | 기도글마다 하나만 선택 |
| 게시 대상 | 사용자가 소속된 활성 셀·사역팀 중 하나만 선택 |
| 중보기도 공개 | 게시 대상 조직과 실제 수신 중보기도팀을 구분 |
| 구현 상태 | 본 명세는 실행 가능한 SQL이나 구현 완료를 의미하지 않음 |

# 1. 전체 테이블 목록

| **번호** | **테이블명** | **설명** | **주요 기능** |
| --- | --- | --- | --- |
| 1 | `users` | 사용자 관리 | 가입, 사용자 정보, 탈퇴 |
| 2 | `social_accounts` | 소셜 로그인 인증 | 소셜 계정 식별 및 연결 |
| 3 | `roles` | 역할 정의 | 평신도·목회자·조직별 리더 역할 |
| 4 | `user_roles` | 조직별 추가 역할 | 리더·부리더 배정 및 종료 |
| 5 | `clergy_profiles` | 목회자 상세 정보 | 목회자 직책 및 사역 영역 |
| 6 | `community_units` | 조직 통합 관리 | 새신자 그룹·셀·사역팀·중보기도팀 |
| 7 | `unit_memberships` | 조직 소속 | 소속 등록·종료 및 이력 |
| 8 | `prayer_posts` | 기도 게시글 | 등록·수정·삭제·응답 완료·공개 범위 |
| 9 | `prayer_comments` | 댓글 | 등록·수정·삭제·익명 처리 |
| 10 | `prayer_reactions` | 기도 반응 | ‘기도했습니다’ 등록·취소 |
| 11 | `refresh_tokens` | 로그인 유지 정보 | Access Token 재발급, 로그아웃 |

기존 14개 테이블 수정안에서 다음과 같이 변경한다.

- `cell`을 `community_units`에 통합한다.
- 사용자 셀 소속도 `unit_memberships`에서 관리한다.
- `prayer_post_cell_audiences`, `prayer_post_unit_audiences`는 제외한다.
- 단일 공개 범위와 대상 조직을 `prayer_posts`에 저장한다.

달란트와 첨부파일 메타데이터 테이블은 본 명세에 포함하지 않는다.

# 2. 테이블별 상세 정의서

## 2-1. `users` — 사용자

사용자의 기본 정보, 기본 역할 및 계정 상태를 관리한다. 셀·사역팀 소속은 `unit_memberships`에서 관리한다.

| **필드명** | **데이터 타입** | **필수** | **설명** |
| --- | --- | --- | --- |
| `user_id` | `bigint` | O | 사용자 PK |
| `name` | `varchar(100)` | O | 사용자 이름 |
| `name_suffix` | `varchar(10)` | X | 명단에서 동명이인을 구분하는 보조 표기. 실제 이름과 분리해 저장 |
| `email` | `varchar(320)` | O | 연락용 이메일. 대소문자를 구분하지 않는 UNIQUE |
| `birth` | `date` | O | 생년월일 |
| `profile_image_key` | `text` | X | R2에 저장된 프로필 이미지 Object Key |
| `base_role_id` | `bigint` | O | 기본 역할 FK → `roles.role_id` |
| `status` | `varchar(20)` | O | `ACTIVE`, `INACTIVE`, `DELETED` |
| `created_at` | `timestamptz` | O | 가입 완료 시각 |
| `updated_at` | `timestamptz` | O | 사용자 정보 수정 시각 |
| `deleted_at` | `timestamptz` | X | 탈퇴 처리 시각 |

**제약조건 및 정책**

| **항목** | **설명** |
| --- | --- |
| 이메일 | 대소문자 구분 없이 UNIQUE |
| 기본 역할 | `LAY`, `CLERGY`만 허용 |
| 평신도 셀 소속 | 활성 새신자 그룹 또는 일반 셀 중 정확히 하나에 소속 |
| 목회자 셀 소속 | 선택. 소속 시 새신자 그룹·일반 셀을 합쳐 최대 하나 |
| 사역팀 소속 | 여러 사역팀에 소속 가능 |
| 소속 조회 | `unit_memberships`와 `community_units`를 통해 조회 |
| 기존 소속 필드 | `users.cell_id` 및 `primary_unit_id`는 두지 않음 |
| 가입 시점 | 필수 정보 입력이 완료된 시점에 사용자 행 생성 |
| 소셜 정보 부족 | 제공자가 필수 정보를 주지 않으면 추가 입력 후 가입 완료 |
| 탈퇴 | `status = 'DELETED'`, `deleted_at` 기록 |
| 인증 정보 | 로그인 아이디와 비밀번호를 저장하지 않음 |

## 2-2. `social_accounts` — 소셜 로그인 연결

외부 인증 제공자 계정과 서비스 사용자의 연결을 관리한다.

| **필드명** | **데이터 타입** | **필수** | **설명** |
| --- | --- | --- | --- |
| `social_account_id` | `bigint` | O | 소셜 계정 PK |
| `user_id` | `bigint` | O | 사용자 FK → `users.user_id` |
| `provider` | `varchar(30)` | O | 소셜 로그인 제공자 |
| `provider_user_id` | `varchar(255)` | O | 제공자가 발급한 사용자 고유 식별자 |
| `provider_email` | `varchar(320)` | X | 소셜 제공자가 전달한 이메일 |
| `last_login_at` | `timestamptz` | X | 해당 계정의 마지막 로그인 성공 시각 |
| `created_at` | `timestamptz` | O | 소셜 계정 연결 시각 |

**제공자 코드**

| **값** | **설명** |
| --- | --- |
| `KAKAO` | 카카오 |
| `GOOGLE` | 구글 |

제공자 목록은 기존 첨부 명세를 기준으로 하며, 최종 지원 목록과 추가 제공자는 별도로 확정한다.

**제약조건 및 정책**

| **항목** | **설명** |
| --- | --- |
| 소셜 계정 식별 | `UNIQUE(provider, provider_user_id)` |
| 사용자 관계 | 사용자 1명에게 여러 소셜 계정 연결 가능 |
| 가입 완료 | 사용자 생성·최초 소셜 계정 연결·필수 셀 소속 생성을 하나의 트랜잭션으로 처리 |
| 계정 연결 | 이메일이 같다는 이유만으로 자동 연결하지 않음 |
| 인증 근거 | 제공자가 검증한 사용자 식별자를 기반으로 처리 |
| 마지막 로그인 수단 | 마지막 소셜 계정 연결 해제 허용 조건은 미결정 |
| 비밀번호 | 서비스에서 소셜 계정 비밀번호를 저장하지 않음 |

## 2-3. `roles` — 역할 정의

사용자의 기본 역할과 조직별 역할을 정의한다.

| **필드명** | **데이터 타입** | **필수** | **설명** |
| --- | --- | --- | --- |
| `role_id` | `bigint` | O | 역할 PK |
| `code` | `varchar(50)` | O | 역할 코드, UNIQUE |
| `role_type` | `varchar(20)` | O | 역할 유형. `BASE`, `UNIT` |
| `description` | `text` | X | 역할 설명 |
| `created_at` | `timestamptz` | O | 역할 생성 시각 |
| `updated_at` | `timestamptz` | O | 역할 수정 시각 |

**초기 역할 데이터**

| **code** | **role_type** | **설명** |
| --- | --- | --- |
| `LAY` | `BASE` | 평신도 |
| `CLERGY` | `BASE` | 목회자 |
| `CELL_LEADER` | `UNIT` | 지정된 셀의 리더 |
| `CELL_ASSISTANT` | `UNIT` | 지정된 셀의 부리더 |

**사역팀 역할 코드 — 제안**

| **code** | **role_type** | **설명** |
| --- | --- | --- |
| `MINISTRY_LEADER` | `UNIT` | 지정된 사역팀의 팀장 |
| `MINISTRY_ASSISTANT` | `UNIT` | 지정된 사역팀의 부팀장 |

사역팀 역할 코드는 제안이다. 사역팀에서 ‘그룹리더만’을 사용하기 전에 실제 직책과 조회 권한의 대응 관계를 확정한다.

**제약조건 및 정책**

| **항목** | **설명** |
| --- | --- |
| 역할 코드 | UNIQUE |
| 기본 역할 | `users.base_role_id`에서 참조 |
| 조직별 역할 | `user_roles.role_id`에서 참조 |
| 역할 유형 | `BASE`, `UNIT`만 허용 |
| 역할 적용 대상 | 셀 역할은 셀 유형에만 배정. 팀 역할의 허용 조직 유형은 별도 확정 |
| 권한 관리 | Spring Security 및 백엔드 서비스에서 관리 |
| 사역자 구분 | 화면의 ‘사역자’와 기본 역할 `CLERGY`의 일치 여부는 미결정 |

## 2-4. `user_roles` — 조직별 추가 역할

사용자의 조직별 리더·부리더 역할과 활동 기간을 관리한다.

| **필드명** | **데이터 타입** | **필수** | **설명** |
| --- | --- | --- | --- |
| `user_role_id` | `bigint` | O | 역할 배정 PK |
| `user_id` | `bigint` | O | 사용자 FK → `users.user_id` |
| `role_id` | `bigint` | O | 역할 FK → `roles.role_id`. `UNIT` 유형만 허용 |
| `unit_id` | `bigint` | O | 담당 조직 FK → `community_units.unit_id` |
| `assigned_at` | `timestamptz` | O | 역할 시작 시각 |
| `ended_at` | `timestamptz` | X | 역할 종료 시각. NULL이면 현재 활성 역할 |

**제약조건 및 정책**

| **항목** | **설명** |
| --- | --- |
| 셀 리더 | 셀마다 활성 리더 최대 1명 |
| 셀 부리더 | 셀마다 활성 부리더 여러 명 허용 |
| 동일 역할 중복 | 동일 사용자·동일 조직·동일 역할의 활성 배정 중복 불가 |
| 셀 역할 겸임 | 동일 사용자는 동일 셀에서 리더·부리더 동시 수행 불가 |
| 셀 역할 담당자 | 해당 셀에 현재 소속된 평신도 |
| 팀 역할 담당자 | 해당 팀의 현재 구성원을 기준으로 관리하는 방식을 제안 |
| 역할 종료 | `ended_at` 기록 |
| 셀 이동 | 기존 셀의 활성 리더·부리더 역할 종료 |
| 조직 탈퇴 | 해당 조직의 활성 역할을 함께 종료하는 방식을 제안 |
| 시각 일관성 | `ended_at IS NULL OR ended_at >= assigned_at` |
| 사역팀 정원 | 팀장·부팀장의 활성 정원과 겸임 정책은 미결정 |

셀 리더 1명 제한을 사역팀에 자동 적용하지 않는다.

## 2-5. `clergy_profiles` — 목회자 상세 정보

목회자의 직책과 담당 사역 영역을 관리한다.

| **필드명** | **데이터 타입** | **필수** | **설명** |
| --- | --- | --- | --- |
| `user_id` | `bigint` | O | PK이자 FK → `users.user_id`. 자동 생성하지 않음 |
| `position` | `varchar(30)` | O | 목회자 직책 |
| `ministry_area` | `varchar(50)` | O | 담당 사역 영역 |
| `created_at` | `timestamptz` | O | 목회자 정보 생성 시각 |
| `updated_at` | `timestamptz` | O | 목회자 정보 수정 시각 |

**목회자 직책 코드**

| **값** | **설명** |
| --- | --- |
| `SENIOR_PASTOR` | 담임목사 |
| `PASTOR` | 목사 |
| `EVANGELIST` | 전도사 |

**담당 사역 영역 코드**

| **값** | **설명** |
| --- | --- |
| `CHURCH_WIDE` | 교회 전체 |
| `YOUTH` | 청년부 |
| `CHILDREN` | 아동부 |

**제약조건 및 정책**

| **항목** | **설명** |
| --- | --- |
| 사용자 관계 | 사용자당 최대 1개 |
| 기본 역할 | `CLERGY`인 사용자만 등록 가능 |
| 역할 변경 | 목회자 역할 변경 시 프로필 정보도 함께 처리 |
| 코드 확장 | 직책·사역 영역 확장 시 허용값과 관련 명세 갱신 |
| 조직 소속과 구분 | `ministry_area`는 목회 사역 영역이며 팀 가입은 `unit_memberships`에서 별도 관리 |

## 2-6. `community_units` — 셀·사역팀 통합 조직

새신자 그룹, 일반 셀, 사역팀, 중보기도팀을 하나의 조직 구조로 관리한다.

| **필드명** | **데이터 타입** | **필수** | **설명** |
| --- | --- | --- | --- |
| `unit_id` | `bigint` | O | 조직 PK |
| `unit_type` | `varchar(30)` | O | `NEWCOMER`, `CELL`, `MINISTRY`, `INTERCESSION` |
| `name` | `varchar(100)` | O | 조직 이름 |
| `cell_category` | `varchar(1)` | △ | 일반 셀 분류. `S`, `A`, `B`, `C` |
| `description` | `text` | X | 조직 소개 |
| `status` | `varchar(20)` | O | `ACTIVE`, `INACTIVE` |
| `created_at` | `timestamptz` | O | 조직 생성 시각 |
| `updated_at` | `timestamptz` | O | 조직 정보 수정 시각 |

**조직 유형 코드**

| **값** | **설명** |
| --- | --- |
| `NEWCOMER` | 새신자 그룹 |
| `CELL` | 일반 셀 |
| `MINISTRY` | 예배팀·찬양팀 등 사역팀 |
| `INTERCESSION` | 중보기도팀 |

**제약조건 및 정책**

| **항목** | **설명** |
| --- | --- |
| 일반 셀 분류 | `unit_type = 'CELL'`이면 `cell_category`는 `S/A/B/C` 중 하나 필수 |
| 나머지 조직 분류 | `unit_type <> 'CELL'`이면 `cell_category IS NULL` |
| 조직 이름 | 중복 허용. 식별은 `unit_id` 사용 |
| 소속 관리 | `unit_memberships`에서 관리 |
| 리더·부리더 | `user_roles`에서 관리 |
| 게시 대상 목록 | 현재 사용자가 소속된 활성 셀·사역팀을 함께 표시 |
| 게시 대상 선택 | 목록에서 하나만 선택 |
| 중보기도팀 | 별도 공개 범위의 수신 조직으로 관리 |
| 중보기도팀 일반 목록 | 중보기도팀을 ‘올릴 그룹’에도 표시할지는 미결정 |
| 생성·운영 | 조직 생성·가입 승인·비활성화 권한은 미결정 |
| 유형 변경 | 소속·역할·기도글 참조에 영향이 있으므로 변경 허용 정책은 미결정 |

독서모임 등 일반 모임을 초기 범위에 포함한다면 별도 조직 유형 추가 여부를 확정한다.

## 2-7. `unit_memberships` — 조직 소속

사용자의 셀·사역팀·중보기도팀 소속과 가입·종료 이력을 관리한다.

| **필드명** | **데이터 타입** | **필수** | **설명** |
| --- | --- | --- | --- |
| `unit_membership_id` | `bigint` | O | 소속 이력 PK |
| `unit_id` | `bigint` | O | 조직 FK → `community_units.unit_id` |
| `user_id` | `bigint` | O | 사용자 FK → `users.user_id` |
| `joined_at` | `timestamptz` | O | 가입 시각 |
| `ended_at` | `timestamptz` | X | 소속 종료 시각. NULL이면 현재 소속 |

**제약조건 및 정책**

| **항목** | **설명** |
| --- | --- |
| 현재 소속 | `ended_at IS NULL` |
| 활성 소속 중복 | 동일 `(unit_id, user_id)`의 현재 소속은 최대 1건 |
| 중복 방지 | `ended_at IS NULL` 조건의 부분 UNIQUE 인덱스로 보장 |
| 평신도 셀 소속 | `NEWCOMER`, `CELL`을 합쳐 활성 조직에 정확히 하나 소속 |
| 목회자 셀 소속 | 선택. 소속 시 `NEWCOMER`, `CELL`을 합쳐 최대 하나 |
| 사역팀 소속 | 여러 팀에 동시 소속 가능 |
| 중보기도팀 소속 | 동일 소속 테이블에서 관리. 복수 팀 가입 허용 여부는 미결정 |
| 재가입 | 이전 소속을 종료한 뒤 신규 소속 행 생성 |
| 소속 종료 | 기존 행의 `ended_at` 기록 |
| 시각 일관성 | `ended_at IS NULL OR ended_at >= joined_at` |
| 목록 조회 | 현재 소속과 조직 활성 상태를 함께 확인 |
| 게시 저장 검증 | 선택한 조직이 작성자의 현재 소속인지 서버에서 재검증 |
| 셀 이동 | 기존 소속 종료·신규 소속 생성·기존 셀 역할 종료를 하나의 트랜잭션으로 처리 |

‘셀 소속 정확히 하나’ 규칙은 다른 테이블의 조직 유형과 사용자 기본 역할까지 확인해야 하므로 단순 소속 중복 제약만으로 보장되지 않는다. 사용자별 동시 변경을 제어하는 트랜잭션 검증이 필요하며, DB 수준의 추가 강제 방식은 구현 설계에서 정한다.

## 2-8. `prayer_posts` — 기도 게시글

기도 제목·내용·응답 상태와 단일 공개 범위를 관리한다.

| **필드명** | **데이터 타입** | **필수** | **설명** |
| --- | --- | --- | --- |
| `prayer_id` | `bigint` | O | 기도 게시글 PK |
| `author_id` | `bigint` | O | 작성자 FK → `users.user_id` |
| `title` | `varchar(200)` | O | 기도 제목 |
| `content` | `text` | O | 기도 내용 |
| `visibility` | `varchar(20)` | O | `PRIVATE`, `UNIT_LEADERS`, `UNIT_MEMBERS`, `INTERCESSION` |
| `target_unit_id` | `bigint` | △ | ‘올릴 그룹’에서 선택한 조직 FK → `community_units.unit_id` |
| `intercession_unit_id` | `bigint` | △ | 실제 수신 중보기도팀 FK → `community_units.unit_id` |
| `status` | `varchar(20)` | O | `OPEN`, `ANSWERED`, `DELETED` |
| `answered_at` | `timestamptz` | X | 응답 완료 시각 |
| `created_at` | `timestamptz` | O | 작성 시각 |
| `updated_at` | `timestamptz` | O | 수정 시각 |
| `deleted_at` | `timestamptz` | X | 삭제 시각 |

`target_unit_id`와 `intercession_unit_id`는 서로 다른 역할의 참조다. 두 컬럼에 값이 있어도 공개 대상 두 곳을 합쳐 공개한다는 의미가 아니다.

**공개 범위 코드 — 변경된 화면 기준**

| **값** | **화면 표시** | **조회 가능한 사용자** |
| --- | --- | --- |
| `PRIVATE` | 나만 보기 | 작성자만 |
| `UNIT_LEADERS` | 그룹리더만 | 작성자 + 선택 조직의 활성 리더·부리더 + 사역자 |
| `UNIT_MEMBERS` | 그룹 | 작성자 + 선택 조직의 구성원 + 사역자 |
| `INTERCESSION` | 중보기도팀 | 작성자 + 수신 중보기도팀 구성원 + 사역자 |

화면의 ‘사역자’가 기존 `CLERGY` 전체를 의미하는지, 특정 담당 사역자를 의미하는지는 별도 확정이 필요하다.

‘나만 보기’는 변경된 화면의 문구에 따라 작성자 전용으로 정리한다. 기존 목회자의 전체 글 열람 요구를 예외로 유지하려면 화면 안내와 정책을 함께 다시 확정해야 한다.

**공개 범위별 필드 규칙**

| **공개 범위** | **`target_unit_id`** | **`intercession_unit_id`** |
| --- | --- | --- |
| `PRIVATE` | 개인 기도함 방식에서는 NULL — 제안 | NULL |
| `UNIT_LEADERS` | 선택 조직 필수 | NULL |
| `UNIT_MEMBERS` | 선택 조직 필수 | NULL |
| `INTERCESSION` | 선택 조직 기록 여부 미결정 | 수신 중보기도팀 필수 |

`PRIVATE`에서 조직을 선택하게 할지, `INTERCESSION`에서 ‘올릴 그룹’을 유지할지는 미결정이다. 확정 전에는 해당 조건을 최종 DB 제약으로 간주하지 않는다.

**상태 코드**

| **값** | **상태명** | **설명** | **변경 조건** |
| --- | --- | --- | --- |
| `OPEN` | 기도 중 | 최초 등록 상태 | 등록 시 자동 설정 |
| `ANSWERED` | 응답 완료 | 작성자가 기도 응답을 표시 | 작성자의 응답 완료 처리 |
| `DELETED` | 삭제 | Soft Delete 상태 | 삭제 권한에 따른 처리 |

**상태 변경에 따른 DB 처리**

| **사용자 동작** | **변경 필드** | **처리 내용** |
| --- | --- | --- |
| 기도글 등록 | `status`, 공개 관련 필드 | `OPEN` 설정 및 공개 범위·대상 저장 |
| 응답 완료 | `status`, `answered_at`, `updated_at` | `ANSWERED`로 변경하고 시각 기록 |
| 삭제 | `status`, `deleted_at`, `updated_at` | `DELETED`로 변경하고 시각 기록 |
| 내용 수정 | `title`, `content`, `updated_at` | 내용과 수정 시각 갱신 |
| 공개 범위 변경 | `visibility`, 대상 FK, `updated_at` | 새 범위에 맞게 대상 필드를 원자적으로 변경 |

**제약조건 및 정책**

| **항목** | **설명** |
| --- | --- |
| 공개 범위 선택 | 반드시 하나만 선택 |
| 게시 조직 선택 | 조직 공개 시 현재 소속된 활성 조직 하나만 선택 |
| 다중 선택 금지 | 여러 셀·사역팀 동시 게시 불가 |
| 범위 검증 | 클라이언트가 전달한 공개 범위와 대상 조합을 서버에서 검증 |
| 중보기도팀 검증 | 수신 조직은 활성 상태이며 `unit_type = 'INTERCESSION'`인지 검증 |
| 중보기도 공개 | `target_unit_id`의 구성원이라는 이유로 조회 허용하지 않음 |
| 중보기도팀 소속 | 작성자가 수신 팀 소속이어야 하는지는 별도 확정 |
| 최초 상태 | `OPEN` |
| 응답 완료 | 작성자만 처리 가능 |
| 삭제 권한 | 작성자 삭제 허용. 목회자 수정·삭제 권한은 미결정 |
| 삭제 방식 | Soft Delete |
| 삭제된 게시글 | 일반 목록·상세·댓글·반응 접근에서 제외 |
| 대상 유지 | 작성자가 조직을 이동·탈퇴해도 기존 대상 FK는 자동 변경하지 않는 방식을 제안 |
| 트랜잭션 | 공개 범위와 관련 FK 변경을 하나의 트랜잭션으로 처리 |
| 전체 공개 | 최신 화면에는 포함하지 않음. 필요 시 별도 요구사항으로 재설계 |

## 2-9. `prayer_comments` — 댓글

기도 게시글의 댓글과 익명 여부를 관리한다.

| **필드명** | **데이터 타입** | **필수** | **설명** |
| --- | --- | --- | --- |
| `comment_id` | `bigint` | O | 댓글 PK |
| `prayer_id` | `bigint` | O | 기도글 FK → `prayer_posts.prayer_id` |
| `author_id` | `bigint` | O | 실제 작성자 FK → `users.user_id` |
| `content` | `text` | O | 댓글 내용 |
| `is_anonymous` | `boolean` | O | 익명 여부. 기본값 `false` |
| `created_at` | `timestamptz` | O | 댓글 작성 시각 |
| `updated_at` | `timestamptz` | O | 댓글 수정 시각 |
| `deleted_at` | `timestamptz` | X | 댓글 삭제 시각 |

**제약조건 및 정책**

| **항목** | **설명** |
| --- | --- |
| 댓글 작성 | 현재 조회 권한이 있는 기도글에만 작성 가능 |
| 댓글 조회 | 부모 기도글 조회 권한을 확인 |
| 익명 댓글 | `is_anonymous = true` |
| 작성자 정보 | 익명 댓글도 실제 작성자 ID 저장 |
| 익명 정보 노출 | 일반 조회 API에서 작성자 ID·이름·프로필 이미지 비노출 |
| 관리자 익명 열람 | 실제 작성자 열람 범위와 감사 정책은 미결정 |
| 댓글 삭제 | Soft Delete |
| 삭제 여부 | `deleted_at IS NULL`이면 정상 |
| 공개 범위 변경 | 댓글 조회에도 변경된 부모 기도글 권한 적용 |

## 2-10. `prayer_reactions` — 기도 반응

기도글의 ‘기도했습니다’ 반응을 관리한다.

| **필드명** | **데이터 타입** | **필수** | **설명** |
| --- | --- | --- | --- |
| `prayer_id` | `bigint` | O | 복합 PK, FK → `prayer_posts.prayer_id` |
| `user_id` | `bigint` | O | 복합 PK, FK → `users.user_id` |
| `created_at` | `timestamptz` | O | 반응 등록 시각 |

**제약조건 및 정책**

| **항목** | **설명** |
| --- | --- |
| PK | `(prayer_id, user_id)` 복합 PK |
| 반응 등록 | ‘기도했습니다’ 버튼 클릭 시 행 생성 |
| 중복 반응 | 사용자당 기도글별 최대 1회 |
| 반응 취소 | 해당 행 삭제 |
| 접근 권한 | 현재 조회 권한이 있는 기도글에만 반응 가능 |

## 2-11. `refresh_tokens` — Refresh Token 관리

소셜 로그인 이후 서비스의 로그인 유지와 Access Token 재발급을 관리한다.

| **필드명** | **데이터 타입** | **필수** | **설명** |
| --- | --- | --- | --- |
| `refresh_token_id` | `bigint` | O | Refresh Token PK |
| `user_id` | `bigint` | O | 사용자 FK → `users.user_id` |
| `token_hash` | `varchar(64)` | O | Refresh Token의 SHA-256 해시값, UNIQUE |
| `token_family_id` | `uuid` | O | Rotation 시 동일 로그인 세션을 식별하는 UUID |
| `expires_at` | `timestamptz` | O | 만료 시각 |
| `revoked_at` | `timestamptz` | X | 무효화 시각 |
| `last_used_at` | `timestamptz` | X | 마지막 사용 시각 |
| `created_at` | `timestamptz` | O | 발급 시각 |

**제약조건 및 정책**

| **항목** | **설명** |
| --- | --- |
| 사용자 관계 | 사용자 1명에게 여러 Refresh Token 허용 |
| 토큰 저장 | 원문 저장·로그 출력 금지, SHA-256 해시 저장 |
| 토큰 해시 | UNIQUE |
| 클라이언트 저장 | Refresh Token은 HttpOnly 쿠키 |
| Access Token 저장 | 클라이언트 메모리 |
| 서버 인증 | Spring Security `STATELESS` 유지 |
| 유효기간 | 초기 권장값 14일. 최종 정책은 미결정 |
| 재발급 | Refresh Token Rotation 적용 |
| 기존 토큰 | 재발급 성공 시 무효화 |
| 로그아웃 | 해당 로그인 세션의 Token Family 무효화 |
| 전체 로그아웃 | 사용자의 모든 Refresh Token 무효화 |
| 재사용 탐지 | 무효화된 토큰 재사용 시 동일 Token Family 무효화 |
| 트랜잭션 | 기존 토큰 무효화 및 신규 토큰 생성을 원자적으로 처리 |
| 동시 재발급 | 동일 토큰에서 여러 유효한 후속 토큰이 발급되지 않도록 제어 |
| 만료 토큰 정리 | 재사용 탐지에 필요한 보존 기간을 정한 뒤 배치 정리 |
| 소셜 토큰과 구분 | 외부 제공자의 토큰과 서비스 Refresh Token은 별개 |

# 3. 테이블 관계 정의서

| **번호** | **부모 테이블** | **자식 테이블** | **관계** | **FK** |
| --- | --- | --- | --- | --- |
| 1 | `users` | `social_accounts` | 1:N | `user_id` |
| 2 | `users` | `refresh_tokens` | 1:N | `user_id` |
| 3 | `roles` | `users` | 1:N | `base_role_id` |
| 4 | `roles` | `user_roles` | 1:N | `role_id` |
| 5 | `users` | `user_roles` | 1:N | `user_id` |
| 6 | `community_units` | `user_roles` | 1:N | `unit_id` |
| 7 | `users` | `clergy_profiles` | 1:0..1 | `user_id` |
| 8 | `community_units` | `unit_memberships` | 1:N | `unit_id` |
| 9 | `users` | `unit_memberships` | 1:N | `user_id` |
| 10 | `users` | `prayer_posts` | 1:N | `author_id` |
| 11 | `community_units` | `prayer_posts` | 1:N | `target_unit_id` |
| 12 | `community_units` | `prayer_posts` | 1:N | `intercession_unit_id` |
| 13 | `prayer_posts` | `prayer_comments` | 1:N | `prayer_id` |
| 14 | `users` | `prayer_comments` | 1:N | `author_id` |
| 15 | `prayer_posts` | `prayer_reactions` | 1:N | `prayer_id` |
| 16 | `users` | `prayer_reactions` | 1:N | `user_id` |

`prayer_posts`의 조직 FK는 공개 범위에 따라 NULL일 수 있다. 각각의 FK에 대해 기도글 한 건은 조직을 최대 하나 참조한다.

가입 완료 사용자는 소셜 인증 수단을 최소 1개 갖도록 서비스 트랜잭션에서 보장한다. 평신도 가입 시 필수 셀 소속도 함께 생성한다.

# 4. 단일 공개 범위 저장 및 조회

## 4-1. 화면 선택 방식

| **항목** | **선택 방식** |
| --- | --- |
| 공개 범위 | 나만 보기·그룹리더만·그룹·중보기도팀 중 하나 |
| 올릴 그룹 | 현재 소속된 활성 셀·사역팀 목록에서 하나 |
| 나만 보기의 조직 선택 | 미결정. 개인 기도함에 저장하고 조직 선택을 숨기는 방식 제안 |
| 중보기도 공개의 조직 선택 | ‘올릴 그룹’을 유지할지 숨길지 미결정 |
| 수신 중보기도팀 | 실제 수신 팀을 식별하여 저장. 사용자 선택 또는 서버 배정 방식은 미결정 |

화면의 ‘그룹’은 사용자에게 보여주는 표현이며, DB에서는 `unit` 식별자를 사용한다.

## 4-2. 저장 예시

다음 예시는 ‘나만 보기’를 개인 기도함에 저장하고, 중보기도 공개에서는 게시 조직을 기록하지 않는 제안 기준이다.

**`community_units` 예시**

| unit_id | name | unit_type |
| --- | --- | --- |
| 10 | 유비크 3셀 | `CELL` |
| 20 | 예배팀 | `MINISTRY` |
| 30 | 중보기도팀 | `INTERCESSION` |

**`prayer_posts` 예시**

| prayer_id | visibility | target_unit_id | intercession_unit_id | 의미 |
| --- | --- | --- | --- | --- |
| 100 | `PRIVATE` | NULL | NULL | 작성자만 조회 |
| 101 | `UNIT_LEADERS` | 10 | NULL | 유비크 3셀 리더·부리더와 사역자에게 공개 |
| 102 | `UNIT_MEMBERS` | 20 | NULL | 예배팀 구성원과 사역자에게 공개 |
| 103 | `INTERCESSION` | NULL | 30 | 중보기도팀 구성원과 사역자에게 공개 |

중보기도 공개에서 ‘올릴 그룹’을 유지하기로 결정하면 `target_unit_id`에 선택 조직을 기록할 수 있다. 이 경우에도 해당 조직 구성원에게 조회 권한을 부여하지 않는다.

## 4-3. 조회 권한

삭제되지 않은 기도글에 대해 활성 사용자를 대상으로 공개 범위별 권한을 판단한다.

| **공개 범위** | **조회 허용 조건** |
| --- | --- |
| `PRIVATE` | 작성자 본인 |
| `UNIT_LEADERS` | 작성자 또는 대상 조직의 활성 리더·부리더 또는 사역자 |
| `UNIT_MEMBERS` | 작성자 또는 대상 조직의 현재 구성원 또는 사역자 |
| `INTERCESSION` | 작성자 또는 수신 중보기도팀의 현재 구성원 또는 사역자 |

조회 시점의 현재 소속·역할을 사용하는 방식은 제안이며, 신규 구성원의 과거 글 열람 정책과 함께 확정한다.

**공통 접근 규칙**

| **항목** | **설명** |
| --- | --- |
| 공개 범위 분기 | 선택된 `visibility`에 해당하는 규칙만 적용 |
| 중보기도 분리 | 게시 조직 소속을 중보기도 공개의 조회 조건으로 사용하지 않음 |
| 목록 조회 | 권한 조건을 적용한 뒤 페이지를 나눔 |
| 상세 조회 | 목록과 동일한 권한 판단 사용 |
| 댓글·반응 | 부모 기도글의 현재 조회 권한 확인 |
| 첨부파일 | 기능 도입 시 부모 기도글 권한에 따라 다운로드 허용 |
| 권한 변경 | 조직 소속·역할·공개 범위 변경을 현재 조회에 반영 |
| 사역자 권한 | 대상 정의와 전체·담당 조직 범위를 확정한 후 적용 |

## 4-4. 소속 변경 처리 제안

다음은 조회 시점의 현재 소속·역할을 기준으로 하는 제안이다.

| **상황** | **제안 처리** |
| --- | --- |
| 작성자의 셀 이동 | 기존 기도글의 대상 조직 유지 |
| 작성자의 사역팀 탈퇴 | 기존 기도글의 대상 조직 유지 |
| 조회자의 조직 탈퇴 | 해당 조직 구성원 자격으로 조회할 수 없음 |
| 셀 리더 교체 | 현재 활성 리더·부리더에게 리더 공개 글 조회 권한 부여 |
| 조직 신규 가입 | 해당 조직에 공개된 과거 기도글도 조회 가능 |
| 중보기도팀 탈퇴 | 해당 수신 팀 구성원 자격으로 조회할 수 없음 |
| 조직 비활성화 | 해당 조직의 구성원·리더 자격을 통한 조회 차단 |
| 작성자 본인 | 조직 소속 종료와 관계없이 자신의 삭제되지 않은 글 조회 가능 |

신규 구성원에게 과거 글까지 공개하는 정책은 민감한 결정이므로 구현 전에 확정한다.

# 5. 소셜 로그인 흐름

1. 사용자가 소셜 제공자에서 인증한다.
2. 백엔드가 제공자의 인증 결과를 검증한다.
3. `(provider, provider_user_id)`로 `social_accounts`를 조회한다.
4. 기존 사용자라면 사용자 상태를 확인한다.
5. 신규 사용자라면 필수 정보 추가 입력과 셀 배정 절차를 진행한다.
6. 가입 완료 시 `users`, 최초 `social_accounts`, 필수 `unit_memberships`를 하나의 트랜잭션으로 생성한다.
7. 서비스 Access Token과 Refresh Token을 발급한다.
8. Refresh Token 해시를 `refresh_tokens`에 저장한다.
9. 로그인 이후 조직 선택 목록은 현재 소속된 활성 조직을 기준으로 조회한다.

클라이언트가 단순 제출한 소셜 사용자 ID를 인증 증거로 신뢰하지 않는다. 외부 제공자의 토큰과 우리 서비스가 발급하는 토큰을 구분한다.

목회자는 셀 소속이 선택이므로 가입 시 필수 소속 생성에서 예외로 처리한다.

# 6. 프로젝트 반영 범위 (2026-11-29)

`V1__initial_schema.sql`은 위 11개 테이블, FK, 허용 상태값, 대소문자 무시 이메일 UNIQUE, 활성 소속 중복 방지와 확정된 셀 역할 정원을 생성한다. 업무 Entity·서비스·API는 아직 없다.

- 역할 코드·유형·ID는 역할별 인덱스의 기준이므로 UPDATE를 금지하고, 설명만 변경할 수 있다. 역할 식별자 변경이 필요하면 새 마이그레이션에서 인덱스와 함께 변경한다.
- 초기 역할은 `LAY`, `CLERGY`, `CELL_LEADER`, `CELL_ASSISTANT`만 등록한다. 사역팀 역할 코드는 제안이므로 초기 데이터에 넣지 않는다.
- 소셜 제공자 최종 목록은 미결정이므로 `provider` 허용 목록을 CHECK로 고정하지 않는다.
- 조직 공개에는 `target_unit_id`, 중보기도 공개에는 `intercession_unit_id`를 요구하고, 중보기도 공개 외에는 수신 팀 FK를 금지한다. `PRIVATE`·`INTERCESSION`의 게시 조직 NULL 여부는 확정하지 않는다.
- 상태와 삭제 시각의 일관성을 검증한다. 삭제된 응답 완료 글의 `answered_at`은 보존할 수 있다.
- 기본 역할 참조, 조직 역할 유형, 셀 리더 정원·겸임 제한은 DB 트리거와 부분 UNIQUE 인덱스로 보장한다. 셀 부리더 정원은 제한하지 않는다.
- 평신도 셀 소속 정확히 하나, 가입 완료 사용자의 소셜 계정 최소 하나, 역할 담당자의 현재 소속·평신도 여부, 조직별 역할 허용 유형, 목회자 프로필 일치, 대상 조직 활성·유형·작성자 소속은 향후 서비스 트랜잭션에서 검증해야 한다. 이 마이그레이션만으로 보장되지 않는다.
- 조회 권한, 익명 응답 정보 제거, 토큰 Rotation은 스키마만으로 구현되지 않는다. 관련 API 구현 시 정책과 테스트를 추가한다.
- 기존 개발·운영 DB에는 직접 접속하거나 적용하지 않았다. 애플리케이션 시작 시 Flyway가 미적용 버전을 실행한다.

## V4~V5 인증 통합

V4는 기존 auth 스키마에 맞춰 birth를 선택값으로, phone_number를 필수값으로 변경한다. V5는 users.gender와 users_temp/unit_memberships_temp/user_roles_tmp를 추가한다. 상세 제약과 명단 동기화·업그레이드 절차는 [인증·기도 통합 안내](auth-prayer-integration.md)를 따른다. 기존 표의 필수 여부와 충돌하면 적용된 마이그레이션을 우선한다.
