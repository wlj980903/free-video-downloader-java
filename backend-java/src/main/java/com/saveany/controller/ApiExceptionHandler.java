package com.saveany.controller;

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

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Object> handleStatus(ResponseStatusException ex) {
        Object body;
        if (ex.getReason() != null && ex.getReason().startsWith("{")) {
            body = ex.getReason();
        } else {
            Map<String, Object> detail = new LinkedHashMap<String, Object>();
            // Match FastAPI-ish error envelopes used by frontend for parse/download
            if (ex.getStatus() == HttpStatus.BAD_REQUEST) {
                detail.put("success", false);
                detail.put("error", ex.getReason());
                Map<String, Object> wrap = new LinkedHashMap<String, Object>();
                wrap.put("detail", detail);
                return ResponseEntity.status(ex.getStatus()).body(wrap);
            }
            body = ex.getReason() == null ? ex.getStatus().getReasonPhrase() : ex.getReason();
        }
        Map<String, Object> wrap = new LinkedHashMap<String, Object>();
        wrap.put("detail", body);
        return ResponseEntity.status(ex.getStatus()).body(wrap);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Object> handleValidation(MethodArgumentNotValidException ex) {
        Map<String, Object> wrap = new LinkedHashMap<String, Object>();
        wrap.put("detail", "请求参数无效");
        return ResponseEntity.badRequest().body(wrap);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> handleOther(Exception ex) {
        Map<String, Object> detail = new LinkedHashMap<String, Object>();
        detail.put("success", false);
        detail.put("error", ex.getMessage());
        Map<String, Object> wrap = new LinkedHashMap<String, Object>();
        wrap.put("detail", detail);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(wrap);
    }
}
