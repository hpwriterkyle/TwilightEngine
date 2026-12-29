param([string]$Jdk, [switch]$Samples)
$ErrorActionPreference = 'Stop'
$originalJavaHome = $env:JAVA_HOME
Push-Location $PSScriptRoot
try {
    if (!$Jdk -and (Test-Path -LiteralPath 'C:\Program Files\Java\jdk-21\bin\javac.exe')) {
        $Jdk = 'C:\Program Files\Java\jdk-21'
    }
    if ($Jdk) { $env:JAVA_HOME = $Jdk }
    if (!(Test-Path -LiteralPath 'upstream/vellum')) {
        git clone --origin upstream --no-checkout --config core.autocrlf=false https://github.com/MaxLeiter/vellum.git upstream/vellum
        if ($LASTEXITCODE) { throw 'Failed to clone Vellum' }
        git -C upstream/vellum switch -c twilight/1.21.1 2c2e99b3215d422815b282e78855449a92d652b9
        if ($LASTEXITCODE) { throw 'Could not select Vellum base' }
        git -C upstream/vellum apply --index ../vellum-1.21.1.patch
        if ($LASTEXITCODE) { throw 'Could not apply the local fork patch' }
    }
    if (!(Test-Path -LiteralPath 'upstream/vellum/TWILIGHT.md')) {
        throw 'The existing upstream/vellum directory is not the Twilight fork; it was not changed.'
    }
    if (!(Select-String -LiteralPath 'upstream/vellum/gradle.properties' -Pattern '^version=0\.10\.1\+twilight\.4$' -Quiet)) {
        throw 'Cached HTML requires the +twilight.4 fork. Back up and rename the old upstream/vellum directory, then rerun build.ps1.'
    }
    & .\gradlew.bat -p upstream/vellum --configure-on-demand :fabric:1.21.1:remapJar
    if ($LASTEXITCODE) { throw 'Failed to build Vellum' }
    & .\gradlew.bat distribution
    if ($LASTEXITCODE) { throw 'Failed to build TwilightEngine' }
    if ($Samples) {
        & .\gradlew.bat -p samples sampleDistribution
        if ($LASTEXITCODE) { throw 'Failed to build optional samples. See samples/README.md for dependencies.' }
    }
    Get-ChildItem -Path 'build/distributions' -Filter '*.zip' | Select-Object FullName, Length
} finally {
    $env:JAVA_HOME = $originalJavaHome
    Pop-Location
}
