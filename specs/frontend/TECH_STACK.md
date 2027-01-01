# Frontend tech stack

Module root: `frontend/`.

| Item | Choice |
| --- | --- |
| Node.js | 24 |
| React | 19.3 |
| TypeScript | 7.1 |
| Vite | 8.4 |
| HTTP | Axios 1.23.0 |
| Azure tokens | `@azure/msal-browser` 5.32.0 |
| Tests | Vitest and Testing Library |

## Allowed dependencies

`react`, `react-dom`, `axios`, `@azure/msal-browser`, `@fontsource/inter`.

Dev: `typescript`, `vite`, `@vitejs/plugin-react`, `vitest`, `jsdom`, `@testing-library/react`, `@testing-library/jest-dom`, `@testing-library/user-event`, and the `@types/react` packages that match React 19.

No UI kit, no router library, no data-grid, no chart library, no analytics SDK.

Axios `withXSRFToken` must be the boolean `true`. Use Axios 1.23.0 or later so a truthy non-boolean value cannot leak the CSRF header.

MSAL `cache.cacheLocation` is `memoryStorage`.

## Dev proxy

`vite.config.ts` proxies `/api`, `/saml2`, `/login/saml2`, and `/logout` to `http://localhost:8081`. The client calls relative URLs. Do not point the browser at `http://localhost:8081` directly: the SPA would not share the SAML session cookie with ACS on the Vite origin.

Local PKCE talks to `http://localhost:8082` only for `/oauth2/authorize` and `/oauth2/token`. That authorization server allows origin `http://localhost:5173`.

`VITE_AUTH_MODE` is `azure` by default and `local` for the offline profile. Azure mode also reads `VITE_AZURE_TENANT_ID`, `VITE_AZURE_SPA_CLIENT_ID`, and `VITE_AZURE_API_CLIENT_ID`. Those IDs are public client configuration.
