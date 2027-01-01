package com.yitinsun.registration.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.yitinsun.registration.config.TestJwtConfig;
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
class BrownfieldPathsTest {

    @LocalServerPort
    private int port;

    private HttpClient client;

    @BeforeEach
    void setUp() {
        client = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    @Test
    void legalPublicAndHealthPaths() throws Exception {
        assertEquals(200, get("/api/public/protocols").statusCode());
        assertEquals(401, get("/api/auth/me").statusCode());
        assertEquals(401, get("/api/registrations").statusCode());
        assertEquals(200, get("/actuator/health").statusCode());
        assertEquals(200, get("/actuator/health/liveness").statusCode());
        assertEquals(200, get("/actuator/health/readiness").statusCode());
        assertEquals(200, get("/saml2/metadata/azure").statusCode());
        assertEquals(200, get("/saml2/service-provider-metadata/azure").statusCode());
    }

    @Test
    void swaggerPathsAreReachableAfterPlaybook01() throws Exception {
        HttpResponse<String> docs = get("/v3/api-docs");
        assertEquals(200, docs.statusCode());
        assertTrue(docs.body().contains("/api/registrations"));
        int swagger = get("/swagger-ui.html").statusCode();
        assertTrue(swagger == 200 || swagger == 302);
        assertEquals(200, get("/v3/api-docs/swagger-config").statusCode());
    }

    @Test
    void unknownAndHiddenActuatorPathsAreNotFound() throws Exception {
        assertEquals(404, get("/api/unknown").statusCode());
        assertEquals(404, get("/login").statusCode());
        assertEquals(404, get("/actuator/env").statusCode());
        assertEquals(404, get("/api/auth/login").statusCode());
    }

    private HttpResponse<String> get(String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .GET()
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
