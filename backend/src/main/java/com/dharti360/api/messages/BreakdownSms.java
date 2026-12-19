package com.dharti360.api.messages;

import com.dharti360.api.staff.model.MaintenanceTask;
import jakarta.persistence.PostPersist;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.time.LocalDate;
import java.time.ZoneId;

/** A breakdown (any new repair task) reaches the mechanic at once, and every farmer waiting for that machine is told. */
@Component
public class BreakdownSms {
    private final SmsService sms;
    private final JdbcTemplate db;
    private final String mechanic;

    public BreakdownSms(@Lazy SmsService sms, @Lazy JdbcTemplate db, @Value("${DHARTI_MECHANIC_PHONE:}") String mechanic) {
        this.sms = sms; this.db = db; this.mechanic = mechanic;
    }

    @PostPersist
    void opened(MaintenanceTask task) {
        Runnable send = () -> {
            String ref = "task" + task.getId();
            sms.send(mechanic, "BREAKDOWN", ref, "Dharti repair: " + task.getMachineId() + " – " + task.getIssue() + ". Please attend now.");
            db.query("SELECT DISTINCT farmer_id, booking_day FROM temp_bookings WHERE machine_id = ? AND booking_day >= ? AND status NOT IN ('CANCELLED', 'DONE')",
                    rs -> { sms.toFarmer(rs.getString("farmer_id"), "DELAY", ref, "धरती एग्री: आपकी बुकिंग वाली मशीन " + task.getMachineId()
                            + " मरम्मत में है। हम " + rs.getDate("booking_day") + " के लिए दूसरी मशीन या नया समय बताने के लिए कॉल करेंगे।"); },
                    task.getMachineId(), java.sql.Date.valueOf(LocalDate.now(ZoneId.of("Asia/Kolkata"))));
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { send.run(); }
            });
        } else send.run();
    }
}
