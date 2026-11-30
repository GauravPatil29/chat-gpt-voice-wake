# Persistent APK signing — GPT Wake

Both APK variants share application ID com.gptwake.app. Android compares signing certificates during installation of updates. Historical CI artifacts were built using ephemeral debug keys, so an existing debug-signed installation may require one final uninstall before switching to the persistent signing identity. This deletes app data. No signature checks are disabled.

## One-time setup on the owner's Windows PC

Requirements: JDK keytool and GitHub CLI (gh), authenticated as a repository administrator. Store the keystore outside the Git checkout, and back it up securely with its password. Do not share it or its password in chat, source code, issue comments, workflow logs or public artifacts. Never generate a replacement key merely to update the app.

PowerShell:

```powershell
gh auth login
$repo = "GauravPatil29/chatGPT-voice-wake"
$dir = Join-Path $HOME "GPTWakeSigning"
New-Item -ItemType Directory -Force -Path $dir | Out-Null
$ks = Join-Path $dir "gptwake.p12"
$cert = Join-Path $dir "gptwake.cer"
if (Test-Path $ks) { throw "Existing signing key found; do not replace it. See recovery instructions below." }
keytool -genkeypair -alias gptwake -keyalg RSA -keysize 3072 -validity 10000 -storetype PKCS12 -keystore $ks -dname "CN=GPT Wake"
if ($LASTEXITCODE -ne 0) { throw "Key generation failed" }
keytool -exportcert -alias gptwake -storetype PKCS12 -keystore $ks -file $cert
if ($LASTEXITCODE -ne 0) { throw "Certificate export failed" }
[Convert]::ToBase64String([IO.File]::ReadAllBytes($ks)) | gh secret set GPTWAKE_KEYSTORE_B64 --repo $repo
if ($LASTEXITCODE -ne 0) { throw "Keystore secret upload failed" }
gh secret set GPTWAKE_KEYSTORE_PASSWORD --repo $repo
if ($LASTEXITCODE -ne 0) { throw "Password secret upload failed" }
(Get-FileHash -Algorithm SHA256 $cert).Hash | gh secret set GPTWAKE_CERT_SHA256 --repo $repo
if ($LASTEXITCODE -ne 0) { throw "Fingerprint secret upload failed" }
gh workflow run build.yml --repo $repo --ref main
```

Enter the same strong PKCS12 password when prompted by keytool and gh. The fingerprint is public certificate metadata, not the private key. The password and Base64-encoded keystore are sensitive secrets. Base64 is not encryption.

If a setup attempt fails after generating the key, reuse the existing keystore and certificate: run the export and secret upload commands again, not key generation. If the key is lost, future normal updates cannot be signed with it. Keep an encrypted offline backup and do not replace the certificate fingerprint unless deliberately migrating to a new identity.

## CI behavior

CI compiles debug variants, runs lint and unit tests, verifies APK contents, then replaces the ephemeral APK signatures using the same owner-provisioned PKCS12 key for both variants. APKs remain debuggable development builds; this is not a production release hardening step. Publishing fails closed when a signing secret is missing, either signature fails validation, or its sole certificate SHA-256 digest differs from the expected fingerprint. The keystore lives only in the runner's temporary directory and is removed after signing. Only verified signed APKs are uploaded. Secrets are scoped to the signing step on main.

## Device migration and updates

If upgrading from an older debug APK signed with a different key, note your wake phrase, aliases, locale, cooldown and other preferences first. Stop listening, uninstall the previous installation once, install the first persistently signed APK, grant microphone and Shizuku permissions as needed, restore preferences, then test listening. Later higher-version-code builds signed with the same certificate should install in place and preserve settings. Lite and Offline share the same package and persistent certificate. Do not disable signature verification or Play Protect.

Confirm the actual error with `adb install -r path-to.apk`. `INSTALL_FAILED_UPDATE_INCOMPATIBLE` indicates a signature mismatch; `INSTALL_FAILED_VERSION_DOWNGRADE` indicates a lower version code. To verify the installed and proposed certificates, pull the installed base APK using the path from `adb shell pm path com.gptwake.app` and run `apksigner verify --print-certs` on both APKs. Device update testing requires two builds signed with the same persistent identity.
