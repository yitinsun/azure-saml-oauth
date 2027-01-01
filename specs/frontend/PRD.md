# Frontend PRD: Azure SAML OAuth client

The client signs in with SAML 2.0, acquires an OAuth 2.0 access token, calls the registration API, and signs out with SAML Single Logout. It does not own identity. The contract is `specs/contracts/openapi.yaml`. SAML browser redirects are named in `specs/greenfield/PRD.md`.

Build this pass only after the backend Gate 4 is green. Gate 4 is `mvn clean test` from `backend/`. A green Gate 4 means the backend is implemented, and that is when React client implementation starts. Style follows `specs/frontend/DESIGN.md` and [Control Center](https://www.controlcenter.com/). The signed-in header shows the original human-figure avatar. Do not change the OpenAPI file from the client.

## 1. Startup

* Call `GET /api/public/protocols` and render the two protocol cards.
* Call `GET /api/auth/me` with credentials.
* On **200**, show the signed-in header with the human-figure avatar and the SAML name.
* On **401**, show **Sign in with Entra ID (SAML 2.0)** in Azure mode, or **Sign in with local IdP (SAML 2.0)** in local mode.
* In local mode, call `finishLocalLogin()` once so a redirect back from `/oauth2/authorize` can complete.

## 2. SAML sign-in

* The sign-in control navigates to `/saml2/authenticate/azure` on the Vite origin.
* After ACS, `GET /api/auth/me` returns **200**. Show the signed-in panel.
* Send `X-XSRF-TOKEN` on every unsafe cookie method, including `POST /logout`. Axios uses `withCredentials: true` and `withXSRFToken: true`.

## 3. OAuth token and registration API

* Azure mode: MSAL Authorization Code + PKCE with `memoryStorage`. Request `api://<api-client-id>/registration.read` and, when the person asks for write or admin actions, the matching API scopes.
* Local mode: Authorization Code + PKCE against `http://localhost:8082`. PKCE verifier and `state` may live in `sessionStorage` only for the redirect round-trip.
* Keep the access token in a JavaScript variable. Do not write the access token to `localStorage` or `sessionStorage`.
* Axios sends `Authorization: Bearer` only on `/registrations` URLs.
* **Test /api/registrations without Bearer Token** clears the in-memory token and expects **401**.
* List, create, delete, audit, and approve call only the OpenAPI operations. Show problem `detail` on failure.
* A **401** on a registration call does not fall back to the SAML session.

## 4. Signed-in session

* Show the human-figure avatar, `name`, `idp`, and `authorities` from `/api/auth/me`.
* **Sign out** submits `POST /logout` with the CSRF header and starts SAML Single Logout.

## 5. Out of this client

No password form on this page, no tokens in `localStorage`, no direct browser calls to `http://localhost:8081`, and no second authenticated product page beyond the protocol cards, the signed-in header, and the registration panel.
