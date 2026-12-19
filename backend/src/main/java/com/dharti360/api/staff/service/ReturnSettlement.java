package com.dharti360.api.staff.service;

import com.dharti360.api.messages.SmsService;
import com.dharti360.api.payment.model.ActiveEquipment;
import com.dharti360.api.payment.service.PaymentService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import java.time.Duration;
import java.time.Instant;

/**
 * "Whitefly in August": a tool comes back. Late days are charged on their own (day rate each), damage confirmed at the
 * counter is taken from the deposit, and the rest is refunded without argument; anything above the deposit is still due.
 * Machines that go out with an operator hold no deposit, so only late days apply to them.
 */
@Service
public class ReturnSettlement {
    private final JdbcTemplate db;
    private final SmsService sms;

    public ReturnSettlement(JdbcTemplate db, SmsService sms) { this.db = db; this.sms = sms; }

    public record Settlement(String machineId, int lateDays, long latePaise, long damagePaise, long depositPaise, long refundPaise, long duePaise) {}

    /** Whole days late after a 1-hour grace. */
    public static int lateDays(Instant dueAt, Instant returnedAt) {
        if (dueAt == null || !returnedAt.isAfter(dueAt.plus(Duration.ofHours(1)))) return 0;
        return (int) Math.ceil(Duration.between(dueAt, returnedAt).toMinutes() / (24.0 * 60));
    }

    public Settlement settle(Long historyId, ActiveEquipment a, Long damagePaise) {
        var t = db.queryForMap("SELECT t.rate_paise_per_hour, t.deposit_paise, t.requires_operator FROM temp_machines m "
                + "JOIN equipment_types t ON t.type = m.type WHERE m.id = ?", a.getMachineId());
        long day = ((Number) t.get("rate_paise_per_hour")).longValue() * PaymentService.DAY_HOURS;
        long deposit = Boolean.TRUE.equals(t.get("requires_operator")) ? 0 : ((Number) t.get("deposit_paise")).longValue();
        int late = lateDays(a.getDueAt(), Instant.now());
        long latePaise = late * day, damage = Math.max(0, damagePaise == null ? 0 : damagePaise);
        long refund = Math.max(0, deposit - latePaise - damage), due = Math.max(0, latePaise + damage - deposit);
        db.update("UPDATE equipment_history SET late_days = ?, late_paise = ?, damage_paise = ?, deposit_paise = ?, refund_paise = ?, due_paise = ? WHERE id = ?",
                late, latePaise, damage, deposit, refund, due, historyId);
        if (deposit > 0 || late > 0 || damage > 0) sms.send(a.getFarmerPhone(), "RETURN", "history" + historyId,
                "धरती एग्री: " + a.getMachineId() + " वापस मिला। देरी " + late + " दिन = " + SmsService.rupees(latePaise) + ", नुकसान " + SmsService.rupees(damage)
                        + ", जमा राशि " + SmsService.rupees(deposit) + "। लौटाए: " + SmsService.rupees(refund)
                        + (due > 0 ? "। बकाया: " + SmsService.rupees(due) : "") + "।");
        return new Settlement(a.getMachineId(), late, latePaise, damage, deposit, refund, due);
    }
}
