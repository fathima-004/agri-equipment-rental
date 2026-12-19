package com.dharti360.api.sarpanch.view;

import com.dharti360.api.profile.view.ContactInput;
import com.dharti360.api.sarpanch.model.Sarpanch;
import java.time.Instant;

public record SarpanchProfileView(Long sarpanchId, ContactInput contact, String gramPanchayatName,
                                  boolean complete, Instant createdAt, Instant updatedAt) {
    public static SarpanchProfileView from(Sarpanch profile) {
        return new SarpanchProfileView(profile.getProfileId(), profile.contactView(), profile.getGramPanchayatName(),
                profile.isComplete(), profile.getCreatedAt(), profile.getUpdatedAt());
    }
}
