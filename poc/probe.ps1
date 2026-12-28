param([string] $Java = "java")
$ErrorActionPreference = 'Stop'
$cache = Join-Path ([IO.Path]::GetTempPath()) 'twilight-hud-probe'
New-Item -ItemType Directory -Force -Path $cache | Out-Null

function Get-VerifiedJar([string] $Url, [string] $Sha256) {
    $path = Join-Path $cache ($Url.Split('/')[-1])
    if (-not (Test-Path -LiteralPath $path)) {
        Invoke-WebRequest -Uri $Url -OutFile $path -UseBasicParsing
    }
    if ((Get-FileHash -LiteralPath $path -Algorithm SHA256).Hash -ne $Sha256) {
        throw "Unexpected SHA256. Check the cached file: $path"
    }
    return $path
}

$vellum = Get-VerifiedJar 'https://maven.maxleiter.com/dev/vellum/vellum-fabric-1.21.1/0.10.1/vellum-fabric-1.21.1-0.10.1.jar' 'BE2479D1C5E8CEF353BF1F9F132E41888628F92BF32BD792DD6D64FA23167DDE'
$gson = Get-VerifiedJar 'https://repo.maven.apache.org/maven2/com/google/code/gson/gson/2.10.1/gson-2.10.1.jar' '4241C14A7727C34FEEA6507EC801318A3D4A90F070E4525681079FB94EE4C593'
$source = Join-Path $PSScriptRoot 'HudProbe.java'
$page = Join-Path $PSScriptRoot 'TwilightHUD/assets/vellum/vellum/demo/toast.html'
& $Java -cp ($vellum + [IO.Path]::PathSeparator + $gson) $source $page
if ($LASTEXITCODE -ne 0) { throw "HUD probe failed (exit $LASTEXITCODE)" }
