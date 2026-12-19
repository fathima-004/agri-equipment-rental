package com.dharti360.api.staff.controller;

import com.dharti360.api.messages.SmsService;
import com.dharti360.api.staff.service.StaffService;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.*;
import java.time.*;
import java.util.*;

/**
 * The office rain gauge (sow soybean only after 100 mm since 1 June) and the repair bill typed in when a machine is fixed.
 * Reading the rain is open to every signed-in role; recording rain and bills is staff work (/api/staff/**).
 */
@RestController
public class FieldOpsController {
    public static final double SOWING_MM = 100;
    private static final Path BILLS = Path.of("data", "maintenance-bills");
    private final JdbcTemplate db;
    private final StaffService staff;
    private final SmsService sms;
    private final com.dharti360.api.operatorportal.service.DriverCapacity drivers;

    public FieldOpsController(JdbcTemplate db, StaffService staff, SmsService sms, com.dharti360.api.operatorportal.service.DriverCapacity drivers) {
        this.db = db; this.staff = staff; this.sms = sms; this.drivers = drivers;
    }

    /** Operators still free to drive each machine type, today and the next two days: a tractor without a driver cannot go out. */
    @GetMapping("/api/staff/drivers")
    public List<Map<String, Object>> drivers() {
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        List<Map<String, Object>> out = new ArrayList<>();
        for (String type : db.queryForList("SELECT type FROM equipment_types WHERE requires_operator = TRUE ORDER BY sort_order", String.class))
            for (int i = 0; i < 3; i++) out.add(Map.of("type", type, "day", today.plusDays(i), "free", drivers.free(type, today.plusDays(i))));
        return out;
    }

    private static LocalDate seasonStart() {
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        return LocalDate.of(today.getYear(), 6, 1);
    }

    private double total() {
        BigDecimal mm = db.queryForObject("SELECT COALESCE(SUM(mm), 0) FROM rain_log WHERE rain_day >= ?", BigDecimal.class, seasonStart());
        return mm.doubleValue();
    }

    @GetMapping("/api/rain")
    public Map<String, Object> rain() {
        double total = total();
        List<Map<String, Object>> days = db.queryForList("SELECT rain_day, mm FROM rain_log WHERE rain_day >= ? ORDER BY rain_day DESC LIMIT 7", seasonStart());
        return Map.of("since", seasonStart(), "totalMm", total, "neededMm", SOWING_MM, "readyToSow", total >= SOWING_MM, "days", days);
    }

    public record Rain(LocalDate day, Double mm) {}

    /** Records the day's rain (replaces that day's reading). When the season first reaches 100 mm, farmers with a seed drill booked are told. */
    @PostMapping("/api/staff/rain")
    @Transactional
    public Map<String, Object> addRain(@RequestBody Rain body) {
        if (body == null || body.mm() == null || body.mm() < 0 || body.mm() > 500) throw bad("Enter the rain in mm (0 to 500).");
        LocalDate day = body.day() == null ? LocalDate.now(ZoneId.of("Asia/Kolkata")) : body.day();
        boolean wasReady = total() >= SOWING_MM;
        db.update("MERGE INTO rain_log (rain_day, mm) KEY (rain_day) VALUES (?, ?)", day, body.mm());
        if (!wasReady && total() >= SOWING_MM) {
            for (Map<String, Object> b : db.queryForList("SELECT DISTINCT b.farmer_id FROM temp_bookings b JOIN temp_machines m ON m.id = b.machine_id "
                    + "WHERE m.type = 'Seed drill' AND b.status <> 'CANCELLED' AND b.booking_day >= CURRENT_DATE")) {
                sms.toFarmer(String.valueOf(b.get("farmer_id")), "RAIN", seasonStart().getYear() + ":" + b.get("farmer_id"),
                        "धरती: 100 मिमी बारिश हो गई। सोयाबीन की बुवाई के लिए आपकी सीड ड्रिल तय तारीख पर आएगी।");
            }
        }
        return rain();
    }

    /** The repair is done: cost and bill details (and the bill photo) are saved, then the unit is fit to rent again. */
    @PostMapping(value = "/api/staff/maintenance/{id}/bill", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Transactional
    public void bill(@PathVariable Long id, @RequestParam double rupees, @RequestParam String details,
                     @RequestParam(required = false) MultipartFile photo) throws IOException {
        if (rupees < 0 || rupees > 1_000_000) throw bad("Enter the bill amount in rupees.");
        if (details.isBlank() || details.length() > 300) throw bad("Type what the bill is for (up to 300 letters).");
        boolean hasPhoto = photo != null && !photo.isEmpty();
        if (hasPhoto) {
            if (photo.getSize() > 8_000_000) throw bad("The bill photo is too large.");
            Files.createDirectories(BILLS);
            photo.transferTo(BILLS.resolve(id + ".jpg").toAbsolutePath());
        }
        staff.maintenanceDone(id);
        db.update("UPDATE staff_maintenance SET cost_paise = ?, bill_details = ?, bill_photo = ? WHERE id = ?",
                Math.round(rupees * 100), details.trim(), hasPhoto, id);
    }

    /** The bill photo, for staff and the owner. */
    @GetMapping("/api/maintenance-bills/{id}")
    public ResponseEntity<byte[]> billPhoto(@PathVariable Long id) throws IOException {
        Path file = BILLS.resolve(id + ".jpg");
        if (!Files.exists(file)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No bill photo.");
        return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).body(Files.readAllBytes(file));
    }

    private static ResponseStatusException bad(String message) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, message); }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> error(ResponseStatusException e) {
        return ResponseEntity.status(e.getStatusCode()).body(Map.of("message", String.valueOf(e.getReason())));
    }
}
