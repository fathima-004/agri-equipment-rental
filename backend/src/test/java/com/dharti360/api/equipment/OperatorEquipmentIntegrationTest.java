package com.dharti360.api.equipment;

import com.dharti360.api.equipment.model.EquipmentCondition;
import com.dharti360.api.equipment.model.EquipmentCategory;
import com.dharti360.api.equipment.service.NonOperatorEquipmentService;
import com.dharti360.api.equipment.view.NonOperatorEquipmentDetails;
import java.util.HashSet;
import com.dharti360.api.equipment.model.FuelType;
import com.dharti360.api.equipment.service.OperatorEquipmentService;
import com.dharti360.api.equipment.view.EquipmentDetails;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.time.LocalDate;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:operator-equipment-test",
        "dharti.temp.seed=true"
})
class OperatorEquipmentIntegrationTest {
    @Autowired OperatorEquipmentService equipment;
    @Autowired NonOperatorEquipmentService attachments;

    @Test
    void tracksEachSelfPropelledUnitOnceAndValidatesVehicleDetails() {
        var fleet = equipment.list();
        assertEquals(10, fleet.size());
        assertEquals(8, fleet.stream().filter(unit -> unit.equipmentType().equals("Tractor")).count());
        assertEquals(2, fleet.stream().filter(unit -> unit.equipmentType().equals("Harvester")).count());
        assertEquals(10, fleet.stream().map(unit -> unit.serialId()).distinct().count());
        var first = fleet.getFirst();
        assertEquals(EquipmentCondition.UNKNOWN, first.details().conditionStatus());
        assertNull(first.details().registrationNumber());

        equipment.syncFleet();
        assertEquals(10, equipment.list().size());

        var saved = equipment.update(first.serialId(), details("MH 12 AB 1234", new BigDecimal("124.50"), 1));
        assertEquals("MH12AB1234", saved.details().registrationNumber());
        assertEquals(new BigDecimal("124.50"), saved.details().odometerKm());
        assertEquals(new BigDecimal("5.25"), saved.details().engineHours());
        assertEquals(new BigDecimal("3.50"), saved.details().hoursUsed());
        assertEquals(EquipmentCondition.GOOD, equipment.get(first.serialId()).details().conditionStatus());

        assertThrows(ResponseStatusException.class, () ->
                equipment.update(fleet.get(1).serialId(), details("MH12AB1234", BigDecimal.ZERO, 2)));
        assertThrows(ResponseStatusException.class, () ->
                equipment.update(first.serialId(), details("MH12AB1234", new BigDecimal("-1"), 1)));
        equipment.syncFleet();
        assertEquals("MH12AB1234", equipment.get(first.serialId()).details().registrationNumber());
    }

    @Test
    void attachmentsHaveUniqueSerialsAndSeparateConditionAndUsage() {
        // Small tools (sprayers, pumps) are non-operator units too, but not attachments.
        var fleet = attachments.list().stream().filter(unit -> !unit.equipmentType().equals("Battery sprayer") && !unit.equipmentType().equals("Water pump")).toList();
        assertEquals(7, fleet.size());
        assertEquals(5, fleet.stream().filter(unit -> unit.equipmentType().equals("Seed drill")).count());
        assertEquals(2, fleet.stream().filter(unit -> unit.equipmentType().equals("Straw reaper")).count());
        assertTrue(fleet.stream().allMatch(unit -> unit.details().equipmentCategory() == EquipmentCategory.ATTACHMENT));
        var serials = new HashSet<Long>();
        equipment.list().forEach(unit -> assertTrue(serials.add(unit.serialId())));
        fleet.forEach(unit -> assertTrue(serials.add(unit.serialId())));
        assertEquals(17, serials.size());

        var unit = fleet.getFirst();
        var details = new NonOperatorEquipmentDetails(EquipmentCategory.ATTACHMENT, "ATT-123", "Demo manufacturer",
                "Demo model", 2020, EquipmentCondition.GOOD, "Checked visually", "9 rows", "Tractor 45 HP",
                new BigDecimal("12.75"), LocalDate.of(2025, 1, 1), LocalDate.of(2026, 1, 1), null);
        var updated = attachments.update(unit.serialId(), details);
        assertEquals("ATT-123", updated.details().manufacturerSerial());
        assertEquals(new BigDecimal("12.75"), updated.details().hoursUsed());
        assertEquals(EquipmentCondition.GOOD, updated.details().conditionStatus());
        assertThrows(ResponseStatusException.class, () -> attachments.update(fleet.get(1).serialId(), details));
        attachments.syncFleet();
        assertEquals(13, attachments.list().size()); // 7 attachments + 6 small tools
        assertEquals("ATT-123", attachments.get(unit.serialId()).details().manufacturerSerial());
    }
    private EquipmentDetails details(String registration, BigDecimal odometer, int identity) {
        return new EquipmentDetails("SERIAL-DEMO-" + identity, registration, "CHASSIS-DEMO-" + identity, "Demo manufacturer",
                "Demo model", 2020, EquipmentCondition.GOOD, "Test inspection", odometer,
                new BigDecimal("5.25"), new BigDecimal("3.50"), FuelType.DIESEL, new BigDecimal("8.50"),
                new BigDecimal("3.25"), LocalDate.of(2025, 1, 1), LocalDate.of(2026, 1, 1), null);
    }
}
