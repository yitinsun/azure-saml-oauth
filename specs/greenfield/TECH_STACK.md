# Tech stack: backend v1

Module root: `backend/`. Local companions: `idp-server/` and `auth-server/`. React is specified only under `specs/frontend/` and is not a backend dependency.

## Language and framework

| Item | Choice |
| --- | --- |
| Java | 21 |
| Spring Boot | 4.2.1 parent |
| Spring Security | 7.2.1, from the Boot parent |
| OpenSAML | 5.2.3, from the Shibboleth Maven repository |
| Maven | 3.6.3 or later |
| Packaging | Jar started from `backend/` |
| Package | `com.yitinsun.registration` |

## Dependencies allowed in `backend/pom.xml`

* `spring-boot-starter-webmvc`
* `spring-boot-starter-security-saml2`
* `spring-boot-starter-security-oauth2-resource-server`
* `spring-boot-starter-actuator`
* `spring-boot-starter-validation`
* `spring-boot-starter-test` (test scope)
* JaCoCo Maven plugin 0.8.16, line coverage minimum **0.80**

Maven coordinates: `groupId` `com.yitinsun`, `artifactId` `azure-saml-oauth`, `version` `0.1.0`. Compiler release 21.

Shibboleth repository `https://build.shibboleth.net/maven/releases/` is required for OpenSAML 5.

Pin Boot 4.2.1 at Gate 2. Do not float a library later without a signature.

## Dependencies allowed in `idp-server/pom.xml`

* `spring-boot-starter-webmvc`
* `org.opensaml:opensaml-saml-impl` 5.2.3
* `org.opensaml:opensaml-xmlsec-impl` 5.2.3
* `spring-boot-starter-test` (test scope)

`groupId` `com.yitinsun`, `artifactId` `azure-saml-oauth-idp`, `version` `0.1.0`.

## Dependencies allowed in `auth-server/pom.xml`

* `spring-boot-starter-security-oauth2-authorization-server`
* `spring-boot-starter-test` (test scope)

`groupId` `com.yitinsun`, `artifactId` `azure-saml-oauth-as`, `version` `0.1.0`.

## Explicitly not in v1

springdoc, Lombok, JJWT, Redis, Kafka, PostgreSQL, Flyway, a checked-in private key, homemade JWTs minted from a SAML session, JWT tokens in `localStorage`, and CSRF disabled on the SAML chain.

## Runtime flags

* `spring.threads.virtual.enabled=true`
* `spring.main.keep-alive=true`
* `server.shutdown=graceful`
* `spring.lifecycle.timeout-per-shutdown-phase=30s`
* Structured JSON logs on the console (`logging.structured.format.console=ecs`)

## Tests

JUnit 5 via `spring-boot-starter-test`. Gate 4 command: `mvn clean test` from `backend/`. Tests must not call Microsoft Entra ID, the local IdP, the local authorization server, Docker, or Testcontainers.

`backend/src/test/resources/application.yml` sets a test issuer, a test audience, a classpath SAML metadata file, and a test JWT decoder. Those values are not `AZURE_TENANT_ID`, `AZURE_API_CLIENT_ID`, or `AZURE_SAML_METADATA_URI`.

## Local process

The default profile reads `AZURE_TENANT_ID`, `AZURE_API_CLIENT_ID`, and `AZURE_SAML_METADATA_URI` from the environment.

Profile `local` points SAML metadata at `http://localhost:8080/saml2/idp/metadata` and JWT issuer at `http://localhost:8082`. Start the IdP before the SP.

PKCS#8 keys `sp.key` and `idp.key` stay out of git.
