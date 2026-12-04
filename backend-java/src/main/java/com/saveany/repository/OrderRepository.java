package com.saveany.repository;

import com.saveany.model.Order;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public class OrderRepository {

    private final JdbcTemplate jdbc;
    private final UserRepository userRepository;

    private final RowMapper<Order> mapper = (rs, rowNum) -> {
        Order o = new Order();
        o.setId(rs.getLong("id"));
        o.setOrderNo(rs.getString("order_no"));
        o.setUserId(rs.getLong("user_id"));
        o.setAmount(rs.getInt("amount"));
        o.setCurrency(rs.getString("currency"));
        o.setStatus(rs.getString("status"));
        o.setPlanType(rs.getString("plan_type"));
        o.setStripeSessionId(rs.getString("stripe_session_id"));
        o.setStripePaymentIntentId(rs.getString("stripe_payment_intent_id"));
        o.setPaidAt(rs.getString("paid_at"));
        o.setCreatedAt(rs.getString("created_at"));
        o.setUpdatedAt(rs.getString("updated_at"));
        return o;
    };

    public OrderRepository(JdbcTemplate jdbc, UserRepository userRepository) {
        this.jdbc = jdbc;
        this.userRepository = userRepository;
    }

    public void create(long userId, String orderNo, int amount, String currency, String planType) {
        jdbc.update(
                "INSERT INTO orders (order_no, user_id, amount, currency, plan_type) VALUES (?, ?, ?, ?, ?)",
                orderNo, userId, amount, currency, planType);
    }

    public void updateStripeSession(String orderNo, String sessionId) {
        String now = Instant.now().toString();
        jdbc.update(
                "UPDATE orders SET stripe_session_id = ?, updated_at = ? WHERE order_no = ?",
                sessionId, now, orderNo);
    }

    public Order completeBySession(String sessionId, String paymentIntentId) {
        Order order;
        try {
            order = jdbc.queryForObject(
                    "SELECT * FROM orders WHERE stripe_session_id = ? AND status = 'pending'",
                    mapper, sessionId);
        } catch (EmptyResultDataAccessException e) {
            return null;
        }
        String now = Instant.now().toString();
        jdbc.update(
                "UPDATE orders SET status = 'paid', stripe_payment_intent_id = ?, paid_at = ?, updated_at = ? WHERE id = ?",
                paymentIntentId, now, now, order.getId());
        userRepository.activateVip(order.getUserId(), order.getPlanType());
        return order;
    }

    public List<Order> findByUserId(long userId) {
        return jdbc.query(
                "SELECT * FROM orders WHERE user_id = ? ORDER BY created_at DESC",
                mapper, userId);
    }
}
