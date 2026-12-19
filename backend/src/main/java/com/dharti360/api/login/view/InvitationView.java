package com.dharti360.api.login.view;

import com.dharti360.api.login.model.AccountInvitation;
import com.dharti360.api.login.model.Role;
import java.util.UUID;

public record InvitationView(UUID id, String name, String email, Role role) {
    public static InvitationView from(AccountInvitation invitation) {
        return new InvitationView(invitation.getId(), invitation.getName(), invitation.getEmail(), invitation.getRole());
    }
}
