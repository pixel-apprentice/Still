param([switch]$Tests)
$ErrorActionPreference = 'Stop'
Set-Location (Split-Path $PSScriptRoot -Parent)
if (-not $env:JAVA_HOME) { throw 'JAVA_HOME must point to a JDK 17+ installation.' }
$tasks = @(':app:assembleDebug')
if ($Tests) { $tasks += @(':app:testDebugUnitTest', ':app:lintDebug', ':app:assembleDebugAndroidTest') }
& .\gradlew.bat @tasks --console=plain
if ($LASTEXITCODE -ne 0) { throw "Gradle failed with exit $LASTEXITCODE" }
Write-Output (Join-Path (Get-Location) 'app\build\outputs\apk\debug\app-debug.apk')
