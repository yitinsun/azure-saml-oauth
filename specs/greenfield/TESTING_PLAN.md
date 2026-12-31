# Testing plan: backend v1

Gate 4 command, from `backend/`:

```bash
mvn clean test
```

JaCoCo line coverage must be ≥ 0.80. No `@Disabled` and no `@Ignore`. Tests must not call Microsoft Entra ID, the local IdP on `8080`, or the local authorization server on `8082`.

## Mandatory classes

### `SamlAuthorityConverterTest`

| Case | Expected |
| --- | --- |
| Assertion with no role claim | `ROLE_USER` and `FACTOR_SAML_RESPONSE` |
| Assertion with `app-admin` on the Entra role claim | Also `ROLE_ADMIN` |
| Assertion with `app-user` | No `ROLE_ADMIN` |

### `RegistrationServiceTest`

| Case | Expected |
| --- | --- |
| Seed store | `reg-1001` is present with status `APPROVED` |
| Create a record | New id, owner from the caller, status `PENDING_REVIEW` |
| Get unknown id | Empty |
| Delete unknown id | Empty |
| Approve a pending record | Status becomes `APPROVED` |
| Approve unknown id | Empty |

### `SamlOauthLocalFlowTest`

`@SpringBootTest` with a random port. Test config uses a classpath SAML metadata file and a test JWT decoder. CSRF header is sent on unsafe SAML-chain methods.

| Case | Expected |
| --- | --- |
| `GET /api/public/protocols` | **200** and two protocol objects |
| `GET /api/auth/me` without a session | **401** |
| `GET /api/registrations` without a Bearer token | **401** |
| `GET /api/registrations` with a SAML session and no Bearer token | **401** |
| `GET /api/registrations` with a test JWT that has `registration.read` | **200** |
| `GET /api/registrations` with a test JWT that has only `registration.write` | **403** |
| `POST /api/registrations` with `registration.write` | **201** |
| `POST /api/registrations` with only `registration.read` | **403** |
| `GET /api/registrations/admin/audit` with `registration.admin` | **200** |
| `GET /api/registrations/admin/audit` with only `registration.read` | **403** |
| `GET /api/registrations/missing` with `registration.read` | **404** |
| `GET /api/unknown` | **404** |
| `POST /logout` without `X-XSRF-TOKEN` | **403** |
| `GET /actuator/health/liveness` | **200** |
| `GET /actuator/health/readiness` | **200** |

No test in this class calls Microsoft Entra ID.

### `BrownfieldPathsTest`

Not mandatory in greenfield v1. Add it when playbook 02 is signed.

## Local UI against that profile

This is how a person runs the React client against the backend. It is not a second coverage gate.

Azure mode:

1. Set `AZURE_TENANT_ID`, `AZURE_API_CLIENT_ID`, and `AZURE_SAML_METADATA_URI`.
2. From `backend/`: `mvn spring-boot:run`
3. From `frontend/`: `npm run dev`
4. Open `http://localhost:5173`. Sign in with SAML, confirm `/api/auth/me`, then call `/api/registrations` with an MSAL token.

Local mode:

1. Start `idp-server` on `8080` and `auth-server` on `8082`.
2. From `backend/`: `mvn spring-boot:run -Dspring-boot.run.profiles=local`
3. From `frontend/`: set `VITE_AUTH_MODE=local` and run `npm run dev`
4. Complete SAML login at the local IdP form. Acquire a PKCE token from `8082`. Call the registration API.

The browser talks to `http://localhost:5173`. The Vite proxy forwards `/api`, `/saml2`, `/login/saml2`, and `/logout` to `http://localhost:8081`.

## Not mandatory in v1

A live Entra tenant, Docker, Testcontainers, and a browser automation library. The opt-in frontend check is specified in `specs/frontend/TESTING_PLAN.md`.
