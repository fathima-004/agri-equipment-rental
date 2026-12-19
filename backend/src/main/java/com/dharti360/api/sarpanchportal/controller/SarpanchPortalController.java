package com.dharti360.api.sarpanchportal.controller;

import com.dharti360.api.login.model.Role;
import com.dharti360.api.payment.view.PaymentViews.CheckoutView;
import com.dharti360.api.profile.service.ProfileAccess;
import com.dharti360.api.sarpanchportal.service.SarpanchPortalService;
import com.dharti360.api.sarpanchportal.view.GroupViews.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/sarpanch/portal")
public class SarpanchPortalController {
    private final SarpanchPortalService portal;
    public SarpanchPortalController(SarpanchPortalService portal) { this.portal = portal; }

    private com.dharti360.api.login.view.AccountView me(Authentication auth) { return ProfileAccess.require(auth, Role.SARPANCH); }

    @GetMapping("/home") public Home home(Authentication auth) { return portal.home(me(auth)); }
    @GetMapping("/search") public List<Found> search(@RequestParam String q, Authentication auth) { return portal.search(me(auth), q); }
    @PostMapping("/members") public List<Member> add(@RequestBody AddMember body, Authentication auth) { return portal.addExisting(me(auth), body); }
    @PostMapping("/members/new") public List<Member> addNew(@RequestBody NewFarmer body, Authentication auth) { return portal.addNew(me(auth), body); }
    @DeleteMapping("/members/{farmerId}") public List<Member> remove(@PathVariable String farmerId, Authentication auth) { return portal.removeMember(me(auth), farmerId); }

    @GetMapping("/availability") public List<DayFree> free(@RequestParam String day, Authentication auth) { me(auth); return portal.availability(day); }
    @GetMapping("/groups") public List<Group> groups(Authentication auth) { return portal.groups(me(auth)); }
    @PostMapping("/groups")
    public Group book(@RequestBody GroupRequest body, @RequestHeader(value = "Idempotency-Key", required = false) String key, Authentication auth) {
        return portal.book(me(auth), body, key);
    }
    @PostMapping("/groups/{id}/checkout") public List<CheckoutView> checkout(@PathVariable Long id, Authentication auth) { return portal.checkout(me(auth), id); }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> error(ResponseStatusException e) {
        return ResponseEntity.status(e.getStatusCode()).body(Map.of("message", e.getReason() == null ? "Request failed." : e.getReason()));
    }
}
