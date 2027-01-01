# Release process | إجراءات الإصدار

## Before changing the version

1. Start from the intended release branch and confirm it is up to date.
2. Review the full diff; do not overwrite unrelated user changes.
3. Keep the M3U/M3U8 editor source unchanged unless the release explicitly includes a playlist-editor change.
4. Update `versionName`, `versionCode`, and `CHANGELOG.md` together.
5. Confirm `applicationId` remains `com.sunplus.editor` unless a deliberate app migration is planned.

## Build and verify

1. Push the reviewed source to `recovery-main` or run the workflow manually.
2. Wait for every GitHub Actions job to finish successfully.
3. Download the APK artifact from that exact workflow run.
4. Verify the APK exists, its version metadata is correct, and `apksigner` reports the expected certificate.
5. Test installation and core file workflows on a test device before public distribution.

A failed workflow is not a release. Do not describe an artifact as ready until these checks pass.

## Publish

1. Create a GitHub Release only from the verified commit and attach the verified APK.
2. Record the APK SHA-256 and concise release notes.
3. If the in-app update service is to offer the release, separately publish the correct version code, version name, and exact APK download URL through the existing service's established administration process.
4. Do not modify Supabase schemas, functions, secrets, or message settings as part of ordinary Android source releases unless a separate task explicitly requires it.

## Android update compatibility

Android requires the signing certificate of an installed package and its update to match. The new `versionCode` must also be greater. If the original signing private key is unavailable, a newly generated key cannot impersonate it. Plan any one-time migration and data backup before uninstalling an existing installation.
