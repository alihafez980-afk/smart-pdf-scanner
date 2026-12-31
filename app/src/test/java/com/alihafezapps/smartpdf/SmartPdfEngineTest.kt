package com.alihafezapps.smartpdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartPdfEngineTest {

    @Test
    fun exportFileNameSanitizationPreventsPathTraversal() {
        assertEquals("عقد_إيجار.pdf", SmartPdfEngine.sanitizeExportFileName("عقد_إيجار", "pdf"))
        val tricky = SmartPdfEngine.sanitizeExportFileName("../../etc/passwd:evil*name", "pdf")
        assertFalse(tricky.contains(".."))
        assertFalse(tricky.contains("/"))
        assertFalse(tricky.contains("\\"))
        assertTrue(tricky.endsWith(".pdf"))

        assertTrue(SmartPdfEngine.isSafeLocalFileName("pg_1765000000_ab12cd.jpg"))
        assertFalse(SmartPdfEngine.isSafeLocalFileName("../secret.jpg"))
        assertFalse(SmartPdfEngine.isSafeLocalFileName("sub/dir.jpg"))
        assertFalse(SmartPdfEngine.isSafeLocalFileName(""))
    }

    @Test
    fun cropRectNormalizesAndEnforcesMinDimensions() {
        val c1 = CropRect(-0.5f, -0.2f, 1.5f, 1.2f).normalized()
        assertEquals(0f, c1.left, 0.001f)
        assertEquals(0f, c1.top, 0.001f)
        assertEquals(1f, c1.right, 0.001f)
        assertEquals(1f, c1.bottom, 0.001f)
        assertTrue(c1.isFull)

        val inverted = CropRect(0.7f, 0.6f, 0.2f, 0.1f).normalized()
        assertTrue(inverted.right - inverted.left >= 0.099f)
        assertTrue(inverted.bottom - inverted.top >= 0.099f)
    }

    @Test
    fun pageReorderingAndPdfLayoutComputationAreAccurate() {
        val pages = listOf(
            DocPage("p1", "a.jpg"),
            DocPage("p2", "b.jpg"),
            DocPage("p3", "c.jpg")
        )
        val moved = SmartPdfEngine.movePage(pages, 2, 0)
        assertEquals(listOf("p3", "p1", "p2"), moved.map { it.id })

        // Portrait A4
        val a4Portrait = SmartPdfEngine.computePageDrawSpec(1000, 1414, PageSizeOption.A4)
        assertEquals(595, a4Portrait.pageWidthPt)
        assertEquals(842, a4Portrait.pageHeightPt)
        assertTrue(a4Portrait.drawLeft >= 17.5f)

        // Landscape auto-rotates A4 sheet to 842 x 595
        val a4Landscape = SmartPdfEngine.computePageDrawSpec(1600, 1000, PageSizeOption.A4)
        assertEquals(842, a4Landscape.pageWidthPt)
        assertEquals(595, a4Landscape.pageHeightPt)

        // Fit image keeps aspect ratio
        val fit = SmartPdfEngine.computePageDrawSpec(1200, 1800, PageSizeOption.FIT_IMAGE)
        assertEquals(595, fit.pageWidthPt)
        assertEquals(893, fit.pageHeightPt)
    }

    @Test
    fun idCardTwoInOnePlacesFrontAndBackWithoutOverlap() {
        val (top, bot) = SmartPdfEngine.computeIdCardTwoInOneRects(1488, 2105, 1000, 630, 1000, 630)
        assertTrue(top[0] >= 0f && top[2] <= 1488f)
        assertTrue(bot[0] >= 0f && bot[2] <= 1488f)
        assertTrue("Front card must sit cleanly above back card", top[3] < bot[1])
    }

    @Test
    fun libraryJsonRoundTripAndMalformedRejection() {
        val original = SmartPdfLibrary(
            docs = listOf(
                ScannedDoc(
                    id = "doc1",
                    title = "الهوية الوطنية",
                    folderId = FolderCatalog.IDS,
                    pages = listOf(
                        DocPage(
                            id = "p1",
                            imageFileName = "pg_1001.jpg",
                            filter = ScanFilter.BW_DOC,
                            rotationDeg = 90,
                            crop = CropRect(0.05f, 0.05f, 0.95f, 0.95f),
                            hasSignature = true,
                            signatureAnchor = SignatureAnchor.BOTTOM_LEFT
                        )
                    ),
                    pageSize = PageSizeOption.A4,
                    quality = PdfQuality.HIGH,
                    watermarkText = "نسخة للمراجعة",
                    isStarred = true
                )
            ),
            customFolders = listOf(DocFolder("fld_tax", "الضرائب", "Taxes", 0xFF10B981))
        )

        val json = SmartPdfEngine.serializeLibrary(original)
        val parsed = SmartPdfEngine.parseLibrary(json)
        assertNotNull(parsed)
        assertEquals(1, parsed!!.docs.size)
        assertEquals("الهوية الوطنية", parsed.docs.first().title)
        assertEquals(ScanFilter.BW_DOC, parsed.docs.first().pages.first().filter)
        assertEquals(90, parsed.docs.first().pages.first().safeRotation())
        assertTrue(parsed.docs.first().pages.first().hasSignature)
        assertEquals(SignatureAnchor.BOTTOM_LEFT, parsed.docs.first().pages.first().signatureAnchor)
        assertEquals("نسخة للمراجعة", parsed.docs.first().watermarkText)
        assertEquals(1, parsed.customFolders.size)

        // Reject invalid schema or path-traversal filenames
        assertNull(SmartPdfEngine.parseLibrary("not json"))
        assertNull(SmartPdfEngine.parseLibrary("""{"schema":"other"}"""))
        val traversalJson = """{"schema":"smartpdf-lib-v1","docs":[{"id":"d1","title":"X","pages":[{"id":"p1","file":"../evil.jpg"}]}]}"""
        val sanitized = SmartPdfEngine.parseLibrary(traversalJson)
        assertNotNull(sanitized)
        assertTrue(sanitized!!.docs.first().pages.isEmpty())
    }

    @Test
    fun pinSecurityAndUpdateCheckerValidation() {
        assertTrue(PinSecurity.isValidPinFormat("2580"))
        assertTrue(PinSecurity.isValidPinFormat("٢٥٨٠"))
        assertFalse(PinSecurity.isValidPinFormat("12"))
        val salt = PinSecurity.generateSalt()
        val hash = PinSecurity.hashPin("2580", salt)
        assertTrue(PinSecurity.verifyHash("٢٥٨٠", salt, hash))
        assertFalse(PinSecurity.verifyHash("0000", salt, hash))
        assertEquals(30_000L, PinSecurity.lockoutDurationMs(5))

        assertTrue(AppUpdateChecker.isTrustedUpdateUrl("https://alihafezapps.com/apps/smart-pdf.html"))
        assertTrue(AppUpdateChecker.isTrustedUpdateUrl("https://github.com/alihafez980-afk/ali-apps/releases/download/smart-pdf-1.0.0/smart-pdf-1.0.0.apk"))
        assertFalse(AppUpdateChecker.isTrustedUpdateUrl("http://alihafezapps.com/apps/smart-pdf.html"))
        assertFalse(AppUpdateChecker.isTrustedUpdateUrl("https://evil.example.com/app.apk"))
        assertTrue(AppUpdateChecker.isNewerVersion("1.1.0", "1.0.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("1.0.0", "1.0.0"))
    }

    @Test
    fun docQuadSanitizesCornerOrderAndRejectsSelfIntersectingBowtie() {
        // Scrambled valid rectangle should reorder into TL, TR, BR, BL
        val scrambled = DocQuad(
            tl = NormPoint(0.85f, 0.85f),
            tr = NormPoint(0.15f, 0.85f),
            br = NormPoint(0.15f, 0.15f),
            bl = NormPoint(0.85f, 0.15f)
        ).sanitized()
        assertEquals(0.15f, scrambled.tl.x, 0.001f)
        assertEquals(0.15f, scrambled.tl.y, 0.001f)
        assertEquals(0.85f, scrambled.tr.x, 0.001f)
        assertEquals(0.15f, scrambled.tr.y, 0.001f)
        assertEquals(0.85f, scrambled.br.x, 0.001f)
        assertEquals(0.85f, scrambled.br.y, 0.001f)
        assertEquals(0.15f, scrambled.bl.x, 0.001f)
        assertEquals(0.85f, scrambled.bl.y, 0.001f)
        assertTrue(scrambled.isConvex())
        assertEquals(0.49f, scrambled.area(), 0.005f)

        // Degenerate tiny area must fall back safely to DocQuad.FULL
        val tiny = DocQuad(
            tl = NormPoint(0.50f, 0.50f),
            tr = NormPoint(0.52f, 0.50f),
            br = NormPoint(0.52f, 0.52f),
            bl = NormPoint(0.50f, 0.52f)
        ).sanitized()
        assertTrue(tiny.isFull)
    }

    @Test
    fun autoDocumentEdgeDetectorFindsTiltedPaperAndFallsBackOnUniformFrame() {
        val w = 200
        val h = 260
        // 1. Synthetic tilted white document trapezoid sitting on a dark desk
        val gray = IntArray(w * h) { 38 }
        val tlX = 36f; val tlY = 34f
        val trX = 164f; val trY = 44f
        val brX = 176f; val brY = 226f
        val blX = 24f; val blY = 216f

        fun cross(ax: Float, ay: Float, bx: Float, by: Float, px: Float, py: Float): Float =
            (bx - ax) * (py - ay) - (by - ay) * (px - ax)

        for (y in 0 until h) {
            for (x in 0 until w) {
                val px = x.toFloat()
                val py = y.toFloat()
                val inside = cross(tlX, tlY, trX, trY, px, py) >= 0f &&
                    cross(trX, trY, brX, brY, px, py) >= 0f &&
                    cross(brX, brY, blX, blY, px, py) >= 0f &&
                    cross(blX, blY, tlX, tlY, px, py) >= 0f
                if (inside) {
                    // Bright paper with subtle simulated dark text lines
                    val isTextLine = (y in 70..190 && (y % 14 in 0..2) && x in 55..145)
                    gray[y * w + x] = if (isTextLine) 95 else 235
                }
            }
        }

        val detected = DocumentEdgeDetector.detectFromGrayscale(gray, w, h)
        assertFalse("Should detect tilted paper instead of full frame", detected.isFull)
        assertTrue("Detected quad must be convex", detected.isConvex())
        assertEquals(tlX / w, detected.tl.x, 0.04f)
        assertEquals(tlY / h, detected.tl.y, 0.04f)
        assertEquals(trX / w, detected.tr.x, 0.04f)
        assertEquals(trY / h, detected.tr.y, 0.04f)
        assertEquals(brX / w, detected.br.x, 0.04f)
        assertEquals(brY / h, detected.br.y, 0.04f)
        assertEquals(blX / w, detected.bl.x, 0.04f)
        assertEquals(blY / h, detected.bl.y, 0.04f)

        // 2. Uniform white frame (no visible desk borders) must safely return DocQuad.FULL
        val uniformWhite = IntArray(w * h) { 240 }
        val fallback = DocumentEdgeDetector.detectFromGrayscale(uniformWhite, w, h)
        assertTrue("Uniform frame should fall back to FULL", fallback.isFull)
    }

    @Test
    fun libraryJsonPreservesQuadAndFreeSignatureAndReadsV100Legacy() {
        val customQuad = DocQuad(
            tl = NormPoint(0.12f, 0.10f),
            tr = NormPoint(0.88f, 0.14f),
            br = NormPoint(0.92f, 0.90f),
            bl = NormPoint(0.08f, 0.86f)
        )
        val lib = SmartPdfLibrary(
            docs = listOf(
                ScannedDoc(
                    id = "doc_v110",
                    title = "عقد موقع",
                    pages = listOf(
                        DocPage(
                            id = "p1",
                            imageFileName = "pg_2001.jpg",
                            crop = customQuad.boundingCropRect(),
                            quad = customQuad,
                            hasSignature = true,
                            sigCenterX = 0.37f,
                            sigCenterY = 0.62f,
                            sigWidthFrac = 0.42f
                        )
                    )
                )
            )
        )
        val serialized = SmartPdfEngine.serializeLibrary(lib)
        val parsed = SmartPdfEngine.parseLibrary(serialized)
        assertNotNull(parsed)
        val p = parsed!!.docs.first().pages.first()
        assertEquals(0.12f, p.quad.tl.x, 0.002f)
        assertEquals(0.92f, p.quad.br.x, 0.002f)
        assertEquals(0.37f, p.sigCenterX, 0.002f)
        assertEquals(0.62f, p.sigCenterY, 0.002f)
        assertEquals(0.42f, p.sigWidthFrac, 0.002f)

        // Backwards compatibility: v1.0.0 JSON without quad/sigX fields
        val legacyV100 = """{"schema":"smartpdf-lib-v1","docs":[{"id":"old1","title":"Old Doc","pages":[{"id":"p1","file":"pg_old.jpg","cl":0.1,"ct":0.1,"cr":0.9,"cb":0.9,"sig":true,"sigAnchor":"bl"}]}]}"""
        val legacyParsed = SmartPdfEngine.parseLibrary(legacyV100)
        assertNotNull(legacyParsed)
        val lp = legacyParsed!!.docs.first().pages.first()
        assertEquals(0.1f, lp.quad.tl.x, 0.002f)
        assertEquals(0.9f, lp.quad.br.y, 0.002f)
        assertEquals(0.22f, lp.sigCenterX, 0.002f)
        assertEquals(0.88f, lp.sigCenterY, 0.002f)
    }

    @Test
    fun autoEdgeDetectorArgbFindsDarkColoredNotebookOnBrightStripedBackground() {
        val w = 220
        val h = 280
        fun rgb(r: Int, g: Int, b: Int): Int = (0xFF shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)
        val pixels = IntArray(w * h)
        // Bright striped bedsheet + dark brown blanket in top-left corner + dark shadow at bottom
        for (y in 0 until h) {
            for (x in 0 until w) {
                val stripe = ((x + y) % 14) < 3
                var c = if (stripe) rgb(188, 194, 190) else rgb(214, 218, 216)
                if (x + y < 120) c = rgb(58, 34, 18) // dark brown blanket top-left
                if (y > 264) c = rgb(16, 16, 18) // bottom shadow
                pixels[y * w + x] = c
            }
        }
        // Dark purple notebook in the middle with subtle white logo text
        val tlX = 48f; val tlY = 70f
        val trX = 172f; val trY = 66f
        val brX = 180f; val brY = 250f
        val blX = 44f; val blY = 246f
        fun cross(ax: Float, ay: Float, bx: Float, by: Float, px: Float, py: Float): Float =
            (bx - ax) * (py - ay) - (by - ay) * (px - ax)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val px = x.toFloat(); val py = y.toFloat()
                val inside = cross(tlX, tlY, trX, trY, px, py) >= 0f &&
                    cross(trX, trY, brX, brY, px, py) >= 0f &&
                    cross(brX, brY, blX, blY, px, py) >= 0f &&
                    cross(blX, blY, tlX, tlY, px, py) >= 0f
                if (inside) {
                    val isLogo = (y in 150..168 && x in 80..140 && (x % 4 < 2))
                    pixels[y * w + x] = if (isLogo) rgb(210, 210, 220) else rgb(76, 62, 112)
                }
            }
        }

        val detected = DocumentEdgeDetector.detectFromArgb(pixels, w, h)
        assertFalse("Should lock onto the purple notebook, not the full frame", detected.isFull)
        assertTrue("Detected quad must be convex", detected.isConvex())
        assertEquals(tlX / w, detected.tl.x, 0.035f)
        assertEquals(tlY / h, detected.tl.y, 0.035f)
        assertEquals(trX / w, detected.tr.x, 0.035f)
        assertEquals(trY / h, detected.tr.y, 0.035f)
        assertEquals(brX / w, detected.br.x, 0.035f)
        assertEquals(brY / h, detected.br.y, 0.035f)
        assertEquals(blX / w, detected.bl.x, 0.035f)
        assertEquals(blY / h, detected.bl.y, 0.035f)
    }
}
