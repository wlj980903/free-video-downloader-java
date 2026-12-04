package com.saveany.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import javax.annotation.PreDestroy;
import java.io.File;

@Component
public class AppLifecycle {

    private static final Logger log = LoggerFactory.getLogger(AppLifecycle.class);

    private final SaveAnyProperties properties;

    public AppLifecycle(SaveAnyProperties properties) {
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
