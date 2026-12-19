package com.dharti360.api.staff;

import com.dharti360.api.staff.service.StaffService;
import com.dharti360.api.staff.view.StaffViews.*;
import com.dharti360.api.tempdata.model.TempBooking;
import com.dharti360.api.tempdata.repository.TempBookingRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.web.server.ResponseStatusException;
import java.net.URI;
import java.net.http.*;
import java.time.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:staff-flow-test"
})
class StaffFlowTest {
    @LocalServerPort int port;
    @Autowired StaffService staff;
    @Autowired TempBookingRepository bookings;

    @Test
    void staffEndpointsNeedASignIn() throws Exception {
        var response = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/staff/home")).build(),
                HttpResponse.BodyHandlers.discarding());
        assertEquals(401, response.statusCode());
    }

    @Test
    void homeBookingHandoverReturnAndMaintenance() {
        StaffHome home = staff.home();
        assertEquals(5, home.rentedOut().size());
        assertTrue(home.rentedOut().get(0).overdue(), "overdue unit is on top");
        for (int i = 1; i < home.rentedOut().size(); i++) {
            assertTrue(home.rentedOut().get(i - 1).progress() >= home.rentedOut().get(i).progress());
        }
        InventoryItem tractors = home.inventory().stream().filter(i -> i.type().equals("Tractor")).findFirst().orElseThrow();
        assertEquals(8, tractors.total());
        assertEquals(3, tractors.out());
        assertEquals(2, tractors.maintenance());
        assertEquals(3, tractors.free());
        InventoryItem harvesters = home.inventory().stream().filter(i -> i.type().equals("Harvester")).findFirst().orElseThrow();
        assertEquals(0, harvesters.free(), "both harvesters are booked today");

        // A harvester booked for today is collected: wrong QR is refused, right QR hands it over.
        BookingRow today = staff.bookings().stream()
                .filter(b -> b.machineId().equals("H1") && b.day().equals(LocalDate.now(ZoneId.of("Asia/Kolkata"))))
                .findFirst().orElseThrow();
        assertNull(today.blockedReason());
        var wrong = assertThrows(ResponseStatusException.class, () -> staff.handOver(today.id(), new Handover("DHARTI:H2", null, 6)));
        assertEquals(409, wrong.getStatusCode().value());
        RentalCard card = staff.handOver(today.id(), new Handover("DHARTI:H1", null, 6));
        assertEquals("H1", card.machineId());
        assertEquals("ON_THE_WAY", bookings.findById(today.id()).map(TempBooking::getStatus).orElseThrow());
        assertThrows(ResponseStatusException.class, () -> staff.handOver(today.id(), new Handover("H1", null, 6)));
        assertTrue(staff.bookings().stream().noneMatch(b -> b.id().equals(today.id())));

        // Return with a problem: the unit goes to maintenance, then back to free when fixed.
        staff.returnUnit(card.id(), new Return("h1", null, "Cutter bar bent"));
        assertEquals("DONE", bookings.findById(today.id()).map(TempBooking::getStatus).orElseThrow());
        MaintenanceRow task = staff.maintenance().stream().filter(t -> t.machineId().equals("H1")).findFirst().orElseThrow();
        assertEquals("OPEN", task.status());
        assertEquals("MAINTENANCE", unitState("Harvester", "H1"));
        staff.maintenanceDone(task.id());
        assertEquals("FREE", unitState("Harvester", "H1"));
    }

    private String unitState(String type, String unit) {
        return staff.home().inventory().stream().filter(i -> i.type().equals(type)).findFirst().orElseThrow()
                .units().stream().filter(u -> u.id().equals(unit)).findFirst().orElseThrow().state();
    }
}
