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
