package com.saveany.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.saveany.config.SaveAnyProperties;
import com.saveany.model.Order;
import com.saveany.model.User;
import com.saveany.repository.OrderRepository;
import com.stripe.Stripe;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.exception.StripeException;
import com.stripe.model.Event;
import com.stripe.model.checkout.Session;
import com.stripe.net.Webhook;
import com.stripe.param.checkout.SessionCreateParams;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class PaymentService {

    private final SaveAnyProperties properties;
    private final OrderRepository orderRepository;
    private final ObjectMapper objectMapper;

    public PaymentService(SaveAnyProperties properties, OrderRepository orderRepository, ObjectMapper objectMapper) {
        this.properties = properties;
        this.orderRepository = orderRepository;
        this.objectMapper = objectMapper;
    }

    public Map<String, Object> createCheckout(User user, String planType) {
        String secret = properties.getStripeSecretKey();
        String priceId = properties.getStripePriceIdMonthly();
        if (secret == null || secret.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "支付服务未配置，请设置 STRIPE_SECRET_KEY");
        }
        if (priceId == null || priceId.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "套餐价格未配置，请设置 STRIPE_PRICE_ID_MONTHLY");
        }
        if (!"monthly".equals(planType)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "无效的套餐类型");
        }

        String orderNo = generateOrderNo(user.getId());
        orderRepository.create(user.getId(), orderNo, 990, "cny", planType);

        Stripe.apiKey = secret;
        String frontend = properties.getFrontendUrl();
        try {
            SessionCreateParams params = SessionCreateParams.builder()
                    .addPaymentMethodType(SessionCreateParams.PaymentMethodType.CARD)
                    .setMode(SessionCreateParams.Mode.PAYMENT)
                    .setSuccessUrl(frontend + "?payment=success&order_no=" + orderNo)
                    .setCancelUrl(frontend + "?payment=cancel&order_no=" + orderNo)
                    .setClientReferenceId(String.valueOf(user.getId()))
                    .setCustomerEmail(user.getEmail())
                    .putMetadata("order_no", orderNo)
                    .putMetadata("user_id", String.valueOf(user.getId()))
                    .putMetadata("plan_type", planType)
                    .addLineItem(SessionCreateParams.LineItem.builder()
                            .setPrice(priceId)
                            .setQuantity(1L)
                            .build())
                    .build();
            Session session = Session.create(params);
            orderRepository.updateStripeSession(orderNo, session.getId());

            Map<String, Object> data = new LinkedHashMap<String, Object>();
            data.put("checkout_url", session.getUrl());
            data.put("order_no", orderNo);
            data.put("session_id", session.getId());
            Map<String, Object> resp = new LinkedHashMap<String, Object>();
            resp.put("success", true);
            resp.put("data", data);
            return resp;
        } catch (StripeException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "创建支付会话失败: " + e.getMessage());
        }
    }

    public Map<String, Object> handleWebhook(String payload, String sigHeader) {
        String webhookSecret = properties.getStripeWebhookSecret();
        if (webhookSecret == null || webhookSecret.isEmpty()) {
            Map<String, Object> err = new LinkedHashMap<String, Object>();
            err.put("error", "Webhook secret not configured");
            return err;
        }
        Stripe.apiKey = properties.getStripeSecretKey();
        Event event;
        try {
            event = Webhook.constructEvent(payload, sigHeader, webhookSecret);
        } catch (SignatureVerificationException e) {
            Map<String, Object> err = new LinkedHashMap<String, Object>();
            err.put("error", "Invalid signature");
            return err;
        } catch (Exception e) {
            Map<String, Object> err = new LinkedHashMap<String, Object>();
            err.put("error", "Invalid payload");
            return err;
        }

        if ("checkout.session.completed".equals(event.getType())
                || "checkout.session.async_payment_succeeded".equals(event.getType())) {
            try {
                JsonNode root = objectMapper.readTree(payload);
                JsonNode obj = root.path("data").path("object");
                String sessionId = obj.path("id").asText("");
                String paymentStatus = obj.path("payment_status").asText("");
                String paymentIntent = obj.path("payment_intent").asText("");
                boolean paid = "paid".equals(paymentStatus)
                        || "checkout.session.async_payment_succeeded".equals(event.getType());
                if (paid && !sessionId.isEmpty()) {
                    orderRepository.completeBySession(sessionId, paymentIntent);
                }
            } catch (Exception ignored) {
                // keep webhook 200 when parse fails after signature ok — Stripe will retry if needed
            }
        }
        Map<String, Object> ok = new LinkedHashMap<String, Object>();
        ok.put("received", true);
        return ok;
    }

    public Map<String, Object> listOrders(long userId) {
        List<Order> orders = orderRepository.findByUserId(userId);
        List<Map<String, Object>> list = new ArrayList<Map<String, Object>>();
        for (Order o : orders) {
            Map<String, Object> item = new LinkedHashMap<String, Object>();
            item.put("order_no", o.getOrderNo());
            item.put("amount", o.getAmount());
            item.put("currency", o.getCurrency());
            item.put("status", o.getStatus());
            item.put("plan_type", o.getPlanType());
            item.put("created_at", o.getCreatedAt());
            item.put("paid_at", o.getPaidAt());
            list.add(item);
        }
        Map<String, Object> resp = new LinkedHashMap<String, Object>();
        resp.put("success", true);
        resp.put("data", list);
        return resp;
    }

    private String generateOrderNo(long userId) {
        String ts = DateTimeFormatter.ofPattern("yyyyMMddHHmmss")
                .withZone(ZoneOffset.UTC)
                .format(Instant.now());
        String shortUuid = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        return String.format("SA%s%04d%s", ts, userId % 10000, shortUuid);
    }
}
