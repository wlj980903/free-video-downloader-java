# Java vs Python — feature gap list

Compared: `E:\idea\free-video-downloader\backend` (Python/FastAPI) vs `E:\idea\free-video-downloader-java\backend-java` (Spring Boot 2.7 / Java 8).

Python tree is **untouched**. Status as of **2026-12-04** (Asia/Shanghai) — after priority 1–5 hardening.

Legend: **Done** · **Partial** · **Open / blocker**

---

## Priority hardening (user-approved 1→5)

| # | Item | Status |
|---|------|--------|
| 1 | MySQL prod deploy (profiles, compose, health, README) | **Done** — `docker compose up --build` documented; MySQL health + backend healthcheck; Flyway; Hikari; Actuator probes. *(Docker CLI not installed on this lenovo host — compose validated by config/build, not live run.)* |
| 2 | Download/parse stability | **Done** — `ExternalToolResolver`, clearer missing yt-dlp/ffmpeg errors, cookies file/browser, friendlier `{detail:{success,error}}` envelopes |
| 3 | Auth/JWT/VIP | **Done** — env-unified secrets, prod weak-JWT fail-fast, UTF-8 signing key, VIP `plusMonths`/`plusYears` + null/blank plan → monthly; SQLite+MySQL ISO timestamps |
| 4 | AI summarize/chat | **Done** — `OpenAiCompatibleChatService` (DeepSeek default); `AI_*` preferred, `DEEPSEEK_*` fallback; SSE preserved |
| 5 | Meeting transcription | **Done** — order: `WHISPER_CLI` → `ASR_HTTP_URL` → Python sidecar; documented in README |

---

## API surface

| Area | Python | Java | Status |
|------|--------|------|--------|
| Health | `GET /api/health` | Same + Actuator `/actuator/health` | **Done** |
| Parse / download / direct-url | `/api/parse`, `/download`, `/direct-url` | Same | **Done** |
| Thumbnail proxy | `/api/proxy/thumbnail` | Same | **Done** |
| Auth | `/api/auth/*` | Same | **Done** |
| Summarize / chat SSE | `/api/summarize`, `/api/chat` | Same (OpenAI-compatible client) | **Done** |
| Payment | checkout / webhook / orders | Same (Stripe; checkout still monthly price id) | **Done** |
| Meeting | upload / jobs / summarize SSE | Same | **Partial** (ASR via CLI/HTTP/Python, not in-JVM Whisper) |

---

## Behavioral gaps

### Douyin WAF
**Done** — SHA-256 PoW port in `DouyinParserService`.

### YouTube cookies
**Done** — `YTDLP_COOKIES_FILE` or `--cookies-from-browser` (default `edge`).

### Meeting STT
**Partial** — no in-JVM faster-whisper. Use whisper.cpp / HTTP ASR / optional Python sidecar.  
**Blocker for Java-only air-gapped hosts without CLI/HTTP:** still need one of the three backends.

### VIP date math
**Done** — `plusMonths(1)` / `plusYears(1)` with edge-case plan normalization.

### Error envelopes / env
**Done** for video/auth-style `{detail:{success,error}}`; secrets via env / `.env`.

### Enterprise MySQL
**Done** — `prod` profile, Flyway `V1__init.sql`, Docker Compose, Actuator, logback.

---

## Still open

1. In-JVM Whisper/ONNX without external CLI/HTTP/Python.
2. Stripe live keys / yearly checkout price id wiring (monthly only in create-checkout today; VIP math already supports yearly).
3. Douyin public API / WAF churn (upstream).
4. Live `docker compose` smoke on this machine (Docker not installed here).

---

## Configure & run MySQL

```bat
cd E:\idea\free-video-downloader-java\backend-java
copy .env.example .env
REM set JWT_SECRET, AI_API_KEY or DEEPSEEK_API_KEY, MYSQL_PASSWORD
docker compose up --build
```

Or host JVM + compose MySQL: `docker compose up -d mysql` then `SPRING_PROFILES_ACTIVE=prod` + `MYSQL_*` + `mvn spring-boot:run`.

Must configure: `JWT_SECRET`, `MYSQL_*` (prod), `AI_API_KEY`/`DEEPSEEK_API_KEY`, yt-dlp/ffmpeg, optional cookies & meeting ASR backends.
