package com.dharti360.api.login;

import com.dharti360.api.login.model.*;
import com.dharti360.api.login.service.LoginService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.web.server.ResponseStatusException;
import java.net.CookieManager;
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

    @Test
    void googleIdentityRegistrationAndRoleRestrictions() {
        for (Role role : new Role[]{Role.FARMER, Role.SARPANCH, Role.OPERATOR}) {
            var profile = new GoogleProfile("sub-" + role, role.name().toLowerCase() + "@gmail.com", "Test User");
            assertTrue(login.resolveGoogle(profile, true, false).isEmpty());
            var account = login.register("Test User", role, profile);
            assertEquals(role, account.role());
            assertEquals(account.id(), login.resolveGoogle(profile, true, false).orElseThrow().id());
            assertThrows(ResponseStatusException.class, () -> login.register("Duplicate", role, profile));
            assertThrows(ResponseStatusException.class, () -> login.resolveGoogle(profile, true, true));
        }
        var profile = new GoogleProfile("intruder", "intruder@gmail.com", "Intruder");
        assertThrows(ResponseStatusException.class, () -> login.register("Intruder", Role.ADMIN, profile));
        assertThrows(ResponseStatusException.class, () -> login.register("Intruder", Role.STAFF, profile));
        assertThrows(ResponseStatusException.class, () -> login.register("No Google", Role.FARMER, null));
    }

    @Test
    void invitedAccountsOnlyLinkToAuthoritativeGoogleIdentity() {
        var admin = new GoogleProfile("admin-sub", "admin@gmail.com", "Admin");
        assertThrows(ResponseStatusException.class, () -> login.resolveGoogle(admin, false, true));
        assertThrows(ResponseStatusException.class, () -> login.resolveGoogle(admin, true, false));
        assertEquals(Role.ADMIN, login.resolveGoogle(admin, true, true).orElseThrow().role());
        assertThrows(ResponseStatusException.class, () ->
                login.resolveGoogle(new GoogleProfile("other-sub", admin.email(), "Other"), true, true));
        var staff = login.provisionStaff("Staff", "staff@example.test", Role.STAFF);
        var staffProfile = new GoogleProfile("staff-sub", staff.email(), "Staff");
        assertThrows(ResponseStatusException.class, () -> login.resolveGoogle(staffProfile, false, false));
        assertEquals(staff.id(), login.resolveGoogle(staffProfile, true, false).orElseThrow().id());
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
