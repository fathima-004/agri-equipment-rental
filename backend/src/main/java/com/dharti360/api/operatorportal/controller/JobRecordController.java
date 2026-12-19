package com.dharti360.api.operatorportal.controller;

import com.dharti360.api.login.model.Role;
import com.dharti360.api.login.view.AccountView;
import com.dharti360.api.messages.SmsService;
import com.dharti360.api.operatorportal.service.OperatorPortalService;
import com.dharti360.api.profile.service.ProfileAccess;
import com.dharti360.api.staff.model.MaintenanceTask;
import com.dharti360.api.staff.repository.MaintenanceRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.*;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;

/**
 * The operator's record of a job ("Stuck in the black soil"): hour meter at start and end, area covered, diesel filled
 * and a photo of the finished field. The farmer confirms on the operator's phone with the last 4 digits of their own
 * phone number; the bill follows from the record and is sent to the farmer by SMS. No GST on farm machine hire.
 */
@RestController
@RequestMapping("/api/operator/portal/jobs/{id}")
public class JobRecordController {
    /** Per-acre machines from the brief; every other machine is billed by the hour at its catalogue rate. */
    static final Map<String, Long> PER_ACRE_PAISE = Map.of("Seed drill", 90000L, "Harvester", 200000L);
    static final BigDecimal SERVICE_INTERVAL_HOURS = new BigDecimal("250");

    private final OperatorPortalService portal;
    private final JdbcTemplate db;
    private final SmsService sms;
    private final MaintenanceRepository maintenance;
    private final Path photos;

    public JobRecordController(OperatorPortalService portal, JdbcTemplate db, SmsService sms, MaintenanceRepository maintenance,
                               @Value("${dharti.job-photo.dir:./data/job-photos}") String dir) {
        this.portal = portal; this.db = db; this.sms = sms; this.maintenance = maintenance; this.photos = Path.of(dir);
    }

    public record Line(String text, long paise) {}
    public record Record(Long jobId, String machineId, String machineType, String status, BigDecimal meterStart, BigDecimal meterEnd,
                         BigDecimal areaAcres, BigDecimal dieselLitres, boolean hasPhoto, Long billPaise, List<Line> bill,
                         Instant farmerConfirmedAt, String farmerName) {}
    public record Begin(BigDecimal meter) {}
    public record Confirm(String code) {}

    @GetMapping("/record")
    public Record record(@PathVariable Long id, Authentication auth) { return load(id, mine(auth, id)); }

    @PostMapping("/begin")
    public Record begin(@PathVariable Long id, @RequestBody Begin body, Authentication auth) {
        AccountView me = me(auth);
        if (body == null || body.meter() == null || body.meter().signum() < 0) throw bad("Enter the hour meter reading at the start.");
        mine(auth, id);
        portal.start(me, id);
        db.update("UPDATE operator_jobs SET meter_start = ? WHERE id = ?", body.meter(), id);
        return load(id, operatorOf(me));
    }

    @PostMapping(value = "/complete", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Record complete(@PathVariable Long id, @RequestParam BigDecimal meterEnd, @RequestParam BigDecimal acres,
                           @RequestParam(required = false) BigDecimal diesel, @RequestParam(required = false) MultipartFile photo,
                           Authentication auth) throws java.io.IOException {
        AccountView me = me(auth);
        long op = mine(auth, id);
        Map<String, Object> job = row(id);
        BigDecimal start = (BigDecimal) job.get("meter_start");
        if (start != null && meterEnd.compareTo(start) < 0) throw bad("End reading is less than the start reading (" + start + ").");
        if (acres.signum() < 0 || acres.compareTo(new BigDecimal("200")) > 0) throw bad("Enter the area covered in acres.");
        if (diesel != null && (diesel.signum() < 0 || diesel.compareTo(new BigDecimal("500")) > 0)) throw bad("Enter the diesel filled in litres.");
        if (photo == null || photo.isEmpty()) throw bad("Take a photo of the finished field.");
        if (!String.valueOf(photo.getContentType()).startsWith("image/")) throw bad("The field photo must be an image.");
        Files.createDirectories(photos);
        photo.transferTo(photos.resolve(id + ".jpg").toAbsolutePath());
        portal.finish(me, id);
        BigDecimal hours = start == null ? elapsedHours(job) : meterEnd.subtract(start);
        long bill = lines(String.valueOf(job.get("machine_type")), hours, acres, ((Number) job.get("rate_paise_per_hour")).longValue())
                .stream().mapToLong(Line::paise).sum();
        db.update("UPDATE operator_jobs SET meter_end = ?, area_acres = ?, diesel_litres = ?, field_photo = ?, bill_paise = ? WHERE id = ?",
                meterEnd, acres, diesel, id + ".jpg", bill, id);
        return load(id, op);
    }

    /** The farmer types the last 4 digits of their phone on the operator's screen: they agree with the record and the bill. */
    @PostMapping("/confirm")
    @Transactional
    public Record confirm(@PathVariable Long id, @RequestBody Confirm body, Authentication auth) {
        long op = mine(auth, id);
        Map<String, Object> job = row(id);
        if (job.get("bill_paise") == null) throw bad("Finish the job record first.");
        if (job.get("farmer_confirmed_at") != null) return load(id, op);
        String phone = Objects.toString(job.get("farmer_phone"), "");
        if (phone.length() >= 4 && (body == null || !phone.endsWith(Objects.toString(body.code(), "").strip())
                || body.code().strip().length() != 4)) throw bad("That is not the farmer's number. Ask the farmer to type the last 4 digits of their phone.");
        db.update("UPDATE operator_jobs SET farmer_confirmed_at = ? WHERE id = ?", Timestamp.from(Instant.now()), id);
        Record r = load(id, op);
        String machine = r.machineType() + " " + r.machineId();
        String farmerId = Objects.toString(job.get("farmer_id"), null);
        sms.toFarmer(farmerId, "BILL", "job" + id, "धरती एग्री बिल: " + machine + ", " + r.areaAcres() + " एकड़"
                + (r.meterStart() != null ? ", " + r.meterEnd().subtract(r.meterStart()) + " घंटे" : "") + "। कुल " + SmsService.rupees(r.billPaise())
                + " (GST नहीं)। भुगतान नकद/UPI या फसल बिकने पर। धन्यवाद।");
        if ("Harvester".equals(r.machineType())) sms.toFarmer(farmerId, "STRAW", "job" + id, "धरती एग्री: पराली न जलाएँ, इससे किसान सम्मान निधि और MSP बिक्री रुक सकती है। "
                + "स्ट्रॉ रीपर बुक करने के लिए 09513886363 पर कॉल करें और 4 दबाएँ, या ऐप से बुक करें।");
        addEngineHours(r);
        return r;
    }

    @GetMapping("/photo")
    public ResponseEntity<FileSystemResource> photo(@PathVariable Long id, Authentication auth) {
        mine(auth, id);
        Path file = photos.resolve(id + ".jpg");
        if (!Files.exists(file)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).body(new FileSystemResource(file));
    }

    /** Engine hours grow with every confirmed job; at the service mark the machine goes to Maintenance and cannot start a job. */
    private void addEngineHours(Record r) {
        if (r.meterStart() == null || r.meterEnd() == null) return;
        BigDecimal used = r.meterEnd().subtract(r.meterStart());
        db.update("UPDATE operator_equipment SET engine_hours = COALESCE(engine_hours, 0) + ?, "
                + "service_due_hours = COALESCE(service_due_hours, COALESCE(engine_hours, 0) + ?) WHERE machine_id = ?", used, SERVICE_INTERVAL_HOURS, r.machineId());
        List<Map<String, Object>> eq = db.queryForList("SELECT engine_hours, service_due_hours FROM operator_equipment WHERE machine_id = ?", r.machineId());
        if (eq.isEmpty()) return;
        BigDecimal hours = (BigDecimal) eq.get(0).get("engine_hours"), due = (BigDecimal) eq.get(0).get("service_due_hours");
        if (due != null && hours.compareTo(due) >= 0 && !maintenance.existsByMachineIdAndStatus(r.machineId(), "OPEN"))
            maintenance.save(new MaintenanceTask(r.machineId(), "Service due: " + hours + " engine hours (due at " + due + ")", "HIGH", "SERVICE_HOURS", Instant.now()));
    }


    static List<Line> lines(String type, BigDecimal hours, BigDecimal acres, long hourlyPaise) {
        Long perAcre = PER_ACRE_PAISE.get(type);
        if (perAcre != null) return List.of(new Line(acres + " acre × " + SmsService.rupees(perAcre), acres.multiply(BigDecimal.valueOf(perAcre)).setScale(0, RoundingMode.HALF_UP).longValue()),
                new Line("GST (farm machine hire)", 0));
        long rate = hourlyPaise > 0 ? hourlyPaise : 100000L;
        return List.of(new Line(hours + " h × " + SmsService.rupees(rate), hours.max(BigDecimal.ZERO).multiply(BigDecimal.valueOf(rate)).setScale(0, RoundingMode.HALF_UP).longValue()),
                new Line("GST (farm machine hire)", 0));
    }

    private static BigDecimal elapsedHours(Map<String, Object> job) {
        Object started = job.get("started_at");
        if (!(started instanceof Timestamp t)) return BigDecimal.ZERO;
        return BigDecimal.valueOf(Duration.between(t.toInstant(), Instant.now()).toMinutes()).divide(BigDecimal.valueOf(60), 1, RoundingMode.HALF_UP);
    }

    private Map<String, Object> row(Long id) {
        List<Map<String, Object>> rows = db.queryForList("""
                SELECT j.*, m.type AS machine_type, t.rate_paise_per_hour, d.phone AS farmer_phone, d.name AS farmer_name
                FROM operator_jobs j JOIN temp_machines m ON m.id = j.machine_id JOIN equipment_types t ON t.type = m.type
                LEFT JOIN farmer_directory d ON d.id = j.farmer_id WHERE j.id = ?""", id);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Job not found.");
        return rows.get(0);
    }

    private Record load(Long id, long operatorId) {
        Map<String, Object> j = row(id);
        String type = String.valueOf(j.get("machine_type"));
        BigDecimal start = (BigDecimal) j.get("meter_start"), end = (BigDecimal) j.get("meter_end"), acres = (BigDecimal) j.get("area_acres");
        Long bill = j.get("bill_paise") == null ? null : ((Number) j.get("bill_paise")).longValue();
        List<Line> lines = bill == null ? List.of() : lines(type, start != null && end != null ? end.subtract(start) : BigDecimal.ZERO,
                acres == null ? BigDecimal.ZERO : acres, ((Number) j.get("rate_paise_per_hour")).longValue());
        Object confirmed = j.get("farmer_confirmed_at");
        return new Record(id, (String) j.get("machine_id"), type, (String) j.get("status"), start, end, acres, (BigDecimal) j.get("diesel_litres"),
                j.get("field_photo") != null, bill, lines, confirmed instanceof Timestamp t ? t.toInstant() : confirmed instanceof OffsetDateTime o ? o.toInstant() : null,
                (String) j.get("farmer_name"));
    }

    private AccountView me(Authentication auth) { return ProfileAccess.require(auth, Role.OPERATOR); }

    private long operatorOf(AccountView me) {
        List<Long> ids = db.queryForList("SELECT operator_id FROM operators WHERE account_id = ?", Long.class, me.id());
        if (ids.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Operator profile not found.");
        return ids.get(0);
    }

    /** The operator's id, if the job is theirs. */
    private long mine(Authentication auth, Long id) {
        long op = operatorOf(me(auth));
        List<Long> owner = db.queryForList("SELECT operator_id FROM operator_jobs WHERE id = ?", Long.class, id);
        if (owner.isEmpty() || owner.get(0) != op) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Job not found.");
        return op;
    }

    private static ResponseStatusException bad(String m) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, m); }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> error(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode())
                .body(Map.of("message", error.getReason() == null ? "Request failed." : error.getReason()));
    }
}
