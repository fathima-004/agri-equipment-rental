package com.dharti360.api.login.service;

import com.dharti360.api.login.model.*;
import com.dharti360.api.login.view.AccountView;
import com.dharti360.api.login.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;

@Service
public class LoginService {
    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final String dummyHash;

    public LoginService(UserRepository users, PasswordEncoder passwords) {
        this.users = users;
        this.passwords = passwords;
        this.dummyHash = passwords.encode("unused-password-for-timing");
    }

    @Transactional
    public AccountView register(String name, String email, String password, Role role, GoogleProfile google) {
        if (role == null || !role.canSelfRegister()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose farmer, sarpanch or operator.");
        }
        return createAccount(name, email, password, role, google);
    }

    @Transactional
    public AccountView provisionStaff(String name, String email, String password, Role role) {
        if (role != Role.ADMIN && role != Role.STAFF) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose staff or admin.");
        }
        if (password == null || password.length() < 12) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use at least 12 characters for staff accounts.");
        }
        return createAccount(name, email, password, role, null);
    }

    private AccountView createAccount(String name, String email, String password, Role role, GoogleProfile google) {
        if (google != null) {
            email = google.email();
        }
        email = normalize(email);
        if (name == null || name.isBlank() || name.strip().length() > 100 ||
                email.length() > 254 || !email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a valid name and email.");
        }
        if (google == null && (password == null || password.length() < 8 ||
                password.getBytes(StandardCharsets.UTF_8).length > 72)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use a password of 8–72 bytes.");
        }
        if (users.findByEmail(email).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account already exists for this email.");
        }
        try {
            var account = new UserAccount(name.strip(), email, google == null ? passwords.encode(password) : null,
                    google == null ? null : google.subject(), role);
            return AccountView.from(users.saveAndFlush(account));
        } catch (DataIntegrityViolationException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account already exists.", ex);
        }
    }

    public AccountView authenticate(String email, String password, boolean adminPortal) {
        var user = users.findByEmail(normalize(email)).orElse(null);
        String hash = user == null || user.getPasswordHash() == null ? dummyHash : user.getPasswordHash();
        boolean valid = password != null && password.getBytes(StandardCharsets.UTF_8).length <= 72
                && passwords.matches(password, hash);
        if (!valid || user == null || user.getPasswordHash() == null ||
                (user.getRole() == Role.ADMIN) != adminPortal) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password.");
        }
        return AccountView.from(user);
    }

    public Optional<AccountView> findGoogleAccount(String subject) {
        return users.findByGoogleSubject(subject)
                .filter(user -> user.getRole().canSelfRegister())
                .map(AccountView::from);
    }

    public boolean emailExists(String email) {
        return users.findByEmail(normalize(email)).isPresent();
    }

    private String normalize(String email) {
        return email == null ? "" : email.strip().toLowerCase(Locale.ROOT);
    }
}
