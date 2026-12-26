param([string]$SdkPath = $env:ANDROID_HOME)
$ErrorActionPreference = 'Stop'
if (-not $SdkPath) { throw 'Set ANDROID_HOME or supply -SdkPath.' }
$workspace = Split-Path $PSScriptRoot
$metadata = Get-Content -LiteralPath (Join-Path $workspace 'android/app/build/outputs/apk/release/output-metadata.json') -Raw | ConvertFrom-Json
$version = $metadata.elements[0].versionName
if ($version -notmatch '^\d+\.\d+\.\d+$') { throw 'Unexpected app version.' }
$apk = Join-Path $workspace "dist/SplitLedger-$version.apk"
if (-not (Test-Path -LiteralPath $apk)) { throw 'Build and sign the release APK first.' }
$buildTools = Get-ChildItem (Join-Path $SdkPath 'build-tools') -Directory | Sort-Object Name -Descending | Select-Object -First 1
$signature = & (Join-Path $buildTools.FullName 'apksigner.bat') verify --print-certs $apk
if ($LASTEXITCODE -ne 0) { throw 'APK signature verification failed.' }
$digestLine = $signature | Where-Object { $_ -match '^Signer #1 certificate SHA-256 digest:' } | Select-Object -First 1
$digest = ($digestLine -split ': ',2)[1].Trim()
if ($digest -notmatch '^[a-fA-F0-9]{64}$') { throw 'Unable to read signing certificate fingerprint.' }
$fingerprint = ([regex]::Matches($digest.ToUpperInvariant(),'..') | ForEach-Object { $_.Value }) -join ':'
$public = Join-Path $PSScriptRoot 'public'
New-Item -ItemType Directory -Force (Join-Path $public '.well-known'),(Join-Path $public 'downloads') | Out-Null
$association = @(@{ relation=@('delegate_permission/common.handle_all_urls'); target=@{ namespace='android_app'; package_name='com.splitledger.app'; sha256_cert_fingerprints=@($fingerprint) } })
$associationJson = ConvertTo-Json -InputObject $association -Depth 8
[IO.File]::WriteAllText((Join-Path $public '.well-known/assetlinks.json'),$associationJson)
Copy-Item -LiteralPath $apk -Destination (Join-Path $public 'downloads/SplitLedger.apk') -Force
$config = @{ projectId='splitledger-35b74'; supportsInviteLinks=$true; apkVersion=$version }
[IO.File]::WriteAllText((Join-Path $public 'invite-config.json'),($config | ConvertTo-Json))
Write-Output "Prepared invitation page, Android App Links association, and signed APK $version for Firebase Hosting."
