# ESHRA SAT v6.2.11 — Glass Dialogs & Group Bars

Release changes: v6.2.11 (versionCode 43), based on v6.2.10 Modern Glass Edit Dialog.

- Applied a shared Material dialog overlay with rounded 24dp dialog surfaces and modern cyan actions, so common selection, confirmation, input, and informational dialogs inherit a consistent glass-inspired look.
- Refined the Sunplus multi-channel selection bottom bar with a cool glass gradient, outlined surface, and coordinated gradient action buttons.
- Refined the M3U group-move bar with a matching glass gradient and border in both light and dark palettes.
- Preserved channel operations and existing editor logic; no feature removals intended.

Verification: ZIP integrity and resource XML parsing are checked. Full Android Gradle compilation has not been confirmed; verify the GitHub Actions build before installing.


## نقل الأقمار بين ملفات DB15

أضيفت أداة «نقل أقمار من ملف آخر» داخل مركز الأدوات. تختار ملف المصدر ثم الأقمار المراد دمجها، وتعرض معاينة بعدد القنوات. الدمج يعيد بناء جداول الأقمار والترددات والقنوات مع تحديث فهارس الربط، ويجري داخل الملف المفتوح بالذاكرة؛ استخدم زر الحفظ لتصدير BIN الناتج. اختلاف حجم سجل القنوات بين الملفين يؤدي إلى رفض الدمج حفاظًا على الملف.


## v6.2.18 UI and selection update
- Redesigned first-run profile dialog and welcome confirmation.
- Bulk tools now apply to selected channels, or all editable channels when none are selected; sorting preserves unselected channel positions.
- Increased tool label size and refreshed satellite spinner rows.
- Channel rows use tap/check controls; no long-press listener is registered in the channel adapter.

## Supabase licensing integration (v6.2.20)

The Android launcher now calls the `eshra-api` Supabase Edge Function for device registration, trial/license status, activation-code redemption, forced-update checks, and admin message retrieval. The APK intentionally does **not** contain the service-role key.

### Required deployment/configuration
1. In `app/src/main/java/com/sunplus/editor/EshraLicenseClient.kt`, the project publishable key has already been inserted in `EshraLicenseClient.kt`.
2. Deploy `supabase/functions/eshra-api/index.ts` to the existing Supabase project (`qiguhzwpjoytcpjcgjui`) as function `eshra-api`.
3. Set Edge Function secrets `SUPABASE_URL` and `SUPABASE_SERVICE_ROLE_KEY` (and optionally `ESHRA_TRIAL_DAYS`, default 7). Keep service-role key server-side only.
4. Ensure the already-created `ESHRA_SAT_SUPABASE_SETUP.sql` schema is applied and admin-generated activation codes store `code_hash` as SHA-256 of the uppercase code.
5. Build and test with network access: install, register a fresh device, check trial, redeem a valid unused code, verify admin message and force-update configuration.

The app integration is staged, but deployment and end-to-end verification require the anon key and Edge Function deployment in the Supabase project.
