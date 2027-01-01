# Build guide | دليل البناء

## Toolchain

- JDK 17
- Gradle 8.9
- Android Gradle Plugin 8.2.2
- Android SDK platform 34 and matching build tools
- Android SDK licenses accepted on the build machine

GitHub Actions checks out the selected branch and builds from the checked-in source. It does not build from an unrelated ZIP or from a prebuilt APK.

## Local debug build

From the repository root:

```bash
gradle assembleDebug --no-daemon
```

Expected output:

```text
app/build/outputs/apk/debug/app-debug.apk
```

A debug APK is for testing. Its debug signing certificate may differ between build environments, so do not assume it can update an already installed copy.

## Signed release build

The release workflow expects these GitHub Actions repository secrets:

- `RELEASE_KEYSTORE_BASE64`: Base64-encoded keystore file
- `RELEASE_STORE_PASSWORD`: keystore password
- `RELEASE_KEY_ALIAS`: key alias
- `RELEASE_KEY_PASSWORD`: private-key password

The keystore must be the correct long-term signing key. For in-place updates, it must match the certificate used by the installed app. Keep the keystore and passwords outside Git and restrict access to them.

The workflow writes the decoded keystore to the runner's temporary directory, runs `gradle assembleRelease --no-daemon`, verifies the APK signature with `apksigner`, prints the APK SHA-256, and uploads the APK as a workflow artifact.

## Verify a downloaded APK

Use Android SDK Build Tools:

```bash
apksigner verify --print-certs app-release.apk
sha256sum app-release.apk
```

Record the signer certificate digest for every release and compare it with the previously installed/released build. A successful Gradle build alone does not prove update compatibility.
