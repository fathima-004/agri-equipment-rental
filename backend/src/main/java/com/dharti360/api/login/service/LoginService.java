package com.dharti360.api.login.service;

import com.dharti360.api.login.model.*;
import com.dharti360.api.farmer.service.FarmerService;
import com.dharti360.api.farmer.view.FarmerProfileInput;
import com.dharti360.api.login.view.*;
import com.dharti360.api.login.repository.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.util.Locale;
import java.util.Optional;

@Service
public class LoginService {
    private final UserRepository users;
    private final InvitationRepository invitations;
    private final EntityManager entities;
    private final FarmerService farmers;

    public LoginService(UserRepository users, InvitationRepository invitations, EntityManager entities, FarmerService farmers) {
        this.users = users;
        this.invitations = invitations;
        this.entities = entities;
        this.farmers = farmers;
    }

    @Transactional
    public AccountView register(String name, Role role, GoogleProfile google, FarmerProfileInput farmerProfile) {
        if (google == null || google.subject() == null || google.subject().isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in with Google first.");
        }
        if (role == null || !role.canSelfRegister()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose farmer, sarpanch or operator.");
        }
        String email = normalize(google.email());
        validate(name, email);
        if (users.existsById(google.subject()) || users.findByEmail(email).isPresent() || invitations.existsById(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This Google account is already registered or invited.");
        }
        if (role == Role.FARMER && farmerProfile == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter your farmer contact details.");
        }
        if (role != Role.FARMER && farmerProfile != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Farmer details require the farmer role.");
        }
        return insertAccount(new UserAccount(name.strip(), email, google.subject(), role), farmerProfile);
    }

    @Transactional
    public InvitationView provisionStaff(String name, String email, Role role) {
        if (role != Role.ADMIN && role != Role.STAFF) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose staff or admin.");
        }
        email = normalize(email);
        validate(name, email);
        if (users.findByEmail(email).isPresent() || invitations.existsById(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account or invitation already exists for this email.");
        }
        var invitation = new AccountInvitation(name.strip(), email, role);
        try {
            entities.persist(invitation);
            entities.flush();
            return InvitationView.from(invitation);
        } catch (PersistenceException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An invitation already exists.", ex);
        }
    }

    @Transactional
    public Optional<AccountView> resolveGoogle(GoogleProfile profile, boolean authoritativeEmail, boolean adminPortal) {
        var linked = users.findById(profile.subject());
        if (linked.isPresent()) return Optional.of(requirePortal(linked.get(), adminPortal));

        String email = normalize(profile.email());
        if (users.findByEmail(email).isPresent()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This email belongs to another Google account.");
        }

        var pending = invitations.lockByEmail(email);
        if (pending.isEmpty()) return Optional.empty();
        if (!authoritativeEmail) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Use the authorized Google email.");
        }
        var invitation = pending.get();
        requirePortal(invitation.getRole(), adminPortal);
        var account = new UserAccount(invitation.getId(), invitation.getName(), email, profile.subject(), invitation.getRole());
        var view = insertAccount(account, null);
        invitations.delete(invitation);
        return Optional.of(view);
    }

    private AccountView insertAccount(UserAccount account, FarmerProfileInput farmerProfile) {
        try {
            // Persist always inserts, so a concurrent duplicate cannot overwrite another role.
            entities.persist(account);
            entities.flush();
            if (account.getRole() == Role.FARMER) farmers.create(account.getId(), farmerProfile);
            return AccountView.from(account);
        } catch (PersistenceException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This Google account already has a role.", ex);
        }
    }

    private AccountView requirePortal(UserAccount account, boolean adminPortal) {
        requirePortal(account.getRole(), adminPortal);
        return AccountView.from(account);
    }

    private void requirePortal(Role role, boolean adminPortal) {
        if (adminPortal && role != Role.ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Use the correct sign-in portal.");
        }
    }

    private void validate(String name, String email) {
        if (name == null || name.isBlank() || name.strip().length() > 100 ||
                email.length() > 254 || !email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a valid name and email.");
        }
    }

    private String normalize(String email) {
        return email == null ? "" : email.strip().toLowerCase(Locale.ROOT);
    }
}
