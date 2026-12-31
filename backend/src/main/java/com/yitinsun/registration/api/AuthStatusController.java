package com.yitinsun.registration.api;

import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.saml2.provider.service.authentication.Saml2AssertionAuthentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class AuthStatusController {

    @GetMapping("/auth/me")
    public ResponseEntity<?> currentUser(Authentication authentication) {
        if (!(authentication instanceof Saml2AssertionAuthentication user)) {
            ProblemDetail problem = ProblemWriter.problem(
                    HttpStatus.UNAUTHORIZED, "Unauthorized", "Authentication failed");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(problem);
        }
        return ResponseEntity.ok(Map.of(
                "name", user.getName(),
                "idp", user.getRelyingPartyRegistrationId(),
                "attributes", user.getCredentials().getAttributes(),
                "authorities", user.getAuthorities().stream()
                        .map(authority -> authority.getAuthority())
                        .distinct()
                        .toList(),
                "protocol", "SAML 2.0",
                "factor", "FACTOR_SAML_RESPONSE"));
    }

    @GetMapping("/public/protocols")
    public List<Map<String, String>> protocolNecessity() {
        return List.of(
                Map.of(
                        "protocol", "SAML 2.0",
                        "role", "Enterprise Authentication (SSO)",
                        "whyNeeded",
                        "Centralized Entra ID login, XML signatures, replay protection, and Single Logout."),
                Map.of(
                        "protocol", "OAuth 2.0",
                        "role", "Delegated API Authorization",
                        "whyNeeded",
                        "Entra ID access tokens with least-privilege scopes for SPA calls to /api/registrations."));
    }
}
