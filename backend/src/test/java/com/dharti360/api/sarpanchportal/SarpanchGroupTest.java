package com.dharti360.api.sarpanchportal;

import com.dharti360.api.farmer.service.FarmerService;
import com.dharti360.api.farmer.view.FarmerProfileInput;
import com.dharti360.api.farmerportal.service.Availability;
import com.dharti360.api.farmerportal.service.FarmerPortalService;
import com.dharti360.api.login.model.*;
import com.dharti360.api.login.repository.UserRepository;
import com.dharti360.api.login.view.AccountView;
import com.dharti360.api.payment.repository.RentalOrderRepository;
import com.dharti360.api.payment.service.PaymentService;
import com.dharti360.api.profile.view.ContactInput;
import com.dharti360.api.sarpanch.service.SarpanchService;
import com.dharti360.api.sarpanch.view.SarpanchProfileInput;
import com.dharti360.api.sarpanchportal.service.SarpanchPortalService;
import com.dharti360.api.sarpanchportal.view.GroupViews.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:sarpanch-group-test")
class SarpanchGroupTest {
    @Autowired UserRepository accounts;
    @Autowired SarpanchService sarpanchProfiles;
    @Autowired FarmerService farmerProfiles;
    @Autowired SarpanchPortalService portal;
    @Autowired FarmerPortalService farmerPortal;
    @Autowired PaymentService payments;
    @Autowired RentalOrderRepository orders;
    @Autowired JdbcTemplate jdbc;

    private AccountView sarpanch(String name, String email) {
        AccountView a = AccountView.from(accounts.save(new UserAccount(name, email, "sub-" + email, Role.SARPANCH)));
        sarpanchProfiles.create(a.id(), new SarpanchProfileInput(
                new ContactInput("9812300000", "Rampur", "Indore", "Madhya Pradesh", "453001", "hi"), "Rampur Gram Panchayat"));
        return a;
    }

    private static int status(Runnable r) {
        try { r.run(); return 200; } catch (ResponseStatusException e) { return e.getStatusCode().value(); }
    }

    @Test
    void sarpanchBuildsAGroupAndBooksManyMachinesForOneDay() {
        AccountView sarpanch = sarpanch("Sarpanch Ji", "sarpanch.ji@gmail.com");
        AccountView other = sarpanch("Other Sarpanch", "other.sarpanch@gmail.com");
        AccountView appFarmer = AccountView.from(accounts.save(new UserAccount("Leela Bai", "leela.bai@gmail.com", "sub-leela", Role.FARMER)));
        farmerProfiles.create(appFarmer.id(), new FarmerProfileInput("9876500001", "Rampur", "Indore", "Madhya Pradesh", "453001", "hi", new BigDecimal("2.00")));

        // Pick existing farmers from the register.
        List<Found> found = portal.search(sarpanch, "ramesh");
        assertTrue(found.stream().anyMatch(f -> f.id().equals("1001") && f.phone().startsWith("••")), "phones are masked in search");
        portal.addExisting(sarpanch, new AddMember("1001"));
        portal.addExisting(sarpanch, new AddMember("1002"));
        assertEquals(404, status(() -> portal.addExisting(sarpanch, new AddMember("9999"))));
        assertEquals(400, status(() -> portal.search(sarpanch, "a")));

        // Add new farmers: a number already on file never creates a second farmer.
        assertEquals(409, status(() -> portal.addNew(sarpanch, new NewFarmer("Mohan V", null, "9000000003", "Depalpur"))));
        assertEquals(400, status(() -> portal.addNew(sarpanch, new NewFarmer("Bad Phone", null, "12345", "Rampur"))));
        List<Member> members = portal.addNew(sarpanch, new NewFarmer("Gopal Das", "गोपाल दास", "91234 56780", "Rampur"));
        Member gopal = members.stream().filter(m -> m.name().equals("Gopal Das")).findFirst().orElseThrow();
        assertTrue(Integer.parseInt(gopal.id()) > 1005, "a numeric id the phone line can use");
        assertEquals("9123456780", gopal.phone(), "the sarpanch sees the number he typed");
        assertTrue(gopal.addedByMe());
        // An app farmer is linked, not copied: their details stay in their profile only.
        members = portal.addNew(sarpanch, new NewFarmer("Leela", null, "9876500001", "Rampur"));
        Member leela = members.stream().filter(Member::appUser).findFirst().orElseThrow();
        assertEquals("Leela Bai", leela.name());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM temp_farmers WHERE id = ? AND phone IS NOT NULL", Integer.class, leela.id()));
        assertEquals(4, portal.home(sarpanch).members().size());

        var day = Availability.today().plusDays(12);
        long tractor = payments.dayPrice("Tractor"), drill = payments.dayPrice("Seed drill");
        int before = (int) orders.count();

        // Rules: farmers must be in the group, and one farmer cannot get two of the same machine on one day.
        assertEquals(400, status(() -> portal.book(sarpanch, new GroupRequest(day, "FULL", List.of(new Item("1005", "Tractor"))), null)));
        assertEquals(400, status(() -> portal.book(sarpanch, new GroupRequest(day, "FULL",
                List.of(new Item("1001", "Tractor"), new Item("1001", "Tractor"))), null)));
        // All or nothing: 3 harvesters asked, only 2 exist.
        assertEquals(409, status(() -> portal.book(sarpanch, new GroupRequest(day, "FULL", List.of(new Item("1001", "Harvester"),
                new Item("1002", "Harvester"), new Item(gopal.id(), "Harvester"))), null)));
        assertEquals(before, orders.count(), "nothing was booked");

        // Many machines on the same day, several for one farmer, at the group rate.
        GroupRequest request = new GroupRequest(day, "FULL", List.of(new Item("1001", "Tractor"), new Item("1001", "Seed drill"),
                new Item("1002", "Tractor"), new Item(gopal.id(), "Tractor"), new Item(leela.id(), "Seed drill")));
        Group group = portal.book(sarpanch, request, "group-key-0001");
        assertEquals(5, group.orders().size());
        assertEquals(10, group.discountPercent());
        assertEquals(3 * (tractor - tractor / 10) + 2 * (drill - drill / 10), group.totalPaise());
        assertEquals(group.totalPaise(), group.dueNowPaise());
        assertEquals(3, group.orders().stream().filter(o -> o.type().equals("Tractor")).map(GroupOrder::machineId).distinct().count(),
                "three different tractors");
        assertEquals(group.id(), portal.book(sarpanch, request, "group-key-0001").id(), "a retried request books nothing twice");
        assertEquals(before + 5, orders.count());

        // Only this sarpanch can pay for it.
        var order = orders.findById(group.orders().get(0).orderId()).orElseThrow();
        assertTrue(portal.ownsOrder(sarpanch, order));
        assertFalse(portal.ownsOrder(other, order));
        assertEquals(404, status(() -> portal.checkout(other, group.id())));

        var checkouts = portal.checkout(sarpanch, group.id());
        assertEquals(5, checkouts.size());
        checkouts.forEach(c -> payments.simulateSandbox(c.paymentId(), true));
        Group paid = portal.groups(sarpanch).get(0);
        assertEquals("CONFIRMED", paid.status());
        assertEquals(0, paid.dueNowPaise());

        // Each farmer owns their order: the app farmer sees the seed drill the sarpanch booked for her.
        assertTrue(farmerPortal.history(appFarmer).orders().stream()
                .anyMatch(o -> o.machineType().equals("Seed drill") && o.rentalDay().equals(day)));
        // Small group: no group rate.
        Group small = portal.book(sarpanch, new GroupRequest(day.plusDays(1), "EMI", List.of(new Item("1002", "Seed drill"))), null);
        assertEquals(0, small.discountPercent());
        assertEquals(drill, small.totalPaise());
    }
}
