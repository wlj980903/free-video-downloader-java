# SaveAny Java Backend (Spring Boot 2.7 / Java 8)

Canonical path: `E:\idea\free-video-downloader-java\backend-java`  
Python FastAPI tree is **not** modified.

Default HTTP port **8000** (Vite `/api` proxy compatible).

## Profiles

| Profile | DB | Schema | Typical use |
|---------|----|--------|-------------|
| `dev` (default) | SQLite `./data/app.db` | `schema.sql` | Local IDEA / Windows |
| `prod` | MySQL 8 | Flyway `db/migration` | Docker / enterprise |

## Quick start — MySQL via Docker Compose

Requires Docker Desktop (or Docker Engine + Compose plugin).

```bat
cd E:\idea\free-video-downloader-java\backend-java
copy .env.example .env
REM edit .env: JWT_SECRET, AI_API_KEY or DEEPSEEK_API_KEY, MYSQL_PASSWORD
docker compose up --build
```

Then:

- App: `http://127.0.0.1:8000/api/health`
- Actuator: `http://127.0.0.1:8000/actuator/health`
- MySQL: host port `${MYSQL_PORT:-3306}`

Compose waits for MySQL health, then starts the backend (Flyway migrates automatically).

### Host app + Compose MySQL only

```bat
docker compose up -d mysql
set SPRING_PROFILES_ACTIVE=prod
set MYSQL_HOST=127.0.0.1
set MYSQL_USER=saveany
set MYSQL_PASSWORD=saveany
set MYSQL_DATABASE=saveany
set JWT_SECRET=your-long-random-secret-at-least-32-chars
mvn -DskipTests spring-boot:run
```

## Quick start — SQLite / local

Needs JDK 8+ (bytecode 1.8), Maven, **yt-dlp**, **ffmpeg** on PATH (or set `*_PATH` in `.env`).

```bat
cd E:\idea\free-video-downloader-java\backend-java
copy .env.example .env
mvn -DskipTests spring-boot:run
```

## What you must configure

| Concern | Variables |
|---------|-----------|
| Profile / DB | `SPRING_PROFILES_ACTIVE`, `MYSQL_*` (prod) |
| Auth | `JWT_SECRET` (strong in prod; weak defaults rejected when `REQUIRE_STRONG_JWT=true`) |
| AI summarize/chat | `AI_API_KEY` + optional `AI_BASE_URL` / `AI_MODEL` (or legacy `DEEPSEEK_*`) |
| Video tools | `YTDLP_PATH`, `FFMPEG_PATH`, `FFPROBE_PATH` if not on PATH |
| YouTube | `YTDLP_COOKIES_FILE` (servers) or `YTDLP_COOKIES_FROM_BROWSER` (local, default `edge`) |
| Meeting STT | See below |
| Stripe | `STRIPE_*`, `FRONTEND_URL` |

## Meeting transcription (priority)

1. **`WHISPER_CLI`** — whisper.cpp (or compatible) CLI  
2. **`ASR_HTTP_URL`** (+ optional `ASR_HTTP_TOKEN`) — POST multipart field `file` (wav); JSON `{"segments":[{"start","end","text"}]}` or `{"text":"..."}`  
3. **Python sidecar** — `scripts/faster_whisper_transcribe.py` via `WHISPER_PYTHON` / `python` on PATH (`pip install faster-whisper`)

Docker image includes yt-dlp + ffmpeg + python3, but **does not** bake faster-whisper (keeps image builds reliable). Mount/set `WHISPER_CLI` or `ASR_HTTP_URL` for meetings in containers.

## AI provider

`OpenAiCompatibleChatService` calls `{AI_BASE_URL}/chat/completions` (SSE for summarize/chat).  
Default base/model: DeepSeek. Point `AI_BASE_URL` / `AI_MODEL` / `AI_API_KEY` at any OpenAI-compatible gateway.

## Health

| URL | Purpose |
|-----|---------|
| `GET /api/health` | Liveness JSON (no DB) |
| `GET /actuator/health` | Spring Actuator (includes DB when up) |

## Layout

`controller` / `service` / `repository` / `security` / `config` / `model` / `dto` / `util`

## Docs

- Feature gaps vs Python: `../docs/java-vs-python-gaps.md` (also in Project store)
