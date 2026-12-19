package com.dharti360.api.payment.controller;

import com.dharti360.api.farmerportal.service.FarmerIdentity;
import com.dharti360.api.login.model.Role;
import com.dharti360.api.login.view.AccountView;
import com.dharti360.api.payment.model.*;
import com.dharti360.api.payment.service.PaymentService;
import com.dharti360.api.payment.view.PaymentViews.CheckoutView;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;

/** Checkout for signed-in users. A farmer can only see and pay their own payments; staff and admin see all. */
@RestController
@RequestMapping("/api/payments")
public class PaymentController {
    private final PaymentService payments;
    private final FarmerIdentity identity;
    private final com.dharti360.api.sarpanchportal.service.SarpanchPortalService groups;
    private final boolean sandboxEnabled;

    public PaymentController(PaymentService payments, FarmerIdentity identity,
                             com.dharti360.api.sarpanchportal.service.SarpanchPortalService groups,
                             @Value("${dharti.payments.sandbox.enabled:true}") boolean sandboxEnabled) {
        this.payments = payments; this.identity = identity; this.groups = groups; this.sandboxEnabled = sandboxEnabled;
    }

    @GetMapping("/{id}")
    public CheckoutView get(@PathVariable UUID id, Authentication auth) {
        allowed(id, auth);
        return payments.checkout(id);
    }

    /** Opens the provider checkout for this instalment. Idempotent: a second call returns the same provider order. */
    @PostMapping("/{id}/checkout")
    public CheckoutView checkout(@PathVariable UUID id, Authentication auth) {
        allowed(id, auth);
        return payments.startCheckout(id);
    }

    /** The provider's browser callback (e.g. razorpay_payment_id, razorpay_order_id, razorpay_signature). */
    @PostMapping("/{id}/confirm")
    public CheckoutView confirm(@PathVariable UUID id, @RequestBody Map<String, String> params, Authentication auth) {
        allowed(id, auth);
        return payments.confirmFromClient(id, params);
    }

    public record Simulate(String outcome) {}

    /** Test provider only: stands in for the provider's hosted page. Disabled with dharti.payments.sandbox.enabled=false. */
    @PostMapping("/sandbox/{id}")
    public CheckoutView sandbox(@PathVariable UUID id, @RequestBody Simulate request, Authentication auth) {
        if (!sandboxEnabled) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        allowed(id, auth);
        return payments.simulateSandbox(id, request != null && "success".equalsIgnoreCase(request.outcome()));
    }

    private void allowed(UUID paymentId, Authentication auth) {
        if (auth == null || !(auth.getPrincipal() instanceof AccountView account)) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        if (account.role() == Role.STAFF || account.role() == Role.ADMIN) return;
        Payment p = payments.payment(paymentId);
        RentalOrder order = payments.order(p.getOrderId());
        boolean mine = account.role() == Role.FARMER
                && identity.find(account).map(me -> me.id().equals(order.getFarmerId())).orElse(false)
                || account.role() == Role.SARPANCH && groups.ownsOrder(account, order);
        // Same answer as a missing payment, so ids cannot be probed.
        if (!mine) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found.");
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> error(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode())
                .body(Map.of("message", error.getReason() == null ? "Request failed." : error.getReason()));
    }
}
