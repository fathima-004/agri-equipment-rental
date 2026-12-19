package com.dharti360.api.farmer.view;

import java.math.BigDecimal;

public record FarmerProfileInput(String phone, String village, String district, String state,
                                 String postalCode, String preferredLanguage, BigDecimal farmAreaAcres) {}
