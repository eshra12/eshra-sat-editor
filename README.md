<div align="center">

# SAT Studio
### محرّر القنوات الفضائية وقوائم IPTV

**Android application for editing Sunplus receiver channel databases and M3U/M3U8 playlists.**

[العربية](#العربية) · [English](#english) · [الإصدارات](https://github.com/eshra12/eshra-sat-editor/releases) · [الإبلاغ عن مشكلة](https://github.com/eshra12/eshra-sat-editor/issues)

![Android](https://img.shields.io/badge/Android-7.0%2B-3DDC84?logo=android&logoColor=white)
![Version](https://img.shields.io/badge/version-6.2.37-3157A5)
![Version Code](https://img.shields.io/badge/versionCode-65-64748B)
![Package](https://img.shields.io/badge/package-com.sunplus.editor-64748B)
![Build](https://img.shields.io/badge/build-GitHub%20Actions-2088FF?logo=githubactions&logoColor=white)

</div>

---

## العربية

**SAT Studio** تطبيق أندرويد لتحرير ملفات القنوات الفضائية وقوائم تشغيل IPTV من واجهة واحدة. يضم محررًا لملفات أجهزة Sunplus بصيغة DB15، ومحررًا مستقلًا لقوائم M3U وM3U8.

### ما الذي يقدمه التطبيق؟

#### محرر Sunplus — DB15
- فتح ملفات إعدادات القنوات المتوافقة بصيغ BIN وABS.
- عرض قنوات التلفزيون والراديو وتنظيمها حسب القمر.
- تعديل أسماء القنوات وتحسين عرض النص العربي.
- نقل القنوات وإعادة ترتيبها، مع أدوات للترتيب والتنظيف.
- إدارة أسماء الأقمار وبعض عمليات الدمج بين قواعد DB15.
- مراجعة بنية الملف وإعادة قراءته برمجيًا قبل الحفظ لتقليل مخاطر تلف الملف.

> **حدود التوافق:** دعم التحرير الفعلي في هذا الإصدار موجّه إلى Sunplus DB15. واجهة التطبيق تذكر DB15S، لكن تحرير تخطيط DB15S غير مفعّل حاليًا لتجنب حفظ ملف غير مدعوم. لا تفترض توافق الملف مع كل موديلات الرسيفر قبل اختباره على الجهاز نفسه.

#### محرر IPTV — M3U / M3U8
- فتح ملفات قوائم التشغيل M3U وM3U8.
- إضافة القنوات وتعديل أسمائها وروابطها.
- تحديد قنوات متعددة ونقلها جماعيًا.
- فتح ملفات القوائم من مدير الملفات عبر Android عند توفر نوع الملف أو امتداده المدعوم.

محرر M3U/M3U8 مستقل عن محرك Sunplus ولا يغيّر ملفات DB15.

#### الرسائل والتحديثات
- فحص رسائل الإدارة وتوفر إصدار أحدث من خلال خدمة التطبيق الحالية.
- تنزيل ملف APK وفتح مثبت Android لإكمال التثبيت بموافقة المستخدم.
- قد يتطلب Android السماح بالتثبيت من مصدر التطبيق.

### معلومات الإصدار

| العنصر | القيمة |
|---|---|
| اسم التطبيق | SAT Studio – محرر القنوات |
| الإصدار | `6.2.37` |
| رقم البناء | `64` |
| معرّف الحزمة | `com.sunplus.editor` |
| أقل إصدار Android | Android 7.0 (API 24) |
| compileSdk / targetSdk | 34 / 34 |
| فرع التطوير المستخدم | `recovery-main` |

### التثبيت والتحديث

- ثبّت APK من مصدر موثوق تملكه أو من صفحة الإصدارات الرسمية للمستودع.
- لتثبيت إصدار فوق إصدار سابق، يجب أن يحمل الاثنان **شهادة التوقيع نفسها** وأن يكون `versionCode` الجديد أعلى.
- تغيير الاسم أو رقم الإصدار لا يتجاوز شرط تطابق التوقيع. لا تحذف النسخة القديمة قبل التأكد من خطة حفظ بياناتها إذا كانت شهادة الإصدار الجديد مختلفة.
- بناء APK وحده لا ينشر تحديثًا داخل التطبيق. يلزم نشر بيانات الإصدار ورابط APK في خدمة التحديثات الحالية بشكل منفصل.

### البناء من المصدر

المشروع يستخدم Android Gradle Plugin `8.2.2` وKotlin `1.9.22`، مع Gradle `8.9` وJDK `17` في GitHub Actions. راجع [دليل البناء](docs/BUILDING.md) و[إجراءات الإصدار](docs/RELEASE_PROCESS.md).

### بنية المشروع

```text
app/src/main/java/com/sunplus/editor/
├── HomeActivity.kt              # الشاشة الرئيسية والتنقل وفحص الحالة
├── MainActivity.kt              # واجهة تحرير Sunplus DB15
├── SunplusCodec.kt              # قراءة/تعديل/تحقق بنية DB15
├── ArabicShaper.kt              # معالجة وعرض النص العربي
├── ChannelAdapter.kt            # عرض القنوات
├── M3uEditorActivity.kt         # واجهة تحرير M3U/M3U8
├── M3uEngine.kt                 # محرك قوائم التشغيل
├── EshraPublicServiceApi.kt     # الاتصال بخدمة الرسائل والتحديثات
├── MessagesUpdatesActivity.kt   # شاشة الرسائل والتحديثات
└── UpdateInstaller.kt           # تنزيل APK وفتح مثبت Android
```

### الخصوصية والأمان

- لا تضع مفاتيح التوقيع أو كلمات المرور أو رموز الوصول داخل المستودع.
- لا ترفع ملفات قواعد قنوات شخصية أو ملفات إعدادات رسيفر تحتوي بيانات خاصة إلى Issues.
- خدمة الرسائل والتحديثات الحالية منفصلة عن ملفات التطبيق؛ لا تغيّر إعداداتها لمجرد بناء إصدار جديد.
- راجع [سياسة الإبلاغ الأمني](SECURITY.md) قبل إرسال تفاصيل ثغرة.

### الدعم والمساهمة

استخدم [Issues](https://github.com/eshra12/eshra-sat-editor/issues) لبلاغات الأخطاء والاقتراحات، وأرفق خطوات إعادة المشكلة وسجلًا منقحًا من أي بيانات خاصة. راجع [CONTRIBUTING.md](CONTRIBUTING.md) قبل إرسال تغييرات.

---

## English

**SAT Studio** is an Android application for editing satellite receiver channel files and IPTV playlists. It provides a Sunplus DB15 editor alongside a separate M3U/M3U8 playlist editor.

### Features

**Sunplus DB15 editor**
- Opens supported receiver channel databases in BIN and ABS files.
- Displays TV and radio channels and supports satellite-based filtering.
- Edits channel names and improves Arabic text presentation.
- Provides channel moving, reordering, sorting, and cleanup tools.
- Supports satellite-name management and selected DB15 merge operations.
- Performs structural checks and a programmatic re-read before saving to reduce the risk of writing a malformed file.

> **Compatibility note:** Editing is currently enabled for Sunplus DB15. DB15S editing is not enabled in the current UI because its layout is not supported for safe writes. Compatibility with every receiver model is not guaranteed; validate output on the target receiver.

**M3U / M3U8 playlist editor**
- Opens M3U and M3U8 playlists.
- Adds channels and edits channel names and stream URLs.
- Supports selecting and moving multiple playlist entries.
- Can receive supported playlist files from Android file managers.

The playlist editor is separate from the Sunplus database engine and does not modify DB15 files.

**Messages and updates**
- Checks the existing application service for admin messages and newer releases.
- Downloads an APK and opens Android's package installer.
- Android user confirmation and permission to install unknown apps may be required.

### Release information

| Field | Value |
|---|---|
| App name | SAT Studio – محرر القنوات |
| Version | `6.2.37` |
| Version code | `64` |
| Application ID | `com.sunplus.editor` |
| Minimum Android | Android 7.0 (API 24) |
| compileSdk / targetSdk | 34 / 34 |
| Development branch | `recovery-main` |

### Install and update

- Install APKs only from a trusted source or the repository's official Releases page.
- An in-place Android update requires the old and new APKs to be signed by the **same certificate**, and the new `versionCode` must be higher.
- A version/name change does not bypass Android signature verification. Do not uninstall an existing installation until its data is backed up and the signing situation is understood.
- Building an APK does not publish in-app update metadata. The current update service must separately be given the new version information and correct APK URL.

### Build from source

The project uses Android Gradle Plugin `8.2.2`, Kotlin `1.9.22`, Gradle `8.9`, and JDK `17` in GitHub Actions. See the [build guide](docs/BUILDING.md) and [release process](docs/RELEASE_PROCESS.md).

### Project structure

```text
app/src/main/java/com/sunplus/editor/
├── HomeActivity.kt              # Home, navigation, status checks
├── MainActivity.kt              # Sunplus DB15 editor UI
├── SunplusCodec.kt              # DB15 parsing, editing, validation
├── ArabicShaper.kt              # Arabic text handling
├── ChannelAdapter.kt            # Channel list adapter
├── M3uEditorActivity.kt         # M3U/M3U8 editor UI
├── M3uEngine.kt                 # Playlist parsing and writing
├── EshraPublicServiceApi.kt     # Existing messages/update service client
├── MessagesUpdatesActivity.kt   # Messages and updates screen
└── UpdateInstaller.kt           # APK download and Android installer handoff
```

### Security and contributions

Never commit signing keys, passwords, access tokens, or private receiver files. Use GitHub Issues for reproducible bug reports and feature requests, after removing personal data from logs. Read [SECURITY.md](SECURITY.md) for responsible vulnerability reporting and [CONTRIBUTING.md](CONTRIBUTING.md) before proposing changes.

---

<div align="center">

Maintained in the [eshra12/eshra-sat-editor](https://github.com/eshra12/eshra-sat-editor) repository.

</div>
