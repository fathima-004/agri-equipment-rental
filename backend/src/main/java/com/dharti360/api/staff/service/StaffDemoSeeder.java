package com.dharti360.api.staff.service;

import com.dharti360.api.payment.model.*;
import com.dharti360.api.payment.repository.*;
import com.dharti360.api.payment.service.*;
import com.dharti360.api.staff.model.MaintenanceTask;
import com.dharti360.api.staff.repository.MaintenanceRepository;
import com.dharti360.api.tempdata.model.TempBooking;
import com.dharti360.api.tempdata.repository.TempBookingRepository;
import com.dharti360.api.tempdata.service.TempDemoSeeder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.*;

/**
 * Demo state for the staff view: five units out in the field at different stages (one overdue), each paid at the
 * counter so it has an order, a payment and an active-equipment row; and three units in maintenance.
 * Runs once, after the temp fleet exists, only when nothing is active, returned or in maintenance yet.
 */
@Component
public class StaffDemoSeeder {
    private final TempDemoSeeder fleetSeeder;
    private final TempBookingRepository bookings;
    private final ActiveEquipmentRepository active;
    private final EquipmentHistoryRepository history;
    private final MaintenanceRepository maintenance;
    private final PaymentService payments;
    private final RentalLedger ledger;
    private final TransactionTemplate tx;
    private final boolean enabled;

    public StaffDemoSeeder(TempDemoSeeder fleetSeeder, TempBookingRepository bookings, ActiveEquipmentRepository active,
                           EquipmentHistoryRepository history, MaintenanceRepository maintenance, PaymentService payments,
                           RentalLedger ledger, PlatformTransactionManager transactions,
                           @Value("${dharti.temp.seed:true}") boolean enabled) {
        this.fleetSeeder = fleetSeeder; this.bookings = bookings; this.active = active; this.history = history;
        this.maintenance = maintenance; this.payments = payments; this.ledger = ledger;
        this.tx = new TransactionTemplate(transactions); this.enabled = enabled;
    }

    @Order(15)
    @EventListener(ApplicationReadyEvent.class)
    public void seed() {
        if (!enabled) return;
        fleetSeeder.seed();   // does nothing if the fleet is already there
        if (active.count() > 0 || history.count() > 0 || maintenance.count() > 0) return;
        Instant now = Instant.now();
        out("T2", "Tractor", "1004", "CASH", now.minus(Duration.ofHours(10)), now.minus(Duration.ofMinutes(40)));
        out("T1", "Tractor", "1001", "UPI_QR", now.minus(Duration.ofHours(6)), now.plus(Duration.ofMinutes(50)));
        out("T4", "Tractor", "1003", "CASH", now.minus(Duration.ofHours(2)), now.plus(Duration.ofHours(2)));
        out("SD1", "Seed drill", "1002", "CARD_POS", now.minus(Duration.ofHours(3)), now.plus(Duration.ofHours(5)));
        out("SR1", "Straw reaper", "1005", "UPI_QR", now.minus(Duration.ofMinutes(45)), now.plus(Duration.ofHours(7)));
        maintenance.save(new MaintenanceTask("T7", "Hydraulic oil leak at the lift arm", "HIGH", "RETURN_CHECK", now.minus(Duration.ofHours(5))));
        maintenance.save(new MaintenanceTask("SD5", "Two seed tubes blocked with black soil", "MEDIUM", "RETURN_CHECK", now.minus(Duration.ofHours(20))));
        maintenance.save(new MaintenanceTask("T8", "250-hour service due (engine oil, filters)", "LOW", "SERVICE_DUE", now.minus(Duration.ofDays(1))));
    }

    /** A counter booking for today, paid, then handed over at `start`. */
    private void out(String unit, String type, String farmerId, String method, Instant start, Instant due) {
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        Long activeId = tx.execute(status -> {
            TempBooking booking = bookings.saveAndFlush(new TempBooking(farmerId, unit, today, "BOOKED", "COUNTER"));
            RentalOrder order = payments.openOrder(booking.getId(), farmerId, unit, type, today, "FULL", "COUNTER", null);
            payments.settleAtCounter(order, method, null);
            return active.findByBookingId(booking.getId()).orElseThrow().getId();
        });
        ledger.handOut(activeId, start, due, null);
    }
}
