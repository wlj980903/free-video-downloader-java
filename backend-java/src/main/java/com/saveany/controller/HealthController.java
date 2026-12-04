package com.saveany.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Minimal liveness endpoint — no auth, no DB, fixed Content-Length body.
 */
@RestController
public class HealthController {

    private static final byte[] BODY =
            "{\"status\":\"ok\",\"message\":\"万能视频下载器服务运行中\"}"
                    .getBytes(StandardCharsets.UTF_8);

    @GetMapping("/api/health")
    public void health(HttpServletResponse response) throws IOException {
        response.resetBuffer();
        response.setStatus(HttpServletResponse.SC_OK);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType("application/json;charset=UTF-8");
        response.setContentLength(BODY.length);
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("Connection", "close");
        response.getOutputStream().write(BODY);
        response.getOutputStream().flush();
    }
}
