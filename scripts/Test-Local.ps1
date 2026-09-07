param(
    [Parameter(Mandatory = $true)][string]$Gradle,
    [string]$JavaHome = $env:JAVA_HOME
)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
if (-not (Test-Path -LiteralPath "$JavaHome\bin\java.exe")) { throw 'Set JavaHome to a JDK directory.' }
$env:JAVA_HOME = $JavaHome
Push-Location -LiteralPath $projectRoot
try {
    & $Gradle :app:exportDebugTestRuntime --console=plain
    if ($LASTEXITCODE -ne 0) { throw 'Test compilation failed.' }
    $classpath = ((Get-Content -LiteralPath 'app/build/verification/unit-test-classpath.txt' -Encoding UTF8) | ForEach-Object {
        if ($_.StartsWith($projectRoot + [IO.Path]::DirectorySeparatorChar)) { '.' + $_.Substring($projectRoot.Length) }
        else { $_ }
    }) -join [IO.Path]::PathSeparator
    $testClasses = Get-ChildItem -LiteralPath 'app/src/test/java' -Recurse -Filter '*Test.kt' | ForEach-Object {
        $source = Get-Content -LiteralPath $_.FullName -Raw -Encoding UTF8
        $package = [regex]::Match($source, '(?m)^package\s+([\w.]+)').Groups[1].Value
        "$package.$($_.BaseName)"
    }
    if (-not $testClasses) { throw 'No test classes were found.' }
    $argsPath = Join-Path $projectRoot 'app/build/verification/junit-args.txt'
    $argsContent = @('-cp', ('"' + $classpath.Replace('\', '/') + '"'), 'org.junit.runner.JUnitCore') + $testClasses
    [IO.File]::WriteAllLines($argsPath, $argsContent, [Text.UTF8Encoding]::new($false))
    & "$JavaHome\bin\java.exe" "@$argsPath"
    if ($LASTEXITCODE -ne 0) { throw 'JUnit tests failed.' }
} finally { Pop-Location }
