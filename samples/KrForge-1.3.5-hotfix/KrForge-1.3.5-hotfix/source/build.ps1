param([switch]$Test)
$ErrorActionPreference = 'Stop'
Push-Location $PSScriptRoot
try {
    $target = if ($Test) { 'build' } else { 'assemble' }
    & .\gradlew.bat $target
    if ($LASTEXITCODE) { throw 'KrForge build failed; build TwilightEngine 0.5.0 first.' }
} finally { Pop-Location }
