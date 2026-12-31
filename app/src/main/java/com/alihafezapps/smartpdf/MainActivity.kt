package com.alihafezapps.smartpdf

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MergeType
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private enum class CameraTarget { NEW_DOC, APPEND_OPEN_DOC, ID_FRONT, ID_BACK }

class MainActivity : FragmentActivity() {
    private var unlockedState = mutableStateOf(true)
    private var suppressNextRelock = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyScreenSecurityFlag()
        unlockedState.value = !PinSecurity.isPinEnabled(this)

        setContent {
            var dark by remember { mutableStateOf(ScanStore.isDark(this)) }
            var en by remember { mutableStateOf(ScanStore.isEnglish(this)) }
            var pinEnabled by remember { mutableStateOf(PinSecurity.isPinEnabled(this)) }
            var biometricEnabled by remember { mutableStateOf(PinSecurity.isBiometricEnabled(this)) }
            val unlocked by unlockedState
            val pal = if (dark) DarkPdfPal else LightPdfPal
            val s = remember(en) { SmartPdfStrings(en) }

            LaunchedEffect(dark) {
                val bgArgb = pal.bg.toArgb()
                val navArgb = pal.navBar.toArgb()
                enableEdgeToEdge(
                    statusBarStyle = if (dark) SystemBarStyle.dark(bgArgb) else SystemBarStyle.light(bgArgb, bgArgb),
                    navigationBarStyle = if (dark) SystemBarStyle.dark(navArgb) else SystemBarStyle.light(navArgb, navArgb)
                )
            }

            LaunchedEffect(pinEnabled) { applyScreenSecurityFlag() }

            MaterialTheme(
                colorScheme = if (dark) {
                    darkColorScheme(
                        primary = pal.accent,
                        secondary = pal.amber,
                        background = pal.bg,
                        surface = pal.card,
                        onBackground = pal.text
                    )
                } else {
                    lightColorScheme(
                        primary = pal.accent,
                        secondary = pal.amber,
                        background = pal.bg,
                        surface = pal.card,
                        onBackground = pal.text
                    )
                }
            ) {
                CompositionLocalProvider(
                    LocalLayoutDirection provides if (en) LayoutDirection.Ltr else LayoutDirection.Rtl
                ) {
                    if (pinEnabled && !unlocked) {
                        PinLockScreen(
                            pal = pal,
                            s = s,
                            canUseBiometric = biometricEnabled && PinSecurity.canUseStrongBiometric(this),
                            onBiometricRequest = {
                                authenticateBiometric(
                                    title = s.biometricTitle,
                                    subtitle = s.biometricSubtitle,
                                    negativeText = s.biometricUsePin,
                                    onSuccess = {
                                        PinSecurity.onBiometricAuthenticated(this@MainActivity)
                                        unlockedState.value = true
                                    }
                                )
                            },
                            onUnlocked = { unlockedState.value = true }
                        )
                    } else {
                        var pendingUpdate by remember { mutableStateOf<AppUpdateInfo?>(null) }
                        LaunchedEffect(Unit) {
                            if (!BuildConfig.IS_PLAY_STORE) {
                                val res = AppUpdateChecker.checkForUpdateDetailed(this@MainActivity)
                                if (res is UpdateCheckResult.UpdateAvailable) pendingUpdate = res.info
                            }
                        }

                        SmartPdfAppRoot(
                            pal = pal,
                            s = s,
                            dark = dark,
                            en = en,
                            pinEnabled = pinEnabled,
                            biometricEnabled = biometricEnabled,
                            onSuppressRelockOnce = { suppressNextRelock = true },
                            onDarkChange = {
                                dark = it
                                ScanStore.setDark(this, it)
                            },
                            onLangChange = {
                                en = it
                                ScanStore.setEnglish(this, it)
                            },
                            onPinStatusChange = { enabled ->
                                pinEnabled = enabled
                                biometricEnabled = PinSecurity.isBiometricEnabled(this)
                                if (!enabled) unlockedState.value = true
                                applyScreenSecurityFlag()
                            },
                            onBiometricStatusChange = { enabled ->
                                PinSecurity.setBiometricEnabled(this, enabled)
                                biometricEnabled = PinSecurity.isBiometricEnabled(this)
                            },
                            onAuthenticateBiometric = { title, subtitle, negativeText, onSuccess, onError ->
                                authenticateBiometric(title, subtitle, negativeText, onSuccess, onError)
                            },
                            onUpdateFound = { info ->
                                if (!BuildConfig.IS_PLAY_STORE) pendingUpdate = info
                            }
                        )

                        if (!BuildConfig.IS_PLAY_STORE) {
                            pendingUpdate?.let { info ->
                                AlertDialog(
                                    onDismissRequest = {
                                        AppUpdateChecker.dismissVersion(this@MainActivity, info.latestVersion)
                                        pendingUpdate = null
                                    },
                                    title = { Text(s.updateAvailableTitle(info.latestVersion), fontWeight = FontWeight.Bold) },
                                    text = {
                                        Text(
                                            info.releaseNotes.ifBlank {
                                                if (en) "A newer version of Smart PDF Scanner is ready on alihafezapps.com."
                                                else "يتوفر إصدار أحدث من تطبيق ماسح PDF الذكي على موقع alihafezapps.com."
                                            }
                                        )
                                    },
                                    confirmButton = {
                                        Button(onClick = {
                                            pendingUpdate = null
                                            suppressNextRelock = true
                                            AppUpdateChecker.openDownloadUrl(this@MainActivity, info.downloadUrl)
                                        }) { Text(s.updateNow) }
                                    },
                                    dismissButton = {
                                        TextButton(onClick = {
                                            AppUpdateChecker.dismissVersion(this@MainActivity, info.latestVersion)
                                            pendingUpdate = null
                                        }) { Text(s.later) }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (suppressNextRelock) {
            suppressNextRelock = false
        } else if (PinSecurity.isPinEnabled(this)) {
            unlockedState.value = false
        }
    }

    private fun authenticateBiometric(
        title: String,
        subtitle: String,
        negativeText: String,
        onSuccess: () -> Unit,
        onError: ((String) -> Unit)? = null
    ) {
        if (!PinSecurity.canUseStrongBiometric(this)) {
            onError?.invoke("")
            return
        }
        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON) {
                        onError?.invoke("")
                    } else if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                        errorCode != BiometricPrompt.ERROR_CANCELED
                    ) {
                        onError?.invoke(errString.toString())
                    }
                }
            }
        )
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setNegativeButtonText(negativeText)
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .build()
        runCatching { prompt.authenticate(promptInfo) }.onFailure { onError?.invoke("") }
    }

    private fun applyScreenSecurityFlag() {
        if (PinSecurity.isPinEnabled(this)) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}

@Composable
private fun SmartPdfAppRoot(
    pal: SmartPdfPalette,
    s: SmartPdfStrings,
    dark: Boolean,
    en: Boolean,
    pinEnabled: Boolean,
    biometricEnabled: Boolean,
    onSuppressRelockOnce: () -> Unit,
    onDarkChange: (Boolean) -> Unit,
    onLangChange: (Boolean) -> Unit,
    onPinStatusChange: (Boolean) -> Unit,
    onBiometricStatusChange: (Boolean) -> Unit,
    onAuthenticateBiometric: (String, String, String, () -> Unit, ((String) -> Unit)?) -> Unit,
    onUpdateFound: (AppUpdateInfo) -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var library by remember { mutableStateOf(ScanStore.loadLibrary(ctx)) }
    var tab by remember { mutableIntStateOf(0) }
    var openDocId by remember { mutableStateOf<String?>(null) }
    var autoOpenQuadForPageId by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var signatureVersion by remember { mutableIntStateOf(0) }

    var showSignaturePad by remember { mutableStateOf(false) }
    var showIdCardDialog by remember { mutableStateOf(false) }
    var idFrontFile by remember { mutableStateOf<String?>(null) }
    var idBackFile by remember { mutableStateOf<String?>(null) }
    var idPickTargetIsFront by remember { mutableStateOf(true) }
    var showMergeDialog by remember { mutableStateOf(false) }

    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var pendingCameraTarget by remember { mutableStateOf(CameraTarget.NEW_DOC) }
    var galleryTargetAppend by remember { mutableStateOf(false) }
    var pendingExportDoc by remember { mutableStateOf<ScannedDoc?>(null) }

    // Hygiene: remove stale shared PDFs/captures and orphan page images on app startup
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            ImageAndPdfEngine.cleanupTempCaches(ctx, forceAll = false)
            ImageAndPdfEngine.cleanupOrphanPages(ctx, library)
        }
    }

    fun persist(next: SmartPdfLibrary) {
        library = next
        ScanStore.saveLibrary(ctx, next)
    }

    fun defaultDocTitle(prefixAr: String = "مستند", prefixEn: String = "Scan"): String {
        val stamp = SimpleDateFormat("yyyy-MM-dd HH-mm", Locale.US).format(Date())
        return if (en) "$prefixEn $stamp" else "$prefixAr $stamp"
    }

    fun addOrAppendPages(
        files: List<String>,
        appendToOpen: Boolean,
        folderId: String = FolderCatalog.GENERAL,
        customTitle: String? = null,
        quadsByFile: Map<String, DocQuad> = emptyMap(),
        targetOpenDocId: String? = openDocId
    ): List<DocPage> {
        if (files.isEmpty()) return emptyList()
        val defFilter = ScanStore.defaultFilter(ctx)
        val newPages = files.map { fn ->
            val q = quadsByFile[fn] ?: DocQuad.FULL
            DocPage(
                imageFileName = fn,
                filter = defFilter,
                crop = q.boundingCropRect(),
                quad = q
            )
        }
        val effectiveOpenId = targetOpenDocId?.takeIf { id -> library.docs.any { it.id == id } }
        if (appendToOpen && effectiveOpenId != null) {
            val nextDocs = library.docs.map { d ->
                if (d.id == effectiveOpenId) d.copy(pages = d.pages + newPages, updatedAtMillis = System.currentTimeMillis())
                else d
            }
            persist(library.copy(docs = nextDocs))
            openDocId = effectiveOpenId
        } else {
            val created = ScannedDoc(
                title = customTitle ?: defaultDocTitle(),
                folderId = folderId,
                pages = newPages,
                pageSize = ScanStore.defaultPageSize(ctx),
                quality = ScanStore.defaultQuality(ctx)
            )
            persist(library.copy(docs = listOf(created) + library.docs))
            openDocId = created.id
        }
        return newPages
    }

    // 1. Camera capture launcher (process-death safe + Adobe-Scan automatic document edge detection)
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val savedState = ScanStore.consumePendingCameraState(ctx)
        val file = pendingCameraFile ?: savedState?.filePath?.let { File(it) }
        val target = if (pendingCameraFile != null) {
            pendingCameraTarget
        } else {
            runCatching { CameraTarget.valueOf(savedState?.targetName ?: "") }.getOrDefault(CameraTarget.NEW_DOC)
        }
        val targetDocId = openDocId ?: savedState?.openDocId
        pendingCameraFile = null

        if (!ok || file == null) {
            runCatching { file?.delete() }
            return@rememberLauncherForActivityResult
        }
        busy = true
        scope.launch {
            val autoDetect = ScanStore.isAutoDetectEdgesEnabled(ctx)
            val result = withContext(Dispatchers.IO) {
                val imported = ImageAndPdfEngine.importImageFromFile(ctx, file) ?: return@withContext null
                val quad = if (autoDetect && (target == CameraTarget.NEW_DOC || target == CameraTarget.APPEND_OPEN_DOC)) {
                    ImageAndPdfEngine.detectDocumentQuad(ctx, imported)
                } else {
                    DocQuad.FULL
                }
                imported to quad
            }
            busy = false
            if (result == null) {
                Toast.makeText(ctx, s.importFailed, Toast.LENGTH_SHORT).show()
                return@launch
            }
            val (imported, detectedQuad) = result
            when (target) {
                CameraTarget.NEW_DOC -> {
                    val created = addOrAppendPages(
                        files = listOf(imported),
                        appendToOpen = false,
                        quadsByFile = mapOf(imported to detectedQuad)
                    )
                    if (autoDetect && created.isNotEmpty()) {
                        autoOpenQuadForPageId = created.first().id
                        if (!detectedQuad.isFull) {
                            Toast.makeText(ctx, s.autoDetectedToast, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                CameraTarget.APPEND_OPEN_DOC -> {
                    val created = addOrAppendPages(
                        files = listOf(imported),
                        appendToOpen = true,
                        quadsByFile = mapOf(imported to detectedQuad),
                        targetOpenDocId = targetDocId
                    )
                    if (autoDetect && created.isNotEmpty()) {
                        autoOpenQuadForPageId = created.first().id
                        if (!detectedQuad.isFull) {
                            Toast.makeText(ctx, s.autoDetectedToast, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                CameraTarget.ID_FRONT -> {
                    idFrontFile?.let { ImageAndPdfEngine.deletePageFiles(ctx, listOf(it)) }
                    idFrontFile = imported
                }
                CameraTarget.ID_BACK -> {
                    idBackFile?.let { ImageAndPdfEngine.deletePageFiles(ctx, listOf(it)) }
                    idBackFile = imported
                }
            }
        }
    }

    fun launchCamera(target: CameraTarget) {
        val (file, uri) = ImageAndPdfEngine.createCameraCaptureUri(ctx)
        pendingCameraFile = file
        pendingCameraTarget = target
        ScanStore.savePendingCameraState(ctx, file.absolutePath, target.name, openDocId)
        onSuppressRelockOnce()
        runCatching { cameraLauncher.launch(uri) }.onFailure {
            pendingCameraFile = null
            ScanStore.consumePendingCameraState(ctx)
            runCatching { file.delete() }
            Toast.makeText(ctx, s.noCameraApp, Toast.LENGTH_SHORT).show()
        }
    }

    // 2. Multi-image gallery picker
    val galleryMultiLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        busy = true
        val append = galleryTargetAppend
        scope.launch {
            val autoDetect = ScanStore.isAutoDetectEdgesEnabled(ctx)
            val importedPairs = withContext(Dispatchers.IO) {
                uris.take(40).mapNotNull { uri ->
                    val fn = ImageAndPdfEngine.importImageFromUri(ctx, uri) ?: return@mapNotNull null
                    val q = if (autoDetect) ImageAndPdfEngine.detectDocumentQuad(ctx, fn) else DocQuad.FULL
                    fn to q
                }
            }
            busy = false
            if (importedPairs.isEmpty()) {
                Toast.makeText(ctx, s.importFailed, Toast.LENGTH_SHORT).show()
            } else {
                val files = importedPairs.map { it.first }
                val quads = importedPairs.toMap()
                val created = addOrAppendPages(files, appendToOpen = append, quadsByFile = quads)
                if (autoDetect && created.size == 1 && !importedPairs.first().second.isFull) {
                    autoOpenQuadForPageId = created.first().id
                    Toast.makeText(ctx, s.autoDetectedToast, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // 3. Single image picker for ID Card Front/Back
    val idSingleImageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        val isFront = idPickTargetIsFront
        scope.launch {
            val imported = withContext(Dispatchers.IO) { ImageAndPdfEngine.importImageFromUri(ctx, uri) }
            busy = false
            if (imported != null) {
                if (isFront) {
                    idFrontFile?.let { ImageAndPdfEngine.deletePageFiles(ctx, listOf(it)) }
                    idFrontFile = imported
                } else {
                    idBackFile?.let { ImageAndPdfEngine.deletePageFiles(ctx, listOf(it)) }
                    idBackFile = imported
                }
            } else {
                Toast.makeText(ctx, s.importFailed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    // 4. Import existing PDF launcher
    val importPdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val pages = withContext(Dispatchers.IO) { ImageAndPdfEngine.importPdfPagesFromUri(ctx, uri) }
            busy = false
            if (pages.isEmpty()) {
                Toast.makeText(ctx, s.importFailed, Toast.LENGTH_SHORT).show()
            } else {
                val created = ScannedDoc(
                    title = defaultDocTitle("ملف PDF", "PDF Import"),
                    folderId = FolderCatalog.GENERAL,
                    pages = pages.map { fn -> DocPage(imageFileName = fn, filter = ScanFilter.ORIGINAL) },
                    pageSize = ScanStore.defaultPageSize(ctx),
                    quality = ScanStore.defaultQuality(ctx)
                )
                persist(library.copy(docs = listOf(created) + library.docs))
                openDocId = created.id
            }
        }
    }

    // 5. Save PDF to device via SAF
    val savePdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val doc = pendingExportDoc
        pendingExportDoc = null
        if (uri == null || doc == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    ctx.contentResolver.openOutputStream(uri)?.use { out ->
                        ImageAndPdfEngine.exportDocumentToPdf(ctx, doc, out)
                    } == true
                }.getOrDefault(false)
            }
            busy = false
            Toast.makeText(ctx, if (ok) s.exportSuccess else s.exportFailed, Toast.LENGTH_SHORT).show()
        }
    }

    fun triggerSavePdf(doc: ScannedDoc) {
        pendingExportDoc = doc
        onSuppressRelockOnce()
        savePdfLauncher.launch(SmartPdfEngine.sanitizeExportFileName(doc.title, "pdf"))
    }

    fun triggerSharePdf(doc: ScannedDoc) {
        busy = true
        scope.launch {
            val file = withContext(Dispatchers.IO) { ImageAndPdfEngine.createShareablePdfFile(ctx, doc) }
            busy = false
            if (file != null) {
                onSuppressRelockOnce()
                ImageAndPdfEngine.shareFile(ctx, file, "application/pdf", s.sharePdf)
            } else {
                Toast.makeText(ctx, s.exportFailed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun triggerSharePageJpg(page: DocPage, doc: ScannedDoc) {
        busy = true
        scope.launch {
            val file = withContext(Dispatchers.IO) {
                ImageAndPdfEngine.createShareableJpgFile(ctx, page, doc.title, doc.quality)
            }
            busy = false
            if (file != null) {
                onSuppressRelockOnce()
                ImageAndPdfEngine.shareFile(ctx, file, "image/jpeg", s.shareJpg)
            } else {
                Toast.makeText(ctx, s.exportFailed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val openDoc = library.docs.firstOrNull { it.id == openDocId }
    if (openDoc != null) {
        BackHandler { openDocId = null }
        DocumentEditorScreen(
            pal = pal,
            s = s,
            en = en,
            doc = openDoc,
            folders = library.customFolders,
            signatureVersion = signatureVersion,
            autoOpenQuadForPageId = autoOpenQuadForPageId,
            onConsumeAutoOpenQuad = { autoOpenQuadForPageId = null },
            onBack = { openDocId = null },
            onUpdateDoc = { updated ->
                val next = library.docs.map { if (it.id == updated.id) updated else it }
                persist(library.copy(docs = next))
            },
            onDeletePageFile = { fn -> ImageAndPdfEngine.deletePageFiles(ctx, listOf(fn)) },
            onAddPageCamera = { launchCamera(CameraTarget.APPEND_OPEN_DOC) },
            onAddPageGallery = {
                galleryTargetAppend = true
                onSuppressRelockOnce()
                galleryMultiLauncher.launch("image/*")
            },
            onSharePdf = { triggerSharePdf(it) },
            onSavePdf = { triggerSavePdf(it) },
            onSharePageJpg = { p, d -> triggerSharePageJpg(p, d) },
            onOpenSignaturePad = { showSignaturePad = true }
        )
    } else {
        Scaffold(
            containerColor = pal.bg,
            topBar = {
                Surface(color = pal.bg) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(pal.accent.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.DocumentScanner, null, tint = pal.accent, modifier = Modifier.size(22.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(s.appName, color = pal.text, fontWeight = FontWeight.ExtraBold, fontSize = 19.sp)
                            Text(s.appSub, color = pal.sub, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            },
            floatingActionButton = {
                if (tab == 0) {
                    FloatingActionButton(
                        onClick = { launchCamera(CameraTarget.NEW_DOC) },
                        containerColor = pal.accent,
                        contentColor = Color.White,
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = s.scanCamera)
                    }
                }
            },
            bottomBar = {
                NavigationBar(
                    containerColor = pal.navBar,
                    modifier = Modifier.navigationBarsPadding()
                ) {
                    val navColors = NavigationBarItemDefaults.colors(
                        selectedIconColor = pal.accent,
                        selectedTextColor = pal.accent,
                        indicatorColor = pal.accent.copy(alpha = 0.15f),
                        unselectedIconColor = pal.sub,
                        unselectedTextColor = pal.sub
                    )
                    NavigationBarItem(
                        selected = tab == 0,
                        onClick = { tab = 0 },
                        icon = { Icon(Icons.Default.Description, null) },
                        label = { Text(s.tabDocs, fontSize = 11.sp, maxLines = 1) },
                        colors = navColors
                    )
                    NavigationBarItem(
                        selected = tab == 1,
                        onClick = { tab = 1 },
                        icon = { Icon(Icons.Default.Build, null) },
                        label = { Text(s.tabTools, fontSize = 11.sp, maxLines = 1) },
                        colors = navColors
                    )
                    NavigationBarItem(
                        selected = tab == 2,
                        onClick = { tab = 2 },
                        icon = { Icon(Icons.Default.Settings, null) },
                        label = { Text(s.tabSettings, fontSize = 11.sp, maxLines = 1) },
                        colors = navColors
                    )
                }
            }
        ) { pad ->
            Box(Modifier.fillMaxSize().padding(pad)) {
                when (tab) {
                    0 -> DocumentsTab(
                        pal = pal,
                        s = s,
                        en = en,
                        library = library,
                        signatureVersion = signatureVersion,
                        onScanCamera = { launchCamera(CameraTarget.NEW_DOC) },
                        onImportImages = {
                            galleryTargetAppend = false
                            onSuppressRelockOnce()
                            galleryMultiLauncher.launch("image/*")
                        },
                        onOpenDoc = { openDocId = it.id },
                        onSharePdf = { triggerSharePdf(it) },
                        onToggleStar = { doc ->
                            val next = library.docs.map { if (it.id == doc.id) it.copy(isStarred = !it.isStarred) else it }
                            persist(library.copy(docs = next))
                        },
                        onDeleteDoc = { doc ->
                            ImageAndPdfEngine.deletePageFiles(ctx, doc.pages.map { it.imageFileName })
                            persist(library.copy(docs = library.docs.filterNot { it.id == doc.id }))
                        },
                        onAddFolder = { folder ->
                            persist(library.copy(customFolders = library.customFolders + folder))
                        }
                    )
                    1 -> PdfToolsTab(
                        pal = pal,
                        s = s,
                        en = en,
                        docsCount = library.docs.size,
                        hasSignature = ImageAndPdfEngine.hasSavedSignature(ctx) || signatureVersion >= 0 && ImageAndPdfEngine.hasSavedSignature(ctx),
                        onIdCardClick = { showIdCardDialog = true },
                        onImportPdfClick = {
                            onSuppressRelockOnce()
                            importPdfLauncher.launch(arrayOf("application/pdf"))
                        },
                        onMergeDocsClick = { showMergeDialog = true },
                        onSignaturePadClick = { showSignaturePad = true },
                        onImagesToPdfClick = {
                            galleryTargetAppend = false
                            onSuppressRelockOnce()
                            galleryMultiLauncher.launch("image/*")
                        }
                    )
                    2 -> SettingsTab(
                        pal = pal,
                        s = s,
                        dark = dark,
                        en = en,
                        pinEnabled = pinEnabled,
                        biometricEnabled = biometricEnabled,
                        onDarkChange = onDarkChange,
                        onLangChange = onLangChange,
                        onPinStatusChange = onPinStatusChange,
                        onBiometricStatusChange = onBiometricStatusChange,
                        onAuthenticateBiometric = onAuthenticateBiometric,
                        onSuppressRelockOnce = onSuppressRelockOnce,
                        onUpdateFound = onUpdateFound
                    )
                }
            }
        }
    }

    // Shared Dialogs
    if (showSignaturePad) {
        SignaturePadDialog(
            pal = pal,
            s = s,
            onDismiss = { showSignaturePad = false },
            onSaved = {
                signatureVersion++
                showSignaturePad = false
            },
            onDeleted = {
                signatureVersion++
                showSignaturePad = false
            }
        )
    }

    if (showIdCardDialog) {
        fun cancelIdCardDialog() {
            val leftovers = listOfNotNull(idFrontFile, idBackFile)
            if (leftovers.isNotEmpty()) {
                ImageAndPdfEngine.deletePageFiles(ctx, leftovers)
            }
            idFrontFile = null
            idBackFile = null
            showIdCardDialog = false
        }
        AlertDialog(
            onDismissRequest = { cancelIdCardDialog() },
            title = { Text(s.idCardTitle, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(s.idCardSub, color = pal.sub, fontSize = 12.sp, lineHeight = 18.sp)
                    IdSidePickerCard(
                        label = s.frontSide,
                        ready = idFrontFile != null,
                        s = s,
                        pal = pal,
                        onCamera = { launchCamera(CameraTarget.ID_FRONT) },
                        onGallery = {
                            idPickTargetIsFront = true
                            onSuppressRelockOnce()
                            idSingleImageLauncher.launch("image/*")
                        }
                    )
                    IdSidePickerCard(
                        label = s.backSide,
                        ready = idBackFile != null,
                        s = s,
                        pal = pal,
                        onCamera = { launchCamera(CameraTarget.ID_BACK) },
                        onGallery = {
                            idPickTargetIsFront = false
                            onSuppressRelockOnce()
                            idSingleImageLauncher.launch("image/*")
                        }
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = idFrontFile != null && idBackFile != null,
                    colors = ButtonDefaults.buttonColors(containerColor = pal.accent, contentColor = Color.White),
                    onClick = {
                        val f = idFrontFile ?: return@Button
                        val b = idBackFile ?: return@Button
                        showIdCardDialog = false
                        busy = true
                        scope.launch {
                            val combined = withContext(Dispatchers.IO) {
                                ImageAndPdfEngine.composeIdCardTwoInOne(ctx, f, b)
                            }
                            ImageAndPdfEngine.deletePageFiles(ctx, listOf(f, b))
                            idFrontFile = null
                            idBackFile = null
                            busy = false
                            if (combined != null) {
                                val created = ScannedDoc(
                                    title = defaultDocTitle("بطاقة هوية", "ID Card"),
                                    folderId = FolderCatalog.IDS,
                                    pages = listOf(DocPage(imageFileName = combined, filter = ScanFilter.ORIGINAL)),
                                    pageSize = PageSizeOption.A4,
                                    quality = PdfQuality.HIGH
                                )
                                persist(library.copy(docs = listOf(created) + library.docs))
                                openDocId = created.id
                            } else {
                                Toast.makeText(ctx, s.importFailed, Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                ) { Text(s.createIdDoc) }
            },
            dismissButton = { TextButton(onClick = { cancelIdCardDialog() }) { Text(s.cancel) } }
        )
    }

    if (showMergeDialog) {
        val selectedIds = remember { mutableStateListOf<String>() }
        AlertDialog(
            onDismissRequest = { showMergeDialog = false },
            title = { Text(s.mergeTitle, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(s.mergeHint, color = pal.sub, fontSize = 12.sp)
                    library.docs.forEach { d ->
                        val checked = selectedIds.contains(d.id)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    if (checked) selectedIds.remove(d.id) else selectedIds.add(d.id)
                                }
                                .padding(vertical = 4.dp)
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    if (it) selectedIds.add(d.id) else selectedIds.remove(d.id)
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(d.title, color = pal.text, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(s.pagesCount(d.pages.size), color = pal.sub, fontSize = 11.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = selectedIds.size >= 2,
                    colors = ButtonDefaults.buttonColors(containerColor = pal.accent, contentColor = Color.White),
                    onClick = {
                        val picked = selectedIds.mapNotNull { id -> library.docs.firstOrNull { it.id == id } }
                        showMergeDialog = false
                        busy = true
                        scope.launch {
                            val copiedPages = withContext(Dispatchers.IO) {
                                picked.flatMap { d -> d.pages }.mapNotNull { p ->
                                    runCatching {
                                        val src = ImageAndPdfEngine.pageFile(ctx, p.imageFileName)
                                        val newName = "m_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(5)}.jpg"
                                        src.copyTo(ImageAndPdfEngine.pageFile(ctx, newName), overwrite = true)
                                        p.copy(id = "p_${UUID.randomUUID().toString().take(8)}", imageFileName = newName)
                                    }.getOrNull()
                                }
                            }
                            busy = false
                            if (copiedPages.isNotEmpty()) {
                                val merged = ScannedDoc(
                                    title = defaultDocTitle("مستند مدمج", "Merged PDF"),
                                    folderId = FolderCatalog.GENERAL,
                                    pages = copiedPages,
                                    pageSize = ScanStore.defaultPageSize(ctx),
                                    quality = ScanStore.defaultQuality(ctx)
                                )
                                persist(library.copy(docs = listOf(merged) + library.docs))
                                Toast.makeText(ctx, s.mergedSuccess, Toast.LENGTH_SHORT).show()
                                openDocId = merged.id
                            }
                        }
                    }
                ) { Text(s.mergeAction) }
            },
            dismissButton = { TextButton(onClick = { showMergeDialog = false }) { Text(s.cancel) } }
        )
    }

    if (busy) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.52f))
                .clickable(enabled = false) {},
            contentAlignment = Alignment.Center
        ) {
            Surface(shape = RoundedCornerShape(18.dp), color = pal.card) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(color = pal.accent)
                    Text(s.working, color = pal.text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                }
            }
        }
    }
}

@Composable
private fun IdSidePickerCard(
    label: String,
    ready: Boolean,
    s: SmartPdfStrings,
    pal: SmartPdfPalette,
    onCamera: () -> Unit,
    onGallery: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = pal.cardElevated),
        border = BorderStroke(1.dp, if (ready) pal.emerald else pal.border)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(label, color = pal.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                if (ready) Text(s.pickedOk, color = pal.emerald, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            IconButton(onClick = onCamera) {
                Icon(Icons.Default.CameraAlt, contentDescription = s.scanCamera, tint = pal.accent)
            }
            IconButton(onClick = onGallery) {
                Icon(Icons.Default.PhotoLibrary, contentDescription = s.importImages, tint = pal.amber)
            }
        }
    }
}

@Composable
private fun DocumentsTab(
    pal: SmartPdfPalette,
    s: SmartPdfStrings,
    en: Boolean,
    library: SmartPdfLibrary,
    signatureVersion: Int,
    onScanCamera: () -> Unit,
    onImportImages: () -> Unit,
    onOpenDoc: (ScannedDoc) -> Unit,
    onSharePdf: (ScannedDoc) -> Unit,
    onToggleStar: (ScannedDoc) -> Unit,
    onDeleteDoc: (ScannedDoc) -> Unit,
    onAddFolder: (DocFolder) -> Unit
) {
    val ctx = LocalContext.current
    var search by remember { mutableStateOf("") }
    var filterFolder by remember { mutableStateOf("all") } // all | starred | folderId
    var confirmDelDoc by remember { mutableStateOf<ScannedDoc?>(null) }
    var showAddFolder by remember { mutableStateOf(false) }

    val allFolders = FolderCatalog.defaults + library.customFolders
    val storageTxt = remember(library.docs.size) {
        SmartPdfEngine.formatByteSize(ImageAndPdfEngine.totalStorageBytes(ctx), en)
    }

    val filtered = remember(library.docs, search, filterFolder) {
        val q = search.trim().lowercase(Locale.ROOT)
        library.docs.filter { d ->
            val okF = when (filterFolder) {
                "all" -> true
                "starred" -> d.isStarred
                else -> d.folderId == filterFolder
            }
            val okQ = q.isEmpty() || d.title.lowercase(Locale.ROOT).contains(q)
            okF && okQ
        }.sortedByDescending { it.updatedAtMillis }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF0C2D48), Color(0xFF0E4D75), Color(0xFF092038))
                        )
                    )
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(s.appName, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                            Text(
                                "${s.docsCount(library.docs.size)} • $storageTxt",
                                color = Color(0xFFBAE6FD),
                                fontSize = 12.sp
                            )
                        }
                        Surface(shape = RoundedCornerShape(12.dp), color = Color.White.copy(alpha = 0.14f)) {
                            Text(
                                if (en) "100% Offline" else "بدون إنترنت 100%",
                                color = Color(0xFFFDE68A),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9), contentColor = Color.White),
                            onClick = onScanCamera
                        ) {
                            Icon(Icons.Default.CameraAlt, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(s.scanCamera, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        Button(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.16f), contentColor = Color.White),
                            onClick = onImportImages
                        ) {
                            Icon(Icons.Default.PhotoLibrary, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(s.importImages, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text(s.searchHint, fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Default.Search, null, tint = pal.sub) },
                trailingIcon = {
                    if (search.isNotEmpty()) {
                        IconButton(onClick = { search = "" }) {
                            Icon(Icons.Default.Close, contentDescription = s.cancel, tint = pal.sub, modifier = Modifier.size(18.dp))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = filterFolder == "all",
                    onClick = { filterFolder = "all" },
                    label = { Text("${s.filterAll} (${library.docs.size})", fontSize = 12.sp) }
                )
                FilterChip(
                    selected = filterFolder == "starred",
                    onClick = { filterFolder = "starred" },
                    label = { Text(s.starredOnly, fontSize = 12.sp) }
                )
                allFolders.forEach { f ->
                    FilterChip(
                        selected = filterFolder == f.id,
                        onClick = { filterFolder = f.id },
                        label = { Text(f.label(en), fontSize = 12.sp) }
                    )
                }
                FilterChip(
                    selected = false,
                    onClick = { showAddFolder = true },
                    label = { Text(s.addFolder, fontSize = 12.sp, color = pal.accent, fontWeight = FontWeight.Bold) }
                )
            }
        }

        if (filtered.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = pal.card),
                    border = BorderStroke(0.8.dp, pal.border)
                ) {
                    Text(
                        s.emptyDocs,
                        color = pal.sub,
                        fontSize = 14.sp,
                        lineHeight = 22.sp,
                        modifier = Modifier.padding(24.dp)
                    )
                }
            }
        } else {
            items(filtered, key = { it.id }) { doc ->
                val folder = FolderCatalog.resolve(library.customFolders, doc.folderId)
                val dateTxt = SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date(doc.updatedAtMillis))
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenDoc(doc) },
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = pal.card),
                    border = BorderStroke(0.8.dp, pal.border)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val firstPage = doc.pages.firstOrNull()
                        if (firstPage != null) {
                            AsyncPageImage(
                                page = firstPage,
                                maxDimPx = 220,
                                signatureReloadKey = signatureVersion,
                                contentScale = ContentScale.Crop,
                                pal = pal,
                                modifier = Modifier
                                    .size(width = 56.dp, height = 74.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(width = 56.dp, height = 74.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(pal.cardElevated),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.PictureAsPdf, null, tint = pal.accent)
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                doc.title,
                                color = pal.text,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color(folder.colorHex).copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        folder.label(en),
                                        color = Color(folder.colorHex),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Text(s.pagesCount(doc.pages.size), color = pal.sub, fontSize = 11.sp)
                            }
                            Text("$dateTxt • ${doc.pageSize.label(en)}", color = pal.sub, fontSize = 11.sp)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            IconButton(onClick = { onToggleStar(doc) }, modifier = Modifier.size(32.dp)) {
                                Icon(
                                    if (doc.isStarred) Icons.Default.Star else Icons.Default.StarOutline,
                                    contentDescription = s.starredOnly,
                                    tint = if (doc.isStarred) pal.amber else pal.sub,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            Row {
                                IconButton(
                                    enabled = doc.pages.isNotEmpty(),
                                    onClick = { onSharePdf(doc) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = s.sharePdf, tint = pal.accent, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { confirmDelDoc = doc }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Default.Delete, contentDescription = s.delete, tint = pal.sub, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    confirmDelDoc?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmDelDoc = null },
            title = { Text(s.confirmDelete, fontWeight = FontWeight.Bold) },
            text = { Text("${target.title} (${s.pagesCount(target.pages.size)})") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = pal.danger),
                    onClick = {
                        onDeleteDoc(target)
                        confirmDelDoc = null
                    }
                ) { Text(s.delete) }
            },
            dismissButton = { TextButton(onClick = { confirmDelDoc = null }) { Text(s.cancel) } }
        )
    }

    if (showAddFolder) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddFolder = false },
            title = { Text(s.addFolder, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    label = { Text(s.folderNameLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val clean = SmartPdfEngine.sanitizeText(name, 40)
                    if (clean.isNotEmpty()) {
                        onAddFolder(
                            DocFolder(
                                id = "fld_${UUID.randomUUID().toString().take(6)}",
                                nameAr = clean,
                                nameEn = clean,
                                colorHex = 0xFF0EA5E9
                            )
                        )
                        showAddFolder = false
                    }
                }) { Text(s.save) }
            },
            dismissButton = { TextButton(onClick = { showAddFolder = false }) { Text(s.cancel) } }
        )
    }
}

@Composable
private fun PdfToolsTab(
    pal: SmartPdfPalette,
    s: SmartPdfStrings,
    en: Boolean,
    docsCount: Int,
    hasSignature: Boolean,
    onIdCardClick: () -> Unit,
    onImportPdfClick: () -> Unit,
    onMergeDocsClick: () -> Unit,
    onSignaturePadClick: () -> Unit,
    onImagesToPdfClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ToolActionCard(
            icon = Icons.Default.Badge,
            tint = pal.emerald,
            title = s.idCard2in1,
            subtitle = s.idCardSub,
            pal = pal,
            onClick = onIdCardClick
        )
        ToolActionCard(
            icon = Icons.Default.PictureAsPdf,
            tint = pal.accent,
            title = s.importPdf,
            subtitle = if (en) "Open any existing PDF to reorder, rotate, compress, watermark, or sign pages."
            else "افتح أي ملف PDF موجود لإعادة ترتيب صفحاته أو تدويرها أو ضغط حجمه أو إضافة توقيعك وعلامة مائية.",
            pal = pal,
            onClick = onImportPdfClick
        )
        ToolActionCard(
            icon = Icons.AutoMirrored.Filled.MergeType,
            tint = pal.amber,
            title = s.mergePdfs,
            subtitle = if (docsCount >= 2) s.mergeHint
            else if (en) "Scan or import at least 2 documents to combine them into one PDF."
            else "امسح أو استورد مستندَين على الأقل لتتمكن من دمجهما في ملف PDF واحد.",
            pal = pal,
            enabled = docsCount >= 2,
            onClick = onMergeDocsClick
        )
        ToolActionCard(
            icon = Icons.Default.Draw,
            tint = Color(0xFF8B5CF6),
            title = s.signaturePad,
            subtitle = if (hasSignature) s.sigStatusSaved else s.sigStatusEmpty,
            pal = pal,
            onClick = onSignaturePadClick
        )
        ToolActionCard(
            icon = Icons.Default.PhotoLibrary,
            tint = Color(0xFFEC4899),
            title = s.importImages,
            subtitle = if (en) "Pick multiple photos at once and turn them into a clean, compact PDF."
            else "اختر عدة صور دفعة واحدة وحوّلها فورًا إلى ملف PDF منسّق وجاهز للمشاركة.",
            pal = pal,
            onClick = onImagesToPdfClick
        )
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun ToolActionCard(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    pal: SmartPdfPalette,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = pal.card),
        border = BorderStroke(0.8.dp, pal.border)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(tint.copy(alpha = if (enabled) 0.16f else 0.08f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = if (enabled) tint else pal.sub, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, color = if (enabled) pal.text else pal.sub, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(subtitle, color = pal.sub, fontSize = 12.sp, lineHeight = 18.sp)
            }
        }
    }
}

@Composable
private fun SettingsTab(
    pal: SmartPdfPalette,
    s: SmartPdfStrings,
    dark: Boolean,
    en: Boolean,
    pinEnabled: Boolean,
    biometricEnabled: Boolean,
    onDarkChange: (Boolean) -> Unit,
    onLangChange: (Boolean) -> Unit,
    onPinStatusChange: (Boolean) -> Unit,
    onBiometricStatusChange: (Boolean) -> Unit,
    onAuthenticateBiometric: (String, String, String, () -> Unit, ((String) -> Unit)?) -> Unit,
    onSuppressRelockOnce: () -> Unit,
    onUpdateFound: (AppUpdateInfo) -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val biometricSupported = remember { PinSecurity.canUseStrongBiometric(ctx) }
    var defFilter by remember { mutableStateOf(ScanStore.defaultFilter(ctx)) }
    var defSize by remember { mutableStateOf(ScanStore.defaultPageSize(ctx)) }
    var defQuality by remember { mutableStateOf(ScanStore.defaultQuality(ctx)) }
    var autoDetectEdges by remember { mutableStateOf(ScanStore.isAutoDetectEdgesEnabled(ctx)) }
    var storageBytes by remember { mutableStateOf(ImageAndPdfEngine.totalStorageBytes(ctx)) }
    var showPinDialog by remember { mutableStateOf(false) }
    var verifyAction by remember { mutableStateOf<String?>(null) }
    var checkingUpdate by remember { mutableStateOf(false) }

    fun runGuardedSecurityAction(action: String) {
        if (biometricEnabled && biometricSupported) {
            onAuthenticateBiometric(
                s.biometricVerifyTitle,
                s.biometricVerifySub,
                s.biometricUsePin,
                {
                    verifyAction = null
                    if (action == "disable") {
                        PinSecurity.clearPin(ctx)
                        onPinStatusChange(false)
                        Toast.makeText(ctx, s.pinClearedDone, Toast.LENGTH_SHORT).show()
                    } else if (action == "change") {
                        showPinDialog = true
                    }
                },
                { verifyAction = action }
            )
        } else {
            verifyAction = action
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Default Scan Preferences
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = pal.card),
            border = BorderStroke(0.8.dp, pal.border)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(s.scanDefaults, color = pal.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.AutoFixHigh, null, tint = pal.accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(s.autoDetectEdgesLabel, color = pal.text, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Switch(
                        checked = autoDetectEdges,
                        onCheckedChange = { enabled ->
                            autoDetectEdges = enabled
                            ScanStore.setAutoDetectEdgesEnabled(ctx, enabled)
                        }
                    )
                }
                Text(s.defaultFilterLabel, color = pal.sub, fontSize = 12.sp)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ScanFilter.entries.forEach { f ->
                        FilterChip(
                            selected = defFilter == f,
                            onClick = {
                                defFilter = f
                                ScanStore.setDefaultFilter(ctx, f)
                            },
                            label = { Text(f.label(en), fontSize = 12.sp) }
                        )
                    }
                }
                Text(s.pageSizeLabel, color = pal.sub, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PageSizeOption.entries.forEach { sz ->
                        FilterChip(
                            selected = defSize == sz,
                            onClick = {
                                defSize = sz
                                ScanStore.setDefaultPageSize(ctx, sz)
                            },
                            label = { Text(sz.label(en), fontSize = 12.sp) }
                        )
                    }
                }
                Text(s.qualityLabel, color = pal.sub, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PdfQuality.entries.forEach { q ->
                        FilterChip(
                            selected = defQuality == q,
                            onClick = {
                                defQuality = q
                                ScanStore.setDefaultQuality(ctx, q)
                            },
                            label = { Text(q.label(en), fontSize = 12.sp) }
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Folder, null, tint = pal.amber, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(s.storageUsed, color = pal.sub, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Text(
                        SmartPdfEngine.formatByteSize(storageBytes, en),
                        color = pal.text,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
                OutlinedButton(
                    shape = RoundedCornerShape(12.dp),
                    onClick = {
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                ImageAndPdfEngine.cleanupTempCaches(ctx, forceAll = true)
                            }
                            storageBytes = ImageAndPdfEngine.totalStorageBytes(ctx)
                            Toast.makeText(ctx, s.cleanCacheDone, Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Icon(Icons.Default.DeleteSweep, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(s.cleanCacheBtn, fontSize = 12.sp)
                }
            }
        }

        // Appearance & Language
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = pal.card),
            border = BorderStroke(0.8.dp, pal.border)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(s.appearanceLang, color = pal.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(s.darkMode, color = pal.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Switch(checked = dark, onCheckedChange = onDarkChange)
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(s.language, color = pal.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    OutlinedButton(shape = RoundedCornerShape(12.dp), onClick = { onLangChange(!en) }) {
                        Text(if (en) "العربية" else "English")
                    }
                }
            }
        }

        // Vault Security
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = pal.card),
            border = BorderStroke(0.8.dp, pal.border)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Lock, null, tint = pal.amber, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(s.securitySection, color = pal.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
                Text(s.pinLockSub, color = pal.sub, fontSize = 12.sp, lineHeight = 18.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = pal.accent, contentColor = Color.White),
                        onClick = {
                            if (pinEnabled) runGuardedSecurityAction("change")
                            else showPinDialog = true
                        }
                    ) { Text(if (pinEnabled) s.changePinBtn else s.setPinBtn, fontSize = 13.sp) }
                    if (pinEnabled) {
                        OutlinedButton(
                            shape = RoundedCornerShape(14.dp),
                            onClick = { runGuardedSecurityAction("disable") }
                        ) { Text(s.disablePinBtn, color = pal.danger, fontSize = 13.sp) }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Fingerprint, null, tint = pal.accent, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(s.biometricLabel, color = pal.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        if (!biometricSupported) {
                            Text(s.biometricUnavailable, color = pal.sub, fontSize = 11.sp)
                        } else if (!pinEnabled) {
                            Text(s.biometricNeedPin, color = pal.sub, fontSize = 11.sp)
                        }
                    }
                    Switch(
                        checked = biometricEnabled,
                        enabled = biometricSupported && pinEnabled,
                        onCheckedChange = { wantOn ->
                            if (wantOn) {
                                onAuthenticateBiometric(
                                    s.biometricTitle,
                                    s.biometricSubtitle,
                                    s.cancel,
                                    {
                                        onBiometricStatusChange(true)
                                        Toast.makeText(ctx, s.biometricEnabledDone, Toast.LENGTH_SHORT).show()
                                    },
                                    {
                                        Toast.makeText(ctx, s.biometricFailed, Toast.LENGTH_SHORT).show()
                                    }
                                )
                            } else {
                                onBiometricStatusChange(false)
                            }
                        }
                    )
                }
            }
        }

        // About & Privacy
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = pal.card),
            border = BorderStroke(0.8.dp, pal.border)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Info, null, tint = pal.amber, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(s.aboutSection, color = pal.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
                Text("${s.appName} v${BuildConfig.VERSION_NAME}", color = pal.sub, fontSize = 13.sp)
                if (!BuildConfig.IS_PLAY_STORE) {
                    Button(
                        enabled = !checkingUpdate,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = pal.accent, contentColor = Color.White),
                        onClick = {
                            checkingUpdate = true
                            scope.launch {
                                val res = AppUpdateChecker.checkForUpdateDetailed(ctx, force = true)
                                checkingUpdate = false
                                when (res) {
                                    is UpdateCheckResult.UpdateAvailable -> onUpdateFound(res.info)
                                    UpdateCheckResult.UpToDate -> Toast.makeText(ctx, s.upToDate, Toast.LENGTH_SHORT).show()
                                    UpdateCheckResult.NetworkError -> Toast.makeText(ctx, s.updateError, Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    ) {
                        Icon(Icons.Default.SystemUpdate, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (checkingUpdate) s.checkingUpdates else s.checkUpdates)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        shape = RoundedCornerShape(14.dp),
                        onClick = {
                            onSuppressRelockOnce()
                            runCatching {
                                ctx.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse("https://alihafezapps.com/privacy.html"))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        }
                    ) {
                        Icon(Icons.Default.Policy, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(s.privacyPolicy, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        shape = RoundedCornerShape(14.dp),
                        onClick = {
                            onSuppressRelockOnce()
                            runCatching {
                                ctx.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse("https://alihafezapps.com/apps/smart-pdf.html"))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        }
                    ) {
                        Icon(Icons.Default.Public, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(s.officialWebsite, fontSize = 12.sp)
                    }
                }
                Text(s.privacyFootnote, color = pal.sub, fontSize = 12.sp, lineHeight = 18.sp)
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    verifyAction?.let { pendingAction ->
        var currentPin by remember { mutableStateOf("") }
        var err by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { verifyAction = null },
            title = { Text(s.verifyCurrentPin, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = currentPin,
                        onValueChange = {
                            err = null
                            currentPin = SmartPdfEngine.normalizeDigitsOnly(it).take(6)
                        },
                        label = { Text(s.pinLockLabel) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true
                    )
                    if (err != null) Text(err!!, color = pal.danger, fontSize = 12.sp)
                }
            },
            confirmButton = {
                Button(
                    enabled = PinSecurity.isValidPinFormat(currentPin),
                    onClick = {
                        when (PinSecurity.verifyPin(ctx, currentPin)) {
                            PinSecurity.VerifyStatus.OK -> {
                                verifyAction = null
                                if (pendingAction == "disable") {
                                    PinSecurity.clearPin(ctx)
                                    onPinStatusChange(false)
                                    Toast.makeText(ctx, s.pinClearedDone, Toast.LENGTH_SHORT).show()
                                } else {
                                    showPinDialog = true
                                }
                            }
                            PinSecurity.VerifyStatus.WRONG_PIN -> {
                                currentPin = ""
                                err = s.wrongPin
                            }
                            PinSecurity.VerifyStatus.LOCKED_OUT -> {
                                currentPin = ""
                                err = s.lockedOut(PinSecurity.remainingLockoutSeconds(ctx).coerceAtLeast(1L))
                            }
                        }
                    }
                ) { Text(s.save) }
            },
            dismissButton = { TextButton(onClick = { verifyAction = null }) { Text(s.cancel) } }
        )
    }

    if (showPinDialog) {
        var pinInput by remember { mutableStateOf("") }
        var confirmInput by remember { mutableStateOf("") }
        var err by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text(s.pinLockLabel, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = {
                            err = null
                            pinInput = SmartPdfEngine.normalizeDigitsOnly(it).take(6)
                        },
                        label = { Text(s.enterNewPin) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = confirmInput,
                        onValueChange = {
                            err = null
                            confirmInput = SmartPdfEngine.normalizeDigitsOnly(it).take(6)
                        },
                        label = { Text(s.confirmNewPin) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true
                    )
                    if (err != null) Text(err!!, color = pal.danger, fontSize = 12.sp)
                }
            },
            confirmButton = {
                Button(
                    enabled = PinSecurity.isValidPinFormat(pinInput) && confirmInput.length >= 4,
                    onClick = {
                        if (pinInput != confirmInput) {
                            err = s.pinMismatch
                            return@Button
                        }
                        if (PinSecurity.setPin(ctx, pinInput)) {
                            onPinStatusChange(true)
                            Toast.makeText(ctx, s.pinSetDone, Toast.LENGTH_SHORT).show()
                            showPinDialog = false
                        }
                    }
                ) { Text(s.save) }
            },
            dismissButton = { TextButton(onClick = { showPinDialog = false }) { Text(s.cancel) } }
        )
    }
}
