# SDD summary — azure-saml-oauth

Written 2026-12-31 from the specs. The file map is `.assets/SDD-Structure.txt`. `GATE2_APPROVAL.txt` contains `[APPROVED: yitin]`. Backend Gate 4, the React client, and the signed brownfield playbooks are in this tree.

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

- Gate 2 is a file. `GATE2_APPROVAL.txt` contains `[APPROVED: yitin]`. Do not invent that signature.
- Product, design, stack, tests, the OpenAPI contract, and the closed choices are separate files. Paths and status codes exist in both `specs/greenfield/PRD.md` and `specs/contracts/openapi.yaml`, and they match.
- The planned build stays the ordered pipeline: Gate 2, Stage 3 config plus `RegistrationService` plus the Spring module, then `mvn clean test` from `backend/`, then the React client. Tests do not call Microsoft Entra ID.
- Scenario Outputs stay blank until a real command has run. Do not invent coverage.
- The React page will speak only the OpenAPI operations plus the named SAML redirects. It will keep the access token in memory, send `X-XSRF-TOKEN` on logout, and show an original human-figure avatar after SAML sign-in.

### Tendency

SDD in this form tends toward small, named artifacts and hard stops.

- One behavior, one file role. A design note that mentions password login, homemade JWTs, or tokens in `localStorage` stays context until `03-ambiguous.md` picks the other option.
- High-impact moves (a `pom` dependency outside the signed stack, lowering the 80% bar) wait for a human signature.
- Ambiguity is a written pick: Entra default with a local profile, in-memory store, Vite proxy, CSRF on the SAML chain, in-memory access token, Gate 4 before frontend, Control Center style, and the human-figure avatar.
- The agent is governed by files it must re-read (`AGENTS.md`, rules), not by chat memory.

### Technology the specs actually bound

**Backend.** Java 21, Spring Boot parent 4.2.1, Spring Security 7.2.1, OpenSAML 5.2.3, Maven from `backend/`, artifact `azure-saml-oauth`, groupId `com.yitinsun`, package `com.yitinsun.registration`. JaCoCo 0.8.16, line coverage at least 0.80. Greenfield allow-list: Web MVC, SAML2, OAuth2 resource server, Actuator, Validation, `starter-test`. Local companions: `idp-server` and `auth-server`. No JJWT, Redis, Kafka, Lombok, PostgreSQL, or CSRF disabled on the SAML chain. Greenfield excluded springdoc.

**Contract.** `specs/contracts/openapi.yaml` matches the PRD. Public protocols, SAML `/me`, scoped registrations, and the three health paths. Any other path is **404**.

**Frontend.** Node is not a backend dependency. Node.js 24, React 19.3, TypeScript 7.1, Vite 8.4, Axios 1.23.0, MSAL 5.32.0, Inter. The client calls relative URLs. Vite proxies `/api`, `/saml2`, `/login/saml2`, and `/logout` to `http://localhost:8081`. No router, no UI kit, and no coverage percentage.

**Evidence files (not markdown).** `GATE2_APPROVAL.txt`, `SDLC_AUDIT_LOG.json`, `SDLC_METRICS.json`. JaCoCo CSV appears only after Gate 4.

## 2. Every markdown file — key points

### Root

#### `README.md`

How to run the lab after the gates. Tests: `mvn clean test` and `npm test`. Do not put secret values in the README.

**Consideration.** Stage 3 stays locked until Gate 2 is signed. Frontend code waits for Gate 4.

#### `AGENTS.md`

The halt document the agent reads first. Lists which spec has which role. Gate 2 lock. Stage order. Tests from `backend/` with no live Entra ID, three retries, then stop. Secrets are named and not copied. Out of backend v1: password login, homemade JWTs, PostgreSQL, tokens in `localStorage`, CSRF disabled on the SAML chain, and any HTTP path not named in `PRD.md`. Greenfield excluded springdoc. The React client starts after Gate 4 and does not change the OpenAPI contract.

**Consideration.** A new path is still a stop. This summary does not authorize one.

### `.assets/`

#### `SDD-Structure.txt`

The file map. Specs win when a design note disagrees. Package is `com.yitinsun.registration`.

**Consideration.** The brochure and the summary belong on this map. A brochure does not generate code.

#### `backend-frontend.txt`

The class and file map for `backend/`, `idp-server/`, `auth-server/`, and `frontend/`. Package `com.yitinsun.registration`. Maven groupId `com.yitinsun`.

**Consideration.** Keep this map aligned with the trees. It is a map, not a second contract.

#### `Azure-SAML-OAuth-Guidelines.md`

Brochure for the person on the page: why the lab exists, the ten design principles, the session diagram, and the page manual. It does not add paths.

**Consideration.** If a path, a cookie name, or a form label changes, edit the contract or the frontend PRD first, then this brochure.

#### `SDD-Summary-Report.md`

This file. It judges the tree. It does not generate code.

**Consideration.** Update it when a signed playbook changes the stack. Do not paste a coverage ratio here until `mvn clean test` has produced it.

### `.notes/`

#### `saml-oauth-01.md`

Entra SAML 2.0 plus OAuth 2.0 design input. Dual chains, MSAL, in-memory token, ACS on 5173.

**Consideration.** Where this note disagrees with a spec, the spec wins.

#### `saml-oauth-02.md`

Local IdP on 8080 and local authorization server on 8082.

**Consideration.** Gate 4 does not start these processes.

#### `saml-oauth-03.md`

Registration API scopes and the planned startup script.

**Consideration.** `start-dev.ps1` is generated after Gate 2 and Gate 4, not during the spec pass.

### `specs/greenfield/`

These files generate the first backend.

#### `PRD.md`

SAML login, `/me`, scoped registrations, logout, problem bodies, and health paths.

**Consideration.** Password login and homemade token exchange stay out until a new signed playbook names them.

#### `SYSTEM_DESIGN.md`

Dual filter chains, Entra JWT, in-memory store, local IdP and AS, PKCS#8 keys.

**Consideration.** Do not add a table after Gate 2 without a new signature.

#### `TECH_STACK.md`

The greenfield allow-list. Java 21, Boot 4.2.1, Security 7.2.1, OpenSAML 5.2.3.

**Consideration.** springdoc stays out of greenfield v1.

#### `TESTING_PLAN.md`

`mvn clean test` from `backend/`. Zero failures, no `@Disabled` or `@Ignore`, JaCoCo line coverage at least 0.80. Mandatory classes: `SamlAuthorityConverterTest`, `RegistrationServiceTest`, `SamlOauthLocalFlowTest`.

**Consideration.** Do not delete a row from this file to make a live Entra call easier.

#### `INSTRUCTIONS.md`

Read the manifest. Keep the PRD and `openapi.yaml` on the same paths and status codes. Do not invent a Gate 2 signature. Append `SDLC_AUDIT_LOG.json` when behavior changes. Update metrics only from a real JaCoCo CSV.

**Consideration.** Do not rewrite `SDLC_AUDIT_LOG.json` with a tool that reorders history. Append.

#### `ORCHESTRATION_MANIFEST.md`

Order: specs agree, Gate 2, Stage 3A/3B/3C together, then `mvn clean test` is green, then observability. High-impact stops match `AGENTS.md`. Brownfield playbooks start only after Gate 4, one at a time.

**Consideration.** Stage 7 fields stay measured. Do not invent coverage.

### `specs/domain/`

#### `glossary.md`

Relying Party, IdP, authorization server, resource server, SAML assertion, ACS, access token, `scp`, dotted scopes, CSRF, SLO, Problem Detail, registration record, and the human-figure avatar.

**Consideration.** A SAML session is not an API credential.

### `specs/contracts/`

#### `openapi.yaml`

The wire contract. Same paths and fields as the PRD. Problem bodies follow RFC 9457. Swagger UI is a brownfield playbook, not this contract.

**Consideration.** Adding a path or a status code is a re-plan.

### `specs/brownfield/`

One playbook per change, after Gate 4.

#### `01-add-swagger.md`

Adds springdoc 3.3.0. After enablement: `/swagger-ui.html` and `/v3/api-docs` on port 8081.

**Consideration.** Adding this dependency is high impact and needs a signature.

#### `02-legal-paths.md`

The process may serve only the signed table. Any other path returns **404**.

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

The from-scratch path. Outputs stay blank until Gate 4 has run.

**Consideration.** Do not paste a coverage ratio that JaCoCo did not produce.

#### `02-brownfield.md`

Records signed playbooks after they run.

**Consideration.** Leave the list empty until a playbook is signed and applied.

#### `03-ambiguous.md`

Written picks: Entra default with local profile; in-memory store; Vite proxy; CSRF on the SAML chain; in-memory access token; no homemade JWT; per-route scopes; unknown path **404**; frontend code after Gate 4; Control Center style and human-figure avatar; PKCS#8 keys.

**Consideration.** ACS stays on the Vite origin.

### `specs/frontend/`

#### `specs/frontend/PRD.md`

SAML sign-in, MSAL or local PKCE, registration calls, and SLO. Show problem `detail`. Keep the access token in memory.

**Consideration.** The client must not add a route.

#### `DESIGN.md`

Control Center style: champagne page, temper-mint header, hypermint button, Inter. Signed-in header shows the original human-figure avatar.

**Consideration.** Initials-only in place of the figure breaks this file.

#### `specs/frontend/TECH_STACK.md`

Node.js 24, React 19.3, TypeScript 7.1, Vite 8.4, Axios 1.23.0, MSAL 5.32.0. Vite proxies SAML and API paths to `http://localhost:8081`.

**Consideration.** Do not add a UI kit or a router.

#### `specs/frontend/TESTING_PLAN.md`

`npm test` from `frontend/`. Fake adapter. No coverage percentage. Integration tests skip unless `AUTH_API_BASE` is set.

**Consideration.** Do not invent a frontend coverage gate to mirror JaCoCo.

### `.cursor/rules/`

#### `00-lifecycle.mdc`

`alwaysApply`. Short form of `AGENTS.md`.

**Consideration.** This file is in force on every chat.

#### `10-backend-java.mdc`

Applies to `backend/**`, `idp-server/**`, and `auth-server/**`.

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
2. Put the human gate in a file the agent can read, with the line `[APPROVED: …]`, before Stage 3. Do not invent that signature.
3. One public contract. The page does not invent a path, and a brochure does not add one.
4. Name dependencies. An unlisted library is a stop, except a signed brownfield playbook.
5. Record ambiguous phrases as a pick.
6. Copy measurements. Do not estimate coverage.
7. Keep secrets in the property placeholder. Lineage names `AZURE_TENANT_ID`, `AZURE_API_CLIENT_ID`, and `AZURE_SAML_METADATA_URI`.
8. Keep agent instructions shorter than the product spec, and point at it.
9. When `PRD.md` or `SYSTEM_DESIGN.md` changes mid-run, go back to the first stage in the manifest.
10. ACS and entity ID stay on the Vite origin.
11. Run Maven from `backend/`. There is no root aggregator `pom.xml`.
12. Profile `local` is the offline loop. The default profile needs the three `AZURE_*` names.
13. Tests must not call Microsoft Entra ID.
14. No `backend/pom.xml` or `backend/src/**` until Gate 2 is signed. No `frontend/src/**` until Gate 4 is green.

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

`specs/<feature>/spec.md`, `plan.md`, `tasks.md`, sometimes `constitution.md`. This repo splits that trio into `PRD`, `SYSTEM_DESIGN`, `TECH_STACK`, and the manifest. It does not keep a `tasks.md`.

### AWS Kiro-style specs

`.kiro/specs/<feature>/requirements.md`, `design.md`, `tasks.md`. `requirements.md` corresponds to `PRD.md`. `design.md` folds together what this repo keeps apart as `SYSTEM_DESIGN.md` and `TECH_STACK.md`.

### BMAD and similar agile agent kits

`prd.md`, `architecture.md`, and one file per user story. Names are lowercase. This repo uses numbered brownfield playbooks instead of a story file.

### arc42

Numbered sections in one book, from goals through glossary. This repo numbers the greenfield scenario. Quality goals live in the PRD and the manifest.

### Architecture Decision Records

`docs/adr/0001-short-title.md`. Each file is one decision. This repo's `03-ambiguous.md` is the decision log. `GATE2_APPROVAL.txt` is a signature, not an ADR.

### Diátaxis

Tutorials, how-to, reference, explanation. `README.md` is the how-to for the processes. `Azure-SAML-OAuth-Guidelines.md` is the how-to for the page. `TECH_STACK.md` and `openapi.yaml` are reference. `SYSTEM_DESIGN.md` is explanation plus reference.

### C4

Context, container, component, code. The container picture is `SYSTEM_DESIGN.md` plus the local ports: Vite 5173, SP 8081, IdP 8080, AS 8082, and Entra ID.

### Contract-first HTTP

The path list is the spec and a long design note is optional. This repo is dual: `PRD.md` and `openapi.yaml` must match. Dual filter chains and SAML validation do not fit a JSON schema cleanly, which is why `SYSTEM_DESIGN.md` exists.

### Agent entrypoints

`AGENTS.md` at the root and `SKILL.md` in `.cursor/skills/azure-saml-oauth-sdlc/`. Cursor rules use `.mdc` and YAML frontmatter. `.md` is for humans and generators. `.mdc` is for the editor to load on a glob.

### What to keep stable in this repo

Do not rename `PRD.md` or `openapi.yaml` without a re-plan. The gates cite these paths. A new product playbook should be the next number and a kebab-case verb phrase, and it needs a human signature before a contract change.

## 5. Common issues and what to do

| Issue | What to do |
| --- | --- |
| The agent starts changing Java before anyone has approved the design. | Refuse until `GATE2_APPROVAL.txt` has a line `[APPROVED: …]`. Do not invent a signature. |
| A new library is small and not on the allow-list. | Stop. Do not add the dependency first. |
| Someone asks for password login, homemade JWTs, or tokens in `localStorage`. | Record the refusal. Those stay out of v1. |
| Scenario Outputs quote a coverage ratio that JaCoCo did not produce. | Copy the line counts from `backend/target/site/jacoco/jacoco.csv` after `mvn clean test`. If the csv is missing, leave Outputs blank. |
| The audit log contains a JWT, SAMLResponse, private key, or secret value. | Redact the value. Name the property only. |
| Rewriting `SDLC_AUDIT_LOG.json` reorders keys. | Append with a precise edit before the closing bracket. |
| `mvn clean test` fails. | Fix the code. Do not add `@Disabled` or `@Ignore`. Stop after three failed repairs. Do not lower the 0.80 bar. |
| `mvn spring-boot:run` cannot find the project. | Run it from `backend/`. There is no root aggregator pom. |
| The default profile starts and then fails on missing settings. | Set `AZURE_TENANT_ID`, `AZURE_API_CLIENT_ID`, and `AZURE_SAML_METADATA_URI`. Do not print secret values. |
| Vite shows `ECONNREFUSED`. | The SP is not listening on 8081. Start it, then reload the page. |
| `/api/registrations` returns 401 after SAML login. | Acquire an access token. The session cookie is not enough. |
| Two specs disagree on a path or a JSON field. | Re-plan if `PRD.md` or `SYSTEM_DESIGN.md` changed. Otherwise treat `openapi.yaml` and the PRD as the contract and fix the drift before more code. |

## 6. Short reading order

| If you want | Read |
| --- | --- |
| A first look | `AGENTS.md`, then `README.md`, then this file |
| How to use the page | `.assets/Azure-SAML-OAuth-Guidelines.md` |
| How the page is laid out | `specs/frontend/PRD.md` and `specs/frontend/DESIGN.md` |
| Why the API is shaped this way | `specs/greenfield/PRD.md` and `specs/contracts/openapi.yaml` |
| Why auth is shaped this way | `specs/greenfield/SYSTEM_DESIGN.md` |
| What may be installed | `specs/greenfield/TECH_STACK.md` and `specs/frontend/TECH_STACK.md` |
| What "done" means | The two `TESTING_PLAN.md` files and `ORCHESTRATION_MANIFEST.md` |
| What was refused | `specs/scenarios/03-ambiguous.md` |
| What the agent must log | `specs/greenfield/INSTRUCTIONS.md` |
