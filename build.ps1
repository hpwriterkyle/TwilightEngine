param([string]$Jdk, [switch]$Samples, [switch]$LocalVellum)
$ErrorActionPreference = 'Stop'
$originalJavaHome = $env:JAVA_HOME
Push-Location $PSScriptRoot
try {
    if (!$Jdk -and (Test-Path -LiteralPath 'C:\Program Files\Java\jdk-21\bin\javac.exe')) {
        $Jdk = 'C:\Program Files\Java\jdk-21'
    }
    if ($Jdk) { $env:JAVA_HOME = $Jdk }
    $vellumRevision = '92265129a61a3a713824e64f135f071dffa959a4'
    if (!(Test-Path -LiteralPath 'upstream/vellum')) {
        if ($LocalVellum) { throw 'LocalVellum requires an existing upstream/vellum directory.' }
        git clone --no-checkout --config core.autocrlf=false https://github.com/hpwriterkyle/vellum.git upstream/vellum
        if ($LASTEXITCODE) { throw 'Failed to clone the Twilight Vellum fork' }
        git -C upstream/vellum switch --detach $vellumRevision
        if ($LASTEXITCODE) { throw 'Could not check out the pinned Vellum revision' }
        git -C upstream/vellum remote add upstream https://github.com/MaxLeiter/vellum.git
        if ($LASTEXITCODE) { throw 'Could not register the original Vellum upstream' }
    }
    if (!(Test-Path -LiteralPath 'upstream/vellum/TWILIGHT.md')) {
        throw 'The existing upstream/vellum directory is not the Twilight fork; it was not changed.'
    }
    if (!(Select-String -LiteralPath 'upstream/vellum/gradle.properties' -Pattern '^version=0\.10\.1\+twilight\.4$' -Quiet)) {
        throw 'Cached HTML requires the +twilight.4 fork. Back up and rename the old upstream/vellum directory, then rerun build.ps1.'
    }
    if (!$LocalVellum) {
        if (!(Test-Path -LiteralPath 'upstream/vellum/.git')) {
            throw 'Expected a Git checkout in upstream/vellum. Use -LocalVellum for a local source tree.'
        }
        $head = git -C upstream/vellum rev-parse HEAD
        if ($LASTEXITCODE -or $head -ne $vellumRevision) {
            throw "Expected Vellum $vellumRevision. Back up and rename upstream/vellum, or use -LocalVellum for your own build."
        }
        $changes = git -C upstream/vellum status --porcelain
        if ($LASTEXITCODE -or $changes) {
            throw 'Cannot verify a clean Vellum checkout. Use -LocalVellum to build your own changes.'
        }
    }
    & .\gradlew.bat -p upstream/vellum --configure-on-demand :fabric:1.21.1:remapJar
    if ($LASTEXITCODE) { throw 'Failed to build Vellum' }
    & .\gradlew.bat distribution
    if ($LASTEXITCODE) { throw 'Failed to build TwilightEngine' }
    if ($Samples) {
        & .\gradlew.bat -p samples sampleDistribution
        if ($LASTEXITCODE) { throw 'Failed to build optional samples. See samples/README.md for dependencies.' }
    }
    # Do not suggest old builds left in the distribution directory for deployment.
    $version = (Select-String -LiteralPath 'bukkit/build/resources/main/plugin.yml' -Pattern "^version: '([^']+)'$").Matches[0].Groups[1].Value
    $packages = @('TwilightEngine')
    if ($Samples) { $packages += @('TwilightSamples', 'TwilightServerUI') }
    foreach ($package in $packages) {
        Get-Item -LiteralPath "build/distributions/${package}-${version}-mc1.21.1.zip" | Select-Object FullName, Length
    }
} finally {
    $env:JAVA_HOME = $originalJavaHome
    Pop-Location
}
