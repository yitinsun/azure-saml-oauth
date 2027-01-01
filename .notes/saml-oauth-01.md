# Azure SAML 2.0 and OAuth 2.0

Control Center Registration signs people in with **SAML 2.0** against **Microsoft Entra ID** and authorizes REST calls with **OAuth 2.0** access tokens issued by the same tenant. The stack is **Java 21**, **Spring Boot 4.2.1**, **Spring Security 7.2.1**, **OpenSAML 5.2.3**, **Node.js 24**, **React 19.3**, **TypeScript 7.1**, **Vite 8.4**, and **Axios 1.23.0**.

Microsoft Entra ID is the cloud identity provider and authorization server. Local processes are the Spring Boot API on port `8081` and the Vite UI on port `5173`.

## Stack

| Part | Choice |
| --- | --- |
| Identity | Microsoft Entra ID tenant. One Enterprise Application for SAML 2.0 SSO. One App Registration for the protected API. One SPA App Registration for Authorization Code + PKCE |
| Backend | Java 21, Spring Boot 4.2.1, Spring Security 7.2.1, OpenSAML 5.2.3, Maven |
| Frontend | Node.js 24, React 19.3, TypeScript 7.1, Vite 8.4, Axios 1.23.0, `@azure/msal-browser` 5.32.0 |
| SAML role | Spring Boot is the SAML 2.0 Relying Party (service provider) |
| OAuth role | Spring Boot is the OAuth 2.0 Resource Server. The React SPA is the public OAuth client |

Local development serves the API through the Vite proxy so the browser sees one origin (`http://localhost:5173`). SAML Assertion Consumer Service (ACS), entity ID, and logout URLs registered in Entra ID use that origin.

The access token stays in JavaScript memory. MSAL is configured with an in-memory cache. The SAML login uses a server session cookie.

## 1. Why Both SAML 2.0 and OAuth 2.0 Are Necessary

Authentication (who you are) and delegated authorization (what this client may call on your behalf) are separate jobs.

| Concern | SAML 2.0 (Browser SSO) | OAuth 2.0 (API Authorization) | Why both |
| --- | --- | --- | --- |
| **Primary job** | Enterprise federation and Single Sign-On with Entra ID | Scoped, delegated access to REST APIs | Users sign in once at Entra ID with SAML 2.0. The SPA then calls `/api/registrations/**` with a short-lived, scoped access token |
| **Format and transport** | Signed XML assertion, HTTP-POST to the ACS | JWT Bearer token on the HTTP `Authorization` header | XML assertions are browser-bound. SPA-to-API calls use compact JWTs |
| **Trust and audit** | XML signatures, audience, recipient, timestamps, `InResponseTo`, Single Logout | Issuer, audience, expiry, JWKS signature, scopes such as `registration.read` | SAML gives IT central login and logout. OAuth 2.0 enforces least privilege on each API |
| **Spring Security result** | `Saml2AssertionAuthentication` with `FACTOR_SAML_RESPONSE` | JWT authentication with `SCOPE_registration.read` / `SCOPE_registration.admin` | The SAML session proves the browser login. The Bearer token authorizes the API |

A SAML session cookie alone does not authorize `/api/registrations/**`. Those routes require an Entra ID access token whose audience is this API.

## 2. System Architecture and Port Topology

```text
[ React 19.3  :5173 ]
   |  SAML login: browser redirect to /saml2/authenticate/azure
   |  OAuth 2.0: MSAL Authorization Code + PKCE against Entra ID
   |  Access token in memory; Axios sends Authorization: Bearer
   |  Vite proxy: /api, /saml2, /login/saml2, /logout  ->  :8081
   v
[ Spring Boot 4.2.1  :8081 ]
   |  Chain 1: /api/registrations/**  OAuth2 Resource Server (Entra JWT)
   |  Chain 2: SAML 2.0 login, metadata, SLO, session APIs
   v
[ Microsoft Entra ID ]
   |  SAML SSO / SLO: https://login.microsoftonline.com/<tenant-id>/saml2
   |  Federation metadata, OAuth authorize/token, JWKS
```

* **Microsoft Entra ID** publishes SAML metadata at `https://login.microsoftonline.com/<tenant-id>/federationmetadata/2007-06/federationmetadata.xml?appid=<saml-app-id>` and OAuth metadata at `https://login.microsoftonline.com/<tenant-id>/v2.0/.well-known/openid-configuration`.
* **Port `8081`** is the Relying Party and the Resource Server. It validates SAML responses with `OpenSaml5AuthenticationProvider` and validates Entra JWTs with the tenant JWKS.
* **Port `5173`** is the React UI. It starts SAML login on the proxied backend and obtains API tokens with MSAL.

### Login and token flow

1. The user opens `http://localhost:5173` and chooses **Sign in with Entra ID (SAML 2.0)**.
2. The browser navigates to `/saml2/authenticate/azure` on the Vite origin. The proxy forwards that request to port `8081`.
3. The Relying Party builds a signed `AuthnRequest` and redirects the browser to Entra ID.
4. The user authenticates at Entra ID. Entra ID POSTs a signed `SAMLResponse` to `http://localhost:5173/login/saml2/sso/azure`.
5. `OpenSaml5AuthenticationProvider` validates the signature, issuer, destination, audience, recipient, timestamps, and `InResponseTo`. The converter maps the Entra app-role claim `app-admin` to `ROLE_ADMIN` and keeps `ROLE_USER` plus `FACTOR_SAML_RESPONSE`.
6. The SPA calls `GET /api/auth/me` with the session cookie and shows the SAML principal.
7. The SPA runs MSAL Authorization Code + PKCE and requests scope `api://<api-client-id>/registration.read`. Entra ID returns an access token whose `aud` is the API and whose `scp` claim carries the granted scopes.
8. Axios calls `GET /api/registrations` with `Authorization: Bearer <access token>`. The Resource Server checks issuer, audience, signature, expiry, and scope.

## 3. Directory Structure

```text
azure-saml-oauth/
├── backend/                          # Port 8081 (SAML RP + OAuth2 Resource Server)
│   ├── pom.xml
│   └── src/main/
│       ├── java/com/yitinsun/registration/
│       │   ├── RegistrationApplication.java
│       │   ├── config/
│       │   │   └── SecurityConfig.java
│       │   └── controller/
│       │       ├── AuthStatusController.java
│       │       └── RegistrationController.java
│       └── resources/
│           ├── application.yml
│           └── credentials/
│               ├── sp.key               # PKCS#8 RSA private key; do not commit
│               └── sp.crt               # Self-signed X.509 certificate
└── frontend/                         # Port 5173
    ├── package.json
    ├── vite.config.ts
    └── src/
        ├── api/client.ts
        ├── auth/msal.ts
        ├── components/ProtocolCompareCard.tsx
        ├── components/SecurityInspector.tsx
        └── App.tsx
```

## 4. Microsoft Entra ID Setup

Create three directory objects in one tenant.

### 4.1 SAML Enterprise Application

1. Create an Enterprise Application that supports SAML Single Sign-On.
2. Set **Identifier (Entity ID)** to `http://localhost:5173/saml2/service-provider-metadata/azure`.
3. Set **Reply URL (ACS)** to `http://localhost:5173/login/saml2/sso/azure`.
4. Set **Logout Url** to `http://localhost:5173/logout/saml2/slo`.
5. Set **Sign on URL** to `http://localhost:5173`.
6. Copy the **App Federation Metadata Url**. That value is `metadata-uri`.
7. Define app role `app-admin`. Assign a test user to the application and to that role.
8. Confirm the SAML token emits `http://schemas.microsoft.com/ws/2008/06/identity/claims/role`.

### 4.2 Protected API App Registration

1. Register an application named `control-center-registration-api`.
2. Set **Application ID URI** to `api://<api-client-id>`.
3. Expose delegated scopes `registration.read` and `registration.admin`.
4. In the manifest, set `requestedAccessTokenVersion` to `2` so `iss` is `https://login.microsoftonline.com/<tenant-id>/v2.0`.
5. Record the API client ID. The Resource Server audience is `api://<api-client-id>`.

### 4.3 SPA App Registration

1. Register a Single-page application named `control-center-registration-ui`.
2. Add redirect URI `http://localhost:5173`.
3. Grant delegated permission `registration.read` (and `registration.admin` for the admin demo) on the API registration.
4. Record the SPA client ID for MSAL.

## 5. Backend Implementation (`com.yitinsun.registration`)

### 5.1 `backend/pom.xml`

Spring Boot `4.2.1` provides `spring-boot-starter-security-saml2`. OpenSAML 5 artifacts resolve from the Shibboleth Maven repository.

```xml
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
    <modelVersion>4.0.0</modelVersion>
    <parent>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-parent</artifactId>
        <version>4.2.1</version>
    </parent>

    <groupId>com.yitinsun</groupId>
    <artifactId>azure-saml-oauth</artifactId>
    <version>1.0.0</version>

    <properties>
        <java.version>21</java.version>
    </properties>

    <repositories>
        <repository>
            <id>shibboleth-releases</id>
            <name>Shibboleth Releases Repository</name>
            <url>https://build.shibboleth.net/maven/releases/</url>
            <snapshots>
                <enabled>false</enabled>
            </snapshots>
        </repository>
    </repositories>

    <dependencies>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-webmvc</artifactId>
        </dependency>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-security-saml2</artifactId>
        </dependency>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-security-oauth2-resource-server</artifactId>
        </dependency>
    </dependencies>
</project>
```

### 5.2 Generate the SP signing key

Spring Security expects a PKCS#8 private key. Run inside `backend/`:

```powershell
New-Item -ItemType Directory -Force -Path src\main\resources\credentials
openssl req -x509 -newkey rsa:3072 -nodes -days 825 `
  -subj "/CN=azure-saml-oauth-sp" `
  -keyout src\main\resources\credentials\sp.key `
  -out src\main\resources\credentials\sp.crt
openssl pkcs8 -topk8 -nocrypt `
  -in src\main\resources\credentials\sp.key `
  -out src\main\resources\credentials\sp.pk8
Move-Item -Force src\main\resources\credentials\sp.pk8 src\main\resources\credentials\sp.key
```

Keep `sp.key` out of git. Upload `sp.crt` to the Entra SAML application when request signing is required.

### 5.3 `src/main/resources/application.yml`

```yaml
server:
  port: 8081
  forward-headers-strategy: framework

spring:
  application:
    name: azure-saml-oauth
  security:
    saml2:
      relyingparty:
        registration:
          azure:
            entity-id: "{baseUrl}/saml2/service-provider-metadata/{registrationId}"
            acs:
              location: "{baseUrl}/login/saml2/sso/{registrationId}"
            assertingparty:
              metadata-uri: ${AZURE_SAML_METADATA_URI}
            signing:
              credentials:
                - private-key-location: classpath:credentials/sp.key
                  certificate-location: classpath:credentials/sp.crt
            singlelogout:
              url: "{baseUrl}/logout/saml2/slo"
              binding: POST
    oauth2:
      resourceserver:
        jwt:
          issuer-uri: https://login.microsoftonline.com/${AZURE_TENANT_ID}/v2.0
          audiences: api://${AZURE_API_CLIENT_ID}

app:
  frontend-origin: http://localhost:5173
```

Set these environment variables before start:

| Name | Value |
| --- | --- |
| `AZURE_TENANT_ID` | Tenant GUID |
| `AZURE_API_CLIENT_ID` | API App Registration client ID |
| `AZURE_SAML_METADATA_URI` | App Federation Metadata Url from the SAML Enterprise Application |

`{baseUrl}` follows the Host header. With the Vite proxy and default `changeOrigin: false`, that host is `localhost:5173`, which matches the ACS registered in Entra ID.

### 5.4 `SecurityConfig.java`

Spring Security 7 authenticates SAML responses with `OpenSaml5AuthenticationProvider`. Register that provider on `saml2Login`; a `@Bean` alone is not wired into the filter chain.

The granted-authorities converter maps only the Entra app-role claim. It always adds `ROLE_USER` and `FACTOR_SAML_RESPONSE`.

```java
package com.yitinsun.registration.config;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.opensaml.core.xml.XMLObject;
import org.opensaml.core.xml.schema.XSAny;
import org.opensaml.core.xml.schema.XSString;
import org.opensaml.saml.saml2.core.Assertion;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.FactorGrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.saml2.provider.service.authentication.OpenSaml5AuthenticationProvider;
import org.springframework.security.saml2.provider.service.authentication.OpenSaml5AuthenticationProvider.ResponseAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

@Configuration
public class SecurityConfig {

    static final String ENTRA_ROLE_CLAIM =
            "http://schemas.microsoft.com/ws/2008/06/identity/claims/role";

    @Bean
    @Order(1)
    SecurityFilterChain apiSecurityFilterChain(HttpSecurity http) throws Exception {
        http
            .securityMatcher("/api/registrations/**")
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .csrf(csrf -> csrf.disable())
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/api/registrations/admin/**").hasAuthority("SCOPE_registration.admin")
                .anyRequest().hasAuthority("SCOPE_registration.read"))
            .oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults()));
        return http.build();
    }

    @Bean
    @Order(2)
    SecurityFilterChain samlSecurityFilterChain(
            HttpSecurity http,
            OpenSaml5AuthenticationProvider samlAuthenticationProvider) throws Exception {
        http
            .csrf(csrf -> csrf.spa())
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(
                    "/api/public/**",
                    "/saml2/**",
                    "/login/saml2/**",
                    "/logout/saml2/**").permitAll()
                .anyRequest().authenticated())
            .exceptionHandling(errors -> errors
                .defaultAuthenticationEntryPointFor(
                    new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED),
                    PathPatternRequestMatcher.withDefaults().matcher("/api/**")))
            .saml2Login(saml2 -> saml2
                .authenticationManager(new ProviderManager(samlAuthenticationProvider)))
            .saml2Logout(Customizer.withDefaults())
            .saml2Metadata(Customizer.withDefaults());
        return http.build();
    }

    @Bean
    OpenSaml5AuthenticationProvider samlAuthenticationProvider() {
        ResponseAuthenticationConverter converter = new ResponseAuthenticationConverter();
        converter.setGrantedAuthoritiesConverter(SecurityConfig::authoritiesFromAssertion);
        OpenSaml5AuthenticationProvider provider = new OpenSaml5AuthenticationProvider();
        provider.setResponseAuthenticationConverter(converter);
        return provider;
    }

    static Collection<GrantedAuthority> authoritiesFromAssertion(Assertion assertion) {
        List<GrantedAuthority> authorities = new ArrayList<>();
        authorities.add(new SimpleGrantedAuthority("ROLE_USER"));
        authorities.add(FactorGrantedAuthority.fromAuthority(
                FactorGrantedAuthority.SAML_RESPONSE_AUTHORITY));
        assertion.getAttributeStatements().stream()
            .flatMap(statement -> statement.getAttributes().stream())
            .filter(attribute -> ENTRA_ROLE_CLAIM.equals(attribute.getName()))
            .flatMap(attribute -> attribute.getAttributeValues().stream())
            .map(SecurityConfig::attributeValue)
            .filter("app-admin"::equals)
            .findAny()
            .ifPresent(role -> authorities.add(new SimpleGrantedAuthority("ROLE_ADMIN")));
        return authorities;
    }

    private static String attributeValue(XMLObject value) {
        if (value instanceof XSString xsString) {
            return xsString.getValue();
        }
        if (value instanceof XSAny xsAny) {
            return xsAny.getTextContent();
        }
        return value.getDOM() != null ? value.getDOM().getTextContent() : null;
    }
}
```

Entra ID delegated scopes arrive in the JWT `scp` claim. Spring Security maps each scope to `SCOPE_<scope>`, so `registration.read` becomes `SCOPE_registration.read`.

### 5.5 `AuthStatusController.java`

`Saml2AssertionAuthentication.getCredentials()` returns a `Saml2ResponseAssertionAccessor`. Read attributes from that accessor.

```java
package com.yitinsun.registration.controller;

import java.util.List;
import java.util.Map;
import org.springframework.security.saml2.provider.service.authentication.Saml2AssertionAuthentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class AuthStatusController {

    @GetMapping("/auth/me")
    public Map<String, Object> currentUser(Saml2AssertionAuthentication user) {
        return Map.of(
            "name", user.getName(),
            "idp", user.getRelyingPartyRegistrationId(),
            "attributes", user.getCredentials().getAttributes(),
            "authorities", user.getAuthorities().stream()
                .map(authority -> authority.getAuthority())
                .toList(),
            "protocol", "SAML 2.0",
            "factor", "FACTOR_SAML_RESPONSE"
        );
    }

    @GetMapping("/public/protocols")
    public List<Map<String, String>> protocolNecessity() {
        return List.of(
            Map.of(
                "protocol", "SAML 2.0",
                "role", "Enterprise Authentication (SSO)",
                "whyNeeded", "Centralized Entra ID login, XML signatures, replay protection, and Single Logout."
            ),
            Map.of(
                "protocol", "OAuth 2.0",
                "role", "Delegated API Authorization",
                "whyNeeded", "Entra ID access tokens with least-privilege scopes for SPA calls to /api/registrations."
            )
        );
    }
}
```

### 5.6 `RegistrationController.java`

```java
package com.yitinsun.registration.controller;

import java.util.List;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/registrations")
public class RegistrationController {

    @GetMapping
    public Map<String, Object> list(@AuthenticationPrincipal Jwt jwt) {
        return Map.of(
            "protocol", "OAuth 2.0",
            "subject", jwt.getSubject(),
            "audience", jwt.getAudience(),
            "scopes", jwt.getClaimAsString("scp"),
            "items", List.of()
        );
    }

    @GetMapping("/admin/summary")
    public Map<String, Object> adminSummary(@AuthenticationPrincipal Jwt jwt) {
        return Map.of(
            "protocol", "OAuth 2.0",
            "scope", "registration.admin",
            "subject", jwt.getSubject()
        );
    }
}
```

## 6. Frontend Implementation (Node.js 24, React 19.3, TypeScript 7.1, Vite 8.4, Axios 1.23.0)

### 6.1 `frontend/package.json`

```json
{
  "name": "azure-saml-oauth-ui",
  "private": true,
  "version": "1.0.0",
  "type": "module",
  "scripts": {
    "dev": "vite",
    "build": "tsc -b && vite build"
  },
  "dependencies": {
    "@azure/msal-browser": "5.32.0",
    "axios": "1.23.0",
    "react": "19.3.0",
    "react-dom": "19.3.0"
  },
  "devDependencies": {
    "@types/react": "^19.0.0",
    "@types/react-dom": "^19.0.0",
    "@vitejs/plugin-react": "6.4.0",
    "typescript": "7.1.0",
    "vite": "8.4.0"
  }
}
```

### 6.2 `frontend/vite.config.ts`

```ts
import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      '/api': 'http://localhost:8081',
      '/saml2': 'http://localhost:8081',
      '/login/saml2': 'http://localhost:8081',
      '/logout': 'http://localhost:8081',
    },
  },
});
```

### 6.3 `frontend/src/auth/msal.ts`

```ts
import { PublicClientApplication } from '@azure/msal-browser';

const tenantId = import.meta.env.VITE_AZURE_TENANT_ID;
const spaClientId = import.meta.env.VITE_AZURE_SPA_CLIENT_ID;
const apiClientId = import.meta.env.VITE_AZURE_API_CLIENT_ID;

export const apiScope = `api://${apiClientId}/registration.read`;

export const msal = new PublicClientApplication({
  auth: {
    clientId: spaClientId,
    authority: `https://login.microsoftonline.com/${tenantId}`,
    redirectUri: 'http://localhost:5173',
  },
  cache: {
    cacheLocation: 'memoryStorage',
  },
});

export async function acquireApiToken(): Promise<string> {
  await msal.initialize();
  const account = msal.getAllAccounts()[0];
  try {
    const silent = await msal.acquireTokenSilent({
      account,
      scopes: [apiScope],
    });
    return silent.accessToken;
  } catch {
    const interactive = await msal.acquireTokenPopup({
      scopes: [apiScope],
    });
    return interactive.accessToken;
  }
}
```

Create `frontend/.env.local` with `VITE_AZURE_TENANT_ID`, `VITE_AZURE_SPA_CLIENT_ID`, and `VITE_AZURE_API_CLIENT_ID`. These IDs are public client configuration.

### 6.4 `frontend/src/api/client.ts`

```ts
import axios from 'axios';

let accessToken: string | null = null;

export function setAccessToken(token: string | null) {
  accessToken = token;
}

export const apiClient = axios.create({
  baseURL: '/api',
  withCredentials: true,
  withXSRFToken: true,
});

apiClient.interceptors.request.use((config) => {
  if (accessToken && config.url?.startsWith('/registrations')) {
    config.headers.Authorization = `Bearer ${accessToken}`;
  }
  return config;
});
```

### 6.5 `frontend/src/App.tsx`

```tsx
import { useEffect, useState } from 'react';
import { apiClient, setAccessToken } from './api/client';
import { acquireApiToken } from './auth/msal';

interface UserInfo {
  name: string;
  idp: string;
  authorities: string[];
  protocol: string;
}

export function App() {
  const [user, setUser] = useState<UserInfo | null>(null);
  const [apiResult, setApiResult] = useState<string>('');

  useEffect(() => {
    apiClient.get<UserInfo>('/auth/me')
      .then((res) => setUser(res.data))
      .catch(() => setUser(null));
  }, []);

  const callProtectedApiWithoutToken = async () => {
    setAccessToken(null);
    try {
      await apiClient.get('/registrations');
      setApiResult('200 OK');
    } catch {
      setApiResult('401 Unauthorized. The SAML session is not accepted on /api/registrations.');
    }
  };

  const callProtectedApiWithToken = async () => {
    try {
      const token = await acquireApiToken();
      setAccessToken(token);
      const res = await apiClient.get('/registrations');
      setApiResult(`200 OK (${res.data.protocol}, scopes: ${res.data.scopes})`);
    } catch {
      setApiResult('Token request or API call failed.');
    }
  };

  return (
    <main style={{ maxWidth: 960, margin: '2rem auto', fontFamily: 'system-ui, sans-serif' }}>
      <h1>Control Center Registration</h1>
      <p>
        Enterprise sign-in uses <strong>SAML 2.0</strong> with Microsoft Entra ID.
        Registration APIs use <strong>OAuth 2.0</strong> Bearer tokens.
      </p>

      <section style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '1rem', margin: '1.5rem 0' }}>
        <div style={{ border: '1px solid #ccc', padding: '1rem', borderRadius: 8 }}>
          <h2>1. SAML 2.0 (Entra ID to this app)</h2>
          <p>
            Enterprise SSO, XML signature validation, replay protection, and Single Logout.
          </p>
          {user ? (
            <div>
              <p>Authenticated as <strong>{user.name}</strong> via <code>{user.idp}</code></p>
              <p>Authorities: <code>{user.authorities.join(', ')}</code></p>
              <form method="post" action="/logout">
                <button type="submit">Single Logout (SLO)</button>
              </form>
            </div>
          ) : (
            <a href="/saml2/authenticate/azure">
              <button>Sign in with Entra ID (SAML 2.0)</button>
            </a>
          )}
        </div>

        <div style={{ border: '1px solid #ccc', padding: '1rem', borderRadius: 8 }}>
          <h2>2. OAuth 2.0 (scoped API access)</h2>
          <p>
            Entra ID issues a short-lived Bearer JWT with scopes
            <code> registration.read</code> and <code>registration.admin</code>.
          </p>
          <button onClick={callProtectedApiWithoutToken}>
            Test /api/registrations without Bearer Token
          </button>
          <button onClick={callProtectedApiWithToken} style={{ marginLeft: 8 }}>
            Get token and call /api/registrations
          </button>
          {apiResult && <p style={{ marginTop: 8 }}><code>{apiResult}</code></p>}
        </div>
      </section>
    </main>
  );
}

export default App;
```

CSRF for the SAML chain uses `csrf.spa()`. Axios sends `X-XSRF-TOKEN` from the `XSRF-TOKEN` cookie on unsafe methods, including `POST /logout`.

## 7. Key Verification Checklist

1. Create the Entra ID SAML Enterprise Application, API registration, and SPA registration. Set `requestedAccessTokenVersion` to `2` on the API.
2. Export the SP certificate if Entra ID requires a verification certificate for signed requests.
3. Set `AZURE_TENANT_ID`, `AZURE_API_CLIENT_ID`, and `AZURE_SAML_METADATA_URI`, then start the backend on port `8081`. Startup loads the Entra metadata URI.
4. Export SP metadata through the Vite origin:

```powershell
curl -o sp.xml http://localhost:5173/saml2/metadata/azure
```

5. Confirm the metadata entity ID and ACS match the Entra SAML application.
6. Start the frontend on port `5173`.
7. Verify:
   * Unauthenticated `GET /api/auth/me` returns `401`.
   * **Sign in with Entra ID (SAML 2.0)** completes at `/login/saml2/sso/azure`.
   * A user with app role `app-admin` receives `FACTOR_SAML_RESPONSE`, `ROLE_USER`, and `ROLE_ADMIN`.
   * A replayed or tampered `SAMLResponse` is rejected by `OpenSaml5AuthenticationProvider`.
   * `GET /api/registrations` without a Bearer token returns `401`.
   * The same call with an Entra access token that has `registration.read` returns `200`.
   * A token whose audience is not `api://<api-client-id>` is rejected.
   * `POST /logout` starts SAML Single Logout with Entra ID.
