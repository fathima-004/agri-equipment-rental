package com.dharti360.api.staff.controller;

import com.dharti360.api.staff.service.StaffService;
import com.dharti360.api.staff.view.StaffViews.*;
import com.dharti360.api.payment.view.PaymentViews.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;

/** Staff screens. LoginSecurity limits /api/staff/** to the STAFF role. */
@RestController
@RequestMapping("/api/staff")
public class StaffController {
    private final StaffService staff;

    public StaffController(StaffService staff) { this.staff = staff; }

    /** Units out in the field (closest to finishing first) and the inventory with free counts. */
    @GetMapping("/home")
    public StaffHome home() { return staff.home(); }

    @GetMapping("/bookings")
    public List<BookingRow> bookings() { return staff.bookings(); }

    @PostMapping("/bookings/{id}/handover")
    public RentalCard handOver(@PathVariable Long id, @RequestBody Handover request) { return staff.handOver(id, request); }

    /** Cash, UPI QR or card machine at the counter, for a booking that is not paid yet. */
    @PostMapping("/bookings/{id}/counter-payment")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void counterPayment(@PathVariable Long id, @RequestBody CounterPayment request) { staff.counterPayment(id, request); }

    /** Walk-in: hold a unit and take payment at the counter in one step. Returns the order id. */
    @PostMapping("/walk-in")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Long> walkIn(@RequestBody WalkIn request) { return Map.of("orderId", staff.walkIn(request)); }

    /** Every payment, newest first. */
    @GetMapping("/transactions")
    public List<TransactionRow> transactions() { return staff.transactions(); }

    /** Every rental of every unit: active ones, then returned ones. */
    @GetMapping("/history")
    public List<ItemRow> history() { return staff.items(); }

    /** id is the active-equipment id from /home. */
    @PostMapping("/rentals/{id}/return")
    public com.dharti360.api.staff.service.ReturnSettlement.Settlement returnUnit(@PathVariable Long id, @RequestBody Return request) { return staff.returnUnit(id, request); }

    @GetMapping("/maintenance")
    public List<MaintenanceRow> maintenance() { return staff.maintenance(); }

    @PostMapping("/maintenance/{id}/done")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void maintenanceDone(@PathVariable Long id) { staff.maintenanceDone(id); }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> error(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode())
                .body(Map.of("message", error.getReason() == null ? "Request failed." : error.getReason()));
    }
}
