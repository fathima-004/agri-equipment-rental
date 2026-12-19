package com.dharti360.api.operator.model;

import com.dharti360.api.profile.model.RoleProfile;
import com.dharti360.api.profile.view.ContactInput;
import jakarta.persistence.*;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "operators")
@AttributeOverride(name = "profileId", column = @Column(name = "operator_id"))
public class Operator extends RoleProfile {
    @Column(length = 200)
    private String equipmentTypes;

    private Integer yearsExperience;

    protected Operator() {}

    public Operator(UUID accountId) { super(accountId); }

    public void update(ContactInput contact, List<String> equipment, int years) {
        updateContact(contact);
        equipmentTypes = String.join(",", equipment);
        yearsExperience = years;
    }

    public List<String> equipmentView() {
        return equipmentTypes == null ? List.of() : Arrays.asList(equipmentTypes.split(","));
    }

    public Integer getYearsExperience() { return yearsExperience; }
    public boolean isComplete() {
        return contactComplete() && equipmentTypes != null && !equipmentTypes.isBlank() && yearsExperience != null;
    }
}
