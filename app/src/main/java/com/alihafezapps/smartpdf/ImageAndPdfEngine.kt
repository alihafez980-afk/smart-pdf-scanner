package com.alihafezapps.smartpdf

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.util.UUID
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object ImageAndPdfEngine {
    private const val MAX_IMPORT_DIM = 2200
    private const val MAX_PDF_IMPORT_PAGES = 40
    private const val DETECT_MAX_DIM = 260
    private const val CACHE_TTL_MS = 10L * 60L * 1000L

    fun docsDir(ctx: Context): File = File(ctx.filesDir, "docs").apply { mkdirs() }
    fun capturesDir(ctx: Context): File = File(ctx.cacheDir, "captures").apply { mkdirs() }
    fun exportsDir(ctx: Context): File = File(ctx.cacheDir, "exports").apply { mkdirs() }
    fun signatureFile(ctx: Context): File = File(ctx.filesDir, "user_signature.png")

    fun pageFile(ctx: Context, fileName: String): File {
        require(SmartPdfEngine.isSafeLocalFileName(fileName)) { "Unsafe filename" }
        return File(docsDir(ctx), fileName)
    }

    fun createCameraCaptureUri(ctx: Context): Pair<File, Uri> {
        val file = File(capturesDir(ctx), "cap_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.jpg")
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
        return file to uri
    }

    /** Clean stale temporary shared exports & camera captures to prevent sensitive document residue in cache. */
    fun cleanupTempCaches(ctx: Context, forceAll: Boolean = false): Long {
        val now = System.currentTimeMillis()
        var freed = 0L
        listOf(capturesDir(ctx), exportsDir(ctx)).forEach { dir ->
            dir.listFiles()?.forEach { f ->
                if (f.isFile && (forceAll || now - f.lastModified() > CACHE_TTL_MS)) {
                    val sz = f.length()
                    if (f.delete()) freed += sz
                }
            }
        }
        return freed
    }

    /** Delete any unreferenced orphan page images inside files/docs/ that are not part of the active library. */
    fun cleanupOrphanPages(ctx: Context, library: SmartPdfLibrary) {
        val referenced = library.docs.flatMap { d -> d.pages.map { it.imageFileName } }.toHashSet()
        val now = System.currentTimeMillis()
        docsDir(ctx).listFiles()?.forEach { f ->
            // Leave very recently created files (< 2 minutes) alone in case an import/ID dialog is in progress
            if (f.isFile && !referenced.contains(f.name) && now - f.lastModified() > 120_000L) {
                runCatching { f.delete() }
            }
        }
    }

    /** Import an image URI (camera or gallery), auto-fixing all 8 EXIF orientations & preventing OOM. */
    fun importImageFromUri(ctx: Context, uri: Uri): String? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val sample = computeInSampleSize(bounds.outWidth, bounds.outHeight, MAX_IMPORT_DIM)
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            ?: return null

        val exifOrient = runCatching {
            ctx.contentResolver.openInputStream(uri)?.use { ins ->
                ExifInterface(ins).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            } ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val oriented = applyExifOrientation(raw, exifOrient)
        val scaled = scaleDownIfNeeded(oriented, MAX_IMPORT_DIM)
        val fileName = "pg_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.jpg"
        val outFile = pageFile(ctx, fileName)
        FileOutputStream(outFile).use { fos ->
            scaled.compress(Bitmap.CompressFormat.JPEG, 92, fos)
        }
        scaled.recycle()
        fileName
    }.getOrNull()

    private fun applyExifOrientation(src: Bitmap, orientation: Int): Bitmap {
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { m.postRotate(90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { m.postRotate(270f); m.postScale(-1f, 1f) }
            else -> return src
        }
        val out = Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
        if (out !== src) src.recycle()
        return out
    }

    /** Import an image file already written locally (e.g. from TakePicture). */
    fun importImageFromFile(ctx: Context, file: File): String? {
        if (!file.exists() || file.length() <= 0L) return null
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
        val res = importImageFromUri(ctx, uri)
        runCatching { file.delete() }
        return res
    }

    /** Automatically detect document 4-corner quadrilateral (Adobe Scan style) from a stored page file. */
    fun detectDocumentQuad(ctx: Context, fileName: String, rotationDeg: Int = 0): DocQuad = runCatching {
        val f = pageFile(ctx, fileName)
        if (!f.exists()) return DocQuad.FULL
        val raw = decodeFileDownsampled(f, DETECT_MAX_DIM) ?: return DocQuad.FULL
        val rot = ((rotationDeg % 360) + 360) % 360 / 90 * 90
        val bmp = if (rot != 0) {
            val m = Matrix().apply { postRotate(rot.toFloat()) }
            val r = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
            if (r !== raw) raw.recycle()
            r
        } else raw

        val w = bmp.width
        val h = bmp.height
        val pixels = IntArray(w * h)
        bmp.getPixels(pixels, 0, w, 0, 0, w, h)
        bmp.recycle()

        val gray = IntArray(w * h)
        for (i in pixels.indices) {
            val px = pixels[i]
            val r = (px shr 16) and 0xFF
            val g = (px shr 8) and 0xFF
            val b = px and 0xFF
            gray[i] = (r * 77 + g * 150 + b * 29) shr 8
        }
        DocumentEdgeDetector.detectFromGrayscale(gray, w, h)
    }.getOrDefault(DocQuad.FULL)

    /** Import pages from an existing PDF using Android's built-in PdfRenderer (100% offline). */
    fun importPdfPagesFromUri(ctx: Context, uri: Uri): List<String> = runCatching {
        val result = mutableListOf<String>()
        ctx.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                val count = min(renderer.pageCount, MAX_PDF_IMPORT_PAGES)
                for (i in 0 until count) {
                    renderer.openPage(i).use { page ->
                        val scale = min(1500f / max(1, page.width), 1500f / max(1, page.height)).coerceIn(1f, 3f)
                        val w = (page.width * scale).roundToInt().coerceIn(300, 1800)
                        val h = (page.height * scale).roundToInt().coerceIn(300, 2400)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                        val fileName = "pdf_${System.currentTimeMillis()}_${i}_${UUID.randomUUID().toString().take(4)}.jpg"
                        FileOutputStream(pageFile(ctx, fileName)).use { fos ->
                            bmp.compress(Bitmap.CompressFormat.JPEG, 90, fos)
                        }
                        bmp.recycle()
                        result.add(fileName)
                    }
                }
            }
        }
        result
    }.getOrDefault(emptyList())

    /** Combine front + back ID Card / Passport images onto a single crisp A4 sheet. */
    fun composeIdCardTwoInOne(ctx: Context, frontFile: String, backFile: String): String? = runCatching {
        val fBmp = decodeFileDownsampled(pageFile(ctx, frontFile), 1400) ?: return null
        val bBmp = decodeFileDownsampled(pageFile(ctx, backFile), 1400) ?: run {
            fBmp.recycle()
            return null
        }
        val a4W = 1488
        val a4H = 2105
        val out = Bitmap.createBitmap(a4W, a4H, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)

        val (topRect, botRect) = SmartPdfEngine.computeIdCardTwoInOneRects(
            a4W, a4H, fBmp.width, fBmp.height, bBmp.width, bBmp.height
        )
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.argb(60, 100, 116, 139)
            strokeWidth = 3f
        }

        val rTop = RectF(topRect[0], topRect[1], topRect[2], topRect[3])
        val rBot = RectF(botRect[0], botRect[1], botRect[2], botRect[3])
        canvas.drawBitmap(fBmp, null, rTop, paint)
        canvas.drawRect(rTop, borderPaint)
        canvas.drawBitmap(bBmp, null, rBot, paint)
        canvas.drawRect(rBot, borderPaint)

        val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(45, 148, 163, 184)
            strokeWidth = 2f
        }
        canvas.drawLine(a4W * 0.12f, a4H / 2f, a4W * 0.88f, a4H / 2f, guidePaint)

        fBmp.recycle()
        bBmp.recycle()

        val outName = "id2in1_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(5)}.jpg"
        FileOutputStream(pageFile(ctx, outName)).use { fos ->
            out.compress(Bitmap.CompressFormat.JPEG, 92, fos)
        }
        out.recycle()
        outName
    }.getOrNull()

    /**
     * Render a DocPage with:
     * 1) Rotation (0/90/180/270)
     * 2) 4-Point Perspective Dewarp (Matrix.setPolyToPoly) from DocQuad
     * 3) Document enhancement filter (Magic / B&W / Grayscale / Lighten / Original)
     * 4) Free-positioned handwritten signature PNG overlay
     */
    fun renderProcessedPage(
        ctx: Context,
        page: DocPage,
        maxDimPx: Int,
        signatureBitmap: Bitmap? = null,
        applyQuad: Boolean = true
    ): Bitmap? = runCatching {
        val f = pageFile(ctx, page.imageFileName)
        if (!f.exists()) return null
        val base = decodeFileDownsampled(f, maxDimPx) ?: return null

        // 1. Apply rotation first so DocQuad coordinates always match the user's viewed orientation
        val rotDeg = page.safeRotation()
        val rotated = if (rotDeg != 0) {
            val m = Matrix().apply { postRotate(rotDeg.toFloat()) }
            val r = Bitmap.createBitmap(base, 0, 0, base.width, base.height, m, true)
            if (r !== base) base.recycle()
            r
        } else base

        // 2. Apply 4-point perspective dewarp if quad is non-full
        val quad = if (applyQuad) page.effectiveQuad() else DocQuad.FULL
        val warped = if (!quad.isFull && quad.isConvex()) {
            perspectiveDewarp(rotated, quad, maxDimPx)
        } else rotated
        if (warped !== rotated) rotated.recycle()

        // 3. Apply document enhancement filter
        val filtered = Bitmap.createBitmap(warped.width, warped.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(filtered)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        colorMatrixForFilter(page.filter)?.let { cm ->
            paint.colorFilter = ColorMatrixColorFilter(cm)
        }
        canvas.drawBitmap(warped, 0f, 0f, paint)
        warped.recycle()

        // 4. Overlay handwritten signature at user's exact dragged position & chosen size
        if (page.hasSignature && signatureBitmap != null && !signatureBitmap.isRecycled) {
            val sigW = (filtered.width * page.safeSigWidth()).coerceIn(64f, filtered.width * 0.70f)
            val sigAspect = signatureBitmap.height.toFloat() / max(1, signatureBitmap.width).toFloat()
            val sigH = (sigW * sigAspect).coerceAtMost(filtered.height * 0.35f)
            val cx = page.safeSigX() * filtered.width
            val cy = page.safeSigY() * filtered.height
            val left = (cx - sigW / 2f).coerceIn(0f, (filtered.width - sigW).coerceAtLeast(0f))
            val top = (cy - sigH / 2f).coerceIn(0f, (filtered.height - sigH).coerceAtLeast(0f))
            val dst = RectF(left, top, left + sigW, top + sigH)
            canvas.drawBitmap(signatureBitmap, null, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        }

        filtered
    }.getOrNull()

    /** Hardware-accelerated 4-point projective warp turning an angled desk photo into a flat rectangle. */
    private fun perspectiveDewarp(src: Bitmap, quad: DocQuad, maxDimPx: Int): Bitmap {
        val sw = src.width.toFloat()
        val sh = src.height.toFloat()
        val tlX = quad.tl.x * sw; val tlY = quad.tl.y * sh
        val trX = quad.tr.x * sw; val trY = quad.tr.y * sh
        val brX = quad.br.x * sw; val brY = quad.br.y * sh
        val blX = quad.bl.x * sw; val blY = quad.bl.y * sh

        val topW = hypot((trX - tlX).toDouble(), (trY - tlY).toDouble())
        val botW = hypot((brX - blX).toDouble(), (brY - blY).toDouble())
        val leftH = hypot((blX - tlX).toDouble(), (blY - tlY).toDouble())
        val rightH = hypot((brX - trX).toDouble(), (brY - trY).toDouble())

        var outW = max(topW, botW).roundToInt().coerceAtLeast(64)
        var outH = max(leftH, rightH).roundToInt().coerceAtLeast(64)
        val maxSide = max(outW, outH)
        if (maxSide > maxDimPx) {
            val scale = maxDimPx.toFloat() / maxSide.toFloat()
            outW = (outW * scale).roundToInt().coerceAtLeast(64)
            outH = (outH * scale).roundToInt().coerceAtLeast(64)
        }

        val srcPts = floatArrayOf(tlX, tlY, trX, trY, brX, brY, blX, blY)
        val dstPts = floatArrayOf(0f, 0f, outW.toFloat(), 0f, outW.toFloat(), outH.toFloat(), 0f, outH.toFloat())
        val matrix = Matrix()
        if (!matrix.setPolyToPoly(srcPts, 0, dstPts, 0, 4)) {
            return src
        }
        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(src, matrix, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        return out
    }

    private fun colorMatrixForFilter(filter: ScanFilter): ColorMatrix? = when (filter) {
        ScanFilter.ORIGINAL -> null
        ScanFilter.MAGIC -> {
            val contrast = 1.38f
            val translate = -28f
            val cmContrast = ColorMatrix(
                floatArrayOf(
                    contrast, 0f, 0f, 0f, translate,
                    0f, contrast, 0f, 0f, translate,
                    0f, 0f, contrast, 0f, translate,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            val sat = ColorMatrix().apply { setSaturation(1.18f) }
            cmContrast.postConcat(sat)
            cmContrast
        }
        ScanFilter.BW_DOC -> {
            val gray = ColorMatrix().apply { setSaturation(0f) }
            val contrast = 2.45f
            val translate = -165f
            val hi = ColorMatrix(
                floatArrayOf(
                    contrast, 0f, 0f, 0f, translate,
                    0f, contrast, 0f, 0f, translate,
                    0f, 0f, contrast, 0f, translate,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            gray.postConcat(hi)
            gray
        }
        ScanFilter.GRAYSCALE -> {
            val gray = ColorMatrix().apply { setSaturation(0f) }
            val boost = ColorMatrix(
                floatArrayOf(
                    1.18f, 0f, 0f, 0f, -12f,
                    0f, 1.18f, 0f, 0f, -12f,
                    0f, 0f, 1.18f, 0f, -12f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            gray.postConcat(boost)
            gray
        }
        ScanFilter.LIGHTEN -> {
            ColorMatrix(
                floatArrayOf(
                    1.16f, 0f, 0f, 0f, 18f,
                    0f, 1.16f, 0f, 0f, 18f,
                    0f, 0f, 1.16f, 0f, 18f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        }
    }

    /** Export ScannedDoc to a clean, compressed multi-page PDF document. */
    fun exportDocumentToPdf(ctx: Context, doc: ScannedDoc, outStream: OutputStream): Boolean {
        if (doc.pages.isEmpty()) return false
        val sigBmp = loadSignatureBitmap(ctx)
        val pdf = PdfDocument()
        try {
            val wm = SmartPdfEngine.sanitizeText(doc.watermarkText, 60)
            val wmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(46, 30, 41, 59)
                textSize = 42f
                textAlign = Paint.Align.CENTER
                isFakeBoldText = true
            }
            val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

            doc.pages.forEachIndexed { idx, page ->
                val rendered = renderProcessedPage(ctx, page, doc.quality.maxDimPx, sigBmp) ?: return@forEachIndexed
                val baos = ByteArrayOutputStream()
                rendered.compress(Bitmap.CompressFormat.JPEG, doc.quality.jpegQuality, baos)
                val imgW = rendered.width
                val imgH = rendered.height
                rendered.recycle()

                val jpgBytes = baos.toByteArray()
                val compactBmp = BitmapFactory.decodeByteArray(jpgBytes, 0, jpgBytes.size) ?: return@forEachIndexed

                val spec = SmartPdfEngine.computePageDrawSpec(imgW, imgH, doc.pageSize)
                val pageInfo = PdfDocument.PageInfo.Builder(spec.pageWidthPt, spec.pageHeightPt, idx + 1).create()
                val pdfPage = pdf.startPage(pageInfo)
                val canvas = pdfPage.canvas
                canvas.drawColor(Color.WHITE)

                val dst = RectF(
                    spec.drawLeft,
                    spec.drawTop,
                    spec.drawLeft + spec.drawWidth,
                    spec.drawTop + spec.drawHeight
                )
                canvas.drawBitmap(compactBmp, null, dst, bmpPaint)
                compactBmp.recycle()

                if (wm.isNotEmpty()) {
                    canvas.save()
                    canvas.rotate(-34f, spec.pageWidthPt / 2f, spec.pageHeightPt / 2f)
                    canvas.drawText(wm, spec.pageWidthPt / 2f, spec.pageHeightPt / 2f, wmPaint)
                    canvas.restore()
                }
                pdf.finishPage(pdfPage)
            }
            pdf.writeTo(outStream)
            return true
        } catch (_: Throwable) {
            return false
        } finally {
            pdf.close()
            sigBmp?.recycle()
        }
    }

    fun createShareablePdfFile(ctx: Context, doc: ScannedDoc): File? {
        cleanupTempCaches(ctx, forceAll = false)
        val safeName = SmartPdfEngine.sanitizeExportFileName(doc.title, "pdf")
        val target = File(exportsDir(ctx), safeName)
        return try {
            FileOutputStream(target).use { fos ->
                if (exportDocumentToPdf(ctx, doc, fos)) target else null
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun createShareableJpgFile(ctx: Context, page: DocPage, title: String, quality: PdfQuality): File? {
        cleanupTempCaches(ctx, forceAll = false)
        val sigBmp = loadSignatureBitmap(ctx)
        return try {
            val bmp = renderProcessedPage(ctx, page, quality.maxDimPx, sigBmp) ?: return null
            val safeName = SmartPdfEngine.sanitizeExportFileName(title, "jpg")
            val target = File(exportsDir(ctx), safeName)
            FileOutputStream(target).use { fos ->
                bmp.compress(Bitmap.CompressFormat.JPEG, quality.jpegQuality, fos)
            }
            bmp.recycle()
            target
        } catch (_: Throwable) {
            null
        } finally {
            sigBmp?.recycle()
        }
    }

    fun shareFile(ctx: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(file.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { ctx.startActivity(chooser) }
    }

    fun saveSignatureFromStrokes(
        ctx: Context,
        strokes: List<List<Pair<Float, Float>>>,
        inkColorArgb: Int
    ): Boolean = runCatching {
        if (strokes.isEmpty()) return false
        val w = 900
        val h = 360
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColorArgb
            style = Paint.Style.STROKE
            strokeWidth = 10f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        for (stroke in strokes) {
            if (stroke.size == 1) {
                canvas.drawPoint(stroke[0].first * w, stroke[0].second * h, paint)
            } else if (stroke.size > 1) {
                val path = Path()
                path.moveTo(stroke[0].first * w, stroke[0].second * h)
                for (i in 1 until stroke.size) {
                    val prev = stroke[i - 1]
                    val curr = stroke[i]
                    val mx = (prev.first + curr.first) * 0.5f * w
                    val my = (prev.second + curr.second) * 0.5f * h
                    path.quadTo(prev.first * w, prev.second * h, mx, my)
                }
                val last = stroke.last()
                path.lineTo(last.first * w, last.second * h)
                canvas.drawPath(path, paint)
            }
        }
        FileOutputStream(signatureFile(ctx)).use { fos ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        bmp.recycle()
        true
    }.getOrDefault(false)

    fun loadSignatureBitmap(ctx: Context): Bitmap? = runCatching {
        val f = signatureFile(ctx)
        if (!f.exists()) null else BitmapFactory.decodeFile(f.absolutePath)
    }.getOrNull()

    fun hasSavedSignature(ctx: Context): Boolean = signatureFile(ctx).exists()

    fun deleteSavedSignature(ctx: Context) {
        runCatching { signatureFile(ctx).delete() }
    }

    fun deletePageFiles(ctx: Context, fileNames: List<String>) {
        fileNames.forEach { fn ->
            if (SmartPdfEngine.isSafeLocalFileName(fn)) {
                runCatching { pageFile(ctx, fn).delete() }
            }
        }
    }

    fun totalStorageBytes(ctx: Context): Long =
        docsDir(ctx).listFiles()?.sumOf { it.length() } ?: 0L

    fun decodeFileDownsampled(file: File, maxDimPx: Int): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDimPx)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bmp = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
        scaleDownIfNeeded(bmp, maxDimPx)
    }.getOrNull()

    private fun computeInSampleSize(w: Int, h: Int, maxDim: Int): Int {
        var sample = 1
        val maxSide = max(w, h)
        while (maxSide / sample > maxDim * 2) {
            sample *= 2
        }
        return sample
    }

    private fun scaleDownIfNeeded(bmp: Bitmap, maxDim: Int): Bitmap {
        val maxSide = max(bmp.width, bmp.height)
        if (maxSide <= maxDim) return bmp
        val ratio = maxDim.toFloat() / maxSide.toFloat()
        val nw = (bmp.width * ratio).roundToInt().coerceAtLeast(1)
        val nh = (bmp.height * ratio).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(bmp, nw, nh, true)
        if (scaled !== bmp) bmp.recycle()
        return scaled
    }
}
