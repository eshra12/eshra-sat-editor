# SAT Studio 6.2.36 | محرر القنوات الفضائية

[العربية](#العربية) · [English](#english)

## العربية

**SAT Studio** تطبيق أندرويد لتحرير ملفات قنوات أجهزة الاستقبال، مع دعم ملفات Sunplus وملفات قوائم التشغيل M3U/M3U8.

### الإصدار 6.2.36
- تحديث رقم الإصدار إلى `6.2.36` ورقم البناء إلى `64`.
- اعتماد الاسم الظاهر المؤقت **SAT Studio** مع الحفاظ على معرّف الحزمة `com.sunplus.editor`.
- الحفاظ على محرري M3U وM3U8 كما هما دون تعديل في هذا الإصدار.
- الإبقاء على نظام فحص التحديثات والرسائل الموجود؛ يعرض التطبيق تحديثًا عندما يرجع الخادم رقم بناء أحدث ورابط APK صالحًا.
- تجهيز بناء Release موقّع من المصدر مباشرة عبر GitHub Actions.

### التحديثات داخل التطبيق
يفحص التطبيق خدمة التحديثات الحالية عند فتح الشاشة الرئيسية، ويقارن `version_code` المثبت بالقيمة المنشورة على الخادم. عند توفر إصدار أحدث يعرض تفاصيله وخيار تنزيل APK، ثم يفتح مثبت أندرويد. يتطلب التثبيت موافقة المستخدم وإذن تثبيت التطبيقات من هذا المصدر عند الحاجة.

لن يظهر الإصدار للمستخدمين بمجرد بناء APK فقط: يجب نشر بيانات الإصدار على خدمة التحديثات الحالية، بما فيها `version_code=64` و`latest_version=6.2.36` و`download_url` الصحيح ورابط ملف APK المنشور. لا تغيّر إعدادات الخادم أو الرسائل من هذا المستودع تلقائيًا.

### البناء والتوقيع

يبني GitHub Actions مباشرة من ملفات المستودع باستخدام Gradle 8.9 وJDK 17. يتطلب بناء Release الأسرار التالية في إعدادات المستودع (Settings → Secrets and variables → Actions):

- `RELEASE_KEYSTORE_BASE64`
- `RELEASE_STORE_PASSWORD`
- `RELEASE_KEY_ALIAS`
- `RELEASE_KEY_PASSWORD`

يجب أن تكون هذه القيم من **نفس ملف keystore وشهادة التوقيع المستخدمة في النسخة المثبتة** حتى يقبل أندرويد التحديث فوقها. لا ترفع ملف keystore إلى Git ولا ترسل كلمات المرور أو محتوى المفتاح في المحادثة. إذا لم يعد المفتاح القديم متاحًا، لا يمكن استنتاج المفتاح الخاص من APK؛ وقد يتطلب الانتقال إلى مفتاح جديد إزالة النسخة القديمة، لذلك لا تفعل ذلك قبل وضع خطة لحفظ بيانات التطبيق.

### المتطلبات
- Android 7.0 (API 24) أو أحدث.
- JDK 17 للبناء.
- Gradle 8.9.

## English

SAT Studio is an Android satellite-channel editor with Sunplus receiver-file and M3U/M3U8 playlist support.

### Version 6.2.36
- Bumped `versionName` to `6.2.36` and `versionCode` to `64`.
- Temporarily renamed the visible app label to **SAT Studio** while preserving package ID `com.sunplus.editor`.
- Kept the M3U and M3U8 editors unchanged in this release.
- Retained the existing update/message service integration. The app offers an update when the server reports a newer version code and a valid APK URL.
- Configured direct-source signed Release builds through GitHub Actions.

### In-app updates
The app checks the existing update service from the home screen, compares the published `version_code` with the installed one, downloads the APK, and opens Android's package installer. Android still requires user confirmation and, when applicable, permission to install unknown apps.

Building an APK does not publish update metadata. Publish `version_code=64`, `latest_version=6.2.36`, and the correct `download_url` to the existing update backend after the APK is built and verified.

### Signing
GitHub Actions requires `RELEASE_KEYSTORE_BASE64`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, and `RELEASE_KEY_PASSWORD` repository Actions secrets. For in-place updates, every APK must use the exact signing certificate of the installed app. Never commit the keystore or expose its passwords. If the original private key is lost, it cannot be recovered from an APK.

### Build requirements
- Android 7.0 (API 24) or newer.
- JDK 17 and Gradle 8.9.
