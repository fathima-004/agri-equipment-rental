package com.dharti360.api.payment.gateway;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.*;

/**
 * A stand-in provider for demos and tests. It behaves like a hosted provider: it issues order ids, signs the
 * browser callback and the webhook with a secret the browser never sees, and our server verifies both the same
 * way it verifies Razorpay. No money moves.
 */
@Component
public class SandboxGateway implements PaymentGateway {
    public static final String NAME = "SANDBOX";
    public static final String SIGNATURE_HEADER = "x-sandbox-signature";
    private final String secret;
    private final JsonMapper json = JsonMapper.builder().build();
    private final SecureRandom random = new SecureRandom();

    public SandboxGateway(@Value("${dharti.payments.sandbox.secret:}") String configured) {
        this.secret = configured.isBlank() ? HexFormat.of().formatHex(new SecureRandom().generateSeed(24)) : configured;
    }

    @Override public String name() { return NAME; }

    @Override
    public String createOrder(UUID paymentId, long amountPaise, String currency, String description) {
        return "sbx_order_" + token();
    }

    @Override
    public Map<String, String> checkoutParams(String providerOrderId, long amountPaise, String currency, String description) {
        return Map.of("orderId", providerOrderId, "note", "Test provider. No real money moves.");
    }

    @Override
    public String verifyClientConfirmation(String providerOrderId, Map<String, String> params) {
        String paymentId = params.get("sandbox_payment_id");
        if (paymentId == null || !Hmac.matches(Hmac.sha256Hex(secret, providerOrderId + "|" + paymentId), params.get("sandbox_signature"))) {
            throw new SignatureException("Sandbox confirmation signature does not match.");
        }
        return paymentId;
    }

    @Override
    public Optional<GatewayEvent> readWebhook(byte[] body, Map<String, String> headers) {
        if (!Hmac.matches(Hmac.sha256Hex(secret, body), headers.get(SIGNATURE_HEADER))) {
            throw new SignatureException("Sandbox webhook signature does not match.");
        }
        JsonNode e = json.readTree(new String(body, StandardCharsets.UTF_8));
        String type = switch (e.path("event").asString("")) {
            case "payment.captured" -> "SUCCEEDED";
            case "payment.failed" -> "FAILED";
            default -> null;
        };
        if (type == null) return Optional.empty();
        return Optional.of(new GatewayEvent(e.path("id").asString(), type, e.path("order_id").asString(),
                e.path("payment_id").asString(), e.path("amount").asLong(), e.path("currency").asString(),
                e.path("method").asString(""), e.path("error").asString(null)));
    }

    /** What the sandbox "provider" sends after the farmer taps Pay: a signed webhook and a signed browser callback. */
    public record Simulation(byte[] webhookBody, Map<String, String> webhookHeaders, Map<String, String> clientParams) {}

    public Simulation simulate(String providerOrderId, long amountPaise, String currency, boolean success, String method) {
        String paymentId = "sbx_pay_" + token();
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("id", "sbx_evt_" + token());
        event.put("event", success ? "payment.captured" : "payment.failed");
        event.put("order_id", providerOrderId);
        event.put("payment_id", paymentId);
        event.put("amount", amountPaise);
        event.put("currency", currency);
        event.put("method", method);
        if (!success) event.put("error", "Payment declined by the bank (test)");
        byte[] body = json.writeValueAsString(event).getBytes(StandardCharsets.UTF_8);
        Map<String, String> client = success
                ? Map.of("sandbox_payment_id", paymentId, "sandbox_signature", Hmac.sha256Hex(secret, providerOrderId + "|" + paymentId))
                : Map.of();
        return new Simulation(body, Map.of(SIGNATURE_HEADER, Hmac.sha256Hex(secret, body)), client);
    }

    private String token() {
        byte[] b = new byte[9];
        random.nextBytes(b);
        return HexFormat.of().formatHex(b);
    }
}
