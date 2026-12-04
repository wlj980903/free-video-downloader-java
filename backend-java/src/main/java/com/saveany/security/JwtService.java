package com.saveany.security;

import com.saveany.config.SaveAnyProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.util.Date;

@Service
public class JwtService {

    private final SaveAnyProperties properties;

    public JwtService(SaveAnyProperties properties) {
        this.properties = properties;
    }

    public String createToken(long userId, String email) {
        long now = System.currentTimeMillis();
        long exp = now + properties.getJwtExpireHours() * 3600L * 1000L;
        return Jwts.builder()
                .setSubject(String.valueOf(userId))
                .claim("email", email)
                .setIssuedAt(new Date(now))
                .setExpiration(new Date(exp))
                .signWith(SignatureAlgorithm.HS256, signingKey())
                .compact();
    }

    public Claims parse(String token) {
        try {
            return Jwts.parser()
                    .setSigningKey(signingKey())
                    .parseClaimsJws(token)
                    .getBody();
        } catch (ExpiredJwtException e) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Token 已过期，请重新登录");
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "无效的 Token");
        }
    }

    private byte[] signingKey() {
        String secret = properties.getJwtSecret();
        if (secret == null || secret.trim().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "JWT_SECRET 未配置");
        }
        return secret.getBytes(StandardCharsets.UTF_8);
    }
}
