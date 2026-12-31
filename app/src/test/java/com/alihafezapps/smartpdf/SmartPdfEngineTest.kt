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
}
