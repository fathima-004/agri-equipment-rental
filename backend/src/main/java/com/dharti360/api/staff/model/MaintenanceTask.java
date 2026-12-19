package com.dharti360.api.staff.model;

import jakarta.persistence.*;
import java.time.Instant;

/** A machine that must be fixed or serviced. While OPEN the unit cannot be rented. */
@Entity
@EntityListeners(com.dharti360.api.messages.BreakdownSms.class)
@Table(name = "staff_maintenance")
public class MaintenanceTask {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "machine_id", nullable = false, length = 10)
    private String machineId;
    @Column(nullable = false, length = 200)
    private String issue;
    /** HIGH, MEDIUM, LOW */
    @Column(nullable = false, length = 6)
    private String priority;
    /** RETURN_CHECK, SERVICE_DUE, COMPLAINT */
    @Column(nullable = false, length = 20)
    private String source;
    @Column(nullable = false, length = 10)
    private String status = "OPEN";
    @Column(nullable = false)
    private Instant reportedAt;
    private Instant doneAt;

    protected MaintenanceTask() {}

    public MaintenanceTask(String machineId, String issue, String priority, String source, Instant reportedAt) {
        this.machineId = machineId; this.issue = issue; this.priority = priority; this.source = source;
        this.reportedAt = reportedAt;
    }

    public Long getId() { return id; }
    public String getMachineId() { return machineId; }
    public String getIssue() { return issue; }
    public String getPriority() { return priority; }
    public String getSource() { return source; }
    public String getStatus() { return status; }
    public Instant getReportedAt() { return reportedAt; }
    public Instant getDoneAt() { return doneAt; }

    public void markDone() {
        this.status = "DONE";
        this.doneAt = Instant.now();
    }
}
