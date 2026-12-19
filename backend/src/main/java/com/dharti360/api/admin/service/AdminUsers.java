package com.dharti360.api.admin.service;

import com.dharti360.api.admin.repository.AccountLookup;
import com.dharti360.api.admin.view.AdminViews.*;
import com.dharti360.api.login.model.*;
import com.dharti360.api.login.repository.InvitationRepository;
import com.dharti360.api.login.service.LoginService;
import com.dharti360.api.login.view.AccountView;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;

/** Accounts: list and filter everyone, invite or remove staff and admins, suspend anyone but yourself. */
@Service
public class AdminUsers {
    private final AccountLookup accounts;
    private final InvitationRepository invitations;
    private final LoginService login;
    private final AdminLog log;
    private final JdbcTemplate jdbc;

    public AdminUsers(AccountLookup accounts, InvitationRepository invitations, LoginService login, AdminLog log, JdbcTemplate jdbc) {
        this.accounts = accounts; this.invitations = invitations; this.login = login; this.log = log; this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public Users list(AccountView me, String role, String status, String q) {
        Map<UUID, String[]> contact = new HashMap<>();
        for (String table : List.of("farmers", "operators", "sarpanches")) {
            jdbc.query("SELECT account_id, phone, village FROM " + table, rs -> {
                contact.put(rs.getObject(1, UUID.class), new String[]{rs.getString(2), rs.getString(3)});
            });
        }
        String needle = q == null ? "" : q.strip().toLowerCase(Locale.ROOT);
        List<UserRow> rows = accounts.findAll().stream()
                .filter(u -> role == null || role.isBlank() || u.getRole().name().equalsIgnoreCase(role))
                .filter(u -> status == null || status.isBlank() || (status.equalsIgnoreCase("BANNED") == u.isBanned()))
                .filter(u -> needle.isEmpty() || u.getName().toLowerCase(Locale.ROOT).contains(needle)
                        || u.getEmail().contains(needle)
                        || Optional.ofNullable(contact.get(u.getId())).map(c -> String.join(" ", Objects.toString(c[0], ""), Objects.toString(c[1], "")).toLowerCase(Locale.ROOT).contains(needle)).orElse(false))
                .sorted(Comparator.comparing((UserAccount u) -> u.getRole().ordinal()).reversed().thenComparing(UserAccount::getName))
                .map(u -> {
                    String[] c = contact.getOrDefault(u.getId(), new String[2]);
                    return new UserRow(u.getId(), u.getName(), u.getEmail(), u.getRole().name(), u.isBanned() ? "BANNED" : "ACTIVE",
                            u.getBannedAt(), u.getBanReason(), c[0], c[1], u.getId().equals(me.id()));
                }).toList();
        List<InviteRow> invites = invitations.findAll().stream()
                .map(i -> new InviteRow(i.getId(), i.getName(), i.getEmail(), i.getRole().name())).toList();
        return new Users(rows, invites);
    }

    @Transactional
    public InviteRow invite(AccountView me, Invite request) {
        if (request == null || request.role() == null) throw bad("Choose staff or admin.");
        Role role;
        try { role = Role.valueOf(request.role().toUpperCase(Locale.ROOT)); } catch (IllegalArgumentException e) { throw bad("Choose staff or admin."); }
        var created = login.provisionStaff(request.name(), request.email(), role);
        log.record(me, "INVITE", created.email(), null, role.name(), created.name());
        return new InviteRow(created.id(), created.name(), created.email(), role.name());
    }

    @Transactional
    public void revokeInvite(AccountView me, String email) {
        var invite = invitations.findById(email.strip().toLowerCase(Locale.ROOT))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Invitation not found."));
        invitations.delete(invite);
        log.record(me, "REVOKE_INVITE", invite.getEmail(), invite.getRole().name(), null, invite.getName());
    }

    /** Only staff and admin accounts can be removed; farmers, sarpanches and operators have history, so they are suspended. */
    @Transactional
    public void remove(AccountView me, UUID id) {
        UserAccount target = find(id);
        if (target.getId().equals(me.id())) throw conflict("You cannot remove your own account.");
        if (target.getRole() != Role.STAFF && target.getRole() != Role.ADMIN)
            throw conflict("Farmer, sarpanch and operator accounts keep their history. Suspend them instead.");
        accounts.delete(target);
        log.record(me, "REMOVE_ACCOUNT", target.getEmail(), target.getRole().name(), null, target.getName());
    }

    @Transactional
    public UserRow ban(AccountView me, UUID id, Ban request) {
        UserAccount target = find(id);
        if (target.getId().equals(me.id())) throw conflict("You cannot suspend your own account.");
        if (target.isBanned()) throw conflict("This account is already suspended.");
        String reason = request == null || request.reason() == null ? "" : request.reason().strip();
        if (reason.length() < 3) throw bad("Give a reason for the suspension.");
        if (reason.length() > 200) throw bad("Keep the reason under 200 characters.");
        target.ban(reason);
        accounts.save(target);
        log.record(me, "BAN", target.getEmail(), "ACTIVE", "BANNED", reason);
        return row(target, me);
    }

    @Transactional
    public UserRow unban(AccountView me, UUID id) {
        UserAccount target = find(id);
        if (!target.isBanned()) throw conflict("This account is not suspended.");
        target.unban();
        accounts.save(target);
        log.record(me, "UNBAN", target.getEmail(), "BANNED", "ACTIVE", null);
        return row(target, me);
    }

    private UserRow row(UserAccount u, AccountView me) {
        return new UserRow(u.getId(), u.getName(), u.getEmail(), u.getRole().name(), u.isBanned() ? "BANNED" : "ACTIVE",
                u.getBannedAt(), u.getBanReason(), null, null, u.getId().equals(me.id()));
    }

    private UserAccount find(UUID id) {
        return accounts.byAccountId(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found."));
    }

    static ResponseStatusException bad(String m) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, m); }
    static ResponseStatusException conflict(String m) { return new ResponseStatusException(HttpStatus.CONFLICT, m); }
}
