package com.dharti360.api.login;

import com.dharti360.api.login.model.*;
import com.dharti360.api.farmer.view.FarmerProfileInput;
import com.dharti360.api.farmer.service.FarmerService;
import com.dharti360.api.login.service.LoginService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.web.server.ResponseStatusException;
import java.net.CookieManager;
import java.math.BigDecimal;
import java.util.List;
import com.dharti360.api.profile.view.ContactInput;
import com.dharti360.api.sarpanch.view.SarpanchProfileInput;
import com.dharti360.api.sarpanch.service.SarpanchService;
import com.dharti360.api.operator.view.OperatorProfileInput;
import com.dharti360.api.operator.service.OperatorService;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.regex.Pattern;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:google-auth-test",
        "DHARTI_ADMIN_EMAIL=admin@gmail.com"
})
class LoginIntegrationTest {
    @LocalServerPort int port;
    @Autowired LoginService login;
    @Autowired FarmerService farmers;
    @Autowired SarpanchService sarpanches;
    @Autowired OperatorService operators;
    private static final ContactInput CONTACT = new ContactInput("9876543210", "Rampur", "Indore", "Madhya Pradesh", "453001", "hi");
    private static final FarmerProfileInput FARMER_DETAILS = new FarmerProfileInput("9876543210", "Rampur", "Indore", "Madhya Pradesh", "453001", "hi", new BigDecimal("2.50"));
    @Autowired javax.sql.DataSource dataSource;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;

    @Test
    void googleIdentityRegistrationAndRoleRestrictions() {
        for (Role role : new Role[]{Role.FARMER, Role.SARPANCH, Role.OPERATOR}) {
            var profile = new GoogleProfile("sub-" + role, role.name().toLowerCase() + "@gmail.com", "Test User");
            assertTrue(login.resolveGoogle(profile, true, false).isEmpty());
            var account = register("Test User", role, profile, role == Role.FARMER ? FARMER_DETAILS : null);
            assertEquals(role, account.role());
            assertEquals("/" + role.name().toLowerCase(java.util.Locale.ROOT), account.homePath());
            assertEquals(account.id(), login.resolveGoogle(profile, true, false).orElseThrow().id());
            assertThrows(ResponseStatusException.class, () -> register("Duplicate", role, profile, role == Role.FARMER ? FARMER_DETAILS : null));
            assertThrows(ResponseStatusException.class, () -> login.resolveGoogle(profile, true, true));
        }
        var profile = new GoogleProfile("intruder", "intruder@gmail.com", "Intruder");
        assertThrows(ResponseStatusException.class, () -> register("Intruder", Role.ADMIN, profile, null));
        assertThrows(ResponseStatusException.class, () -> register("Intruder", Role.STAFF, profile, null));
        assertThrows(ResponseStatusException.class, () -> register("No Google", Role.FARMER, null, FARMER_DETAILS));
    }

    @Test
    void googleSubjectIsThePrimaryKeyAndCannotAcquireAnotherRole() throws Exception {
        try (var connection = dataSource.getConnection();
             var keys = connection.getMetaData().getPrimaryKeys(null, connection.getSchema(), "USER_ACCOUNTS")) {
            assertTrue(keys.next());
            assertEquals("GOOGLE_SUBJECT", keys.getString("COLUMN_NAME"));
            assertFalse(keys.next());
        }

        var profile = new GoogleProfile("one-person", "person@gmail.com", "One Person");
        var account = register("One Person", Role.FARMER, profile, FARMER_DETAILS);
        assertThrows(ResponseStatusException.class, () -> register("One Person", Role.SARPANCH, profile, null));
        var changedEmail = new GoogleProfile(profile.subject(), "new-email@gmail.com", profile.name());
        assertThrows(ResponseStatusException.class, () -> register("One Person", Role.OPERATOR, changedEmail, null));
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class, () ->
                jdbc.update("INSERT INTO user_accounts (google_subject,id,name,email,role) VALUES (?,?,?,?,?)",
                        profile.subject(), java.util.UUID.randomUUID(), "Duplicate", "different@gmail.com", "OPERATOR"));
        assertEquals(account.id(), login.resolveGoogle(changedEmail, true, false).orElseThrow().id());
        assertEquals(Role.FARMER, login.resolveGoogle(profile, true, false).orElseThrow().role());
    }
    @Test
    void farmerRegistrationSavesContactProfileAndInvalidInputRollsBack() {
        var details = new FarmerProfileInput("+91 9876543210", "Rampur", "Indore", "Madhya Pradesh", "453001", "hi", new BigDecimal("2.50"));
        var google = new GoogleProfile("farmer-profile", "profile@gmail.com", "Profile User");
        var account = register("Profile User", Role.FARMER, google, details);
        var farmer = farmers.get(account.id());
        assertNotNull(farmer.farmerId());
        assertEquals("9876543210", farmer.phone());
        assertEquals("Rampur", farmer.village());
        assertEquals(new BigDecimal("2.50"), farmer.farmAreaAcres());
        assertTrue(farmer.complete());

        var edited = farmers.update(account.id(), new FarmerProfileInput("9876543211", "Rampur", "Indore", "Madhya Pradesh", "453002", "en", new BigDecimal("3.75")));
        assertEquals(farmer.farmerId(), edited.farmerId());
        assertEquals("en", edited.preferredLanguage());
        assertEquals("453002", edited.postalCode());
        assertEquals(new BigDecimal("3.75"), edited.farmAreaAcres());
        assertEquals("9876543211", farmers.get(account.id()).phone());
        assertThrows(ResponseStatusException.class, () -> farmers.update(account.id(),
                new FarmerProfileInput("9876543211", "Rampur", "Indore", "Madhya Pradesh", null, "en", new BigDecimal("3.75"))));
        assertThrows(ResponseStatusException.class, () -> farmers.update(account.id(),
                new FarmerProfileInput("9876543211", "Rampur", "Indore", "Madhya Pradesh", "012345", "en", new BigDecimal("3.75"))));
        assertEquals("453002", farmers.get(account.id()).postalCode());
        var missingPin = new GoogleProfile("missing-pin", "missing-pin@gmail.com", "Missing Pin");
        assertThrows(ResponseStatusException.class, () -> register("Missing Pin", Role.FARMER, missingPin,
                new FarmerProfileInput("9876543210", "Rampur", "Indore", "Madhya Pradesh", "", "hi", new BigDecimal("2.00"))));
        assertTrue(login.resolveGoogle(missingPin, true, false).isEmpty());

        var invalid = new GoogleProfile("invalid-farmer", "invalid-farmer@gmail.com", "Invalid Farmer");
        assertThrows(ResponseStatusException.class, () -> register("Invalid Farmer", Role.FARMER, invalid,
                new FarmerProfileInput("123", "Rampur", "Indore", "Madhya Pradesh", "453001", "hi", new BigDecimal("2.00"))));
        assertTrue(login.resolveGoogle(invalid, true, false).isEmpty());
        assertThrows(ResponseStatusException.class, () -> farmers.update(account.id(), new FarmerProfileInput("9876543210", "Rampur", "Indore", "Madhya Pradesh", "453001", "hi", new BigDecimal("-1"))));
    }
    @Test
    void invitedAccountsOnlyLinkToAuthoritativeGoogleIdentity() {
        var admin = new GoogleProfile("admin-sub", "admin@gmail.com", "Admin");
        assertThrows(ResponseStatusException.class, () -> login.resolveGoogle(admin, false, true));
        assertEquals("/admin", login.resolveGoogle(admin, true, false).orElseThrow().homePath());
        assertEquals(Role.ADMIN, login.resolveGoogle(admin, true, true).orElseThrow().role());
        assertThrows(ResponseStatusException.class, () ->
                login.resolveGoogle(new GoogleProfile("other-sub", admin.email(), "Other"), true, true));
        var staff = login.provisionStaff("Staff", "staff@example.test", Role.STAFF);
        var staffProfile = new GoogleProfile("staff-sub", staff.email(), "Staff");
        assertThrows(ResponseStatusException.class, () -> login.resolveGoogle(staffProfile, false, false));
        var staffAccount = login.resolveGoogle(staffProfile, true, false).orElseThrow();
        assertEquals(staff.id(), staffAccount.id());
        assertEquals("/staff", staffAccount.homePath());
    }

    @Test
    void anonymousRegistrationAndPasswordLoginCannotCreateSessions() throws Exception {
        HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL))
                .followRedirects(HttpClient.Redirect.NEVER).build();
        assertEquals(401, get(client, "/api/login/me").statusCode());
        assertEquals(401, post(client, "/api/login/register", "{\"name\":\"Test\",\"role\":\"FARMER\"}").statusCode());
        assertEquals(401, post(client, "/api/login/password", "{\"email\":\"admin@gmail.com\",\"password\":\"test\"}").statusCode());
        assertEquals(401, post(client, "/api/admin/accounts", "{\"name\":\"Test\",\"role\":\"ADMIN\",\"email\":\"intruder@gmail.com\"}").statusCode());
    }

    @Test
    void sarpanchAndOperatorRegistrationPersistTheirOwnProfiles() {
        var sarpanchInput = new SarpanchProfileInput(CONTACT, "Rampur Gram Panchayat");
        var sarpanchGoogle = new GoogleProfile("sarpanch-profile", "sarpanch-profile@gmail.com", "Sarpanch");
        var sarpanchAccount = login.register("Sarpanch", Role.SARPANCH, sarpanchGoogle, null, sarpanchInput, null);
        var sarpanch = sarpanches.get(sarpanchAccount.id());
        assertNotNull(sarpanch.sarpanchId());
        assertEquals("Rampur Gram Panchayat", sarpanch.gramPanchayatName());
        assertEquals("453001", sarpanch.contact().postalCode());
        assertTrue(sarpanch.complete());
        assertEquals(sarpanch.sarpanchId(), sarpanches.update(sarpanchAccount.id(),
                new SarpanchProfileInput(CONTACT, "New Gram Panchayat")).sarpanchId());

        var operatorInput = new OperatorProfileInput(CONTACT, List.of("TRACTOR", "HARVESTER"), 5);
        var operatorGoogle = new GoogleProfile("operator-profile", "operator-profile@gmail.com", "Operator");
        var operatorAccount = login.register("Operator", Role.OPERATOR, operatorGoogle, null, null, operatorInput);
        var operator = operators.get(operatorAccount.id());
        assertNotNull(operator.operatorId());
        assertEquals(List.of("TRACTOR", "HARVESTER"), operator.equipmentTypes());
        assertEquals(5, operator.yearsExperience());
        assertTrue(operator.complete());
        assertEquals(List.of("SEED_DRILL"), operators.update(operatorAccount.id(),
                new OperatorProfileInput(CONTACT, List.of("SEED_DRILL"), 6)).equipmentTypes());
        assertThrows(ResponseStatusException.class, () -> operators.get(sarpanchAccount.id()));
        assertThrows(ResponseStatusException.class, () -> sarpanches.get(operatorAccount.id()));

        var invalid = new GoogleProfile("invalid-operator", "invalid-operator@gmail.com", "Invalid");
        assertThrows(ResponseStatusException.class, () -> login.register("Invalid", Role.OPERATOR, invalid,
                null, null, new OperatorProfileInput(CONTACT, List.of(), 5)));
        assertTrue(login.resolveGoogle(invalid, true, false).isEmpty());
        assertThrows(ResponseStatusException.class, () -> login.register("Invalid", Role.SARPANCH, invalid,
                null, null, operatorInput));
        assertTrue(login.resolveGoogle(invalid, true, false).isEmpty());
    }

    private com.dharti360.api.login.view.AccountView register(String name, Role role, GoogleProfile google,
                                                             FarmerProfileInput farmer) {
        return login.register(name, role, google, farmer,
                role == Role.SARPANCH ? new SarpanchProfileInput(CONTACT, "Rampur Gram Panchayat") : null,
                role == Role.OPERATOR ? new OperatorProfileInput(CONTACT, List.of("TRACTOR"), 2) : null);
    }
    private URI uri(String path) { return URI.create("http://localhost:" + port + path); }

    private HttpResponse<String> get(HttpClient client, String path) throws Exception {
        return client.send(HttpRequest.newBuilder(uri(path)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> post(HttpClient client, String path, String json) throws Exception {
        var csrf = get(client, "/api/login/csrf");
        assertEquals(200, csrf.statusCode());
        var token = Pattern.compile("\"token\"\\s*:\\s*\"([^\"]+)\"").matcher(csrf.body());
        assertTrue(token.find());
        var request = HttpRequest.newBuilder(uri(path)).header("Content-Type", "application/json")
                .header("X-CSRF-TOKEN", token.group(1)).POST(HttpRequest.BodyPublishers.ofString(json)).build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
