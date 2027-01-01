# Frontend testing plan

Command, from `frontend/`:

```bash
npm test
```

There is no coverage percentage for the client. Do not invent one.

## `App.test.tsx`

| Case | Expected |
| --- | --- |
| Startup with no SAML session | Protocol cards render. Sign-in control is visible. Human-figure avatar is hidden. |
| `/api/auth/me` **200** | Signed-in header shows the human-figure avatar and the SAML name. |
| Call registrations without a token | Result line reports **401**. |
| Call registrations with a mocked token | Result line reports **200**. Access token is not written to `localStorage`. |
| Sign out | `POST /logout` is submitted with CSRF. Sign-in control returns. |
| Problem **403** | Problem `detail` is visible. |

Use a fake Axios adapter or mocked `apiClient`. Mock MSAL and local PKCE. Do not call the backend, Entra ID, the local IdP, or the local authorization server. `npm test` must pass with no server running.

## Opt-in integration with the local backend

`src/App.integration.test.tsx` calls the real API. The whole file is skipped unless `AUTH_API_BASE` is set, so a normal `npm test` does not need Java.

Start the local IdP, authorization server, and SP with profile `local` first. Then, from `frontend/`:

```bash
AUTH_API_BASE=http://localhost:8081 npm test
```

| Case | Expected |
| --- | --- |
| `GET /api/public/protocols` | Two protocol objects |
| `GET /api/auth/me` without a session | **401** |
| `GET /api/registrations` without a Bearer token | **401** |

Use HTTP against `AUTH_API_BASE`. Do not mock that call. Do not point `AUTH_API_BASE` at Microsoft Entra ID.
