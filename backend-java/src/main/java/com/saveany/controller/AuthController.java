package com.saveany.controller;

import com.saveany.dto.ApiRequests;
import com.saveany.security.AuthRequired;
import com.saveany.security.UserContext;
import com.saveany.service.AuthService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public Map<String, Object> register(@Valid @RequestBody ApiRequests.AuthRequest req) {
        return authService.register(req.getEmail(), req.getPassword());
    }

    @PostMapping("/login")
    public Map<String, Object> login(@Valid @RequestBody ApiRequests.AuthRequest req) {
        return authService.login(req.getEmail(), req.getPassword());
    }

    @AuthRequired
    @GetMapping("/me")
    public Map<String, Object> me() {
        return authService.me(UserContext.get());
    }
}
