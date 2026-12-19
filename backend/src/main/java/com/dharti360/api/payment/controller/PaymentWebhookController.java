package com.dharti360.api.payment.controller;

import com.dharti360.api.payment.service.PaymentService;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.Map;

/**
 * Provider -> us. Public, but every call must carry the provider's HMAC signature over the raw body.
 * Configure the provider to POST to /api/payments/webhooks/RAZORPAY (or the provider's name).
 */
@RestController
@RequestMapping("/api/payments/webhooks")
public class PaymentWebhookController {
    private final PaymentService payments;

    public PaymentWebhookController(PaymentService payments) { this.payments = payments; }

    @PostMapping("/{provider}")
    public Map<String, String> receive(@PathVariable String provider, @RequestBody byte[] body,
                                       @RequestHeader Map<String, String> headers) {
        return Map.of("outcome", payments.handleWebhook(provider, body, headers));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> error(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode()).body(Map.of("message", String.valueOf(error.getReason())));
    }
}
