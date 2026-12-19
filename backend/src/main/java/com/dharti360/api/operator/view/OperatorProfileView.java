package com.dharti360.api.operator.view;

import com.dharti360.api.operator.model.Operator;
import com.dharti360.api.profile.view.ContactInput;
import java.time.Instant;
import java.util.List;

public record OperatorProfileView(Long operatorId, ContactInput contact, List<String> equipmentTypes,
                                  Integer yearsExperience, boolean complete, Instant createdAt, Instant updatedAt) {
    public static OperatorProfileView from(Operator profile) {
        return new OperatorProfileView(profile.getProfileId(), profile.contactView(), profile.equipmentView(),
                profile.getYearsExperience(), profile.isComplete(), profile.getCreatedAt(), profile.getUpdatedAt());
    }
}
