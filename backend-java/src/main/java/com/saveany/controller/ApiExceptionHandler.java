package com.saveany.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Object> handleStatus(ResponseStatusException ex) {
        Object body;
        if (ex.getReason() != null && ex.getReason().startsWith("{")) {
            body = ex.getReason();
        } else {
            // FastAPI-style envelopes for video/auth errors expected by frontend
            if (ex.getStatus() == HttpStatus.BAD_REQUEST
                    || ex.getStatus() == HttpStatus.UNAUTHORIZED
                    || ex.getStatus() == HttpStatus.NOT_FOUND) {
                Map<String, Object> detail = new LinkedHashMap<String, Object>();
                detail.put("success", false);
                detail.put("error", friendly(ex.getReason()));
                Map<String, Object> wrap = new LinkedHashMap<String, Object>();
                wrap.put("detail", detail);
                return ResponseEntity.status(ex.getStatus()).body(wrap);
            }
            body = ex.getReason() == null ? ex.getStatus().getReasonPhrase() : friendly(ex.getReason());
        }
        Map<String, Object> wrap = new LinkedHashMap<String, Object>();
        wrap.put("detail", body);
        return ResponseEntity.status(ex.getStatus()).body(wrap);
    }

    @ExceptionHandler({IllegalArgumentException.class, IllegalStateException.class})
    public ResponseEntity<Object> handleClientish(RuntimeException ex) {
        Map<String, Object> detail = new LinkedHashMap<String, Object>();
        detail.put("success", false);
        detail.put("error", friendly(ex.getMessage()));
        Map<String, Object> wrap = new LinkedHashMap<String, Object>();
        wrap.put("detail", detail);
        return ResponseEntity.badRequest().body(wrap);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Object> handleValidation(MethodArgumentNotValidException ex) {
        Map<String, Object> detail = new LinkedHashMap<String, Object>();
        detail.put("success", false);
        detail.put("error", "请求参数无效，请检查 URL / 必填字段");
        Map<String, Object> wrap = new LinkedHashMap<String, Object>();
        wrap.put("detail", detail);
        return ResponseEntity.badRequest().body(wrap);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> handleOther(Exception ex) {
        log.warn("Unhandled API error: {}", ex.toString());
        Map<String, Object> detail = new LinkedHashMap<String, Object>();
        detail.put("success", false);
        detail.put("error", friendly(ex.getMessage()));
        Map<String, Object> wrap = new LinkedHashMap<String, Object>();
        wrap.put("detail", detail);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(wrap);
    }

    private static String friendly(String msg) {
        if (msg == null || msg.trim().isEmpty()) {
            return "请求失败，请稍后重试";
        }
        String m = msg.trim();
        // Strip nested "detail=..." noise from ResponseStatusException toString leaks
        if (m.startsWith("400 BAD_REQUEST") || m.startsWith("401 UNAUTHORIZED")) {
            int idx = m.indexOf('"');
            if (idx >= 0 && m.lastIndexOf('"') > idx) {
                return m.substring(idx + 1, m.lastIndexOf('"'));
            }
        }
        if (m.length() > 500) {
            return m.substring(0, 500) + "…";
        }
        return m;
    }
}
