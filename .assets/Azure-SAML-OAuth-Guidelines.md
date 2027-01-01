# Azure SAML OAuth — guidelines

Brochure for the person on the page and for anyone reviewing the lab. It states why the page exists, the rules the design follows, and how to use the page. It does not add paths, status codes, or cookie names. Those stay in `.assets/SDD-Structure.txt`, `specs/contracts/openapi.yaml`, and `specs/`.

This brochure does not generate code.

## Contents

1. [Business purpose](#1-business-purpose)
2. [Design principles](#2-design-principles)
3. [How one session works](#3-how-one-session-works)
4. [User manual](#4-user-manual)
5. [What this version does not do](#5-what-this-version-does-not-do)

## 1. Business purpose

A person signs in with SAML 2.0, sees the signed-in portrait, and then calls registration APIs with an OAuth 2.0 access token. Sign out starts SAML Single Logout.

v1 is a Spring Boot Relying Party and resource server plus a React page. Default mode uses Microsoft Entra ID. Local mode uses an IdP on port `8080` and an authorization server on port `8082`. Registration records live in process memory.

### Who it is for

| Reader | What they use the lab for |
| --- | --- |
| The person on the page | SAML sign-in, scoped API calls, sign-out. |
| Someone running the lab | Start the SP and Vite in Azure mode, or the IdP, AS, SP, and Vite in local mode. Open the hosted App Service URL for the same-site deploy. |
| Someone reviewing the design | Dual filter chains, dotted scopes, in-memory tokens, CSRF on the SAML chain. |

### What a turn does

| Action | What you get |
| --- | --- |
| Open the page | The wordmark `Control Center`, the two protocol cards, and the SAML sign-in control. |
| Sign in with SAML | The header shows the human-figure avatar and the SAML name. |
| Call `/api/registrations` without a Bearer token | `401`. The SAML session is not accepted on that path. |
| Acquire a token and call `/api/registrations` | `200` and the registration list. |
| Sign out | SAML Single Logout. The sign-in control returns. |

## 2. Design principles

1. **SAML authenticates the browser.** `GET /api/auth/me` uses the session cookie.
2. **OAuth authorizes the API.** `/api/registrations/**` requires a Bearer JWT with a dotted scope.
3. **Access token in memory.** MSAL uses `memoryStorage`. Never `localStorage`.
4. **CSRF on the SAML chain.** `csrf.spa()`. The SPA sends `X-XSRF-TOKEN` on `POST /logout`.
5. **Same site.** Vite proxy locally. Production SPA and API share one site. Local ACS and entity ID stay on `http://localhost:5173`.
6. **PKCS#8 keys.** `sp.key` and `idp.key` stay out of git.
7. **Legal paths only.** Named API, SAML, health, and signed Swagger paths. Any other Spring path is **404**.
8. **Tests do not call Entra ID.** `mvn clean test` from `backend/` is the gate. JaCoCo line coverage must be at least 0.80.
9. **React starts after Gate 4.** A green `mvn clean test` from `backend/` means the backend is implemented. Then build the client. Page style follows [Control Center](https://www.controlcenter.com/). The signed-in header shows the original human-figure avatar.
10. **The browser calls relative URLs.** Locally, Vite proxies `/api`, `/saml2`, `/login/saml2`, and `/logout` to `http://localhost:8081`. A hosted page is served from the same origin as the API.

## 3. How one session works

```mermaid
flowchart TD
  open[Open the page] --> me[GET /api/auth/me]
  me -->|200| signed[Signed-in header with avatar]
  me -->|401| saml[SAML sign-in]
  saml --> idp[Entra ID or local IdP]
  idp --> acs[POST /login/saml2/sso/azure]
  acs --> signed
  signed --> token[Acquire OAuth access token]
  token --> api[GET /api/registrations with Bearer]
  signed --> logout[POST /logout]
  logout --> saml
```

1. The page loads and calls `GET /api/auth/me`.
2. SAML login redirects through `/saml2/authenticate/azure`.
3. The SPA acquires an access token and calls the registration API.
4. Sign out starts SAML Single Logout.

| HTTP result | What the page shows |
| --- | --- |
| `/api/auth/me` **200** | Human-figure avatar and SAML name. |
| `/api/auth/me` **401** | Sign-in control. |
| `/api/registrations` **401** | The SAML session is not enough. |
| `/api/registrations` **200** | Registration list. |
| Problem **403** | The problem `detail`. |

A problem body is `application/problem+json` with `type`, `title`, `status`, and `detail`. The body must not contain a JWT, a SAMLResponse, a private key, or a secret value.

### Where the pieces sit

Local Azure mode:

```mermaid
flowchart LR
  page[Vite page :5173] --> proxy[Vite proxy]
  proxy --> sp[SP and resource server :8081]
  sp --> entra[Microsoft Entra ID]
```

Local mode:

```mermaid
flowchart LR
  page[Vite page :5173] --> proxy[Vite proxy]
  proxy --> sp[SP :8081]
  sp --> idp[Local IdP :8080]
  page --> as[Local AS :8082]
  sp --> as
```

Hosted shape:

```mermaid
flowchart LR
  browser[Browser] --> app[App Service same-site container]
  app --> nginx[nginx :8080]
  nginx --> api[SP and resource server :8081]
  api --> entra[Microsoft Entra ID]
```

The default profile reads `AZURE_TENANT_ID`, `AZURE_API_CLIENT_ID`, and `AZURE_SAML_METADATA_URI`. Hosted SAML also names `AZURE_SAML_ENTITY_ID` and `SAML_SP_KEY`. Do not copy secret values into notes, tickets, or the audit log.

## 4. User manual

### 4.1 Before you open the page

Follow `README.md` for the start commands. Stage 3 code is locked until `GATE2_APPROVAL.txt` contains `[APPROVED: …]`. After Gate 4, `start-dev.ps1` starts the processes.

In short, for the local Azure loop:

1. Set `AZURE_TENANT_ID`, `AZURE_API_CLIENT_ID`, and `AZURE_SAML_METADATA_URI`.
2. From `backend/`, start `mvn spring-boot:run`.
3. From `frontend/`, run `npm install` once if `node_modules` is missing, then `npm run dev`.
4. Open `http://localhost:5173`. The dev server proxies `/api`, `/saml2`, `/login/saml2`, and `/logout` to `http://localhost:8081`.
5. Local Swagger UI is `http://localhost:8081/swagger-ui.html`.

The hosted page is the App Service URL in `README.md`. That container serves the React build and the API together.

Stop each process with Ctrl+C in its terminal.

### 4.2 How the screen is organized

Wide content, max **60rem**, on a champagne page. Temper-mint header and footer. Inter type.

1. Header: wordmark `Control Center`. After SAML sign-in, the human-figure avatar and the name.
2. Line: `Sign in with SAML 2.0. Call registration APIs with OAuth 2.0.`
3. Two protocol cards.
4. Registration panel after sign-in.
5. A problem line, only when a call fails.

### 4.3 Signing in and calling the API

1. Open the page. Locally that is `http://localhost:5173`. Hosted, that is the App Service URL.
2. Choose **Sign in with Entra ID (SAML 2.0)** and complete the IdP login.
3. Confirm the avatar and name in the header.
4. Call the registration API without a token and confirm **401**.
5. Acquire a token and call the API again.

### 4.4 Signing out

Press **Single Logout (SLO)**. The sign-in control returns.

### 4.5 When the page looks stuck

| What you see | What to do |
| --- | --- |
| Vite `ECONNREFUSED` | The SP is down. Start it, then reload the Vite page. |
| SAML login fails at startup | Confirm metadata URI and that the local IdP started before the SP. |
| Hosted SAML returns **401** after Entra ID | Confirm `AZURE_SAML_METADATA_URI` is the app-specific federation metadata, and that the Entra app has a signing certificate. |
| `/api/registrations` stays **401** after SAML | Acquire an access token. The session cookie is not enough. |
| Swagger UI says it failed to load remote configuration | `GET /v3/api-docs/swagger-config` must return **200**. |
| Port 8081 already in use | Stop the SP that is already listening, then start one process. |
| The hosted page is blank | The SPA assets must load from the same App Service origin. Hard-refresh after a new image. |

## 5. What this version does not do

- No password login on the SP.
- No homemade JWT minted from a SAML session.
- No tokens in `localStorage`.
- No CSRF disabled on the SAML chain.
- No live Entra ID calls in `mvn clean test`.
- No PostgreSQL registration table.

Paths and fields: `specs/contracts/openapi.yaml`. Page behavior: `specs/frontend/PRD.md` and `specs/frontend/DESIGN.md`. Words: `specs/domain/glossary.md`.
