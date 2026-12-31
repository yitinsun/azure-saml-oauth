# Glossary

Words below are the ones the API, the SAML Relying Party, the resource server, and the React client share.

| Term | Meaning |
| --- | --- |
| Relying Party | This Spring Boot SP. Registration id `azure`. |
| Identity Provider | Microsoft Entra ID in the default profile. Local OpenSAML IdP on port `8080` in profile `local`. |
| Authorization server | Microsoft Entra ID in the default profile. Local Spring Authorization Server on port `8082` in profile `local`. |
| Resource server | The SP chain that accepts Bearer JWTs on `/api/registrations/**`. |
| SAML assertion | Signed XML that proves the browser login. Validated by `OpenSaml5AuthenticationProvider`. |
| ACS | Assertion Consumer Service. `http://localhost:5173/login/saml2/sso/azure`. |
| Access token | Short-lived JWT. Held in React memory. Sent as `Authorization: Bearer` on `/api/registrations/**`. |
| `scp` | Space-separated scope claim on Entra ID and local AS access tokens. Spring maps each value to `SCOPE_<scope>`. |
| Scope | `registration.read`, `registration.write`, or `registration.admin`. |
| CSRF token | Value in cookie `XSRF-TOKEN`. The SPA copies it to header `X-XSRF-TOKEN` on unsafe SAML-chain methods, including `POST /logout`. |
| Single Logout | Browser `POST /logout` that starts SAML SLO with the IdP. |
| Problem Detail | RFC 9457 body with `type`, `title`, `status`, and `detail`. |
| Registration record | In-memory row with `id`, `serviceName`, `owner`, `status`, and `createdAt`. |
| Human-figure avatar | Original SVG portrait in the signed-in header. Specified in `specs/frontend/DESIGN.md`. |

## Authorities

| Authority | Meaning |
| --- | --- |
| `ROLE_USER` | Always granted after a valid SAML assertion. |
| `ROLE_ADMIN` | Granted when the assertion carries Entra app role `app-admin`. |
| `FACTOR_SAML_RESPONSE` | Authentication factor for SAML login. |
| `SCOPE_registration.read` | May list and fetch registration records. |
| `SCOPE_registration.write` | May create and delete registration records. |
| `SCOPE_registration.admin` | May read the audit summary and approve a record. |
