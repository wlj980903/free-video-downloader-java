package com.saveany.security;

import com.saveany.model.User;
import com.saveany.repository.UserRepository;
import io.jsonwebtoken.Claims;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

@Component
public class JwtAuthInterceptor implements HandlerInterceptor {

    private final JwtService jwtService;
    private final UserRepository userRepository;

    public JwtAuthInterceptor(JwtService jwtService, UserRepository userRepository) {
        this.jwtService = jwtService;
        this.userRepository = userRepository;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        String path = request.getRequestURI();
        if (path != null && (path.equals("/api/health") || path.endsWith("/api/health")
                || path.startsWith("/actuator"))) {
            return true;
        }

        UserContext.clear();
        String header = request.getHeader("Authorization");
        User user = null;
        if (header != null && header.startsWith("Bearer ")) {
            String token = header.substring(7).trim();
            if (!token.isEmpty()) {
                try {
                    Claims claims = jwtService.parse(token);
                    long userId = Long.parseLong(claims.getSubject());
                    user = userRepository.findById(userId);
                } catch (ResponseStatusException ex) {
                    if (requiresAuth(handler)) {
                        throw ex;
                    }
                } catch (Exception ignored) {
                    if (requiresAuth(handler)) {
                        throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "无效的 Token");
                    }
                }
            }
        }

        if (requiresAuth(handler) && user == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "请先登录");
        }
        if (user != null) {
            UserContext.set(user);
        }
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        UserContext.clear();
    }

    private boolean requiresAuth(Object handler) {
        if (!(handler instanceof HandlerMethod)) {
            return false;
        }
        HandlerMethod hm = (HandlerMethod) handler;
        return hm.getMethodAnnotation(AuthRequired.class) != null
                || hm.getBeanType().getAnnotation(AuthRequired.class) != null;
    }
}
