# 万能视频下载（Java 版）

面向多平台视频解析与下载的 **Java 后端重写**，配套 Vue 前端。仓库路径：[`wlj980903/free-video-downloader-java`](https://github.com/wlj980903/free-video-downloader-java)。

本仓库与 Python 原版 **独立维护**。Python 工程仍在 sibling 仓库 [`free-video-downloader`](https://github.com/wlj980903/free-video-downloader)（或你本机旁路的同名目录），**请勿在本仓库改动 Python 代码**。

| 目录 | 说明 |
|------|------|
| `backend-java/` | Spring Boot 2.7 / Java 8 API（默认端口 **8000**） |
| `frontend/` | Vue 3 + Vite 前端（开发时代理 `/api` → `8000`） |
| `docs/` | CentOS 部署与 Java/Python 差异说明 |

---

## 功能概览（本仓库已实现）

- 视频解析 / 下载 / 直链（yt-dlp + ffmpeg）
- 用户注册登录、JWT、VIP（Stripe 可选）
- AI 摘要与对话（OpenAI 兼容接口，默认 DeepSeek）
- 会议音频上传与转写（whisper.cpp / HTTP ASR / 可选 Python sidecar）
- 本地与生产统一走 **MySQL + Flyway**；同一 jar 可经 systemd 部署到 CentOS

---

## 技术栈

| 层 | 技术 |
|----|------|
| 后端 | Java 8、Spring Boot **2.7.18**、Spring JDBC、Flyway、Actuator |
| 数据库 | **MySQL**（`dev` / `prod` 默认）；可选 `sqlite` profile |
| 鉴权 | JWT（jjwt）、BCrypt |
| 外部工具 | yt-dlp、ffmpeg / ffprobe |
| AI | OpenAI 兼容 HTTP（`AI_*` / `DEEPSEEK_*`） |
| 前端 | Vue 3、Vite、Tailwind CSS |
| 部署 | 裸机 CentOS + systemd（推荐）；可选 `docker compose` |

---

## 环境要求

- **JDK 8**（字节码 1.8）
- **Maven 3.x**
- **MySQL 5.7 / 8.0**（本机或可达实例）
- **yt-dlp**、**ffmpeg**（在 `PATH` 中，或通过环境变量指定绝对路径）
- 前端开发另需 **Node.js**（建议 18+）与 npm

---

## 本地快速启动

### 1. 克隆

```bash
git clone https://github.com/wlj980903/free-video-downloader-java.git
cd free-video-downloader-java
```

### 2. 初始化 MySQL

用管理员账号执行脚本（**把 `YOUR_PASSWORD` 换成你自己的密码**，不要把真实密码写进仓库或 README）：

```bash
# Linux / macOS
mysql -uroot -p < backend-java/deploy/mysql/init-local-mysql.sql

# Windows（示例）
# mysql -uroot -p < backend-java\deploy\mysql\init-local-mysql.sql
```

脚本会创建库 `saveany` 与用户 `saveany`。业务表由应用启动时 **Flyway** 自动迁移（`backend-java/src/main/resources/db/migration/`），无需手工建表。

### 3. 配置 `.env`

```bash
cd backend-java
cp .env.example .env
# 编辑 .env，填入占位符对应的真实值
```

最小可用示例（占位符，勿提交真实密钥）：

```env
SPRING_PROFILES_ACTIVE=dev

MYSQL_HOST=127.0.0.1
MYSQL_PORT=3306
MYSQL_DATABASE=saveany
MYSQL_USER=saveany
MYSQL_PASSWORD=YOUR_MYSQL_PASSWORD

JWT_SECRET=YOUR_JWT_SECRET_CHANGE_ME

# AI：二选一即可
AI_API_KEY=YOUR_AI_API_KEY
# 或
DEEPSEEK_API_KEY=YOUR_DEEPSEEK_API_KEY

# 工具不在 PATH 时再设：
# YTDLP_PATH=/usr/local/bin/yt-dlp
# FFMPEG_PATH=/usr/bin/ffmpeg
```

默认 profile 为 **`dev`**（本地 MySQL）。生产用 **`prod`**（见部署文档）。

### 4. 启动后端

```bash
cd backend-java
mvn -DskipTests spring-boot:run
```

或打包后运行：

```bash
mvn -DskipTests package
java -jar target/backend-java-1.0.0.jar
```

服务监听 `http://127.0.0.1:8000`。

### 5. （可选）启动前端

```bash
cd frontend
npm install
npm run dev
```

浏览器打开 `http://localhost:5173`；Vite 将 `/api` 代理到本机 `8000`。

---

## 关键环境变量

| 变量 | 说明 | 备注 |
|------|------|------|
| `SPRING_PROFILES_ACTIVE` | Spring profile | 本地 `dev`（默认）；服务器 `prod`；可选 `sqlite` |
| `MYSQL_HOST` / `MYSQL_PORT` | MySQL 地址 | 默认 `127.0.0.1:3306` |
| `MYSQL_DATABASE` | 库名 | 默认 `saveany` |
| `MYSQL_USER` / `MYSQL_PASSWORD` | 库账号 | **必填**（password 用你的本地密码） |
| `MYSQL_USE_SSL` | JDBC SSL | 本地通常 `false` |
| `JWT_SECRET` | JWT 签名密钥 | `dev` 可较弱；`prod` 建议 ≥32 位随机串 |
| `REQUIRE_STRONG_JWT` | 弱密钥是否 fail-fast | `prod` 默认开启 |
| `AI_API_KEY` | OpenAI 兼容 API Key | 优先于 DeepSeek 变量 |
| `AI_BASE_URL` / `AI_MODEL` | AI 端点与模型 | 默认 DeepSeek |
| `DEEPSEEK_API_KEY` 等 | 兼容旧配置 | 无 `AI_API_KEY` 时使用 |
| `YTDLP_PATH` / `FFMPEG_PATH` / `FFPROBE_PATH` | 外部工具路径 | 不在 PATH 时设置 |
| `YTDLP_COOKIES_FILE` / `YTDLP_COOKIES_FROM_BROWSER` | YouTube cookies | 浏览器默认 `edge` |
| `WHISPER_CLI` / `ASR_HTTP_URL` / `ASR_HTTP_TOKEN` | 会议转写 | 可选；回退顺序见代码 |
| `WHISPER_PYTHON` | Python sidecar | 可选 |
| `SERVER_PORT` | HTTP 端口 | 默认 `8000` |
| `SAVEANY_DOWNLOAD_DIR` / `SAVEANY_MEETING_DIR` | 下载与会议目录 | 本地有默认相对路径 |
| `FRONTEND_URL` | 前端地址 | Stripe / CORS 相关 |
| `STRIPE_*` | Stripe 支付 | 可选 |

完整模板见：`backend-java/.env.example`。CentOS 生产模板见：`backend-java/deploy/centos/saveany-backend.env.example`。

---

## CentOS 部署摘要

推荐路径：**同一 jar + MySQL + systemd**（非必须 Docker）。

1. 安装 JDK 8、ffmpeg、yt-dlp、MySQL（或连已有库）。
2. 执行 `backend-java/deploy/mysql/init-local-mysql.sql` 建库建用户（替换密码占位符）。
3. 放置 jar 到 `/opt/saveany/backend-java/`，数据/日志到 `/opt/saveany/data/`、`/opt/saveany/logs/`。
4. 从 `backend-java/deploy/centos/saveany-backend.env.example` 复制为 `/etc/saveany/backend.env`，设置 `SPRING_PROFILES_ACTIVE=prod` 与真实密钥（`chmod 600`）。
5. 安装 `backend-java/deploy/centos/saveany-backend.service`，执行 `systemctl enable --now saveany-backend`。
6. 按需放行 **8000**，或仅用 Nginx 反代 80/443。

**完整步骤：** [`docs/centos-deploy.md`](docs/centos-deploy.md)  
单元与 env 模板：`backend-java/deploy/centos/`

可选：在 `backend-java/` 下 `docker compose up --build`（`prod` + 容器内 MySQL）。裸机 systemd 仍是主推荐路径。

---

## 健康检查 / 冒烟

后端起来后：

```bash
# 进程存活（不访问数据库）
curl -s http://127.0.0.1:8000/api/health

# Spring Actuator（含数据库）
curl -s http://127.0.0.1:8000/actuator/health
```

期望 `/api/health` 返回 JSON，例如 `{"status":"ok",...}`。若 Actuator 报 DB DOWN，检查 MySQL 是否启动以及 `.env` 中 `MYSQL_*` 是否正确。

主要 API 前缀（均在 `/api` 下）：

| 区域 | 路径示例 |
|------|----------|
| 健康 | `GET /api/health` |
| 视频 | `POST /api/parse`、`/download`、`/direct-url` |
| 鉴权 | `POST /api/auth/register`、`/login`；`GET /api/auth/me` |
| AI | `POST /api/summarize`、`/chat`（SSE） |
| 会议 | `POST /api/meeting/upload` 等 |
| 支付 | `/api/payment/*`（需配置 Stripe） |

更细的后端说明见 [`backend-java/README.md`](backend-java/README.md)。与 Python 能力对照见 [`docs/java-vs-python-gaps.md`](docs/java-vs-python-gaps.md)。

---

## 与 Python 仓库的关系

| | Python | 本仓库（Java） |
|--|--------|----------------|
| 仓库 | `free-video-downloader` | `free-video-downloader-java` |
| 运行时 | FastAPI / Python | Spring Boot / Java 8 |
| 本仓库策略 | **不修改** | 独立演进，HTTP API 尽量对齐 |

开发与部署请只在本 Java 仓库内操作；不要把本仓库的改动合入 Python 树。

---

## 许可证与贡献

按仓库现有约定使用与贡献。本地改完后自行测试，再通过分支 / PR 合入；请勿把含真实密码的 `.env` 提交进 Git。
