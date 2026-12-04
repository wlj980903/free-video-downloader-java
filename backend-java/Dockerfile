# Multi-stage: Spring Boot 2.7 / Java 8 fat jar + yt-dlp + ffmpeg
FROM maven:3.9-eclipse-temurin-8 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -q -B -DskipTests dependency:go-offline || true
COPY src ./src
COPY scripts ./scripts
RUN mvn -q -B -DskipTests package \
 && cp target/backend-java-*.jar /app/app.jar

FROM eclipse-temurin:8-jre-jammy
WORKDIR /app

RUN apt-get update \
    && apt-get install -y --no-install-recommends ffmpeg curl ca-certificates python3 \
    && curl -fsSL https://github.com/yt-dlp/yt-dlp/releases/latest/download/yt-dlp -o /usr/local/bin/yt-dlp \
    && chmod a+rx /usr/local/bin/yt-dlp \
    && rm -rf /var/lib/apt/lists/*

COPY --from=build /app/app.jar /app/app.jar
COPY scripts /app/scripts

ENV SPRING_PROFILES_ACTIVE=prod \
    SERVER_PORT=8000 \
    YTDLP_PATH=/usr/local/bin/yt-dlp \
    FFMPEG_PATH=/usr/bin/ffmpeg \
    FFPROBE_PATH=/usr/bin/ffprobe \
    SAVEANY_DOWNLOAD_DIR=/data/downloads \
    SAVEANY_MEETING_DIR=/data/meetings \
    # Optional: set WHISPER_CLI or ASR_HTTP_URL at runtime for meetings
    WHISPER_PYTHON=python3

RUN mkdir -p /data/downloads /data/meetings /app/logs /app/scripts

EXPOSE 8000
VOLUME ["/data", "/app/logs"]

HEALTHCHECK --interval=15s --timeout=5s --start-period=40s --retries=5 \
  CMD curl -fsS http://127.0.0.1:8000/api/health || exit 1

ENTRYPOINT ["java", "-XX:+UseContainerSupport", "-Xms256m", "-Xmx512m", "-jar", "/app/app.jar"]
