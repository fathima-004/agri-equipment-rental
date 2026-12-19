package com.dharti360.api.admin;

import com.dharti360.api.admin.repository.AdminActionRepository;
import com.dharti360.api.admin.service.*;
import com.dharti360.api.admin.view.AdminViews.*;
import com.dharti360.api.login.model.*;
import com.dharti360.api.login.repository.UserRepository;
import com.dharti360.api.login.view.AccountView;
import com.dharti360.api.payment.model.Payment;
import com.dharti360.api.payment.repository.*;
import com.dharti360.api.staff.service.StaffService;
import com.dharti360.api.payment.view.PaymentViews.WalkIn;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:admin-flow-test")
class AdminFlowTest {
    @Autowired UserRepository accounts;
    @Autowired AdminUsers users;
    @Autowired AdminData data;
    @Autowired AdminEquipment equipment;
    @Autowired AdminReports reports;
    @Autowired AdminActionRepository actions;
    @Autowired StaffService staff;
    @Autowired RentalOrderRepository orders;
    @Autowired PaymentRepository payments;
    @Autowired JdbcTemplate jdbc;

    private static LocalDate day(int plus) { return LocalDate.now(ZoneId.of("Asia/Kolkata")).plusDays(plus); }

    private AccountView account(String name, String email, Role role) {
        return AccountView.from(accounts.save(new UserAccount(name, email, "sub-" + email, role)));
    }

    private static int status(Runnable r) {
        try { r.run(); return 200; } catch (ResponseStatusException e) { return e.getStatusCode().value(); }
    }

    @Test
    void adminManagesPeopleButNotHimself() {
        AccountView admin = account("Admin One", "admin.one@gmail.com", Role.ADMIN);
        AccountView otherAdmin = account("Admin Two", "admin.two@gmail.com", Role.ADMIN);
        AccountView staffer = account("Staff One", "staff.one@gmail.com", Role.STAFF);
        AccountView farmer = account("Farmer One", "farmer.one@gmail.com", Role.FARMER);

        users.invite(admin, new Invite("New Staff", "new.staff@gmail.com", "STAFF"));
        assertEquals(409, status(() -> users.invite(admin, new Invite("Again", "new.staff@gmail.com", "STAFF"))));
        assertEquals(400, status(() -> users.invite(admin, new Invite("Farmer", "x@gmail.com", "FARMER"))), "only staff or admin");
        assertTrue(users.list(admin, null, null, null).invitations().stream().anyMatch(i -> i.email().equals("new.staff@gmail.com")));
        users.revokeInvite(admin, "new.staff@gmail.com");

        assertEquals(409, status(() -> users.remove(admin, admin.id())), "not himself");
        assertEquals(409, status(() -> users.remove(admin, farmer.id())), "farmers are suspended, not removed");
        users.remove(admin, staffer.id());
        users.remove(admin, otherAdmin.id());
        assertTrue(users.list(admin, "STAFF", null, null).users().isEmpty());

        assertEquals(400, status(() -> users.ban(admin, farmer.id(), new Ban(""))), "needs a reason");
        assertEquals(409, status(() -> users.ban(admin, admin.id(), new Ban("No reason"))));
        assertEquals("BANNED", users.ban(admin, farmer.id(), new Ban("Fake bookings")).status());
        assertEquals(1, users.list(admin, null, "BANNED", null).users().size());
        assertEquals(409, status(() -> users.ban(admin, farmer.id(), new Ban("Again"))));
        assertEquals("ACTIVE", users.unban(admin, farmer.id()).status());
        assertTrue(users.list(admin, null, null, "farmer one").users().stream().anyMatch(u -> u.id().equals(farmer.id())));

        assertTrue(actions.count() >= 6, "every change is logged");
        var entry = actions.findAll().get(0);
        assertThrows(Exception.class, () -> actions.delete(entry), "the admin log is append-only");
    }

    @Test
    void ordersPaymentsTablesPricesAndReports() {
        AccountView admin = account("Admin Three", "admin.three@gmail.com", Role.ADMIN);
        Long tractorOrder = staff.walkIn(new WalkIn("Tractor", "1001", day(5), "FULL", "CASH", null));
        Long drillOrder = staff.walkIn(new WalkIn("Seed drill", "1002", day(6), "EMI", "UPI_QR", "UTR77"));
        long tractorTotal = orders.findById(tractorOrder).orElseThrow().getTotalPaise();

        // Filters combine: product + farmer, and any order filter can be paired with dates.
        Page tractors = data.orders(Map.of("type", "Tractor"));
        assertFalse(tractors.rows().isEmpty());
        assertTrue(tractors.rows().stream().allMatch(r -> "Tractor".equals(r.get("machine_type"))));
        Page combo = data.orders(Map.of("type", "Tractor", "farmerId", "1001", "from", day(5).toString(), "to", day(5).toString()));
        assertEquals(1, combo.total());
        assertEquals(tractorOrder, ((Number) combo.rows().get(0).get("order_id")).longValue());
        assertEquals(1L, ((Number) combo.summary().get("orders")).longValue());
        assertEquals(0, data.orders(Map.of("type", "Tractor", "farmerId", "1002")).total());
        assertEquals(400, status(() -> data.orders(Map.of("from", "20-12-2026"))));

        Page cash = data.payments(Map.of("status", "SUCCEEDED", "method", "CASH", "farmerId", "1001"));
        assertTrue(cash.rows().stream().allMatch(r -> "CASH".equals(r.get("method"))));
        assertEquals(3, data.payments(Map.of("type", "Seed drill", "farmerId", "1002", "order", drillOrder.toString())).total(), "EMI = 3 rows");
        assertEquals(1, data.payments(Map.of("order", drillOrder.toString(), "status", "SUCCEEDED", "method", "UPI_QR")).total());

        // Every major table can be browsed and filtered; secrets stay hidden; nothing outside the list is reachable.
        var tables = data.tables();
        assertTrue(tables.size() >= 20);
        assertFalse(tables.stream().filter(t -> t.name().equals("payments")).findFirst().orElseThrow().columns().contains("idempotency_key"));
        assertFalse(tables.stream().filter(t -> t.name().equals("user_accounts")).findFirst().orElseThrow().columns().contains("google_subject"));
        assertTrue(data.table("payments", Map.of("status", "succ", "x; DROP TABLE payments", "1")).total() >= 2);
        assertEquals(404, status(() -> data.table("information_schema.tables", Map.of())));
        assertTrue(jdbc.queryForObject("SELECT COUNT(*) FROM payments", Long.class) > 0);

        // A price change affects new orders only; paid orders and their payments keep their amounts.
        List<Long> paymentAmounts = payments.findByOrderIdOrderByInstalmentNo(tractorOrder).stream().map(Payment::getAmountPaise).toList();
        EquipmentRow repriced = equipment.reprice(admin, "Tractor", new PriceChange(120000L, null, "Diesel price rise"));
        assertEquals(120000L * 8, repriced.dayPricePaise());
        assertEquals(1, repriced.priceHistory().size());
        assertEquals(tractorTotal, orders.findById(tractorOrder).orElseThrow().getTotalPaise());
        assertEquals(paymentAmounts, payments.findByOrderIdOrderByInstalmentNo(tractorOrder).stream().map(Payment::getAmountPaise).toList());
        jdbc.update("UPDATE equipment_types SET rate_paise_per_hour = rate_paise_per_hour WHERE type = 'Tractor'");
        Long newOrder = staff.walkIn(new WalkIn("Tractor", "1003", day(7), "FULL", "CASH", null));
        assertEquals(120000L * 8, orders.findById(newOrder).orElseThrow().getTotalPaise());
        assertEquals(400, status(() -> equipment.reprice(admin, "Tractor", new PriceChange(120000L, null, "Same"))));
        assertEquals(400, status(() -> equipment.reprice(admin, "Tractor", new PriceChange(5L, null, "Too low"))));

        // A settled payment can never be written again.
        Payment settled = payments.findByOrderIdOrderByInstalmentNo(tractorOrder).get(0);
        assertEquals(Payment.SUCCEEDED, settled.getStatus());
        settled.reschedule();
        assertThrows(Exception.class, () -> payments.saveAndFlush(settled));

        // New product with its own units; detail rows are created for each unit.
        EquipmentRow rotavator = equipment.create(admin, new NewType("Rotavator", "रोटावेटर", "Tills and levels the seedbed in one pass.",
                "42 blades · 1.8 m", 30000L, 100000L, false, null, "RV", 2));
        assertEquals(List.of("RV1", "RV2"), rotavator.units().stream().map(UnitRow::id).toList());
        assertEquals(409, status(() -> equipment.create(admin, new NewType("rotavator", "x", "Duplicate type here", "x x", 30000L, 0L, false, null, "RO", 1))));
        assertEquals(3, equipment.addUnits(admin, "Rotavator", new NewUnits(1)).units().size());
        assertEquals(3L, jdbc.queryForObject("SELECT COUNT(*) FROM non_operator_equipment WHERE equipment_type = 'Rotavator'", Long.class));

        // Reports come straight from the source tables.
        var r = AdminReports.range(day(-1).toString(), day(30).toString());
        var business = reports.business(r);
        assertTrue(((Number) business.get("bookedValuePaise")).longValue() >= tractorTotal);
        assertEquals(equipment.list().size(), ((List<?>) business.get("products")).size());
        var insight = reports.insight("Tractor", r);
        assertEquals(8, ((List<?>) insight.get("byUnit")).size());
        assertTrue(((Number) insight.get("orders")).longValue() >= 2);
        assertEquals(404, status(() -> reports.insight("Spaceship", r)));
    }
}
