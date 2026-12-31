# azure-saml-oauth

Azure + SAML2 + OAuth2: Java 21, Spring Boot 4.2.1, Node.js 24, React 19.3.

A person signs in with SAML 2.0 against Microsoft Entra ID. Registration APIs accept OAuth 2.0 Bearer tokens with dotted scopes. Default mode uses Entra ID. Local mode uses an IdP on port 8080 and an authorization server on port 8082. The React client holds the access token in memory.

The HTTP contract is `specs/contracts/openapi.yaml`. Product rules are in `specs/greenfield/PRD.md`. The React client is specified in `specs/frontend/`. Agent halt rules are in `AGENTS.md`. The file map is `.assets/SDD-Structure.txt`. The page brochure is `.assets/Azure-SAML-OAuth-Guidelines.md`.

Stage 3 is locked until `GATE2_APPROVAL.txt` contains a line `[APPROVED: …]`. Do not invent that signature. `GATE2_APPROVAL.txt` now contains `[APPROVED: yitin]` and the signed brownfield line. The React client starts only after backend Gate 4 is green.

## Stack

| Part | Choice |
| --- | --- |
| Backend | Java 21, Spring Boot 4.2.1, Spring Security 7.2.1, OpenSAML 5.2.3, Maven, package `com.yitinsun.registration` |
| Identity | Microsoft Entra ID, or local IdP `8080` and local AS `8082` |
| Frontend | Node.js 24, React 19.3, TypeScript 7.1, Vite 8.4, Axios 1.23.0, `@azure/msal-browser` 5.32.0 |

## HTTP API

| Method | Path | Result |
| --- | --- | --- |
| `GET` | `/api/public/protocols` | **200** protocol catalog. |
| `GET` | `/api/auth/me` | **200** SAML principal, or **401**. |
| `GET` | `/api/registrations` | **200** with `registration.read`, or **401** / **403**. |
| `GET` | `/api/registrations/{id}` | **200**, **404**, or **401** / **403**. |
| `POST` | `/api/registrations` | **201** with `registration.write`. |
| `DELETE` | `/api/registrations/{id}` | **200** with `registration.write`. |
| `GET` | `/api/registrations/admin/audit` | **200** with `registration.admin`. |
| `POST` | `/api/registrations/admin/{id}/approve` | **200** with `registration.admin`. |
| `GET` | `/actuator/health` | Aggregate health. |
| `GET` | `/actuator/health/liveness` | Process only. |
| `GET` | `/actuator/health/readiness` | Process only. |

Any other path returns **404**. Client errors use `application/problem+json`. SAML login starts at `/saml2/authenticate/azure`. `POST /logout` requires `X-XSRF-TOKEN`.

## Run locally

Copy `.env.example` to `.env` and set the names you need. Do not commit `.env`. PKCS#8 keys stay out of git.

Generate local PKCS#8 keys if they are missing. `start-dev.ps1` does this with openssl. Name the files only: `backend/src/main/resources/credentials/sp.key`, `sp.crt`, and for local mode `idp-server/src/main/resources/credentials/idp.key`, `idp.crt`. Convert the RSA key to PKCS#8 before the SP or IdP starts.

Azure mode needs `AZURE_TENANT_ID`, `AZURE_API_CLIENT_ID`, and `AZURE_SAML_METADATA_URI`.

From `backend/`:

```
mvn spring-boot:run
```

or, for the offline profile after the IdP and AS are up:

```
mvn spring-boot:run -Dspring-boot.run.profiles=local
```

From `frontend/`:

```
npm install
npm run dev
```

Open `http://localhost:5173`. The dev server proxies `/api`, `/saml2`, `/login/saml2`, and `/logout` to `http://localhost:8081`.

From the repository root:

```
.\start-dev.ps1 -Mode Azure
.\start-dev.ps1 -Mode Local
```

## Tests

From `backend/`:

```
mvn clean test
```

JaCoCo line coverage must be at least 80%. Tests must not call Microsoft Entra ID.

From `frontend/`:

```
npm test
```

`npm test` uses a fake adapter and does not need the backend. The opt-in integration file runs only when `AUTH_API_BASE` is set. Point that variable at the local SP, not at Entra ID:

```
AUTH_API_BASE=http://localhost:8081 npm test
```

## Repository map

| Path | Role |
| --- | --- |
| `backend/` | Spring Boot SP and resource server; created after Gate 2 |
| `idp-server/` | Local SAML IdP; created after Gate 2 |
| `auth-server/` | Local OAuth AS; created after Gate 2 |
| `frontend/` | React client; created after Gate 4 |
| `specs/greenfield/` | Backend product, design, stack, and tests |
| `specs/frontend/` | React product, design, stack, and tests |
| `specs/contracts/openapi.yaml` | HTTP contract |
| `specs/domain/glossary.md` | Shared auth language |
| `specs/brownfield/` | Signed changes after the first backend build |
| `AGENTS.md` | Gate and lifecycle rules for agents |
