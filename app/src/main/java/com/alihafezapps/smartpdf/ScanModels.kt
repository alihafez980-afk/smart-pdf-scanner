package com.alihafezapps.smartpdf

import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class ScanFilter(val key: String) {
    ORIGINAL("original"),
    MAGIC("magic"),
    BW_DOC("bw_doc"),
    GRAYSCALE("grayscale"),
    LIGHTEN("lighten");

    fun label(en: Boolean): String = when (this) {
        ORIGINAL -> if (en) "Original" else "أصلي"
        MAGIC -> if (en) "Magic Color" else "سحري ذكي"
        BW_DOC -> if (en) "B&W Doc" else "أبيض وأسود"
        GRAYSCALE -> if (en) "Grayscale" else "رمادي نقي"
        LIGHTEN -> if (en) "Lighten" else "تفتيح الورق"
    }

    companion object {
        fun fromKey(raw: String?): ScanFilter =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: MAGIC
    }
}

enum class PageSizeOption(val key: String, val widthPt: Int, val heightPt: Int) {
    A4("a4", 595, 842),
    LETTER("letter", 612, 792),
    FIT_IMAGE("fit", 0, 0);

    fun label(en: Boolean): String = when (this) {
        A4 -> "A4"
        LETTER -> "Letter"
        FIT_IMAGE -> if (en) "Auto Fit" else "تلقائي"
    }

    companion object {
        fun fromKey(raw: String?): PageSizeOption =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: A4
    }
}

enum class PdfQuality(val key: String, val maxDimPx: Int, val jpegQuality: Int) {
    HIGH("high", 1800, 90),
    BALANCED("balanced", 1350, 78),
    COMPACT("compact", 950, 62);

    fun label(en: Boolean): String = when (this) {
        HIGH -> if (en) "High" else "عالية"
        BALANCED -> if (en) "Balanced" else "متوازنة"
        COMPACT -> if (en) "Small Size" else "حجم صغير"
    }

    companion object {
        fun fromKey(raw: String?): PdfQuality =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: BALANCED
    }
}

data class CropRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f
) {
    fun normalized(): CropRect {
        val l = left.coerceIn(0f, 0.85f)
        val t = top.coerceIn(0f, 0.85f)
        val r = right.coerceIn(l + 0.10f, 1f)
        val b = bottom.coerceIn(t + 0.10f, 1f)
        return CropRect(l, t, r, b)
    }

    val isFull: Boolean
        get() = left <= 0.005f && top <= 0.005f && right >= 0.995f && bottom >= 0.995f

    fun toQuad(): DocQuad {
        val n = normalized()
        return DocQuad(
            tl = NormPoint(n.left, n.top),
            tr = NormPoint(n.right, n.top),
            br = NormPoint(n.right, n.bottom),
            bl = NormPoint(n.left, n.bottom)
        )
    }
}

data class NormPoint(val x: Float, val y: Float) {
    fun clamped(): NormPoint = NormPoint(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f))
}

/**
 * 4-corner normalized quadrilateral (0..1) for Adobe-Scan-style auto edge detection
 * and true perspective correction (dewarp via Matrix.setPolyToPoly).
 */
data class DocQuad(
    val tl: NormPoint = NormPoint(0f, 0f),
    val tr: NormPoint = NormPoint(1f, 0f),
    val br: NormPoint = NormPoint(1f, 1f),
    val bl: NormPoint = NormPoint(0f, 1f)
) {
    val isFull: Boolean
        get() = tl.x <= 0.008f && tl.y <= 0.008f &&
            tr.x >= 0.992f && tr.y <= 0.008f &&
            br.x >= 0.992f && br.y >= 0.992f &&
            bl.x <= 0.008f && bl.y >= 0.992f

    fun sanitized(): DocQuad {
        val pts = listOf(tl.clamped(), tr.clamped(), br.clamped(), bl.clamped())
        // Re-order corners canonically: TL = min(x+y), BR = max(x+y), TR = max(x-y), BL = min(x-y)
        val cTl = pts.minBy { it.x + it.y }
        val cBr = pts.maxBy { it.x + it.y }
        val rem = pts.toMutableList().apply { remove(cTl); remove(cBr) }
        val cTr = if (rem.size == 2) rem.maxBy { it.x - it.y } else tr.clamped()
        val cBl = if (rem.size == 2) rem.first { it !== cTr } else bl.clamped()
        val cand = DocQuad(cTl, cTr, cBr, cBl)
        return if (cand.isConvex() && cand.area() >= 0.03f) cand else FULL
    }

    /** Signed shoelace area in normalized [0..1]^2 units. */
    fun area(): Float {
        val a = (tl.x * tr.y - tr.x * tl.y) +
            (tr.x * br.y - br.x * tr.y) +
            (br.x * bl.y - bl.x * br.y) +
            (bl.x * tl.y - tl.x * bl.y)
        return kotlin.math.abs(a) * 0.5f
    }

    /** True if the 4 corners form a strictly convex clockwise quadrilateral in image coordinates. */
    fun isConvex(): Boolean {
        val p = arrayOf(tl, tr, br, bl)
        var sign = 0
        for (i in 0..3) {
            val a = p[i]
            val b = p[(i + 1) % 4]
            val c = p[(i + 2) % 4]
            val cross = (b.x - a.x) * (c.y - b.y) - (b.y - a.y) * (c.x - b.x)
            if (kotlin.math.abs(cross) < 1e-5f) return false
            val s = if (cross > 0f) 1 else -1
            if (sign == 0) sign = s else if (sign != s) return false
        }
        return true
    }

    fun boundingCropRect(): CropRect = CropRect(
        left = minOf(tl.x, bl.x),
        top = minOf(tl.y, tr.y),
        right = maxOf(tr.x, br.x),
        bottom = maxOf(bl.y, br.y)
    ).normalized()

    companion object {
        val FULL = DocQuad()
    }
}

enum class SignatureAnchor(val key: String) {
    BOTTOM_RIGHT("br"),
    BOTTOM_CENTER("bc"),
    BOTTOM_LEFT("bl");

    fun label(en: Boolean): String = when (this) {
        BOTTOM_RIGHT -> if (en) "Bottom Right" else "أسفل اليمين"
        BOTTOM_CENTER -> if (en) "Bottom Center" else "أسفل المنتصف"
        BOTTOM_LEFT -> if (en) "Bottom Left" else "أسفل اليسار"
    }

    companion object {
        fun fromKey(raw: String?): SignatureAnchor =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: BOTTOM_RIGHT
    }
}

data class DocPage(
    val id: String = "p_${UUID.randomUUID().toString().take(8)}",
    val imageFileName: String,
    val filter: ScanFilter = ScanFilter.MAGIC,
    val rotationDeg: Int = 0, // 0, 90, 180, 270
    val crop: CropRect = CropRect(),
    val quad: DocQuad = crop.toQuad(),
    val hasSignature: Boolean = false,
    val signatureAnchor: SignatureAnchor = SignatureAnchor.BOTTOM_RIGHT,
    val sigCenterX: Float = 0.78f,
    val sigCenterY: Float = 0.88f,
    val sigWidthFrac: Float = 0.30f
) {
    fun safeRotation(): Int = ((rotationDeg % 360) + 360) % 360 / 90 * 90
    fun effectiveQuad(): DocQuad = if (!quad.isFull) quad.sanitized() else crop.toQuad()
    fun safeSigX(): Float = sigCenterX.coerceIn(0.08f, 0.92f)
    fun safeSigY(): Float = sigCenterY.coerceIn(0.06f, 0.94f)
    fun safeSigWidth(): Float = sigWidthFrac.coerceIn(0.14f, 0.60f)
}

data class DocFolder(
    val id: String,
    val nameAr: String,
    val nameEn: String,
    val colorHex: Long = 0xFF0EA5E9
) {
    fun label(en: Boolean): String = if (en) nameEn.ifBlank { nameAr } else nameAr.ifBlank { nameEn }
}

object FolderCatalog {
    const val GENERAL = "general"
    const val IDS = "ids"
    const val RECEIPTS = "receipts"
    const val WORK = "work"
    const val STUDY = "study"

    val defaults: List<DocFolder> = listOf(
        DocFolder(GENERAL, "مستندات عامة", "General", 0xFF0EA5E9),
        DocFolder(IDS, "هويات وجوازات", "IDs & Passports", 0xFF10B981),
        DocFolder(RECEIPTS, "فواتير وإيصالات", "Bills & Receipts", 0xFFF59E0B),
        DocFolder(WORK, "عمل وعقود", "Work & Contracts", 0xFF8B5CF6),
        DocFolder(STUDY, "دراسة وملاحظات", "Study & Notes", 0xFFEC4899),
    )

    fun resolve(folders: List<DocFolder>, id: String?): DocFolder {
        val all = defaults + folders
        return all.firstOrNull { it.id == id } ?: defaults.first()
    }
}

data class ScannedDoc(
    val id: String = "doc_${UUID.randomUUID().toString().take(8)}",
    val title: String,
    val folderId: String = FolderCatalog.GENERAL,
    val pages: List<DocPage> = emptyList(),
    val pageSize: PageSizeOption = PageSizeOption.A4,
    val quality: PdfQuality = PdfQuality.BALANCED,
    val watermarkText: String = "",
    val isStarred: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class SmartPdfLibrary(
    val docs: List<ScannedDoc> = emptyList(),
    val customFolders: List<DocFolder> = emptyList()
)

data class PageDrawSpec(
    val pageWidthPt: Int,
    val pageHeightPt: Int,
    val drawLeft: Float,
    val drawTop: Float,
    val drawWidth: Float,
    val drawHeight: Float
)

object SmartPdfEngine {
    private val CTRL_REGEX = Regex("[\\u0000-\\u001F\\u007F]")
    private val UNSAFE_FILE_CHARS = Regex("[\\\\/:*?\"<>|]+")
    const val MAX_INDEX_BYTES = 4 * 1024 * 1024

    fun sanitizeText(raw: String?, maxLen: Int = 80): String =
        (raw ?: "").replace(CTRL_REGEX, " ").trim().take(maxLen)

    /** Safe single-segment filename for SAF export & FileProvider sharing (prevents path traversal). */
    fun sanitizeExportFileName(title: String, ext: String = "pdf"): String {
        val cleaned = sanitizeText(title, 64)
            .replace(UNSAFE_FILE_CHARS, "_")
            .replace("..", "_")
            .trim('.', ' ', '_')
            .ifEmpty { "SmartPDF_Scan" }
        val cleanExt = ext.trim('.').lowercase().ifEmpty { "pdf" }
        return "$cleaned.$cleanExt"
    }

    /** Ensure stored page image names are strictly single-segment local names (no ../ traversal). */
    fun isSafeLocalFileName(name: String): Boolean {
        if (name.isBlank() || name.length > 100) return false
        if (name.contains('/') || name.contains('\\') || name.contains("..")) return false
        return name.all { it.isLetterOrDigit() || it == '_' || it == '-' || it == '.' }
    }

    /** Normalize Arabic-Indic (٠-٩) & Eastern Arabic-Indic (۰-۹) digits to ASCII 0-9. */
    fun normalizeDigitsOnly(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            when (ch) {
                in '0'..'9' -> sb.append(ch)
                in '\u0660'..'\u0669' -> sb.append(('0'.code + (ch.code - 0x0660)).toChar())
                in '\u06F0'..'\u06F9' -> sb.append(('0'.code + (ch.code - 0x06F0)).toChar())
            }
        }
        return sb.toString()
    }

    fun movePage(pages: List<DocPage>, fromIndex: Int, toIndex: Int): List<DocPage> {
        if (fromIndex !in pages.indices || toIndex !in pages.indices || fromIndex == toIndex) return pages
        val m = pages.toMutableList()
        val item = m.removeAt(fromIndex)
        m.add(toIndex, item)
        return m
    }

    /** Compute exact PDF page dimensions and centered aspect-preserving image bounds. */
    fun computePageDrawSpec(
        imgWidth: Int,
        imgHeight: Int,
        sizeOption: PageSizeOption,
        marginPt: Float = 18f
    ): PageDrawSpec {
        val w = max(1, imgWidth)
        val h = max(1, imgHeight)
        if (sizeOption == PageSizeOption.FIT_IMAGE) {
            val scale = 595f / w.toFloat()
            val pw = 595
            val ph = (h * scale).roundToInt().coerceIn(200, 1400)
            return PageDrawSpec(pw, ph, 0f, 0f, pw.toFloat(), ph.toFloat())
        }
        val landscape = w > h * 1.15f
        val pw = if (landscape) sizeOption.heightPt else sizeOption.widthPt
        val ph = if (landscape) sizeOption.widthPt else sizeOption.heightPt
        val availW = (pw - marginPt * 2f).coerceAtLeast(100f)
        val availH = (ph - marginPt * 2f).coerceAtLeast(100f)
        val scale = min(availW / w.toFloat(), availH / h.toFloat())
        val dw = w * scale
        val dh = h * scale
        val left = (pw - dw) / 2f
        val top = (ph - dh) / 2f
        return PageDrawSpec(pw, ph, left, top, dw, dh)
    }

    /** Compute top & bottom card rects for an ID Card 2-in-1 A4 portrait composite (in pixels). */
    fun computeIdCardTwoInOneRects(
        canvasW: Int,
        canvasH: Int,
        frontW: Int,
        frontH: Int,
        backW: Int,
        backH: Int
    ): Pair<FloatArray, FloatArray> {
        val padX = canvasW * 0.10f
        val slotW = canvasW - padX * 2f
        val slotH = canvasH * 0.36f
        val topCenterY = canvasH * 0.28f
        val botCenterY = canvasH * 0.72f

        fun fit(iw: Int, ih: Int, centerY: Float): FloatArray {
            val scale = min(slotW / max(1, iw), slotH / max(1, ih))
            val dw = iw * scale
            val dh = ih * scale
            val l = (canvasW - dw) / 2f
            val t = centerY - dh / 2f
            return floatArrayOf(l, t, l + dw, t + dh)
        }
        return fit(frontW, frontH, topCenterY) to fit(backW, backH, botCenterY)
    }

    fun formatByteSize(bytes: Long, en: Boolean): String {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe >= 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f %s", safe / (1024.0 * 1024.0), if (en) "MB" else "م.ب")
            safe >= 1024L -> String.format(java.util.Locale.US, "%d %s", (safe / 1024L).coerceAtLeast(1L), if (en) "KB" else "ك.ب")
            else -> "$safe B"
        }
    }

    fun serializeLibrary(lib: SmartPdfLibrary): String {
        val root = JsonObj()
        root.put("schema", "smartpdf-lib-v1")

        val foldersArr = JsonArr()
        lib.customFolders.take(25).forEach { f ->
            val nm = sanitizeText(f.nameAr, 40)
            if (nm.isNotEmpty()) {
                foldersArr.put(
                    JsonObj().apply {
                        put("id", sanitizeText(f.id, 40))
                        put("nameAr", nm)
                        put("nameEn", sanitizeText(f.nameEn, 40))
                        put("colorHex", f.colorHex)
                    }
                )
            }
        }
        root.put("customFolders", foldersArr)

        val docsArr = JsonArr()
        lib.docs.take(1_000).forEach { doc ->
            val pagesArr = JsonArr()
            doc.pages.take(250).forEach { p ->
                if (isSafeLocalFileName(p.imageFileName)) {
                    val q = p.effectiveQuad()
                    val cr = q.boundingCropRect()
                    pagesArr.put(
                        JsonObj().apply {
                            put("id", sanitizeText(p.id, 48))
                            put("file", p.imageFileName)
                            put("filter", p.filter.key)
                            put("rot", p.safeRotation())
                            put("cl", cr.left.toDouble())
                            put("ct", cr.top.toDouble())
                            put("cr", cr.right.toDouble())
                            put("cb", cr.bottom.toDouble())
                            put("qtlx", q.tl.x.toDouble())
                            put("qtly", q.tl.y.toDouble())
                            put("qtrx", q.tr.x.toDouble())
                            put("qtry", q.tr.y.toDouble())
                            put("qbrx", q.br.x.toDouble())
                            put("qbry", q.br.y.toDouble())
                            put("qblx", q.bl.x.toDouble())
                            put("qbly", q.bl.y.toDouble())
                            put("sig", p.hasSignature)
                            put("sigAnchor", p.signatureAnchor.key)
                            put("sigX", p.safeSigX().toDouble())
                            put("sigY", p.safeSigY().toDouble())
                            put("sigW", p.safeSigWidth().toDouble())
                        }
                    )
                }
            }
            docsArr.put(
                JsonObj().apply {
                    put("id", sanitizeText(doc.id, 48))
                    put("title", sanitizeText(doc.title, 80).ifEmpty { "Scan" })
                    put("folderId", sanitizeText(doc.folderId, 40).ifEmpty { FolderCatalog.GENERAL })
                    put("pageSize", doc.pageSize.key)
                    put("quality", doc.quality.key)
                    put("watermark", sanitizeText(doc.watermarkText, 60))
                    put("starred", doc.isStarred)
                    put("created", doc.createdAtMillis)
                    put("updated", doc.updatedAtMillis)
                    put("pages", pagesArr)
                }
            )
        }
        root.put("docs", docsArr)
        return root.toString()
    }

    fun parseLibrary(raw: String): SmartPdfLibrary? {
        if (raw.length > MAX_INDEX_BYTES) return null
        val root = JsonObj.parse(raw) ?: return null
        if (root.optString("schema") != "smartpdf-lib-v1") return null

        val folders = mutableListOf<DocFolder>()
        root.optArr("customFolders")?.let { arr ->
            for (i in 0 until min(arr.length(), 25)) {
                val o = arr.optObj(i) ?: continue
                val id = sanitizeText(o.optString("id"), 40)
                val nm = sanitizeText(o.optString("nameAr"), 40)
                if (id.isNotEmpty() && nm.isNotEmpty()) {
                    folders.add(
                        DocFolder(
                            id = id,
                            nameAr = nm,
                            nameEn = sanitizeText(o.optString("nameEn"), 40).ifEmpty { nm },
                            colorHex = o.optLong("colorHex", 0xFF0EA5E9)
                        )
                    )
                }
            }
        }

        val docs = mutableListOf<ScannedDoc>()
        root.optArr("docs")?.let { arr ->
            for (i in 0 until min(arr.length(), 1_000)) {
                val o = arr.optObj(i) ?: continue
                val id = sanitizeText(o.optString("id"), 48).ifEmpty { "doc_${UUID.randomUUID().toString().take(8)}" }
                val title = sanitizeText(o.optString("title"), 80).ifEmpty { "Scan" }
                val pages = mutableListOf<DocPage>()
                o.optArr("pages")?.let { parr ->
                    for (j in 0 until min(parr.length(), 250)) {
                        val po = parr.optObj(j) ?: continue
                        val file = po.optString("file")
                        if (!isSafeLocalFileName(file)) continue
                        val crop = CropRect(
                            left = po.optFloat("cl", 0f),
                            top = po.optFloat("ct", 0f),
                            right = po.optFloat("cr", 1f),
                            bottom = po.optFloat("cb", 1f)
                        ).normalized()
                        val hasQuad = po.keys().contains("qtlx") && po.keys().contains("qbrx")
                        val quad = if (hasQuad) {
                            DocQuad(
                                tl = NormPoint(po.optFloat("qtlx", 0f), po.optFloat("qtly", 0f)),
                                tr = NormPoint(po.optFloat("qtrx", 1f), po.optFloat("qtry", 0f)),
                                br = NormPoint(po.optFloat("qbrx", 1f), po.optFloat("qbry", 1f)),
                                bl = NormPoint(po.optFloat("qblx", 0f), po.optFloat("qbly", 1f))
                            ).sanitized()
                        } else {
                            crop.toQuad()
                        }
                        val anchor = SignatureAnchor.fromKey(po.optString("sigAnchor"))
                        val defaultSigX = when (anchor) {
                            SignatureAnchor.BOTTOM_LEFT -> 0.22f
                            SignatureAnchor.BOTTOM_CENTER -> 0.50f
                            SignatureAnchor.BOTTOM_RIGHT -> 0.78f
                        }
                        pages.add(
                            DocPage(
                                id = sanitizeText(po.optString("id"), 48).ifEmpty { "p_${UUID.randomUUID().toString().take(8)}" },
                                imageFileName = file,
                                filter = ScanFilter.fromKey(po.optString("filter")),
                                rotationDeg = po.optInt("rot", 0),
                                crop = crop,
                                quad = quad,
                                hasSignature = po.optBoolean("sig", false),
                                signatureAnchor = anchor,
                                sigCenterX = po.optFloat("sigX", defaultSigX).coerceIn(0.08f, 0.92f),
                                sigCenterY = po.optFloat("sigY", 0.88f).coerceIn(0.06f, 0.94f),
                                sigWidthFrac = po.optFloat("sigW", 0.30f).coerceIn(0.14f, 0.60f)
                            )
                        )
                    }
                }
                docs.add(
                    ScannedDoc(
                        id = id,
                        title = title,
                        folderId = sanitizeText(o.optString("folderId"), 40).ifEmpty { FolderCatalog.GENERAL },
                        pages = pages,
                        pageSize = PageSizeOption.fromKey(o.optString("pageSize")),
                        quality = PdfQuality.fromKey(o.optString("quality")),
                        watermarkText = sanitizeText(o.optString("watermark"), 60),
                        isStarred = o.optBoolean("starred", false),
                        createdAtMillis = o.optLong("created", System.currentTimeMillis()),
                        updatedAtMillis = o.optLong("updated", System.currentTimeMillis())
                    )
                )
            }
        }
        return SmartPdfLibrary(docs = docs, customFolders = folders)
    }
}
