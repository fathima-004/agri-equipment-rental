package com.dharti360.api.farmer.view;

public record FarmerProfileInput(String phone, String village, String district, String state,
                                 String postalCode, String preferredLanguage) {}
