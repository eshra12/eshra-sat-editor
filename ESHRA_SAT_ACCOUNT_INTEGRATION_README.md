# ESHRA SAT PRO — Account-linked subscription integration (v6.2.27)

This bundle extends the v6.2.25 source and the v6.2.26 account-auth UI checkpoint.

## Included changes
- Supabase Auth signup, email/password sign-in, password recovery, and sign-out in the Android account screen.
- Auth session validation and refresh-token refresh support.
- When signed in, app device registration and subscription check call authenticated Edge Function actions `account_register_device` and `account_check_subscription`.
- Account-device binding in `eshra_account_devices`; active subscription lookup uses `user_id` in `eshra_account_subscriptions`.
- Existing 14-day device trial is preserved by also registering/updating the legacy `devices` row.
- Account-authenticated messages can receive subscriber-target messages.
- Admin Edge Function actions added: `admin_create_account_subscription`, `admin_account_subscriptions`, `admin_account_devices`, `admin_revoke_account_device`, and `admin_revoke_account_subscription`.
- Account subscription creation parameters: `user_id`, `duration_days`, optional `max_devices` (1–100), optional `plan_name`.

## Supabase deployment
Target project: `ouwrwhuuzzqwlapsgghr` (URL `https://ouwrwhuuzzqwlapsgghr.supabase.co`).

1. The additive SQL migration `ESHRA_SAT_ACCOUNT_SYSTEM_MIGRATION.sql` is included for reference. User reported running it successfully already; do not run it again unless tables are missing.
2. Deploy the Edge Function from the directory containing `supabase/functions/eshra-api` using Supabase CLI authenticated to the selected project:
   `supabase link --project-ref ouwrwhuuzzqwlapsgghr`
   `supabase functions deploy eshra-api --project-ref ouwrwhuuzzqwlapsgghr`
3. Confirm the Edge Function environment has `SUPABASE_URL`, `SUPABASE_SERVICE_ROLE_KEY`, and `SUPABASE_ANON_KEY` configured. Never place service role key in the APK or Git.
4. Existing admin UI must call the added admin actions with an admin JWT. These server actions are implemented here; a visual admin dashboard page was not included in the provided Android source ZIP.

## Account subscription admin API payload example
`{ "action":"admin_create_account_subscription", "user_id":"<auth.users UUID>", "duration_days":30, "max_devices":2, "plan_name":"شهري" }`
Requires the same valid admin bearer JWT and active admin record as the current admin API.

## Validation status
- TypeScript syntax transpilation check is included in the completion notes; this is not equivalent to a Deno type check or live Supabase integration test.
- Android Gradle build / APK was not run in this environment (the uploaded source has no Gradle wrapper and this runtime has no Android SDK configured).
- Live Edge Function deployment and end-to-end auth/subscription verification were not performed. Deploy first, then verify with test account and admin dashboard.
