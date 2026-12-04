package com.saveany.repository;

import com.saveany.config.SaveAnyProperties;
import com.saveany.model.User;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.AbstractMap;
import java.util.Map;

@Repository
public class UserRepository {

    private static final DateTimeFormatter ISO = DateTimeFormatter.ISO_OFFSET_DATE_TIME;

    private final JdbcTemplate jdbc;
    private final SaveAnyProperties properties;

    private final RowMapper<User> mapper = (rs, rowNum) -> {
        User u = new User();
        u.setId(rs.getLong("id"));
        u.setEmail(rs.getString("email"));
        u.setPasswordHash(rs.getString("password_hash"));
        u.setVip(rs.getInt("is_vip") == 1);
        u.setVipExpireAt(rs.getString("vip_expire_at"));
        u.setDailySummaryCount(rs.getInt("daily_summary_count"));
        u.setLastSummaryDate(rs.getString("last_summary_date"));
        u.setCreatedAt(rs.getString("created_at"));
        u.setUpdatedAt(rs.getString("updated_at"));
        return u;
    };

    public UserRepository(JdbcTemplate jdbc, SaveAnyProperties properties) {
        this.jdbc = jdbc;
        this.properties = properties;
    }

    public User findByEmail(String email) {
        try {
            return jdbc.queryForObject("SELECT * FROM users WHERE email = ?", mapper, email);
        } catch (EmptyResultDataAccessException e) {
            return null;
        }
    }

    public User findById(long id) {
        try {
            return jdbc.queryForObject("SELECT * FROM users WHERE id = ?", mapper, id);
        } catch (EmptyResultDataAccessException e) {
            return null;
        }
    }

    public User create(String email, String passwordHash) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO users (email, password_hash) VALUES (?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, email);
            ps.setString(2, passwordHash);
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        User user = new User();
        user.setId(key == null ? null : key.longValue());
        user.setEmail(email);
        return user;
    }

    public boolean isVipActive(User user) {
        if (user == null || !user.isVip() || user.getVipExpireAt() == null || user.getVipExpireAt().isEmpty()) {
            return false;
        }
        try {
            Instant expire = Instant.from(ISO.parse(normalizeIso(user.getVipExpireAt())));
            return expire.isAfter(Instant.now());
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * @return Map.Entry allowed -> remaining (-1 unlimited)
     */
    public Map.Entry<Boolean, Integer> checkAndIncrementSummary(long userId) {
        String today = Instant.now().atZone(ZoneOffset.UTC).toLocalDate().toString();
        synchronized (this) {
            User user = findById(userId);
            if (user == null) {
                return new AbstractMap.SimpleEntry<Boolean, Integer>(false, 0);
            }
            if (isVipActive(user)) {
                return new AbstractMap.SimpleEntry<Boolean, Integer>(true, -1);
            }
            int limit = properties.getFreeDailySummaryLimit();
            if (user.getLastSummaryDate() == null || !today.equals(user.getLastSummaryDate())) {
                jdbc.update(
                        "UPDATE users SET daily_summary_count = 1, last_summary_date = ? WHERE id = ?",
                        today, userId);
                return new AbstractMap.SimpleEntry<Boolean, Integer>(true, limit - 1);
            }
            if (user.getDailySummaryCount() >= limit) {
                return new AbstractMap.SimpleEntry<Boolean, Integer>(false, 0);
            }
            jdbc.update(
                    "UPDATE users SET daily_summary_count = daily_summary_count + 1 WHERE id = ?",
                    userId);
            return new AbstractMap.SimpleEntry<Boolean, Integer>(true, limit - user.getDailySummaryCount() - 1);
        }
    }

    public void activateVip(long userId, String planType) {
        User user = findById(userId);
        ZonedDateTime base = ZonedDateTime.now(ZoneOffset.UTC);
        if (user != null && user.getVipExpireAt() != null && !user.getVipExpireAt().isEmpty()) {
            try {
                Instant current = Instant.from(ISO.parse(normalizeIso(user.getVipExpireAt())));
                ZonedDateTime currentZdt = current.atZone(ZoneOffset.UTC);
                if (currentZdt.isAfter(base)) {
                    base = currentZdt;
                }
            } catch (Exception ignored) {
            }
        }
        // Match Python dateutil.relativedelta(months=1) / years=1
        // Null/blank/unknown plan → monthly (safe default for both SQLite & MySQL paths)
        String plan = planType == null ? "" : planType.trim().toLowerCase();
        ZonedDateTime expire;
        if ("yearly".equals(plan) || "year".equals(plan) || "annual".equals(plan)) {
            expire = base.plusYears(1);
        } else {
            expire = base.plusMonths(1);
        }
        String now = Instant.now().toString();
        jdbc.update(
                "UPDATE users SET is_vip = 1, vip_expire_at = ?, updated_at = ? WHERE id = ?",
                expire.toInstant().toString(), now, userId);
    }

    private static String normalizeIso(String value) {
        if (value.endsWith("Z") || value.contains("+") || value.lastIndexOf('-') > 9) {
            return value;
        }
        return value + "Z";
    }
}
