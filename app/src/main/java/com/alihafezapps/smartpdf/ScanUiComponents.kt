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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Description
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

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
    var bmp by remember(page, maxDimPx, signatureReloadKey) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(page, maxDimPx, signatureReloadKey) {
        val loaded = withContext(Dispatchers.IO) {
            val sig = if (page.hasSignature) ImageAndPdfEngine.loadSignatureBitmap(ctx) else null
            val res = ImageAndPdfEngine.renderProcessedPage(ctx, page, maxDimPx, sig)
            sig?.recycle()
            res
        }
        bmp = loaded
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
    var inkColor by remember { mutableStateOf(Color(0xFF0F2C67)) } // Classic dark ink blue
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

                // Drawing Pad (always crisp white paper background)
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
                        // Subtle baseline guide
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

@Composable
fun CropPageDialog(
    pal: SmartPdfPalette,
    s: SmartPdfStrings,
    page: DocPage,
    onDismiss: () -> Unit,
    onApply: (CropRect) -> Unit
) {
    val ctx = LocalContext.current
    var left by remember(page.id) { mutableFloatStateOf(page.crop.left) }
    var top by remember(page.id) { mutableFloatStateOf(page.crop.top) }
    var right by remember(page.id) { mutableFloatStateOf(page.crop.right) }
    var bottom by remember(page.id) { mutableFloatStateOf(page.crop.bottom) }

    var previewBmp by remember(page.id) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(page.id) {
        previewBmp = withContext(Dispatchers.IO) {
            ImageAndPdfEngine.renderProcessedPage(
                ctx,
                page.copy(crop = CropRect(), hasSignature = false),
                700
            )
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s.cropTitle, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = previewBmp
                    if (bmp != null && !bmp.isRecycled) {
                        val ratio = (bmp.width.toFloat() / bmp.height.coerceAtLeast(1)).coerceIn(0.45f, 2.2f)
                        Box(modifier = Modifier.aspectRatio(ratio)) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier.fillMaxSize()
                            )
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val cl = left.coerceIn(0f, 0.85f) * size.width
                                val ct = top.coerceIn(0f, 0.85f) * size.height
                                val cr = right.coerceIn(left + 0.10f, 1f) * size.width
                                val cb = bottom.coerceIn(top + 0.10f, 1f) * size.height
                                val dim = Color.Black.copy(alpha = 0.52f)
                                drawRect(dim, Offset.Zero, Size(size.width, ct))
                                drawRect(dim, Offset(0f, cb), Size(size.width, size.height - cb))
                                drawRect(dim, Offset(0f, ct), Size(cl, cb - ct))
                                drawRect(dim, Offset(cr, ct), Size(size.width - cr, cb - ct))
                                drawRect(
                                    color = pal.accent,
                                    topLeft = Offset(cl, ct),
                                    size = Size(cr - cl, cb - ct),
                                    style = Stroke(width = 3.5f)
                                )
                            }
                        }
                    }
                }

                // Quick trim presets
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = CropRect(left, top, right, bottom).isFull,
                        onClick = { left = 0f; top = 0f; right = 1f; bottom = 1f },
                        label = { Text(s.resetCrop, fontSize = 11.sp) }
                    )
                    FilterChip(
                        selected = false,
                        onClick = { left = 0.06f; top = 0.06f; right = 0.94f; bottom = 0.94f },
                        label = { Text("90%", fontSize = 11.sp) }
                    )
                    FilterChip(
                        selected = false,
                        onClick = { left = 0.12f; top = 0.12f; right = 0.88f; bottom = 0.88f },
                        label = { Text("75%", fontSize = 11.sp) }
                    )
                }

                CropSliderRow(s.cropTop, top, 0f..0.45f) { top = it.coerceAtMost(bottom - 0.12f) }
                CropSliderRow(s.cropBottom, 1f - bottom, 0f..0.45f) { bottom = (1f - it).coerceAtLeast(top + 0.12f) }
                CropSliderRow(s.cropLeft, left, 0f..0.45f) { left = it.coerceAtMost(right - 0.12f) }
                CropSliderRow(s.cropRight, 1f - right, 0f..0.45f) { right = (1f - it).coerceAtLeast(left + 0.12f) }
            }
        },
        confirmButton = {
            Button(
                colors = ButtonDefaults.buttonColors(containerColor = pal.accent, contentColor = Color.White),
                onClick = { onApply(CropRect(left, top, right, bottom).normalized()) }
            ) { Text(s.save) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(s.cancel) } }
    )
}

@Composable
private fun CropSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 11.sp, modifier = Modifier.width(74.dp))
        Slider(
            value = value.coerceIn(range),
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.weight(1f)
        )
    }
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

            // Always LTR for numeric keypad 1-2-3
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
