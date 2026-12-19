package com.dharti360.api.login.service;

import com.dharti360.api.login.model.*;
import com.dharti360.api.login.view.AccountView;
import com.dharti360.api.login.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.util.Locale;
import java.util.Optional;

@Service
public class LoginService {
    private final UserRepository users;

    public LoginService(UserRepository users) { this.users = users; }

    @Transactional
    public AccountView register(String name, Role role, GoogleProfile google) {
        if (google == null || google.subject() == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in with Google first.");
        }
        if (role == null || !role.canSelfRegister()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose farmer, sarpanch or operator.");
        }
        return createAccount(name, google.email(), role, google.subject());
    }

    @Transactional
    public AccountView provisionStaff(String name, String email, Role role) {
        if (role != Role.ADMIN && role != Role.STAFF) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose staff or admin.");
        }
        return createAccount(name, email, role, null);
    }

    private AccountView createAccount(String name, String email, Role role, String subject) {
        email = normalize(email);
        if (name == null || name.isBlank() || name.strip().length() > 100 ||
                email.length() > 254 || !email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a valid name and email.");
        }
        if (users.findByEmail(email).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account already exists for this email.");
        }
        try {
            return AccountView.from(users.saveAndFlush(new UserAccount(name.strip(), email, subject, role)));
        } catch (DataIntegrityViolationException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account already exists.", ex);
        }
    }

    @Transactional
    public Optional<AccountView> resolveGoogle(GoogleProfile profile, boolean authoritativeEmail, boolean adminPortal) {
        var linked = users.findByGoogleSubject(profile.subject());
        if (linked.isPresent()) {
            return Optional.of(requirePortal(linked.get(), adminPortal));
        }

        // Only an authoritative Gmail or Workspace address may claim a pre-provisioned account.
        var invited = users.lockByEmail(normalize(profile.email()));
        if (invited.isEmpty()) return Optional.empty();
        var account = invited.get();
        if (!authoritativeEmail || (account.getGoogleSubject() != null &&
                !account.getGoogleSubject().equals(profile.subject()))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This email belongs to another account.");
        }
        requirePortal(account, adminPortal);
        account.linkGoogle(profile.subject());
        return Optional.of(AccountView.from(users.saveAndFlush(account)));
    }

    private AccountView requirePortal(UserAccount account, boolean adminPortal) {
        if ((account.getRole() == Role.ADMIN) != adminPortal) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Use the correct sign-in portal.");
        }
        return AccountView.from(account);
    }

    private String normalize(String email) {
        return email == null ? "" : email.strip().toLowerCase(Locale.ROOT);
    }
}
