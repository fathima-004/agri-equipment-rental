package com.dharti360.api.payment.gateway;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * What the rest of the app needs from a payment provider. Adding a provider (Stripe, PayU, Cashfree, ...) means one
 * more implementation of this interface; nothing else changes. Implementations must never put a secret in
 * checkoutParams (they go to the browser) and must verify every signature with a constant-time compare.
 */
public interface PaymentGateway {
    /** Stored on the payment row, e.g. SANDBOX, RAZORPAY. At most 12 characters. */
    String name();

    /** Creates the provider-side order for this amount. Called outside any database transaction. */
    String createOrder(UUID paymentId, long amountPaise, String currency, String description);

    /** Public values the browser needs to open the provider's checkout. */
    Map<String, String> checkoutParams(String providerOrderId, long amountPaise, String currency, String description);

    /** Checks the browser's "payment done" callback and returns the provider's payment id. Throws if forged. */
    String verifyClientConfirmation(String providerOrderId, Map<String, String> params);

    /** Verifies the webhook signature (throws if forged) and reads it. Empty for events we do not act on. */
    Optional<GatewayEvent> readWebhook(byte[] body, Map<String, String> headers);

    /** SUCCEEDED or FAILED, for one provider order. */
    record GatewayEvent(String eventId, String type, String providerOrderId, String providerPaymentId,
                        long amountPaise, String currency, String method, String error) {}

    class SignatureException extends RuntimeException {
        public SignatureException(String message) { super(message); }
    }
}
