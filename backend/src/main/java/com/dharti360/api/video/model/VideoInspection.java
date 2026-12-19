package com.dharti360.api.video.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

/**
 * One guided inspection clip of a machine, for one step (for example "left tyre") at checkout or return.
 * The browser compares checkout and return clips (OpenCV.js) and sends the change score and boxes here.
 */
@Entity
@Table(name = "video_inspections")
public class VideoInspection {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 60)
    private String machine;

    @Column(nullable = false, length = 60)
    private String stepName;

    /** CHECKOUT or RETURN */
    @Column(nullable = false, length = 10)
    private String phase;

    @Column(nullable = false, length = 300)
    private String storedFile;

    @Column(nullable = false, length = 60)
    private String contentType;

    @Column(nullable = false)
    private long sizeBytes;

    /** 0 = identical to the checkout clip, 1 = completely different. Null until compared. */
    private Double changeScore;

    /** JSON array of changed regions [{x,y,w,h}], as the browser found them. */
    @Column(length = 4000)
    private String boxes;

    @Column(length = 254)
    private String recordedBy;

    @Column(nullable = false)
    private Instant recordedAt = Instant.now();

    protected VideoInspection() {}

    public VideoInspection(String machine, String stepName, String phase, String storedFile, String contentType,
                           long sizeBytes, Double changeScore, String boxes, String recordedBy) {
        this.machine = machine;
        this.stepName = stepName;
        this.phase = phase;
        this.storedFile = storedFile;
        this.contentType = contentType;
        this.sizeBytes = sizeBytes;
        this.changeScore = changeScore;
        this.boxes = boxes;
        this.recordedBy = recordedBy;
    }

    public UUID getId() { return id; }
    public String getMachine() { return machine; }
    public String getStepName() { return stepName; }
    public String getPhase() { return phase; }
    @com.fasterxml.jackson.annotation.JsonIgnore
    public String getStoredFile() { return storedFile; }
    public String getContentType() { return contentType; }
    public long getSizeBytes() { return sizeBytes; }
    public Double getChangeScore() { return changeScore; }
    public String getBoxes() { return boxes; }
    public String getRecordedBy() { return recordedBy; }
    public Instant getRecordedAt() { return recordedAt; }

    public void setComparison(Double changeScore, String boxes) {
        this.changeScore = changeScore;
        this.boxes = boxes;
    }
}
