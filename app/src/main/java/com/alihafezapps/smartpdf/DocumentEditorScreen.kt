package com.alihafezapps.smartpdf

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun DocumentEditorScreen(
    pal: SmartPdfPalette,
    s: SmartPdfStrings,
    en: Boolean,
    doc: ScannedDoc,
    folders: List<DocFolder>,
    signatureVersion: Int,
    onBack: () -> Unit,
    onUpdateDoc: (ScannedDoc) -> Unit,
    onDeletePageFile: (String) -> Unit,
    onAddPageCamera: () -> Unit,
    onAddPageGallery: () -> Unit,
    onSharePdf: (ScannedDoc) -> Unit,
    onSavePdf: (ScannedDoc) -> Unit,
    onSharePageJpg: (DocPage, ScannedDoc) -> Unit,
    onOpenSignaturePad: () -> Unit
) {
    val ctx = LocalContext.current
    var selectedIdx by remember(doc.id, doc.pages.size) {
        mutableIntStateOf(0.coerceAtMost((doc.pages.size - 1).coerceAtLeast(0)))
    }
    if (selectedIdx >= doc.pages.size && doc.pages.isNotEmpty()) {
        selectedIdx = doc.pages.lastIndex
    }
    val currentPage = doc.pages.getOrNull(selectedIdx)

    var showRenameDialog by remember { mutableStateOf(false) }
    var showCropDialog by remember { mutableStateOf(false) }
    var watermarkInput by remember(doc.id, doc.watermarkText) { mutableStateOf(doc.watermarkText) }

    fun updateCurrentPage(transform: (DocPage) -> DocPage) {
        if (currentPage == null) return
        val nextPages = doc.pages.mapIndexed { idx, p -> if (idx == selectedIdx) transform(p) else p }
        onUpdateDoc(doc.copy(pages = nextPages, updatedAtMillis = System.currentTimeMillis()))
    }

    Scaffold(
        containerColor = pal.bg,
        topBar = {
            Surface(color = pal.navBar) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = s.back, tint = pal.text)
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showRenameDialog = true }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                doc.title,
                                color = pal.text,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.Default.Edit, null, tint = pal.sub, modifier = Modifier.size(14.dp))
                        }
                        Text(
                            if (doc.pages.isEmpty()) s.pagesCount(0)
                            else "${s.pageOf(selectedIdx + 1, doc.pages.size)} • ${doc.pageSize.label(en)}",
                            color = pal.sub,
                            fontSize = 11.sp
                        )
                    }
                    IconButton(
                        enabled = doc.pages.isNotEmpty(),
                        onClick = { onSharePdf(doc) }
                    ) {
                        Icon(Icons.Default.Share, contentDescription = s.sharePdf, tint = pal.accent)
                    }
                    Button(
                        enabled = doc.pages.isNotEmpty(),
                        onClick = { onSavePdf(doc) },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = pal.accent, contentColor = Color.White),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.Download, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(s.savePdf, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    ) { pad ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(pad)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Main live page preview
            Card(
                modifier = Modifier.fillMaxWidth().height(360.dp),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = pal.card),
                border = BorderStroke(0.8.dp, pal.border)
            ) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (currentPage != null) {
                        AsyncPageImage(
                            page = currentPage,
                            maxDimPx = 1100,
                            signatureReloadKey = signatureVersion,
                            contentScale = ContentScale.Fit,
                            pal = pal,
                            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp))
                        )
                        if (doc.watermarkText.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color.Black.copy(alpha = 0.55f),
                                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
                            ) {
                                Text(
                                    doc.watermarkText,
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    } else {
                        Text(s.emptyDocs, color = pal.sub, fontSize = 13.sp, modifier = Modifier.padding(16.dp))
                    }
                }
            }

            // Page thumbnails strip + add camera/gallery pages
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                doc.pages.forEachIndexed { idx, p ->
                    val active = idx == selectedIdx
                    Box(
                        modifier = Modifier
                            .size(width = 62.dp, height = 82.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(
                                if (active) 2.2.dp else 0.8.dp,
                                if (active) pal.accent else pal.border,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { selectedIdx = idx }
                    ) {
                        AsyncPageImage(
                            page = p,
                            maxDimPx = 220,
                            signatureReloadKey = signatureVersion,
                            contentScale = ContentScale.Crop,
                            pal = pal,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .background(Color.Black.copy(alpha = 0.58f))
                                .padding(vertical = 1.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("${idx + 1}", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Add page via Camera
                Surface(
                    onClick = onAddPageCamera,
                    shape = RoundedCornerShape(10.dp),
                    color = pal.accent.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, pal.accent.copy(alpha = 0.5f)),
                    modifier = Modifier.size(width = 68.dp, height = 82.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(4.dp)
                    ) {
                        Icon(Icons.Default.AddAPhoto, null, tint = pal.accent, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.height(4.dp))
                        Text(s.addPageCamera, color = pal.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }

                // Add page via Gallery
                Surface(
                    onClick = onAddPageGallery,
                    shape = RoundedCornerShape(10.dp),
                    color = pal.card,
                    border = BorderStroke(1.dp, pal.border),
                    modifier = Modifier.size(width = 68.dp, height = 82.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(4.dp)
                    ) {
                        Icon(Icons.Default.PhotoLibrary, null, tint = pal.emerald, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.height(4.dp))
                        Text(s.addPageGallery, color = pal.text, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }

            if (currentPage != null) {
                // Filter selector card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = pal.card),
                    border = BorderStroke(0.8.dp, pal.border)
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.AutoFixHigh, null, tint = pal.amber, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                currentPage.filter.label(en),
                                color = pal.text,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                modifier = Modifier.weight(1f)
                            )
                            if (doc.pages.size > 1) {
                                TextButton(
                                    onClick = {
                                        val nextPages = doc.pages.map { it.copy(filter = currentPage.filter) }
                                        onUpdateDoc(doc.copy(pages = nextPages, updatedAtMillis = System.currentTimeMillis()))
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) { Text(s.applyFilterAll, fontSize = 11.sp) }
                            }
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ScanFilter.entries.forEach { f ->
                                FilterChip(
                                    selected = currentPage.filter == f,
                                    onClick = { updateCurrentPage { it.copy(filter = f) } },
                                    label = { Text(f.label(en), fontSize = 12.sp) }
                                )
                            }
                        }
                    }
                }

                // Page editing actions (Rotate, Crop, Signature, Reorder, Share JPG, Delete)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = pal.card),
                    border = BorderStroke(0.8.dp, pal.border)
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                onClick = { updateCurrentPage { it.copy(rotationDeg = (it.safeRotation() + 90) % 360) } }
                            ) {
                                Icon(Icons.Default.RotateRight, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(s.rotate90, fontSize = 12.sp)
                            }
                            OutlinedButton(
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                onClick = { showCropDialog = true }
                            ) {
                                Icon(Icons.Default.Crop, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(s.cropBtn, fontSize = 12.sp)
                            }
                            OutlinedButton(
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                onClick = {
                                    if (!ImageAndPdfEngine.hasSavedSignature(ctx)) {
                                        Toast.makeText(ctx, s.needSignatureFirst, Toast.LENGTH_SHORT).show()
                                        onOpenSignaturePad()
                                    } else {
                                        updateCurrentPage { it.copy(hasSignature = !it.hasSignature) }
                                    }
                                }
                            ) {
                                Icon(Icons.Default.Draw, null, tint = if (currentPage.hasSignature) pal.emerald else pal.accent, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    if (currentPage.hasSignature) "${s.signPage} ✓" else s.signPage,
                                    fontSize = 12.sp,
                                    color = if (currentPage.hasSignature) pal.emerald else pal.text
                                )
                            }
                            OutlinedButton(
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                onClick = { onSharePageJpg(currentPage, doc) }
                            ) {
                                Icon(Icons.Default.Image, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(s.shareJpg, fontSize = 12.sp)
                            }
                        }

                        if (currentPage.hasSignature) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.horizontalScroll(rememberScrollState())
                            ) {
                                Text(s.signPosLabel, color = pal.sub, fontSize = 11.sp)
                                SignatureAnchor.entries.forEach { anchor ->
                                    FilterChip(
                                        selected = currentPage.signatureAnchor == anchor,
                                        onClick = { updateCurrentPage { it.copy(signatureAnchor = anchor) } },
                                        label = { Text(anchor.label(en), fontSize = 11.sp) }
                                    )
                                }
                            }
                        }

                        if (doc.pages.size > 1) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedButton(
                                    enabled = selectedIdx > 0,
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    onClick = {
                                        val moved = SmartPdfEngine.movePage(doc.pages, selectedIdx, selectedIdx - 1)
                                        onUpdateDoc(doc.copy(pages = moved, updatedAtMillis = System.currentTimeMillis()))
                                        selectedIdx--
                                    }
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null, modifier = Modifier.size(16.dp))
                                    Text(s.moveLeft, fontSize = 11.sp)
                                }
                                OutlinedButton(
                                    enabled = selectedIdx < doc.pages.lastIndex,
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    onClick = {
                                        val moved = SmartPdfEngine.movePage(doc.pages, selectedIdx, selectedIdx + 1)
                                        onUpdateDoc(doc.copy(pages = moved, updatedAtMillis = System.currentTimeMillis()))
                                        selectedIdx++
                                    }
                                ) {
                                    Text(s.moveRight, fontSize = 11.sp)
                                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, modifier = Modifier.size(16.dp))
                                }
                                Spacer(Modifier.weight(1f))
                                TextButton(
                                    onClick = {
                                        val removed = currentPage
                                        val nextPages = doc.pages.filterNot { it.id == removed.id }
                                        onUpdateDoc(doc.copy(pages = nextPages, updatedAtMillis = System.currentTimeMillis()))
                                        onDeletePageFile(removed.imageFileName)
                                        selectedIdx = selectedIdx.coerceAtMost((nextPages.size - 1).coerceAtLeast(0))
                                    }
                                ) {
                                    Icon(Icons.Default.Delete, null, tint = pal.danger, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(s.deletePage, color = pal.danger, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }

            // PDF Export Settings card (Page Size, Quality, Watermark)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = pal.card),
                border = BorderStroke(0.8.dp, pal.border)
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(s.pdfSettingsTitle, color = pal.text, fontWeight = FontWeight.Bold, fontSize = 14.sp)

                    Text(s.pageSizeLabel, color = pal.sub, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PageSizeOption.entries.forEach { sz ->
                            FilterChip(
                                selected = doc.pageSize == sz,
                                onClick = { onUpdateDoc(doc.copy(pageSize = sz, updatedAtMillis = System.currentTimeMillis())) },
                                label = { Text(sz.label(en), fontSize = 12.sp) }
                            )
                        }
                    }

                    Text(s.qualityLabel, color = pal.sub, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PdfQuality.entries.forEach { q ->
                            FilterChip(
                                selected = doc.quality == q,
                                onClick = { onUpdateDoc(doc.copy(quality = q, updatedAtMillis = System.currentTimeMillis())) },
                                label = { Text(q.label(en), fontSize = 12.sp) }
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = watermarkInput,
                            onValueChange = { watermarkInput = it.take(60) },
                            label = { Text(s.watermarkLabel, fontSize = 12.sp) },
                            placeholder = { Text(s.watermarkHint, fontSize = 12.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = pal.accent, contentColor = Color.White),
                            onClick = {
                                onUpdateDoc(
                                    doc.copy(
                                        watermarkText = SmartPdfEngine.sanitizeText(watermarkInput, 60),
                                        updatedAtMillis = System.currentTimeMillis()
                                    )
                                )
                                Toast.makeText(ctx, s.save + " ✓", Toast.LENGTH_SHORT).show()
                            }
                        ) { Text(s.save, fontSize = 12.sp) }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (showRenameDialog) {
        var titleText by remember(doc.title) { mutableStateOf(doc.title) }
        var folderId by remember(doc.folderId) { mutableStateOf(doc.folderId) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text(s.renameDoc, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = titleText,
                        onValueChange = { titleText = it.take(80) },
                        label = { Text(s.docTitleLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(s.folderLabel, color = pal.sub, fontSize = 12.sp)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        (FolderCatalog.defaults + folders).forEach { f ->
                            FilterChip(
                                selected = folderId == f.id,
                                onClick = { folderId = f.id },
                                label = { Text(f.label(en), fontSize = 12.sp) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val clean = SmartPdfEngine.sanitizeText(titleText, 80)
                    if (clean.isNotEmpty()) {
                        onUpdateDoc(doc.copy(title = clean, folderId = folderId, updatedAtMillis = System.currentTimeMillis()))
                        showRenameDialog = false
                    }
                }) { Text(s.save) }
            },
            dismissButton = { TextButton(onClick = { showRenameDialog = false }) { Text(s.cancel) } }
        )
    }

    if (showCropDialog && currentPage != null) {
        CropPageDialog(
            pal = pal,
            s = s,
            page = currentPage,
            onDismiss = { showCropDialog = false },
            onApply = { rect ->
                updateCurrentPage { it.copy(crop = rect) }
                showCropDialog = false
            }
        )
    }
}
