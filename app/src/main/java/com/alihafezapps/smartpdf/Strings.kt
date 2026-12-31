package com.alihafezapps.smartpdf

class SmartPdfStrings(val en: Boolean) {
    val appName = if (en) "Smart PDF Scanner" else "ماسح PDF الذكي"
    val appSub = if (en) "Offline Document Scanner & PDF Tools" else "مسح المستندات وأدوات PDF بدون إنترنت"

    // Tabs
    val tabDocs = if (en) "Documents" else "المستندات"
    val tabTools = if (en) "PDF Tools" else "أدوات PDF"
    val tabSettings = if (en) "Settings" else "الإعدادات"

    // Home / Quick Actions
    val scanCamera = if (en) "Scan Camera" else "تصوير بالكاميرا"
    val importImages = if (en) "Images → PDF" else "صور ← PDF"
    val importPdf = if (en) "Import PDF" else "استيراد PDF"
    val idCard2in1 = if (en) "ID Card (2-in-1)" else "بطاقة هوية (وجهين)"
    val mergePdfs = if (en) "Merge Docs" else "دمج مستندين"
    val signaturePad = if (en) "My Signature" else "توقيعي اليدوي"

    val searchHint = if (en) "Search documents…" else "ابحث في المستندات…"
    val filterAll = if (en) "All" else "الكل"
    val starredOnly = if (en) "Starred" else "المفضلة"
    val addFolder = if (en) "+ Folder" else "+ مجلد"
    val folderNameLabel = if (en) "Folder name" else "اسم المجلد الجديد"
    val docsCount = { n: Int -> if (en) "$n docs" else "$n مستند" }
    val pagesCount = { n: Int -> if (en) "$n pages" else if (n == 1) "صفحة واحدة" else "$n صفحات" }
    val emptyDocs = if (en) "No scanned documents yet.\nTap the camera button or import photos/PDFs to create your first crisp PDF!"
        else "لا توجد مستندات ممسوحة بعد.\nاضغط زر الكاميرا أو استورد صورًا أو ملف PDF لإنشاء أول مستند احترافي!"

    // Document Editor
    val back = if (en) "Back" else "رجوع"
    val addPageCamera = if (en) "Add Camera" else "+ كاميرا"
    val addPageGallery = if (en) "Add Photos" else "+ صور"
    val sharePdf = if (en) "Share PDF" else "مشاركة PDF"
    val savePdf = if (en) "Save PDF" else "حفظ PDF"
    val shareJpg = if (en) "Share Page JPG" else "مشاركة الصفحة كصورة"
    val renameDoc = if (en) "Rename Document" else "إعادة تسمية المستند"
    val docTitleLabel = if (en) "Document name" else "اسم المستند"
    val folderLabel = if (en) "Folder" else "المجلد"
    val pageSizeLabel = if (en) "Page size" else "مقاس الصفحة"
    val qualityLabel = if (en) "Quality & Size" else "الجودة والحجم"
    val watermarkLabel = if (en) "Watermark (optional)" else "علامة مائية (اختياري)"
    val watermarkHint = if (en) "e.g. Copy Only / Confidential" else "مثل: نسخة للمراجعة / سري"
    val pdfSettingsTitle = if (en) "PDF Export Settings" else "إعدادات ملف PDF"
    val applyFilterAll = if (en) "Apply filter to all pages" else "تطبيق الفلتر على كل الصفحات"
    val rotate90 = if (en) "Rotate" else "تدوير"
    val cropBtn = if (en) "Crop" else "قص الحواف"
    val resetCrop = if (en) "Reset" else "إعادة ضبط"
    val signPage = if (en) "Signature" else "توقيع"
    val signPosLabel = if (en) "Signature position" else "مكان التوقيع"
    val moveLeft = if (en) "Move Up" else "تقديم"
    val moveRight = if (en) "Move Down" else "تأخير"
    val deletePage = if (en) "Delete Page" else "حذف الصفحة"
    val pageOf = { cur: Int, total: Int -> if (en) "Page $cur / $total" else "صفحة $cur من $total" }
    val needSignatureFirst = if (en) "Draw your signature first in Signature Pad" else "ارسم توقيعك أولاً في لوحة التوقيع اليدوي"

    // Crop dialog
    val cropTitle = if (en) "Adjust Page Crop" else "قص وضبط حواف الصفحة"
    val cropLeft = if (en) "Left margin" else "الحد الأيسر"
    val cropRight = if (en) "Right margin" else "الحد الأيمن"
    val cropTop = if (en) "Top margin" else "الحد العلوي"
    val cropBottom = if (en) "Bottom margin" else "الحد السفلي"

    // ID Card 2-in-1
    val idCardTitle = if (en) "ID Card / Passport (2-in-1)" else "مسح بطاقة الهوية (وجهين في صفحة)"
    val idCardSub = if (en) "Capture or pick Front & Back sides — placed cleanly on one printable A4 page."
        else "صوّر أو اختر الوجه الأمامي والخلفي للبطاقة ليتم دمجهما بوضوح في صفحة A4 واحدة جاهزة للطباعة."
    val frontSide = if (en) "Front Side" else "الوجه الأمامي"
    val backSide = if (en) "Back Side" else "الوجه الخلفي"
    val pickedOk = if (en) "Ready ✓" else "جاهز ✓"
    val createIdDoc = if (en) "Combine to A4 PDF" else "دمج في صفحة A4"

    // Merge Docs
    val mergeTitle = if (en) "Merge Documents into 1 PDF" else "دمج مستندات في ملف PDF واحد"
    val mergeHint = if (en) "Select 2 or more documents to combine all their pages." else "اختر مستندَين أو أكثر لدمج جميع صفحاتها في مستند واحد."
    val mergeAction = if (en) "Merge Selected" else "دمج المحدد"
    val mergedSuccess = if (en) "Documents merged ✓" else "تم دمج المستندات بنجاح ✓"

    // Signature Pad
    val signatureTitle = if (en) "Handwritten Signature Pad" else "لوحة التوقيع اليدوي"
    val signatureSub = if (en) "Sign smoothly with your finger — saved locally on your device only."
        else "وقّع بإصبعك بسلاسة — يُحفظ محليًا على جهازك فقط لإضافته لأي مستند."
    val clearSig = if (en) "Clear" else "مسح"
    val deleteSig = if (en) "Delete Saved" else "حذف المحفوظ"
    val sigSavedToast = if (en) "Signature saved ✓" else "تم حفظ التوقيع بنجاح ✓"
    val sigStatusSaved = if (en) "Signature saved on device ✓" else "يوجد توقيع محفوظ على جهازك ✓"
    val sigStatusEmpty = if (en) "No signature saved yet" else "لم يتم حفظ توقيع بعد"

    // Generic actions & messages
    val save = if (en) "Save" else "حفظ"
    val cancel = if (en) "Cancel" else "إلغاء"
    val delete = if (en) "Delete" else "حذف"
    val confirmDelete = if (en) "Delete this document?" else "حذف هذا المستند؟"
    val exportSuccess = if (en) "PDF saved successfully ✓" else "تم حفظ ملف PDF بنجاح ✓"
    val exportFailed = if (en) "Could not export PDF" else "تعذّر تصدير ملف PDF"
    val importFailed = if (en) "Could not read selected file" else "تعذّر قراءة الملف المحدد"
    val working = if (en) "Processing…" else "جارٍ المعالجة…"
    val noCameraApp = if (en) "No camera app found on this device" else "لم يتم العثور على تطبيق كاميرا"
    val storageUsed = if (en) "Local documents storage" else "مساحة المستندات المحلية"

    // Settings & Security
    val scanDefaults = if (en) "Default Scan Preferences" else "الإعدادات الافتراضية للمسح"
    val defaultFilterLabel = if (en) "Default enhancement filter" else "فلتر التحسين الافتراضي"
    val appearanceLang = if (en) "Appearance & Language" else "المظهر واللغة"
    val darkMode = if (en) "Dark Mode" else "الوضع الليلي"
    val language = if (en) "Language" else "اللغة"
    val securitySection = if (en) "Vault Security (PIN & Biometrics)" else "خزنة الأمان (PIN والبصمة)"
    val pinLockSub = if (en) "Lock your sensitive IDs & documents with PBKDF2 PIN, Fingerprint/Face, auto-relock & FLAG_SECURE."
        else "احمِ بطاقاتك ومستنداتك الحساسة برمز سري مشفّر والبصمة وإعادة القفل التلقائي ومنع تصوير الشاشة."
    val pinLockLabel = if (en) "PIN Lock (4–6 digits)" else "الرمز السري (4–6 أرقام)"
    val setPinBtn = if (en) "Enable Vault Lock" else "تفعيل قفل الخزنة"
    val changePinBtn = if (en) "Change PIN" else "تغيير الرمز"
    val disablePinBtn = if (en) "Disable Lock" else "إلغاء القفل"
    val enterPinPrompt = if (en) "Enter PIN or use Biometrics to unlock" else "أدخل الرمز السري أو استخدم البصمة لفتح مستنداتك"
    val enterNewPin = if (en) "New PIN (4–6 digits)" else "الرمز السري الجديد (4 إلى 6 أرقام)"
    val confirmNewPin = if (en) "Confirm PIN" else "تأكيد الرمز السري"
    val pinMismatch = if (en) "PINs do not match" else "الرمزان غير متطابقين"
    val verifyCurrentPin = if (en) "Verify current PIN to continue" else "أدخل الرمز السري الحالي للتأكيد"
    val wrongPin = if (en) "Incorrect PIN. Try again." else "الرمز السري غير صحيح، حاول مرة أخرى."
    val lockedOut = { s: Long -> if (en) "Too many attempts. Wait ${s}s." else "محاولات كثيرة خاطئة. انتظر $s ثانية." }
    val pinSetDone = if (en) "Vault Lock enabled ✓" else "تم تفعيل قفل الخزنة ✓"
    val pinClearedDone = if (en) "Vault Lock disabled" else "تم إلغاء قفل الخزنة"
    val biometricLabel = if (en) "Unlock with Fingerprint / Face" else "الدخول بالبصمة أو الوجه"
    val biometricNeedPin = if (en) "Enable PIN Lock first" else "فعّل الرمز السري أولاً لتفعيل البصمة"
    val biometricUnavailable = if (en) "Biometrics not set up on this device" else "البصمة غير مفعّلة في إعدادات الجهاز"
    val biometricTitle = if (en) "Unlock Smart PDF Scanner" else "فتح ماسح PDF الذكي"
    val biometricSubtitle = if (en) "Confirm your fingerprint or face" else "أكّد هويتك بالبصمة أو الوجه"
    val biometricUsePin = if (en) "Use PIN" else "استخدام الرمز السري"
    val biometricVerifyTitle = if (en) "Verify Identity" else "تأكيد الهوية"
    val biometricVerifySub = if (en) "Authenticate to update vault security" else "أكّد هويتك لتعديل إعدادات الأمان"
    val biometricEnabledDone = if (en) "Biometric unlock enabled ✓" else "تم تفعيل الدخول بالبصمة ✓"
    val biometricFailed = if (en) "Biometric authentication failed" else "تعذّر التحقق بالبصمة"

    val aboutSection = if (en) "About & Privacy" else "حول التطبيق والخصوصية"
    val privacyPolicy = if (en) "Privacy Policy" else "سياسة الخصوصية"
    val officialWebsite = if (en) "Official Website" else "الموقع الرسمي"
    val checkUpdates = if (en) "Check for Updates" else "التحقق من التحديثات"
    val checkingUpdates = if (en) "Checking…" else "جارٍ التحقق…"
    val upToDate = if (en) "You are on the latest version ✓" else "أنت على أحدث إصدار ✓"
    val updateError = if (en) "Could not check for updates" else "تعذّر التحقق من التحديثات"
    val updateAvailableTitle = { v: String -> if (en) "Update Available (v$v)" else "يتوفر تحديث جديد ($v)" }
    val updateNow = if (en) "Download Update" else "تحميل التحديث"
    val later = if (en) "Later" else "لاحقاً"
    val privacyFootnote = if (en) "100% Offline, Ad-Free & Zero Forced Watermarks • Your documents never leave your device."
        else "يعمل 100% بدون إنترنت وبدون إعلانات وبدون علامات مائية إجبارية • مستنداتك تبقى على جهازك فقط."
}
