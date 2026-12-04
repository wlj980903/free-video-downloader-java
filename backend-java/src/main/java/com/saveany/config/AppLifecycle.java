package com.saveany.config;

import com.saveany.util.ExternalToolResolver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import javax.annotation.PreDestroy;
import java.io.File;

@Component
public class AppLifecycle {

    private static final Logger log = LoggerFactory.getLogger(AppLifecycle.class);

    private final SaveAnyProperties properties;

    public AppLifecycle(SaveAnyProperties properties, ExternalToolResolver tools) {
        this.properties = properties;
        File dir = new File(properties.getDownloadDir());
        if (!dir.exists() && !dir.mkdirs()) {
            log.warn("Unable to create download dir: {}", dir.getAbsolutePath());
        }
        File meeting = new File(properties.getMeetingDir());
        if (!meeting.exists() && !meeting.mkdirs()) {
            log.warn("Unable to create meeting dir: {}", meeting.getAbsolutePath());
        }
        File data = new File("./data");
        if (!data.exists()) {
            data.mkdirs();
        }
        try {
            log.info("yt-dlp ready: {}", tools.requireYtDlp());
        } catch (Exception e) {
            log.warn("yt-dlp not ready: {}", e.getMessage());
        }
        if (tools.hasFfmpeg()) {
            try {
                log.info("ffmpeg ready: {}", tools.requireFfmpeg());
            } catch (Exception ignored) {
            }
        } else {
            log.warn("ffmpeg not found — video merge / meeting audio extract will fail until FFMPEG_PATH is set");
        }
        if (!properties.getWhisperCli().isEmpty()) {
            log.info("Meeting ASR: WHISPER_CLI={}", properties.getWhisperCli());
        } else if (!properties.getAsrHttpUrl().isEmpty()) {
            log.info("Meeting ASR: ASR_HTTP_URL configured");
        } else {
            log.info("Meeting ASR: no WHISPER_CLI/ASR_HTTP_URL — will try Python sidecar if present");
        }
    }

    @PreDestroy
    public void cleanupDownloads() {
        File dir = new File(properties.getDownloadDir());
        if (!dir.isDirectory()) {
            return;
        }
        File[] files = dir.listFiles();
        if (files == null) {
            return;
        }
        for (File f : files) {
            if (f.isFile() && !f.delete()) {
                log.debug("Failed to delete {}", f.getAbsolutePath());
            }
        }
    }
}
