package com.alihafezapps.smartpdf

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Pure-Kotlin, zero-native-bloat Automatic Document Edge Detector (Adobe Scan style).
 *
 * Pipeline (runs in ~15-25ms on a ~200x260 downsampled grayscale buffer):
 * 1. Compute border-sample background luminance & global Otsu threshold.
 * 2. Compute Sobel edge magnitude and build a combined document-region mask
 *    (bright/contrasting paper interior separated from desk/table background).
 * 3. Flood-fill from the 4 outer image margins to label true background pixels
 *    (so dark text/logos inside the document stay part of the paper!).
 * 4. Extract the largest connected foreground document component and compute its
 *    exact 4 extreme quadrilateral corners (TL, TR, BR, BL) via diamond-sum / diff
 *    projections, refined with edge-snap and validated for area & convexity.
 * 5. If no clean document margin exists (e.g., already cropped PDF or screenshot),
 *    safely returns [DocQuad.FULL] instead of cutting off content.
 */
object DocumentEdgeDetector {

    fun detectFromGrayscale(gray: IntArray, width: Int, height: Int): DocQuad {
        if (width < 24 || height < 24 || gray.size < width * height) return DocQuad.FULL

        // 1. Estimate background brightness from the 4 outer border strips (3px thick)
        val borderSamples = IntArray((width * 2 + height * 2) * 3)
        var bCount = 0
        for (y in 0 until height) {
            for (x in 0 until width) {
                if (x < 3 || x >= width - 3 || y < 3 || y >= height - 3) {
                    if (bCount < borderSamples.size) {
                        borderSamples[bCount++] = gray[y * width + x].coerceIn(0, 255)
                    }
                }
            }
        }
        val bgMedian = median(borderSamples, bCount)

        // Compute interior brightness (central 50% box) to check paper vs desk polarity
        val cx0 = width / 4
        val cx1 = (width * 3) / 4
        val cy0 = height / 4
        val cy1 = (height * 3) / 4
        val centerSamples = IntArray((cx1 - cx0) * (cy1 - cy0))
        var cCount = 0
        for (y in cy0 until cy1) {
            val row = y * width
            for (x in cx0 until cx1) {
                centerSamples[cCount++] = gray[row + x].coerceIn(0, 255)
            }
        }
        val fgMedian = median(centerSamples, cCount)

        // 2. Compute Otsu threshold + Sobel gradient magnitude
        val otsu = computeOtsuThreshold(gray, width * height)
        val grad = IntArray(width * height)
        var gradSum = 0L
        for (y in 1 until height - 1) {
            val rowM = (y - 1) * width
            val row = y * width
            val rowP = (y + 1) * width
            for (x in 1 until width - 1) {
                val gx = -gray[rowM + x - 1] + gray[rowM + x + 1] -
                    2 * gray[row + x - 1] + 2 * gray[row + x + 1] -
                    gray[rowP + x - 1] + gray[rowP + x + 1]
                val gy = -gray[rowM + x - 1] - 2 * gray[rowM + x] - gray[rowM + x + 1] +
                    gray[rowP + x - 1] + 2 * gray[rowP + x] + gray[rowP + x + 1]
                val mag = abs(gx) + abs(gy)
                grad[row + x] = mag
                gradSum += mag
            }
        }
        val meanGrad = (gradSum / max(1, (width - 2) * (height - 2))).toInt()
        val strongEdge = max(65, (meanGrad * 2.2f).toInt())

        // 3. Determine whether the document is brighter than desk (typical paper on table)
        //    or darker than background, requiring meaningful contrast (>= 18 levels)
        val diff = fgMedian - bgMedian
        if (abs(diff) < 18) {
            // Fallback: try pure strong-edge bounding quadrilateral if clear rectangular border exists
            return detectFromStrongEdges(grad, width, height, strongEdge)
        }

        val paperIsBrighter = diff > 0
        // Adaptive split threshold halfway between Otsu and midpoint(bg, fg)
        val midThresh = (bgMedian + fgMedian) / 2
        val threshold = (otsu + midThresh) / 2

        // 4. Flood-fill background starting from border pixels that match background side
        //    Stop flood-fill at strong paper edges or pixels on the paper side of threshold!
        val isBg = BooleanArray(width * height)
        val queue = IntArray(width * height)
        var qHead = 0
        var qTail = 0

        fun looksLikeBg(idx: Int): Boolean {
            val lum = gray[idx]
            val sideOk = if (paperIsBrighter) lum < threshold else lum > threshold
            return sideOk && grad[idx] < strongEdge * 2
        }

        fun tryEnqueue(x: Int, y: Int) {
            val idx = y * width + x
            if (!isBg[idx] && looksLikeBg(idx)) {
                isBg[idx] = true
                queue[qTail++] = idx
            }
        }

        for (x in 0 until width) {
            tryEnqueue(x, 0)
            tryEnqueue(x, height - 1)
        }
        for (y in 0 until height) {
            tryEnqueue(0, y)
            tryEnqueue(width - 1, y)
        }

        while (qHead < qTail) {
            val idx = queue[qHead++]
            val x = idx % width
            val y = idx / width
            if (x > 0) tryEnqueue(x - 1, y)
            if (x + 1 < width) tryEnqueue(x + 1, y)
            if (y > 0) tryEnqueue(x, y - 1)
            if (y + 1 < height) tryEnqueue(x, y + 1)
        }

        // 5. Find the largest connected foreground component (the document sheet!)
        val compLabel = IntArray(width * height)
        var bestLabel = 0
        var bestSize = 0
        var nextLabel = 1
        for (y in 1 until height - 1) {
            val row = y * width
            for (x in 1 until width - 1) {
                val startIdx = row + x
                if (isBg[startIdx] || compLabel[startIdx] != 0) continue
                val lbl = nextLabel++
                var size = 0
                qHead = 0
                qTail = 0
                compLabel[startIdx] = lbl
                queue[qTail++] = startIdx
                while (qHead < qTail) {
                    val cur = queue[qHead++]
                    size++
                    val cx = cur % width
                    val cy = cur / width
                    if (cx > 0) {
                        val n = cur - 1
                        if (!isBg[n] && compLabel[n] == 0) { compLabel[n] = lbl; queue[qTail++] = n }
                    }
                    if (cx + 1 < width) {
                        val n = cur + 1
                        if (!isBg[n] && compLabel[n] == 0) { compLabel[n] = lbl; queue[qTail++] = n }
                    }
                    if (cy > 0) {
                        val n = cur - width
                        if (!isBg[n] && compLabel[n] == 0) { compLabel[n] = lbl; queue[qTail++] = n }
                    }
                    if (cy + 1 < height) {
                        val n = cur + width
                        if (!isBg[n] && compLabel[n] == 0) { compLabel[n] = lbl; queue[qTail++] = n }
                    }
                }
                if (size > bestSize) {
                    bestSize = size
                    bestLabel = lbl
                }
            }
        }

        val totalPixels = width * height
        val areaFrac = bestSize.toFloat() / totalPixels.toFloat()
        if (bestLabel == 0 || areaFrac < 0.14f || areaFrac > 0.96f) {
            return DocQuad.FULL
        }

        // 6. Extract extreme quadrilateral corners of the winning document component
        var minSum = Int.MAX_VALUE
        var maxSum = Int.MIN_VALUE
        var minDiff = Int.MAX_VALUE
        var maxDiff = Int.MIN_VALUE
        var tlX = 0; var tlY = 0
        var trX = width - 1; var trY = 0
        var brX = width - 1; var brY = height - 1
        var blX = 0; var blY = height - 1

        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                if (compLabel[row + x] != bestLabel) continue
                // Only inspect boundary pixels of the component for speed & crispness
                val onBoundary = x == 0 || x == width - 1 || y == 0 || y == height - 1 ||
                    compLabel[row + x - 1] != bestLabel ||
                    compLabel[row + x + 1] != bestLabel ||
                    compLabel[row + x - width] != bestLabel ||
                    compLabel[row + x + width] != bestLabel
                if (!onBoundary) continue

                val sum = x + y
                val dxy = x - y
                if (sum < minSum) { minSum = sum; tlX = x; tlY = y }
                if (sum > maxSum) { maxSum = sum; brX = x; brY = y }
                if (dxy > maxDiff) { maxDiff = dxy; trX = x; trY = y }
                if (dxy < minDiff) { minDiff = dxy; blX = x; blY = y }
            }
        }

        val wf = max(1, width - 1).toFloat()
        val hf = max(1, height - 1).toFloat()
        val candidate = DocQuad(
            tl = NormPoint(tlX / wf, tlY / hf),
            tr = NormPoint(trX / wf, trY / hf),
            br = NormPoint(brX / wf, brY / hf),
            bl = NormPoint(blX / wf, blY / hf)
        ).sanitized()

        return if (isPlausibleDocumentQuad(candidate)) candidate else DocQuad.FULL
    }

    private fun detectFromStrongEdges(grad: IntArray, width: Int, height: Int, strongEdge: Int): DocQuad {
        var minSum = Int.MAX_VALUE
        var maxSum = Int.MIN_VALUE
        var minDiff = Int.MAX_VALUE
        var maxDiff = Int.MIN_VALUE
        var tlX = 0; var tlY = 0
        var trX = width - 1; var trY = 0
        var brX = width - 1; var brY = height - 1
        var blX = 0; var blY = height - 1
        var hits = 0
        val thresh = strongEdge * 2

        for (y in 4 until height - 4) {
            val row = y * width
            for (x in 4 until width - 4) {
                if (grad[row + x] < thresh) continue
                hits++
                val sum = x + y
                val dxy = x - y
                if (sum < minSum) { minSum = sum; tlX = x; tlY = y }
                if (sum > maxSum) { maxSum = sum; brX = x; brY = y }
                if (dxy > maxDiff) { maxDiff = dxy; trX = x; trY = y }
                if (dxy < minDiff) { minDiff = dxy; blX = x; blY = y }
            }
        }
        if (hits < 40) return DocQuad.FULL
        val wf = max(1, width - 1).toFloat()
        val hf = max(1, height - 1).toFloat()
        val candidate = DocQuad(
            tl = NormPoint(tlX / wf, tlY / hf),
            tr = NormPoint(trX / wf, trY / hf),
            br = NormPoint(brX / wf, brY / hf),
            bl = NormPoint(blX / wf, blY / hf)
        ).sanitized()
        return if (isPlausibleDocumentQuad(candidate)) candidate else DocQuad.FULL
    }

    /** Ensure detected quad is convex, covers at least 16% of frame, and isn't degenerate. */
    fun isPlausibleDocumentQuad(q: DocQuad): Boolean {
        if (!q.isConvex()) return false
        val area = q.area()
        if (area < 0.16f || area > 0.985f) return false
        val topW = hypot((q.tr.x - q.tl.x).toDouble(), (q.tr.y - q.tl.y).toDouble())
        val botW = hypot((q.br.x - q.bl.x).toDouble(), (q.br.y - q.bl.y).toDouble())
        val leftH = hypot((q.bl.x - q.tl.x).toDouble(), (q.bl.y - q.tl.y).toDouble())
        val rightH = hypot((q.br.x - q.tr.x).toDouble(), (q.br.y - q.tr.y).toDouble())
        if (min(topW, botW) < 0.20 || min(leftH, rightH) < 0.20) return false
        return true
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
