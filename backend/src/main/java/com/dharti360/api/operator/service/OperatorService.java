package com.dharti360.api.operator.service;

import com.dharti360.api.operator.model.Operator;
import com.dharti360.api.operator.repository.OperatorRepository;
import com.dharti360.api.operator.view.*;
import com.dharti360.api.profile.service.ContactValidation;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;

@Service
public class OperatorService {
    private static final Set<String> EQUIPMENT = Set.of("TRACTOR", "SEED_DRILL", "HARVESTER", "STRAW_REAPER",
            "SPRAYER", "ROTAVATOR", "OTHER");
    private final OperatorRepository profiles;

    public OperatorService(OperatorRepository profiles) { this.profiles = profiles; }

    @Transactional
    public void create(UUID accountId, OperatorProfileInput input) {
        var profile = new Operator(accountId);
        if (input != null) apply(profile, input);
        profiles.saveAndFlush(profile);
    }

    @Transactional(readOnly = true)
    public OperatorProfileView get(UUID accountId) { return OperatorProfileView.from(find(accountId)); }

    @Transactional
    public OperatorProfileView update(UUID accountId, OperatorProfileInput input) {
        var profile = find(accountId);
        apply(profile, input);
        return OperatorProfileView.from(profiles.saveAndFlush(profile));
    }

    private void apply(Operator profile, OperatorProfileInput input) {
        if (input == null) throw ContactValidation.badRequest("Enter your Operator profile details.");
        var equipment = input.equipmentTypes();
        if (equipment == null || equipment.isEmpty() || equipment.size() > EQUIPMENT.size()
                || equipment.stream().anyMatch(item -> item == null || !EQUIPMENT.contains(item))) {
            throw ContactValidation.badRequest("Choose at least one supported equipment type.");
        }
        Integer years = input.yearsExperience();
        if (years == null || years < 0 || years > 80) {
            throw ContactValidation.badRequest("Enter years of experience between 0 and 80.");
        }
        profile.update(ContactValidation.validate(input.contact()), List.copyOf(new LinkedHashSet<>(equipment)), years);
    }

    private Operator find(UUID accountId) {
        return profiles.findByAccountId(accountId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Operator profile not found."));
    }
}
