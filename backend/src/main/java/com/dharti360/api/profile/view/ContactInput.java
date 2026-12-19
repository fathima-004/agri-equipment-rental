package com.dharti360.api.profile.view;

public record ContactInput(String phone, String village, String district, String state,
                           String postalCode, String preferredLanguage) {}
