package com.dharti360.api.login;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import java.io.IOException;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import static org.junit.jupiter.api.Assertions.*;

/**
 * The whole Google sign-in, end to end over HTTP, against a fake Google that signs real RS256 ID tokens:
 * redirect to Google, callback with code + state, token exchange, ID-token signature/nonce/audience checks,
 * then our success handler (new user -> choose role -> register; returning user -> straight home).
 * Every request carries the headers the Vite dev proxy adds, so the redirect URI checked here is the one that
 * must be registered in the Google console.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:google-login-flow-test",
        "dharti.temp.seed=false"
})
class GoogleLoginFlowTest {
    private static final String CLIENT_ID = "test-client.apps.googleusercontent.com";
    private static final String VITE = "localhost:5173";
    private static final FakeGoogle google = FakeGoogle.start();

    @DynamicPropertySource
    static void googleClient(DynamicPropertyRegistry registry) {
        String base = google.base();
        registry.add("spring.security.oauth2.client.registration.google.client-id", () -> CLIENT_ID);
        registry.add("spring.security.oauth2.client.registration.google.client-secret", () -> "test-secret");
        registry.add("spring.security.oauth2.client.provider.google.authorization-uri", () -> base + "/authorize");
        registry.add("spring.security.oauth2.client.provider.google.token-uri", () -> base + "/token");
        registry.add("spring.security.oauth2.client.provider.google.jwk-set-uri", () -> base + "/jwks");
        registry.add("spring.security.oauth2.client.provider.google.user-info-uri", () -> base + "/userinfo");
    }

    @AfterAll
    static void stop() { google.server.stop(0); }

    @LocalServerPort int port;
    @org.springframework.beans.factory.annotation.Autowired com.dharti360.api.login.repository.UserRepository accounts;

    /** A browser: keeps cookies, does not follow redirects, and goes through the Vite proxy (forwarded headers). */
    private final class Browser {
        final HttpClient http = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .followRedirects(HttpClient.Redirect.NEVER).build();

        HttpResponse<String> get(String path) throws Exception {
            return http.send(request(path).GET().build(), HttpResponse.BodyHandlers.ofString());
        }

        HttpResponse<String> post(String path, String json, String csrfHeader, String csrfToken) throws Exception {
            return http.send(request(path).header("Content-Type", "application/json").header(csrfHeader, csrfToken)
                    .POST(HttpRequest.BodyPublishers.ofString(json)).build(), HttpResponse.BodyHandlers.ofString());
        }

        private HttpRequest.Builder request(String path) {
            return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                    .header("X-Forwarded-Host", VITE).header("X-Forwarded-Proto", "http").header("X-Forwarded-Port", "5173");
        }

        /** Click "Sign in with Google", let Google answer for `user`, return where our app finally sends the browser. */
        String signIn(Map<String, Object> user) throws Exception { return signIn(user, "login"); }

        /** intent: "login" (the Sign in button) or "signup" (a role's sign-up button). */
        String signIn(Map<String, Object> user, String intent) throws Exception {
            var start = get("/api/login/google?intent=" + intent);
            assertEquals(302, start.statusCode());
            String toSpring = path(start);
            assertEquals("/oauth2/authorization/google", toSpring);

            var authorize = get(toSpring);
            assertEquals(302, authorize.statusCode());
            URI atGoogle = URI.create(location(authorize));
            Map<String, String> q = query(atGoogle);
            assertTrue(atGoogle.toString().startsWith(google.base() + "/authorize"), atGoogle.toString());
            assertEquals(CLIENT_ID, q.get("client_id"));
            assertEquals("code", q.get("response_type"));
            assertEquals("http://" + VITE + "/login/oauth2/code/google", q.get("redirect_uri"),
                    "must match the redirect URI registered in the Google console");
            assertTrue(Set.of(q.get("scope").split(" ")).containsAll(Set.of("openid", "email", "profile")));
            assertNotNull(q.get("state"));
            assertNotNull(q.get("nonce"), "nonce protects against ID-token replay");

            String code = google.approve(user, q.get("nonce"));
            var callback = get("/login/oauth2/code/google?code=" + enc(code) + "&state=" + enc(q.get("state")));
            assertEquals(302, callback.statusCode(), callback.body());
            return path(callback);
        }

        Map<String, String> csrf() throws Exception {
            String body = get("/api/login/csrf").body();
            return Map.of("header", field(body, "header"), "token", field(body, "token"));
        }
    }

    private static Map<String, Object> user(String sub, String email, boolean verified) {
        return Map.of("sub", sub, "email", email, "email_verified", verified, "name", "Kamla Devi");
    }

    @Test
    void newFarmerSignsUpWithGoogleThenReturnsStraightHome() throws Exception {
        assertEquals("{\"googleEnabled\":true}", new Browser().get("/api/login/options").body());

        Browser browser = new Browser();
        Map<String, Object> kamla = user("google-sub-kamla", "kamla.devi@gmail.com", true);
        assertEquals("/?google=unregistered", browser.signIn(kamla), "Sign in with an unregistered Gmail stops");
        assertEquals(401, browser.get("/api/login/google-profile").statusCode(), "and nothing is kept for a sign-up");
        assertEquals("/?google=choose-role", browser.signIn(kamla, "signup"));
        assertEquals(401, browser.get("/api/login/me").statusCode(), "not signed in until a role is chosen");
        var profile = browser.get("/api/login/google-profile");
        assertEquals(200, profile.statusCode());
        assertTrue(profile.body().contains("kamla.devi@gmail.com"));
        assertFalse(profile.body().contains("google-sub-kamla"), "Google subject stays on the server");

        var csrf = browser.csrf();
        var registered = browser.post("/api/login/register", """
                {"name":"Kamla Devi","role":"FARMER","farmerProfile":{"phone":"9876500011","farmAreaAcres":3.5,
                 "village":"Sanwer","district":"Indore","state":"Madhya Pradesh","postalCode":"453551","preferredLanguage":"hi"}}
                """, csrf.get("header"), csrf.get("token"));
        assertEquals(201, registered.statusCode(), registered.body());
        assertTrue(registered.body().contains("\"role\":\"FARMER\""));
        assertEquals(200, browser.get("/api/login/me").statusCode());
        assertEquals(200, browser.get("/api/farmer/portal/home").statusCode(), "farmer pages open after sign-up");
        assertEquals(403, browser.get("/api/staff/home").statusCode(), "but not staff pages");

        Browser later = new Browser();
        String home = later.signIn(kamla);
        assertFalse(home.contains("google="), "returning user is not asked to sign up again: " + home);
        var me = later.get("/api/login/me");
        assertEquals(200, me.statusCode());
        assertTrue(me.body().contains("Kamla Devi"));
        assertEquals(200, later.get("/api/farmer/portal/home").statusCode());

        // Suspended by an admin: the open session ends on its next request, and Google sign-in is refused.
        accounts.findAll().stream().filter(u -> u.getEmail().equals("kamla.devi@gmail.com")).forEach(u -> { u.ban("Test"); accounts.save(u); });
        assertEquals(403, later.get("/api/farmer/portal/home").statusCode());
        assertEquals(401, later.get("/api/login/me").statusCode(), "session was ended");
        assertEquals("/?google=suspended", new Browser().signIn(kamla));
        accounts.findAll().stream().filter(u -> u.getEmail().equals("kamla.devi@gmail.com")).forEach(u -> { u.unban(); accounts.save(u); });
        later = new Browser();
        later.signIn(kamla);

        var logoutCsrf = later.csrf();
        assertEquals(204, later.post("/api/login/logout", "{}", logoutCsrf.get("header"), logoutCsrf.get("token")).statusCode());
        assertEquals(401, later.get("/api/login/me").statusCode());
    }

    @Test
    void unverifiedGoogleEmailIsRefused() throws Exception {
        Browser browser = new Browser();
        assertEquals("/?google=failed", browser.signIn(user("google-sub-unverified", "someone@example.com", false), "signup"));
        assertEquals(401, browser.get("/api/login/me").statusCode());
        assertEquals(401, browser.get("/api/login/google-profile").statusCode());
    }

    @Test
    void forgedStateOrTamperedTokenNeverSignsIn() throws Exception {
        Browser browser = new Browser();
        browser.get("/api/login/google?intent=signup");
        URI atGoogle = URI.create(location(browser.get("/oauth2/authorization/google")));
        Map<String, String> q = query(atGoogle);
        String code = google.approve(user("google-sub-attacker", "attacker@gmail.com", true), q.get("nonce"));
        var forged = browser.get("/login/oauth2/code/google?code=" + enc(code) + "&state=forged-state");
        assertTrue(path(forged).contains("google=failed"), "state mismatch is rejected (CSRF on login)");

        browser.get("/api/login/google?intent=signup");
        q = query(URI.create(location(browser.get("/oauth2/authorization/google"))));
        String replayed = google.approve(user("google-sub-attacker", "attacker@gmail.com", true), "some-other-nonce");
        var badNonce = browser.get("/login/oauth2/code/google?code=" + enc(replayed) + "&state=" + enc(q.get("state")));
        assertTrue(path(badNonce).contains("google=failed"), "ID token with the wrong nonce is rejected");

        browser.get("/api/login/google?intent=signup");
        q = query(URI.create(location(browser.get("/oauth2/authorization/google"))));
        String unsigned = google.approveSignedByStranger(user("google-sub-attacker", "attacker@gmail.com", true), q.get("nonce"));
        var badSignature = browser.get("/login/oauth2/code/google?code=" + enc(unsigned) + "&state=" + enc(q.get("state")));
        assertTrue(path(badSignature).contains("google=failed"), "ID token not signed by Google's key is rejected");

        assertEquals(401, browser.get("/api/login/me").statusCode());
        assertEquals(401, browser.get("/api/login/google-profile").statusCode());
    }

    // --- helpers ---

    private static String location(HttpResponse<?> response) {
        return response.headers().firstValue("Location").orElseThrow(() -> new AssertionError("no redirect: " + response.statusCode()));
    }

    /** Path + query of a redirect, whether Tomcat made it absolute or not. */
    private static String path(HttpResponse<?> response) {
        URI uri = URI.create(location(response));
        if (uri.getHost() != null) assertEquals(VITE, uri.getAuthority(), "redirects stay on the Vite origin");
        return uri.getRawPath() + (uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery());
    }

    private static Map<String, String> query(URI uri) {
        Map<String, String> out = new HashMap<>();
        for (String pair : uri.getRawQuery().split("&")) {
            int eq = pair.indexOf('=');
            out.put(URLDecoder.decode(pair.substring(0, eq), StandardCharsets.UTF_8), URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8));
        }
        return out;
    }

    private static String enc(String value) { return URLEncoder.encode(value, StandardCharsets.UTF_8); }

    private static String field(String json, String name) {
        Matcher m = Pattern.compile("\"" + name + "\"\\s*:\\s*\"([^\"]+)\"").matcher(json);
        assertTrue(m.find(), json);
        return m.group(1);
    }

    /** Google's authorization server, cut down to the token, JWKS and userinfo endpoints. */
    static final class FakeGoogle {
        final HttpServer server;
        final RSAKey key, stranger;
        final Map<String, String> idTokens = new ConcurrentHashMap<>();
        final Map<String, Map<String, Object>> userinfo = new ConcurrentHashMap<>();

        private FakeGoogle(HttpServer server, RSAKey key, RSAKey stranger) { this.server = server; this.key = key; this.stranger = stranger; }

        static FakeGoogle start() {
            try {
                RSAKey key = new RSAKeyGenerator(2048).keyID("google-test").generate();
                RSAKey stranger = new RSAKeyGenerator(2048).keyID("google-test").generate();
                HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
                FakeGoogle google = new FakeGoogle(server, key, stranger);
                server.createContext("/jwks", ex -> reply(ex, new JWKSet(key.toPublicJWK()).toString()));
                server.createContext("/token", google::token);
                server.createContext("/userinfo", google::userinfo);
                server.start();
                return google;
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }

        String base() { return "http://127.0.0.1:" + server.getAddress().getPort(); }

        String approve(Map<String, Object> user, String nonce) { return issue(user, nonce, key); }

        String approveSignedByStranger(Map<String, Object> user, String nonce) { return issue(user, nonce, stranger); }

        private String issue(Map<String, Object> user, String nonce, RSAKey signer) {
            try {
                var claims = new JWTClaimsSet.Builder().issuer("https://accounts.google.com").audience(CLIENT_ID)
                        .subject((String) user.get("sub")).issueTime(new Date()).expirationTime(Date.from(Instant.now().plusSeconds(600)))
                        .claim("nonce", nonce).claim("azp", CLIENT_ID);
                user.forEach(claims::claim);
                SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(signer.getKeyID()).build(), claims.build());
                jwt.sign(new RSASSASigner(signer));
                String code = UUID.randomUUID().toString();
                idTokens.put(code, jwt.serialize());
                userinfo.put("at-" + code, user);
                return code;
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }

        private void token(HttpExchange ex) throws IOException {
            String form = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            String auth = ex.getRequestHeaders().getFirst("Authorization");
            String expected = "Basic " + Base64.getEncoder().encodeToString((enc(CLIENT_ID) + ":" + enc("test-secret")).getBytes(StandardCharsets.UTF_8));
            Matcher m = Pattern.compile("(?:^|&)code=([^&]+)").matcher(form);
            String code = m.find() ? URLDecoder.decode(m.group(1), StandardCharsets.UTF_8) : "";
            String idToken = idTokens.remove(code);   // a code works once
            if (!expected.equals(auth) || idToken == null || !form.contains("grant_type=authorization_code")) {
                ex.getResponseHeaders().add("Content-Type", "application/json");
                byte[] body = "{\"error\":\"invalid_grant\"}".getBytes(StandardCharsets.UTF_8);
                ex.sendResponseHeaders(400, body.length);
                ex.getResponseBody().write(body);
                ex.close();
                return;
            }
            reply(ex, "{\"access_token\":\"at-" + code + "\",\"token_type\":\"Bearer\",\"expires_in\":3600,"
                    + "\"scope\":\"openid https://www.googleapis.com/auth/userinfo.email https://www.googleapis.com/auth/userinfo.profile email profile\","
                    + "\"id_token\":\"" + idToken + "\"}");
        }

        private void userinfo(HttpExchange ex) throws IOException {
            String auth = String.valueOf(ex.getRequestHeaders().getFirst("Authorization"));
            Map<String, Object> user = userinfo.get(auth.replace("Bearer ", ""));
            if (user == null) { ex.sendResponseHeaders(401, -1); ex.close(); return; }
            StringBuilder json = new StringBuilder("{");
            user.forEach((k, v) -> json.append(json.length() > 1 ? "," : "").append('"').append(k).append("\":")
                    .append(v instanceof String s ? "\"" + s + "\"" : v));
            reply(ex, json.append('}').toString());
        }

        private static void reply(HttpExchange ex, String json) throws IOException {
            byte[] body = json.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(200, body.length);
            ex.getResponseBody().write(body);
            ex.close();
        }
    }
}
