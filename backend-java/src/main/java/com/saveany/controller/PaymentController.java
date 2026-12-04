package com.saveany.controller;

import com.saveany.dto.ApiRequests;
import com.saveany.security.AuthRequired;
import com.saveany.security.UserContext;
import com.saveany.service.PaymentService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import javax.validation.Valid;
import java.io.BufferedReader;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/payment")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @AuthRequired
    @PostMapping("/create-checkout")
    public Map<String, Object> createCheckout(@Valid @RequestBody ApiRequests.CheckoutRequest req) {
        return paymentService.createCheckout(UserContext.get(), req.getPlan_type());
    }

    @PostMapping("/webhook")
    public ResponseEntity<Map<String, Object>> webhook(
            HttpServletRequest request,
            @RequestHeader(value = "Stripe-Signature", required = false) String sig) throws Exception {
        String payload;
        try (BufferedReader reader = request.getReader()) {
            payload = reader.lines().collect(Collectors.joining("\n"));
        }
        Map<String, Object> result = paymentService.handleWebhook(payload, sig);
        if (result.containsKey("error")) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(result);
        }
        return ResponseEntity.ok(result);
    }

    @AuthRequired
    @GetMapping("/orders")
    public Map<String, Object> orders() {
        return paymentService.listOrders(UserContext.get().getId());
    }
}
