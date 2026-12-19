package com.dharti360.api.operatorportal.model;

import jakarta.persistence.*;
import java.time.*;

@Entity
@Table(name = "operator_leaves")
public class OperatorLeave {
    public static final String APPROVED = "APPROVED", CANCELLED = "CANCELLED";

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false) private Long operatorId;
    @Column(nullable = false) private LocalDate leaveDay;
    @Column(nullable = false) private boolean wholeDay;
    private LocalTime fromTime;
    private LocalTime toTime;
    private String reason;
    @Column(nullable = false) private String status = APPROVED;
    @Column(nullable = false) private int releasedJobs;
    @Column(nullable = false) private Instant createdAt = Instant.now();

    protected OperatorLeave() {}

    public OperatorLeave(Long operatorId, LocalDate leaveDay, boolean wholeDay, LocalTime fromTime, LocalTime toTime, String reason) {
        this.operatorId = operatorId; this.leaveDay = leaveDay; this.wholeDay = wholeDay;
        this.fromTime = wholeDay ? null : fromTime; this.toTime = wholeDay ? null : toTime; this.reason = reason;
    }

    /** The hours this leave blocks (the whole day is 00:00 to 23:59:59). */
    public LocalTime from() { return wholeDay ? LocalTime.MIN : fromTime; }
    public LocalTime to() { return wholeDay ? LocalTime.MAX : toTime; }
    public boolean overlaps(LocalTime start, LocalTime end) { return from().isBefore(end) && start.isBefore(to()); }

    public void released(int jobs) { releasedJobs = jobs; }
    public void cancel() { status = CANCELLED; }

    public Long getId() { return id; }
    public Long getOperatorId() { return operatorId; }
    public LocalDate getLeaveDay() { return leaveDay; }
    public boolean isWholeDay() { return wholeDay; }
    public LocalTime getFromTime() { return fromTime; }
    public LocalTime getToTime() { return toTime; }
    public String getReason() { return reason; }
    public String getStatus() { return status; }
    public int getReleasedJobs() { return releasedJobs; }
    public Instant getCreatedAt() { return createdAt; }
}
