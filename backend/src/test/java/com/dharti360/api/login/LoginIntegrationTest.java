package com.dharti360.api.login;

import com.dharti360.api.login.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.regex.Pattern;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:auth-test",
        "DHARTI_ADMIN_EMAIL=admin@example.test",
        "DHARTI_ADMIN_PASSWORD=test-admin-password-123"
})
class LoginIntegrationTest {
    @LocalServerPort int port;
    @Autowired UserRepository users;

    @Test
    void publicRolesAndSessions() throws Exception {
        for (String role : new String[]{"FARMER", "SARPANCH", "OPERATOR"}) {
            HttpClient client = client();
            String email = role.toLowerCase() + "@example.test";
            String registration = registration(email, role);
            assertEquals(201, post(client, "/api/login/register", registration).statusCode());
            var account = get(client, "/api/login/me");
            assertEquals(200, account.statusCode());
            assertTrue(account.body().contains("\"" + role + "\""));
            assertFalse(account.body().contains("passwordHash"));
            assertNotEquals("test-user-password", users.findByEmail(email).orElseThrow().getPasswordHash());
            assertEquals(403, post(client, "/api/admin/accounts", registration("blocked@example.test", "ADMIN")).statusCode());
            assertEquals(204, post(client, "/api/login/logout", "{}").statusCode());
            assertEquals(401, get(client, "/api/login/me").statusCode());
            assertEquals(200, post(client, "/api/login/password", credentials(email, "test-user-password", false)).statusCode());
            assertEquals(409, post(client, "/api/login/register", registration).statusCode());
            assertEquals(401, post(client, "/api/login/password", credentials(email, "bad", false)).statusCode());
        }
    }

    @Test
    void onlyAdminCanProvisionPrivilegedAccounts() throws Exception {
        HttpClient client = client();
        assertEquals(400, post(client, "/api/login/register", registration("bad@example.test", "ADMIN")).statusCode());
        assertEquals(400, post(client, "/api/login/register", registration("bad@example.test", "STAFF")).statusCode());
        assertEquals(401, post(client, "/api/login/password", credentials("admin@example.test", "test-admin-password-123", false)).statusCode());
        assertEquals(200, post(client, "/api/login/password", credentials("admin@example.test", "test-admin-password-123", true)).statusCode());
        assertEquals(201, post(client, "/api/admin/accounts", registration("staff@example.test", "STAFF")).statusCode());
        assertEquals(201, post(client, "/api/admin/accounts", registration("second-admin@example.test", "ADMIN")).statusCode());
        HttpRequest unsafe = HttpRequest.newBuilder(uri("/api/admin/accounts"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(registration("csrf@example.test", "STAFF"))).build();
        assertEquals(403, client.send(unsafe, HttpResponse.BodyHandlers.ofString()).statusCode());
        assertEquals(200, post(client(), "/api/login/password", credentials("staff@example.test", "test-user-password", false)).statusCode());
    }

    private HttpClient client() {
        return HttpClient.newBuilder().cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL))
                .followRedirects(HttpClient.Redirect.NEVER).build();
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

    private String registration(String email, String role) {
        return "{\"name\":\"Test User\",\"email\":\"" + email + "\",\"password\":\"test-user-password\",\"role\":\"" + role + "\"}";
    }

    private String credentials(String email, String password, boolean admin) {
        return "{\"email\":\"" + email + "\",\"password\":\"" + password + "\",\"adminPortal\":" + admin + "}";
    }
}
