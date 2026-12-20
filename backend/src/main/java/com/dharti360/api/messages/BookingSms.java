package com.dharti360.api.messages;

import com.dharti360.api.tempdata.model.TempBooking;
import jakarta.persistence.PostPersist;
import org.springframework.context.annotation.Lazy;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Every new booking, from any channel (app, phone call, counter, sarpanch), is confirmed by a Hindi SMS once it is saved. */
@Component
public class BookingSms {
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);
    private final SmsService sms;
    private final JdbcTemplate db;
    private final com.dharti360.api.operatorportal.service.OperatorRoster roster;

    public BookingSms(@Lazy SmsService sms, @Lazy JdbcTemplate db, @Lazy com.dharti360.api.operatorportal.service.OperatorRoster roster) {
        this.sms = sms; this.db = db; this.roster = roster;
    }

    @PostPersist
    void booked(TempBooking b) {
        if ("SEED".equals(b.getSource())) return;
        Runnable send = () -> {
            // Give the booking its operator now (tractor, harvester), not on the next roster run, so the SMS can name them.
            try { roster.fill(b.getDay(), b.getDay()); } catch (RuntimeException ignored) { /* the roster run every minute tries again */ }
            String driver = db.queryForList("SELECT u.name || ', ' || o.phone FROM operator_jobs j JOIN operators o ON o.operator_id = j.operator_id "
                    + "JOIN user_accounts u ON u.id = o.account_id WHERE j.booking_id = ?", String.class, b.getId()).stream().findFirst()
                    .map(d -> "ऑपरेटर: " + d + "।").orElse("ऑपरेटर तय होने पर SMS आएगा।");
            String name = db.queryForList("SELECT t.name_hi FROM temp_machines m JOIN equipment_types t ON t.type = m.type WHERE m.id = ?",
                    String.class, b.getMachineId()).stream().findFirst().orElse(b.getMachineId());
            // One SMS for a multi-day booking: the ref is the farmer, unit and booking minute.
            sms.toFarmer(b.getFarmerId(), "BOOKED", b.getFarmerId() + ":" + b.getMachineId() + ":" + (System.currentTimeMillis() / 60000),
                    "धरती एग्री: आपकी " + name + " (" + b.getMachineId() + ") बुकिंग " + DAY.format(b.getDay()) + " के लिए दर्ज हो गई है। बुकिंग नंबर "
                            + b.getId() + "। " + driver + " सहायता: 09513886363");
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                // In the background: a phone caller must not wait for the operator roster and the SMS (Exotel allows 5 s).
                @Override public void afterCommit() { java.util.concurrent.CompletableFuture.runAsync(send); }
            });
        } else send.run();
    }
}
