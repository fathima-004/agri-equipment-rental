package com.dharti360.api.admin.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

/** Append-only log of admin changes. There is no update or delete path for it. */
@Entity
@Table(name = "admin_actions")
public class AdminAction {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false, updatable = false) private UUID actorId;
    @Column(nullable = false, updatable = false) private String actorName;
    @Column(nullable = false, updatable = false) private String action;
    @Column(nullable = false, updatable = false) private String target;
    @Column(updatable = false) private String beforeValue;
    @Column(updatable = false) private String afterValue;
    @Column(updatable = false) private String note;
    @Column(nullable = false, updatable = false) private Instant happenedAt = Instant.now();

    protected AdminAction() {}

    public AdminAction(UUID actorId, String actorName, String action, String target, String beforeValue, String afterValue, String note) {
        this.actorId = actorId; this.actorName = actorName; this.action = action; this.target = target;
        this.beforeValue = clip(beforeValue, 300); this.afterValue = clip(afterValue, 300); this.note = clip(note, 200);
    }

    private static String clip(String s, int n) { return s == null || s.length() <= n ? s : s.substring(0, n); }

    @PreUpdate @PreRemove
    void appendOnly() { throw new IllegalStateException("The admin log cannot be changed."); }

    public Long getId() { return id; }
    public UUID getActorId() { return actorId; }
    public String getActorName() { return actorName; }
    public String getAction() { return action; }
    public String getTarget() { return target; }
    public String getBeforeValue() { return beforeValue; }
    public String getAfterValue() { return afterValue; }
    public String getNote() { return note; }
    public Instant getHappenedAt() { return happenedAt; }
}
