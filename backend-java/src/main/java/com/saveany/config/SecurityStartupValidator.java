package com.saveany.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Fail fast in prod when JWT secret is weak/default; warn in other profiles.
 */
@Component
public class SecurityStartupValidator implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SecurityStartupValidator.class);

    private static final String[] WEAK = {
            "saveany-dev-secret-change-in-production",
            "your-jwt-secret-change-in-production",
            "change-me-in-production",
            "YOUR_JWT_SECRET_CHANGE_ME"
    };

    private final SaveAnyProperties properties;
    private final Environment environment;

    public SecurityStartupValidator(SaveAnyProperties properties, Environment environment) {
        this.properties = properties;
        this.environment = environment;
    }

    @Override
    public void run(ApplicationArguments args) {
        String secret = properties.getJwtSecret();
        boolean prod = isProd();
        boolean weak = isWeak(secret);

        if (weak) {
            if (prod && properties.isRequireStrongJwt()) {
                throw new IllegalStateException(
                        "生产环境 JWT_SECRET 过弱或仍为默认值。请在环境变量/.env 中设置足够长的随机密钥（建议 ≥32 字符）。");
            }
            log.warn("JWT_SECRET 仍为默认/弱密钥 — 仅适合本地开发，生产务必更换");
        } else if (secret.length() < 24) {
            log.warn("JWT_SECRET 长度较短（{}），建议 ≥32 字符", secret.length());
        } else if (secret.contains("compose-local") || secret.contains("rotate-before")) {
            log.warn("正在使用 docker-compose 自带 JWT 占位密钥，上线前请轮换 JWT_SECRET");
        }

        String dbUrl = environment.getProperty("spring.datasource.url", "");
        boolean mysql = dbUrl.contains("mysql");
        if (!mysql && !isSqlite()) {
            log.warn("当前数据源不是 MySQL（url={}）。本地默认应为 MySQL；SQLite 请显式使用 profile=sqlite", dbUrl);
        }
        log.info("Active profiles={}, datasource={}, JWT secret length={}, AI key configured={}",
                String.join(",", environment.getActiveProfiles()),
                mysql ? "mysql" : (isSqlite() ? "sqlite" : "other"),
                secret.length(),
                !properties.getAiApiKey().isEmpty());
    }

    private boolean isSqlite() {
        for (String p : environment.getActiveProfiles()) {
            if ("sqlite".equalsIgnoreCase(p)) {
                return true;
            }
        }
        String dbUrl = environment.getProperty("spring.datasource.url", "");
        return dbUrl.contains("sqlite");
    }

    private boolean isProd() {
        for (String p : environment.getActiveProfiles()) {
            if ("prod".equalsIgnoreCase(p)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isWeak(String secret) {
        if (secret == null || secret.trim().isEmpty()) {
            return true;
        }
        String s = secret.trim();
        for (String w : WEAK) {
            if (w.equalsIgnoreCase(s)) {
                return true;
            }
        }
        return s.length() < 16;
    }
}
