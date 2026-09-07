param(
    [Parameter(Mandatory = $true)][string]$Serial,
    [string]$Sdk = $env:ANDROID_HOME
)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
$adb = Join-Path $Sdk 'platform-tools/adb.exe'
if (-not (Test-Path -LiteralPath $adb)) { throw 'Pass an installed Android SDK directory.' }
Push-Location -LiteralPath $projectRoot
try {
    $metadata = Get-Content -LiteralPath 'app/build/outputs/apk/debug/output-metadata.json' -Raw -Encoding UTF8 | ConvertFrom-Json
    $apk = Join-Path 'app/build/outputs/apk/debug' $metadata.elements[0].outputFile
    & $adb -s $Serial install -r $apk
    if ($LASTEXITCODE -ne 0) { throw 'App installation failed.' }
    & $adb -s $Serial install -r 'app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk'
    if ($LASTEXITCODE -ne 0) { throw 'Test installation failed.' }
    $result = & $adb -s $Serial shell am instrument -w -r com.example.calorietracker.test/androidx.test.runner.AndroidJUnitRunner
    $result | Set-Content -LiteralPath 'app/build/instrumentation-results.log' -Encoding UTF8
    $result | Select-Object -Last 10
    if (($result -join "`n") -notmatch 'OK \(\d+ tests?\)') { throw 'Instrumentation tests failed; inspect app/build/instrumentation-results.log.' }
} finally { Pop-Location }
