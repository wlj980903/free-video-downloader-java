package com.saveany.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.saveany.config.SaveAnyProperties;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * OpenAI-compatible Chat Completions client.
 * Default provider is DeepSeek ({@code AI_BASE_URL}/{@code DEEPSEEK_BASE_URL}).
 * Works with any OpenAI-style {@code /chat/completions} endpoint.
 */
@Service
public class OpenAiCompatibleChatService {

    private static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");

    private final SaveAnyProperties properties;
    private final ObjectMapper objectMapper;
    private final OkHttpClient client;

    public OpenAiCompatibleChatService(SaveAnyProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.client = new OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(300, TimeUnit.SECONDS)
                .writeTimeout(60, TimeUnit.SECONDS)
                .build();
    }

    public void ensureConfigured() {
        if (properties.getAiApiKey().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "未配置 AI_API_KEY（或兼容的 DEEPSEEK_API_KEY）");
        }
    }

    public void summarizeStream(String subtitleText, String language, Consumer<String> onToken) throws Exception {
        streamChat(
                "你是一个专业的视频内容分析助手，擅长提取关键信息并生成结构化的总结。",
                buildSummaryPrompt(subtitleText, language),
                4096,
                0.7,
                onToken);
    }

    public String generateMindmap(String subtitleText, String language) throws Exception {
        return complete(
                "你是一个专业的思维导图生成助手，擅长将内容组织为清晰的层级结构。",
                buildMindmapPrompt(subtitleText, language),
                4096,
                0.5);
    }

    public void chatStream(String subtitleText, String question, Consumer<String> onToken) throws Exception {
        streamChat(
                "你是一个视频内容问答助手。根据提供的视频字幕内容来回答用户的问题。如果问题超出视频内容范围，请诚实告知。",
                buildChatPrompt(subtitleText, question),
                2048,
                0.7,
                onToken);
    }

    public String complete(String prompt, int maxTokens) throws Exception {
        return complete(null, prompt, maxTokens, 0.3);
    }

    public void streamPrompt(String prompt, String system, Consumer<String> onToken) throws Exception {
        streamChat(system, prompt, 4096, 0.4, onToken);
    }

    public String complete(String system, String prompt, int maxTokens, double temperature) throws Exception {
        ensureConfigured();
        ObjectNode body = baseBody(false, maxTokens, temperature);
        ArrayNode messages = body.putArray("messages");
        if (system != null && !system.isEmpty()) {
            ObjectNode sys = messages.addObject();
            sys.put("role", "system");
            sys.put("content", system);
        }
        ObjectNode user = messages.addObject();
        user.put("role", "user");
        user.put("content", prompt);

        Request request = new Request.Builder()
                .url(completionsUrl())
                .header("Authorization", "Bearer " + properties.getAiApiKey())
                .post(RequestBody.create(body.toString(), JSON))
                .build();

        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful() || response.body() == null) {
                throw new IllegalStateException(providerLabel() + " 请求失败: HTTP " + response.code()
                        + readErrorBody(response));
            }
            JsonNode root = objectMapper.readTree(response.body().string());
            return root.path("choices").path(0).path("message").path("content").asText("");
        }
    }

    private void streamChat(String system, String prompt, int maxTokens, double temperature,
                            Consumer<String> onToken) throws Exception {
        ensureConfigured();
        ObjectNode body = baseBody(true, maxTokens, temperature);
        ArrayNode messages = body.putArray("messages");
        ObjectNode sys = messages.addObject();
        sys.put("role", "system");
        sys.put("content", system);
        ObjectNode user = messages.addObject();
        user.put("role", "user");
        user.put("content", prompt);

        Request request = new Request.Builder()
                .url(completionsUrl())
                .header("Authorization", "Bearer " + properties.getAiApiKey())
                .header("Accept", "text/event-stream")
                .post(RequestBody.create(body.toString(), JSON))
                .build();

        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful() || response.body() == null) {
                throw new IllegalStateException(providerLabel() + " 流式请求失败: HTTP " + response.code()
                        + readErrorBody(response));
            }
            ResponseBody respBody = response.body();
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(respBody.byteStream(), StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isEmpty() || !line.startsWith("data:")) {
                    continue;
                }
                String data = line.substring(5).trim();
                if ("[DONE]".equals(data)) {
                    break;
                }
                JsonNode chunk = objectMapper.readTree(data);
                String content = chunk.path("choices").path(0).path("delta").path("content").asText(null);
                if (content != null && !content.isEmpty()) {
                    onToken.accept(content);
                }
            }
        }
    }

    private ObjectNode baseBody(boolean stream, int maxTokens, double temperature) {
        ObjectNode body = objectMapper.createObjectNode();
        body.put("model", properties.getAiModel());
        body.put("stream", stream);
        body.put("temperature", temperature);
        body.put("max_tokens", maxTokens);
        return body;
    }

    private String completionsUrl() {
        return trimSlash(properties.getAiBaseUrl()) + "/chat/completions";
    }

    private String providerLabel() {
        String base = properties.getAiBaseUrl().toLowerCase();
        if (base.contains("deepseek")) {
            return "DeepSeek";
        }
        if (base.contains("openai")) {
            return "OpenAI";
        }
        return "AI";
    }

    private static String readErrorBody(Response response) {
        try {
            if (response.body() == null) {
                return "";
            }
            String t = response.body().string();
            if (t == null || t.isEmpty()) {
                return "";
            }
            if (t.length() > 200) {
                t = t.substring(0, 200);
            }
            return " — " + t;
        } catch (Exception e) {
            return "";
        }
    }

    private static String buildSummaryPrompt(String subtitleText, String language) {
        String truncated = truncate(subtitleText, 15000);
        String langHint = language != null && language.startsWith("zh") ? "中文" : "与原文相同的语言";
        return "请对以下视频字幕内容进行深度总结分析，使用" + langHint + "输出。\n\n"
                + "要求输出格式：\n"
                + "## 视频概述\n（用2-3句话概括视频的主题和核心内容）\n\n"
                + "## 内容大纲\n（按视频内容的逻辑顺序，列出主要章节/段落，每个章节包含要点）\n\n"
                + "## 核心知识要点\n（提取视频中最重要的知识点、观点或结论，用编号列表形式）\n\n"
                + "## 总结\n（用1-2句话给出整体评价或一句话总结）\n\n"
                + "---\n视频字幕内容：\n" + truncated;
    }

    private static String buildMindmapPrompt(String subtitleText, String language) {
        String truncated = truncate(subtitleText, 15000);
        String langHint = language != null && language.startsWith("zh") ? "中文" : "与原文相同的语言";
        return "请将以下视频字幕内容整理为思维导图结构，使用" + langHint + "输出。\n\n"
                + "要求：\n"
                + "1. 使用 Markdown 标题层级格式（# 一级标题，## 二级标题，### 三级标题）\n"
                + "2. 最外层是视频主题\n"
                + "3. 第二层是主要章节/模块\n"
                + "4. 第三层是各章节的要点\n"
                + "5. 可以有第四层做更细的展开\n"
                + "6. 每个节点的文字要简洁精炼\n"
                + "7. 只输出 Markdown 内容，不要其他说明文字\n\n"
                + "---\n视频字幕内容：\n" + truncated;
    }

    private static String buildChatPrompt(String subtitleText, String question) {
        return "以下是一个视频的字幕内容，请根据这些内容回答用户的问题。\n\n"
                + "视频字幕内容：\n" + truncate(subtitleText, 28000) + "\n\n"
                + "---\n用户问题：" + question + "\n\n"
                + "请基于视频内容给出准确、详细的回答。如果视频内容中没有相关信息，请诚实说明。";
    }

    private static String truncate(String text, int max) {
        if (text == null) {
            return "";
        }
        return text.length() <= max ? text : text.substring(0, max);
    }

    private static String trimSlash(String url) {
        if (url.endsWith("/")) {
            return url.substring(0, url.length() - 1);
        }
        return url;
    }
}
