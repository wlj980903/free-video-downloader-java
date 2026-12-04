package com.saveany.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.saveany.config.SaveAnyProperties;
import com.saveany.dto.ApiRequests;
import com.saveany.model.User;
import com.saveany.repository.UserRepository;
import com.saveany.security.UserContext;
import com.saveany.service.OpenAiCompatibleChatService;
import com.saveany.service.SubtitleExtractorService;
import com.saveany.util.JsonMaps;
import com.saveany.util.SseHelper;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import javax.validation.Valid;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@RestController
@RequestMapping("/api")
public class SummarizeController {

    private final SubtitleExtractorService subtitleExtractorService;
    private final OpenAiCompatibleChatService chatService;
    private final UserRepository userRepository;
    private final SaveAnyProperties properties;
    private final ObjectMapper objectMapper;
    private final ExecutorService executor = Executors.newCachedThreadPool();

    public SummarizeController(SubtitleExtractorService subtitleExtractorService,
                               OpenAiCompatibleChatService chatService,
                               UserRepository userRepository,
                               SaveAnyProperties properties,
                               ObjectMapper objectMapper) {
        this.subtitleExtractorService = subtitleExtractorService;
        this.chatService = chatService;
        this.userRepository = userRepository;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @PostMapping(value = "/summarize", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter summarize(@Valid @RequestBody ApiRequests.SummarizeRequest req) {
        SseEmitter emitter = new SseEmitter(0L);
        User user = UserContext.get();
        executor.submit(() -> {
            try {
                Permission p = checkPermission(user);
                if (!p.allowed) {
                    SseHelper.sendJson(emitter, objectMapper, "error", JsonMaps.of(
                            "message", p.message,
                            "need_login", user == null,
                            "need_vip", user != null));
                    emitter.complete();
                    return;
                }

                Map<String, Object> subtitle = subtitleExtractorService.extract(req.getUrl());
                SseHelper.sendJson(emitter, objectMapper, "subtitle", subtitle);
                if (!Boolean.TRUE.equals(subtitle.get("has_subtitle"))) {
                    SseHelper.sendJson(emitter, objectMapper, "error",
                            JsonMaps.of("message", "该视频没有可用的字幕，无法生成总结"));
                    emitter.complete();
                    return;
                }

                String fullText = String.valueOf(subtitle.get("full_text"));
                chatService.summarizeStream(fullText, req.getLanguage(), token -> {
                    try {
                        // Python yields raw token strings as JSON-encoded string payload
                        SseHelper.sendJson(emitter, objectMapper, "summary", token);
                    } catch (Exception e) {
                        throw new RuntimeException(e);
                    }
                });

                String mindmap = chatService.generateMindmap(fullText, req.getLanguage());
                SseHelper.sendJson(emitter, objectMapper, "mindmap", JsonMaps.of("markdown", mindmap));
                SseHelper.sendJson(emitter, objectMapper, "quota", JsonMaps.of(
                        "remaining", p.remaining,
                        "limit", properties.getFreeDailySummaryLimit()));
                emitter.send(SseEmitter.event().name("done").data("[DONE]"));
                emitter.complete();
            } catch (Exception e) {
                SseHelper.sendError(emitter, objectMapper, "总结失败: " + e.getMessage());
                emitter.complete();
            }
        });
        return emitter;
    }

    @PostMapping(value = "/chat", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter chat(@Valid @RequestBody ApiRequests.ChatRequest req) {
        SseEmitter emitter = new SseEmitter(0L);
        executor.submit(() -> {
            try {
                String subtitleText = req.getSubtitle_text() == null ? "" : req.getSubtitle_text().trim();
                if (subtitleText.isEmpty()) {
                    Map<String, Object> subtitle = subtitleExtractorService.extract(req.getUrl());
                    if (!Boolean.TRUE.equals(subtitle.get("has_subtitle"))) {
                        SseHelper.sendJson(emitter, objectMapper, "error",
                                JsonMaps.of("message", "该视频没有可用的字幕，无法回答问题"));
                        emitter.complete();
                        return;
                    }
                    subtitleText = String.valueOf(subtitle.get("full_text"));
                }
                chatService.chatStream(subtitleText, req.getQuestion(), token -> {
                    try {
                        SseHelper.sendJson(emitter, objectMapper, "answer", token);
                    } catch (Exception e) {
                        throw new RuntimeException(e);
                    }
                });
                emitter.send(SseEmitter.event().name("done").data("[DONE]"));
                emitter.complete();
            } catch (Exception e) {
                SseHelper.sendError(emitter, objectMapper, "回答失败: " + e.getMessage());
                emitter.complete();
            }
        });
        return emitter;
    }

    Permission checkPermission(User user) {
        if (user == null) {
            return Permission.deny("请先登录后使用 AI 总结功能");
        }
        Map.Entry<Boolean, Integer> result = userRepository.checkAndIncrementSummary(user.getId());
        if (!Boolean.TRUE.equals(result.getKey())) {
            return Permission.deny("今日免费 AI 总结次数已用完（每日 "
                    + properties.getFreeDailySummaryLimit() + " 次），开通 VIP 可无限使用");
        }
        return Permission.allow(result.getValue());
    }

    static class Permission {
        final boolean allowed;
        final int remaining;
        final String message;

        private Permission(boolean allowed, int remaining, String message) {
            this.allowed = allowed;
            this.remaining = remaining;
            this.message = message;
        }

        static Permission allow(int remaining) {
            return new Permission(true, remaining, null);
        }

        static Permission deny(String message) {
            return new Permission(false, 0, message);
        }
    }
}
