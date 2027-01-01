# azure-saml-oauth

Azure Deployment: SAML 2.0, OAuth 2.0, Java 21, Spring Boot 4.2.1, Node.js 24, React 19.3.

A person signs in with SAML 2.0 against Microsoft Entra ID. Registration APIs accept OAuth 2.0 Bearer tokens with dotted scopes. Default mode uses Entra ID. Local mode uses an IdP on port 8080 and an authorization server on port 8082. The React client holds the access token in memory.

The HTTP contract is `specs/contracts/openapi.yaml`. Product rules are in `specs/greenfield/PRD.md`. The React client is specified in `specs/frontend/`. Agent halt rules are in `AGENTS.md`. The file map is `.assets/SDD-Structure.txt`. The page brochure is `.assets/Azure-SAML-OAuth-Guidelines.md`.

Stage 3 is locked until `GATE2_APPROVAL.txt` contains a line `[APPROVED: …]`. Do not invent that signature. `GATE2_APPROVAL.txt` now contains `[APPROVED: yitin]` and the signed brownfield line. The React client starts only after backend Gate 4 is green.

## Stack

| Part | Choice |
| --- | --- |
| Backend | Java 21, Spring Boot 4.2.1, Spring Security 7.2.1, OpenSAML 5.2.3, Maven, package `com.yitinsun.registration` |
| Identity | Microsoft Entra ID, or local IdP `8080` and local AS `8082` |
| API docs | springdoc OpenAPI UI 3.3.0 |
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
| `GET` | `/swagger-ui.html` | Swagger UI. |
| `GET` | `/v3/api-docs` | OpenAPI document. |

Any other Spring path returns **404**. Client errors use `application/problem+json`. SAML login starts at `/saml2/authenticate/azure`. `POST /logout` requires `X-XSRF-TOKEN`.

## Run locally

Copy `.env.example` to `.env` and set the names you need. Do not commit `.env`. PKCS#8 keys stay out of git.

Generate local PKCS#8 keys if they are missing. `start-dev.ps1` does this with openssl. Name the files only: `backend/src/main/resources/credentials/sp.key`, `sp.crt`, and for local mode `idp-server/src/main/resources/credentials/idp.key`, `idp.crt`. Convert the RSA key to PKCS#8 before the SP or IdP starts.

Azure mode needs `AZURE_TENANT_ID`, `AZURE_API_CLIENT_ID`, and `AZURE_SAML_METADATA_URI`. The React client also reads `VITE_AZURE_TENANT_ID`, `VITE_AZURE_SPA_CLIENT_ID`, and `VITE_AZURE_API_CLIENT_ID`. Those IDs are public client configuration.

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

Open `http://localhost:5173`. The dev server proxies `/api`, `/saml2`, `/login/saml2`, and `/logout` to `http://localhost:8081`. Sign in on that page.

Local Swagger UI: `http://localhost:8081/swagger-ui.html`.

From the repository root:

```
.\start-dev.ps1 -Mode Azure
.\start-dev.ps1 -Mode Local
```

## Run on Azure

The hosted service is one Linux App Service container that serves the React build and the API on the same HTTPS origin:

`https://azure-saml-oauth.azurewebsites.net`

nginx listens on `8080` and proxies `/api`, `/saml2`, `/login/saml2`, `/logout`, `/actuator`, and the Swagger paths to Spring Boot on `8081`. The process reads `AZURE_TENANT_ID`, `AZURE_API_CLIENT_ID`, and `AZURE_SAML_METADATA_URI`. Hosted SAML also reads `AZURE_SAML_ENTITY_ID` because Entra ID cannot register `azurewebsites.net` as an identifier URI. The PKCS#8 key is the app setting `SAML_SP_KEY`. The public SP certificate is baked into the image as `sp.crt`. `WEBSITES_PORT` is `8080`.

Do not put a production private key, JWT, SAMLResponse, or `AZURE_*` secret value in the repository. The resource group is `azure-saml-oauth-rg`. The App Service plan is `azure-saml-oauth-plan` in `westus2`. The registry is `azuresamloauthacr.azurecr.io`. `Dockerfile` builds the same-site image. `deploy/nginx.conf` and `deploy/start.sh` start nginx and the jar.

App Service, Azure Container Registry, and the App Service plan can incur charges while they run.

Hosted Swagger UI: `https://azure-saml-oauth.azurewebsites.net/swagger-ui.html`.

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

`npm test` uses a fake adapter and does not need the backend. The opt-in integration file runs only when `AUTH_API_BASE` is set. Point that variable at the local SP, not at Entra ID and not at the App Service host:

```
AUTH_API_BASE=http://localhost:8081 npm test
```

## Repository map

| Path | Role |
| --- | --- |
| `backend/` | Spring Boot SP and resource server |
| `idp-server/` | Local SAML IdP |
| `auth-server/` | Local OAuth AS |
| `frontend/` | React client |
| `Dockerfile` | Same-site image: React build, nginx, and the API jar |
| `deploy/` | nginx config and container start script |
| `specs/greenfield/` | Backend product, design, stack, and tests |
| `specs/frontend/` | React product, design, stack, and tests |
| `specs/contracts/openapi.yaml` | HTTP contract |
| `specs/domain/glossary.md` | Shared auth language |
| `specs/brownfield/` | Signed changes after the first backend build |
| `AGENTS.md` | Gate and lifecycle rules for agents |
