# System design: Azure SAML 2.0 and OAuth 2.0

Binding for Stage 3. HTTP status codes and bodies are in `PRD.md` and `specs/contracts/openapi.yaml`. Planned class names are in `.assets/backend-frontend.txt`.

## 1. Process

The SP on port `8081` is the SAML 2.0 Relying Party and the OAuth 2.0 Resource Server. Registration id is `azure`.

Two filter chains:

1. `/api/registrations/**` is a stateless OAuth2 resource server. CSRF is disabled on this chain because the call uses a Bearer token.
2. Every other path uses a session. CSRF is `csrf.spa()`. SAML login, metadata, and Single Logout live on this chain.

A SAML session cookie does not authorize `/api/registrations/**`.

Registration records live in a `ConcurrentHashMap` owned by `RegistrationService`. There is no PostgreSQL table in v1.

The access token stays in the client. The server validates it on each request and does not store it.

## 2. In-memory store

`RegistrationService` seeds one record:

| Field | Value |
| --- | --- |
| `id` | `reg-1001` |
| `serviceName` | `control-center-registration` |
| `owner` | `admin@examplecorp.com` |
| `status` | `APPROVED` |
| `createdAt` | `2026-12-01T10:00:00Z` |

Create assigns `id` `reg-` plus the first 8 characters of a UUID, `owner` from the JWT subject, `status` `PENDING_REVIEW`, and `createdAt` now. Approve copies the existing row and sets `status` to `APPROVED`. Delete removes the row.

## 3. SAML

Default profile loads asserting-party metadata from `${AZURE_SAML_METADATA_URI}`. Profile `local` loads `http://localhost:8080/saml2/idp/metadata`.

SP signing credentials are PKCS#8 `classpath:credentials/sp.key` and `classpath:credentials/sp.crt`. Do not commit `sp.key`.

`{baseUrl}` follows the Host header. With the Vite proxy and default `changeOrigin: false`, that host is `localhost:5173`.

* Entity ID: `http://localhost:5173/saml2/service-provider-metadata/azure`
* ACS: `http://localhost:5173/login/saml2/sso/azure`
* SLO: `http://localhost:5173/logout/saml2/slo`

Spring Security 7 authenticates SAML responses with `OpenSaml5AuthenticationProvider`. Register that provider on `saml2Login` through a `ProviderManager`. A `@Bean` alone is not wired into the filter chain.

The granted-authorities converter always adds `ROLE_USER` and `FACTOR_SAML_RESPONSE`. It maps Entra claim `http://schemas.microsoft.com/ws/2008/06/identity/claims/role` value `app-admin` to `ROLE_ADMIN`.

`OpenSaml5AuthenticationProvider` validates signature, issuer, destination, audience, recipient, timestamps, and `InResponseTo`. A replayed or tampered `SAMLResponse` is rejected.

`GET /api/auth/me` reads `Saml2AssertionAuthentication`. `getCredentials()` returns a `Saml2ResponseAssertionAccessor`.

## 4. OAuth 2.0 resource server

Default profile:

* issuer `https://login.microsoftonline.com/${AZURE_TENANT_ID}/v2.0`
* audience `api://${AZURE_API_CLIENT_ID}`

Profile `local`:

* issuer `http://localhost:8082`
* audience `api://control-center-registration`

The resource server maps JWT scopes to `SCOPE_` authorities. Entra ID and the local AS write scopes in `scp`. Controllers read `scp` and fall back to `scope`.

| Method and path | Required authority |
| --- | --- |
| `GET /api/registrations` | `SCOPE_registration.read` |
| `GET /api/registrations/{id}` | `SCOPE_registration.read` |
| `POST /api/registrations` | `SCOPE_registration.write` |
| `DELETE /api/registrations/{id}` | `SCOPE_registration.write` |
| `GET /api/registrations/admin/audit` | `SCOPE_registration.admin` |
| `POST /api/registrations/admin/{id}/approve` | `SCOPE_registration.admin` |

A write scope does not imply read. An admin scope does not imply write or read. Each route checks its own authority.

Do not look for `auth_factor` on the access token. The SAML factor lives on the browser session.

## 5. Security filter chain

API chain, order 1, matcher `/api/registrations/**`:

* `STATELESS`
* CSRF disabled
* authorize by the table above
* `oauth2ResourceServer` JWT

SAML chain, order 2:

* `csrf.spa()`
* Permit: `/api/public/**`, `/saml2/**`, `/login/saml2/**`, `/logout/saml2/**`, `/actuator/health`, `/actuator/health/liveness`, `/actuator/health/readiness`
* Authenticated: `/api/auth/me` and any other remaining path that is not an unknown 404
* `/api/**` unauthenticated: **401** `HttpStatusEntryPoint`
* `saml2Login`, `saml2Logout`, `saml2Metadata`
* Any other path: **404**, including `GET /api/unknown`. Do not answer an unknown path with **401**.

CORS on the SP is not required for local Vite because the browser talks to `http://localhost:5173`. The local authorization server allows origin `http://localhost:5173` on `/oauth2/token` and `/oauth2/jwks`.

## 6. Local IdP and local authorization server

Stage 3 also builds these processes after Gate 2. They are used by profile `local`. Gate 4 does not start them.

Local IdP, package `com.yitinsun.idp`, port `8080`:

* Parse `AuthnRequest`. HTTP-Redirect values are Base64 plus raw DEFLATE. HTTP-POST values are Base64 only.
* `InResponseTo` is the `AuthnRequest` ID.
* Assertion audience is the SP entity ID. Recipient is the ACS.
* Role claim URI matches Entra ID.
* Sign the `Response` and the `LogoutResponse` with PKCS#8 `idp.key`.

Local AS, package `com.yitinsun.authserver`, port `8082`:

* Spring Security 7 `oauth2AuthorizationServer` DSL.
* Public client `control-center-registration-ui`, PKCE required, no client secret.
* Redirect URI `http://localhost:5173`.
* Scopes `openid`, `registration.read`, `registration.write`, `registration.admin`.
* Access token `aud` is `api://control-center-registration`. Customizer copies authorized scopes into `scp`.
* Issuer `http://localhost:8082`.

## 7. Configuration

`backend/src/main/resources/application.yml` placeholders:

```yaml
server:
  port: 8081
  forward-headers-strategy: framework
spring:
  application:
    name: azure-saml-oauth
  security:
    saml2:
      relyingparty:
        registration:
          azure:
            entity-id: "{baseUrl}/saml2/service-provider-metadata/{registrationId}"
            acs:
              location: "{baseUrl}/login/saml2/sso/{registrationId}"
            assertingparty:
              metadata-uri: ${AZURE_SAML_METADATA_URI}
            signing:
              credentials:
                - private-key-location: classpath:credentials/sp.key
                  certificate-location: classpath:credentials/sp.crt
            singlelogout:
              url: "{baseUrl}/logout/saml2/slo"
              binding: POST
    oauth2:
      resourceserver:
        jwt:
          issuer-uri: https://login.microsoftonline.com/${AZURE_TENANT_ID}/v2.0
          audiences: api://${AZURE_API_CLIENT_ID}
app:
  frontend-origin: http://localhost:5173
```

`application-local.yml` overrides metadata-uri, issuer-uri, and audiences as in section 4.

Also `spring.threads.virtual.enabled=true`, `spring.main.keep-alive=true`, `server.shutdown=graceful`, `spring.lifecycle.timeout-per-shutdown-phase=30s`.

Health groups:

```yaml
management:
  endpoints:
    web:
      exposure:
        include: health
  endpoint:
    health:
      probes:
        enabled: true
      group:
        liveness:
          include: livenessState
        readiness:
          include: readinessState
```

Liveness and readiness both report the process. There is no `db` indicator in v1.

## 8. Metrics and logs

JSON logs on stdout. Fields may include the JWT subject. Counters, with fixed names and no id dimensions:

* `saml.login.success`
* `saml.login.failure`
* `oauth.token.accepted`
* `oauth.token.rejected`

## 9. Gate 4 test wiring

`backend/src/test/resources/application.yml` must not fetch Entra metadata and must not call `login.microsoftonline.com`. Use a classpath asserting-party metadata file, a test JWT decoder, and test issuer and audience. PKCS#8 test credentials may live under `src/test/resources`. They are not production keys.
