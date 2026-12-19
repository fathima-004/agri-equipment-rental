package com.dharti360.api.call.model;

import jakarta.persistence.*;
import java.time.Instant;

/** A complaint recorded on the phone. An officer must call the farmer back. */
@Entity
@Table(name = "call_complaints")
public class Complaint {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true, length = 120)
    private String callSid;
    @Column(length = 10)
    private String farmerId;
    @Column(nullable = false, length = 10)
    private String phone;
    @Column(nullable = false, length = 2)
    private String language;
    /** BREAKDOWN, OPERATOR_ABSENT, WRONG_BILL, OTHER */
    @Column(nullable = false, length = 20)
    private String category;
    @Column(length = 500)
    private String recordingUrl;
    @Column(nullable = false, length = 20)
    private String status = "OPEN";
    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    protected Complaint() {}

    public Complaint(String callSid, String farmerId, String phone, String language, String category, String recordingUrl) {
        this.callSid = callSid; this.farmerId = farmerId; this.phone = phone; this.language = language;
        this.category = category; this.recordingUrl = recordingUrl;
    }

    public Long getId() { return id; }
    public String getCallSid() { return callSid; }
    public String getFarmerId() { return farmerId; }
    public String getPhone() { return phone; }
    public String getLanguage() { return language; }
    public String getCategory() { return category; }
    public String getRecordingUrl() { return recordingUrl; }
    public String getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public void setStatus(String status) { this.status = status; }
    public void setRecordingUrl(String recordingUrl) { this.recordingUrl = recordingUrl; }
}
