# دليل نشر تطبيق «ماسح PDF الذكي» (Smart PDF Scanner) على Google Play

جميع ملفات المتجر جاهزة ومفحوصة بالكامل داخل مجلد `play-store-assets/`:

| الملف | المواصفات | الاستخدام في Play Console |
|---|---|---|
| `smart-pdf-play-1.1.0.aab` | `3.8 MB` · `targetSdk 36` · `minSdk 26` · `16 KB` متوافق · بدون `INTERNET` | **الإنتاج / الاختبار المغلق (App Bundle)** |
| `icon-512x512.png` | `512 × 512` PNG | **أيقونة التطبيق (App icon)** |
| `feature-graphic-1024x500.png` | `1024 × 500` PNG | **الصورة المميزة (Feature graphic)** |
| `screenshot-1-docs.png` .. `screenshot-4-settings.png` | `1080 × 1920` PNG (4 لقطات عربية) | **لقطات شاشة الهاتف (Phone screenshots)** |

## بيانات البناء والتحقق
- **معرّف الحزمة (Application ID):** `com.alihafezapps.smartpdf`
- **الإصدار:** `1.1.0` (`versionCode = 2`)
- **بصمة ملف AAB (SHA-256):** `de31b03f7e760716e9b3846b9b103d4be55471fd20702ad8abf6e3b9e7a99040`
- **بصمة شهادة التوقيع (SHA-256):** `549643e5bfe905b069308178311ca20bca46a0f32c694e25ffa3c888e67d690f`
- **الصلاحيات في نسخة Google Play:** فقط `USE_BIOMETRIC` (لقفل الخزنة بالبصمة اختياريًا) — **لا توجد صلاحية `INTERNET` ولا حتى صلاحية `CAMERA` مباشرة** (يعتمد على كاميرا النظام الآمنة عبر `FileProvider`).

---

## النصوص الجاهزة للنسخ واللصق في Google Play Console

### العربية (اللغة الافتراضية — `ar`)
- **اسم التطبيق (30 حرفًا كحد أقصى):**
  `ماسح PDF الذكي: مسح المستندات`
- **الوصف المختصر (80 حرفًا كحد أقصى):**
  `مسح ذكي وتحديد تلقائي للمستندات، توقيع حر، وهوية وجهين — 100% بدون إنترنت`
- **الوصف الكامل:**
  ```
  «ماسح PDF الذكي» يحوّل هاتفك إلى ماسح ضوئي سريع وآمن للمستندات والهويات والفواتير — مجاني 100%، بدون إعلانات مزعجة، بدون أي علامات مائية إجبارية، ويعمل بالكامل بدون إنترنت لتبقى ملفاتك على جهازك فقط.

  أهم المميزات:
  • تحديد تلقائي ذكي لحواف المستند وتصحيح الميلان بالمنظور الرباعي (4 زوايا قابلة للسحب مثل Adobe Scan) مع المسح المتتابع السريع (+ صفحة تالية).
  • تصوير المستندات بالكاميرا أو استيراد عدة صور من المعرض دفعة واحدة وتحويلها لملف PDF واضح ومنظّم.
  • 5 فلاتر تحسين ذكية للورق والنصوص: أصلي، سحري ذكي، وثيقة أبيض وأسود، رمادي نقي، وتفتيح الورق.
  • وضع بطاقة الهوية والجواز (وجهين في صفحة A4 واحدة جاهزة للطباعة).
  • استيراد وتعديل ملفات PDF الموجودة: إعادة ترتيب الصفحات، التدوير، ضبط الزوايا، ضغط الحجم، ودمج عدة مستندات في ملف واحد.
  • توقيع يدوي حر باللمس: اسحب توقيعك وضعه في أي مكان على الصفحة وعدّل حجمه بحرية + إضافة علامة مائية اختيارية (مثل «نسخة للمراجعة»).
  • خيارات مقاس الصفحة (A4 / Letter / تلقائي) وجودة الضغط، مع مشاركة فورية لواتساب والبريد أو تصدير الصفحة كصورة JPG.
  • مجلدات منظّمة ومفضلة + خزنة أمان اختيارية برقم سري PIN مشفّر والبصمة/الوجه ومنع لقطات الشاشة (FLAG_SECURE) وتنظيف تلقائي للكاش.
  • دعم كامل للعربية (RTL) والإنجليزية (LTR) مع الوضع الليلي والنهاري.
  ```

### English (`en-US`)
- **App name:** `Smart PDF Scanner: Offline`
- **Short description:** `Auto-detect doc edges, free-drag signature & 2-in-1 ID PDF — 100% offline`
- **Full description:**
  ```
  Smart PDF Scanner turns your Android phone into a fast, 100% offline document scanner and PDF toolbox — completely free with zero ads, zero forced watermarks, and zero internet permission so your sensitive documents never leave your device.

  Key Features:
  • Automatic document edge detection & 4-corner perspective correction (Adobe Scan style) with draggable corners and fast "+ Next Page" batch scanning.
  • Scan with your camera or batch-import multiple gallery photos into a crisp multi-page PDF.
  • 5 document enhancement filters: Original, Magic Color, Crisp B&W Document, Clean Grayscale, and Lighten.
  • 2-in-1 ID Card / Passport mode: combine front & back onto one printable A4 page automatically.
  • Import & edit existing PDFs: reorder, rotate, straighten corners, compress file size, and merge multiple documents into one PDF.
  • Free-drag handwritten signature pad: drag your signature anywhere on the page and resize it freely + optional custom diagonal watermark.
  • Choose page size (A4 / Letter / Auto Fit) and quality, then save or share instantly via WhatsApp, Email, or JPG.
  • Smart folders, favorites, automatic temp-cache hygiene, and optional Biometric/PIN vault lock (salted PBKDF2 + FLAG_SECURE).
  • Full Arabic (RTL) & English (LTR) support with Dark and Light themes.
  ```

---

## إجابات نماذج Play Console (جاهزة)
- **الفئة (Category):** `Productivity` (الإنتاجية)
- **سياسة الخصوصية (Privacy Policy URL):** `https://alihafezapps.com/privacy.html`
- **البريد الإلكتروني للتواصل:** `alihafez@muse.ai`
- **الموقع الإلكتروني:** `https://alihafezapps.com/apps/smart-pdf.html`
- **أمان البيانات (Data Safety):**
  - هل يجمع التطبيق أو يشارك أي بيانات مستخدمين؟ **لا (No)** — نسخة Google Play لا تحتوي حتى على صلاحية الإنترنت، وجميع المستندات محفوظة محليًا على الجهاز فقط.
- **الإعلانات (Ads):** **لا، تطبيقي لا يحتوي على إعلانات (No, my app does not contain ads)**.
- **الوصول للتطبيق (App Access):** جميع الوظائف متاحة بدون قيود خاصة أو حسابات دخول.
- **تصنيف المحتوى (Content Rating):** مناسب لجميع الأعمار (`Everyone` / `PEGI 3`).
- **الجمهور المستهدف (Target Audience):** `18 and over` (أو `13+`).
