package com.dharti360.api.tempdata.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;

/**
 * Demo history for the reports: six months of past bookings that follow the crop calendar (sowing in June–July,
 * spraying in August, harvest in October and March), finished operator jobs with meter, acres, diesel and a confirmed bill,
 * repair bills, the monsoon rain, more farmers, and operator leave in the coming days. Runs once, on demo data only.
 */
@Component
public class DemoHistorySeeder {
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final String[][] FARMERS = {
            {"1006", "Gopal Sharma", "गोपाल शर्मा", "9826100006", "Rampur"}, {"1007", "Lakshmi Bai", "लक्ष्मी बाई", "9826100007", "Sanwer"},
            {"1008", "Harish Patidar", "हरीश पाटीदार", "9826100008", "Depalpur"}, {"1009", "Kamla Devi", "कमला देवी", "9826100009", "Mhow"},
            {"1010", "Bharat Singh", "भरत सिंह", "9826100010", "Rampur"}, {"1011", "Sunil Choudhary", "सुनील चौधरी", "9826100011", "Hatod"},
            {"1012", "Rekha Malviya", "रेखा मालवीय", "9826100012", "Sanwer"}, {"1013", "Prakash Jat", "प्रकाश जाट", "9826100013", "Depalpur"},
            {"1014", "Manoj Thakur", "मनोज ठाकुर", "9826100014", "Hatod"}, {"1015", "Savitri Yadav", "सावित्री यादव", "9826100015", "Mhow"},
            {"1016", "Ramprasad Meena", "रामप्रसाद मीणा", "9826100016", "Rampur"}, {"1017", "Anita Patel", "अनीता पटेल", "9826100017", "Sanwer"},
            {"1018", "Vijay Solanki", "विजय सोलंकी", "9826100018", "Depalpur"}, {"1019", "Shanti Gurjar", "शांति गुर्जर", "9826100019", "Hatod"},
            {"1020", "Devendra Rathore", "देवेंद्र राठौर", "9826100020", "Mhow"}};
    /** Share of units booked on a day, by month and machine type: what the fields need then. */
    private static final Map<String, double[]> DEMAND = Map.of(
            //                 Jan  Feb  Mar  Apr  May  Jun  Jul  Aug  Sep  Oct  Nov  Dec
            "Tractor",        new double[]{.15, .10, .30, .35, .45, .80, .55, .20, .20, .60, .65, .20},
            "Seed drill",     new double[]{.00, .00, .00, .00, .00, .75, .45, .00, .00, .05, .70, .10},
            "Harvester",      new double[]{.00, .10, .85, .60, .00, .00, .00, .00, .15, .80, .20, .00},
            "Straw reaper",   new double[]{.00, .00, .55, .60, .10, .00, .00, .00, .00, .45, .30, .00},
            "Battery sprayer", new double[]{.30, .35, .05, .00, .00, .05, .40, .90, .70, .05, .05, .25},
            "Water pump",     new double[]{.55, .45, .10, .05, .10, .10, .05, .30, .20, .05, .45, .55});
    private static final Map<String, Long> ACRE_PAISE = Map.of("Seed drill", 90000L, "Harvester", 200000L);
    private static final String[][] REPAIRS = {
            {"Hydraulic seal replaced", "Sharma Motors, Sanwer: seal ₹850, oil 2 L ₹600, labour ₹400", "185000"},
            {"Rotavator blades changed", "Patidar Agro Works: 12 blades ₹3,600, labour ₹500", "410000"},
            {"Harvester belt snapped", "Punjab Combine Spares, Indore: main belt ₹6,800, labour ₹1,200", "800000"},
            {"Seed tubes cleaned, 2 replaced", "Malwa Krishi Yantra: tubes ₹700, labour ₹300", "100000"},
            {"250-hour service", "Mahindra service centre: oil, 3 filters ₹4,200", "420000"},
            {"Sprayer pump motor", "Local electrician: motor rewinding ₹650", "65000"},
            {"Puncture and tube", "Tyre shop, Depalpur: tube ₹450, labour ₹100", "55000"}};

    private final JdbcTemplate db;
    private final boolean enabled;

    public DemoHistorySeeder(JdbcTemplate db, @Value("${dharti.temp.seed:true}") boolean enabled) { this.db = db; this.enabled = enabled; }

    @Order(120)
    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void seed() {
        if (!enabled) return;
        Integer done = db.queryForObject("SELECT COUNT(*) FROM operator_jobs WHERE bill_paise IS NOT NULL", Integer.class);
        Integer machines = db.queryForObject("SELECT COUNT(*) FROM temp_machines", Integer.class);
        if (done > 0 || machines == 0) return;
        Random rnd = new Random(42);
        LocalDate today = LocalDate.now(IST);
        Timestamp now = Timestamp.from(Instant.now());

        for (String[] f : FARMERS) {
            db.update("INSERT INTO temp_farmers (id, name, name_hi, phone, village) SELECT ?, ?, ?, ?, ? WHERE NOT EXISTS (SELECT 1 FROM temp_farmers WHERE id = ?)",
                    f[0], f[1], f[2], f[3], f[4], f[0]);
        }
        Map<String, String> villageOf = new HashMap<>();
        db.queryForList("SELECT id, village FROM farmer_directory").forEach(r -> villageOf.put(String.valueOf(r.get("id")), (String) r.get("village")));
        List<String> farmerIds = new ArrayList<>(new TreeSet<>(villageOf.keySet()));
        List<Map<String, Object>> fleet = db.queryForList("SELECT m.id, m.type, t.rate_paise_per_hour, t.requires_operator FROM temp_machines m "
                + "JOIN equipment_types t ON t.type = m.type ORDER BY m.id");
        List<Map<String, Object>> crew = db.queryForList("SELECT operator_id, equipment_types FROM operators WHERE equipment_types IS NOT NULL ORDER BY operator_id");

        for (LocalDate day = today.minusDays(180); day.isBefore(today.minusDays(1)); day = day.plusDays(1)) {
            Set<Long> busyOperators = new HashSet<>();
            for (Map<String, Object> m : fleet) {
                String id = (String) m.get("id"), type = (String) m.get("type");
                double p = DEMAND.getOrDefault(type, new double[12])[day.getMonthValue() - 1];
                if (rnd.nextDouble() >= p) continue;
                String farmer = farmerIds.get(rnd.nextInt(farmerIds.size()));
                if (db.update("INSERT INTO temp_bookings (farmer_id, machine_id, booking_day, status, source, created_at) "
                        + "SELECT ?, ?, ?, 'COMPLETED', 'SEED', ? WHERE NOT EXISTS (SELECT 1 FROM temp_bookings WHERE machine_id = ? AND booking_day = ?)",
                        farmer, id, day, now, id, day) == 0) continue;
                if (!Boolean.TRUE.equals(m.get("requires_operator")) && !ACRE_PAISE.containsKey(type)) continue;
                Long bookingId = db.queryForObject("SELECT id FROM temp_bookings WHERE machine_id = ? AND booking_day = ?", Long.class, id, day);
                String code = type.toUpperCase(Locale.ROOT).replace(' ', '_');
                Optional<Long> driver = crew.stream()
                        .filter(o -> Boolean.TRUE.equals(m.get("requires_operator")) ? String.valueOf(o.get("equipment_types")).contains(code)
                                : String.valueOf(o.get("equipment_types")).contains("TRACTOR"))   // a seed drill is pulled by our tractor
                        .map(o -> ((Number) o.get("operator_id")).longValue()).filter(o -> !busyOperators.contains(o)).findFirst();
                if (driver.isEmpty()) continue;
                busyOperators.add(driver.get());
                double hours = 3 + rnd.nextInt(10) / 2.0, acres = Math.round((1.5 + rnd.nextDouble() * 6) * 10) / 10.0;
                double meter = 800 + rnd.nextInt(900) + rnd.nextInt(10) / 10.0, diesel = Math.round(hours * (2.5 + rnd.nextDouble() * 1.5) * 10) / 10.0;
                long bill = ACRE_PAISE.containsKey(type) ? Math.round(acres * ACRE_PAISE.get(type)) : Math.round(hours * ((Number) m.get("rate_paise_per_hour")).longValue());
                long pay = Math.round(hours * ("Harvester".equals(type) ? 30000 : 15000));
                Timestamp started = Timestamp.from(day.atTime(7, 0).atZone(IST).toInstant());
                Timestamp finished = Timestamp.from(day.atTime(7, 0).plusMinutes((long) (hours * 60)).atZone(IST).toInstant());
                db.update("INSERT INTO operator_jobs (operator_id, booking_id, machine_id, farmer_id, work_day, starts_at, ends_at, task, pay_paise, "
                                + "status, payout_status, started_at, finished_at, created_at, meter_start, meter_end, area_acres, diesel_litres, bill_paise, farmer_confirmed_at) "
                                + "VALUES (?, ?, ?, ?, ?, TIME '08:00:00', TIME '16:00:00', ?, ?, 'DONE', 'PAID', ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                        driver.get(), bookingId, id, farmer, day, "Harvester".equals(type) ? "Harvesting" : "Seed drill".equals(type) ? "Sowing" : "Ploughing and haulage",
                        pay, started, finished, now, meter, meter + hours, acres, diesel, bill, finished);
            }
        }

        List<String> ids = fleet.stream().map(m -> (String) m.get("id")).toList();
        for (int i = 0; i < 16; i++) {
            String[] r = REPAIRS[rnd.nextInt(REPAIRS.length)];
            LocalDate day = today.minusDays(5 + rnd.nextInt(170));
            Timestamp at = Timestamp.from(day.atTime(10, 0).atZone(IST).toInstant());
            db.update("INSERT INTO staff_maintenance (machine_id, issue, priority, source, status, reported_at, done_at, cost_paise, bill_details) "
                    + "VALUES (?, ?, 'MEDIUM', 'RETURN_CHECK', 'DONE', ?, ?, ?, ?)", ids.get(rnd.nextInt(ids.size())), r[0], at, Timestamp.from(at.toInstant().plus(Duration.ofHours(6))), Long.parseLong(r[2]), r[1]);
        }

        LocalDate june = LocalDate.of(today.getYear(), 6, 1);
        double[] rain = {0, 4, 0, 12, 0, 0, 18, 6, 0, 22, 9, 0, 31, 3, 0, 0, 14, 7};
        for (int i = 0; i < rain.length && june.plusDays(i * 3L).isBefore(today); i++) {
            if (rain[i] > 0) db.update("MERGE INTO rain_log (rain_day, mm) KEY (rain_day) VALUES (?, ?)", june.plusDays(i * 3L), rain[i]);
        }

        // Two operators went home to sow their own fields: leave in the coming days, so fewer tractors can go out.
        for (int i = 0; i < Math.min(2, crew.size()); i++) {
            long op = ((Number) crew.get(crew.size() - 1 - i).get("operator_id")).longValue();
            for (int d = 1; d <= 3; d++) {
                db.update("INSERT INTO operator_leaves (operator_id, leave_day, whole_day, reason, status, released_jobs, created_at) VALUES (?, ?, TRUE, ?, 'APPROVED', 0, ?)",
                        op, today.plusDays(d + i), "Sowing own field", now);
            }
        }
    }
}
