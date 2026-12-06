# Releasing WakeMeIf

Release builds are minified with R8 (`isMinifyEnabled`, `isShrinkResources`) and signed with your own key.
Pushing a tag like `v1.1.0` makes GitHub Actions build the signed APK and attach it to a GitHub Release.

## 1. Create a signing key (once)

```bash
keytool -genkeypair -v -keystore wakemeif-release.jks -alias wakemeif \
  -keyalg RSA -keysize 4096 -validity 10000
```

Keep `wakemeif-release.jks` and its passwords somewhere safe (a password manager).
**If you lose this key, you can never ship an update that installs over existing installs.**
`*.jks` and `keystore.properties` are in `.gitignore` — never commit them.

## 2. Local release builds (optional)

Create `keystore.properties` in the project root:

```properties
storeFile=/absolute/path/to/wakemeif-release.jks
storePassword=...
keyAlias=wakemeif
keyPassword=...
```

Then `./gradlew assembleRelease` → `app/build/outputs/apk/release/app-release.apk`.
Without this file the release build is signed with the debug key (fine for testing, not for distribution).

## 3. GitHub secrets (once)

Repository → Settings → Secrets and variables → Actions → New repository secret:

| Secret | Value |
|---|---|
| `KEYSTORE_BASE64` | the keystore file, base64-encoded (see below) |
| `KEYSTORE_PASSWORD` | store password |
| `KEY_ALIAS` | `wakemeif` |
| `KEY_PASSWORD` | key password |

Base64 of the keystore:

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("wakemeif-release.jks")) | Set-Clipboard
```

## 4. Publish a release

1. Bump `versionCode` and `versionName` in `app/build.gradle.kts`.
2. Commit, then tag and push:

```bash
git tag v1.1.0
git push origin v1.1.0
```

The `release` job in `.github/workflows/ci.yml` builds `WakeMeIf-v1.1.0.apk` and publishes the release.
