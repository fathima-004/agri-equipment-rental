package com.dharti360.api.sarpanch.service;

import com.dharti360.api.profile.service.ContactValidation;
import com.dharti360.api.sarpanch.model.Sarpanch;
import com.dharti360.api.sarpanch.repository.SarpanchRepository;
import com.dharti360.api.sarpanch.view.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.UUID;

@Service
public class SarpanchService {
    private final SarpanchRepository profiles;

    public SarpanchService(SarpanchRepository profiles) { this.profiles = profiles; }

    @Transactional
    public void create(UUID accountId, SarpanchProfileInput input) {
        var profile = new Sarpanch(accountId);
        if (input != null) apply(profile, input);
        profiles.saveAndFlush(profile);
    }

    @Transactional(readOnly = true)
    public SarpanchProfileView get(UUID accountId) { return SarpanchProfileView.from(find(accountId)); }

    @Transactional
    public SarpanchProfileView update(UUID accountId, SarpanchProfileInput input) {
        var profile = find(accountId);
        apply(profile, input);
        return SarpanchProfileView.from(profiles.saveAndFlush(profile));
    }

    private void apply(Sarpanch profile, SarpanchProfileInput input) {
        if (input == null) throw ContactValidation.badRequest("Enter your Sarpanch profile details.");
        profile.update(ContactValidation.validate(input.contact()),
                ContactValidation.text(input.gramPanchayatName(), "gram panchayat name", 100));
    }

    private Sarpanch find(UUID accountId) {
        return profiles.findByAccountId(accountId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Sarpanch profile not found."));
    }
}
