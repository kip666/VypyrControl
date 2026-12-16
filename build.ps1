param(
    [switch]$Install
)

$base = "$env:LOCALAPPDATA\Android"
if (-not $env:JAVA_HOME -and (Test-Path "$base\jdk-17")) {
    $env:JAVA_HOME = "$base\jdk-17"
}
if (-not $env:ANDROID_HOME -and (Test-Path "$base\Sdk")) {
    $env:ANDROID_HOME = "$base\Sdk"
}

if ($env:JAVA_HOME) { $env:PATH = "$env:JAVA_HOME\bin;$env:PATH" }
if ($env:ANDROID_HOME) { $env:PATH = "$env:ANDROID_HOME\platform-tools;$env:PATH" }

$gradle = if (Test-Path "$base\gradle-8.7\bin\gradle.bat") {
    "$base\gradle-8.7\bin\gradle.bat"
} else {
    "gradle"
}

& $gradle assembleDebug
if ($LASTEXITCODE -ne 0) {
    exit $LASTEXITCODE
}

$apk = Join-Path $PSScriptRoot "app\build\outputs\apk\debug\app-debug.apk"
Write-Host "`nAPK ready: $apk" -ForegroundColor Green

if ($Install) {
    Write-Host "Installing via adb..." -ForegroundColor Cyan
    & adb install -r $apk
}
