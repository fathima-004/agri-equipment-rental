package com.dharti360.api.payment.gateway;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;

/**
 * Razorpay (Orders API + Standard Checkout). Active only when DHARTI_RAZORPAY_KEY_ID, _KEY_SECRET and
 * _WEBHOOK_SECRET are set (never in the repo). Checkout signature: HMAC_SHA256(order_id + "|" + payment_id,
 * key_secret). Webhook signature: HMAC_SHA256(raw body, webhook_secret) in X-Razorpay-Signature; the event id is
 * X-Razorpay-Event-Id. Not exercised against live keys in this repo.
 */
@Component
public class RazorpayGateway implements PaymentGateway {
    public static final String NAME = "RAZORPAY";
    private static final URI ORDERS = URI.create("https://api.razorpay.com/v1/orders");
    private final String keyId, keySecret, webhookSecret;
    private final JsonMapper json = JsonMapper.builder().build();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    public RazorpayGateway(@Value("${DHARTI_RAZORPAY_KEY_ID:}") String keyId,
                           @Value("${DHARTI_RAZORPAY_KEY_SECRET:}") String keySecret,
                           @Value("${DHARTI_RAZORPAY_WEBHOOK_SECRET:}") String webhookSecret) {
        this.keyId = keyId; this.keySecret = keySecret; this.webhookSecret = webhookSecret;
    }

    public boolean configured() { return !keyId.isBlank() && !keySecret.isBlank() && !webhookSecret.isBlank(); }

    @Override public String name() { return NAME; }

    @Override
    public String createOrder(UUID paymentId, long amountPaise, String currency, String description) {
        requireConfigured();
        String body = json.writeValueAsString(Map.of("amount", amountPaise, "currency", currency,
                "receipt", paymentId.toString(), "notes", Map.of("payment_id", paymentId.toString())));
        String auth = Base64.getEncoder().encodeToString((keyId + ":" + keySecret).getBytes(StandardCharsets.UTF_8));
        try {
            HttpResponse<String> response = http.send(HttpRequest.newBuilder(ORDERS).timeout(Duration.ofSeconds(10))
                    .header("Authorization", "Basic " + auth).header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() / 100 != 2) throw new IllegalStateException("Razorpay order failed: HTTP " + response.statusCode());
            JsonNode order = json.readTree(response.body());
            if (order.path("amount").asLong() != amountPaise) throw new IllegalStateException("Razorpay order amount differs");
            return order.path("id").asString();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Razorpay order interrupted", e);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Razorpay unreachable", e);
        }
    }

    @Override
    public Map<String, String> checkoutParams(String providerOrderId, long amountPaise, String currency, String description) {
        return Map.of("key", keyId, "orderId", providerOrderId, "amount", Long.toString(amountPaise),
                "currency", currency, "name", "Dharti Agri Rentals", "description", description);
    }

    @Override
    public String verifyClientConfirmation(String providerOrderId, Map<String, String> params) {
        requireConfigured();
        String orderId = params.get("razorpay_order_id"), paymentId = params.get("razorpay_payment_id");
        if (!providerOrderId.equals(orderId) || paymentId == null
                || !Hmac.matches(Hmac.sha256Hex(keySecret, orderId + "|" + paymentId), params.get("razorpay_signature"))) {
            throw new SignatureException("Razorpay checkout signature does not match.");
        }
        return paymentId;
    }

    @Override
    public Optional<GatewayEvent> readWebhook(byte[] body, Map<String, String> headers) {
        requireConfigured();
        if (!Hmac.matches(Hmac.sha256Hex(webhookSecret, body), headers.get("x-razorpay-signature"))) {
            throw new SignatureException("Razorpay webhook signature does not match.");
        }
        JsonNode root = json.readTree(new String(body, StandardCharsets.UTF_8));
        String type = switch (root.path("event").asString("")) {
            case "payment.captured", "order.paid" -> "SUCCEEDED";
            case "payment.failed" -> "FAILED";
            default -> null;
        };
        if (type == null) return Optional.empty();
        JsonNode p = root.path("payload").path("payment").path("entity");
        String eventId = headers.getOrDefault("x-razorpay-event-id", root.path("event").asString() + ":" + p.path("id").asString());
        return Optional.of(new GatewayEvent(eventId, type, p.path("order_id").asString(), p.path("id").asString(),
                p.path("amount").asLong(), p.path("currency").asString(), p.path("method").asString(""),
                p.path("error_description").asString(null)));
    }

    private void requireConfigured() {
        if (!configured()) throw new IllegalStateException("Razorpay keys are not configured.");
    }
}
