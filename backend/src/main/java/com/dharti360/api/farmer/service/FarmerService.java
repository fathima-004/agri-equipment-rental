package com.dharti360.api.farmer.service;

import com.dharti360.api.farmer.model.Farmer;
import com.dharti360.api.farmer.repository.FarmerRepository;
import com.dharti360.api.farmer.view.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.Set;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

@Service
public class FarmerService {
    private static final Set<String> LANGUAGES = Set.of("hi", "en", "ml", "other");
    private final FarmerRepository farmers;

    public FarmerService(FarmerRepository farmers) { this.farmers = farmers; }

    @Transactional
    public void create(UUID accountId, FarmerProfileInput input) {
        var farmer = new Farmer(accountId);
        if (input != null) apply(farmer, input);
        farmers.saveAndFlush(farmer);
    }

    @Transactional(readOnly = true)
    public FarmerProfileView get(UUID accountId) {
        return FarmerProfileView.from(find(accountId));
    }

    @Transactional
    public FarmerProfileView update(UUID accountId, FarmerProfileInput input) {
        var farmer = find(accountId);
        apply(farmer, input);
        return FarmerProfileView.from(farmers.saveAndFlush(farmer));
    }

    private Farmer find(UUID accountId) {
        return farmers.findByAccountId(accountId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Farmer profile not found."));
    }

    private void apply(Farmer farmer, FarmerProfileInput input) {
        if (input == null) throw badRequest("Enter your farmer contact details.");
        String phone = clean(input.phone());
        if (phone != null) {
            phone = phone.replaceAll("[\\s-]", "");
            if (phone.startsWith("+91")) phone = phone.substring(3);
        }
        if (phone == null || !phone.matches("[6-9][0-9]{9}")) {
            throw badRequest("Enter a valid Indian mobile number.");
        }
        String village = requiredLocation(input.village(), "village");
        String district = requiredLocation(input.district(), "district");
        String state = requiredLocation(input.state(), "state");
        String pin = clean(input.postalCode());
        if (pin != null && !pin.matches("[1-9][0-9]{5}")) throw badRequest("Enter a valid six-digit PIN code.");
        String language = clean(input.preferredLanguage());
        if (language == null || !LANGUAGES.contains(language)) throw badRequest("Choose a preferred language.");
        BigDecimal area = input.farmAreaAcres();
        if (area == null || area.signum() <= 0 || area.compareTo(new BigDecimal("9999999999.99")) > 0) {
            throw badRequest("Enter a positive farm area in acres.");
        }
        try {
            area = area.setScale(2, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException ex) {
            throw badRequest("Farm area supports up to two decimal places.");
        }
        farmer.updateContact(phone, village, district, state, pin, language, area);
    }

    private String requiredLocation(String value, String label) {
        String cleaned = clean(value);
        if (cleaned == null || cleaned.length() > 100) throw badRequest("Enter a valid " + label + ".");
        return cleaned;
    }

    private String clean(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
