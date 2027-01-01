package com.yitinsun.registration.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.yitinsun.registration.config.TestJwtConfig;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestJwtConfig.class)
class SamlOauthLocalFlowTest {

    @LocalServerPort
    private int port;

    private HttpClient client;
    private CookieManager cookies;

    @BeforeEach
    void setUp() {
        cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        client = HttpClient.newBuilder()
                .cookieHandler(cookies)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    @Test
    void publicProtocols() throws Exception {
        HttpResponse<String> response = get("/api/public/protocols", null);
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("SAML 2.0"));
        assertTrue(response.body().contains("OAuth 2.0"));
    }

    @Test
    void meWithoutSessionIsUnauthorized() throws Exception {
        assertEquals(401, get("/api/auth/me", null).statusCode());
    }

    @Test
    void registrationsWithoutBearerIsUnauthorized() throws Exception {
        assertEquals(401, get("/api/registrations", null).statusCode());
    }

    @Test
    void registrationsWithSamlSessionAndNoBearerIsUnauthorized() throws Exception {
        HttpResponse<String> start = get("/saml2/authenticate/azure", null);
        assertTrue(start.statusCode() == 302 || start.statusCode() == 303 || start.statusCode() == 200);
        assertEquals(401, get("/api/registrations", null).statusCode());
    }

    @Test
    void listWithReadScope() throws Exception {
        HttpResponse<String> response = get("/api/registrations", TestJwtConfig.mint("reader", "registration.read"));
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("reg-1001"));
    }

    @Test
    void listWithOnlyWriteScopeIsForbidden() throws Exception {
        assertEquals(403, get("/api/registrations", TestJwtConfig.mint("writer", "registration.write")).statusCode());
    }

    @Test
    void createWithWriteScope() throws Exception {
        HttpResponse<String> response = post(
                "/api/registrations",
                "{\"serviceName\":\"claims-portal\"}",
                TestJwtConfig.mint("writer", "registration.write"));
        assertEquals(201, response.statusCode());
        assertTrue(response.body().contains("PENDING_REVIEW"));
    }

    @Test
    void createWithOnlyReadScopeIsForbidden() throws Exception {
        HttpResponse<String> response = post(
                "/api/registrations",
                "{\"serviceName\":\"claims-portal\"}",
                TestJwtConfig.mint("reader", "registration.read"));
        assertEquals(403, response.statusCode());
    }

    @Test
    void adminAuditWithAdminScope() throws Exception {
        HttpResponse<String> response = get(
                "/api/registrations/admin/audit",
                TestJwtConfig.mint("admin", "registration.admin"));
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("totalRegistrations"));
    }

    @Test
    void adminAuditWithOnlyReadScopeIsForbidden() throws Exception {
        assertEquals(403, get(
                "/api/registrations/admin/audit",
                TestJwtConfig.mint("reader", "registration.read")).statusCode());
    }

    @Test
    void missingRegistrationIsNotFound() throws Exception {
        assertEquals(404, get(
                "/api/registrations/missing",
                TestJwtConfig.mint("reader", "registration.read")).statusCode());
    }

    @Test
    void unknownPathIsNotFound() throws Exception {
        assertEquals(404, get("/api/unknown", null).statusCode());
    }

    @Test
    void logoutWithoutCsrfIsForbidden() throws Exception {
        HttpRequest request = HttpRequest.newBuilder(uri("/logout"))
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();
        assertEquals(403, client.send(request, HttpResponse.BodyHandlers.ofString()).statusCode());
    }

    @Test
    void livenessAndReadiness() throws Exception {
        assertEquals(200, get("/actuator/health/liveness", null).statusCode());
        assertEquals(200, get("/actuator/health/readiness", null).statusCode());
    }

    @Test
    void getDeleteAndApprovePaths() throws Exception {
        String read = TestJwtConfig.mint("reader", "registration.read");
        String write = TestJwtConfig.mint("writer", "registration.write");
        String admin = TestJwtConfig.mint("admin", "registration.admin");
        assertEquals(200, get("/api/registrations/reg-1001", read).statusCode());
        HttpResponse<String> created = post(
                "/api/registrations",
                "{\"serviceName\":\"audit-portal\"}",
                write);
        assertEquals(201, created.statusCode());
        String id = created.body().replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");
        assertEquals(200, post("/api/registrations/admin/" + id + "/approve", "", admin).statusCode());
        HttpRequest delete = HttpRequest.newBuilder(uri("/api/registrations/" + id))
                .header("Authorization", "Bearer " + write)
                .DELETE()
                .build();
        assertEquals(200, client.send(delete, HttpResponse.BodyHandlers.ofString()).statusCode());
        assertEquals(404, get("/api/registrations/" + id, read).statusCode());
    }

    private HttpResponse<String> get(String path, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri(path)).GET();
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> post(String path, String body, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri(path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body == null ? "" : body));
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }
}
