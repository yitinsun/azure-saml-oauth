# Product Requirement Document (PRD): Azure SAML 2.0 and OAuth 2.0

## 1. Executive Summary and Objective

Build an **Azure SAML OAuth** service. A person signs in with **SAML 2.0** against **Microsoft Entra ID**. REST calls to `/api/registrations/**` use **OAuth 2.0** access tokens issued by the same tenant. The React client is specified under `specs/frontend/` and is not part of this backend PRD.

v1 is three Spring Boot processes in the `local` profile (IdP `8080`, SP `8081`, authorization server `8082`) and one Spring Boot process in the default profile (SP `8081` talking to Entra ID). Registration records live in an in-memory store. The access token is a short-lived JWT. The SAML login uses a server session cookie.

**Out of v1 (re-plan if requested later):** password login on the SP, homemade JWTs minted from a SAML session, PostgreSQL user tables, refresh-token families on the SP, tokens in `localStorage`, CSRF disabled on the SAML chain, Swagger UI, and any HTTP path not named below.

The service is designed for Microsoft Entra ID. This repository does not create the tenant, the Enterprise Application, or the App Registrations.

## 2. Functional Requirements

### 2.1 Protocol catalog

* **Endpoint:** `GET /api/public/protocols`
* **Success:** **200** with a JSON array of two objects. Each object has `protocol`, `role`, and `whyNeeded`.
* Permit this path without a session and without a Bearer token.

### 2.2 Current SAML user

* **Endpoint:** `GET /api/auth/me`
* Requires the SAML session cookie.
* **Success (`200 OK`):**

```json
{
  "name": "admin@examplecorp.com",
  "idp": "azure",
  "attributes": {},
  "authorities": ["ROLE_USER", "FACTOR_SAML_RESPONSE"],
  "protocol": "SAML 2.0",
  "factor": "FACTOR_SAML_RESPONSE"
}
```

* A user whose assertion carries Entra app role `app-admin` also has `ROLE_ADMIN` in `authorities`.
* **401** when the session is missing.

### 2.3 SAML browser redirects

These paths are browser navigations. They are not JSON OpenAPI operations.

* `GET /saml2/authenticate/azure` starts SP-initiated login.
* `POST /login/saml2/sso/azure` is the Assertion Consumer Service.
* `GET /saml2/metadata/azure` and `GET /saml2/service-provider-metadata/azure` publish SP metadata.
* `POST /logout` starts SAML Single Logout. It requires `X-XSRF-TOKEN`.
* `POST /logout/saml2/slo` receives the IdP `LogoutResponse`.

ACS, entity ID, and SLO URLs registered with Entra ID or the local IdP use the Vite origin `http://localhost:5173`.

### 2.4 List registrations

* **Endpoint:** `GET /api/registrations`
* Requires `Authorization: Bearer <accessToken>` with scope `registration.read`.
* **Success (`200 OK`):**

```json
{
  "protocol": "OAuth 2.0",
  "caller": "<jwt-subject>",
  "audience": ["api://<api-client-id>"],
  "scopes": "registration.read",
  "items": [
    {
      "id": "reg-1001",
      "serviceName": "control-center-registration",
      "owner": "admin@examplecorp.com",
      "status": "APPROVED",
      "createdAt": "2026-12-01T10:00:00Z"
    }
  ]
}
```

* **401** when the Bearer token is missing, expired, or invalid, including when only a SAML session is present.
* **403** when the token is valid and lacks `registration.read`.

### 2.5 Read one registration

* **Endpoint:** `GET /api/registrations/{id}`
* Requires scope `registration.read`.
* **200** with one `RegistrationRecord`.
* **404** when the id is unknown.
* **401** / **403** as in list.

### 2.6 Create a registration

* **Endpoint:** `POST /api/registrations`
* Requires scope `registration.write`.
* **Body:**

```json
{
  "serviceName": "claims-portal"
}
```

* `serviceName` is 2..80 characters after trim.
* **Success (`201 Created`):** the created `RegistrationRecord`. `owner` is the JWT subject. `status` is `PENDING_REVIEW`.
* **400** when the body fails validation.
* **401** / **403** as above. A token that has only `registration.read` is **403**.

### 2.7 Delete a registration

* **Endpoint:** `DELETE /api/registrations/{id}`
* Requires scope `registration.write`.
* **Success (`200 OK`):** `{ "deleted": "<id>" }`.
* **404** when the id is unknown.
* **401** / **403** as above.

### 2.8 Admin audit

* **Endpoint:** `GET /api/registrations/admin/audit`
* Requires scope `registration.admin`.
* **Success (`200 OK`):**

```json
{
  "auditor": "<jwt-subject>",
  "totalRegistrations": 1,
  "policy": "SAML 2.0 SSO plus OAuth 2.0 scoped JWT",
  "timestamp": "2026-12-31T17:00:00Z"
}
```

* **401** / **403** as above. A token that has only `registration.read` or only `registration.write` is **403**.

### 2.9 Approve a registration

* **Endpoint:** `POST /api/registrations/admin/{id}/approve`
* Requires scope `registration.admin`.
* **Success (`200 OK`):** `{ "approvedBy": "<jwt-subject>", "record": { ... } }` with `status` `APPROVED`.
* **404** when the id is unknown.
* **401** / **403** as above.

### 2.10 Errors

Client errors use `application/problem+json` (RFC 9457) with `type`, `title`, `status`, and `detail`. `type` is `about:blank`. Validation failures are **400** with `detail` `Validation failed`. Missing or invalid authentication is **401** with `detail` `Authentication failed`. Missing scope is **403** with `detail` `Insufficient scope`. Missing or invalid CSRF on the SAML chain is **403** with `detail` `CSRF token missing or invalid`. An unknown registration id or an unknown path is **404** with `detail` `Not found`.

Problem bodies must not contain a JWT, a `SAMLResponse`, a private key, or a secret value.

### 2.11 Health

* `GET /actuator/health`
* `GET /actuator/health/liveness` reports the process only.
* `GET /actuator/health/readiness` reports the process only. v1 has no database check.

## 3. Non-Functional Requirements

* Default profile talks to Microsoft Entra ID. Profile `local` talks to the IdP on `8080` and the authorization server on `8082`.
* `application.yml` holds placeholders only: `AZURE_TENANT_ID`, `AZURE_API_CLIENT_ID`, and `AZURE_SAML_METADATA_URI`.
* Access tokens stay in JavaScript memory. MSAL uses `memoryStorage`.
* Structured JSON logs may include the JWT subject. They must not include JWTs, SAML XML, private keys, or secret values.
* Custom metrics are only `saml.login.success`, `saml.login.failure`, `oauth.token.accepted`, and `oauth.token.rejected`, with no per-user dimension.
* Local development serves the SPA and the API on one origin through the Vite proxy. Production serves them on one site.
* Gate 4 tests must not call Microsoft Entra ID, the local IdP, or the local authorization server.
