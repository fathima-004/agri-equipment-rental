package com.dharti360.api.login.model;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.util.UUID;

@Entity
@Table(name = "user_accounts")
public class UserAccount {
    @Id
    @Column(name = "google_subject", nullable = false, updatable = false, length = 255)
    private String googleSubject;

    @Column(nullable = false, unique = true, updatable = false)
    private UUID id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false, unique = true, length = 254)
    private String email;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false)
    private Role role;

    /** Set when an admin suspends the account. */
    private java.time.Instant bannedAt;
    @Column(length = 200)
    private String banReason;

    protected UserAccount() {}

    public void ban(String reason) { bannedAt = java.time.Instant.now(); banReason = reason; }
    public void unban() { bannedAt = null; banReason = null; }
    public boolean isBanned() { return bannedAt != null; }
    public java.time.Instant getBannedAt() { return bannedAt; }
    public String getBanReason() { return banReason; }

    public UserAccount(UUID id, String name, String email, String googleSubject, Role role) {
        this.id = id;
        this.name = name;
        this.email = email;
        this.googleSubject = googleSubject;
        this.role = role;
    }

    public UserAccount(String name, String email, String googleSubject, Role role) {
        this(UUID.randomUUID(), name, email, googleSubject, role);
    }

    public UUID getId() { return id; }
    public String getName() { return name; }
    public String getEmail() { return email; }
    public String getGoogleSubject() { return googleSubject; }
    public Role getRole() { return role; }
}
