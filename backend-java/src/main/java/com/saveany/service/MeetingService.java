package com.saveany.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.saveany.config.SaveAnyProperties;
import com.saveany.util.ExternalToolResolver;
import com.saveany.util.ProcessRunner;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Meeting upload / job status / ffmpeg extract.
 * Transcription backends (in order):
 * 1) WHISPER_CLI — whisper.cpp executable
 * 2) ASR_HTTP_URL — simple cloud/HTTP ASR (POST multipart wav)
 * 3) Python sidecar scripts/faster_whisper_transcribe.py (optional fallback)
 */
@Service
public class MeetingService {

    private static final long MAX_BYTES = 2L * 1024 * 1024 * 1024;
    private static final Set<String> ALLOWED = new HashSet<String>(Arrays.asList(
            ".mp4", ".mkv", ".mov", ".webm", ".m4v", ".avi", ".mp3", ".m4a", ".wav", ".aac"));

    private final SaveAnyProperties properties;
    private final ExternalToolResolver tools;
    private final ObjectMapper objectMapper;
    private final OkHttpClient httpClient;
    private final Map<String, Map<String, Object>> jobs = new ConcurrentHashMap<String, Map<String, Object>>();
    private final ExecutorService executor = Executors.newCachedThreadPool();

    public MeetingService(SaveAnyProperties properties, ExternalToolResolver tools, ObjectMapper objectMapper) {
        this.properties = properties;
        this.tools = tools;
        this.objectMapper = objectMapper;
        this.httpClient = new OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(600, TimeUnit.SECONDS)
                .writeTimeout(120, TimeUnit.SECONDS)
                .build();
    }

    public Map<String, Object> upload(MultipartFile file, long userId) throws Exception {
        String name = file.getOriginalFilename() == null ? "meeting.mp4" : new File(file.getOriginalFilename()).getName();
        String ext = "";
        int dot = name.lastIndexOf('.');
        if (dot >= 0) {
            ext = name.substring(dot).toLowerCase(Locale.ROOT);
        }
        if (!ALLOWED.contains(ext)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请上传 mp4、mkv、mov、mp3、wav 等录屏或音频");
        }
        String jobId = UUID.randomUUID().toString().replace("-", "");
        File folder = new File(properties.getMeetingDir(), jobId);
        if (!folder.mkdirs()) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "无法创建任务目录");
        }
        File src = new File(folder, "source" + ext);
        File wav = new File(folder, "audio.wav");
        long size = 0;
        try (InputStream in = file.getInputStream(); FileOutputStream out = new FileOutputStream(src)) {
            byte[] buf = new byte[1024 * 1024];
            int n;
            while ((n = in.read(buf)) >= 0) {
                size += n;
                if (size > MAX_BYTES) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "文件超过 2GB");
                }
                out.write(buf, 0, n);
            }
        } catch (ResponseStatusException e) {
            deleteQuiet(folder);
            throw e;
        } catch (Exception e) {
            deleteQuiet(folder);
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "保存文件失败: " + e.getMessage());
        }
        if (size == 0) {
            deleteQuiet(folder);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "文件是空的");
        }

        Map<String, Object> job = new ConcurrentHashMap<String, Object>();
        job.put("id", jobId);
        job.put("user_id", userId);
        job.put("filename", name);
        job.put("status", "queued");
        job.put("progress", 0);
        job.put("message", "已收到录屏，等待处理");
        job.put("duration", 0.0);
        job.put("segments", new ArrayList<Map<String, Object>>());
        job.put("full_text", "");
        jobs.put(jobId, job);
        pruneJobs();

        executor.submit(() -> runJob(job, src, wav));

        Map<String, Object> data = new LinkedHashMap<String, Object>();
        data.put("id", jobId);
        Map<String, Object> resp = new LinkedHashMap<String, Object>();
        resp.put("success", true);
        resp.put("data", data);
        return resp;
    }

    public Map<String, Object> getJob(String jobId, long userId) {
        Map<String, Object> job = owned(jobId, userId);
        Map<String, Object> data = new LinkedHashMap<String, Object>();
        data.put("id", job.get("id"));
        data.put("filename", job.get("filename"));
        data.put("status", job.get("status"));
        data.put("progress", job.get("progress"));
        data.put("message", job.get("message"));
        data.put("duration", job.get("duration"));
        boolean done = "transcribed".equals(job.get("status"));
        data.put("segments", done ? job.get("segments") : new ArrayList<Object>());
        data.put("full_text", done ? job.get("full_text") : "");
        Map<String, Object> resp = new LinkedHashMap<String, Object>();
        resp.put("success", true);
        resp.put("data", data);
        return resp;
    }

    public Map<String, Object> owned(String jobId, long userId) {
        Map<String, Object> job = jobs.get(jobId);
        if (job == null || !Long.valueOf(userId).equals(asLong(job.get("user_id")))) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "找不到这个分析任务");
        }
        return job;
    }

    private void runJob(Map<String, Object> job, File src, File wav) {
        try {
            set(job, "status", "extracting", "message", "正在从录屏提取音频");
            double duration = mediaDuration(src);
            job.put("duration", duration);
            extractWav(src, wav);

            set(job, "status", "transcribing", "progress", 10, "message", "正在转写");
            List<Map<String, Object>> segments = transcribe(wav);
            if (segments.isEmpty()) {
                set(job, "status", "error", "message", "没有识别到语音，请确认录屏里有人说话");
                return;
            }
            StringBuilder full = new StringBuilder();
            for (Map<String, Object> seg : segments) {
                double start = ((Number) seg.get("start")).doubleValue();
                int mm = (int) (start / 60);
                int ss = (int) (start % 60);
                if (full.length() > 0) {
                    full.append('\n');
                }
                full.append(String.format(Locale.ROOT, "[%02d:%02d] %s", mm, ss, seg.get("text")));
            }
            job.put("segments", segments);
            job.put("full_text", full.toString());
            set(job, "status", "transcribed", "progress", 100, "message", "转写完成");
        } catch (Exception e) {
            set(job, "status", "error", "message", "转写失败: " + e.getMessage());
        } finally {
            deleteQuiet(src);
            deleteQuiet(wav);
            File parent = src.getParentFile();
            if (parent != null) {
                deleteQuiet(parent);
            }
        }
    }

    /**
     * Prefer whisper.cpp CLI, then HTTP ASR, then optional Python faster-whisper sidecar.
     */
    private List<Map<String, Object>> transcribe(File wav) throws Exception {
        String whisper = properties.getWhisperCli();
        if (whisper != null && !whisper.trim().isEmpty()) {
            File cli = new File(whisper.trim());
            if (!cli.isFile() && !looksOnPath(whisper.trim())) {
                throw new IllegalStateException("WHISPER_CLI 不可用：" + whisper.trim());
            }
            return runWhisperCli(whisper.trim(), wav);
        }
        String asrUrl = properties.getAsrHttpUrl();
        if (asrUrl != null && !asrUrl.trim().isEmpty()) {
            return runHttpAsr(asrUrl.trim(), wav);
        }
        File script = resolveFasterWhisperScript();
        String python = resolvePython();
        if (script != null && python != null) {
            return runFasterWhisperPython(python, script, wav);
        }
        throw new IllegalStateException(
                "未配置转写后端。优先设置 WHISPER_CLI（whisper.cpp），或 ASR_HTTP_URL（HTTP/云 ASR），"
                        + "或安装 Python+faster-whisper 并保留 scripts/faster_whisper_transcribe.py。");
    }

    private static boolean looksOnPath(String cmd) {
        try {
            ProcessRunner.Result r = ProcessRunner.run(Arrays.asList(cmd, "-h"), 5);
            return r.exitCode == 0 || r.exitCode == 1;
        } catch (Exception e) {
            return false;
        }
    }

    private List<Map<String, Object>> runHttpAsr(String url, File wav) throws Exception {
        RequestBody fileBody = RequestBody.create(wav, MediaType.parse("audio/wav"));
        MultipartBody.Builder mb = new MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("file", wav.getName(), fileBody)
                .addFormDataPart("language", "zh");
        Request.Builder rb = new Request.Builder().url(url).post(mb.build());
        String token = properties.getAsrHttpToken();
        if (token != null && !token.isEmpty()) {
            rb.header("Authorization", "Bearer " + token);
        }
        try (Response response = httpClient.newCall(rb.build()).execute()) {
            if (!response.isSuccessful() || response.body() == null) {
                throw new IllegalStateException("ASR_HTTP 失败: HTTP " + response.code());
            }
            String body = response.body().string();
            return parseFasterWhisperJsonContent(body);
        }
    }

    private List<Map<String, Object>> runWhisperCli(String cli, File wav) throws Exception {
        File outBase = new File(wav.getParentFile(), "transcript");
        List<String> cmd = new ArrayList<String>();
        cmd.add(cli);
        cmd.add("-f");
        cmd.add(wav.getAbsolutePath());
        cmd.add("-oj");
        cmd.add("-of");
        cmd.add(outBase.getAbsolutePath());
        ProcessRunner.Result result = ProcessRunner.run(cmd, 3600);
        if (result.exitCode != 0) {
            throw new IllegalStateException(result.stderr.isEmpty() ? result.stdout : result.stderr);
        }
        File json = new File(outBase.getAbsolutePath() + ".json");
        if (!json.isFile()) {
            throw new IllegalStateException("whisper 未生成 JSON 输出");
        }
        List<Map<String, Object>> segments = parseWhisperCppJson(json);
        //noinspection ResultOfMethodCallIgnored
        json.delete();
        return segments;
    }

    private List<Map<String, Object>> runFasterWhisperPython(String python, File script, File wav) throws Exception {
        File outJson = new File(wav.getParentFile(), "fw_segments.json");
        List<String> cmd = new ArrayList<String>();
        cmd.add(python);
        cmd.add(script.getAbsolutePath());
        cmd.add("--wav");
        cmd.add(wav.getAbsolutePath());
        cmd.add("--out");
        cmd.add(outJson.getAbsolutePath());
        ProcessRunner.Result result = ProcessRunner.run(cmd, 3600);
        if (result.exitCode != 0) {
            throw new IllegalStateException(result.stderr.isEmpty() ? result.stdout : result.stderr);
        }
        if (!outJson.isFile()) {
            throw new IllegalStateException("faster-whisper 未生成 JSON 输出");
        }
        String content = new String(java.nio.file.Files.readAllBytes(outJson.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        //noinspection ResultOfMethodCallIgnored
        outJson.delete();
        return parseFasterWhisperJsonContent(content);
    }

    private File resolveFasterWhisperScript() {
        String[] candidates = new String[]{
                "scripts/faster_whisper_transcribe.py",
                "./scripts/faster_whisper_transcribe.py",
                new File(System.getProperty("user.dir"), "scripts/faster_whisper_transcribe.py").getAbsolutePath()
        };
        for (String c : candidates) {
            File f = new File(c);
            if (f.isFile()) {
                return f;
            }
        }
        return null;
    }

    private String resolvePython() {
        String configured = properties.getWhisperPython();
        if (configured != null && !configured.trim().isEmpty()) {
            return configured.trim();
        }
        for (String cand : new String[]{"python", "python3", "py"}) {
            try {
                ProcessRunner.Result r = ProcessRunner.run(Arrays.asList(cand, "--version"), 10);
                if (r.exitCode == 0) {
                    return cand;
                }
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private List<Map<String, Object>> parseWhisperCppJson(File json) throws Exception {
        String content = new String(java.nio.file.Files.readAllBytes(json.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        List<Map<String, Object>> segments = new ArrayList<Map<String, Object>>();
        com.fasterxml.jackson.databind.ObjectMapper om = new com.fasterxml.jackson.databind.ObjectMapper();
        com.fasterxml.jackson.databind.JsonNode root = om.readTree(content);
        com.fasterxml.jackson.databind.JsonNode transcription = root.get("transcription");
        if (transcription != null && transcription.isArray()) {
            for (com.fasterxml.jackson.databind.JsonNode n : transcription) {
                String text = n.path("text").asText("").trim();
                if (text.isEmpty()) {
                    continue;
                }
                Map<String, Object> seg = new LinkedHashMap<String, Object>();
                double start = n.path("offsets").path("from").asDouble(0) / 1000.0;
                double end = n.path("offsets").path("to").asDouble(0) / 1000.0;
                seg.put("start", Math.round(start * 100.0) / 100.0);
                seg.put("end", Math.round(end * 100.0) / 100.0);
                seg.put("text", text);
                segments.add(seg);
            }
        } else {
            String text = root.path("text").asText("").trim();
            if (!text.isEmpty()) {
                Map<String, Object> seg = new LinkedHashMap<String, Object>();
                seg.put("start", 0.0);
                seg.put("end", 0.0);
                seg.put("text", text);
                segments.add(seg);
            }
        }
        return segments;
    }

    private List<Map<String, Object>> parseFasterWhisperJsonContent(String content) throws Exception {
        JsonNode root = objectMapper.readTree(content);
        List<Map<String, Object>> segments = new ArrayList<Map<String, Object>>();
        JsonNode arr = root.isArray() ? root : root.get("segments");
        if (arr != null && arr.isArray()) {
            for (JsonNode n : arr) {
                String text = n.path("text").asText("").trim();
                if (text.isEmpty()) {
                    continue;
                }
                Map<String, Object> seg = new LinkedHashMap<String, Object>();
                seg.put("start", Math.round(n.path("start").asDouble(0) * 100.0) / 100.0);
                seg.put("end", Math.round(n.path("end").asDouble(0) * 100.0) / 100.0);
                seg.put("text", text);
                segments.add(seg);
            }
        } else {
            String text = root.path("text").asText("").trim();
            if (!text.isEmpty()) {
                Map<String, Object> seg = new LinkedHashMap<String, Object>();
                seg.put("start", 0.0);
                seg.put("end", 0.0);
                seg.put("text", text);
                segments.add(seg);
            }
        }
        return segments;
    }

    private double mediaDuration(File src) {
        try {
            List<String> cmd = Arrays.asList(
                    tools.requireFfprobe(),
                    "-v", "error",
                    "-show_entries", "format=duration",
                    "-of", "csv=p=0",
                    src.getAbsolutePath());
            ProcessRunner.Result r = ProcessRunner.run(cmd, 60);
            if (r.exitCode == 0) {
                return Math.max(0, Double.parseDouble(r.stdout.trim()));
            }
        } catch (Exception ignored) {
        }
        return 0;
    }

    private void extractWav(File src, File wav) throws Exception {
        List<String> cmd = Arrays.asList(
                tools.requireFfmpeg(),
                "-y",
                "-i", src.getAbsolutePath(),
                "-vn",
                "-ac", "1",
                "-ar", "16000",
                wav.getAbsolutePath());
        ProcessRunner.Result r = ProcessRunner.run(cmd, 1800);
        if (r.exitCode != 0 || !wav.isFile()) {
            String detail = r.stderr;
            if (detail != null && detail.length() > 400) {
                detail = detail.substring(detail.length() - 400);
            }
            throw new IllegalStateException(detail == null || detail.isEmpty() ? "无法从录屏中提取音频" : detail);
        }
    }

    private void pruneJobs() {
        if (jobs.size() <= 20) {
            return;
        }
        List<Map<String, Object>> finished = new ArrayList<Map<String, Object>>();
        for (Map<String, Object> j : jobs.values()) {
            String status = String.valueOf(j.get("status"));
            if ("transcribed".equals(status) || "error".equals(status)) {
                finished.add(j);
            }
        }
        for (int i = 0; i < finished.size() - 10; i++) {
            jobs.remove(String.valueOf(finished.get(i).get("id")));
        }
    }

    private static void set(Map<String, Object> job, Object... kv) {
        for (int i = 0; i < kv.length; i += 2) {
            job.put(String.valueOf(kv[i]), kv[i + 1]);
        }
    }

    private static Long asLong(Object v) {
        if (v instanceof Number) {
            return ((Number) v).longValue();
        }
        return null;
    }

    private static void deleteQuiet(File f) {
        if (f == null) {
            return;
        }
        if (f.isDirectory()) {
            File[] kids = f.listFiles();
            if (kids != null) {
                for (File k : kids) {
                    deleteQuiet(k);
                }
            }
        }
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }

    public static String meetingPrompt(String text) {
        return "请把下面的会议转写整理成会议纪要，使用中文。\n\n"
                + "要求输出格式：\n"
                + "## 会议主题\n（用 1 到 2 句话说明这场会在讨论什么）\n\n"
                + "## 讨论要点\n（按议题列出讨论内容，保留关键事实和数字）\n\n"
                + "## 结论\n（已经说定的事项）\n\n"
                + "## 待办\n（谁需要做什么；转写里没有负责人就写「未指定」）\n\n"
                + "## 未决问题\n（提到了但没定下来的事；没有就写「无」）\n\n"
                + "---\n会议转写：\n" + text;
    }

    public static List<String> chunks(String text, int size) {
        List<String> parts = new ArrayList<String>();
        List<String> buf = new ArrayList<String>();
        int count = 0;
        for (String line : text.split("\n")) {
            if (count + line.length() > size && !buf.isEmpty()) {
                parts.add(join(buf, "\n"));
                buf = new ArrayList<String>();
                buf.add(line);
                count = line.length();
            } else {
                buf.add(line);
                count += line.length() + 1;
            }
        }
        if (!buf.isEmpty()) {
            parts.add(join(buf, "\n"));
        }
        return parts;
    }

    private static String join(List<String> parts, String sep) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) {
                sb.append(sep);
            }
            sb.append(parts.get(i));
        }
        return sb.toString();
    }
}
