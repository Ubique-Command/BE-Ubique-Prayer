<!--
목적: 프론트 API 연동용 로컬 DB·백엔드와 개발 인증 사용법을 안내한다.
대상: 프론트엔드·백엔드 개발자.
관리: 로컬 실행·인증 설정 변경 시 Compose·스크립트와 함께 갱신한다.
-->

# 로컬 API 연동 환경

백엔드 `http://localhost:8080`, 프론트 `http://localhost:3000`, PostgreSQL `127.0.0.1:5432`를 사용한다. Swagger UI는 `http://localhost:8080/swagger-ui/index.html`, API 명세는 [prayer-api.md](prayer-api.md)를 참고한다.

## 시작·종료

BE-Ubique-Prayer에서 실행한다. 최초에는 .env.example을 .env로 복사하고 개발용 DB 비밀번호를 설정한다. 기존 .env는 덮어쓰지 않는다.

```sh
python3 scripts/dev-token.py
docker compose -f compose.yaml -f compose.dev.yaml up --build -d --wait --wait-timeout 180
docker compose -f compose.yaml -f compose.dev.yaml exec -T postgres sh -c 'exec psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB"' < scripts/dev-seed.sql
```

seed는 **로컬 Compose postgres 전용 합성 데이터**다. 기존 데이터를 초기화하지 않고 중복 삽입을 건너뛴다. 공용·운영 DB에는 실행하지 않는다.

종료는 `docker compose -f compose.yaml -f compose.dev.yaml stop`, 다시 시작은 동일한 `up -d --wait`다. postgres_data 볼륨은 재실행 이후에도 유지된다. 볼륨 삭제 옵션을 사용하지 않는다.

## 프론트 요청과 개발 토큰

FE `.env.local`에는 `NEXT_PUBLIC_API_BASE_URL=http://localhost:8080`을 둔다. 실행 중인 Next.js가 변경을 반영하지 못하면 개발 서버를 다시 시작한다. 기도 화면의 API 연결은 완료되었다. 개발 계정 선택·인증 환경변수는 FE/docs/api-integration.md를 따른다.

소셜 로그인·서비스 토큰 발급 API가 아직 없으므로, 개발 환경에서는 `scripts/dev-token.py`가 호스트에서 RS256 토큰을 서명한다. 토큰·키는 Git에서 제외된 `.local/`에만 저장한다. private key는 백엔드 컨테이너에 전달하지 않으며, 백엔드는 public key로 검증한다. 사용자 ID 헤더 등 인증 우회는 추가하지 않는다.

`.local/tokens.json`의 `users.member.accessToken`을 읽어 `Authorization: Bearer <accessToken>` 헤더로 요청한다. 토큰은 기본 12시간이며 만료되면 위 Python 명령으로 갱신한다. 토큰을 NEXT_PUBLIC 환경변수나 소스에 넣거나 로그에 출력하지 않는다. 프론트 개발 중에는 메모리의 인증 상태에 주입한다. 키를 삭제·재생성하면 백엔드도 다시 생성해 새 공개 키를 읽게 한다.

| tokens.json 이름 | 사용자 ID | 용도 |
| --- | --- | --- |
| member | 900001 | 일반 셀원, 다른 사람 기도·마음 전송 및 본인 글 수정 |
| author | 900002 | 예시 글 작성자, 받은 마음 조회 |
| leader | 900003 | 셀 리더·IT사역팀 팀장 |
| clergy | 900004 | 사역자 |
| intercessor | 900005 | 중보기도팀 구성원 |

그룹 ID는 셀 900001 / 사역팀 900002 / 중보기도팀 900003이다. 예시 글 900001은 타인 셀 공개 글, 900002는 member의 사역팀 글, 900003은 중보기도 요청, 900004는 member의 개인 글이다. 프론트에서는 ID를 고정하지 말고 options·목록 API에서 가져온다.

CORS는 로컬 override에서 `http://localhost:3000`, `http://127.0.0.1:3000`만 허용한다. 운영 기본 설정은 허용 origin이 없는 상태다. 쿠키 인증을 사용하지 않으므로 Axios withCredentials는 필요 없다. CORS 허용은 인증을 대신하지 않는다.

compose.dev.yaml의 중보기도 수신 팀 설정은 **로컬 개발 DB**의 900003을 사용한다. 실제 서비스의 수신 팀 결정과는 별개다.

[Spring Security CORS 구성](https://docs.spring.io/spring-security/reference/servlet/integrations/cors.html)을 따른다.

## 인증 통합 이후 변경

현재는 User 인증의 HS256 토큰을 기도 API에서도 사용한다. 위의 RSA 개발 키와 소셜 미구현 설명은 이전 개발 흐름이다. 최신 실행·업그레이드·토큰·Redis·명단 적재·redirect 계약은 [인증·기도 통합 안내](auth-prayer-integration.md)를 따른다. `compose.dev.yaml`은 더 이상 RSA 공개 키를 마운트하지 않는다.
