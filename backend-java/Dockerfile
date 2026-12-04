# Multi-stage build: Spring Boot 2.7 / Java 8 fat jar
FROM maven:3.9-eclipse-temurin-8 AS build
WORKDIR /app
COPY pom.xml .
COPY src ./src
COPY scripts ./scripts
RUN mvn -DskipTests package

FROM eclipse-temurin:8-jre-jammy
WORKDIR /app

RUN apt-get update \
    && apt-get install -y --no-install-recommends ffmpeg python3 python3-pip curl ca-certificates \
    && curl -L https://github.com/yt-dlp/yt-dlp/releases/latest/download/yt-dlp -o /usr/local/bin/yt-dlp \
    && chmod a+rx /usr/local/bin/yt-dlp \
    && pip3 install --no-cache-dir faster-whisper \
    && rm -rf /var/lib/apt/lists/*

COPY --from=build /app/target/backend-java-1.0.0.jar /app/app.jar
COPY scripts /app/scripts

ENV SPRING_PROFILES_ACTIVE=prod \
    SERVER_PORT=8000 \
    YTDLP_PATH=/usr/local/bin/yt-dlp \
    FFMPEG_PATH=/usr/bin/ffmpeg \
    FFPROBE_PATH=/usr/bin/ffprobe \
    WHISPER_PYTHON=python3 \
    SAVEANY_DOWNLOAD_DIR=/data/downloads \
    SAVEANY_MEETING_DIR=/data/meetings

RUN mkdir -p /data/downloads /data/meetings /app/logs

EXPOSE 8000
VOLUME ["/data", "/app/logs"]

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
