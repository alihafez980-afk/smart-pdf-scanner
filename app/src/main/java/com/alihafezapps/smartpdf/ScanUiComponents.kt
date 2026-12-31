package com.alihafezapps.smartpdf

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.hypot
import kotlin.math.roundToInt

data class SmartPdfPalette(
    val bg: Color,
    val card: Color,
    val cardElevated: Color,
    val navBar: Color,
    val text: Color,
    val sub: Color,
    val accent: Color,
    val amber: Color,
    val emerald: Color,
    val danger: Color,
    val border: Color
)

val DarkPdfPal = SmartPdfPalette(
    bg = Color(0xFF0B1320),
    card = Color(0xFF132033),
    cardElevated = Color(0xFF1A2B45),
    navBar = Color(0xFF080F1A),
    text = Color(0xFFF1F5F9),
    sub = Color(0xFF94A3B8),
    accent = Color(0xFF0EA5E9),
    amber = Color(0xFFF59E0B),
    emerald = Color(0xFF10B981),
    danger = Color(0xFFEF4444),
    border = Color(0xFF233652)
)

val LightPdfPal = SmartPdfPalette(
    bg = Color(0xFFF1F5F9),
    card = Color(0xFFFFFFFF),
    cardElevated = Color(0xFFE2E8F0),
    navBar = Color(0xFFFFFFFF),
    text = Color(0xFF0F172A),
    sub = Color(0xFF475569),
    accent = Color(0xFF0284C7),
    amber = Color(0xFFD97706),
    emerald = Color(0xFF059669),
    danger = Color(0xFFDC2626),
    border = Color(0xFFCBD5E1)
)

/** Flicker-free asynchronous page preview renderer: keeps previous bitmap visible while re-rendering. */
@Composable
fun AsyncPageImage(
    page: DocPage,
    maxDimPx: Int,
    signatureReloadKey: Int = 0,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
    pal: SmartPdfPalette
) {
    val ctx = LocalContext.current
    var bmp by remember(page.id) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(page, maxDimPx, signatureReloadKey) {
        val loaded = withContext(Dispatchers.IO) {
            val sig = if (page.hasSignature) ImageAndPdfEngine.loadSignatureBitmap(ctx) else null
            val res = ImageAndPdfEngine.renderProcessedPage(ctx, page, maxDimPx, sig)
            sig?.recycle()
            res
        }
        if (loaded != null) {
            bmp = loaded
        }
    }

    val current = bmp
    if (current != null && !current.isRecycled) {
        Image(
            bitmap = current.asImageBitmap(),
            contentDescription = null,
            contentScale = contentScale,
            modifier = modifier
        )
    } else {
        Box(
            modifier = modifier.background(pal.cardElevated),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.Description, null, tint = pal.sub, modifier = Modifier.size(28.dp))
        }
    }
}

@Composable
fun SignaturePadDialog(
    pal: SmartPdfPalette,
    s: SmartPdfStrings,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
    onDeleted: () -> Unit
) {
    val ctx = LocalContext.current
    val strokes = remember { mutableStateListOf<List<Pair<Float, Float>>>() }
    var currentStroke by remember { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }
    var inkColor by remember { mutableStateOf(Color(0xFF0F2C67)) }
    var padSize by remember { mutableStateOf(IntSize(1, 1)) }
    val hasExisting = remember { ImageAndPdfEngine.hasSavedSignature(ctx) }

    val inkChoices = listOf(
        Color(0xFF0F2C67), // Navy Ink
        Color(0xFF0F172A), // Black Ink
        Color(0xFF065F46)  // Deep Emerald Ink
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s.signatureTitle, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(s.signatureSub, color = pal.sub, fontSize = 12.sp, lineHeight = 18.sp)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    inkChoices.forEach { c ->
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(c)
                                .border(if (inkColor == c) 2.5.dp else 1.dp, if (inkColor == c) pal.accent else pal.border, CircleShape)
                                .clickable { inkColor = c }
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = {
                        strokes.clear()
                        currentStroke = emptyList()
                    }) { Text(s.clearSig, fontSize = 12.sp) }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White)
                        .border(1.2.dp, pal.border, RoundedCornerShape(16.dp))
                        .onSizeChanged { padSize = it }
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    val w = padSize.width.coerceAtLeast(1).toFloat()
                                    val h = padSize.height.coerceAtLeast(1).toFloat()
                                    currentStroke = listOf((offset.x / w).coerceIn(0f, 1f) to (offset.y / h).coerceIn(0f, 1f))
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val w = padSize.width.coerceAtLeast(1).toFloat()
                                    val h = padSize.height.coerceAtLeast(1).toFloat()
                                    val pt = (change.position.x / w).coerceIn(0f, 1f) to (change.position.y / h).coerceIn(0f, 1f)
                                    currentStroke = currentStroke + pt
                                },
                                onDragEnd = {
                                    if (currentStroke.isNotEmpty()) {
                                        strokes.add(currentStroke)
                                        currentStroke = emptyList()
                                    }
                                },
                                onDragCancel = {
                                    if (currentStroke.isNotEmpty()) {
                                        strokes.add(currentStroke)
                                        currentStroke = emptyList()
                                    }
                                }
                            )
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawLine(
                            color = Color(0xFFE2E8F0),
                            start = Offset(size.width * 0.08f, size.height * 0.78f),
                            end = Offset(size.width * 0.92f, size.height * 0.78f),
                            strokeWidth = 2f
                        )
                        val allStrokes = if (currentStroke.isNotEmpty()) strokes + listOf(currentStroke) else strokes.toList()
                        allStrokes.forEach { st ->
                            if (st.size == 1) {
                                drawCircle(
                                    color = inkColor,
                                    radius = 4f,
                                    center = Offset(st[0].first * size.width, st[0].second * size.height)
                                )
                            } else if (st.size > 1) {
                                val path = Path().apply {
                                    moveTo(st[0].first * size.width, st[0].second * size.height)
                                    for (i in 1 until st.size) {
                                        lineTo(st[i].first * size.width, st[i].second * size.height)
                                    }
                                }
                                drawPath(
                                    path = path,
                                    color = inkColor,
                                    style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = strokes.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = pal.accent, contentColor = Color.White),
                onClick = {
                    val ok = ImageAndPdfEngine.saveSignatureFromStrokes(ctx, strokes.toList(), inkColor.toArgb())
                    if (ok) {
                        Toast.makeText(ctx, s.sigSavedToast, Toast.LENGTH_SHORT).show()
                        onSaved()
                    }
                }
            ) { Text(s.save) }
        },
        dismissButton = {
            Row {
                if (hasExisting) {
                    TextButton(onClick = {
                        ImageAndPdfEngine.deleteSavedSignature(ctx)
                        onDeleted()
                    }) { Text(s.deleteSig, color = pal.danger, fontSize = 12.sp) }
                }
                TextButton(onClick = onDismiss) { Text(s.cancel) }
            }
        }
    )
}

/**
 * Adobe-Scan-Style Interactive 4-Corner Document Edge & Perspective Correction Dialog (v1.1.1).
 * Features:
 * - Wide dark preview with padded handle margin so corner handles at 0%/100% are never clipped.
 * - Drag any of the 4 corner circles OR any of the 4 edge midpoints smoothly.
 * - Live 2.5x circular magnifying loupe with crosshair while dragging a corner.
 * - 1-tap Auto Detect + Full Frame reset + optional "+ Next Page" batch scanning.
 */
@Composable
fun QuadCropDialog(
    pal: SmartPdfPalette,
    s: SmartPdfStrings,
    page: DocPage,
    showScanNextButton: Boolean = false,
    onDismiss: () -> Unit,
    onApply: (DocQuad) -> Unit,
    onApplyAndScanNext: ((DocQuad) -> Unit)? = null
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val initQuad = remember(page.id) { page.effectiveQuad() }
    var tl by remember(page.id) { mutableStateOf(initQuad.tl) }
    var tr by remember(page.id) { mutableStateOf(initQuad.tr) }
    var br by remember(page.id) { mutableStateOf(initQuad.br) }
    var bl by remember(page.id) { mutableStateOf(initQuad.bl) }
    // 0..3 = corners (TL, TR, BR, BL); 4..7 = edge midpoints (Top, Right, Bottom, Left)
    var activeHandle by remember { mutableIntStateOf(-1) }
    var boxSize by remember { mutableStateOf(IntSize(1, 1)) }
    var detecting by remember { mutableStateOf(false) }

    var previewBmp by remember(page.id, page.rotationDeg) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(page.id, page.rotationDeg) {
        previewBmp = withContext(Dispatchers.IO) {
            ImageAndPdfEngine.renderProcessedPage(
                ctx = ctx,
                page = page.copy(filter = ScanFilter.ORIGINAL, hasSignature = false),
                maxDimPx = 1000,
                applyQuad = false
            )
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .clip(RoundedCornerShape(24.dp)),
            shape = RoundedCornerShape(24.dp),
            color = pal.card,
            border = BorderStroke(1.dp, pal.border)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(s.quadCropTitle, color = pal.text, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(s.quadCropHint, color = pal.sub, fontSize = 11.sp, lineHeight = 16.sp)

                // Always LTR inside image geometry container so touch X matches Canvas X in both AR & EN!
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(390.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF070D16))
                            .padding(18.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val bmp = previewBmp
                        if (bmp != null && !bmp.isRecycled) {
                            val imgBmp = remember(bmp) { bmp.asImageBitmap() }
                            val ratio = (bmp.width.toFloat() / bmp.height.coerceAtLeast(1)).coerceIn(0.42f, 2.1f)
                            Box(
                                modifier = Modifier
                                    .aspectRatio(ratio)
                                    .onSizeChanged { boxSize = it }
                                    .pointerInput(page.id) {
                                        detectDragGestures(
                                            onDragStart = { pos ->
                                                val w = boxSize.width.coerceAtLeast(1).toFloat()
                                                val h = boxSize.height.coerceAtLeast(1).toFloat()
                                                val corners = listOf(tl, tr, br, bl)
                                                val mids = listOf(
                                                    NormPoint((tl.x + tr.x) * 0.5f, (tl.y + tr.y) * 0.5f),
                                                    NormPoint((tr.x + br.x) * 0.5f, (tr.y + br.y) * 0.5f),
                                                    NormPoint((br.x + bl.x) * 0.5f, (br.y + bl.y) * 0.5f),
                                                    NormPoint((bl.x + tl.x) * 0.5f, (bl.y + tl.y) * 0.5f)
                                                )
                                                var bestIdx = -1
                                                var bestDist = Float.MAX_VALUE
                                                // Prefer corners slightly over midpoints
                                                corners.forEachIndexed { idx, p ->
                                                    val d = hypot(pos.x - p.x * w, pos.y - p.y * h)
                                                    if (d < bestDist) { bestDist = d; bestIdx = idx }
                                                }
                                                if (bestDist > 95f) {
                                                    mids.forEachIndexed { idx, p ->
                                                        val d = hypot(pos.x - p.x * w, pos.y - p.y * h)
                                                        if (d < bestDist) { bestDist = d; bestIdx = 4 + idx }
                                                    }
                                                }
                                                activeHandle = if (bestDist <= 145f) bestIdx else -1
                                            },
                                            onDrag = { change, dragAmount ->
                                                if (activeHandle < 0) return@detectDragGestures
                                                change.consume()
                                                val w = boxSize.width.coerceAtLeast(1).toFloat()
                                                val h = boxSize.height.coerceAtLeast(1).toFloat()
                                                val nx = (change.position.x / w).coerceIn(0f, 1f)
                                                val ny = (change.position.y / h).coerceIn(0f, 1f)
                                                val dx = dragAmount.x / w
                                                val dy = dragAmount.y / h
                                                when (activeHandle) {
                                                    0 -> tl = NormPoint(nx, ny)
                                                    1 -> tr = NormPoint(nx, ny)
                                                    2 -> br = NormPoint(nx, ny)
                                                    3 -> bl = NormPoint(nx, ny)
                                                    4 -> { // Top edge
                                                        tl = NormPoint(tl.x, (tl.y + dy).coerceIn(0f, 1f))
                                                        tr = NormPoint(tr.x, (tr.y + dy).coerceIn(0f, 1f))
                                                    }
                                                    5 -> { // Right edge
                                                        tr = NormPoint((tr.x + dx).coerceIn(0f, 1f), tr.y)
                                                        br = NormPoint((br.x + dx).coerceIn(0f, 1f), br.y)
                                                    }
                                                    6 -> { // Bottom edge
                                                        br = NormPoint(br.x, (br.y + dy).coerceIn(0f, 1f))
                                                        bl = NormPoint(bl.x, (bl.y + dy).coerceIn(0f, 1f))
                                                    }
                                                    7 -> { // Left edge
                                                        tl = NormPoint((tl.x + dx).coerceIn(0f, 1f), tl.y)
                                                        bl = NormPoint((bl.x + dx).coerceIn(0f, 1f), bl.y)
                                                    }
                                                }
                                            },
                                            onDragEnd = { activeHandle = -1 },
                                            onDragCancel = { activeHandle = -1 }
                                        )
                                    }
                            ) {
                                Image(
                                    bitmap = imgBmp,
                                    contentDescription = null,
                                    contentScale = ContentScale.FillBounds,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val p0 = Offset(tl.x * size.width, tl.y * size.height)
                                    val p1 = Offset(tr.x * size.width, tr.y * size.height)
                                    val p2 = Offset(br.x * size.width, br.y * size.height)
                                    val p3 = Offset(bl.x * size.width, bl.y * size.height)

                                    val polyPath = Path().apply {
                                        moveTo(p0.x, p0.y)
                                        lineTo(p1.x, p1.y)
                                        lineTo(p2.x, p2.y)
                                        lineTo(p3.x, p3.y)
                                        close()
                                    }
                                    drawPath(polyPath, color = Color(0xFF0EA5E9).copy(alpha = 0.14f))
                                    drawPath(
                                        polyPath,
                                        color = Color(0xFF38BDF8),
                                        style = Stroke(width = 5f, join = StrokeJoin.Round)
                                    )

                                    // Subtle edge midpoint handles (Adobe Scan style)
                                    val midOffsets = listOf(
                                        Offset((p0.x + p1.x) * 0.5f, (p0.y + p1.y) * 0.5f),
                                        Offset((p1.x + p2.x) * 0.5f, (p1.y + p2.y) * 0.5f),
                                        Offset((p2.x + p3.x) * 0.5f, (p2.y + p3.y) * 0.5f),
                                        Offset((p3.x + p0.x) * 0.5f, (p3.y + p0.y) * 0.5f)
                                    )
                                    midOffsets.forEachIndexed { idx, mp ->
                                        val isActive = activeHandle == (4 + idx)
                                        val r = if (isActive) 15f else 11f
                                        drawCircle(
                                            color = if (isActive) Color(0xFFF59E0B) else Color(0xFF0EA5E9),
                                            radius = r,
                                            center = mp
                                        )
                                        drawCircle(color = Color.White, radius = r - 4f, center = mp)
                                    }

                                    // 4 draggable corner handles
                                    listOf(p0, p1, p2, p3).forEachIndexed { idx, pt ->
                                        val isActive = activeHandle == idx
                                        val outerR = if (isActive) 28f else 21f
                                        drawCircle(
                                            color = if (isActive) Color(0xFFF59E0B) else Color(0xFF0EA5E9),
                                            radius = outerR,
                                            center = pt
                                        )
                                        drawCircle(
                                            color = Color.White,
                                            radius = outerR - 6f,
                                            center = pt
                                        )
                                    }

                                    // Live 2.5x Circular Magnifying Loupe when dragging a corner!
                                    if (activeHandle in 0..3) {
                                        val normPt = when (activeHandle) {
                                            0 -> tl; 1 -> tr; 2 -> br; else -> bl
                                        }
                                        val loupeRadius = (minOf(size.width, size.height) * 0.19f).coerceIn(58f, 92f)
                                        val placeRight = normPt.x < 0.5f
                                        val lCx = if (placeRight) size.width - loupeRadius - 12f else loupeRadius + 12f
                                        val lCy = loupeRadius + 12f
                                        val circlePath = Path().apply {
                                            addOval(
                                                Rect(
                                                    lCx - loupeRadius,
                                                    lCy - loupeRadius,
                                                    lCx + loupeRadius,
                                                    lCy + loupeRadius
                                                )
                                            )
                                        }
                                        val bw = bmp.width
                                        val bh = bmp.height
                                        val srcDim = (minOf(bw, bh) * 0.24f).roundToInt().coerceIn(60, minOf(bw, bh))
                                        val cxBmp = (normPt.x * bw).roundToInt()
                                        val cyBmp = (normPt.y * bh).roundToInt()
                                        val srcX = (cxBmp - srcDim / 2).coerceIn(0, (bw - srcDim).coerceAtLeast(0))
                                        val srcY = (cyBmp - srcDim / 2).coerceIn(0, (bh - srcDim).coerceAtLeast(0))
                                        val dstLeft = (lCx - loupeRadius).roundToInt()
                                        val dstTop = (lCy - loupeRadius).roundToInt()
                                        val dstDim = (loupeRadius * 2f).roundToInt()

                                        clipPath(circlePath) {
                                            drawRect(
                                                color = Color(0xFF070D16),
                                                topLeft = Offset(lCx - loupeRadius, lCy - loupeRadius),
                                                size = androidx.compose.ui.geometry.Size(loupeRadius * 2f, loupeRadius * 2f)
                                            )
                                            drawImage(
                                                image = imgBmp,
                                                srcOffset = IntOffset(srcX, srcY),
                                                srcSize = IntSize(srcDim, srcDim),
                                                dstOffset = IntOffset(dstLeft, dstTop),
                                                dstSize = IntSize(dstDim, dstDim)
                                            )
                                            // Precision crosshair at the exact corner pixel inside loupe
                                            val relX = ((cxBmp - srcX).toFloat() / srcDim.coerceAtLeast(1)).coerceIn(0f, 1f)
                                            val relY = ((cyBmp - srcY).toFloat() / srcDim.coerceAtLeast(1)).coerceIn(0f, 1f)
                                            val chX = (lCx - loupeRadius) + relX * (loupeRadius * 2f)
                                            val chY = (lCy - loupeRadius) + relY * (loupeRadius * 2f)
                                            drawLine(Color(0xFFF59E0B), Offset(chX - 20f, chY), Offset(chX + 20f, chY), strokeWidth = 3f)
                                            drawLine(Color(0xFFF59E0B), Offset(chX, chY - 20f), Offset(chX, chY + 20f), strokeWidth = 3f)
                                            drawCircle(Color(0xFF38BDF8), radius = 6f, center = Offset(chX, chY), style = Stroke(2.5f))
                                        }
                                        drawCircle(
                                            color = Color(0xFFF59E0B),
                                            radius = loupeRadius,
                                            center = Offset(lCx, lCy),
                                            style = Stroke(width = 4.5f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Auto Detect & Full Frame quick buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        enabled = !detecting,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        onClick = {
                            detecting = true
                            scope.launch {
                                val detected = withContext(Dispatchers.IO) {
                                    ImageAndPdfEngine.detectDocumentQuad(ctx, page.imageFileName, page.safeRotation())
                                }
                                tl = detected.tl; tr = detected.tr; br = detected.br; bl = detected.bl
                                detecting = false
                                if (!detected.isFull) {
                                    Toast.makeText(ctx, s.autoDetectedToast, Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    ) {
                        Icon(Icons.Default.AutoFixHigh, null, tint = pal.amber, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(s.autoDetectBtn, fontSize = 12.sp, maxLines = 1)
                    }
                    OutlinedButton(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        onClick = {
                            tl = NormPoint(0f, 0f)
                            tr = NormPoint(1f, 0f)
                            br = NormPoint(1f, 1f)
                            bl = NormPoint(0f, 1f)
                        }
                    ) {
                        Text(s.fullFrameBtn, fontSize = 12.sp, maxLines = 1)
                    }
                }

                // Bottom action row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(onClick = onDismiss) { Text(s.cancel) }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (showScanNextButton && onApplyAndScanNext != null) {
                            OutlinedButton(
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                onClick = { onApplyAndScanNext(DocQuad(tl, tr, br, bl).sanitized()) }
                            ) { Text(s.saveAndNextPage, fontSize = 12.sp) }
                        }
                        Button(
                            colors = ButtonDefaults.buttonColors(containerColor = pal.accent, contentColor = Color.White),
                            shape = RoundedCornerShape(12.dp),
                            onClick = { onApply(DocQuad(tl, tr, br, bl).sanitized()) }
                        ) { Text(s.save) }
                    }
                }
            }
        }
    }
}

/**
 * Interactive Drag-Anywhere Signature Placer:
 * Lets the user drag their handwritten signature smoothly with their finger to ANY spot on the page
 * and resize it from 14% to 58% of page width with live visual preview.
 */
@Composable
fun SignaturePlacementDialog(
    pal: SmartPdfPalette,
    s: SmartPdfStrings,
    page: DocPage,
    signatureVersion: Int,
    onDismiss: () -> Unit,
    onRedrawSignature: () -> Unit,
    onApply: (Float, Float, Float) -> Unit
) {
    val ctx = LocalContext.current
    val density = LocalDensity.current
    var cx by remember(page.id) { mutableFloatStateOf(page.safeSigX()) }
    var cy by remember(page.id) { mutableFloatStateOf(page.safeSigY()) }
    var widthFrac by remember(page.id) { mutableFloatStateOf(page.safeSigWidth()) }
    var boxSize by remember { mutableStateOf(IntSize(1, 1)) }

    var pageBmp by remember(page.id, page.filter, page.rotationDeg, page.quad) { mutableStateOf<Bitmap?>(null) }
    var sigBmp by remember(signatureVersion) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(page.id, page.filter, page.rotationDeg, page.quad, signatureVersion) {
        withContext(Dispatchers.IO) {
            val p = ImageAndPdfEngine.renderProcessedPage(ctx, page.copy(hasSignature = false), 850, null)
            val sig = ImageAndPdfEngine.loadSignatureBitmap(ctx)
            withContext(Dispatchers.Main) {
                pageBmp = p
                sigBmp = sig
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s.moveSignTitle, fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(s.moveSignHint, color = pal.sub, fontSize = 11.sp, lineHeight = 16.sp)
                // Always LTR inside page geometry so drag delta X matches pixel X in both AR & EN!
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(310.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF070D16)),
                        contentAlignment = Alignment.Center
                    ) {
                        val pBmp = pageBmp
                        val sBmp = sigBmp
                        if (pBmp != null && !pBmp.isRecycled) {
                            val ratio = (pBmp.width.toFloat() / pBmp.height.coerceAtLeast(1)).coerceIn(0.45f, 2.0f)
                            Box(
                                modifier = Modifier
                                    .aspectRatio(ratio)
                                    .onSizeChanged { boxSize = it }
                                    .pointerInput(page.id) {
                                        detectDragGestures { change, dragAmount ->
                                            change.consume()
                                            val w = boxSize.width.coerceAtLeast(1).toFloat()
                                            val h = boxSize.height.coerceAtLeast(1).toFloat()
                                            cx = (cx + dragAmount.x / w).coerceIn(0.08f, 0.92f)
                                            cy = (cy + dragAmount.y / h).coerceIn(0.06f, 0.94f)
                                        }
                                    }
                            ) {
                                Image(
                                    bitmap = pBmp.asImageBitmap(),
                                    contentDescription = null,
                                    contentScale = ContentScale.FillBounds,
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (sBmp != null && !sBmp.isRecycled && boxSize.width > 1) {
                                    val sigPxW = (boxSize.width * widthFrac).coerceIn(48f, boxSize.width * 0.72f)
                                    val sigAspect = sBmp.height.toFloat() / sBmp.width.coerceAtLeast(1).toFloat()
                                    val sigPxH = (sigPxW * sigAspect).coerceAtMost(boxSize.height * 0.35f)
                                    val leftPx = (cx * boxSize.width - sigPxW / 2f).coerceIn(0f, (boxSize.width - sigPxW).coerceAtLeast(0f))
                                    val topPx = (cy * boxSize.height - sigPxH / 2f).coerceIn(0f, (boxSize.height - sigPxH).coerceAtLeast(0f))
                                    val wDp = with(density) { sigPxW.toDp() }
                                    val hDp = with(density) { sigPxH.toDp() }

                                    Box(
                                        modifier = Modifier
                                            .offset { IntOffset(leftPx.roundToInt(), topPx.roundToInt()) }
                                            .size(wDp, hDp)
                                            .border(1.5.dp, Color(0xFF0EA5E9), RoundedCornerShape(6.dp))
                                            .background(Color(0xFF0EA5E9).copy(alpha = 0.10f), RoundedCornerShape(6.dp))
                                    ) {
                                        Image(
                                            bitmap = sBmp.asImageBitmap(),
                                            contentDescription = null,
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Size slider
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s.signSizeLabel, color = pal.sub, fontSize = 12.sp)
                    Spacer(Modifier.width(8.dp))
                    Slider(
                        value = widthFrac,
                        onValueChange = { widthFrac = it },
                        valueRange = 0.14f..0.58f,
                        modifier = Modifier.weight(1f)
                    )
                    Text("${(widthFrac * 100).roundToInt()}%", color = pal.text, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                // Quick alignment presets + Redraw button
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = false,
                        onClick = { cx = 0.78f; cy = 0.88f },
                        label = { Text(SignatureAnchor.BOTTOM_RIGHT.label(s.en), fontSize = 11.sp) }
                    )
                    FilterChip(
                        selected = false,
                        onClick = { cx = 0.50f; cy = 0.88f },
                        label = { Text(SignatureAnchor.BOTTOM_CENTER.label(s.en), fontSize = 11.sp) }
                    )
                    FilterChip(
                        selected = false,
                        onClick = { cx = 0.22f; cy = 0.88f },
                        label = { Text(SignatureAnchor.BOTTOM_LEFT.label(s.en), fontSize = 11.sp) }
                    )
                    FilterChip(
                        selected = false,
                        onClick = onRedrawSignature,
                        label = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Draw, null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(s.signaturePad, fontSize = 11.sp)
                            }
                        }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                colors = ButtonDefaults.buttonColors(containerColor = pal.accent, contentColor = Color.White),
                onClick = { onApply(cx, cy, widthFrac) }
            ) { Text(s.save) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(s.cancel) } }
    )
}

@Composable
fun PinLockScreen(
    pal: SmartPdfPalette,
    s: SmartPdfStrings,
    canUseBiometric: Boolean = false,
    onBiometricRequest: (() -> Unit)? = null,
    onUnlocked: () -> Unit
) {
    val ctx = LocalContext.current
    var entered by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var lockoutSec by remember { mutableLongStateOf(PinSecurity.remainingLockoutSeconds(ctx)) }

    LaunchedEffect(canUseBiometric) {
        if (canUseBiometric && lockoutSec <= 0L) {
            onBiometricRequest?.invoke()
        }
    }

    LaunchedEffect(lockoutSec) {
        if (lockoutSec > 0L) {
            delay(1000L)
            lockoutSec = PinSecurity.remainingLockoutSeconds(ctx)
        }
    }

    fun submit() {
        when (PinSecurity.verifyPin(ctx, entered)) {
            PinSecurity.VerifyStatus.OK -> onUnlocked()
            PinSecurity.VerifyStatus.WRONG_PIN -> {
                entered = ""
                errorMsg = s.wrongPin
            }
            PinSecurity.VerifyStatus.LOCKED_OUT -> {
                entered = ""
                lockoutSec = PinSecurity.remainingLockoutSeconds(ctx).coerceAtLeast(1L)
                errorMsg = s.lockedOut(lockoutSec)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(pal.bg)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(pal.accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Lock, contentDescription = null, tint = pal.accent, modifier = Modifier.size(34.dp))
            }
            Text(s.appName, color = pal.text, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
            Text(s.enterPinPrompt, color = pal.sub, fontSize = 13.sp, textAlign = TextAlign.Center)

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(6) { idx ->
                    val filled = idx < entered.length
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(if (filled) pal.accent else pal.border)
                    )
                }
            }

            if (lockoutSec > 0L) {
                Text(s.lockedOut(lockoutSec), color = pal.danger, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            } else if (errorMsg != null) {
                Text(errorMsg!!, color = pal.danger, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }

            if (canUseBiometric && onBiometricRequest != null && lockoutSec <= 0L) {
                OutlinedButton(
                    onClick = onBiometricRequest,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, pal.accent.copy(alpha = 0.7f))
                ) {
                    Icon(Icons.Default.Fingerprint, contentDescription = null, tint = pal.accent, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(s.biometricLabel, color = pal.text, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
            }

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9"),
                    listOf("C", "0", "DEL")
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    rows.forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            row.forEach { key ->
                                Surface(
                                    onClick = {
                                        if (lockoutSec > 0L) return@Surface
                                        errorMsg = null
                                        when (key) {
                                            "C" -> entered = ""
                                            "DEL" -> if (entered.isNotEmpty()) entered = entered.dropLast(1)
                                            else -> if (entered.length < 6) entered += key
                                        }
                                    },
                                    shape = CircleShape,
                                    color = pal.card,
                                    border = BorderStroke(1.dp, pal.border),
                                    modifier = Modifier.size(66.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        if (key == "DEL") {
                                            Icon(Icons.AutoMirrored.Filled.Backspace, null, tint = pal.sub, modifier = Modifier.size(20.dp))
                                        } else {
                                            Text(
                                                key,
                                                color = if (key == "C") pal.amber else pal.text,
                                                fontSize = 20.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Button(
                enabled = entered.length >= 4 && lockoutSec <= 0L,
                onClick = { submit() },
                colors = ButtonDefaults.buttonColors(containerColor = pal.accent, contentColor = Color.White),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(0.7f).height(48.dp)
            ) {
                Text(s.save, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        }
    }
}
