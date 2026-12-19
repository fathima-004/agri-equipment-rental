package com.dharti360.api.sarpanch.model;

import com.dharti360.api.profile.model.RoleProfile;
import com.dharti360.api.profile.view.ContactInput;
import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "sarpanches")
@AttributeOverride(name = "profileId", column = @Column(name = "sarpanch_id"))
public class Sarpanch extends RoleProfile {
    @Column(length = 100)
    private String gramPanchayatName;

    protected Sarpanch() {}

    public Sarpanch(UUID accountId) { super(accountId); }

    public void update(ContactInput contact, String gramPanchayatName) {
        updateContact(contact);
        this.gramPanchayatName = gramPanchayatName;
    }

    public String getGramPanchayatName() { return gramPanchayatName; }
    public boolean isComplete() { return contactComplete() && gramPanchayatName != null; }
}
