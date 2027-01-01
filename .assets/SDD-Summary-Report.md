# SDD summary — azure-saml-oauth

Written 2026-12-31 from the specs and the build that followed them. The file map is `.assets/SDD-Structure.txt`. `GATE2_APPROVAL.txt` contains `[APPROVED: yitin]`. Backend Gate 4, the React client, the signed brownfield playbooks, and the hosted App Service image are in this tree.

This report does not generate code.

## Contents

1. [What Spec-Driven Development meant on this project](#1-what-spec-driven-development-meant-on-this-project)
2. [Every markdown file — key points](#2-every-markdown-file--key-points)
3. [Important considerations](#3-important-considerations)
4. [Naming conventions](#4-naming-conventions-here-and-how-other-projects-name-the-same-ideas)
5. [Common issues and what to do](#5-common-issues-and-what-to-do)
6. [Short reading order](#6-short-reading-order)

## 1. What Spec-Driven Development meant on this project

Spec-Driven Development (SDD) here means `.assets/SDD-Structure.txt` plus the markdown under `specs/` are the source of behavior. Code is a later reading of those files. An agent does not invent a path, a status code, a Maven dependency, or a coverage number that the specs do not already name.

The experience of the reference repo `control-center-registration` split SDD into four kinds of document. This repo copies that split and changes the product:

| Kind | Where | Role |
| --- | --- | --- |
| Generator specs | `specs/greenfield/` and `specs/frontend/` | These files are allowed to cause code, at their gates. |
| Change playbooks | `specs/brownfield/` | One signed playbook per change after Gate 4. |
| Evaluation indexes | `specs/scenarios/` | They record what should be true. They do not create tasks or code. |
| Agent controls | `AGENTS.md`, `INSTRUCTIONS.md`, `ORCHESTRATION_MANIFEST.md`, `.cursor/rules/*.mdc`, `.cursor/skills/azure-saml-oauth-sdlc/SKILL.md` | These tell the agent when to stop. They are not the product. |

The design notes `.notes/saml-oauth-01.md`, `.notes/saml-oauth-02.md`, and `.notes/saml-oauth-03.md` supplied the SAML and OAuth shape. Where a note disagrees with a spec, the spec wins. `specs/scenarios/03-ambiguous.md` is the v1 pick for the phrases that had more than one implementation.

### What worked

- Gate 2 is a file. `GATE2_APPROVAL.txt` contains `[APPROVED: yitin]`. Repairing the implementation so it matches the current contract does not need a new signature. A new path, a dependency absent from the signed stack, or a lower test bar still waits for a human line. Do not invent that signature.
- Product, design, stack, tests, the OpenAPI contract, and the closed choices were separate files. Paths and status codes exist in both `specs/greenfield/PRD.md` and `specs/contracts/openapi.yaml`, and they match.
- The build stayed the ordered pipeline: Gate 2, Stage 3 config plus `RegistrationService` plus the Spring module, then `mvn clean test` from `backend/`, then the React client. Tests do not call Microsoft Entra ID.
- The latest measured backend run is `mvn clean test` from `backend/`: 27 tests, 0 failures. `backend/target/site/jacoco/jacoco.csv` currently sums to 183 lines covered and 42 missed, ratio 0.8133333333333334. `SDLC_METRICS.json` stores that ratio. The client plan has no coverage percentage, so none was invented.
- Scenario 01 still records the first greenfield Gate 4: 24 tests and ratio 0.811059907834101. Scenario 02 records the brownfield exit: 27 tests and ratio 0.8133333333333334. Specs win. Measured files win over a stale Outputs line.
- The React page speaks only the OpenAPI operations plus the named SAML redirects. It keeps the access token in memory, sends `X-XSRF-TOKEN` on logout, and shows an original human-figure avatar after SAML sign-in.
- The hosted App Service origin serves the React build and the API together. SAML sign-in on that origin returns the signed-in header. A registration call without a Bearer token returns **401**.

### Tendency

SDD in this form tends toward small, named artifacts and hard stops.

- One behavior, one file role. A design note that mentions password login, homemade JWTs, or tokens in `localStorage` stays context until `03-ambiguous.md` picks the other option.
- High-impact moves (a `pom` dependency outside the signed stack, lowering the 80% bar) wait for a human signature.
- Ambiguity is a written pick: Entra default with a local profile, in-memory store, Vite proxy, CSRF on the SAML chain, in-memory access token, Gate 4 before frontend, Control Center style, and the human-figure avatar.
- The agent is governed by files it must re-read (`AGENTS.md`, rules), not by chat memory.
- The risk that grows with SDD is drift. Scenario Outputs and some notes still carry the local Vite origin. Specs win. Measured files win over a stale Outputs line.

### Technology the specs actually bound

**Backend.** Java 21, Spring Boot parent 4.2.1, Spring Security 7.2.1, OpenSAML 5.2.3, Maven from `backend/`, artifact `azure-saml-oauth`, groupId `com.yitinsun`, package `com.yitinsun.registration`. JaCoCo 0.8.16, line coverage at least 0.80. Greenfield allow-list: Web MVC, SAML2, OAuth2 resource server, Actuator, Validation, `starter-test`. Local companions: `idp-server` and `auth-server`. Brownfield playbook 01 added `org.springdoc:springdoc-openapi-starter-webmvc-ui` 3.3.0 after a human signature. No JJWT, Redis, Kafka, Lombok, PostgreSQL, or CSRF disabled on the SAML chain. Greenfield excluded springdoc.

**Contract.** `specs/contracts/openapi.yaml` matches the PRD. Public protocols, SAML `/me`, scoped registrations, and the three health paths. Signed Swagger paths are `/v3/api-docs`, `/v3/api-docs/swagger-config`, `/swagger-ui.html`, and `/swagger-ui/**`. Any other Spring path is **404**.

**Frontend.** Node is not a backend dependency. Node.js 24, React 19.3.1, TypeScript 7.1.2, Vite 8.4.6, Axios 1.23.0, MSAL 5.32.0, Inter. The client calls relative URLs. Vite proxies `/api`, `/saml2`, `/login/saml2`, and `/logout` to `http://localhost:8081`. No router, no UI kit, and no coverage percentage.

**Hosted shape.** One Linux App Service container serves the React build and the API. nginx listens on 8080 and proxies the legal backend prefixes to Spring on 8081. Secrets stay in app settings and are named `AZURE_TENANT_ID`, `AZURE_API_CLIENT_ID`, `AZURE_SAML_METADATA_URI`, `AZURE_SAML_ENTITY_ID`, and `SAML_SP_KEY`.

**Evidence files (not markdown).** `GATE2_APPROVAL.txt`, `SDLC_AUDIT_LOG.json`, `SDLC_METRICS.json`, `backend/target/site/jacoco/jacoco.csv`.

## 2. Every markdown file — key points

### Root

#### `README.md`

How to run the lab: Azure or local processes from `backend/` and `frontend/`, then `start-dev.ps1`. Tests: `mvn clean test` and `npm test`. The hosted page is the App Service URL. Do not put `SAML_SP_KEY` or other secret values in the README.

**Consideration.** The previous README stopped at the local loop. The current file names the running stack, Swagger, and the hosted origin.

#### `AGENTS.md`

The halt document the agent reads first. Lists which spec has which role. Gate 2 lock. Stage order. Tests from `backend/` with no live Entra ID, three retries, then stop. Secrets are named and not copied. Out of backend v1: password login, homemade JWTs, PostgreSQL, tokens in `localStorage`, CSRF disabled on the SAML chain, and any HTTP path not named in `PRD.md`. Greenfield excluded springdoc. Signed playbook 01 added it. The React client starts after Gate 4 and does not change the OpenAPI contract.

**Consideration.** A new path is still a stop. This summary does not authorize one.

### `.assets/`

#### `SDD-Structure.txt`

The file map. Specs win when a design note disagrees. Package is `com.yitinsun.registration`.

**Consideration.** The brochure and the summary belong on this map. A brochure does not generate code.

#### `backend-frontend.txt`

The class and file map for `backend/`, `idp-server/`, `auth-server/`, and `frontend/`. Package `com.yitinsun.registration`. Maven groupId `com.yitinsun`.

**Consideration.** Keep this map aligned with the trees. It is a map, not a second contract.

#### `Azure-SAML-OAuth-Guidelines.md`

Brochure for the person on the page: why the lab exists, the ten design principles, the session diagram, and the page manual. It does not add paths. Start steps are repeated in short form. Secret properties are named and their values are not copied.

**Consideration.** If a path, a cookie name, or a form label changes, edit the contract or the frontend PRD first, then this brochure. Do not let the brochure become a second contract.

#### `SDD-Summary-Report.md`

This file. It judges the tree. It does not generate code.

**Consideration.** Update it when a signed playbook changes the stack. Do not paste a new coverage ratio here until `mvn clean test` has produced it.

### `.notes/`

#### `saml-oauth-01.md`

Entra SAML 2.0 plus OAuth 2.0 design input. Dual chains, MSAL, in-memory token, ACS on 5173.

**Consideration.** Where this note disagrees with a spec, the spec wins. Closed choices are in `specs/scenarios/03-ambiguous.md`.

#### `saml-oauth-02.md`

Local IdP on 8080 and local authorization server on 8082.

**Consideration.** Gate 4 does not start these processes.

#### `saml-oauth-03.md`

Registration API scopes and the planned startup script.

**Consideration.** `start-dev.ps1` is generated after Gate 2 and Gate 4, not during the spec pass.

### `specs/greenfield/`

These files generate the first backend.

#### `PRD.md`

SAML login, `/me`, scoped registrations, logout, problem bodies, and health paths. Local ACS, entity ID, and SLO URLs use the Vite origin.

**Consideration.** Password login and homemade token exchange stay out until a new signed playbook names them. The original PRD sentence that this repository does not create the tenant or the App Registrations describes the application. The operator later deployed the built service.

#### `SYSTEM_DESIGN.md`

Dual filter chains, Entra JWT, in-memory store, local IdP and AS, PKCS#8 keys.

**Consideration.** Do not add a table after Gate 2 without a new signature.

#### `TECH_STACK.md`

The greenfield allow-list. Java 21, Boot 4.2.1, Security 7.2.1, OpenSAML 5.2.3.

**Consideration.** This file still lists springdoc as out of greenfield v1. That was true for the first build. Playbook 01 later added springdoc 3.3.0 with a signature.

#### `TESTING_PLAN.md`

`mvn clean test` from `backend/`. Zero failures, no `@Disabled` or `@Ignore`, JaCoCo line coverage at least 0.80. Mandatory classes: `SamlAuthorityConverterTest`, `RegistrationServiceTest`, `SamlOauthLocalFlowTest`.

**Consideration.** Do not delete a row from this file to make a live Entra call easier.

#### `INSTRUCTIONS.md`

Read the manifest. Keep the PRD and `openapi.yaml` on the same paths and status codes. Do not invent a Gate 2 signature. Append `SDLC_AUDIT_LOG.json` when behavior changes. Update metrics only from a real JaCoCo CSV. Never store private keys, JWTs, SAML responses, or secret values.

**Consideration.** Do not rewrite `SDLC_AUDIT_LOG.json` with a tool that reorders history. Append.

#### `ORCHESTRATION_MANIFEST.md`

Order: specs agree, Gate 2, Stage 3A/3B/3C together, then `mvn clean test` is green, then observability. High-impact stops match `AGENTS.md`. Brownfield playbooks start only after Gate 4, one at a time.

**Consideration.** Stage 7 fields stay measured. Do not invent coverage.

### `specs/domain/`

#### `glossary.md`

Relying Party, IdP, authorization server, resource server, SAML assertion, ACS, access token, `scp`, dotted scopes, CSRF, SLO, Problem Detail, registration record, and the human-figure avatar.

**Consideration.** A SAML session is not an API credential. The glossary ACS line still names the local Vite origin.

### `specs/contracts/`

#### `openapi.yaml`

The wire contract. Same paths and fields as the PRD. Problem bodies follow RFC 9457. Swagger UI is a brownfield playbook, not this contract.

**Consideration.** Adding a path or a status code is a re-plan. Matching the current contract is allowed without a new signature.

### `specs/brownfield/`

One playbook per change, after Gate 4. `GATE2_APPROVAL.txt` contains `[APPROVED: yitin] specs/brownfield/*.md`.

#### `01-add-swagger.md`

Adds springdoc 3.3.0. After enablement: `/swagger-ui.html` and `/v3/api-docs`.

**Consideration.** Adding this dependency was high impact and needed a signature.

#### `02-legal-paths.md`

The process may serve only the signed table. Any other path returns **404**. The table includes the swagger-config path.

**Consideration.** A missing swagger-config path produces Swagger UI "Failed to load remote configuration".

#### `03-security-boundary.md`

Confirm CSRF spa on the SAML chain, in-memory access token, PKCS#8 keys out of git, and placeholder secrets.

**Consideration.** Do not disable CSRF on the SAML chain or put tokens in browser storage.

#### `04-refine.md`

Rename, extra tests, and log field order. No new API, no new dependency.

**Consideration.** HTTP paths, status codes, and `application.yml` placeholders stay as specified.

### `specs/scenarios/`

Evaluation indexes. They do not generate code.

#### `01-greenfield.md`

The from-scratch path. Outputs record the first Gate 4: 24 tests, 176 covered, 41 missed, ratio 0.811059907834101.

**Consideration.** That Outputs line is the greenfield run. The current CSV sum is 183 covered and 42 missed. Do not paste a later ratio over scenario 01 unless a new measured run is recorded there from a real command.

#### `02-brownfield.md`

Records the four signed playbooks. Exit check: 27 tests and ratio 0.8133333333333334.

**Consideration.** The current CSV is the same 183 / 42 measurement.

#### `03-ambiguous.md`

Written picks: Entra default with local profile; in-memory store; Vite proxy; CSRF on the SAML chain; in-memory access token; no homemade JWT; per-route scopes; unknown path **404**; frontend code after Gate 4; Control Center style and human-figure avatar; PKCS#8 keys.

**Consideration.** Local ACS stays on the Vite origin. A hosted deploy keeps the SPA and the API on one site.

### `specs/frontend/`

#### `specs/frontend/PRD.md`

SAML sign-in, MSAL or local PKCE, registration calls, and SLO. Show problem `detail`. Keep the access token in memory.

**Consideration.** The client must not add a route. A local error string is not a new JSON field.

#### `DESIGN.md`

Control Center style: champagne page, temper-mint header, hypermint button, Inter. Signed-in header shows the original human-figure avatar.

**Consideration.** Initials-only in place of the figure breaks this file.

#### `specs/frontend/TECH_STACK.md`

Node.js 24, React 19.3, TypeScript 7.1, Vite 8.4, Axios 1.23.0, MSAL 5.32.0. Vite proxies SAML and API paths to `http://localhost:8081`.

**Consideration.** Do not add a UI kit, a router, or a CORS filter as a substitute for the same-site deploy.

#### `specs/frontend/TESTING_PLAN.md`

`npm test` from `frontend/`. Fake adapter. No coverage percentage. Integration tests skip unless `AUTH_API_BASE` is set. Do not point that variable at Entra ID or at the App Service host.

**Consideration.** Do not invent a frontend coverage gate to mirror JaCoCo.

### `.cursor/rules/`

Markdown with YAML frontmatter. The extension is `.mdc`.

#### `00-lifecycle.mdc`

`alwaysApply`. Short form of `AGENTS.md`: Gate 2, stage order, three retries, no invented coverage, no secrets in lineage. The client does not change the OpenAPI contract.

**Consideration.** This file is in force on every chat. A brochure cannot quietly add a path.

#### `10-backend-java.mdc`

Applies to `backend/**`, `idp-server/**`, and `auth-server/**`. Restates Boot 4.2.1, package `com.yitinsun.registration`, dual filter chains, and the test gate. Greenfield excluded springdoc. Signed playbook 01 added it.

**Consideration.** A frontend edit does not load this contract.

#### `20-frontend-react.mdc`

Applies to frontend TypeScript. Only the OpenAPI operations. Vite proxy. In-memory token. CSRF header. Control Center style. Human-figure avatar.

**Consideration.** The rule is a pointer. Versions and layout live in the frontend specs.

### Skill

#### `.cursor/skills/azure-saml-oauth-sdlc/SKILL.md`

Opt-in checklist (`disable-model-invocation`). When attached, the agent re-reads `AGENTS.md`, the greenfield instructions, and the manifest, then obeys Gate 2. After Gate 4, the React client starts from `specs/frontend/`.

**Consideration.** The skill is not a second product spec. If it and `PRD.md` diverge, `PRD.md` wins and the skill should be corrected.

## 3. Important considerations

1. Separate files that generate code from files that only judge it.
2. Put the human gate in a file the agent can read, with the line `[APPROVED: …]`, before a contract change or an unlisted dependency. The current Gate 2 line is `[APPROVED: yitin]`. Do not invent another.
3. One public contract. The page does not invent a path, and a brochure does not add one.
4. Name dependencies. An unlisted library is a stop, except a signed brownfield playbook.
5. Record ambiguous phrases as a pick. Do not emit password login, homemade JWTs, or tokens in `localStorage` "for later."
6. Copy measurements. Do not estimate coverage. The current `jacoco.csv` sum is 183 covered and 42 missed, ratio 0.8133333333333334. Scenario 01 still quotes the earlier greenfield run.
7. Keep secrets in the property placeholder. Lineage names `AZURE_TENANT_ID`, `AZURE_API_CLIENT_ID`, `AZURE_SAML_METADATA_URI`, `AZURE_SAML_ENTITY_ID`, and `SAML_SP_KEY`. It does not copy the values.
8. Keep agent instructions shorter than the product spec, and point at it.
9. When `PRD.md` or `SYSTEM_DESIGN.md` changes mid-run, go back to the first stage in the manifest.
10. Production is same-site. Local ACS and entity ID stay on the Vite origin. Hosted ACS stays on the App Service origin. Hosted entity ID is the Entra identifier URI named by `AZURE_SAML_ENTITY_ID`.
11. Run Maven from `backend/`. There is no root aggregator `pom.xml`.
12. Profile `local` is the offline loop. The default profile needs the three `AZURE_*` names.
13. Tests must not call Microsoft Entra ID. Do not point `AUTH_API_BASE` at Entra ID or at the App Service host.
14. No `backend/pom.xml` or `backend/src/**` until Gate 2 is signed. No `frontend/src/**` until Gate 4 is green.
15. Hosted SAML metadata must include the signing certificate Entra ID uses for that enterprise application. Tenant-wide metadata can omit an app-specific certificate.

## 4. Naming conventions here, and how other projects name the same ideas

This repo uses role names in `ALL_CAPS` for the first build. Brownfield files are numbered kebab-case names because they are a sequence of signed changes.

| File | What it holds |
| --- | --- |
| `PRD.md` | What SAML login, `/me`, registrations, errors, and health do |
| `SYSTEM_DESIGN.md` | Dual chains, JWT, in-memory store, local IdP and AS |
| `TECH_STACK.md` | Versions and the dependency allow-list |
| `TESTING_PLAN.md` | Cases and the command |
| `INSTRUCTIONS.md` | How the agent logs and what it must not do |
| `ORCHESTRATION_MANIFEST.md` | Order and high-impact stops |
| `DESIGN.md` | Visual spec, including the human-figure avatar |
| `glossary.md` | Shared language |
| `openapi.yaml` | Paths, JSON fields, and status codes |
| `01-add-swagger.md` | Signed springdoc playbook |
| `02-legal-paths.md` | Signed path allow-list |
| `03-security-boundary.md` | Signed security confirmation |
| `04-refine.md` | Package and test refine |
| `01-greenfield.md` | The scenario, not a task list |
| `03-ambiguous.md` | Options, the v1 pick, and the halt |
| `00-lifecycle.mdc` | The agent rule that loads on every chat |
| `AGENTS.md` | Entry point at the repo root |
| `SKILL.md` | Entry point inside one skill folder |
| `SDD-Structure.txt` | The control tree. It wins until a human edits it |

Variations used by other documentation practices. These are naming habits, not a requirement to rename this repo.

### GitHub Spec Kit

`specs/<feature>/spec.md`, `plan.md`, `tasks.md`, sometimes `constitution.md`. This repo splits that trio into `PRD`, `SYSTEM_DESIGN`, `TECH_STACK`, and the manifest. It does not keep a `tasks.md`. A playbook is the closest thing to a task, and it still needs a signature before a contract change.

### AWS Kiro-style specs

`.kiro/specs/<feature>/requirements.md`, `design.md`, `tasks.md`. `requirements.md` corresponds to `PRD.md`. `design.md` folds together what this repo keeps apart as `SYSTEM_DESIGN.md` and `TECH_STACK.md`.

### BMAD and similar agile agent kits

`prd.md`, `architecture.md`, and one file per user story. Names are lowercase. This repo uses numbered brownfield playbooks instead of a story file.

### arc42

Numbered sections in one book, from goals through glossary. This repo numbers the greenfield scenario. Quality goals live in the PRD and the manifest.

### Architecture Decision Records

`docs/adr/0001-short-title.md`. Each file is one decision. This repo's `03-ambiguous.md` is the decision log. `GATE2_APPROVAL.txt` is a signature, not an ADR.

### Diátaxis

Tutorials, how-to, reference, explanation. `README.md` is the how-to for the processes. `Azure-SAML-OAuth-Guidelines.md` is the how-to for the page. `TECH_STACK.md` and `openapi.yaml` are reference. `SYSTEM_DESIGN.md` is explanation plus reference. There is no tutorial folder.

### C4

Context, container, component, code. The container picture is `SYSTEM_DESIGN.md` plus the local ports: Vite 5173, SP 8081, IdP 8080, AS 8082, and Entra ID. A hosted revision adds one App Service container with nginx and the Spring jar.

### Contract-first HTTP

The path list is the spec and a long design note is optional. This repo is dual: `PRD.md` and `openapi.yaml` must match. Dual filter chains and SAML validation do not fit a JSON schema cleanly, which is why `SYSTEM_DESIGN.md` exists.

### Agent entrypoints

`AGENTS.md` at the root and `SKILL.md` in `.cursor/skills/azure-saml-oauth-sdlc/`. Cursor rules use `.mdc` and YAML frontmatter (`description`, `globs`, `alwaysApply`). `.md` is for humans and generators. `.mdc` is for the editor to load on a glob.

### What to keep stable in this repo

Do not rename `PRD.md` or `openapi.yaml` without a re-plan. The gates cite these paths. A new product playbook should be the next number and a kebab-case verb phrase, and it needs a human signature before a contract change. A new decision that is not a task belongs in `specs/scenarios/`, not in a new `tasks.md`.

## 5. Common issues and what to do

| Issue | What to do |
| --- | --- |
| The agent starts changing Java before anyone has approved the design. | Refuse until `GATE2_APPROVAL.txt` has a line `[APPROVED: …]`. The current line is `[APPROVED: yitin]`. Matching the current contract is allowed. Do not invent a new signature. |
| A new library is small and not on the allow-list. | Stop. Do not add the dependency first. springdoc was added only after playbook 01 was signed. |
| Someone asks for password login, homemade JWTs, or tokens in `localStorage`. | Record the refusal. Those stay out of v1. |
| Scenario Outputs quote a coverage ratio that JaCoCo did not produce. | Copy the line counts from `backend/target/site/jacoco/jacoco.csv` after `mvn clean test`. The current CSV sum is 183 covered and 42 missed. If the csv is missing, run the tests. Do not invent the ratio. |
| The audit log contains a JWT, SAMLResponse, private key, or secret value. | Redact the value. Name the property only. Append a note that does not repeat the value. |
| Rewriting `SDLC_AUDIT_LOG.json` reorders keys. | Append with a precise edit before the closing bracket. |
| `mvn clean test` fails. | Fix the code. Do not add `@Disabled` or `@Ignore`. Stop after three failed repairs. Do not lower the 0.80 bar. |
| `mvn spring-boot:run` cannot find the project. | Run it from `backend/`. There is no root aggregator pom. |
| The default profile starts and then fails on missing settings. | Set `AZURE_TENANT_ID`, `AZURE_API_CLIENT_ID`, and `AZURE_SAML_METADATA_URI`. Do not print secret values. |
| Vite shows `ECONNREFUSED`. | The SP is not listening on 8081. Start it, then reload the page. |
| Swagger UI says it failed to load remote configuration. | Allow `GET /v3/api-docs/swagger-config`. A 404 on that path produces that message. |
| `/api/registrations` returns 401 after SAML login. | Acquire an access token. The session cookie is not enough. |
| Hosted SAML ACS returns 401 and the logs say signature verification failed. | Point `AZURE_SAML_METADATA_URI` at the app-specific federation metadata that contains the signing certificate, then restart the container. |
| The hosted page is blank. | The SPA assets must load from the same App Service origin. Hard-refresh after a new image. |
| Port 8081 already in use. | A previous SP is still listening. Stop that process before starting another. |
| The page cannot call the API in local Vite. | Keep the Vite proxy for `/api`, `/saml2`, `/login/saml2`, and `/logout`. Do not add a CORS filter as a substitute. |
| Two specs disagree on a path or a JSON field. | Re-plan if `PRD.md` or `SYSTEM_DESIGN.md` changed. Otherwise treat `openapi.yaml` and the PRD as the contract and fix the drift before more code. |
| Greenfield `TECH_STACK.md` says springdoc is out of v1, and the running app serves Swagger UI. | Greenfield v1 excluded it. Signed playbook 01 added it. Follow the signed playbook for the current tree. |

## 6. Short reading order

| If you want | Read |
| --- | --- |
| A first look | `AGENTS.md`, then `README.md`, then this file |
| How to use the page | `.assets/Azure-SAML-OAuth-Guidelines.md` |
| How the page is laid out | `specs/frontend/PRD.md` and `specs/frontend/DESIGN.md` |
| Why the API is shaped this way | `specs/greenfield/PRD.md` and `specs/contracts/openapi.yaml` |
| Why auth is shaped this way | `specs/greenfield/SYSTEM_DESIGN.md` |
| What may be installed | `specs/greenfield/TECH_STACK.md`, `specs/brownfield/01-add-swagger.md`, and `specs/frontend/TECH_STACK.md` |
| What "done" means | The two `TESTING_PLAN.md` files and `ORCHESTRATION_MANIFEST.md` |
| What was refused | `specs/scenarios/03-ambiguous.md` |
| What the signed later changes were | `specs/brownfield/` and `specs/scenarios/02-brownfield.md` |
| What the agent must log | `specs/greenfield/INSTRUCTIONS.md` |
