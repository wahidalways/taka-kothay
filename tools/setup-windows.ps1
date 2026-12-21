# Installs the build tools for Taka Kothay into one folder (10 section 2.1, risk 21).
# Run once on a new or reimaged PC:  powershell -ExecutionPolicy Bypass -File tools\setup-windows.ps1
# -Root picks the folder (default D:\android-build). -SkipEnv leaves the user's environment variables alone.
# Emulator images aren't installed here; a step that needs a virtual phone adds its image (09 section 6).
param(
    [string]$Root = "D:\android-build",
    [switch]$SkipEnv
)
$ErrorActionPreference = "Stop"
$ProgressPreference = "SilentlyContinue"   # Invoke-WebRequest is many times slower with the progress bar
$downloads = Join-Path $Root "dl"
New-Item -ItemType Directory -Force $downloads | Out-Null

function Get-Zip([string]$url, [string]$name) {
    $file = Join-Path $downloads $name
    if (-not (Test-Path $file)) { Write-Host "Downloading $name"; Invoke-WebRequest $url -OutFile $file }
    return $file
}

# JDK 17 (Eclipse Temurin): the zip holds one jdk-17.x folder, which becomes jdk17.
$jdk = Join-Path $Root "jdk17"
if (-not (Test-Path "$jdk\bin\java.exe")) {
    $zip = Get-Zip "https://api.adoptium.net/v3/binary/latest/17/ga/windows/x64/jdk/hotspot/normal/eclipse" "jdk17.zip"
    $tmp = Join-Path $downloads "jdk17-unzip"
    Expand-Archive $zip $tmp -Force
    Move-Item (Get-ChildItem $tmp -Directory | Select-Object -First 1).FullName $jdk
    Remove-Item $tmp -Recurse -Force
}

# Android SDK command-line tools: any version works, sdkmanager then installs the rest.
$sdk = Join-Path $Root "sdk"
$sdkmanager = Join-Path $sdk "cmdline-tools\latest\bin\sdkmanager.bat"
if (-not (Test-Path $sdkmanager)) {
    $zip = Get-Zip "https://dl.google.com/android/repository/commandlinetools-win-17093898_latest.zip" "cmdline-tools.zip"
    $tmp = Join-Path $downloads "cmdline-unzip"
    Expand-Archive $zip $tmp -Force
    New-Item -ItemType Directory -Force (Join-Path $sdk "cmdline-tools") | Out-Null
    Move-Item (Join-Path $tmp "cmdline-tools") (Join-Path $sdk "cmdline-tools\latest")
    Remove-Item $tmp -Recurse -Force
}

$env:JAVA_HOME = $jdk
$packages = @("platform-tools", "platforms;android-36", "platforms;android-37.2", "build-tools;36.0.0", "build-tools;34.0.0")
$list = Join-Path $downloads "packages.txt"
Set-Content $list $packages -Encoding ascii
("y`n" * 30) | & $sdkmanager "--sdk_root=$sdk" --licenses | Out-Null
("y`n" * 30) | & $sdkmanager "--sdk_root=$sdk" "--package_file=$list" | Out-Null
if ($LASTEXITCODE -ne 0) { throw "sdkmanager failed ($LASTEXITCODE)" }

if (-not $SkipEnv) {
    $vars = @{
        JAVA_HOME        = $jdk
        ANDROID_HOME     = $sdk
        ANDROID_AVD_HOME = (Join-Path $Root "avd")
        GRADLE_USER_HOME = (Join-Path $Root "gradle-home")
    }
    foreach ($name in $vars.Keys) { [Environment]::SetEnvironmentVariable($name, $vars[$name], "User") }
    Write-Host "Set JAVA_HOME, ANDROID_HOME, ANDROID_AVD_HOME and GRADLE_USER_HOME for this user. Open a new terminal."
}

# Check: what a build needs is there.
$missing = @("$jdk\bin\java.exe", "$sdk\platform-tools\adb.exe", "$sdk\platforms\android-36", "$sdk\platforms\android-37.2",
    "$sdk\build-tools\36.0.0", "$sdk\build-tools\34.0.0") | Where-Object { -not (Test-Path $_) }
if ($missing) { throw "Missing after setup: $($missing -join ', ')" }
Write-Host "Ready in $Root. Build with: gradlew ciCheck"
