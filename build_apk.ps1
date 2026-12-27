$ErrorActionPreference = "Stop"

if (-not $env:ANDROID_SDK_ROOT -and $env:ANDROID_HOME) {
    $env:ANDROID_SDK_ROOT = $env:ANDROID_HOME
}
if ($env:JAVA_HOME) {
    $env:Path = "$env:JAVA_HOME\bin;$env:Path"
}
if ($env:ANDROID_HOME) {
    $env:Path = "$env:ANDROID_HOME\cmdline-tools\latest\bin;$env:ANDROID_HOME\platform-tools;$env:Path"
}

Push-Location $PSScriptRoot
try {
    $gradleCmd = if ($env:GRADLE_CMD -and (Test-Path $env:GRADLE_CMD)) {
        $env:GRADLE_CMD
    } else {
        ".\gradlew.bat"
    }

    & $gradleCmd testDebugUnitTest assembleDebug assembleRelease
    if ($LASTEXITCODE -ne 0) {
        throw "Gradle build failed with exit code $LASTEXITCODE"
    }

    $distDir = Join-Path $PSScriptRoot "dist"
    New-Item -ItemType Directory -Force -Path $distDir | Out-Null
    $releaseApk = Join-Path $PSScriptRoot "app\build\outputs\apk\release\app-release.apk"
    $destApk = Join-Path $distDir "LinkPilot-v1.0.apk"
    Copy-Item -Path $releaseApk -Destination $destApk -Force
    Write-Output "Built APK: $destApk"
} finally {
    Pop-Location
}
