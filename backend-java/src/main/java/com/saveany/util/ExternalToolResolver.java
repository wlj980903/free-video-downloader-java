package com.saveany.util;

import com.saveany.config.SaveAnyProperties;
import org.springframework.stereotype.Component;

import java.io.File;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Resolves yt-dlp / ffmpeg / ffprobe to absolute paths when possible and
 * produces frontend-friendly Chinese errors when tools are missing.
 */
@Component
public class ExternalToolResolver {

    private final SaveAnyProperties properties;

    public ExternalToolResolver(SaveAnyProperties properties) {
        this.properties = properties;
    }

    public String requireYtDlp() {
        String path = resolveExecutable(properties.getYtdlpPath(), "yt-dlp", "yt-dlp.exe");
        if (path == null) {
            throw new IllegalStateException(
                    "未找到 yt-dlp。请安装并加入 PATH，或在 .env 中设置 YTDLP_PATH（例如 C:\\\\Tools\\\\yt-dlp.exe）。");
        }
        return path;
    }

    public String requireFfmpeg() {
        String path = resolveExecutable(properties.getFfmpegPath(), "ffmpeg", "ffmpeg.exe");
        if (path == null) {
            throw new IllegalStateException(
                    "未找到 ffmpeg。请安装并加入 PATH，或设置 FFMPEG_PATH。合并画质/会议抽音频需要它。");
        }
        return path;
    }

    public String requireFfprobe() {
        String path = resolveExecutable(properties.getFfprobePath(), "ffprobe", "ffprobe.exe");
        if (path == null) {
            // fall back beside ffmpeg
            String ffmpeg = resolveExecutable(properties.getFfmpegPath(), "ffmpeg", "ffmpeg.exe");
            if (ffmpeg != null) {
                File sibling = new File(new File(ffmpeg).getParentFile(),
                        isWindows() ? "ffprobe.exe" : "ffprobe");
                if (sibling.isFile()) {
                    return sibling.getAbsolutePath();
                }
            }
            throw new IllegalStateException(
                    "未找到 ffprobe。请安装 ffmpeg 套件并加入 PATH，或设置 FFPROBE_PATH。");
        }
        return path;
    }

    public boolean hasFfmpeg() {
        try {
            requireFfmpeg();
            return true;
        } catch (IllegalStateException e) {
            return false;
        }
    }

    public String ffmpegLocationForYtDlp() {
        String ffmpeg = requireFfmpeg();
        File f = new File(ffmpeg);
        if (f.isFile() && f.getParentFile() != null) {
            return f.getParentFile().getAbsolutePath();
        }
        return ffmpeg;
    }

    private String resolveExecutable(String configured, String... fallbackNames) {
        if (configured != null && !configured.trim().isEmpty()) {
            String c = configured.trim();
            File direct = new File(c);
            if (direct.isFile()) {
                return direct.getAbsolutePath();
            }
            // bare name on PATH — verify with a quick --version / -version
            if (looksRunnable(c)) {
                return c;
            }
            // configured path missing → try fallbacks before failing
        }
        for (String name : fallbackNames) {
            if (name == null || name.isEmpty()) {
                continue;
            }
            File direct = new File(name);
            if (direct.isFile()) {
                return direct.getAbsolutePath();
            }
            String fromPath = findOnPath(name);
            if (fromPath != null) {
                return fromPath;
            }
        }
        return null;
    }

    private boolean looksRunnable(String cmd) {
        try {
            List<String> probe = Arrays.asList(cmd, "--version");
            ProcessRunner.Result r = ProcessRunner.run(probe, 8);
            if (r.exitCode == 0) {
                return true;
            }
            // ffmpeg uses -version
            r = ProcessRunner.run(Arrays.asList(cmd, "-version"), 8);
            return r.exitCode == 0;
        } catch (Exception e) {
            return false;
        }
    }

    private static String findOnPath(String name) {
        String pathEnv = System.getenv("PATH");
        if (pathEnv == null || pathEnv.isEmpty()) {
            return null;
        }
        String[] parts = pathEnv.split(File.pathSeparator);
        for (String part : parts) {
            if (part == null || part.trim().isEmpty()) {
                continue;
            }
            File candidate = new File(part.trim(), name);
            if (candidate.isFile()) {
                return candidate.getAbsolutePath();
            }
        }
        return null;
    }

    private static boolean isWindows() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        return os.contains("win");
    }
}
