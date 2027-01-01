package com.yitinsun.registration.api;

import com.yitinsun.registration.application.RegistrationService;
import com.yitinsun.registration.config.SecurityConfig;
import jakarta.validation.Valid;
import java.time.Instant;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/registrations")
public class RegistrationController {

    private final RegistrationService registrations;

    public RegistrationController(RegistrationService registrations) {
        this.registrations = registrations;
    }

    @GetMapping
    public Map<String, Object> list(@AuthenticationPrincipal Jwt jwt) {
        return Map.of(
                "protocol", "OAuth 2.0",
                "caller", jwt.getSubject(),
                "audience", jwt.getAudience(),
                "scopes", SecurityConfig.scopesOf(jwt),
                "items", registrations.list());
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> getById(@PathVariable String id) {
        return registrations.find(id)
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(ProblemWriter.problem(HttpStatus.NOT_FOUND, "Not Found", "Not found")));
    }

    @PostMapping
    public ResponseEntity<RegistrationRecord> create(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateRegistrationRequest request) {
        RegistrationRecord created = registrations.create(request.serviceName(), jwt.getSubject());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> delete(@PathVariable String id) {
        return registrations.delete(id)
                .<ResponseEntity<?>>map(removed -> ResponseEntity.ok(Map.of("deleted", removed.id())))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(ProblemWriter.problem(HttpStatus.NOT_FOUND, "Not Found", "Not found")));
    }

    @GetMapping("/admin/audit")
    public Map<String, Object> adminAudit(@AuthenticationPrincipal Jwt jwt) {
        return Map.of(
                "auditor", jwt.getSubject(),
                "totalRegistrations", registrations.size(),
                "policy", "SAML 2.0 SSO plus OAuth 2.0 scoped JWT",
                "timestamp", Instant.now());
    }

    @PostMapping("/admin/{id}/approve")
    public ResponseEntity<?> approve(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
        return registrations.approve(id)
                .<ResponseEntity<?>>map(approved -> ResponseEntity.ok(Map.of(
                        "approvedBy", jwt.getSubject(),
                        "record", approved)))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(ProblemWriter.problem(HttpStatus.NOT_FOUND, "Not Found", "Not found")));
    }
}
