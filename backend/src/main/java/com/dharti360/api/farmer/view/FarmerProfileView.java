package com.dharti360.api.farmer.view;

import com.dharti360.api.farmer.model.Farmer;
import java.time.Instant;

public record FarmerProfileView(Long farmerId, String phone, String village, String district,
                               String state, String postalCode, String preferredLanguage,
                               boolean complete, Instant createdAt, Instant updatedAt) {
    public static FarmerProfileView from(Farmer farmer) {
        return new FarmerProfileView(farmer.getFarmerId(), farmer.getPhone(), farmer.getVillage(),
                farmer.getDistrict(), farmer.getState(), farmer.getPostalCode(), farmer.getPreferredLanguage(),
                farmer.isComplete(), farmer.getCreatedAt(), farmer.getUpdatedAt());
    }
}
