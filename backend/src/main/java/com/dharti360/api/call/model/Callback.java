package com.dharti360.api.call.model;

import jakarta.persistence.*;
import java.time.Instant;

/** Someone the officer has to call back: a missed call, a complaint, or a caller whose ID failed. */
@Entity
@Table(name = "call_callbacks")
public class Callback {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 10)
    private String phone;
    @Column(length = 10)
    private String farmerId;
    /** MISSED_CALL, COMPLAINT, ID_NOT_VERIFIED, NO_DATE_FOUND */
    @Column(nullable = false, length = 20)
    private String reason;
    private Long complaintId;
    @Column(nullable = false, unique = true, length = 140)
    private String sourceKey;
    @Column(nullable = false, length = 10)
    private String status = "OPEN";
    @Column(length = 300)
    private String note;
    @Column(nullable = false)
    private Instant createdAt = Instant.now();
    private Instant doneAt;

    protected Callback() {}

    public Callback(String phone, String farmerId, String reason, Long complaintId, String sourceKey) {
        this.phone = phone; this.farmerId = farmerId; this.reason = reason; this.complaintId = complaintId;
        this.sourceKey = sourceKey;
    }

    public Long getId() { return id; }
    public String getPhone() { return phone; }
    public String getFarmerId() { return farmerId; }
    public String getReason() { return reason; }
    public Long getComplaintId() { return complaintId; }
    public String getStatus() { return status; }
    public String getNote() { return note; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getDoneAt() { return doneAt; }

    public void close(String note) {
        this.status = "DONE";
        this.note = note;
        this.doneAt = Instant.now();
    }
}
