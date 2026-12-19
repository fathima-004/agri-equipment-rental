package com.dharti360.api.farmerportal;

import com.dharti360.api.call.repository.*;
import com.dharti360.api.farmer.view.FarmerProfileInput;
import com.dharti360.api.farmerportal.service.*;
import com.dharti360.api.farmerportal.view.PortalViews.*;
import com.dharti360.api.payment.service.PaymentService;
import com.dharti360.api.payment.view.PaymentViews.*;
import com.dharti360.api.login.model.*;
import com.dharti360.api.login.service.LoginService;
import com.dharti360.api.staff.service.StaffService;
import com.dharti360.api.tempdata.model.*;
import com.dharti360.api.tempdata.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:farmer-portal-test")
class FarmerPortalTest {
    @Autowired BookingDesk desk;
    @Autowired FarmerPortalService portal;
    @Autowired LoginService login;
    @Autowired StaffService staff;
    @Autowired PaymentService payments;
    @Autowired TempFarmerRepository tempFarmers;
    @Autowired TempBookingRepository bookings;
    @Autowired ComplaintRepository complaints;
    @Autowired CallbackRepository callbacks;

    private static LocalDate today() { return LocalDate.now(ZoneId.of("Asia/Kolkata")); }

    @Test
    void twelveFarmersRaceForTwoStrawReapersAndOnlyTwoWin() throws Exception {
        LocalDate day = today().plusDays(5);
        List<String> farmers = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            String id = "RACE" + i;
            tempFarmers.save(new TempFarmer(id, "Racer " + i, "Racer " + i, "90000001" + String.format("%02d", i), "Rampur"));
            farmers.add(id);
        }
        ExecutorService pool = Executors.newFixedThreadPool(12);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger won = new AtomicInteger(), full = new AtomicInteger();
        List<Future<?>> jobs = new ArrayList<>();
        for (String farmer : farmers) {
            jobs.add(pool.submit(() -> {
                start.await();
                try { desk.reserve(farmer, "Straw reaper", day, "APP", r -> r); won.incrementAndGet(); }
                catch (ResponseStatusException e) { if (e.getStatusCode().value() == 409) full.incrementAndGet(); else throw e; }
                return null;
            }));
        }
        start.countDown();
        for (Future<?> job : jobs) job.get(30, TimeUnit.SECONDS);
        pool.shutdown();
        assertEquals(2, won.get(), "only two straw reapers exist");
        assertEquals(10, full.get());
        List<String> units = bookings.findAll().stream().filter(b -> b.getDay().equals(day) && b.getMachineId().startsWith("SR"))
                .map(TempBooking::getMachineId).sorted().toList();
        assertEquals(List.of("SR1", "SR2"), units, "each unit booked once");
    }

    @Test
    void phoneBookingOutsideTheLockIsRespected() {
        LocalDate day = today().plusDays(6);
        bookings.saveAndFlush(new TempBooking("1001", "SR1", day, "BOOKED", "CALL"));
        assertEquals("SR2", desk.reserve("1002", "Straw reaper", day, "APP", r -> r).machineId());
        var none = assertThrows(ResponseStatusException.class, () -> desk.reserve("1003", "Straw reaper", day, "APP", r -> r));
        assertEquals(409, none.getStatusCode().value());
    }

    @Test
    void farmerBooksSeesHistoryAndComplaintReachesStaff() {
        var profile = new GoogleProfile("sub-portal", "portal.farmer@gmail.com", "Geeta Bai");
        var details = new FarmerProfileInput("9876501234", "Sanwer", "Indore", "Madhya Pradesh", "453551", "hi", new BigDecimal("3.00"));
        var account = login.register("Geeta Bai", Role.FARMER, profile, details, null, null);

        Home before = portal.home(account);
        assertTrue(before.profileComplete());
        assertTrue(before.upcoming().isEmpty());
        Machine drills = before.machines().stream().filter(m -> m.type().equals("Seed drill")).findFirst().orElseThrow();
        assertEquals(50000L * 8, drills.dayPricePaise());

        LocalDate day = today().plusDays(1);
        CheckoutView checkout = portal.book(account, new BookingRequest("Seed drill", day, "emi"), "tap-0001");
        assertEquals("PENDING", checkout.status());
        assertEquals("SANDBOX", checkout.provider());
        assertEquals(1, checkout.instalmentNo());
        assertEquals(3, checkout.instalments());
        assertNotNull(checkout.providerOrderId());
        assertEquals(checkout.paymentId(), portal.book(account, new BookingRequest("Seed drill", day, "EMI"), "tap-0001").paymentId(),
                "same Idempotency-Key, same payment");
        assertThrows(ResponseStatusException.class, () -> portal.book(account, new BookingRequest("Seed drill", day, "FULL"), "tap-0002"),
                "same machine type, same day, twice");
        assertEquals("AWAITING_PAYMENT", portal.home(account).upcoming().get(0).status());

        CheckoutView paid = payments.simulateSandbox(checkout.paymentId(), true);
        assertEquals("SUCCEEDED", paid.status());
        assertEquals("PAID", paid.orderStatus());
        MyMachine mine = portal.home(account).upcoming().get(0);
        assertEquals("PAID", mine.status());
        assertNotNull(mine.activeId(), "comes from active_equipment");

        OrderRow order = portal.history(account).orders().get(0);
        assertEquals(400000L, order.totalPaise());
        assertEquals(order.totalPaise(), order.instalments().stream().mapToLong(InstalmentRow::amountPaise).sum());
        assertEquals(order.instalments().get(0).amountPaise(), order.paidPaise());
        assertTrue(order.events().stream().anyMatch(e -> e.status().equals("PAID")));
        assertNotNull(order.nextPaymentId(), "instalment 2 is still due");
        assertEquals(3, portal.transactions(account).size());
        assertTrue(staff.bookings().stream().anyMatch(b -> b.id().equals(order.bookingId()) && b.paymentState().equals("PAID")));

        // Second instalment can be paid later through the same checkout.
        CheckoutView second = payments.startCheckout(order.nextPaymentId());
        assertEquals(2, second.instalmentNo());
        assertEquals("SUCCEEDED", payments.simulateSandbox(order.nextPaymentId(), true).status());

        ComplaintRow complaint = portal.complain(account, new ComplaintRequest("BREAKDOWN", order.machineId(), "Seed tube came loose after one hour"));
        var stored = complaints.findById(complaint.id()).orElseThrow();
        assertEquals("APP", stored.getSource());
        assertEquals("Seed tube came loose after one hour", stored.getDescription());
        assertEquals("9876501234", stored.getPhone());
        assertTrue(callbacks.findTop100ByStatusOrderByCreatedAtAsc("OPEN").stream()
                .anyMatch(c -> complaint.id().equals(c.getComplaintId()) && c.getReason().equals("COMPLAINT")));
        assertEquals(1, portal.complaints(account).size());
        assertThrows(ResponseStatusException.class, () -> portal.complain(account, new ComplaintRequest("NOPE", null, "whatever text")));
    }
}
