# ESHRA SAT — subscription persistence and glass message center review

## Changes in this source package
- Replaced `MessagesUpdatesActivity.kt` with a modern dark glassmorphism UI: gradient hero, outlined translucent-style cards, badges for mandatory messages, update state, responsive padding, reload state, and safer failure feedback.
- Updated legacy `EshraLicenseClient` app metadata to version name `6.2.25` / version code `53` to avoid stale version reports if this legacy client is used.

## Subscription persistence (important distinction)
The active launcher/subscription path in this archive uses `EshraSubscriptionApi` and sends `Settings.Secure.ANDROID_ID` as `device_id`. The server is authoritative for subscription state. On most Android devices, Android ID remains stable across uninstall/reinstall when the same signing key, Android user/profile, and device are retained; therefore a device-assigned subscription can usually be restored after reinstall. This is not equivalent to a verified user account and is not a guarantee across factory reset, profile changes, or signing identity changes.

The app's locally stored name/phone profile is not a verified account (there is no OTP/login identity flow in this source). Do not claim cross-device or factory-reset recovery until a server-backed account identity and verified recovery method are implemented. A secure account-recovery feature requires backend schema/API changes and a trusted OTP/auth provider or another verified identity proof.

## Security review notes
- Never embed Supabase service-role secrets in the APK; Edge Function secrets only.
- The archive contains two license/subscription client configurations pointing at different Supabase projects. Confirm which deployed project is authoritative before changing server tables/functions; changing either backend blindly could strand existing licenses.
- Device IDs sent by the client are not proof against a modified APK or rooted device. Server-side validation, rate limiting, atomic redemption, audit logs, and least-privilege database policies are required. This package does not pretend to complete those backend controls.
- Keep applicationId `com.sunplus.editor` and the existing release signing key unchanged for in-place updates.

## Verification
Source edits were made, but an Android Gradle build was not run in this environment. GitHub Actions build success must be checked after upload.
