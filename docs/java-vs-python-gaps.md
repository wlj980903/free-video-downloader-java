# Java vs Python — feature gap list

Compared: `E:\idea\free-video-downloader\backend` (Python/FastAPI) vs `E:\idea\free-video-downloader-java\backend-java` (Spring Boot 2.7 / Java 8).

Python tree is **untouched**. Status as of 2026-12-04 (Asia/Shanghai).

Legend: **Done** = Java now matches behavior reasonably · **Partial** · **Open / blocker**

---

## API surface

| Area | Python | Java | Status |
|------|--------|------|--------|
| Health | `GET /api/health` | Same | **Done** (dedicated `HealthController`, no JWT/DB) |
| Parse / download / direct-url | `/api/parse`, `/download`, `/direct-url` | Same | **Done** |
| Thumbnail proxy | `/api/proxy/thumbnail` | Same | **Done** |
| Auth | `/api/auth/register\|login\|me` | Same (bcrypt + JWT HS256 72h) | **Done** |
| Summarize / chat SSE | `/api/summarize`, `/api/chat` | Same + DeepSeek | **Done** |
| Payment | checkout / webhook / orders | Same (Stripe) | **Done** |
| Meeting | upload / jobs / summarize SSE | Same routes | **Partial** (see whisper) |

---

## Behavioral / infra gaps

### Douyin WAF challenge solver

| | |
|--|--|
| Python | `_solve_waf_and_retry`: parse `wci`/`cs`, SHA-256 PoW, set cookie, retry share page |
| Java (before) | Share-page path had TODO; failed when HTML was WAF interstitial |
| Java (now) | **Done** — ported PoW solver in `DouyinParserService` |
| Notes | Public API path still preferred; WAF only matters when API fails |

### YouTube cookies-from-browser

| | |
|--|--|
| Python | `YTDLP_COOKIES_FILE` or `yt_dlp.cookies.extract_cookies_from_browser` (default Edge) + login cookie check |
| Java (before) | Cookie **file** only (`YTDLP_COOKIES_FILE`) |
| Java (now) | **Done** — passes `--cookies-from-browser` when no file; default `edge`; YouTube login cookie heuristic via yt-dlp error messaging |
| Notes | Headless/service accounts: prefer Netscape cookie file. Browser lock on Windows can still fail (same as yt-dlp CLI). |

### Meeting transcription (faster-whisper)

| | |
|--|--|
| Python | In-process `faster_whisper.WhisperModel` (small/int8/cpu) |
| Java | No JVM port of faster-whisper |
| Java (now) | **Partial** — (1) `WHISPER_CLI` = whisper.cpp; (2) optional `scripts/faster_whisper_transcribe.py` via `WHISPER_PYTHON` / auto `python` |
| **Blocker** | True in-JVM parity needs a native/ONNX model stack or always depending on Python sidecar. Documented as open for air-gapped Java-only hosts. |

### VIP date math (`relativedelta`)

| | |
|--|--|
| Python | `relativedelta(months=1)` / `years=1` from current VIP end |
| Java (before) | +30 / +365 days |
| Java (now) | **Done** — `ZonedDateTime.plusMonths(1)` / `plusYears(1)` |

### Error envelopes

| | |
|--|--|
| Python | FastAPI `HTTPException(detail={success, error})` for parse/download/direct-url; plain `detail` string elsewhere |
| Java | `ApiExceptionHandler` wraps BAD_REQUEST as `{detail:{success:false,error}}` |
| Status | **Done** for main video paths; auth/payment use `{detail: string}` like FastAPI |

### Env / config

| | |
|--|--|
| Python | `.env` via `python-dotenv`; SQLite only |
| Java (before) | `.env` via `DotEnvLoader`; SQLite only |
| Java (now) | **Done** — profiles `dev` (SQLite) / `prod` (MySQL); secrets via env; Flyway on MySQL; Actuator; Docker Compose |

### Enterprise deployability

| Item | Status |
|------|--------|
| Spring Boot 2.7 / Java 8 | **Done** |
| Profile-based config | **Done** (`dev`/`prod`) |
| MySQL primary + HikariCP | **Done** (`prod`) |
| SQLite optional local | **Done** (`dev`, default) |
| Layered packages | **Done** (controller/service/repository/config/security) |
| Actuator health | **Done** (`/actuator/health`) |
| Structured logging | **Done** (`logback-spring.xml`) |
| Externalized secrets | **Done** (env / `.env`, no secrets in yml) |
| Dockerfile + docker-compose (MySQL) | **Done** |
| Deploy README | **Done** (`README.md`) |

---

## Still open / true blockers

1. **In-process faster-whisper without Python** — needs separate model runtime; use CLI or Python helper.
2. **Stripe live ops** — needs user Stripe keys/webhook endpoint; code parity exists.
3. **Douyin API churn** — both stacks depend on undocumented public endpoints; WAF PoW may change.
4. **Nested/old copies** — canonical code: `E:\idea\free-video-downloader-java\backend-java` (not the accidental nested `backend-java\backend-java`).

---

## What the user must configure

| Variable | Required for | Example |
|----------|--------------|---------|
| `SPRING_PROFILES_ACTIVE` | prod MySQL | `prod` (default `dev` = SQLite) |
| `MYSQL_HOST` / `MYSQL_PORT` / `MYSQL_DATABASE` / `MYSQL_USER` / `MYSQL_PASSWORD` | prod | see `.env.example` |
| `DEEPSEEK_API_KEY` | AI summarize/chat/meeting notes | `sk-...` |
| `JWT_SECRET` | auth (prod) | long random string |
| `YTDLP_PATH` / `FFMPEG_PATH` / `FFPROBE_PATH` | video (if not on PATH) | Windows full paths |
| `YTDLP_COOKIES_FILE` or `YTDLP_COOKIES_FROM_BROWSER` | YouTube | file preferred for servers |
| `WHISPER_CLI` or Python + `faster-whisper` | meeting STT | see README |
| `STRIPE_*` / `FRONTEND_URL` | payments | Stripe dashboard |

---

## How to run with MySQL

```bat
cd E:\idea\free-video-downloader-java\backend-java
copy .env.example .env
REM set SPRING_PROFILES_ACTIVE=prod and MYSQL_* in .env
docker compose up -d mysql
mvn -DskipTests spring-boot:run
```

Or full stack: `docker compose up --build`.

Health: `http://127.0.0.1:8000/api/health` and `http://127.0.0.1:8000/actuator/health`.
