package com.dharti360.api.messages;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;

/**
 * Every Hindi SMS to a farmer: booking confirmed, job bill, return settlement, breakdown, payment reminder.
 * Each one is kept in sms_outbox. It is sent through Exotel when EXOTEL_SID, EXOTEL_API_KEY, EXOTEL_API_TOKEN
 * and EXOTEL_SMS_FROM are set; otherwise it is only logged (status LOGGED), so the demo shows what would be sent.
 */
@Service
public class SmsService {
    private static final Logger log = LoggerFactory.getLogger(SmsService.class);
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private final JdbcTemplate db;
    private final String sid, key, token, from;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    public SmsService(JdbcTemplate db, @Value("${EXOTEL_SID:}") String sid, @Value("${EXOTEL_API_KEY:}") String key,
                      @Value("${EXOTEL_API_TOKEN:}") String token, @Value("${EXOTEL_SMS_FROM:}") String from) {
        this.db = db; this.sid = sid; this.key = key; this.token = token; this.from = from;
    }

    public static String rupees(long paise) { return "₹" + String.format(Locale.ROOT, "%,d", Math.round(paise / 100.0)); }

    /** Sends to a farmer from the register (farmer_directory). Does nothing if the farmer has no phone. */
    public void toFarmer(String farmerId, String reason, String ref, String body) {
        if (farmerId == null) return;
        List<String> phone = db.queryForList("SELECT phone FROM farmer_directory WHERE id = ?", String.class, farmerId);
        if (!phone.isEmpty()) send(phone.get(0), reason, ref, body);
    }

    /** Same reason and ref is sent only once (a reminder uses the date in its ref). */
    public void send(String phone, String reason, String ref, String body) {
        if (phone == null || phone.isBlank()) return;
        try {
            if (ref != null && !db.queryForList("SELECT id FROM sms_outbox WHERE reason = ? AND ref = ? AND phone = ?", Long.class, reason, ref, phone).isEmpty()) return;
            String status = "LOGGED", error = null;
            if (!sid.isBlank() && !token.isBlank() && !from.isBlank()) {
                try {
                    String form = "From=" + enc(from) + "&To=" + enc(phone) + "&Body=" + enc(body);
                    var auth = Base64.getEncoder().encodeToString((key + ":" + token).getBytes(StandardCharsets.UTF_8));
                    var res = http.send(HttpRequest.newBuilder(URI.create("https://api.exotel.com/v1/Accounts/" + sid + "/Sms/send.json"))
                            .header("Authorization", "Basic " + auth).header("Content-Type", "application/x-www-form-urlencoded")
                            .timeout(Duration.ofSeconds(10)).POST(HttpRequest.BodyPublishers.ofString(form)).build(), HttpResponse.BodyHandlers.ofString());
                    status = res.statusCode() / 100 == 2 ? "SENT" : "FAILED";
                    if (!"SENT".equals(status)) error = res.statusCode() + " " + res.body().substring(0, Math.min(250, res.body().length()));
                } catch (Exception e) { status = "FAILED"; error = String.valueOf(e.getMessage()); }
            }
            db.update("INSERT INTO sms_outbox (phone, body, reason, ref, status, error, created_at) VALUES (?,?,?,?,?,?,?)",
                    phone, body.substring(0, Math.min(600, body.length())), reason, ref, status, error, Timestamp.from(Instant.now()));
            log.info("SMS {} to {} [{}]: {}", status, phone, reason, body);
        } catch (Exception e) {
            log.warn("SMS not recorded: {}", e.getMessage()); // a message must never break a booking or a return
        }
    }

    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }

    /** Each morning (and at start-up): a reminder for every unpaid instalment due within 3 days or overdue, until it is paid. */
    @Scheduled(cron = "${dharti.sms.reminder-cron:0 0 9 * * *}", zone = "Asia/Kolkata")
    @org.springframework.context.event.EventListener(org.springframework.boot.context.event.ApplicationReadyEvent.class)
    public void paymentReminders() {
        LocalDate today = LocalDate.now(IST);
        try {
            db.query("""
                    SELECT p.id, p.amount_paise, p.due_date, o.farmer_id, o.machine_type FROM payments p JOIN rental_orders o ON o.id = p.order_id
                    WHERE p.status IN ('SCHEDULED', 'PENDING') AND p.due_date IS NOT NULL AND p.due_date <= ?""", rs -> {
                LocalDate due = rs.getDate("due_date").toLocalDate();
                String when = due.isBefore(today) ? "बकाया है (" + due + " से)" : due + " तक जमा करें";
                toFarmer(rs.getString("farmer_id"), "REMINDER", rs.getString("id") + "@" + today,
                        "धरती एग्री: " + rs.getString("machine_type") + " का " + rupees(rs.getLong("amount_paise")) + " " + when
                                + "। ऐप या काउंटर पर UPI/नकद से भुगतान करें।");
            }, java.sql.Date.valueOf(today.plusDays(3)));
        } catch (Exception e) { log.warn("Reminders skipped: {}", e.getMessage()); }
    }
}
