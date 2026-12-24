# ESHRA SAT v5.9.5 — Licensing + Owner Controls integration

This source adds a client integration for the existing Supabase Edge Function `eshra-api`.

## Included
- Stable per-installation ID stored in app-private preferences.
- Registration + status check before the editor home screen is shown.
- 14-day trial / active subscription gate driven by the server response.
- Activation-code redemption screen.
- Owner pairing from the app using `OWNER_SETUP_SECRET` (entered locally; never embedded in the APK).
- Owner tools: list devices, create/disable codes, change device status, renew, send messages, and update settings.
- Forced minimum-version gate based on the server settings.
- Version metadata corrected to 5.9.5 (versionCode 31).
- Android backup disabled to reduce the chance of copying the local owner token through backup.

## Backend requirements
- Deploy the `eshra-api` Edge Function and keep `SUPABASE_SERVICE_ROLE_KEY` and `OWNER_SETUP_SECRET` only in Supabase Edge Function Secrets.
- Keep the `owner_device` id=1 placeholder row with `owner_token_hash IS NULL` before first pairing.
- The first pairing must be performed on the intended owner tablet. The app stores the returned `owner_token` locally; it is not shown in the UI.
- Do not use the test device ID `ESHRA-TEST-DEVICE-001` for owner pairing.

## Important security limitations
- The installation ID is a random UUID stored in app-private preferences, not hardware-backed attestation. Clearing app data/reinstalling may create a new ID. Do not treat this alone as anti-cloning or tamper-proof identity.
- The client must never contain a Supabase service-role key. The only client credentials are the public Edge Function endpoint and the owner token returned after pairing.
- The admin UI assumes the request field names and action names already implemented by the deployed `eshra-api`. Test each action against the deployed function before production release.
- The admin token is held in app-private SharedPreferences. Android backup is disabled, but a rooted/compromised device can still expose local app data.

## Build
Use Android Gradle Plugin and Kotlin versions configured by the project environment, JDK 17, and run:

```bash
gradle assembleDebug --no-daemon
```

The build was not run in the editing environment because Gradle is not installed there. Run the GitHub Actions workflow or build locally before installing this APK.
