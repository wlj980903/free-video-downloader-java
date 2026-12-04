package com.saveany.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.saveany.config.SaveAnyProperties;
import com.saveany.util.ProcessRunner;
import org.springframework.stereotype.Service;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class YtDlpService {

    private final SaveAnyProperties properties;
    private final ObjectMapper objectMapper;

    public YtDlpService(SaveAnyProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public Map<String, Object> parseVideo(String url) throws Exception {
        List<String> cmd = baseCmd();
        cmd.add("--dump-json");
        cmd.add("--no-playlist");
        addCookies(cmd, url);
        cmd.add(url);

        ProcessRunner.Result result = ProcessRunner.run(cmd, 180);
        if (result.exitCode != 0) {
            throw new IllegalArgumentException(youtubeHint(url, trimErr(result.stderr, result.stdout)));
        }
        JsonNode info = objectMapper.readTree(result.stdout);
        return buildParseResult(info);
    }

    public Map<String, Object> downloadVideo(String url, String formatId) throws Exception {
        File dir = new File(properties.getDownloadDir());
        if (!dir.exists()) {
            dir.mkdirs();
        }
        String effectiveFormat = formatId == null || formatId.isEmpty()
                ? "bestvideo+bestaudio/best" : formatId;
        if (!hasFfmpeg() && effectiveFormat.contains("+")) {
            effectiveFormat = "best";
        }

        String outtmpl = new File(dir, "%(title)s.%(ext)s").getAbsolutePath();
        List<String> cmd = baseCmd();
        cmd.add("-f");
        cmd.add(effectiveFormat);
        cmd.add("-o");
        cmd.add(outtmpl);
        cmd.add("--no-playlist");
        if (hasFfmpeg()) {
            cmd.add("--merge-output-format");
            cmd.add("mp4");
            cmd.add("--ffmpeg-location");
            cmd.add(ffmpegDirOrBin());
        }
        addCookies(cmd, url);
        cmd.add("--print");
        cmd.add("after_move:filepath");
        cmd.add(url);

        ProcessRunner.Result result = ProcessRunner.run(cmd, 600);
        if (result.exitCode != 0) {
            throw new IllegalArgumentException(youtubeHint(url, trimErr(result.stderr, result.stdout)));
        }

        String filepath = findDownloadedFile(dir, result.stdout);
        if (filepath == null) {
            throw new IllegalStateException("下载的文件不存在");
        }
        File file = new File(filepath);
        Map<String, Object> map = new LinkedHashMap<String, Object>();
        map.put("filepath", file.getAbsolutePath());
        map.put("filename", file.getName());
        map.put("title", stripExt(file.getName()));
        map.put("ext", extension(file.getName()));
        return map;
    }

    public Map<String, Object> getDirectUrl(String url, String formatId) throws Exception {
        String effectiveFormat = formatId == null || formatId.isEmpty()
                ? "bestvideo+bestaudio/best" : formatId;
        List<String> cmd = baseCmd();
        cmd.add("-f");
        cmd.add(effectiveFormat);
        cmd.add("--dump-json");
        cmd.add("--no-playlist");
        addCookies(cmd, url);
        cmd.add(url);

        ProcessRunner.Result result = ProcessRunner.run(cmd, 180);
        if (result.exitCode != 0) {
            throw new IllegalArgumentException(youtubeHint(url, trimErr(result.stderr, result.stdout)));
        }
        JsonNode info = objectMapper.readTree(result.stdout);
        String direct = text(info, "url");
        if (direct.isEmpty() && info.has("requested_formats") && info.get("requested_formats").isArray()
                && info.get("requested_formats").size() > 0) {
            direct = text(info.get("requested_formats").get(0), "url");
        }
        if (direct.isEmpty()) {
            throw new IllegalArgumentException("该视频不支持直链下载，请使用服务端下载模式");
        }
        Map<String, Object> map = new LinkedHashMap<String, Object>();
        map.put("direct_url", direct);
        map.put("ext", textOr(info, "ext", "mp4"));
        Long size = longOrNull(info, "filesize");
        if (size == null) {
            size = longOrNull(info, "filesize_approx");
        }
        map.put("filesize", size);
        map.put("title", textOr(info, "title", "video"));
        return map;
    }

    public JsonNode dumpJson(String url) throws Exception {
        List<String> cmd = baseCmd();
        cmd.add("--dump-json");
        cmd.add("--no-playlist");
        addCookies(cmd, url);
        cmd.add(url);
        ProcessRunner.Result result = ProcessRunner.run(cmd, 180);
        if (result.exitCode != 0) {
            throw new IllegalArgumentException(youtubeHint(url, trimErr(result.stderr, result.stdout)));
        }
        return objectMapper.readTree(result.stdout);
    }

    public File downloadSubtitles(String url, String lang, boolean auto) throws Exception {
        File dir = new File(properties.getDownloadDir(), "subs");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        String prefix = new File(dir, "sub_" + System.currentTimeMillis()).getAbsolutePath();
        List<String> cmd = baseCmd();
        cmd.add("--skip-download");
        cmd.add("--no-playlist");
        if (auto) {
            cmd.add("--write-auto-sub");
        } else {
            cmd.add("--write-sub");
        }
        cmd.add("--sub-lang");
        cmd.add(lang);
        cmd.add("--sub-format");
        cmd.add("vtt/best");
        cmd.add("-o");
        cmd.add(prefix + ".%(ext)s");
        addCookies(cmd, url);
        cmd.add(url);
        ProcessRunner.Result result = ProcessRunner.run(cmd, 180);
        if (result.exitCode != 0) {
            throw new IllegalArgumentException(youtubeHint(url, trimErr(result.stderr, result.stdout)));
        }
        File[] files = dir.listFiles();
        if (files == null) {
            return null;
        }
        File newest = null;
        for (File f : files) {
            if (f.getName().startsWith(new File(prefix).getName()) && f.getName().endsWith(".vtt")) {
                if (newest == null || f.lastModified() > newest.lastModified()) {
                    newest = f;
                }
            }
        }
        return newest;
    }

    private Map<String, Object> buildParseResult(JsonNode info) {
        List<Map<String, Object>> formats = extractFormats(info);
        Map<String, Object> data = new LinkedHashMap<String, Object>();
        data.put("id", text(info, "id"));
        data.put("title", textOr(info, "title", "未知标题"));
        data.put("thumbnail", text(info, "thumbnail"));
        Integer duration = intOrNull(info, "duration");
        data.put("duration", duration);
        data.put("duration_string", formatDuration(duration));
        String uploader = text(info, "uploader");
        if (uploader.isEmpty()) {
            uploader = textOr(info, "channel", "未知");
        }
        data.put("uploader", uploader);
        String platform = text(info, "extractor");
        if (platform.isEmpty()) {
            platform = textOr(info, "extractor_key", "Unknown");
        }
        data.put("platform", platform);
        data.put("view_count", longOrNull(info, "view_count"));
        data.put("upload_date", text(info, "upload_date"));
        String desc = text(info, "description");
        data.put("description", desc.length() > 200 ? desc.substring(0, 200) : desc);
        data.put("formats", formats);
        data.put("subtitles", keysOf(info.get("subtitles")));
        data.put("automatic_captions", firstKeys(info.get("automatic_captions"), 5));
        return data;
    }

    private List<Map<String, Object>> extractFormats(JsonNode info) {
        List<Map<String, Object>> results = new ArrayList<Map<String, Object>>();
        JsonNode raw = info.get("formats");
        if (raw == null || !raw.isArray()) {
            return results;
        }
        Set<String> seen = new HashSet<String>();
        for (JsonNode f : raw) {
            String vcodec = textOr(f, "vcodec", "none");
            String acodec = textOr(f, "acodec", "none");
            Integer height = intOrNull(f, "height");
            String ext = textOr(f, "ext", "mp4");
            boolean hasVideo = vcodec != null && !"none".equals(vcodec) && !vcodec.isEmpty();
            boolean hasAudio = acodec != null && !"none".equals(acodec) && !acodec.isEmpty();
            if (!hasVideo) {
                continue;
            }
            Long filesize = longOrNull(f, "filesize");
            if (filesize == null) {
                filesize = longOrNull(f, "filesize_approx");
            }
            String sizeLabel = formatFilesize(filesize);
            String resolution = height == null ? "未知"
                    : (textOr(f, "width", "?") + "x" + height);
            String label;
            String key;
            if (hasAudio) {
                label = height + "p " + ext.toUpperCase(Locale.ROOT) + " (" + sizeLabel + ")";
                key = height + "|" + ext + "|av";
            } else {
                label = height + "p " + ext.toUpperCase(Locale.ROOT) + " (仅视频, " + sizeLabel + ")";
                key = height + "|" + ext + "|v";
            }
            if (!seen.add(key)) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<String, Object>();
            item.put("format_id", text(f, "format_id"));
            item.put("ext", ext);
            item.put("resolution", resolution);
            item.put("height", height == null ? 0 : height);
            item.put("filesize", filesize);
            item.put("filesize_approx", filesize);
            item.put("vcodec", vcodec);
            item.put("acodec", hasAudio ? acodec : null);
            item.put("has_audio", hasAudio);
            item.put("label", label);
            results.add(item);
        }
        results.sort((a, b) -> Integer.compare((Integer) b.get("height"), (Integer) a.get("height")));
        boolean anyAudio = false;
        for (Map<String, Object> r : results) {
            if (Boolean.TRUE.equals(r.get("has_audio"))) {
                anyAudio = true;
                break;
            }
        }
        if (!anyAudio && !results.isEmpty()) {
            Map<String, Object> best = new LinkedHashMap<String, Object>(results.get(0));
            best.put("format_id", "bestvideo+bestaudio/best");
            best.put("label", best.get("height") + "p 最佳 (视频+音频合并)");
            best.put("has_audio", true);
            best.put("acodec", "merged");
            results.add(0, best);
        }
        if (results.size() > 15) {
            return results.subList(0, 15);
        }
        return results;
    }

    private List<String> baseCmd() {
        List<String> cmd = new ArrayList<String>();
        cmd.add(properties.getYtdlpPath());
        cmd.add("--quiet");
        cmd.add("--no-warnings");
        return cmd;
    }

    private void addCookies(List<String> cmd) {
        addCookies(cmd, null);
    }

    private void addCookies(List<String> cmd, String url) {
        String cookies = properties.getCookiesFile();
        if (cookies != null && !cookies.trim().isEmpty()) {
            File f = new File(cookies.trim());
            if (!f.isFile()) {
                throw new IllegalArgumentException("YouTube Cookie 文件不存在：" + cookies.trim());
            }
            cmd.add("--cookies");
            cmd.add(cookies.trim());
            return;
        }
        // Parity with Python apply_youtube_auth: cookies-from-browser for YouTube when no file.
        if (url != null && isYoutubeUrl(url)) {
            String browser = properties.getCookiesFromBrowser();
            if (browser == null || browser.trim().isEmpty()) {
                browser = "edge";
            }
            cmd.add("--cookies-from-browser");
            cmd.add(browser.trim());
        }
    }

    private static boolean isYoutubeUrl(String url) {
        if (url == null) {
            return false;
        }
        String lowered = url.toLowerCase(Locale.ROOT);
        return lowered.contains("youtube.com") || lowered.contains("youtu.be");
    }

    private boolean hasFfmpeg() {
        try {
            List<String> cmd = new ArrayList<String>();
            cmd.add(properties.getFfmpegPath());
            cmd.add("-version");
            ProcessRunner.Result r = ProcessRunner.run(cmd, 10);
            return r.exitCode == 0;
        } catch (Exception e) {
            return false;
        }
    }

    private String ffmpegDirOrBin() {
        File f = new File(properties.getFfmpegPath());
        if (f.isFile()) {
            File parent = f.getParentFile();
            return parent == null ? properties.getFfmpegPath() : parent.getAbsolutePath();
        }
        return properties.getFfmpegPath();
    }

    private String findDownloadedFile(File dir, String stdout) {
        String[] lines = stdout == null ? new String[0] : stdout.split("\\R");
        for (int i = lines.length - 1; i >= 0; i--) {
            String line = lines[i].trim();
            if (line.isEmpty()) {
                continue;
            }
            File f = new File(line);
            if (f.isFile()) {
                return f.getAbsolutePath();
            }
        }
        File[] files = dir.listFiles();
        if (files == null || files.length == 0) {
            return null;
        }
        File newest = files[0];
        for (File f : files) {
            if (f.isFile() && f.lastModified() > newest.lastModified()) {
                newest = f;
            }
        }
        return newest.isFile() ? newest.getAbsolutePath() : null;
    }

    private static String sanitize(String name) {
        return name.replaceAll("[\\\\/*?:\"<>|]", "_");
    }

    private static String stripExt(String name) {
        int i = name.lastIndexOf('.');
        return i > 0 ? name.substring(0, i) : name;
    }

    private static String extension(String name) {
        int i = name.lastIndexOf('.');
        return i > 0 ? name.substring(i + 1) : "mp4";
    }

    private static String formatDuration(Integer seconds) {
        if (seconds == null || seconds <= 0) {
            return "00:00";
        }
        int h = seconds / 3600;
        int m = (seconds % 3600) / 60;
        int s = seconds % 60;
        if (h > 0) {
            return String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s);
        }
        return String.format(Locale.ROOT, "%d:%02d", m, s);
    }

    private static String formatFilesize(Long size) {
        if (size == null || size <= 0) {
            return "未知大小";
        }
        if (size < 1024 * 1024) {
            return (size / 1024) + "KB";
        }
        if (size < 1024L * 1024 * 1024) {
            return String.format(Locale.ROOT, "%.1fMB", size / (1024.0 * 1024));
        }
        return String.format(Locale.ROOT, "%.2fGB", size / (1024.0 * 1024 * 1024));
    }

    private static String text(JsonNode n, String field) {
        if (n == null || !n.has(field) || n.get(field).isNull()) {
            return "";
        }
        return n.get(field).asText("");
    }

    private static String textOr(JsonNode n, String field, String def) {
        String v = text(n, field);
        return v.isEmpty() ? def : v;
    }

    private static Integer intOrNull(JsonNode n, String field) {
        if (n == null || !n.has(field) || n.get(field).isNull()) {
            return null;
        }
        return n.get(field).asInt();
    }

    private static Long longOrNull(JsonNode n, String field) {
        if (n == null || !n.has(field) || n.get(field).isNull()) {
            return null;
        }
        return n.get(field).asLong();
    }

    private static List<String> keysOf(JsonNode node) {
        List<String> keys = new ArrayList<String>();
        if (node != null && node.isObject()) {
            node.fieldNames().forEachRemaining(keys::add);
        }
        return keys;
    }

    private static List<String> firstKeys(JsonNode node, int limit) {
        List<String> keys = keysOf(node);
        if (keys.size() > limit) {
            return keys.subList(0, limit);
        }
        return keys;
    }

    private static String trimErr(String stderr, String stdout) {
        String msg = (stderr == null || stderr.trim().isEmpty()) ? stdout : stderr;
        if (msg == null) {
            return "yt-dlp 执行失败";
        }
        msg = msg.trim();
        if (msg.length() > 400) {
            msg = msg.substring(msg.length() - 400);
        }
        return msg;
    }

    private String youtubeHint(String url, String err) {
        if (!isYoutubeUrl(url)) {
            return err;
        }
        String browser = properties.getCookiesFromBrowser();
        if (browser == null || browser.trim().isEmpty()) {
            browser = "edge";
        }
        String lower = err == null ? "" : err.toLowerCase(Locale.ROOT);
        if (lower.contains("sign in") || lower.contains("login") || lower.contains("cookies")
                || lower.contains("cookie") || lower.contains("confirm you're not a bot")) {
            return err + " — YouTube 需要登录。请用 " + browser
                    + " 打开 https://www.youtube.com 并登录后重试，或设置 YTDLP_COOKIES_FILE。";
        }
        return err;
    }
}
