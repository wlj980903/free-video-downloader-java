package com.saveany.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.saveany.config.SaveAnyProperties;
import okhttp3.Cookie;
import okhttp3.CookieJar;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class DouyinParserService {

    private static final Logger log = LoggerFactory.getLogger(DouyinParserService.class);
    private static final Pattern URL_PATTERN = Pattern.compile("https?://\\S+", Pattern.CASE_INSENSITIVE);
    private static final Pattern WAF_CHALLENGE = Pattern.compile("wci=\"([^\"]+)\"\\s*,\\s*cs=\"([^\"]+)\"");
    private static final String API_URL = "https://www.iesdouyin.com/web/api/v2/aweme/iteminfo/";

    private final SaveAnyProperties properties;
    private final ObjectMapper objectMapper;
    private final OkHttpClient client;
    private final Map<String, List<Cookie>> cookieStore = new ConcurrentHashMap<String, List<Cookie>>();

    public DouyinParserService(SaveAnyProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        CookieJar jar = new CookieJar() {
            @Override
            public void saveFromResponse(HttpUrl url, List<Cookie> cookies) {
                cookieStore.put(url.host(), new ArrayList<Cookie>(cookies));
            }

            @Override
            public List<Cookie> loadForRequest(HttpUrl url) {
                List<Cookie> cookies = cookieStore.get(url.host());
                return cookies == null ? Collections.<Cookie>emptyList() : cookies;
            }
        };
        this.client = new OkHttpClient.Builder()
                .cookieJar(jar)
                .followRedirects(true)
                .followSslRedirects(true)
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .build();
    }

    public static boolean isDouyinUrl(String url) {
        try {
            String candidate = extractFirstUrl(url);
            if (candidate == null) {
                candidate = url;
            }
            String host = URI.create(candidate).getHost();
            if (host == null) {
                return false;
            }
            host = host.toLowerCase(Locale.ROOT);
            return host.contains("douyin.com") || host.contains("iesdouyin.com");
        } catch (Exception e) {
            return false;
        }
    }

    public Map<String, Object> parse(String url) throws Exception {
        String shareUrl = requireUrl(url);
        String resolved = resolveRedirect(shareUrl);
        String videoId = extractVideoId(resolved);
        JsonNode item = fetchItemInfo(videoId, resolved);
        return buildResult(item, videoId);
    }

    public Map<String, Object> download(String url) throws Exception {
        String shareUrl = requireUrl(url);
        String resolved = resolveRedirect(shareUrl);
        String videoId = extractVideoId(resolved);
        JsonNode item = fetchItemInfo(videoId, resolved);
        String mediaUrl = getMediaUrl(item);
        String title = text(item, "desc");
        if (title.isEmpty()) {
            title = "douyin_" + videoId;
        }
        String safe = title.replaceAll("[\\\\/*?:\"<>|\\n\\r\\t#@]", "_").replaceAll("_+", "_");
        if (safe.length() > 60) {
            safe = safe.substring(0, 60);
        }
        if (safe.isEmpty()) {
            safe = "douyin_" + videoId;
        }
        File dir = new File(properties.getDownloadDir());
        if (!dir.exists()) {
            dir.mkdirs();
        }
        String filename = safe + ".mp4";
        File filepath = new File(dir, filename);
        downloadFile(mediaUrl, filepath);

        Map<String, Object> map = new LinkedHashMap<String, Object>();
        map.put("filepath", filepath.getAbsolutePath());
        map.put("filename", filename);
        map.put("title", title);
        map.put("ext", "mp4");
        return map;
    }

    /** Extract first http(s) URL from bare link or share clipboard text. */
    public static String extractFirstUrl(String text) {
        if (text == null) {
            return null;
        }
        Matcher m = URL_PATTERN.matcher(text);
        if (!m.find()) {
            return null;
        }
        return m.group().replaceAll("[)\",;!?]+$", "");
    }

    private String requireUrl(String text) {
        String found = extractFirstUrl(text);
        if (found == null) {
            throw new IllegalArgumentException("未找到有效的抖音链接");
        }
        return found;
    }

    private String resolveRedirect(String shareUrl) throws Exception {
        Request request = new Request.Builder()
                .url(shareUrl)
                .header("User-Agent", desktopUa())
                .header("Referer", "https://www.douyin.com/")
                .get()
                .build();
        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                throw new IllegalArgumentException("链接解析失败: HTTP " + response.code());
            }
            return response.request().url().toString();
        }
    }

    private String extractVideoId(String url) {
        URI uri = URI.create(url);
        String query = uri.getQuery();
        if (query != null) {
            for (String part : query.split("&")) {
                String[] kv = part.split("=", 2);
                if (kv.length == 2) {
                    String key = kv[0];
                    if ("modal_id".equals(key) || "item_ids".equals(key)
                            || "group_id".equals(key) || "aweme_id".equals(key)) {
                        Matcher m = Pattern.compile("(\\d{8,24})").matcher(kv[1]);
                        if (m.find()) {
                            return m.group(1);
                        }
                    }
                }
            }
        }
        String path = uri.getPath() == null ? "" : uri.getPath();
        for (String pattern : new String[]{"/video/(\\d{8,24})", "/note/(\\d{8,24})", "/(\\d{8,24})(?:/|$)"}) {
            Matcher m = Pattern.compile(pattern).matcher(path);
            if (m.find()) {
                return m.group(1);
            }
        }
        Matcher fallback = Pattern.compile("(\\d{15,24})").matcher(url);
        if (fallback.find()) {
            return fallback.group(1);
        }
        throw new IllegalArgumentException("无法从链接中提取视频ID");
    }

    private JsonNode fetchItemInfo(String videoId, String resolvedUrl) throws Exception {
        try {
            return fetchViaApi(videoId);
        } catch (Exception e) {
            return fetchViaSharePage(videoId, resolvedUrl);
        }
    }

    private JsonNode fetchViaApi(String videoId) throws Exception {
        HttpUrl url = HttpUrl.parse(API_URL).newBuilder()
                .addQueryParameter("item_ids", videoId)
                .build();
        Request request = new Request.Builder()
                .url(url)
                .header("User-Agent", desktopUa())
                .get()
                .build();
        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful() || response.body() == null) {
                throw new IllegalArgumentException("API 请求失败");
            }
            JsonNode data = objectMapper.readTree(response.body().string());
            JsonNode items = data.get("item_list");
            if (items != null && items.isArray() && items.size() > 0) {
                return items.get(0);
            }
            throw new IllegalArgumentException("API 返回空数据");
        }
    }

    private JsonNode fetchViaSharePage(String videoId, String resolvedUrl) throws Exception {
        String shareUrl;
        URI uri = URI.create(resolvedUrl);
        if (uri.getHost() != null && uri.getHost().contains("iesdouyin.com")) {
            shareUrl = resolvedUrl;
        } else {
            shareUrl = "https://www.iesdouyin.com/share/video/" + videoId + "/";
        }
        Request request = new Request.Builder()
                .url(shareUrl)
                .header("User-Agent", mobileUa())
                .header("Referer", "https://www.douyin.com/")
                .get()
                .build();
        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful() || response.body() == null) {
                throw new IllegalArgumentException("分享页请求失败");
            }
            String html = response.body().string();
            if (html.contains("Please wait...") && html.contains("wci=") && html.contains("cs=")) {
                html = solveWafAndRetry(html, shareUrl);
            }
            JsonNode router = extractRouterData(html);
            if (router == null) {
                throw new IllegalArgumentException("无法从分享页提取数据（WAF 未通过或页面结构已变）");
            }
            JsonNode loader = router.get("loaderData");
            if (loader != null && loader.isObject()) {
                java.util.Iterator<String> fields = loader.fieldNames();
                while (fields.hasNext()) {
                    JsonNode node = loader.get(fields.next());
                    if (node != null && node.has("videoInfoRes")) {
                        JsonNode list = node.path("videoInfoRes").path("item_list");
                        if (list.isArray() && list.size() > 0) {
                            return list.get(0);
                        }
                    }
                }
            }
            throw new IllegalArgumentException("分享页中未找到视频信息");
        }
    }

    /**
     * Port of Python DouyinParser._solve_waf_and_retry (SHA-256 PoW cookie challenge).
     */
    private String solveWafAndRetry(String html, String pageUrl) {
        Matcher match = WAF_CHALLENGE.matcher(html);
        if (!match.find()) {
            return html;
        }
        String cookieName = match.group(1);
        String challengeBlob = match.group(2);
        try {
            String decoded = new String(decodeB64(challengeBlob), StandardCharsets.UTF_8);
            JsonNode challengeData = objectMapper.readTree(decoded);
            byte[] prefix = decodeB64(challengeData.path("v").path("a").asText());
            String expected = toHex(decodeB64(challengeData.path("v").path("c").asText()));

            MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
            for (int candidate = 0; candidate <= 1_000_000; candidate++) {
                sha256.reset();
                sha256.update(prefix);
                sha256.update(String.valueOf(candidate).getBytes(StandardCharsets.UTF_8));
                String digest = toHex(sha256.digest());
                if (!digest.equals(expected)) {
                    continue;
                }
                com.fasterxml.jackson.databind.node.ObjectNode mutable =
                        (com.fasterxml.jackson.databind.node.ObjectNode) challengeData.deepCopy();
                mutable.put("d", Base64.getEncoder().encodeToString(
                        String.valueOf(candidate).getBytes(StandardCharsets.UTF_8)));
                String cookieVal = Base64.getEncoder().encodeToString(
                        objectMapper.writeValueAsBytes(mutable));

                HttpUrl httpUrl = HttpUrl.parse(pageUrl);
                if (httpUrl == null) {
                    return html;
                }
                Cookie cookie = new Cookie.Builder()
                        .name(cookieName)
                        .value(cookieVal)
                        .domain(httpUrl.host())
                        .path("/")
                        .build();
                List<Cookie> list = new ArrayList<Cookie>();
                list.add(cookie);
                cookieStore.put(httpUrl.host(), list);

                Request retry = new Request.Builder()
                        .url(pageUrl)
                        .header("User-Agent", mobileUa())
                        .header("Referer", "https://www.douyin.com/")
                        .get()
                        .build();
                try (Response response = client.newCall(retry).execute()) {
                    if (response.body() != null) {
                        log.info("Douyin WAF challenge solved (candidate={})", candidate);
                        return response.body().string();
                    }
                }
                break;
            }
        } catch (Exception e) {
            log.warn("Douyin WAF solve failed: {}", e.getMessage());
        }
        return html;
    }

    private static byte[] decodeB64(String value) {
        String normalized = value.replace('-', '+').replace('_', '/');
        int pad = (4 - (normalized.length() % 4)) % 4;
        StringBuilder sb = new StringBuilder(normalized);
        for (int i = 0; i < pad; i++) {
            sb.append('=');
        }
        return Base64.getDecoder().decode(sb.toString());
    }

    private static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format(Locale.ROOT, "%02x", b));
        }
        return sb.toString();
    }

    private JsonNode extractRouterData(String html) {
        String marker = "window._ROUTER_DATA = ";
        int start = html.indexOf(marker);
        if (start < 0) {
            return null;
        }
        int idx = start + marker.length();
        while (idx < html.length() && Character.isWhitespace(html.charAt(idx))) {
            idx++;
        }
        if (idx >= html.length() || html.charAt(idx) != '{') {
            return null;
        }
        int depth = 0;
        boolean inStr = false;
        boolean escaped = false;
        for (int cursor = idx; cursor < html.length(); cursor++) {
            char ch = html.charAt(cursor);
            if (inStr) {
                if (escaped) {
                    escaped = false;
                } else if (ch == '\\') {
                    escaped = true;
                } else if (ch == '"') {
                    inStr = false;
                }
                continue;
            }
            if (ch == '"') {
                inStr = true;
            } else if (ch == '{') {
                depth++;
            } else if (ch == '}') {
                depth--;
                if (depth == 0) {
                    try {
                        return objectMapper.readTree(html.substring(idx, cursor + 1));
                    } catch (Exception e) {
                        return null;
                    }
                }
            }
        }
        return null;
    }

    private String getMediaUrl(JsonNode item) {
        JsonNode urls = item.path("video").path("play_addr").path("url_list");
        if (!urls.isArray() || urls.size() == 0) {
            throw new IllegalArgumentException("未找到视频播放地址");
        }
        return urls.get(0).asText().replace("playwm", "play");
    }

    private Map<String, Object> buildResult(JsonNode item, String videoId) {
        String title = text(item, "desc");
        if (title.isEmpty()) {
            title = "抖音视频_" + videoId;
        }
        JsonNode video = item.path("video");
        JsonNode playUrls = video.path("play_addr").path("url_list");
        JsonNode coverUrls = video.path("cover").path("url_list");
        int duration = video.path("duration").asInt(0);
        int durationSec = duration > 1000 ? duration / 1000 : duration;
        int width = video.path("width").asInt(0);
        int height = video.path("height").asInt(0);

        List<Map<String, Object>> formats = new ArrayList<Map<String, Object>>();
        if (playUrls.isArray() && playUrls.size() > 0) {
            String clean = playUrls.get(0).asText().replace("playwm", "play");
            Map<String, Object> f = new LinkedHashMap<String, Object>();
            f.put("format_id", "douyin_nowm");
            f.put("ext", "mp4");
            f.put("resolution", (width > 0 && height > 0) ? (width + "x" + height) : "原始");
            f.put("height", height > 0 ? height : 720);
            f.put("filesize", null);
            f.put("filesize_approx", null);
            f.put("vcodec", "h264");
            f.put("acodec", "aac");
            f.put("has_audio", true);
            f.put("label", height > 0 ? ("无水印 MP4 (" + height + "p)") : "无水印 MP4 (原始画质)");
            f.put("_direct_url", clean);
            formats.add(f);
        }

        Map<String, Object> data = new LinkedHashMap<String, Object>();
        data.put("id", videoId);
        data.put("title", title);
        data.put("thumbnail", coverUrls.isArray() && coverUrls.size() > 0 ? coverUrls.get(0).asText() : "");
        data.put("duration", durationSec);
        data.put("duration_string", formatDuration(durationSec));
        data.put("uploader", textOr(item.path("author"), "nickname", "抖音用户"));
        data.put("platform", "抖音");
        JsonNode stats = item.path("statistics");
        long views = stats.path("play_count").asLong(0);
        if (views == 0) {
            views = stats.path("digg_count").asLong(0);
        }
        data.put("view_count", views == 0 ? null : views);
        data.put("upload_date", "");
        data.put("description", title.length() > 200 ? title.substring(0, 200) : title);
        data.put("formats", formats);
        data.put("subtitles", new ArrayList<String>());
        data.put("automatic_captions", new ArrayList<String>());
        return data;
    }

    private void downloadFile(String url, File filepath) throws Exception {
        Request request = new Request.Builder()
                .url(url)
                .header("User-Agent", desktopUa())
                .header("Referer", "https://www.douyin.com/")
                .get()
                .build();
        File part = new File(filepath.getAbsolutePath() + ".part");
        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful() || response.body() == null) {
                throw new IllegalArgumentException("文件下载失败: HTTP " + response.code());
            }
            ResponseBody body = response.body();
            try (InputStream in = body.byteStream(); FileOutputStream out = new FileOutputStream(part)) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) >= 0) {
                    out.write(buf, 0, n);
                }
            }
        }
        if (!part.renameTo(filepath)) {
            throw new IllegalArgumentException("文件下载失败: 无法写入目标文件");
        }
    }

    private static String desktopUa() {
        return "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                + "(KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36";
    }

    private static String mobileUa() {
        return "Mozilla/5.0 (iPhone; CPU iPhone OS 16_0 like Mac OS X) "
                + "AppleWebKit/605.1.15 (KHTML, like Gecko) Version/16.0 Mobile/15E148 Safari/604.1";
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

    private static String formatDuration(int seconds) {
        if (seconds <= 0) {
            return "00:00";
        }
        int m = seconds / 60;
        int s = seconds % 60;
        int h = m / 60;
        m = m % 60;
        if (h > 0) {
            return String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s);
        }
        return String.format(Locale.ROOT, "%d:%02d", m, s);
    }
}
