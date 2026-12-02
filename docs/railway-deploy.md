# Railway 임시 배포 체크리스트 (백엔드)

프론트엔드는 Vercel, 백엔드는 Railway. 프론트의 `/api/*` 라우트가 Vercel 서버에서 `API_BASE_URL`로 백엔드를 호출합니다.

## 0. 사전 준비
- [ ] 백엔드 전용 GitHub 저장소 생성 (`frontend/`, `target/`, 비밀 파일은 `.gitignore`로 제외됨)
- [ ] `src/main/resources/application-local.properties`가 커밋 대상에 **없는지** 확인 (`git status`)
- [ ] 이 저장소 루트에 `Dockerfile`, `railway.json`, `.env.example`이 있는지 확인

## 1. Railway 프로젝트 구성
1. New Project → Deploy from GitHub repo → 백엔드 저장소 선택 (`railway.json`이 Dockerfile 빌드를 지정함)
2. 같은 프로젝트에 **MySQL** 서비스 추가
3. (선택) **Redis** 서비스 추가. 없어도 동작하며, 순위는 DB에서 읽습니다.
4. 백엔드 서비스 → Settings → **Region**: 아시아(싱가포르) 또는 유럽. **미국 리전 금지** (Binance 선물 API가 미국 IP를 차단)
5. 백엔드 서비스 → Networking → **Generate Domain** (`https://<이름>.up.railway.app`)

## 2. 백엔드 환경변수 (Variables)
| 변수 | 값 | 필수 |
|---|---|---|
| `DB_URL` | `jdbc:mysql://${{MySQL.MYSQLHOST}}:${{MySQL.MYSQLPORT}}/${{MySQL.MYSQLDATABASE}}?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC&characterEncoding=UTF-8` | O |
| `DB_USERNAME` | `${{MySQL.MYSQLUSER}}` | O |
| `DB_PASSWORD` | `${{MySQL.MYSQLPASSWORD}}` | O |
| `AES_SECRET_KEY` | 32자 이상 랜덤 문자열 (`openssl rand -base64 48`). 한 번 정하면 바꾸지 마세요. 바꾸면 저장된 API 키를 복호화할 수 없습니다. | O |
| `CORS_ALLOWED_ORIGINS` | 비워 두거나 실제 Vercel 도메인 하나 (예: `https://project-fflc.vercel.app`). 프론트가 서버 프록시로 호출하므로 보통 비워도 됩니다. `*.vercel.app` 같은 와일드카드는 쓰지 마세요. | 선택 |
| `ADMIN_SECRET_KEY` | 랜덤 문자열 (`openssl rand -base64 32`). 시즌 생성·`/api/v1/accounts/**` 관리자 API를 `X-Admin-Secret` 헤더로만 열어 줍니다. 비워 두면 관리자 API는 전부 닫힙니다. | 권장 |
| `PROXY_SHARED_SECRET` | 랜덤 문자열. **Vercel의 같은 이름 변수와 값이 같아야 합니다.** 프록시가 실제 방문자 IP를 넘겨 IP별 레이트리밋이 동작하게 합니다. 없으면 모든 방문자가 Vercel IP 하나로 묶여 제한이 함께 걸립니다. | 권장 |
| `REDIS_HOST` / `REDIS_PORT` / `REDIS_PASSWORD` | Redis 서비스를 추가했을 때만 (`${{Redis.REDISHOST}}` 등) | 선택 |
| `SYNC_FIXED_DELAY_MS` | `60000` (1분) | 선택 |

- `PORT`는 Railway가 주입하므로 설정하지 않습니다.
- 위 필수 4개 중 하나라도 비면 앱이 `Missing required environment variables: ...` 로그를 남기고 즉시 종료합니다.
- `AES_SECRET_KEY`는 **로컬 개발용 값을 재사용하지 마세요.**

## 3. 배포 확인
```bash
curl https://<백엔드 도메인>/api/health          # {"status":"UP",...}
curl https://<백엔드 도메인>/api/v1/leaderboard   # []
```
- 헬스체크(`/api/health`)가 통과하지 않으면 Railway가 배포를 실패 처리합니다. Deploy Logs에서 시작 오류를 확인하세요.

## 4. Vercel 연결
1. Vercel 프로젝트 → Settings → Environment Variables → `API_BASE_URL` = `https://<백엔드 도메인>` (Production)
2. **Redeploy** (환경변수는 재배포해야 반영됨)
3. 브라우저에서 확인: 회원가입 → 참여하기 → 순위 현황

## 5. 알아둘 제약
- **API 키 IP 제한:** Railway 아웃바운드 IP는 기본적으로 고정이 아닙니다. 유저가 IP 화이트리스트를 걸면 키 검증이 실패합니다. 임시 배포 중에는 "IP 제한 없이 발급"으로 안내하거나 고정 IP 옵션을 확인하세요.
- **DB는 새로 시작:** 로컬 MySQL의 유저·계정은 이전되지 않습니다. 테이블은 첫 기동 때 `ddl-auto=update`로 생성됩니다.
- **로컬 백엔드와 동시 운영:** 같은 거래소 키로 로컬과 Railway가 동시에 동기화하지 않도록 로컬은 `SYNC_ENABLED=false`로 두세요.
- **메모리:** JVM은 `-Xmx256m` 기준입니다. 서비스 메모리가 512MB 이상이면 안전합니다.
- **임시 배포 종료:** 서비스를 지우거나 Vercel `API_BASE_URL`을 되돌리기 전까지 계속 과금/동기화됩니다.
