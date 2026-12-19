package com.dharti360.api.operatorportal.controller;

import com.dharti360.api.login.model.Role;
import com.dharti360.api.login.view.AccountView;
import com.dharti360.api.operatorportal.service.OperatorPortalService;
import com.dharti360.api.operatorportal.view.OperatorViews.*;
import com.dharti360.api.profile.service.ProfileAccess;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;
import java.util.Map;

/** Operator workspace. /api/operator/** already requires the OPERATOR role. */
@RestController
@RequestMapping("/api/operator/portal")
public class OperatorPortalController {
    private final OperatorPortalService portal;

    public OperatorPortalController(OperatorPortalService portal) { this.portal = portal; }

    private static AccountView me(Authentication auth) { return ProfileAccess.require(auth, Role.OPERATOR); }

    /** Today's jobs (machine, field, farmer) and the coming week. */
    @GetMapping("/home")
    public Home home(Authentication auth) { return portal.home(me(auth)); }

    @PostMapping("/jobs/{id}/start")
    public Job start(@PathVariable Long id, Authentication auth) { return portal.start(me(auth), id); }

    @PostMapping("/jobs/{id}/finish")
    public Job finish(@PathVariable Long id, Authentication auth) { return portal.finish(me(auth), id); }

    @GetMapping("/leaves")
    public List<LeaveRow> leaves(Authentication auth) { return portal.leaves(me(auth)); }

    @PostMapping("/leaves")
    @ResponseStatus(HttpStatus.CREATED)
    public LeaveResult applyLeave(@RequestBody LeaveRequest request, Authentication auth) { return portal.applyLeave(me(auth), request); }

    @PostMapping("/leaves/{id}/cancel")
    public LeaveRow cancelLeave(@PathVariable Long id, Authentication auth) { return portal.cancelLeave(me(auth), id); }

    @GetMapping("/earnings")
    public Earnings earnings(Authentication auth) { return portal.earnings(me(auth)); }

    @GetMapping("/vehicles")
    public List<Vehicle> vehicles(Authentication auth) { return portal.vehicles(me(auth)); }

    @GetMapping("/complaints")
    public List<ComplaintRow> complaints(Authentication auth) { return portal.complaints(me(auth)); }

    @PostMapping("/complaints")
    @ResponseStatus(HttpStatus.CREATED)
    public ComplaintRow complain(@RequestBody ComplaintRequest request, Authentication auth) { return portal.complain(me(auth), request); }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> error(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode())
                .body(Map.of("message", error.getReason() == null ? "Request failed." : error.getReason()));
    }
}
