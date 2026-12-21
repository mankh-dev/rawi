# الراوي — مشروع أندرويد (Kotlin + Jetpack Compose)

## ⚠️ اقرأ ده الأول: حالة التحقق (بصراحة)
| الجزء | الحالة |
|---|---|
| نواة المنطق `core/Core.kt` (التحقق من `.rawi`، الاستيراد المتدفق، sha256، الصفحات، المزامنة، قواعد الاسم) | ✅ **اتجمّعت واتختبرت فعليًا: 39 من 39** (`tools/run_core_tests.sh`) |
| الموارد: 149 نص × 5 لغات، XML سليم، كل `R.string`/`R.font` المستخدمة موجودة | ✅ فُحصت آليًا (`tools/check.py`) |
| كود الواجهة (Compose) والصوت والشبكة | ⚠️ **مكتوب بالكامل لكن لم يُجمَّع ولم يُشغَّل** — بيئتي مفيهاش وصول لـ Google/Maven، فمقدرتش أبني APK |
| اختبار الأزرار على جهاز | ❌ **لم يحصل**. القائمة الجاهزة في `TEST-CHECKLIST.md` |

أول بناء ممكن يطلّع أخطاء تجميع صغيرة (import ناقص، توقيع دالة). متوقعة ومش مخفية.

## البناء
1. ارفع المجلد على GitHub ← تبويب Actions ← **Build APK** ← حمّل `rawi-debug-apk`. (مجاني، ومفيش حاجة تتثبّت عندك.)
2. أو Android Studio (Ladybug+): Open ← Sync ← Run.

لو البناء فشل: ابعت نص الخطأ وأصلحه في جولة واحدة.

## إعدادات بيضبطها المالك (`gradle.properties`)
فاضية = الميزة مخفية (مفيش زرار بلا وظيفة).
`rawi.updateUrl` (رابط version.json) · `rawi.supportUrl` · `rawi.feedbackEmail` · `rawi.appLink`
`rawi.catalogUrl` مضبوط على `https://narrator-dl.pages.dev/books.json` (من كلامك السابق).

`version.json` المتوقع: `{"versionCode":2,"versionName":"1.1.0","features":"...","apk_url":"https://..."}`

## قرارات اتخذتها وتحتاج موافقتك
1. **الكتالوج:** مخطط `books.json` مش معروف لي، فالقارئ متسامح (يقبل مصفوفة أو `{books:[...]}` وأسماء حقول بديلة: `url|download|file`، `cover|image`، `verified|approved`...). لو شكله مختلف عدّل `Catalog.parse` في `Net.kt`.
2. **Lottie:** استبدلته بعلامة صح مرسومة بالكانفس (400ms) — نفس الأثر بدون ملف خارجي ومن غير مشكلة ترخيص.
3. **«قفل شاشة القراءة»:** فسّرتها = منع تدوير الشاشة.
4. **«اقرأ/استمع»:** الاتنين يفتحوا القارئ؛ «استمع» يشغّل الصوت تلقائيًا.
5. **PDF:** الاستخراج بـ PDFBox-Android. النص العربي من بعض الـ PDF بيطلع بترتيب بصري أو غير موصول؛ للعربي الأفضل `.rawi`.
6. **أزرار الصوت:** بنستهلك الضغطة في `onKeyDown` فمؤشر النظام مش المفروض يظهر، ونعرض مؤشر التطبيق. *(غير مجرَّب على جهاز.)*
7. `minSdk 26` (أندرويد 8+).
8. الأرقام بالإنجليزية (0-9) في كل اللغات، والواجهة لا تستخدم `%d` (نستخدم `%s` بنص جاهز).

## الهيكل
`core/Core.kt` منطق صرف بدون أندرويد · `Data.kt` الحالة والحفظ (state.json) · `Importer.kt` · `Audio.kt` (ExoPlayer + MediaSessionService) · `Net.kt` (كتالوج/تحديث) · `Theme.kt` · الشاشات: `Welcome, Library, Ready, Add, Details, Reader, Quotes, Settings, Share` · `ConversionPrompt.kt` · `tools/gen_strings.py` (مصدر الترجمات).
