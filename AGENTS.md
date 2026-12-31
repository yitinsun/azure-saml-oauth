# Agent governance (azure-saml-oauth)

This repo is a gated SDLC. Specs in `specs/greenfield/` are binding. Do not invent APIs, dependencies, or coverage numbers.

File map: `.assets/SDD-Structure.txt`. Design notes `.notes/saml-oauth-01.md`, `.notes/saml-oauth-02.md`, and `.notes/saml-oauth-03.md` are inputs. Where a note disagrees with a spec, the spec wins. Closed choices are in `specs/scenarios/03-ambiguous.md`.

Cursor skill loader: `.cursor/skills/azure-saml-oauth-sdlc/SKILL.md` (opt-in). Scenario files under `specs/scenarios/` are evaluation indexes. They do not generate code.

## Before any work

1. Read `.assets/SDD-Structure.txt`, `specs/greenfield/INSTRUCTIONS.md`, and `specs/greenfield/ORCHESTRATION_MANIFEST.md`.
2. Use the other specs only for their role:
   - Product: `specs/greenfield/PRD.md`
   - Design: `specs/greenfield/SYSTEM_DESIGN.md`
   - Stack: `specs/greenfield/TECH_STACK.md`
   - Tests: `specs/greenfield/TESTING_PLAN.md`
   - Language: `specs/domain/glossary.md`
   - HTTP contract: `specs/contracts/openapi.yaml` (same paths and status codes as `PRD.md`)
   - React client: `specs/frontend/PRD.md`, `DESIGN.md`, `TECH_STACK.md`, `TESTING_PLAN.md`
3. Brownfield playbooks in `specs/brownfield/` apply only after Gate 4 is green. One playbook per change.

## Gate 2 lock (Stage 3)

Do not create or edit `backend/pom.xml`, `backend/src/**`, `idp-server/**`, `auth-server/**`, or other functional Java until the workspace root contains `GATE2_APPROVAL.txt` with a line `[APPROVED: HUMAN_ENGINEER_ID]`.

Allowed before approval: `specs/**`, `AGENTS.md`, `.cursor/rules/**`, `.cursor/skills/**`, `.assets/**`, `SDLC_AUDIT_LOG.json`, `SDLC_METRICS.json`, `README.md`, `.env.example`, `.gitignore`, `GATE2_APPROVAL.txt`.

If the approval file is missing or lacks that line, refuse to implement and tell the operator to write it (and optionally `git tag gate2-approved`). Do not invent the signature.

After Gate 2 is approved, repairing the implementation so it matches the current contract does not need a new human signature.

## After approval

- Stage 3, all three before tests:
  - **3A** `backend/src/main/resources/application.yml` and `application-local.yml` (environment placeholders only) plus PKCS#8 credential generation notes
  - **3B** `com.yitinsun.registration.application.RegistrationService` and the SAML authority converter
  - **3C** Spring Boot module (`backend/pom.xml`, controllers, dual `SecurityConfig`, health). Local profile also needs `idp-server/` and `auth-server/`
- Stage 4–5: `TESTING_PLAN.md`. From `backend/`, `mvn clean test`, JaCoCo line coverage ≥ 80%, no `@Disabled` / `@Ignore`. Max **3** repair retries, then Safe-Stop. Tests must not call Microsoft Entra ID.
- Stage 6–7: actuator probes and the named counters, then measured entries in `SDLC_METRICS.json` and the Outputs section of `specs/scenarios/01-greenfield.md`.
- Log every mutation in `SDLC_AUDIT_LOG.json` (`INSTRUCTIONS.md`). Never write a private key, JWT, SAMLResponse, client secret, or `AZURE_*` secret value into that log, `SDLC_METRICS.json`, or scenario Outputs. Name the property only.

## High impact — stop and ask

A new HTTP path, `backend/pom.xml` dependencies not listed in `TECH_STACK.md`, or lowering the 80% / mandatory test bar.

## Out of the backend v1

Password login, refresh-token families, PostgreSQL user tables, homemade JWTs minted from a SAML session, tokens in `localStorage`, CSRF disabled on the SAML chain, and any HTTP path not named in `PRD.md`. Greenfield v1 excluded springdoc. A signed brownfield playbook 01 may add it later.

## Frontend

Specs in `specs/frontend/` and `.cursor/rules/20-frontend-react.mdc` are binding when building the React client. Node.js is not a backend dependency. Do not generate `frontend/src/**` or `frontend/package.json` during the Java stages. Backend Gate 4 is `mvn clean test` from `backend/`. A green Gate 4 means the backend is implemented; then start the React client. Style follows `specs/frontend/DESIGN.md` and [Control Center](https://www.controlcenter.com/). The signed-in header shows the original human-figure avatar named in `DESIGN.md`. The client calls only the operations in `specs/contracts/openapi.yaml`, plus the SAML browser redirects named in `PRD.md`.
