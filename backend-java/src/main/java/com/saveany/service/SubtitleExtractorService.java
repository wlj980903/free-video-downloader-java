package com.saveany.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class SubtitleExtractorService {

    private static final List<String> PREFERRED = Arrays.asList(
            "zh-Hans", "zh", "zh-CN", "en", "ja", "ko");

    private final YtDlpService ytDlpService;
    private final ObjectMapper objectMapper;
    private final OkHttpClient client;

    public SubtitleExtractorService(YtDlpService ytDlpService, ObjectMapper objectMapper) {
        this.ytDlpService = ytDlpService;
        this.objectMapper = objectMapper;
        this.client = new OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .followRedirects(true)
                .build();
    }

    public Map<String, Object> extract(String url) throws Exception {
        if (isBilibili(url)) {
            Map<String, Object> bili = extractBilibili(url);
            if (Boolean.TRUE.equals(bili.get("has_subtitle"))) {
                return bili;
            }
        }

        JsonNode info = ytDlpService.dumpJson(url);
        JsonNode manual = info.get("subtitles");
        JsonNode auto = info.get("automatic_captions");

        Pick pick = pickBest(manual, auto);
        if (pick == null) {
            return empty();
        }

        File vtt = ytDlpService.downloadSubtitles(url, pick.lang, pick.auto);
        if (vtt == null || !vtt.isFile()) {
            return empty();
        }
        List<Map<String, Object>> segments = parseVtt(vtt);
        // cleanup temp sub file
        //noinspection ResultOfMethodCallIgnored
        vtt.delete();

        StringBuilder full = new StringBuilder();
        for (Map<String, Object> seg : segments) {
            if (full.length() > 0) {
                full.append(' ');
            }
            full.append(seg.get("text"));
        }
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("has_subtitle", !segments.isEmpty());
        result.put("language", pick.lang);
        result.put("subtitle_type", pick.auto ? "auto" : "manual");
        result.put("segments", segments);
        result.put("full_text", full.toString());
        return result;
    }

    private Map<String, Object> extractBilibili(String url) {
        try {
            String bvid = parseBvid(url);
            if (bvid == null) {
                return empty();
            }
            String ua = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36";
            String referer = "https://www.bilibili.com/video/" + bvid;
            JsonNode view = getJson("https://api.bilibili.com/x/web-interface/view?bvid=" + bvid, ua, referer);
            JsonNode data = view.path("data");
            long cid = data.path("cid").asLong(0);
            long aid = data.path("aid").asLong(0);
            if (cid == 0 || aid == 0) {
                return empty();
            }
            JsonNode dm = getJson(
                    "https://api.bilibili.com/x/v2/dm/view?aid=" + aid + "&oid=" + cid + "&type=1",
                    ua, referer);
            JsonNode subs = dm.path("data").path("subtitle").path("subtitles");
            if (!subs.isArray() || subs.size() == 0) {
                return empty();
            }
            JsonNode best = subs.get(0);
            for (JsonNode s : subs) {
                String lan = s.path("lan").asText("");
                if ("zh".equals(lan) || "zh-Hans".equals(lan)) {
                    best = s;
                    break;
                }
            }
            String lan = best.path("lan").asText("zh");
            String subType = lan.startsWith("ai-") ? "auto" : "manual";
            String subUrl = best.path("subtitle_url").asText("");
            if (subUrl.startsWith("//")) {
                subUrl = "https:" + subUrl;
            }
            if (subUrl.startsWith("http://")) {
                subUrl = "https://" + subUrl.substring(7);
            }
            if (subUrl.isEmpty()) {
                return empty();
            }
            JsonNode subJson = getJson(subUrl, ua, referer);
            List<Map<String, Object>> segments = new ArrayList<Map<String, Object>>();
            StringBuilder full = new StringBuilder();
            for (JsonNode item : subJson.path("body")) {
                String content = item.path("content").asText("").trim();
                if (content.isEmpty()) {
                    continue;
                }
                Map<String, Object> seg = new LinkedHashMap<String, Object>();
                seg.put("start", round2(item.path("from").asDouble(0)));
                seg.put("end", round2(item.path("to").asDouble(0)));
                seg.put("text", content);
                segments.add(seg);
                if (full.length() > 0) {
                    full.append(' ');
                }
                full.append(content);
            }
            Map<String, Object> result = new LinkedHashMap<String, Object>();
            result.put("has_subtitle", !segments.isEmpty());
            result.put("language", lan);
            result.put("subtitle_type", subType);
            result.put("segments", segments);
            result.put("full_text", full.toString());
            return result;
        } catch (Exception e) {
            return empty();
        }
    }

    private JsonNode getJson(String url, String ua, String referer) throws Exception {
        Request request = new Request.Builder()
                .url(url)
                .header("User-Agent", ua)
                .header("Referer", referer)
                .get()
                .build();
        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful() || response.body() == null) {
                throw new IllegalStateException("HTTP " + response.code());
            }
            return objectMapper.readTree(response.body().string());
        }
    }

    private Pick pickBest(JsonNode manual, JsonNode auto) {
        if (manual != null && manual.isObject()) {
            for (String lang : PREFERRED) {
                if (manual.has(lang) && !"danmaku".equals(lang)) {
                    return new Pick(lang, false);
                }
            }
            java.util.Iterator<String> it = manual.fieldNames();
            while (it.hasNext()) {
                String lang = it.next();
                if (!"danmaku".equals(lang)) {
                    return new Pick(lang, false);
                }
            }
        }
        if (auto != null && auto.isObject()) {
            for (String lang : PREFERRED) {
                if (auto.has(lang)) {
                    return new Pick(lang, true);
                }
            }
            java.util.Iterator<String> it = auto.fieldNames();
            if (it.hasNext()) {
                return new Pick(it.next(), true);
            }
        }
        return null;
    }

    private List<Map<String, Object>> parseVtt(File file) throws Exception {
        List<Map<String, Object>> segments = new ArrayList<Map<String, Object>>();
        Pattern ts = Pattern.compile(
                "(\\d{2}):(\\d{2}):(\\d{2})\\.(\\d{3})\\s+-->\\s+(\\d{2}):(\\d{2}):(\\d{2})\\.(\\d{3})");
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            Double start = null;
            Double end = null;
            StringBuilder text = new StringBuilder();
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("WEBVTT") || line.startsWith("NOTE")
                        || line.matches("^\\d+$") || line.startsWith("Kind:") || line.startsWith("Language:")) {
                    if (start != null && text.length() > 0) {
                        Map<String, Object> seg = new LinkedHashMap<String, Object>();
                        seg.put("start", round2(start));
                        seg.put("end", round2(end == null ? start : end));
                        seg.put("text", text.toString().trim());
                        segments.add(seg);
                    }
                    start = null;
                    end = null;
                    text.setLength(0);
                    continue;
                }
                Matcher m = ts.matcher(line);
                if (m.find()) {
                    start = toSeconds(m.group(1), m.group(2), m.group(3), m.group(4));
                    end = toSeconds(m.group(5), m.group(6), m.group(7), m.group(8));
                    continue;
                }
                String cleaned = line.replaceAll("<[^>]+>", "").trim();
                if (!cleaned.isEmpty()) {
                    if (text.length() > 0) {
                        text.append(' ');
                    }
                    text.append(cleaned);
                }
            }
            if (start != null && text.length() > 0) {
                Map<String, Object> seg = new LinkedHashMap<String, Object>();
                seg.put("start", round2(start));
                seg.put("end", round2(end == null ? start : end));
                seg.put("text", text.toString().trim());
                segments.add(seg);
            }
        }
        return segments;
    }

    private static double toSeconds(String h, String m, String s, String ms) {
        return Integer.parseInt(h) * 3600
                + Integer.parseInt(m) * 60
                + Integer.parseInt(s)
                + Integer.parseInt(ms) / 1000.0;
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private static boolean isBilibili(String url) {
        String lower = url.toLowerCase(Locale.ROOT);
        return lower.contains("bilibili.com") || lower.contains("b23.tv");
    }

    private static String parseBvid(String url) {
        Matcher m = Pattern.compile("BV[0-9A-Za-z]+").matcher(url);
        if (m.find()) {
            return m.group();
        }
        return null;
    }

    private static Map<String, Object> empty() {
        Map<String, Object> map = new LinkedHashMap<String, Object>();
        map.put("has_subtitle", false);
        map.put("language", "");
        map.put("subtitle_type", "none");
        map.put("segments", new ArrayList<Object>());
        map.put("full_text", "");
        return map;
    }

    private static class Pick {
        final String lang;
        final boolean auto;

        Pick(String lang, boolean auto) {
            this.lang = lang;
            this.auto = auto;
        }
    }
}
