param(
    [string]$SdkPath = $env:ANDROID_HOME,
    [string]$JavaHome = $env:JAVA_HOME
)
$ErrorActionPreference = 'Stop'
if (-not $SdkPath -or -not $JavaHome) { throw 'Set ANDROID_HOME and JAVA_HOME, or supply -SdkPath and -JavaHome.' }
$signingDir = Join-Path $PSScriptRoot 'signing'
$keyFile = Join-Path $signingDir 'splitledger-release.jks'
$passwordFile = Join-Path $signingDir 'store-password.txt'
$unsignedApk = Join-Path $PSScriptRoot 'app/build/outputs/apk/release/app-release-unsigned.apk'
$outputDir = Join-Path (Split-Path $PSScriptRoot) 'dist'
if (-not (Test-Path -LiteralPath $unsignedApk)) { throw 'Run gradlew assembleRelease first.' }
New-Item -ItemType Directory -Force $signingDir,$outputDir | Out-Null
if (-not (Test-Path -LiteralPath $keyFile)) {
    if (Test-Path -LiteralPath $passwordFile) { throw 'Password exists but signing key is missing. Restore your signing key.' }
    $random = New-Object byte[] 32
    [System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($random)
    $password = [Convert]::ToBase64String($random)
    [System.IO.File]::WriteAllText($passwordFile,$password)
    $env:SPLITLEDGER_KEY_PASSWORD = $password
    & (Join-Path $JavaHome 'bin/keytool.exe') -genkeypair -keystore $keyFile -storetype JKS -alias splitledger -keyalg RSA -keysize 3072 -validity 10000 -dname 'CN=SplitLedger' -storepass:env SPLITLEDGER_KEY_PASSWORD -keypass:env SPLITLEDGER_KEY_PASSWORD
    Remove-Item Env:SPLITLEDGER_KEY_PASSWORD
    if ($LASTEXITCODE -ne 0) { throw 'Key generation failed.' }
}
$buildTools = Get-ChildItem (Join-Path $SdkPath 'build-tools') -Directory | Sort-Object Name -Descending | Select-Object -First 1
$aligned = Join-Path $outputDir 'SplitLedger-aligned.apk'
$metadata = Get-Content -LiteralPath (Join-Path $PSScriptRoot 'app/build/outputs/apk/release/output-metadata.json') -Raw | ConvertFrom-Json
$releaseVersion = $metadata.elements[0].versionName
if ($releaseVersion -notmatch '^\d+\.\d+\.\d+$') { throw 'Unexpected release version.' }
$output = Join-Path $outputDir "SplitLedger-$releaseVersion.apk"
& (Join-Path $buildTools.FullName 'zipalign.exe') -f -p 4 $unsignedApk $aligned
if ($LASTEXITCODE -ne 0) { throw 'APK alignment failed.' }
$env:SPLITLEDGER_KEY_PASSWORD = [System.IO.File]::ReadAllText($passwordFile).Trim()
& (Join-Path $buildTools.FullName 'apksigner.bat') sign --ks $keyFile --ks-key-alias splitledger --ks-pass env:SPLITLEDGER_KEY_PASSWORD --key-pass env:SPLITLEDGER_KEY_PASSWORD --out $output $aligned
Remove-Item Env:SPLITLEDGER_KEY_PASSWORD
if ($LASTEXITCODE -ne 0) { throw 'APK signing failed.' }
& (Join-Path $buildTools.FullName 'apksigner.bat') verify --verbose $output
if ($LASTEXITCODE -ne 0) { throw 'APK signature verification failed.' }
Remove-Item -LiteralPath $aligned
Write-Output "Signed APK: $output"
