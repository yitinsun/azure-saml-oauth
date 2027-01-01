# Azure SAML 2.0 and OAuth 2.0 — registration API and local startup

This note continues `.notes/saml-oauth-01.md` and `.notes/saml-oauth-02.md`. It adds the scoped registration API and a PowerShell startup script for the `azure-saml-oauth` tree.

SAML 2.0 still authenticates the browser. `/api/registrations/**` still requires an OAuth 2.0 Bearer JWT. Default mode uses Microsoft Entra ID. `local` mode uses the IdP on port `8080` and the authorization server on port `8082`.

## Scope rules

Entra ID and the local authorization server issue dotted scopes. Spring Security maps each scope to a `SCOPE_` authority.

| Method and path | Required authority |
| --- | --- |
| `GET /api/registrations` | `SCOPE_registration.read` |
| `GET /api/registrations/{id}` | `SCOPE_registration.read` |
| `POST /api/registrations` | `SCOPE_registration.write` |
| `DELETE /api/registrations/{id}` | `SCOPE_registration.write` |
| `GET /api/registrations/admin/audit` | `SCOPE_registration.admin` |
| `POST /api/registrations/admin/{id}/approve` | `SCOPE_registration.admin` |

Expose `registration.write` on the Entra API App Registration and grant it to the SPA, alongside `registration.read` and `registration.admin`. Add `registration.write` to the local `RegisteredClient` in note 02.

A SAML session cookie alone still returns `401` on these routes.

## 1. Update the API filter chain

Replace the `/api/registrations/**` matcher in `SecurityConfig` from note 01:

```java
.authorizeHttpRequests(auth -> auth
    .requestMatchers("/api/registrations/admin/**").hasAuthority("SCOPE_registration.admin")
    .requestMatchers(HttpMethod.POST, "/api/registrations").hasAuthority("SCOPE_registration.write")
    .requestMatchers(HttpMethod.DELETE, "/api/registrations/*").hasAuthority("SCOPE_registration.write")
    .anyRequest().hasAuthority("SCOPE_registration.read"))
```

Add the import `org.springframework.http.HttpMethod`. The chain stays stateless and CSRF remains disabled because these calls use Bearer tokens.

## 2. `RegistrationController.java`

Read scopes from `scp` (Entra ID and the local AS customizer) and fall back to `scope`. Do not look for `auth_factor` on the access token. The SAML factor lives on the browser session, not on the API JWT.

```java
package com.yitinsun.registration.controller;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/registrations")
public class RegistrationController {

    private final Map<String, RegistrationRecord> store = new ConcurrentHashMap<>();

    public RegistrationController() {
        RegistrationRecord seed = new RegistrationRecord(
            "reg-1001",
            "control-center-registration",
            "admin@examplecorp.com",
            "APPROVED",
            Instant.parse("2026-12-01T10:00:00Z")
        );
        store.put(seed.id(), seed);
    }

    @GetMapping
    public Map<String, Object> list(@AuthenticationPrincipal Jwt jwt) {
        return Map.of(
            "protocol", "OAuth 2.0",
            "caller", jwt.getSubject(),
            "audience", jwt.getAudience(),
            "scopes", scopesOf(jwt),
            "items", List.copyOf(store.values())
        );
    }

    @GetMapping("/{id}")
    public ResponseEntity<RegistrationRecord> getById(@PathVariable String id) {
        RegistrationRecord record = store.get(id);
        return record != null ? ResponseEntity.ok(record) : ResponseEntity.notFound().build();
    }

    @PostMapping
    public ResponseEntity<RegistrationRecord> create(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody CreateRegistrationRequest request) {
        String id = "reg-" + UUID.randomUUID().toString().substring(0, 8);
        RegistrationRecord created = new RegistrationRecord(
            id,
            request.serviceName(),
            jwt.getSubject(),
            "PENDING_REVIEW",
            Instant.now()
        );
        store.put(id, created);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> delete(@PathVariable String id) {
        RegistrationRecord removed = store.remove(id);
        return removed != null
            ? ResponseEntity.ok(Map.of("deleted", removed.id()))
            : ResponseEntity.notFound().build();
    }

    @GetMapping("/admin/audit")
    public Map<String, Object> adminAudit(@AuthenticationPrincipal Jwt jwt) {
        return Map.of(
            "auditor", jwt.getSubject(),
            "totalRegistrations", store.size(),
            "policy", "SAML 2.0 SSO plus OAuth 2.0 scoped JWT",
            "timestamp", Instant.now()
        );
    }

    @PostMapping("/admin/{id}/approve")
    public ResponseEntity<?> approve(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
        RegistrationRecord existing = store.get(id);
        if (existing == null) {
            return ResponseEntity.notFound().build();
        }
        RegistrationRecord approved = new RegistrationRecord(
            existing.id(),
            existing.serviceName(),
            existing.owner(),
            "APPROVED",
            existing.createdAt()
        );
        store.put(id, approved);
        return ResponseEntity.ok(Map.of("approvedBy", jwt.getSubject(), "record", approved));
    }

    static String scopesOf(Jwt jwt) {
        String scp = jwt.getClaimAsString("scp");
        if (scp != null && !scp.isBlank()) {
            return scp;
        }
        String scope = jwt.getClaimAsString("scope");
        return scope != null ? scope : "";
    }

    public record CreateRegistrationRequest(String serviceName) {}

    public record RegistrationRecord(
        String id,
        String serviceName,
        String owner,
        String status,
        Instant createdAt
    ) {}
}
```

Write and admin checks live on the filter chain. The controller trusts the authenticated JWT.

`GET /api/registrations/{id}` does not match `/admin/audit`, because that path has two segments after `/registrations`.

## 3. PowerShell startup script (`start-dev.ps1`)

Place this at the repository root `azure-saml-oauth/`. It generates PKCS#8 signing keys, starts the right processes for `-Mode Azure` or `-Mode Local`, and checks that unauthenticated API calls return `401`.

Default `-Mode Azure` starts the SP and the Vite UI. It expects `AZURE_TENANT_ID`, `AZURE_API_CLIENT_ID`, and `AZURE_SAML_METADATA_URI`. `-Mode Local` starts the IdP, the authorization server, the SP with `--spring.profiles.active=local`, and the UI with `VITE_AUTH_MODE=local`.

```powershell
[CmdletBinding()]
param(
    [ValidateSet("Azure", "Local")]
    [string]$Mode = "Azure",
    [switch]$SkipFrontend,
    [switch]$VerifyOnly
)

$ErrorActionPreference = "Stop"
$Root = $PSScriptRoot
$IdpDir = Join-Path $Root "idp-server"
$AuthDir = Join-Path $Root "auth-server"
$BackendDir = Join-Path $Root "backend"
$FrontendDir = Join-Path $Root "frontend"

function Ensure-Certs {
    param(
        [string]$TargetDir,
        [string]$KeyName,
        [string]$CertName,
        [string]$Cn
    )
    $credDir = Join-Path $TargetDir "src\main\resources\credentials"
    $keyPath = Join-Path $credDir $KeyName
    $crtPath = Join-Path $credDir $CertName

    if (-not (Test-Path $keyPath) -or -not (Test-Path $crtPath)) {
        New-Item -ItemType Directory -Force -Path $credDir | Out-Null
        Write-Host "Generating RSA 3072 credentials for $Cn..." -ForegroundColor Yellow
        openssl req -x509 -newkey rsa:3072 -nodes -days 825 `
            -subj "/CN=$Cn" `
            -keyout $keyPath `
            -out $crtPath | Out-Null
        $pk8Path = "$keyPath.pk8"
        openssl pkcs8 -topk8 -nocrypt -in $keyPath -out $pk8Path | Out-Null
        Move-Item -Force $pk8Path $keyPath
    }
}

function Wait-ForEndpoint {
    param([string]$Url, [string]$Name, [int]$TimeoutSec = 90)
    $deadline = (Get-Date).AddSeconds($TimeoutSec)
    while ((Get-Date) -lt $deadline) {
        try {
            $resp = Invoke-WebRequest -Uri $Url -UseBasicParsing -TimeoutSec 3
            if ($resp.StatusCode -ge 200 -and $resp.StatusCode -lt 500) {
                Write-Host "$Name ready ($Url)" -ForegroundColor Green
                return
            }
        } catch {
            Start-Sleep -Seconds 2
        }
    }
    throw "Timed out waiting for $Name at $Url"
}

function Get-StatusCode {
    param($ErrorRecord)
    $response = $ErrorRecord.Exception.Response
    if ($null -eq $response) {
        return $null
    }
    return [int]$response.StatusCode
}

Ensure-Certs -TargetDir $BackendDir -KeyName "sp.key" -CertName "sp.crt" -Cn "azure-saml-oauth-sp"
if ($Mode -eq "Local") {
    Ensure-Certs -TargetDir $IdpDir -KeyName "idp.key" -CertName "idp.crt" -Cn "azure-saml-oauth-idp"
}

if (-not $VerifyOnly) {
    if ($Mode -eq "Local") {
        Write-Host "Starting local SAML IdP on port 8080..." -ForegroundColor Cyan
        Start-Process powershell -ArgumentList "-NoExit", "-Command", "Set-Location '$IdpDir'; mvn spring-boot:run"
        Wait-ForEndpoint -Url "http://localhost:8080/saml2/idp/metadata" -Name "IdP metadata"

        Write-Host "Starting local OAuth 2.0 authorization server on port 8082..." -ForegroundColor Cyan
        Start-Process powershell -ArgumentList "-NoExit", "-Command", "Set-Location '$AuthDir'; mvn spring-boot:run"
        Wait-ForEndpoint -Url "http://localhost:8082/.well-known/oauth-authorization-server" -Name "Authorization server"
    } else {
        foreach ($name in @("AZURE_TENANT_ID", "AZURE_API_CLIENT_ID", "AZURE_SAML_METADATA_URI")) {
            if ([string]::IsNullOrWhiteSpace([Environment]::GetEnvironmentVariable($name))) {
                throw "Set $name before starting Azure mode."
            }
        }
    }

    $backendCommand = if ($Mode -eq "Local") {
        "Set-Location '$BackendDir'; mvn spring-boot:run -Dspring-boot.run.profiles=local"
    } else {
        "Set-Location '$BackendDir'; mvn spring-boot:run"
    }
    Write-Host "Starting Spring Boot SP and resource server on port 8081..." -ForegroundColor Cyan
    Start-Process powershell -ArgumentList "-NoExit", "-Command", $backendCommand
    Wait-ForEndpoint -Url "http://localhost:8081/saml2/metadata/azure" -Name "SP metadata"

    if (-not $SkipFrontend -and (Test-Path (Join-Path $FrontendDir "package.json"))) {
        $frontendCommand = if ($Mode -eq "Local") {
            "Set-Location '$FrontendDir'; `$env:VITE_AUTH_MODE='local'; npm run dev"
        } else {
            "Set-Location '$FrontendDir'; npm run dev"
        }
        Write-Host "Starting Vite UI on port 5173..." -ForegroundColor Cyan
        Start-Process powershell -ArgumentList "-NoExit", "-Command", $frontendCommand
        Wait-ForEndpoint -Url "http://localhost:5173" -Name "Vite UI"
    }
}

Write-Host "`nQuick endpoint checks:" -ForegroundColor Magenta
if ($Mode -eq "Local") {
    Write-Host "  IdP metadata     : http://localhost:8080/saml2/idp/metadata"
    Write-Host "  Authorization AS : http://localhost:8082/.well-known/oauth-authorization-server"
}
Write-Host "  SP metadata      : http://localhost:5173/saml2/metadata/azure"
Write-Host "  UI (proxy)       : http://localhost:5173"

try {
    Invoke-WebRequest -Uri "http://localhost:8081/api/registrations" -UseBasicParsing | Out-Null
    Write-Warning "Expected 401 on /api/registrations without a Bearer token"
} catch {
    $code = Get-StatusCode $_
    if ($code -eq 401) {
        Write-Host "  GET /api/registrations (no token) -> 401" -ForegroundColor Green
    } else {
        Write-Warning "GET /api/registrations (no token) -> $code"
    }
}
```

SP metadata is also available through the Vite origin after the UI starts: `http://localhost:5173/saml2/metadata/azure`. ACS and entity ID registered with Entra ID or the local IdP stay on that origin, matching notes 01 and 02.

## 4. Test sequence

### Azure mode

1. Set `AZURE_TENANT_ID`, `AZURE_API_CLIENT_ID`, and `AZURE_SAML_METADATA_URI`.
2. Run `.\start-dev.ps1 -Mode Azure`.
3. Open `http://localhost:5173` and choose **Sign in with Entra ID (SAML 2.0)**.
4. Confirm `GET /api/auth/me` shows `FACTOR_SAML_RESPONSE`.
5. Click **Test /api/registrations without Bearer Token** and confirm `401`.
6. Acquire an Entra access token with MSAL for `api://<api-client-id>/registration.read`.
7. Call `GET /api/registrations` with that token and confirm `200`.
8. Repeat with `registration.write` for `POST /api/registrations` and `registration.admin` for `GET /api/registrations/admin/audit`.

### Local mode

1. Run `.\start-dev.ps1 -Mode Local`.
2. Open `http://localhost:5173` and complete SAML login at the local IdP form. Choose `app-admin`.
3. Confirm the signed `SAMLResponse` returns to `http://localhost:5173/login/saml2/sso/azure`.
4. Confirm `GET /api/registrations` without a Bearer token returns `401`.
5. Run Authorization Code + PKCE against `http://localhost:8082` as described in note 02.
6. Call `GET /api/registrations`, `POST /api/registrations`, and `GET /api/registrations/admin/audit` with tokens that carry the matching scopes.

## 5. Verification checklist

1. Unauthenticated `GET /api/registrations` returns `401`.
2. A SAML session without a Bearer token still returns `401` on `/api/registrations`.
3. `registration.read` can list and fetch records and cannot create, delete, or open admin routes.
4. `registration.write` can create and delete records.
5. `registration.admin` can read `/admin/audit` and approve a pending record.
6. Tokens with the wrong audience or issuer are rejected.
7. Azure mode talks to Entra ID. Local mode talks to ports `8080` and `8082`.
8. Access tokens stay in JavaScript memory.
