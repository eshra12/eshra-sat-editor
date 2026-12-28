# ESHRA SAT PRO integration notes

- App version bumped to 6.2.21 (versionCode 50).
- Added `EshraSubscriptionApi.kt` using the ESHRA-SAT-PRO Supabase Edge Function `eshra-api`.
- Launcher checks registration and subscription status at startup. Trial and subscribed/active devices can continue; unregistered, expired, blocked, disabled, and network failure states open the modern Arabic subscription/access screen.
- Added account/subscription shortcut on the Home screen.
- Subscription screen shows/copies the Android Device ID so the administrator can assign a subscription to that device from the admin panel.
- Startup also checks messages and app updates where the API returns the expected fields.
- No activation-code redemption UI was added because the ESHRA-SAT-PRO schema and API contract shared for this project do not include an activation_codes table or public redeem-code action. Admin assignment by Device ID is supported by the described admin flow.
- The Android APK only contains the Supabase publishable key. Never embed a service-role key in the app.
