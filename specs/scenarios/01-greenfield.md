# Scenario 01 — Greenfield

Evaluation index for the first build of the Azure SAML OAuth service. This file does not generate code.

## Intent

A gated backend exists for SAML login, `GET /api/auth/me`, scoped `/api/registrations/**`, and SAML Single Logout, with dual filter chains as specified. The React client is a separate pass.

## Preconditions

* `specs/greenfield/` and `specs/contracts/openapi.yaml` match.
* `GATE2_APPROVAL.txt` contains `[APPROVED: …]` before any `backend/src/**` edit.

## Outputs

Fill this section only from files and command output that exist. Leave a line blank until then.

* Gate 4 command: `mvn clean test` from `backend/` — BUILD SUCCESS, 24 tests, 0 failures (greenfield run before brownfield)
* JaCoCo line ratio (`jacoco.csv`): 0.811059907834101 on the greenfield run (176 covered, 41 missed)
* Mandatory test classes present: `SamlAuthorityConverterTest`, `RegistrationServiceTest`, `SamlOauthLocalFlowTest`
* `application.yml` contains secret values: no; placeholders only for `AZURE_TENANT_ID`, `AZURE_API_CLIENT_ID`, and `AZURE_SAML_METADATA_URI`

Do not write a private key, JWT, SAMLResponse, or secret value here.
