package com.dharti360.api.staff.service;

import com.dharti360.api.staff.model.*;
import com.dharti360.api.staff.repository.*;
import com.dharti360.api.tempdata.repository.TempFarmerRepository;
import com.dharti360.api.tempdata.service.TempDemoSeeder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import java.time.*;

/**
 * Demo state for the staff view: five units out in the field at different stages (one overdue)
 * and three units in maintenance. Runs once, after the temp fleet exists, only when both tables are empty.
 */
@Component
public class StaffDemoSeeder {
    private final TempDemoSeeder fleetSeeder;
    private final TempFarmerRepository farmers;
    private final RentalRepository rentals;
    private final MaintenanceRepository maintenance;
    private final boolean enabled;

    public StaffDemoSeeder(TempDemoSeeder fleetSeeder, TempFarmerRepository farmers, RentalRepository rentals,
                           MaintenanceRepository maintenance, @Value("${dharti.temp.seed:true}") boolean enabled) {
        this.fleetSeeder = fleetSeeder; this.farmers = farmers; this.rentals = rentals;
        this.maintenance = maintenance; this.enabled = enabled;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void seed() {
        if (!enabled) return;
        fleetSeeder.seed();   // does nothing if the fleet is already there
        if (rentals.count() > 0 || maintenance.count() > 0) return;
        Instant now = Instant.now();
        out("T2", "1004", now.minus(Duration.ofHours(10)), now.minus(Duration.ofMinutes(40)));
        out("T1", "1001", now.minus(Duration.ofHours(6)), now.plus(Duration.ofMinutes(50)));
        out("T4", "1003", now.minus(Duration.ofHours(2)), now.plus(Duration.ofHours(2)));
        out("SD1", "1002", now.minus(Duration.ofHours(3)), now.plus(Duration.ofHours(5)));
        out("SR1", "1005", now.minus(Duration.ofMinutes(45)), now.plus(Duration.ofHours(7)));
        maintenance.save(new MaintenanceTask("T7", "Hydraulic oil leak at the lift arm", "HIGH", "RETURN_CHECK", now.minus(Duration.ofHours(5))));
        maintenance.save(new MaintenanceTask("SD5", "Two seed tubes blocked with black soil", "MEDIUM", "RETURN_CHECK", now.minus(Duration.ofHours(20))));
        maintenance.save(new MaintenanceTask("T8", "250-hour service due (engine oil, filters)", "LOW", "SERVICE_DUE", now.minus(Duration.ofDays(1))));
    }

    private void out(String unit, String farmerId, Instant start, Instant due) {
        var farmer = farmers.findById(farmerId).orElseThrow();
        rentals.save(new Rental(unit, null, farmer.getName(), farmer.getPhone(), farmer.getVillage(), start, due, null));
    }
}
