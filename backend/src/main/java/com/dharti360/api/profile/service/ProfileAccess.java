package com.dharti360.api.profile.service;

import com.dharti360.api.login.model.Role;
import com.dharti360.api.login.view.AccountView;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.server.ResponseStatusException;

public final class ProfileAccess {
    private ProfileAccess() {}

    public static AccountView require(Authentication authentication, Role role) {
        if (authentication == null || !(authentication.getPrincipal() instanceof AccountView account)
                || account.role() != role) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This profile requires the matching account role.");
        }
        return account;
    }
}
