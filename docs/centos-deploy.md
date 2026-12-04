# CentOS 部署指南 — SaveAny Java Backend

目标机：CentOS 7 / CentOS Stream 8+（或兼容的 RHEL/Rocky/Alma）。  
应用：Spring Boot 2.7 / **Java 8**，默认端口 **8000**。  
数据：**MySQL**（本地或同机），表结构由 **Flyway** 在启动时迁移。

Windows 本机开发同样走 MySQL（`dev` profile），见下方「对照」与仓库 `README.md`。

---

## 1. 系统依赖

以 root 执行（按发行版调整包管理器）：

```bash
# JDK 8
yum install -y java-1.8.0-openjdk java-1.8.0-openjdk-devel
# 或: dnf install -y java-1.8.0-openjdk java-1.8.0-openjdk-devel
java -version   # 应显示 1.8.x

# ffmpeg（CentOS 7 常需 RPM Fusion / 自行编译；Stream 8+ 可用 dnf）
yum install -y ffmpeg || dnf install -y ffmpeg
ffmpeg -version
ffprobe -version

# yt-dlp
curl -L https://github.com/yt-dlp/yt-dlp/releases/latest/download/yt-dlp \
  -o /usr/local/bin/yt-dlp
chmod a+rx /usr/local/bin/yt-dlp
yt-dlp --version

# MySQL 8 客户端/服务（若本机跑库；也可用已有远程 MySQL）
# 按你们现有规范安装 mysqld，确保 3306 可达
```

可选会议转写：安装 whisper.cpp 到 `/opt/saveany/bin/whisper-cli`，并在 env 中设 `WHISPER_CLI`；或配置 `ASR_HTTP_URL`。

---

## 2. 目录与运行用户

```bash
useradd -r -s /sbin/nologin saveany || true
mkdir -p /opt/saveany/{backend-java,data/downloads,data/meetings,logs,bin}
mkdir -p /etc/saveany
chown -R saveany:saveany /opt/saveany
chmod 750 /etc/saveany
```

建议布局：

| 路径 | 用途 |
|------|------|
| `/opt/saveany/backend-java/backend-java-1.0.0.jar` | 可执行 jar |
| `/opt/saveany/data/downloads` | 下载缓存 |
| `/opt/saveany/data/meetings` | 会议临时文件 |
| `/opt/saveany/logs/` | stdout/stderr（systemd 追加）+ 应用 `logs/` |
| `/etc/saveany/backend.env` | 密钥与配置（**chmod 600**） |

---

## 3. MySQL：建库建用户

在 MySQL 上执行（把 `YOUR_PASSWORD` 换成真实密码）：

```sql
CREATE DATABASE IF NOT EXISTS saveany
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_unicode_ci;

CREATE USER 'saveany'@'localhost' IDENTIFIED BY 'YOUR_PASSWORD';
CREATE USER 'saveany'@'127.0.0.1' IDENTIFIED BY 'YOUR_PASSWORD';
GRANT ALL PRIVILEGES ON saveany.* TO 'saveany'@'localhost';
GRANT ALL PRIVILEGES ON saveany.* TO 'saveany'@'127.0.0.1';
FLUSH PRIVILEGES;
```

仓库脚本：`deploy/mysql/init-local-mysql.sql`（同样需替换密码）。

**不要**手工建业务表；首次启动 Flyway 会执行 `db/migration/V1__init.sql`。

---

## 4. 配置文件

```bash
cp /opt/saveany/backend-java/deploy/centos/saveany-backend.env.example /etc/saveany/backend.env
chmod 600 /etc/saveany/backend.env
chown root:saveany /etc/saveany/backend.env   # 或 root:root
vi /etc/saveany/backend.env
```

必填占位符（填你自己的值）：

- `MYSQL_PASSWORD=YOUR_MYSQL_PASSWORD`
- `JWT_SECRET=YOUR_LONG_RANDOM_JWT_SECRET_AT_LEAST_32_CHARS`
- `AI_API_KEY` 或 `DEEPSEEK_API_KEY`
- `MYSQL_HOST`（本机库用 `127.0.0.1`）

`SPRING_PROFILES_ACTIVE=prod`

---

## 5. 部署 jar 与 systemd

在构建机（可 Windows）打包：

```bat
cd E:\idea\free-video-downloader-java\backend-java
mvn -DskipTests package
```

拷到服务器：

```bash
scp target/backend-java-1.0.0.jar user@centos:/opt/saveany/backend-java/
# 同时拷贝 deploy/centos/saveany-backend.service 与 README 等
```

安装 unit：

```bash
cp /opt/saveany/backend-java/deploy/centos/saveany-backend.service /etc/systemd/system/
# 确认 ExecStart 中 jar 文件名与实际一致
systemctl daemon-reload
systemctl enable --now saveany-backend
systemctl status saveany-backend
```

健康检查：

```bash
curl -s http://127.0.0.1:8000/api/health
curl -s http://127.0.0.1:8000/actuator/health
journalctl -u saveany-backend -f
# 或: tail -f /opt/saveany/logs/backend.out.log
```

---

## 6. 防火墙与端口

```bash
# firewalld
firewall-cmd --permanent --add-port=8000/tcp
firewall-cmd --reload

# 若仅反代访问，可不对外开放 8000，只放行 80/443 到 Nginx
```

建议：Nginx/Caddy 反代 `http://127.0.0.1:8000`，TLS 终止在反代层。  
MySQL **不要**对公网开放 3306。

SELinux：若 jar/数据目录异常，可对 `/opt/saveany` 设上下文或临时 `setenforce 0` 排查（生产请用正确上下文）。

---

## 7. 日志

| 来源 | 位置 |
|------|------|
| systemd stdout/err | `/opt/saveany/logs/backend.out.log` / `backend.err.log` |
| logback（prod） | 进程工作目录下 `logs/saveany-backend-java.*.log`（WorkingDirectory=`/opt/saveany/backend-java`） |
| journal | `journalctl -u saveany-backend` |

---

## 8. 升级

```bash
systemctl stop saveany-backend
cp backend-java-1.0.0.jar /opt/saveany/backend-java/   # 覆盖或改 unit 版本名
systemctl start saveany-backend
# Flyway 只跑新的 V* 脚本；不要改已发布的 migration 内容
```

---

## 9. Docker（可选次要路径）

同仓库 `docker compose up --build` 可一键 MySQL+应用。CentOS 裸机 + systemd 为推荐主路径；Docker 需自行安装引擎。

---

## 对照：Windows 本地 MySQL

1. 本机启动 MySQL，执行 `deploy/mysql/init-local-mysql.sql`（替换密码）。  
2. `copy .env.example .env`，设置 `SPRING_PROFILES_ACTIVE=dev` 与 `MYSQL_*`。  
3. `mvn -DskipTests spring-boot:run`  
4. 可选 SQLite：`SPRING_PROFILES_ACTIVE=sqlite`（非默认）。

详见 `backend-java/README.md`。
