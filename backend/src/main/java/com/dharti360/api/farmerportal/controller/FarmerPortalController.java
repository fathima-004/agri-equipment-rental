package com.dharti360.api.farmerportal.controller;

import com.dharti360.api.farmerportal.service.FarmerPortalService;
import com.dharti360.api.farmerportal.view.PortalViews.*;
import com.dharti360.api.login.model.Role;
import com.dharti360.api.login.view.AccountView;
import com.dharti360.api.payment.view.PaymentViews.*;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;

/** Farmer screens. LoginSecurity limits /api/farmer/** to the FARMER role. */
@RestController
@RequestMapping("/api/farmer/portal")
public class FarmerPortalController {
    private final FarmerPortalService portal;

    public FarmerPortalController(FarmerPortalService portal) { this.portal = portal; }

    @GetMapping("/home")
    public Home home(Authentication auth) { return portal.home(account(auth)); }

    @GetMapping("/availability")
    public List<DayFree> availability(@RequestParam String type, @RequestParam(defaultValue = "14") int days) {
        return portal.availability(type, days);
    }

    @PostMapping("/bookings")
    @ResponseStatus(HttpStatus.CREATED)
    public CheckoutView book(@RequestBody BookingRequest request,
                             @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
                             Authentication auth) {
        return portal.book(account(auth), request, idempotencyKey);
    }

    /** Item history: the farmer's orders with instalments and order events, plus older bookings without an order. */
    @GetMapping("/history")
    public History history(Authentication auth) { return portal.history(account(auth)); }

    /** Transaction history: every payment of the farmer's orders. */
    @GetMapping("/transactions")
    public List<TransactionRow> transactions(Authentication auth) { return portal.transactions(account(auth)); }

    @GetMapping("/complaints")
    public List<ComplaintRow> complaints(Authentication auth) { return portal.complaints(account(auth)); }

    @PostMapping("/complaints")
    @ResponseStatus(HttpStatus.CREATED)
    public ComplaintRow complain(@RequestBody ComplaintRequest request, Authentication auth) {
        return portal.complain(account(auth), request);
    }

    private AccountView account(Authentication auth) {
        if (auth == null || !(auth.getPrincipal() instanceof AccountView account) || account.role() != Role.FARMER) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Farmer access required.");
        }
        return account;
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> error(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode())
                .body(Map.of("message", error.getReason() == null ? "Request failed." : error.getReason()));
    }
}
