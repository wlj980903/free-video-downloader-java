# SaveAny Java Backend

Spring Boot **2.7** / **Java 8** 后端。仓库级说明（克隆、环境变量总表、与 Python 关系）见根目录 [`../README.md`](../README.md)。

默认 HTTP 端口：**8000**。配置通过项目根下的 `.env`（从 `.env.example` 复制）加载，**不要提交真实密码**。

## Profiles

| Profile | 数据库 | 用途 |
|---------|--------|------|
| **`dev`（默认）** | MySQL `127.0.0.1` + Flyway | 本地开发 |
| **`prod`** | MySQL + Flyway | CentOS / Docker |
| `sqlite` | SQLite 文件 | 可选兜底，非主路径 |

## 本地启动

1. 建库：用 MySQL 管理员执行 `deploy/mysql/init-local-mysql.sql`（将 `YOUR_PASSWORD` 换成自己的密码）。
2. `cp .env.example .env`，设置 `SPRING_PROFILES_ACTIVE=dev` 与 `MYSQL_*`、`JWT_SECRET`、AI Key。
3. 确保 PATH 上有 yt-dlp / ffmpeg，或设置 `YTDLP_PATH` / `FFMPEG_PATH`。
4. 启动：

```bash
mvn -DskipTests spring-boot:run
# 或
mvn -DskipTests package && java -jar target/backend-java-1.0.0.jar
```

冒烟：

```bash
curl -s http://127.0.0.1:8000/api/health
curl -s http://127.0.0.1:8000/actuator/health
```

Flyway 首次连接会创建 `users` / `orders` 等表。

## CentOS

完整步骤：[`../docs/centos-deploy.md`](../docs/centos-deploy.md)  
systemd 与环境模板：`deploy/centos/`

摘要：同一 jar → `/opt/saveany/backend-java/`，env → `/etc/saveany/backend.env`（`prod`），`systemctl enable --now saveany-backend`。

## Docker（可选）

```bash
docker compose up --build
```

使用 `prod` + 容器内 MySQL。推荐主路径仍是裸机 CentOS + systemd。

## 配置速查

| 项 | 变量 |
|----|------|
| MySQL | `MYSQL_HOST` `MYSQL_PORT` `MYSQL_DATABASE` `MYSQL_USER` `MYSQL_PASSWORD` |
| JWT | `JWT_SECRET`（prod 建议长随机串） |
| AI | `AI_API_KEY` 或 `DEEPSEEK_API_KEY` |
| 工具 | `YTDLP_PATH` / `FFMPEG_PATH` / `FFPROBE_PATH` |
| 会议 ASR | `WHISPER_CLI` 或 `ASR_HTTP_URL`（可选） |

完整列表见根 README 与 `.env.example`。

## 包结构

`controller` / `service` / `repository` / `security` / `config` / `util`
