package com.dharti360.api.tempdata.service;

import com.dharti360.api.tempdata.model.*;
import com.dharti360.api.tempdata.repository.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * TEMPORARY demo data: the Dharti fleet (8 tractors, 5 seed drills, 2 harvesters, 2 straw reapers),
 * five farmers and some bookings. Both harvesters are busy for the next 10 days, so a harvester call
 * shows the "date full, try another date, which month?" path. Runs only when the tables are empty.
 */
@Component
public class TempDemoSeeder {
    private final TempFarmerRepository farmers;
    private final TempMachineRepository machines;
    private final TempBookingRepository bookings;
    private final boolean enabled;

    public TempDemoSeeder(TempFarmerRepository farmers, TempMachineRepository machines, TempBookingRepository bookings,
                          @Value("${dharti.temp.seed:true}") boolean enabled) {
        this.farmers = farmers;
        this.machines = machines;
        this.bookings = bookings;
        this.enabled = enabled;
    }

    @Order(10)
    @EventListener(ApplicationReadyEvent.class)
    public void seed() {
        if (!enabled || machines.count() > 0) return;
        String[][] fleet = {{"T", "Tractor", "8"}, {"SD", "Seed drill", "5"}, {"H", "Harvester", "2"}, {"SR", "Straw reaper", "2"}, {"BS", "Battery sprayer", "4"}, {"WP", "Water pump", "2"}};
        for (String[] f : fleet) {
            for (int i = 1; i <= Integer.parseInt(f[2]); i++) machines.save(new TempMachine(f[0] + i, f[1]));
        }
        farmers.save(new TempFarmer("1001", "Ramesh Patel", "रमेश पटेल", "9000000001", "Rampur"));
        farmers.save(new TempFarmer("1002", "Sunita Yadav", "सुनीता यादव", "9000000002", "Sanwer"));
        farmers.save(new TempFarmer("1003", "Mohan Verma", "मोहन वर्मा", "9000000003", "Depalpur"));
        farmers.save(new TempFarmer("1004", "Kavita Chouhan", "कविता चौहान", "9000000004", "Mhow"));
        farmers.save(new TempFarmer("1005", "Arjun Singh", "अर्जुन सिंह", "9000000005", "Rampur"));
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        for (int d = 0; d < 10; d++) {
            bookings.save(new TempBooking(d % 2 == 0 ? "1003" : "1004", "H1", today.plusDays(d), "BOOKED", "SEED"));
            bookings.save(new TempBooking("1005", "H2", today.plusDays(d), "BOOKED", "SEED"));
        }
        for (int t = 1; t <= 8; t++) bookings.save(new TempBooking("1002", "T" + t, today.plusDays(3), "BOOKED", "SEED"));
        bookings.save(new TempBooking("1001", "SD2", today.plusDays(2), "CONFIRMED", "SEED"));
    }
}
