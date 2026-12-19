package com.dharti360.api.profile.model;

import com.dharti360.api.profile.view.ContactInput;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@MappedSuperclass
public abstract class RoleProfile {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long profileId;

    @Column(nullable = false, unique = true, updatable = false)
    private UUID accountId;

    @Embedded
    private ProfileContact contact;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    protected RoleProfile() {}

    protected RoleProfile(UUID accountId) {
        this.accountId = accountId;
        this.createdAt = Instant.now();
        this.updatedAt = createdAt;
    }

    protected void updateContact(ContactInput input) {
        contact = new ProfileContact(input);
        updatedAt = Instant.now();
    }

    public Long getProfileId() { return profileId; }
    public UUID getAccountId() { return accountId; }
    public ContactInput contactView() { return contact == null ? null : contact.view(); }
    public boolean contactComplete() { return contact != null && contact.isComplete(); }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
