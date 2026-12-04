package com.saveany.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.saveany.config.SaveAnyProperties;
import com.saveany.dto.ApiRequests;
import com.saveany.model.User;
import com.saveany.security.AuthRequired;
import com.saveany.security.UserContext;
import com.saveany.service.OpenAiCompatibleChatService;
import com.saveany.service.MeetingService;
import com.saveany.util.JsonMaps;
import com.saveany.util.SseHelper;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import javax.validation.Valid;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@RestController
@AuthRequired
@RequestMapping("/api/meeting")
public class MeetingController {

    private final MeetingService meetingService;
    private final OpenAiCompatibleChatService chatService;
    private final SummarizeController summarizeController;
    private final SaveAnyProperties properties;
    private final ObjectMapper objectMapper;
    private final ExecutorService executor = Executors.newCachedThreadPool();

    public MeetingController(MeetingService meetingService,
                             OpenAiCompatibleChatService chatService,
                             SummarizeController summarizeController,
                             SaveAnyProperties properties,
                             ObjectMapper objectMapper) {
        this.meetingService = meetingService;
        this.chatService = chatService;
        this.summarizeController = summarizeController;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @PostMapping("/upload")
    public Map<String, Object> upload(@RequestPart("file") MultipartFile file) throws Exception {
        return meetingService.upload(file, UserContext.get().getId());
    }

    @GetMapping("/jobs/{jobId}")
    public Map<String, Object> job(@PathVariable("jobId") String jobId) {
        return meetingService.getJob(jobId, UserContext.get().getId());
    }

    @PostMapping(value = "/summarize", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter summarize(@Valid @RequestBody ApiRequests.MeetingSummarizeRequest req) {
        SseEmitter emitter = new SseEmitter(0L);
        User user = UserContext.get();
        executor.submit(() -> {
            try {
                Map<String, Object> job = meetingService.owned(req.getJob_id(), user.getId());
                if (!"transcribed".equals(job.get("status"))
                        || String.valueOf(job.get("full_text")).trim().isEmpty()) {
                    SseHelper.sendJson(emitter, objectMapper, "error",
                            JsonMaps.of("message", "转写还没完成，不能生成纪要"));
                    emitter.complete();
                    return;
                }

                SummarizeController.Permission p = summarizeController.checkPermission(user);
                if (!p.allowed) {
                    SseHelper.sendJson(emitter, objectMapper, "error", JsonMaps.of(
                            "message", p.message,
                            "need_login", false,
                            "need_vip", true));
                    emitter.complete();
                    return;
                }

                Map<String, Object> subtitle = JsonMaps.of(
                        "has_subtitle", true,
                        "language", "zh",
                        "subtitle_type", "auto",
                        "segments", job.get("segments"),
                        "full_text", job.get("full_text"));
                SseHelper.sendJson(emitter, objectMapper, "subtitle", subtitle);

                String fullText = String.valueOf(job.get("full_text"));
                List<String> pieces = MeetingService.chunks(fullText, 8000);
                String source;
                if (pieces.size() == 1) {
                    source = pieces.get(0);
                } else {
                    List<String> notes = new ArrayList<String>();
                    for (int i = 0; i < pieces.size(); i++) {
                        SseHelper.sendJson(emitter, objectMapper, "status",
                                JsonMaps.of("message", "正在整理第 " + (i + 1) + "/" + pieces.size() + " 段转写"));
                        notes.add(chatService.complete(
                                "下面是会议转写的一段。请用中文提炼讨论内容、结论和待办，保持简短，不要开场白。\n\n"
                                        + pieces.get(i),
                                1200));
                    }
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < notes.size(); i++) {
                        if (i > 0) {
                            sb.append("\n\n");
                        }
                        sb.append(notes.get(i));
                    }
                    source = sb.toString();
                }

                String truncated = source.length() > 30000 ? source.substring(0, 30000) : source;
                String prompt = MeetingService.meetingPrompt(truncated);
                String system = "你是会议纪要助手，只根据转写整理，不编造转写里没有的决定。";
                chatService.streamPrompt(prompt, system, token -> {
                    try {
                        SseHelper.sendJson(emitter, objectMapper, "summary", token);
                    } catch (Exception e) {
                        throw new RuntimeException(e);
                    }
                });

                String mindmapPrompt = "请把下面的会议内容整理成思维导图，使用中文 Markdown 标题层级（#、##、###）。"
                        + "最外层是会议主题，第二层是议题，第三层是结论或待办。只输出 Markdown。\n\n" + truncated;
                String mindmap = chatService.complete(mindmapPrompt, 4096);
                SseHelper.sendJson(emitter, objectMapper, "mindmap", JsonMaps.of("markdown", mindmap));
                SseHelper.sendJson(emitter, objectMapper, "quota", JsonMaps.of(
                        "remaining", p.remaining,
                        "limit", properties.getFreeDailySummaryLimit()));
                emitter.send(SseEmitter.event().name("done").data("[DONE]"));
                emitter.complete();
            } catch (Exception e) {
                SseHelper.sendError(emitter, objectMapper, "生成纪要失败: " + e.getMessage());
                emitter.complete();
            }
        });
        return emitter;
    }
}
