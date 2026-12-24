<#
.SYNOPSIS
    Automatiza la compilacion, verificacion criptografica, generacion de manifiesto y empaquetado
    local de un lanzamiento oficial de Chess Voice para GitHub Releases (GianCL/ChessVoice).
    NO publica remotamente: deja todos los artefactos listos y validados para revision previa.

.EXAMPLE
    .\scripts\prepare_release.ps1 -VersionName "1.0" -VersionCode 1 -Notes "Primera version oficial de Chess Voice." -CopyToDesktop
    .\scripts\prepare_release.ps1 -VersionName "1.1" -VersionCode 2 -Notes "Prueba de actualizacion oficial 1.0 -> 1.1."
#>
[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)]
    [ValidatePattern('^\d+\.\d+(\.\d+)?$')]
    [string]$VersionName,

    [Parameter(Mandatory = $true)]
    [ValidateRange(1, 999999)]
    [int]$VersionCode,

    [string]$Notes = "Mejoras de estabilidad y experiencia de entrenamiento en Chess Voice.",

    [string]$ExpectedCertSha256 = "4d0de234d4422ed2f869bf362d8fab77a2edc708b10f811a02ffca4afbc222f1",

    [string]$ExpectedPackageName = "com.chessvoice.app",

    [string]$RepoSlug = "GianCL/ChessVoice",

    [string]$DesktopFileName = "",

    [switch]$CopyToDesktop,

    [switch]$SkipTests
)

$ErrorActionPreference = "Stop"
$ProjectRoot = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
Set-Location $ProjectRoot

Write-Host "============================================================" -ForegroundColor Cyan
Write-Host " Reyes del Ajedrez Release Preflight & Builder - v$VersionName (code $VersionCode)" -ForegroundColor Cyan
Write-Host "============================================================" -ForegroundColor Cyan

# 1. Verificar proteccion del keystore (debe estar FUERA del repositorio)
$KeystoreProps = Join-Path $env:USERPROFILE ".chessvoice-keys\keystore.properties"
if (-not (Test-Path $KeystoreProps)) {
    throw "No se encontro el keystore externo en '$KeystoreProps'. Aborta para evitar firmar con clave de depuracion."
}
$RepoLeaks = Get-ChildItem $ProjectRoot -Recurse -File -ErrorAction SilentlyContinue | Where-Object {
    $_.FullName -notmatch '\\(\.gradle|build|\.git|release-staging)\\' -and
    ($_.Extension -in @(".jks", ".keystore", ".p12", ".pem") -or $_.Name -in @("keystore.properties", "signing.properties"))
}
if ($RepoLeaks) {
    throw "ALERTA DE SEGURIDAD: Se detectaron archivos de firma dentro del repositorio: $($RepoLeaks.FullName -join ', ')"
}
Write-Host "[OK] Keystore externo verificado y repositorio libre de credenciales." -ForegroundColor Green

# 2. Localizar herramientas Android SDK (apksigner y aapt2)
$SdkRoot = $env:ANDROID_SDK_ROOT
if (-not $SdkRoot) { $SdkRoot = $env:ANDROID_HOME }
if (-not $SdkRoot -and (Test-Path (Join-Path $ProjectRoot "local.properties"))) {
    $sdkLine = Get-Content (Join-Path $ProjectRoot "local.properties") | Where-Object { $_ -match '^sdk\.dir=' } | Select-Object -First 1
    if ($sdkLine) {
        $SdkRoot = ($sdkLine -replace '^sdk\.dir=', '') -replace '\\\\', '\' -replace '\\:', ':'
    }
}
if (-not $SdkRoot -or -not (Test-Path $SdkRoot)) {
    throw "No se pudo localizar Android SDK (ANDROID_SDK_ROOT o local.properties)."
}
$ApkSigner = (Get-ChildItem (Join-Path $SdkRoot "build-tools") -Recurse -Filter "apksigner.bat" | Sort-Object FullName -Descending | Select-Object -First 1).FullName
$Aapt2 = (Get-ChildItem (Join-Path $SdkRoot "build-tools") -Recurse -Filter "aapt2.exe" | Sort-Object FullName -Descending | Select-Object -First 1).FullName
if (-not $ApkSigner -or -not $Aapt2) {
    throw "No se encontraron apksigner.bat o aapt2.exe en '$SdkRoot\build-tools'."
}

# 3. Compilar APK Release firmado (+ pruebas y lintRelease si no se omiten)
$GradleArgs = @(
    "-PchessvoiceVersionCode=$VersionCode",
    "-PchessvoiceVersionName=$VersionName",
    "--console=plain"
)
if ($SkipTests) {
    Write-Host "[..] Ejecutando Gradle: :app:assembleRelease" -ForegroundColor Yellow
    & .\gradlew.bat :app:assembleRelease @GradleArgs
    if ($LASTEXITCODE -ne 0) {
        throw "Fallo :app:assembleRelease (exit code $LASTEXITCODE)."
    }
} else {
    Write-Host "[..] Paso 1/2 Gradle: compilando APK Release firmado (:app:assembleRelease)..." -ForegroundColor Yellow
    & .\gradlew.bat :app:assembleRelease @GradleArgs
    if ($LASTEXITCODE -ne 0) {
        throw "Fallo :app:assembleRelease (exit code $LASTEXITCODE)."
    }
    $VerifyTasks = @(
        ":core-chess:test",
        ":core-engine:test",
        ":core-personalities:test",
        ":core-voice:test",
        ":core-data:test",
        ":app:testDebugUnitTest",
        ":app:lintRelease"
    )
    Write-Host "[..] Paso 2/2 Gradle: pruebas completas (incluyendo validacion criptografica del APK recien compilado) y lintRelease..." -ForegroundColor Yellow
    & .\gradlew.bat @VerifyTasks --rerun-tasks @GradleArgs
    if ($LASTEXITCODE -ne 0) {
        throw "Fallaron las pruebas o lintRelease (exit code $LASTEXITCODE)."
    }
}

$BuiltApk = Join-Path $ProjectRoot "app\build\outputs\apk\release\app-release.apk"
if (-not (Test-Path $BuiltApk)) {
    throw "No se genero '$BuiltApk'."
}

# 4. Validacion criptografica real con apksigner
Write-Host "[..] Verificando firma criptografica con apksigner..." -ForegroundColor Yellow
$SignOut = & $ApkSigner verify --verbose --print-certs $BuiltApk 2>&1
if ($LASTEXITCODE -ne 0) {
    throw "apksigner rechazo el APK:`n$($SignOut -join "`n")"
}
$SignText = $SignOut -join "`n"
if ($SignText -notmatch "Verified using v2 scheme \(APK Signature Scheme v2\): true") {
    throw "El APK no esta firmado con APK Signature Scheme v2."
}
$CertMatch = [regex]::Match($SignText, "Signer #1 certificate SHA-256 digest:\s*([0-9a-fA-F]{64})")
if (-not $CertMatch.Success) {
    throw "No se pudo extraer la huella SHA-256 del certificado desde apksigner."
}
$ActualCertSha = $CertMatch.Groups[1].Value.ToLower()
if ($ActualCertSha -ne $ExpectedCertSha256.ToLower()) {
    throw "CERTIFICADO INCOMPATIBLE: esperado '$ExpectedCertSha256', obtenido '$ActualCertSha'."
}
Write-Host "[OK] Firma v2 verificada y certificado oficial coincidente ($ActualCertSha)." -ForegroundColor Green

# 5. Validacion de metadatos con aapt2 (packageName, versionCode, versionName, minSdk, ABIs)
$Badging = (& $Aapt2 dump badging $BuiltApk 2>&1) -join "`n"
if ($Badging -notmatch "package: name='$([regex]::Escape($ExpectedPackageName))' versionCode='$VersionCode' versionName='$([regex]::Escape($VersionName))'") {
    throw "Metadatos del paquete no coinciden con $ExpectedPackageName / $VersionCode / $VersionName."
}
$MinSdkMatch = [regex]::Match($Badging, "minSdkVersion:'(\d+)'")
$MinSdk = if ($MinSdkMatch.Success) { [int]$MinSdkMatch.Groups[1].Value } else { 0 }
if ($MinSdk -ne 26) {
    throw "minSdkVersion inesperado: $MinSdk (se esperaba 26 para compatibilidad desde Android 8)."
}
if ($Badging -notmatch "arm64-v8a" -or $Badging -notmatch "armeabi-v7a") {
    throw "El APK universal debe incluir arm64-v8a y armeabi-v7a."
}
Write-Host "[OK] Metadatos aapt2 verificados: $ExpectedPackageName v$VersionName (code $VersionCode), minSdk=$MinSdk, universal (arm64-v8a + armeabi-v7a)." -ForegroundColor Green

# 6. Empaquetar artefactos locales en release-staging\v<VersionName>
$StageDir = Join-Path $ProjectRoot "release-staging\v$VersionName"
New-Item -ItemType Directory -Force -Path $StageDir | Out-Null

$ApkAssetName = "ReyesDelAjedrez-$VersionName.apk"
$StagedApk = Join-Path $StageDir $ApkAssetName
Copy-Item $BuiltApk $StagedApk -Force

$ApkSizeBytes = (Get-Item $StagedApk).Length
$ApkSha256 = (Get-FileHash $StagedApk -Algorithm SHA256).Hash.ToLower()
$ReleasedAtUtc = (Get-Date).ToUniversalTime().ToString("yyyy-MM-ddTHH:mm:ssZ")

# Archivo .sha256 estandar
Set-Content -Path (Join-Path $StageDir "$ApkAssetName.sha256") -Value "$ApkSha256  $ApkAssetName" -Encoding ascii

# Manifiesto oficial consumido por GitHubReleaseUpdater
$ManifestObj = [ordered]@{
    versionName      = $VersionName
    versionCode      = $VersionCode
    packageName      = $ExpectedPackageName
    minSdkVersion    = $MinSdk
    apkAssetName     = $ApkAssetName
    apkSha256        = $ApkSha256
    apkSizeBytes     = $ApkSizeBytes
    signerCertSha256 = $ActualCertSha
    abiMode          = "universal (arm64-v8a, armeabi-v7a)"
    releasedAtUtc    = $ReleasedAtUtc
    notes            = $Notes
}
$ManifestJson = $ManifestObj | ConvertTo-Json -Depth 4
Set-Content -Path (Join-Path $StageDir "update-manifest.json") -Value $ManifestJson -Encoding utf8

# Notas de lanzamiento para GitHub Releases
$ReleaseNotesMd = @"
# Reyes del Ajedrez v$VersionName

> Entrenamiento profesional de ajedrez · Entrena como un maestro (con tecnologia de control por voz **Chess Voice**).

$Notes

## Verificacion de integridad y firma

- **Paquete:** ``$ExpectedPackageName``
- **versionName:** ``$VersionName``
- **versionCode:** ``$VersionCode``
- **Compatibilidad:** Android 8.0+ (API $MinSdk+) · APK oficial ARM64 (16 KiB) + ARMv7
- **Archivo APK:** ``$ApkAssetName`` ($([math]::Round($ApkSizeBytes / 1MB, 2)) MB / $ApkSizeBytes bytes)
- **SHA-256:** ``$ApkSha256``
- **Certificado de firma (SHA-256):** ``$ActualCertSha``

## Licencias y codigo fuente correspondiente

Reyes del Ajedrez es gratuito y utiliza componentes abiertos verificados:
- **Stockfish 19 NNUE:** GNU GPLv3 (`sf_19`, red oficial `nn-1a298aa575a0.nnue`, alineacion 16 KiB en `arm64-v8a`, https://github.com/official-stockfish/Stockfish).
- **Rodent IV 0.33:** GNU GPLv3 (alineacion 16 KiB en `arm64-v8a`, https://github.com/nescitus/rodent-iv).
- **Piezas Cburnett y Merida:** GNU GPLv2+ · **Piezas Kosal:** CC BY 4.0.
- **Vosk ASR + modelo en espanol (tecnologia Chess Voice):** Apache License 2.0.
- Detalles completos en ``LICENSES/LICENSES.md``.
"@
Set-Content -Path (Join-Path $StageDir "RELEASE_NOTES.md") -Value $ReleaseNotesMd -Encoding utf8

if ($CopyToDesktop) {
    $TargetDesktopName = if ([string]::IsNullOrWhiteSpace($DesktopFileName)) { $ApkAssetName } else { $DesktopFileName }
    $DesktopPath = Join-Path ([Environment]::GetFolderPath("Desktop")) $TargetDesktopName
    Copy-Item $StagedApk $DesktopPath -Force
    Write-Host "[OK] APK copiado al Escritorio: $DesktopPath" -ForegroundColor Green
}

Write-Host ""
Write-Host "================ RESUMEN LOCAL (SIN PUBLICAR) ================" -ForegroundColor Cyan
Write-Host " Carpeta staging : $StageDir"
Write-Host " APK             : $StagedApk ($([math]::Round($ApkSizeBytes / 1MB, 2)) MB)"
Write-Host " SHA-256         : $ApkSha256"
Write-Host " Certificado     : $ActualCertSha"
Write-Host " Manifiesto      : $(Join-Path $StageDir 'update-manifest.json')"
Write-Host ""
Write-Host "Comando sugerido (SOLO tras autorizacion explicita):" -ForegroundColor Yellow
Write-Host "  gh release create v$VersionName `"$StagedApk`" `"$(Join-Path $StageDir 'update-manifest.json')`" `"$(Join-Path $StageDir "$ApkAssetName.sha256")`" --repo $RepoSlug --title `"Reyes del Ajedrez v$VersionName`" --notes-file `"$(Join-Path $StageDir 'RELEASE_NOTES.md')`""
Write-Host "==============================================================" -ForegroundColor Cyan
