package com.dharti360.api.operatorportal.model;

import jakarta.persistence.*;
import org.hibernate.annotations.Formula;
import java.time.*;

/** One operator driving one booked machine for a farmer, in a time window on one day. */
@Entity
@Table(name = "operator_jobs")
public class OperatorJob {
    public static final String SCHEDULED = "SCHEDULED", STARTED = "STARTED", DONE = "DONE";

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false) private Long operatorId;
    private Long bookingId;
    @Column(nullable = false) private String machineId;
    private String farmerId;
    @Column(nullable = false) private LocalDate workDay;
    @Column(nullable = false) private LocalTime startsAt;
    @Column(nullable = false) private LocalTime endsAt;
    /** The farmer's village, read from temp_farmers. */
    @Formula("(SELECT f.village FROM farmer_directory f WHERE f.id = farmer_id)")
    private String village;
    private String fieldNote;
    @Column(nullable = false) private String task;
    @Column(nullable = false) private long payPaise;
    @Column(nullable = false) private String status = SCHEDULED;
    @Column(nullable = false) private String payoutStatus = "UNPAID";
    private Instant startedAt;
    private Instant finishedAt;
    @Column(nullable = false) private Instant createdAt = Instant.now();

    protected OperatorJob() {}

    public OperatorJob(Long operatorId, Long bookingId, String machineId, String farmerId, LocalDate workDay,
                       LocalTime startsAt, LocalTime endsAt, String village, String fieldNote, String task, long payPaise) {
        this.operatorId = operatorId; this.bookingId = bookingId; this.machineId = machineId; this.farmerId = farmerId;
        this.workDay = workDay; this.startsAt = startsAt; this.endsAt = endsAt; this.village = village;
        this.fieldNote = fieldNote; this.task = task; this.payPaise = payPaise;
    }

    public boolean overlaps(LocalTime from, LocalTime to) { return startsAt.isBefore(to) && from.isBefore(endsAt); }

    public void start(Instant at) { status = STARTED; startedAt = at; }
    public void finish(Instant at) { status = DONE; finishedAt = at; }
    /** Demo history only. */
    public OperatorJob completed(Instant started, Instant finished, boolean paidOut) {
        status = DONE; startedAt = started; finishedAt = finished; payoutStatus = paidOut ? "PAID" : "UNPAID";
        return this;
    }

    public Long getId() { return id; }
    public Long getOperatorId() { return operatorId; }
    public Long getBookingId() { return bookingId; }
    public String getMachineId() { return machineId; }
    public String getFarmerId() { return farmerId; }
    public LocalDate getWorkDay() { return workDay; }
    public LocalTime getStartsAt() { return startsAt; }
    public LocalTime getEndsAt() { return endsAt; }
    public String getVillage() { return village; }
    public String getFieldNote() { return fieldNote; }
    public String getTask() { return task; }
    public long getPayPaise() { return payPaise; }
    public String getStatus() { return status; }
    public String getPayoutStatus() { return payoutStatus; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getFinishedAt() { return finishedAt; }
}
