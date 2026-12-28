# Windows native installer packaging script using JDK 21 jpackage.
# Run on Windows with JDK 21 (jpackage available on PATH) and WiX Toolset installed for EXE/MSI.

$ErrorActionPreference = "Stop"

$Root = Split-Path -Parent $PSScriptRoot
$DistDir = Join-Path $Root "installers\windows"
$AppDir = Join-Path $Root "build-stage\app"

Write-Host "Building JCacheDB artifacts..."
Push-Location $Root
try {
    mvn -B -DskipTests package
} finally {
    Pop-Location
}

New-Item -ItemType Directory -Force -Path $AppDir, $DistDir | Out-Null
Copy-Item (Join-Path $Root "jcachedb-server\target\jcachedb-server-*.jar") $AppDir -Force
Copy-Item (Join-Path $Root "jcachedb-core\target\jcachedb-core-*.jar") $AppDir -Force
Copy-Item (Join-Path $Root "jcachedb-monitoring\target\jcachedb-monitoring-*.jar") $AppDir -Force

Write-Host "Packaging JCacheDB with jpackage..."
jpackage `
  --type app-image `
  --name "JCacheDB" `
  --app-version "1.0.0" `
  --input $AppDir `
  --main-jar "jcachedb-server-0.1.0-SNAPSHOT.jar" `
  --main-class "io.jcachedb.server.ServerMain" `
  --dest $DistDir `
  --vendor "JCacheDB Community"

Write-Host "App image created in $DistDir\JCacheDB (use --type exe or --type msi with WiX Toolset for installer)."
