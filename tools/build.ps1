$ErrorActionPreference = 'Stop'
$taskRoot = Split-Path -Parent $PSScriptRoot
Push-Location -LiteralPath $taskRoot
try {
    $env:GRADLE_USER_HOME = Join-Path $taskRoot 'work/gradle-home'
    $env:ANDROID_USER_HOME = Join-Path $taskRoot 'work/android-user'
    & .\gradlew.bat :core:test :app:lintDebug :app:assembleDebug --no-daemon --console=plain --no-parallel --max-workers=1 --no-watch-fs --no-problems-report
    if ($LASTEXITCODE -ne 0) { throw 'Build did not pass. Read the Gradle error above.' }
    $taskApk = Join-Path $taskRoot 'app/build/outputs/apk/debug/app-debug.apk'
    if (-not (Test-Path -LiteralPath $taskApk)) { throw 'Gradle completed but the APK was not found.' }
    New-Item -ItemType Directory -Force -Path 'outputs' | Out-Null
    Copy-Item -LiteralPath $taskApk -Destination 'outputs/Trivex-debug.apk'
    Get-FileHash -LiteralPath 'outputs/Trivex-debug.apk' -Algorithm SHA256
} finally { Pop-Location }
