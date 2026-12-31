# 03 — Security boundary

Brownfield playbook. Run only after Gate 4 is green. This playbook adds no dependency and does not edit `backend/pom.xml` by itself.

Signed work, if a human still wants a security pass, is limited to confirming:

* CSRF remains `csrf.spa()` on the SAML chain. It is not disabled.
* CSRF stays disabled only on `/api/registrations/**`, which uses Bearer tokens.
* The access token is not stored in `localStorage`. MSAL uses `memoryStorage`.
* A SAML session cookie does not authorize `/api/registrations/**`.
* PKCS#8 keys `sp.key` and `idp.key` are not committed.
* Logs and problem bodies do not print JWTs, SAML XML, private keys, or `AZURE_*` secret values.
* `application.yml` still contains placeholders only.
* Liveness does not call Microsoft Entra ID.

If the requested change is a new filter beyond the signed chain, a new dependency, disabling CSRF on the SAML chain, putting tokens in browser storage, or minting a homemade JWT from a SAML session, halt and re-plan.
