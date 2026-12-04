# SaveAny Java Backend (Spring Boot 2.7 / Java 8)

Sibling of the Python FastAPI backend. Default port **8000** (Vite proxy compatible).  
Canonical path on this machine: `E:\idea\free-video-downloader-java\backend-java`

Python `E:\idea\free-video-downloader\backend` is **not** modified.

## Profiles

| Profile | DB | Schema | Use |
|---------|----|--------|-----|
| `dev` (default) | SQLite `./data/app.db` | `schema.sql` | Local Windows / IDEA |
| `prod` | MySQL 8 | Flyway `db/migration` | Docker / enterprise |

Set `SPRING_PROFILES_ACTIVE=prod` (env or `.env`).

## What you must configure

| Item | Env / `.env` | Notes |
|------|----------------|-------|
| Profile | `SPRING_PROFILES_ACTIVE` | `dev` or `prod` |
| MySQL | `MYSQL_HOST` `MYSQL_PORT` `MYSQL_DATABASE` `MYSQL_USER` `MYSQL_PASSWORD` | Required for `prod` |
| JWT | `JWT_SECRET` | Strong random in prod |
| DeepSeek | `DEEPSEEK_API_KEY` | AI summarize / chat / meeting notes |
| yt-dlp | PATH or `YTDLP_PATH` | Video parse/download |
| ffmpeg | PATH or `FFMPEG_PATH` / `FFPROBE_PATH` | Merge + meeting audio |
| YouTube | `YTDLP_COOKIES_FILE` or `YTDLP_COOKIES_FROM_BROWSER` | File preferred on servers |
| Meeting STT | `WHISPER_CLI` and/or Python + `faster-whisper` | See below |
| Stripe | `STRIPE_*` + `FRONTEND_URL` | Payments |

Copy config:

```bat
copy .env.example .env
notepad .env
```

## Run locally (SQLite / dev)

Needs JDK 8+ (bytecode target 1.8), Maven 3.8+, yt-dlp, ffmpeg on PATH.

```bat
cd E:\idea\free-video-downloader-java\backend-java
copy .env.example .env
mvn -DskipTests spring-boot:run
```

Or:

```bat
mvn -DskipTests package
java -jar target\backend-java-1.0.0.jar
```

Health:

```bat
curl http://127.0.0.1:8000/api/health
curl http://127.0.0.1:8000/actuator/health
```

## Run with MySQL

### Option A — Docker Compose (app + MySQL)

```bat
cd E:\idea\free-video-downloader-java\backend-java
copy .env.example .env
REM set JWT_SECRET / DEEPSEEK_API_KEY / MYSQL_PASSWORD in .env
docker compose up --build
```

### Option B — MySQL already running, app on host

```bat
set SPRING_PROFILES_ACTIVE=prod
set MYSQL_HOST=127.0.0.1
set MYSQL_PORT=3306
set MYSQL_DATABASE=saveany
set MYSQL_USER=saveany
set MYSQL_PASSWORD=yourpassword
mvn -DskipTests spring-boot:run
```

Or put the same keys in `.env` and run with `SPRING_PROFILES_ACTIVE=prod`.

Flyway applies `src/main/resources/db/migration/V1__init.sql` on startup.

## Meeting transcription

1. **whisper.cpp**: set `WHISPER_CLI` to the executable.  
2. **faster-whisper** (closest to Python): `pip install faster-whisper`, keep `scripts/faster_whisper_transcribe.py`, optional `WHISPER_PYTHON=python`.

In-JVM Whisper is **not** bundled (see `docs/java-vs-python-gaps.md`).

## Parity highlights (vs Python)

- Douyin public API + share page + **WAF PoW solver**
- YouTube **cookies file** or **`--cookies-from-browser`**
- VIP renew via **plusMonths / plusYears** (relativedelta parity)
- FastAPI-style error envelopes for parse/download/direct-url
- Auth / Stripe / summarize SSE / meeting APIs

## Layout

```
controller / service / repository / security / config / model / dto / util
```

## Logs

Console always. In `prod`, also rolling files under `logs/`.
