<!--
목적: 개발 환경과 스키마 적용·검증 방법을 안내한다.
대상: 프로젝트 개발자.
관리: 실행 방법과 구현 상태 변경 시 함께 갱신한다.
-->

# Flyway 마이그레이션 작성 안내

이 폴더에는 DB 스키마를 변경하는 버전별 SQL 파일을 추가합니다.
`V1__initial_schema.sql`은 조직 통합 명세의 11개 업무 테이블과 초기 역할을 생성합니다.
`V2__prayer_screen_features.sql`은 기도 화면용 필드·날짜별 기도 PK와 카테고리·받은 마음·응답/근황 테이블을 추가합니다.
`V3__ministry_leader_roles.sql`은 확정된 팀장·부팀장 역할을 추가합니다.
최신 API 정책과 데이터 보존 방식은 [기도 API 명세](../../../../../docs/prayer-api.md)를 확인합니다.
미결정 정책과 서비스 검증이 필요한 항목은 [DB 상세 명세](../../../../../docs/database.md)를 확인합니다.

## 파일 이름

```text
V1__initial_schema.sql
V2__add_new_columns.sql
```

- `V` 다음에 순서대로 증가하는 버전을 사용합니다.
- 버전과 설명 사이에는 밑줄 두 개(`__`)를 사용합니다.
- SQL 파일은 UTF-8로 저장합니다.
- 처음 업무 스키마를 만들 때 ERD를 기준으로 `V1__initial_schema.sql`을 작성합니다.
- 이미 DB에 적용된 SQL 파일은 수정하지 않고, 다음 버전 파일을 추가합니다.
  Flyway가 저장된 체크섬과 파일 내용을 비교하기 때문입니다.
- 파일은 Spring Boot 시작 시 자동 적용되며, JPA 초기화보다 먼저 실행됩니다.

## 스키마 관리 원칙

- JPA의 `ddl-auto=validate`를 유지합니다.
- 스키마 변경은 이 폴더의 Flyway SQL로 관리합니다.
- 별도의 `schema.sql`, `data.sql`, Docker 초기화 스크립트로 같은 업무 스키마를 만들지 않습니다.
- 기존 테이블이 있는 DB에 처음 도입할 때는 팀과 기준 버전 도입 방식을 합의합니다.
  현재 `baseline-on-migrate=false`여서 기존 스키마를 자동으로 기준 버전 처리하지 않습니다.
- `clean-disabled=true`로 Flyway의 스키마 일괄 삭제 기능을 비활성화했습니다.

## 적용 이력 확인

서버를 실행한 뒤 PostgreSQL에서 조회합니다.

```sql
SELECT installed_rank, version, description, type, success
FROM flyway_schema_history
ORDER BY installed_rank;
```

정상 적용 후 버전 `1`, `2`, `3`의 성공 이력을 확인합니다.
