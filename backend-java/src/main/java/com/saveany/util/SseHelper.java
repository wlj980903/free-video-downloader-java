package com.saveany.util;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;

public final class SseHelper {

    private SseHelper() {
    }

    public static void sendJson(SseEmitter emitter, ObjectMapper mapper, String event, Object data) throws IOException {
        String payload = data instanceof String ? (String) data : mapper.writeValueAsString(data);
        emitter.send(SseEmitter.event().name(event).data(payload));
    }

    public static void sendError(SseEmitter emitter, ObjectMapper mapper, String message) {
        try {
            sendJson(emitter, mapper, "error", JsonMaps.of("message", message));
        } catch (Exception ignored) {
        }
    }
}
