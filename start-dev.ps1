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

function Resolve-OpenSsl {
    $cmd = Get-Command openssl -ErrorAction SilentlyContinue
    if ($cmd) {
        return $cmd.Source
    }
    $gitOpenSsl = "C:\Program Files\Git\usr\bin\openssl.exe"
    if (Test-Path $gitOpenSsl) {
        return $gitOpenSsl
    }
    throw "openssl is required to generate PKCS#8 credentials."
}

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
        $openssl = Resolve-OpenSsl
        & $openssl req -x509 -newkey rsa:3072 -nodes -days 825 `
            -subj "/CN=$Cn" `
            -keyout $keyPath `
            -out $crtPath | Out-Null
        $pk8Path = "$keyPath.pk8"
        & $openssl pkcs8 -topk8 -nocrypt -in $keyPath -out $pk8Path | Out-Null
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
