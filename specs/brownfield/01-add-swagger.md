# 01 — Swagger UI (springdoc)

Brownfield playbook. Run only after Gate 4 is green. Adding this dependency is **high impact**: it is not in `specs/greenfield/TECH_STACK.md`. Wait for a new human signature before editing `backend/pom.xml`.

Swagger publishes the HTTP API that already exists. It does not change status codes, the in-memory store, or CSRF. The written contract stays `specs/contracts/openapi.yaml`.

**Library:** `org.springdoc:springdoc-openapi-starter-webmvc-ui` **3.3.0** (Spring Boot 4.2.x line). Do not use Springfox or a 2.x starter built for Boot 3.

| Item | Value |
| --- | --- |
| Module | `backend/` |
| Spring Boot | 4.2.1 |
| Java | 21 |
| Root package | `com.yitinsun.registration` |
| Current SAML user | `GET /api/auth/me` |
| List registrations | `GET /api/registrations` |

After enablement: `http://localhost:8081/swagger-ui.html` and `http://localhost:8081/v3/api-docs`.

Hide actuator paths from the UI. Do not document password login on the SP.

Permit the Swagger paths on the SAML chain only after this playbook is signed. CSRF still applies to documented cookie `POST` operations. Documented `/api/registrations/**` operations still require a Bearer token.

## Check

From `backend/`: `mvn clean test` still passes, and `mvn -q dependency:tree` shows a single springdoc 3.x webmvc UI artifact.
