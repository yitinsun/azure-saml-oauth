# 02 — Legal HTTP paths

Brownfield playbook. Run only after Gate 4 is green, and only after `01-add-swagger.md` if that playbook was signed. This playbook adds no dependency.

The SP may serve only:

| Method | Path | Role |
| --- | --- | --- |
| `GET` | `/api/public/protocols` | Protocol catalog |
| `GET` | `/api/auth/me` | SAML session principal |
| `GET` | `/api/registrations` | List records |
| `GET` | `/api/registrations/{id}` | Read one record |
| `POST` | `/api/registrations` | Create a record |
| `DELETE` | `/api/registrations/{id}` | Delete a record |
| `GET` | `/api/registrations/admin/audit` | Admin audit |
| `POST` | `/api/registrations/admin/{id}/approve` | Approve a record |
| `GET` | `/saml2/authenticate/azure` | Start SAML login |
| `POST` | `/login/saml2/sso/azure` | ACS |
| `GET` | `/saml2/metadata/azure` | SP metadata |
| `GET` | `/saml2/service-provider-metadata/azure` | SP metadata alias |
| `POST` | `/logout` | Start SLO |
| `GET` / `POST` | `/logout/saml2/slo` | SLO |
| `GET` | `/actuator/health` | Aggregate health |
| `GET` | `/actuator/health/liveness` | Process only |
| `GET` | `/actuator/health/readiness` | Process only |
| `GET` | `/v3/api-docs`, `/v3/api-docs/swagger-config`, `/swagger-ui.html`, `/swagger-ui/**` | Only when playbook 01 is signed |

Any other path returns **404**. Do not add password login, homemade token exchange, or admin user routes. Do not expose actuator env or heap dumps.

Greenfield `SamlOauthLocalFlowTest` already requests `GET /api/unknown` and expects **404**. `mvn clean test` stays the gate. After this playbook, keep that test and add `BrownfieldPathsTest`.
