package com.dharti360.api.payment;

import com.dharti360.api.farmerportal.service.BookingDesk;
import com.dharti360.api.payment.gateway.SandboxGateway;
import com.dharti360.api.payment.model.*;
import com.dharti360.api.payment.repository.*;
import com.dharti360.api.payment.service.PaymentService;
import com.dharti360.api.tempdata.repository.TempBookingRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:payment-safety-test",
        "dharti.payments.expiry-check-ms=3600000"
})
class PaymentSafetyTest {
    @LocalServerPort int port;
    @Autowired PaymentService payments;
    @Autowired SandboxGateway sandbox;
    @Autowired BookingDesk desk;
    @Autowired PaymentRepository paymentRows;
    @Autowired OrderEventRepository orderEvents;
    @Autowired ActiveEquipmentRepository active;
    @Autowired TempBookingRepository bookings;
    @Autowired JdbcTemplate jdbc;

    private LocalDate day(int plus) { return LocalDate.now(ZoneId.of("Asia/Kolkata")).plusDays(plus); }

    /** An app order for a seed drill, with its checkout opened on the sandbox provider. */
    private Payment openOrder(String farmer, int dayOffset, String plan) {
        Long orderId = desk.reserve(farmer, "Seed drill", day(dayOffset), "APP",
                r -> payments.openOrder(r.bookingId(), farmer, r.machineId(), "Seed drill", day(dayOffset), plan, "APP", null).getId());
        UUID id = payments.firstPayment(orderId).getId();
        payments.startCheckout(id);
        return payments.payment(id);
    }

    private int post(String path, byte[] body, Map<String, String> headers) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofByteArray(body));
        headers.forEach(request::header);
        return HttpClient.newHttpClient().send(request.build(), HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    @Test
    void forgedWebhookIsRejectedOverHttpAndRealOneSettlesOnce() throws Exception {
        Payment p = openOrder("1001", 20, "FULL");
        var real = sandbox.simulate(p.getProviderOrderId(), p.getAmountPaise(), "INR", true, "upi");
        byte[] forged = new String(real.webhookBody(), StandardCharsets.UTF_8).replace("\"amount\":" + p.getAmountPaise(), "\"amount\":100")
                .getBytes(StandardCharsets.UTF_8);
        assertEquals(401, post("/api/payments/webhooks/SANDBOX", forged, real.webhookHeaders()), "body changed, signature no longer matches");
        assertEquals(401, post("/api/payments/webhooks/SANDBOX", real.webhookBody(), Map.of("x-sandbox-signature", "00ff")));
        assertEquals("PENDING", payments.payment(p.getId()).getStatus());

        assertEquals(200, post("/api/payments/webhooks/SANDBOX", real.webhookBody(), real.webhookHeaders()), "no session, no CSRF: signature is the auth");
        assertEquals(200, post("/api/payments/webhooks/SANDBOX", real.webhookBody(), real.webhookHeaders()), "replay is accepted but ignored");
        assertEquals("SUCCEEDED", payments.payment(p.getId()).getStatus());
        long paidEvents = orderEvents.findByOrderIdInOrderByHappenedAtAscIdAsc(List.of(p.getOrderId())).stream()
                .filter(e -> e.getStatus().equals("PAID")).count();
        assertEquals(1, paidEvents, "settled once");
        assertEquals("DUPLICATE", payments.handleWebhook("SANDBOX", real.webhookBody(), real.webhookHeaders()));
    }

    @Test
    void forgedBrowserConfirmationIsRejected() {
        Payment p = openOrder("1002", 21, "FULL");
        var e = assertThrows(ResponseStatusException.class, () -> payments.confirmFromClient(p.getId(),
                Map.of("sandbox_payment_id", "sbx_pay_x", "sandbox_signature", "deadbeef")));
        assertEquals(400, e.getStatusCode().value());
        assertEquals("PENDING", payments.payment(p.getId()).getStatus());
        assertTrue(active.findByBookingId(payments.order(p.getOrderId()).getBookingId()).isEmpty());
    }

    @Test
    void providerAmountMustMatch() {
        Payment p = openOrder("1003", 22, "FULL");
        var underpaid = sandbox.simulate(p.getProviderOrderId(), p.getAmountPaise() - 100, "INR", true, "upi");
        assertEquals("AMOUNT_MISMATCH", payments.handleWebhook("SANDBOX", underpaid.webhookBody(), underpaid.webhookHeaders()));
        assertEquals("PENDING", payments.payment(p.getId()).getStatus());
    }

    @Test
    void failedAttemptCanBeRetriedOnTheSameOrder() {
        Payment p = openOrder("1004", 23, "FULL");
        assertEquals("PENDING", payments.simulateSandbox(p.getId(), false).status());
        assertNotNull(payments.payment(p.getId()).getLastError());
        assertEquals("SUCCEEDED", payments.simulateSandbox(p.getId(), true).status());
    }

    @Test
    void unpaidHoldExpiresReleasesTheUnitAndLateMoneyIsFlaggedForRefund() {
        Payment p = openOrder("1005", 24, "EMI");
        Long bookingId = payments.order(p.getOrderId()).getBookingId();
        var late = sandbox.simulate(p.getProviderOrderId(), p.getAmountPaise(), "INR", true, "upi");
        jdbc.update("UPDATE rental_orders SET hold_expires_at = ? WHERE id = ?", java.sql.Timestamp.from(Instant.now().minusSeconds(60)), p.getOrderId());
        payments.expireHolds();
        assertEquals("EXPIRED", payments.order(p.getOrderId()).getStatus());
        assertTrue(paymentRows.findByOrderIdOrderByInstalmentNo(p.getOrderId()).stream().allMatch(x -> x.getStatus().equals("EXPIRED")));
        assertTrue(bookings.findById(bookingId).isEmpty(), "unit released");

        assertEquals("REFUND_DUE", payments.handleWebhook("SANDBOX", late.webhookBody(), late.webhookHeaders()));
        assertEquals("REFUND_DUE", payments.order(p.getOrderId()).getStatus());
        assertTrue(active.findAll().stream().noneMatch(a -> p.getOrderId().equals(a.getOrderId())), "no rental from an expired hold");
    }
}
