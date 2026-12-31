package com.alihafezapps.smartpdf

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure-Kotlin, zero-native-bloat Automatic Document Edge Detector (Adobe Scan style — v1.1.1).
 *
 * Handles BOTH classic white-paper-on-dark-desk AND colored/dark documents/notebooks/IDs on
 * bright or patterned backgrounds (striped sheets, wood tables, mixed blankets/shadows):
 * 1. 3x3 RGB smoothing to suppress fabric stripes, paper grain, and sensor noise.
 * 2. Multi-channel Color Sobel gradient (max across R, G, B) so colored edges on light/gray
 *    backgrounds remain razor-sharp even when luminance is similar.
 * 3. Multi-strategy candidate generation:
 *    - Strategy A: Center-outward Chromaticity + RGB region growing + internal hole-fill
 *      (isolates any document centered in the viewfinder while preserving interior text/logos).
 *    - Strategy B: Dual-polarity Otsu luminance border flood-fill (both bright-on-dark and
 *      dark-on-light scenes).
 *    Each mask's boundary is fitted with 4 trimmed least-squares straight lines and intersected.
 * 4. Unified Document Quad Scorer: enforces convexity, plausible area (10%–94%), realistic
 *    interior angles (48°–132°), center coverage, and high perpendicular Sobel edge support +
 *    interior-vs-exterior color contrast across all 4 sides (penalizing raw screen edges).
 * 5. Outward Sobel Edge-Snap Refinement: shifts each winning side by [-2..+5]px along its normal
 *    to lock onto the exact millimeter peak of the document border.
 */
object DocumentEdgeDetector {

    /** Primary entry point using full ARGB pixels for color-aware Adobe-Scan detection. */
    fun detectFromArgb(pixels: IntArray, width: Int, height: Int): DocQuad {
        if (width < 24 || height < 24 || pixels.size < width * height) return DocQuad.FULL
        val n = width * height
        val rawR = IntArray(n)
        val rawG = IntArray(n)
        val rawB = IntArray(n)
        for (i in 0 until n) {
            val px = pixels[i]
            rawR[i] = (px shr 16) and 0xFF
            rawG[i] = (px shr 8) and 0xFF
            rawB[i] = px and 0xFF
        }
        return detectCore(rawR, rawG, rawB, width, height)
    }

    /** Backwards-compatible grayscale entry point (delegates to the same multi-strategy engine). */
    fun detectFromGrayscale(gray: IntArray, width: Int, height: Int): DocQuad {
        if (width < 24 || height < 24 || gray.size < width * height) return DocQuad.FULL
        val n = width * height
        val ch = IntArray(n) { gray[it].coerceIn(0, 255) }
        return detectCore(ch, ch, ch, width, height)
    }

    private fun detectCore(rawR: IntArray, rawG: IntArray, rawB: IntArray, w: Int, h: Int): DocQuad {
        val n = w * h
        val rCh = boxBlur3(rawR, w, h)
        val gCh = if (rawG === rawR) rCh else boxBlur3(rawG, w, h)
        val bCh = if (rawB === rawR) rCh else boxBlur3(rawB, w, h)
        val gray = IntArray(n) { i -> (rCh[i] * 77 + gCh[i] * 150 + bCh[i] * 29) shr 8 }

        // Color Sobel gradient: take strongest channel gradient at every pixel
        val gxArr = IntArray(n)
        val gyArr = IntArray(n)
        val gMag = IntArray(n)
        var gradSum = 0L
        val channels = if (gCh === rCh && bCh === rCh) arrayOf(rCh) else arrayOf(rCh, gCh, bCh)

        for (y in 1 until h - 1) {
            val r0 = (y - 1) * w
            val r1 = y * w
            val r2 = (y + 1) * w
            for (x in 1 until w - 1) {
                var bestM = 0
                var bestGx = 0
                var bestGy = 0
                for (ch in channels) {
                    val gx = -ch[r0 + x - 1] + ch[r0 + x + 1] -
                        2 * ch[r1 + x - 1] + 2 * ch[r1 + x + 1] -
                        ch[r2 + x - 1] + ch[r2 + x + 1]
                    val gy = -ch[r0 + x - 1] - 2 * ch[r0 + x] - ch[r0 + x + 1] +
                        ch[r2 + x - 1] + 2 * ch[r2 + x] + ch[r2 + x + 1]
                    val m = abs(gx) + abs(gy)
                    if (m > bestM) {
                        bestM = m
                        bestGx = gx
                        bestGy = gy
                    }
                }
                val idx = r1 + x
                gxArr[idx] = bestGx
                gyArr[idx] = bestGy
                gMag[idx] = bestM
                gradSum += bestM
            }
        }
        val meanGrad = (gradSum / max(1, (w - 2) * (h - 2))).toInt()
        if (meanGrad < 4) return DocQuad.FULL // Uniform blank frame
        val edgeWall = max(85, (meanGrad * 2.4f).toInt())

        val candidates = ArrayList<DocQuad>(14)
        val queue = IntArray(n)
        val lbl = IntArray(n)

        // ── Strategy A: Center-Outward Chromaticity + RGB Region Growing + Hole-Fill ──
        val x0 = (w * 0.42f).toInt().coerceIn(1, w - 2)
        val x1 = (w * 0.58f).toInt().coerceIn(x0 + 1, w - 1)
        val y0 = (h * 0.42f).toInt().coerceIn(1, h - 2)
        val y1 = (h * 0.58f).toInt().coerceIn(y0 + 1, h - 1)
        val patchCount = (x1 - x0) * (y1 - y0)
        val cR = IntArray(patchCount)
        val cG = IntArray(patchCount)
        val cB = IntArray(patchCount)
        var pc = 0
        for (y in y0 until y1) {
            val row = y * w
            for (x in x0 until x1) {
                val i = row + x
                cR[pc] = rCh[i]
                cG[pc] = gCh[i]
                cB[pc] = bCh[i]
                pc++
            }
        }
        val mR = median(cR, pc)
        val mG = median(cG, pc)
        val mB = median(cB, pc)
        val mRG = mR - mG
        val mBG = mB - mG

        val chromaDist = IntArray(n) { i ->
            abs(rCh[i] - mR) + abs(gCh[i] - mG) + abs(bCh[i] - mB) +
                2 * abs((rCh[i] - gCh[i]) - mRG) +
                2 * abs((bCh[i] - gCh[i]) - mBG)
        }

        val fg = BooleanArray(n)
        val ext = BooleanArray(n)
        val chromaThresholds = intArrayOf(60, 95, 135, 185, 240, 290)
        for (thr in chromaThresholds) {
            fg.fill(false)
            var qh = 0
            var qt = 0
            for (y in y0 until y1) {
                val row = y * w
                for (x in x0 until x1) {
                    val idx = row + x
                    if (chromaDist[idx] <= thr && !fg[idx]) {
                        fg[idx] = true
                        queue[qt++] = idx
                    }
                }
            }
            while (qh < qt) {
                val cur = queue[qh++]
                val x = cur % w
                val y = cur / w
                if (x > 0) {
                    val nb = cur - 1
                    if (!fg[nb] && chromaDist[nb] <= thr && gMag[nb] < edgeWall) { fg[nb] = true; queue[qt++] = nb }
                }
                if (x + 1 < w) {
                    val nb = cur + 1
                    if (!fg[nb] && chromaDist[nb] <= thr && gMag[nb] < edgeWall) { fg[nb] = true; queue[qt++] = nb }
                }
                if (y > 0) {
                    val nb = cur - w
                    if (!fg[nb] && chromaDist[nb] <= thr && gMag[nb] < edgeWall) { fg[nb] = true; queue[qt++] = nb }
                }
                if (y + 1 < h) {
                    val nb = cur + w
                    if (!fg[nb] && chromaDist[nb] <= thr && gMag[nb] < edgeWall) { fg[nb] = true; queue[qt++] = nb }
                }
            }
            fillHolesInPlace(fg, ext, queue, w, h)
            quadFromMask(fg, lbl, queue, w, h)?.let { candidates.add(it) }
        }

        // ── Strategy B: Dual-Polarity Luminance Otsu Border Flood-Fill ──
        val otsu = computeOtsuThreshold(gray, n)
        val lumThresholds = intArrayOf(otsu, max(20, otsu - 22), min(235, otsu + 22))
        val isBg = BooleanArray(n)
        for (docBrighter in booleanArrayOf(true, false)) {
            for (t in lumThresholds) {
                isBg.fill(false)
                var qh = 0
                var qt = 0
                fun tryBg(x: Int, y: Int) {
                    val idx = y * w + x
                    if (!isBg[idx] && (if (docBrighter) gray[idx] < t else gray[idx] > t)) {
                        isBg[idx] = true
                        queue[qt++] = idx
                    }
                }
                for (x in 0 until w) { tryBg(x, 0); tryBg(x, h - 1) }
                for (y in 0 until h) { tryBg(0, y); tryBg(w - 1, y) }
                while (qh < qt) {
                    val cur = queue[qh++]
                    val x = cur % w
                    val y = cur / w
                    if (x > 0) tryBg(x - 1, y)
                    if (x + 1 < w) tryBg(x + 1, y)
                    if (y > 0) tryBg(x, y - 1)
                    if (y + 1 < h) tryBg(x, y + 1)
                }
                for (i in 0 until n) fg[i] = !isBg[i]
                quadFromMask(fg, lbl, queue, w, h)?.let { candidates.add(it) }
            }
        }

        // ── Unified Multi-Candidate Scoring + Outward Sobel Edge-Snap ──
        var bestScore = 0.22f
        var bestQuad: DocQuad? = null
        for (cand in candidates) {
            val q = cand.sanitized()
            if (q.isFull) continue
            val sc = scoreQuad(q, rCh, gCh, bCh, gxArr, gyArr, w, h)
            if (sc > bestScore) {
                bestScore = sc
                bestQuad = q
            }
        }

        val winner = bestQuad ?: return DocQuad.FULL
        val snapped = snapQuadToEdges(winner, gxArr, gyArr, w, h).sanitized()
        val finalQuad = if (!snapped.isFull &&
            scoreQuad(snapped, rCh, gCh, bCh, gxArr, gyArr, w, h) >= bestScore * 0.85f
        ) {
            snapped
        } else {
            winner
        }
        return if (isPlausibleDocumentQuad(finalQuad)) finalQuad else DocQuad.FULL
    }

    /** Fill internal holes (text, logos, illustrations inside the document) that cannot reach the image border. */
    private fun fillHolesInPlace(fg: BooleanArray, ext: BooleanArray, queue: IntArray, w: Int, h: Int) {
        ext.fill(false)
        var qh = 0
        var qt = 0
        fun tryExt(x: Int, y: Int) {
            val idx = y * w + x
            if (!ext[idx] && !fg[idx]) {
                ext[idx] = true
                queue[qt++] = idx
            }
        }
        for (x in 0 until w) { tryExt(x, 0); tryExt(x, h - 1) }
        for (y in 0 until h) { tryExt(0, y); tryExt(w - 1, y) }
        while (qh < qt) {
            val cur = queue[qh++]
            val x = cur % w
            val y = cur / w
            if (x > 0) tryExt(x - 1, y)
            if (x + 1 < w) tryExt(x + 1, y)
            if (y > 0) tryExt(x, y - 1)
            if (y + 1 < h) tryExt(x, y + 1)
        }
        for (i in fg.indices) fg[i] = !ext[i]
    }

    /** Extract the best center-weighted foreground component and fit 4 straight edge lines. */
    private fun quadFromMask(
        mask: BooleanArray,
        lbl: IntArray,
        queue: IntArray,
        w: Int,
        h: Int
    ): DocQuad? {
        lbl.fill(0)
        val cx0 = w / 2
        val cy0 = h / 2
        val cTolX = max(4, w / 10)
        val cTolY = max(4, h / 10)
        val total = (w * h).toFloat()
        var bestLbl = 0
        var bestScore = -1f
        var nextLbl = 1

        for (sy in 1 until h - 1) {
            val row = sy * w
            for (sx in 1 until w - 1) {
                val si = row + sx
                if (!mask[si] || lbl[si] != 0) continue
                val l = nextLbl++
                var qh = 0
                var qt = 0
                lbl[si] = l
                queue[qt++] = si
                var sz = 0
                var hasCenter = false
                var sumX = 0L
                var sumY = 0L
                while (qh < qt) {
                    val cur = queue[qh++]
                    sz++
                    val x = cur % w
                    val y = cur / w
                    sumX += x
                    sumY += y
                    if (abs(x - cx0) <= cTolX && abs(y - cy0) <= cTolY) hasCenter = true
                    if (x > 0 && mask[cur - 1] && lbl[cur - 1] == 0) { lbl[cur - 1] = l; queue[qt++] = cur - 1 }
                    if (x + 1 < w && mask[cur + 1] && lbl[cur + 1] == 0) { lbl[cur + 1] = l; queue[qt++] = cur + 1 }
                    if (y > 0 && mask[cur - w] && lbl[cur - w] == 0) { lbl[cur - w] = l; queue[qt++] = cur - w }
                    if (y + 1 < h && mask[cur + w] && lbl[cur + w] == 0) { lbl[cur + w] = l; queue[qt++] = cur + w }
                }
                val areaF = sz / total
                if (areaF < 0.08f || areaF > 0.94f) continue
                val mx = sumX.toFloat() / sz / w
                val my = sumY.toFloat() / sz / h
                val cDist = hypot((mx - 0.5f).toDouble(), (my - 0.5f).toDouble()).toFloat()
                val sc = areaF * (if (hasCenter) 1.8f else 0.7f) * max(0.2f, 1f - cDist)
                if (sc > bestScore) {
                    bestScore = sc
                    bestLbl = l
                }
            }
        }
        if (bestLbl == 0) return null

        val bXs = IntArray(w * 2 + h * 2 + 256)
        val bYs = IntArray(w * 2 + h * 2 + 256)
        var bCount = 0
        var minSum = Int.MAX_VALUE
        var maxSum = Int.MIN_VALUE
        var minDiff = Int.MAX_VALUE
        var maxDiff = Int.MIN_VALUE
        var tlX = 0; var tlY = 0
        var trX = w - 1; var trY = 0
        var brX = w - 1; var brY = h - 1
        var blX = 0; var blY = h - 1

        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                if (lbl[row + x] != bestLbl) continue
                val onBoundary = x == 0 || x == w - 1 || y == 0 || y == h - 1 ||
                    lbl[row + x - 1] != bestLbl || lbl[row + x + 1] != bestLbl ||
                    lbl[row + x - w] != bestLbl || lbl[row + x + w] != bestLbl
                if (!onBoundary) continue
                if (bCount < bXs.size) {
                    bXs[bCount] = x
                    bYs[bCount] = y
                    bCount++
                }
                val sum = x + y
                val d = x - y
                if (sum < minSum) { minSum = sum; tlX = x; tlY = y }
                if (sum > maxSum) { maxSum = sum; brX = x; brY = y }
                if (d > maxDiff) { maxDiff = d; trX = x; trY = y }
                if (d < minDiff) { minDiff = d; blX = x; blY = y }
            }
        }
        if (bCount < 30) return null

        val topX = ArrayList<Float>(bCount / 4); val topY = ArrayList<Float>(bCount / 4)
        val rightX = ArrayList<Float>(bCount / 4); val rightY = ArrayList<Float>(bCount / 4)
        val botX = ArrayList<Float>(bCount / 4); val botY = ArrayList<Float>(bCount / 4)
        val leftX = ArrayList<Float>(bCount / 4); val leftY = ArrayList<Float>(bCount / 4)
        val maxAssignDist = max(w, h) * 0.08f

        for (i in 0 until bCount) {
            val px = bXs[i].toFloat()
            val py = bYs[i].toFloat()
            val d0 = distPointToSeg(px, py, tlX.toFloat(), tlY.toFloat(), trX.toFloat(), trY.toFloat())
            val d1 = distPointToSeg(px, py, trX.toFloat(), trY.toFloat(), brX.toFloat(), brY.toFloat())
            val d2 = distPointToSeg(px, py, brX.toFloat(), brY.toFloat(), blX.toFloat(), blY.toFloat())
            val d3 = distPointToSeg(px, py, blX.toFloat(), blY.toFloat(), tlX.toFloat(), tlY.toFloat())
            var mi = 0
            var md = d0
            if (d1 < md) { md = d1; mi = 1 }
            if (d2 < md) { md = d2; mi = 2 }
            if (d3 < md) { md = d3; mi = 3 }
            if (md > maxAssignDist) continue
            when (mi) {
                0 -> { topX.add(px); topY.add(py) }
                1 -> { rightX.add(px); rightY.add(py) }
                2 -> { botX.add(px); botY.add(py) }
                else -> { leftX.add(px); leftY.add(py) }
            }
        }

        val wf = max(1, w - 1).toFloat()
        val hf = max(1, h - 1).toFloat()
        val rawQuad = DocQuad(
            tl = NormPoint(tlX / wf, tlY / hf),
            tr = NormPoint(trX / wf, trY / hf),
            br = NormPoint(brX / wf, brY / hf),
            bl = NormPoint(blX / wf, blY / hf)
        )

        val hlTop = fitLine(topX, topY) // y = a*x + b
        val hlBot = fitLine(botX, botY) // y = a*x + b
        val vlLeft = fitLine(leftY, leftX) // x = a*y + b
        val vlRight = fitLine(rightY, rightX) // x = a*y + b

        if (hlTop != null && hlBot != null && vlLeft != null && vlRight != null) {
            val c0 = intersectHV(hlTop, vlLeft, wf, hf)
            val c1 = intersectHV(hlTop, vlRight, wf, hf)
            val c2 = intersectHV(hlBot, vlRight, wf, hf)
            val c3 = intersectHV(hlBot, vlLeft, wf, hf)
            if (c0 != null && c1 != null && c2 != null && c3 != null) {
                return DocQuad(c0, c1, c2, c3)
            }
        }
        return rawQuad
    }

    /** Trimmed least-squares fit for dep = a * indep + b (2 passes to reject corner/notch outliers). */
    private fun fitLine(indep: List<Float>, dep: List<Float>): Pair<Float, Float>? {
        if (indep.size < 6) return null
        var xs = indep
        var ys = dep
        var a = 0f
        var b = 0f
        repeat(2) {
            val n = xs.size
            if (n < 5) return null
            var mx = 0f
            var my = 0f
            for (i in 0 until n) { mx += xs[i]; my += ys[i] }
            mx /= n
            my /= n
            var num = 0f
            var den = 0f
            for (i in 0 until n) {
                val dx = xs[i] - mx
                num += dx * (ys[i] - my)
                den += dx * dx
            }
            a = if (den > 1e-3f) num / den else 0f
            b = my - a * mx
            val res = FloatArray(n) { i -> abs(ys[i] - (a * xs[i] + b)) }
            val sorted = res.copyOf().apply { sort() }
            val thr = max(2f, sorted[n / 2] * 2f)
            val nx = ArrayList<Float>(n)
            val ny = ArrayList<Float>(n)
            for (i in 0 until n) {
                if (res[i] <= thr) {
                    nx.add(xs[i])
                    ny.add(ys[i])
                }
            }
            if (nx.size >= 5) {
                xs = nx
                ys = ny
            }
        }
        return a to b
    }

    private fun intersectHV(
        hLine: Pair<Float, Float>,
        vLine: Pair<Float, Float>,
        wf: Float,
        hf: Float
    ): NormPoint? {
        val (ah, bh) = hLine
        val (av, bv) = vLine
        val denom = 1f - av * ah
        if (abs(denom) < 1e-4f) return null
        val x = ((av * bh + bv) / denom).coerceIn(0f, wf)
        val y = (ah * x + bh).coerceIn(0f, hf)
        return NormPoint(x / wf, y / hf)
    }

    private fun distPointToSeg(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
        val dx = bx - ax
        val dy = by - ay
        val l2 = dx * dx + dy * dy
        if (l2 < 1e-5f) return hypot((px - ax).toDouble(), (py - ay).toDouble()).toFloat()
        val t = (((px - ax) * dx + (py - ay) * dy) / l2).coerceIn(0f, 1f)
        return hypot((px - (ax + t * dx)).toDouble(), (py - (ay + t * dy)).toDouble()).toFloat()
    }

    /** Score candidate quad by angle rectangularity, center inclusion, perpendicular Sobel edge support, and color contrast. */
    private fun scoreQuad(
        q: DocQuad,
        rCh: IntArray,
        gCh: IntArray,
        bCh: IntArray,
        gxArr: IntArray,
        gyArr: IntArray,
        w: Int,
        h: Int
    ): Float {
        val area = q.area()
        if (area < 0.10f || area > 0.94f) return -1f
        val wf = (w - 1).toFloat()
        val hf = (h - 1).toFloat()
        val px = floatArrayOf(q.tl.x * wf, q.tr.x * wf, q.br.x * wf, q.bl.x * wf)
        val py = floatArrayOf(q.tl.y * hf, q.tr.y * hf, q.br.y * hf, q.bl.y * hf)

        var sign = 0
        var minAng = 180.0
        var maxAng = 0.0
        val minSidePx = min(w, h) * 0.16
        for (i in 0..3) {
            val prev = (i + 3) % 4
            val next = (i + 1) % 4
            val v1x = (px[prev] - px[i]).toDouble()
            val v1y = (py[prev] - py[i]).toDouble()
            val v2x = (px[next] - px[i]).toDouble()
            val v2y = (py[next] - py[i]).toDouble()
            val cross = (px[i] - px[prev]) * (py[next] - py[i]) - (py[i] - py[prev]) * (px[next] - px[i])
            if (abs(cross) < 1e-3f) return -1f
            val s = if (cross > 0f) 1 else -1
            if (sign == 0) sign = s else if (sign != s) return -1f
            val l1 = hypot(v1x, v1y)
            val l2 = hypot(v2x, v2y)
            if (l1 < minSidePx || l2 < minSidePx) return -1f
            val cosA = ((v1x * v2x + v1y * v2y) / (l1 * l2)).coerceIn(-1.0, 1.0)
            val ang = Math.toDegrees(acos(cosA))
            if (ang < minAng) minAng = ang
            if (ang > maxAng) maxAng = ang
        }
        if (minAng < 48.0 || maxAng > 132.0) return -1f

        // Document must cover the center of the viewfinder
        val cx = wf * 0.5f
        val cy = hf * 0.5f
        for (i in 0..3) {
            val j = (i + 1) % 4
            val cr = (px[j] - px[i]) * (cy - py[i]) - (py[j] - py[i]) * (cx - px[i])
            if (cr * sign < 0f) return -1f
        }

        var sumSide = 0f
        var minSide = Float.MAX_VALUE
        var borderSides = 0
        val samples = 24
        val nSamples = (samples - 3).toFloat()

        for (i in 0..3) {
            val j = (i + 1) % 4
            val dx = px[j] - px[i]
            val dy = py[j] - py[i]
            val len = max(1f, hypot(dx.toDouble(), dy.toDouble()).toFloat())
            // Inward normal
            val nx = (-dy / len) * sign
            val ny = (dx / len) * sign
            val midX = (px[i] + px[j]) * 0.5f
            val midY = (py[i] + py[j]) * 0.5f
            val onFrame = midX < 4f || midX > w - 5f || midY < 4f || midY > h - 5f
            if (onFrame) borderSides++

            var gradHits = 0f
            var contrastSum = 0f
            for (k in 2 until samples - 1) {
                val t = k / samples.toFloat()
                val sx = px[i] + dx * t
                val sy = py[i] + dy * t
                var bestE = 0f
                for (d in -3..3) {
                    val ex = (sx + nx * d).roundToInt()
                    val ey = (sy + ny * d).roundToInt()
                    if (ex in 1 until w - 1 && ey in 1 until h - 1) {
                        val idx = ey * w + ex
                        val proj = abs(gxArr[idx] * nx + gyArr[idx] * ny)
                        if (proj > bestE) bestE = proj
                    }
                }
                gradHits += min(bestE, 260f) / 260f

                val ix = (sx + nx * 5f).roundToInt()
                val iy = (sy + ny * 5f).roundToInt()
                val ox = (sx - nx * 5f).roundToInt()
                val oy = (sy - ny * 5f).roundToInt()
                if (ix in 0 until w && iy in 0 until h && ox in 0 until w && oy in 0 until h) {
                    val ii = iy * w + ix
                    val oi = oy * w + ox
                    val cd = abs(rCh[ii] - rCh[oi]) + abs(gCh[ii] - gCh[oi]) + abs(bCh[ii] - bCh[oi])
                    contrastSum += min(cd.toFloat(), 220f) / 220f
                }
            }
            var sScore = (gradHits / nSamples) * 0.55f + (contrastSum / nSamples) * 0.45f
            if (onFrame) sScore *= 0.25f
            sumSide += sScore
            if (sScore < minSide) minSide = sScore
        }
        if (borderSides >= 3) return -1f

        val avgSide = sumSide * 0.25f
        val angPen = (1.0 - max(abs(90.0 - minAng), abs(maxAng - 90.0)) / 90.0).toFloat()
        return (avgSide * 0.60f + minSide * 0.40f) * (0.75f + 0.25f * angPen)
    }

    /** Shift each of the 4 sides along its outward normal in [-2..+5]px to lock onto the exact Sobel edge peak. */
    private fun snapQuadToEdges(q: DocQuad, gxArr: IntArray, gyArr: IntArray, w: Int, h: Int): DocQuad {
        val wf = (w - 1).toFloat()
        val hf = (h - 1).toFloat()
        val px = floatArrayOf(q.tl.x * wf, q.tr.x * wf, q.br.x * wf, q.bl.x * wf)
        val py = floatArrayOf(q.tl.y * hf, q.tr.y * hf, q.br.y * hf, q.bl.y * hf)
        val cross0 = (px[1] - px[0]) * (py[2] - py[1]) - (py[1] - py[0]) * (px[2] - px[1])
        val sign = if (cross0 >= 0f) 1f else -1f

        val lx = FloatArray(4); val ly = FloatArray(4)
        val ldx = FloatArray(4); val ldy = FloatArray(4)
        for (i in 0..3) {
            val j = (i + 1) % 4
            val dx = px[j] - px[i]
            val dy = py[j] - py[i]
            val len = max(1f, hypot(dx.toDouble(), dy.toDouble()).toFloat())
            val ox = (dy / len) * sign
            val oy = (-dx / len) * sign
            var bestD = 0
            var bestVal = -1f
            for (d in -2..5) {
                var tot = 0f
                for (k in 3 until 21) {
                    val t = k / 24f
                    val ex = (px[i] + dx * t + ox * d).roundToInt()
                    val ey = (py[i] + dy * t + oy * d).roundToInt()
                    if (ex in 1 until w - 1 && ey in 1 until h - 1) {
                        val idx = ey * w + ex
                        tot += abs(gxArr[idx] * ox + gyArr[idx] * oy)
                    }
                }
                if (tot > bestVal) {
                    bestVal = tot
                    bestD = d
                }
            }
            lx[i] = px[i] + ox * bestD
            ly[i] = py[i] + oy * bestD
            ldx[i] = dx
            ldy[i] = dy
        }

        val outPts = Array(4) { NormPoint(0f, 0f) }
        for (i in 0..3) {
            val p = (i + 3) % 4
            val det = ldx[p] * ldy[i] - ldy[p] * ldx[i]
            if (abs(det) < 1e-4f) return q
            val t = ((lx[i] - lx[p]) * ldy[i] - (ly[i] - ly[p]) * ldx[i]) / det
            val cx = (lx[p] + t * ldx[p]).coerceIn(0f, wf)
            val cy = (ly[p] + t * ldy[p]).coerceIn(0f, hf)
            outPts[i] = NormPoint(cx / wf, cy / hf)
        }
        return DocQuad(outPts[0], outPts[1], outPts[2], outPts[3])
    }

    /** Ensure detected quad is convex, covers 10%–96% of frame, and isn't degenerate. */
    fun isPlausibleDocumentQuad(q: DocQuad): Boolean {
        if (!q.isConvex()) return false
        val area = q.area()
        if (area < 0.10f || area > 0.96f) return false
        val topW = hypot((q.tr.x - q.tl.x).toDouble(), (q.tr.y - q.tl.y).toDouble())
        val botW = hypot((q.br.x - q.bl.x).toDouble(), (q.br.y - q.bl.y).toDouble())
        val leftH = hypot((q.bl.x - q.tl.x).toDouble(), (q.bl.y - q.tl.y).toDouble())
        val rightH = hypot((q.br.x - q.tr.x).toDouble(), (q.br.y - q.tr.y).toDouble())
        return min(topW, botW) >= 0.18 && min(leftH, rightH) >= 0.18
    }

    private fun boxBlur3(src: IntArray, w: Int, h: Int): IntArray {
        val out = src.copyOf()
        for (y in 1 until h - 1) {
            val r0 = (y - 1) * w
            val r1 = y * w
            val r2 = (y + 1) * w
            for (x in 1 until w - 1) {
                out[r1 + x] = (
                    src[r0 + x - 1] + src[r0 + x] + src[r0 + x + 1] +
                        src[r1 + x - 1] + src[r1 + x] + src[r1 + x + 1] +
                        src[r2 + x - 1] + src[r2 + x] + src[r2 + x + 1]
                    ) / 9
            }
        }
        return out
    }

    private fun computeOtsuThreshold(gray: IntArray, count: Int): Int {
        val hist = IntArray(256)
        for (i in 0 until count) hist[gray[i].coerceIn(0, 255)]++
        var sum = 0.0
        for (i in 0..255) sum += i * hist[i]
        var sumB = 0.0
        var wB = 0
        var maxVar = -1.0
        var best = 128
        for (t in 0..255) {
            wB += hist[t]
            if (wB == 0) continue
            val wF = count - wB
            if (wF == 0) break
            sumB += t * hist[t]
            val mB = sumB / wB
            val mF = (sum - sumB) / wF
            val between = wB.toDouble() * wF.toDouble() * (mB - mF) * (mB - mF)
            if (between > maxVar) {
                maxVar = between
                best = t
            }
        }
        return best
    }

    private fun median(arr: IntArray, count: Int): Int {
        if (count <= 0) return 128
        val copy = arr.copyOf(count)
        copy.sort()
        return copy[count / 2]
    }
}
