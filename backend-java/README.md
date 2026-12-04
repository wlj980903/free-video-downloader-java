# SaveAny Java Backend (Spring Boot 2.7 / Java 8)

Path: `E:\idea\free-video-downloader-java\backend-java`  
Frontend: `E:\idea\free-video-downloader-java\frontend`（`npm run dev`，代理到本服务 **8000**）。

## Profiles

| Profile | Database | When |
|---------|----------|------|
| **`dev` (default)** | **MySQL** `127.0.0.1` + **Flyway** | Windows 本地开发 |
| **`prod`** | **MySQL** + **Flyway** | CentOS / Docker |
| `sqlite` | SQLite file | 可选兜底，非主路径 |

---

## Windows：连接本机 MySQL

### 1) 建库建用户

用管理员账号执行（把 `YOUR_PASSWORD` 换成你的真实密码）：

```bat
mysql -uroot -p < deploy\mysql\init-local-mysql.sql
```

或手工执行 `deploy/mysql/init-local-mysql.sql` 中的 SQL。

在 `.env` 里填写：

```env
SPRING_PROFILES_ACTIVE=dev
MYSQL_HOST=127.0.0.1
MYSQL_PORT=3306
MYSQL_DATABASE=saveany
MYSQL_USER=saveany
MYSQL_PASSWORD=YOUR_MYSQL_PASSWORD
JWT_SECRET=YOUR_JWT_SECRET_CHANGE_ME
DEEPSEEK_API_KEY=YOUR_DEEPSEEK_API_KEY
```

### 2) 启动后端

需要：JDK 8+（字节码 1.8）、Maven、本机 MySQL 已启动、PATH 上有 yt-dlp / ffmpeg（或设 `*_PATH`）。

```bat
cd E:\idea\free-video-downloader-java\backend-java
copy .env.example .env
notepad .env
mvn -DskipTests spring-boot:run
```

### 3) 启动前端

```bat
cd E:\idea\free-video-downloader-java\frontend
npm install
npm run dev
```

浏览器打开 http://localhost:5173（Vite 将 `/api` 代理到本机 8000）。

或：

```bat
mvn -DskipTests package
java -jar target\backend-java-1.0.0.jar
```

检查：

```bat
curl http://127.0.0.1:8000/api/health
curl http://127.0.0.1:8000/actuator/health
```

Flyway 会在首次连接时创建 `users` / `orders` 表。

可选 SQLite：`SPRING_PROFILES_ACTIVE=sqlite`（不推荐作为默认）。

---

## CentOS 服务器部署

完整步骤见：

- 仓库旁：`../docs/centos-deploy.md`
- 工程内单元与环境模板：`deploy/centos/`

摘要：

1. 安装 **JDK 8**、**ffmpeg**、**yt-dlp**、MySQL（或连已有库）。  
2. 建库用户（同上 SQL）。  
3. 放置 jar → `/opt/saveany/backend-java/`，数据 → `/opt/saveany/data/`，日志 → `/opt/saveany/logs/`。  
4. 配置 `/etc/saveany/backend.env`（从 `deploy/centos/saveany-backend.env.example` 复制并填写）。  
5. 安装 `deploy/centos/saveany-backend.service`，`systemctl enable --now saveany-backend`。  
6. 防火墙按需放行 **8000**（或仅反代 80/443）。

---

## Docker（可选）

```bat
docker compose up --build
```

仍使用 `prod` + 容器内 MySQL。裸机 CentOS + systemd 为主推荐路径。

---

## 必填配置一览

| 项 | 变量 |
|----|------|
| MySQL | `MYSQL_HOST` `MYSQL_PORT` `MYSQL_DATABASE` `MYSQL_USER` `MYSQL_PASSWORD` |
| JWT | `JWT_SECRET` |
| AI | `AI_API_KEY` 或 `DEEPSEEK_API_KEY` |
| 工具 | `YTDLP_PATH` / `FFMPEG_PATH`（若不在 PATH） |
| 会议 ASR | `WHISPER_CLI` 或 `ASR_HTTP_URL`（可选） |

---

## 健康与布局

- `GET /api/health` — 无 DB  
- `GET /actuator/health` — 含 DB  

包结构：`controller` / `service` / `repository` / `security` / `config` / …
