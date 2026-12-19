package com.dharti360.api.login.view;

import com.dharti360.api.login.model.UserAccount;
import com.dharti360.api.login.model.Role;
import java.io.Serializable;
import java.util.UUID;

public record AccountView(UUID id, String name, String email, Role role, String homePath) implements Serializable {
    public static AccountView from(UserAccount account) {
        return new AccountView(account.getId(), account.getName(), account.getEmail(), account.getRole(),
                account.getRole().homePath());
    }
}
