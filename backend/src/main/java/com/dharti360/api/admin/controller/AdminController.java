package com.dharti360.api.admin.controller;

import com.dharti360.api.admin.service.*;
import com.dharti360.api.admin.view.AdminViews.*;
import com.dharti360.api.login.model.Role;
import com.dharti360.api.login.view.AccountView;
import com.dharti360.api.profile.service.ProfileAccess;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;

/**
 * Admin workspace. /api/admin/** already requires the ADMIN role. Orders, payments and logs are read-only here:
 * there is no endpoint that edits or deletes a placed order or a payment.
 */
@RestController
@RequestMapping("/api/admin")
public class AdminController {
    private final AdminUsers users;
    private final AdminData data;
    private final AdminEquipment equipment;
    private final AdminReports reports;
    private final AdminLog log;

    public AdminController(AdminUsers users, AdminData data, AdminEquipment equipment, AdminReports reports, AdminLog log) {
        this.users = users; this.data = data; this.equipment = equipment; this.reports = reports; this.log = log;
    }

    private static AccountView me(Authentication auth) { return ProfileAccess.require(auth, Role.ADMIN); }

    // People
    @GetMapping("/users")
    public Users users(@RequestParam(required = false) String role, @RequestParam(required = false) String status,
                       @RequestParam(required = false) String q, Authentication auth) {
        return users.list(me(auth), role, status, q);
    }

    @PostMapping("/users")
    @ResponseStatus(HttpStatus.CREATED)
    public InviteRow invite(@RequestBody Invite request, Authentication auth) { return users.invite(me(auth), request); }

    @DeleteMapping("/invitations/{email}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(@PathVariable String email, Authentication auth) { users.revokeInvite(me(auth), email); }

    @DeleteMapping("/users/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@PathVariable UUID id, Authentication auth) { users.remove(me(auth), id); }

    @PostMapping("/users/{id}/ban")
    public UserRow ban(@PathVariable UUID id, @RequestBody Ban request, Authentication auth) { return users.ban(me(auth), id, request); }

    @PostMapping("/users/{id}/unban")
    public UserRow unban(@PathVariable UUID id, Authentication auth) { return users.unban(me(auth), id); }

    // Money and rentals (read-only)
    @GetMapping("/orders")
    public Page orders(@RequestParam Map<String, String> filters, Authentication auth) { me(auth); return data.orders(filters); }

    @GetMapping("/transactions")
    public Page transactions(@RequestParam Map<String, String> filters, Authentication auth) { me(auth); return data.payments(filters); }

    @GetMapping("/tables")
    public List<TableInfo> tables(Authentication auth) { me(auth); return data.tables(); }

    @GetMapping("/tables/{name}")
    public Page table(@PathVariable String name, @RequestParam Map<String, String> filters, Authentication auth) {
        me(auth);
        return data.table(name, filters);
    }

    // Catalogue
    @GetMapping("/equipment")
    public List<EquipmentRow> equipment(Authentication auth) { me(auth); return equipment.list(); }

    @PostMapping("/equipment")
    @ResponseStatus(HttpStatus.CREATED)
    public EquipmentRow create(@RequestBody NewType request, Authentication auth) { return equipment.create(me(auth), request); }

    @PostMapping("/equipment/{type}/units")
    public EquipmentRow addUnits(@PathVariable String type, @RequestBody NewUnits request, Authentication auth) {
        return equipment.addUnits(me(auth), type, request);
    }

    @PostMapping("/equipment/{type}/price")
    public EquipmentRow reprice(@PathVariable String type, @RequestBody PriceChange request, Authentication auth) {
        return equipment.reprice(me(auth), type, request);
    }

    // Reports
    @GetMapping("/reports")
    public Map<String, Object> report(@RequestParam(required = false) String from, @RequestParam(required = false) String to,
                                      Authentication auth) {
        me(auth);
        return reports.business(AdminReports.range(from, to));
    }

    @GetMapping("/insights/{type}")
    public Map<String, Object> insight(@PathVariable String type, @RequestParam(required = false) String from,
                                       @RequestParam(required = false) String to, Authentication auth) {
        me(auth);
        return reports.insight(type, AdminReports.range(from, to));
    }

    @GetMapping("/log")
    public List<ActionRow> log(Authentication auth) { me(auth); return log.recent(); }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> error(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode())
                .body(Map.of("message", error.getReason() == null ? "Request failed." : error.getReason()));
    }
}
