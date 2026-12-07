package com.sidhant.wallet.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sidhant.wallet.R
import com.sidhant.wallet.crypto.CryptoManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Arrays
import java.util.UUID

@Composable
fun AttachmentSection(
    frontImagePath: String?,
    backImagePath: String?,
    pdfPath: String?,
    pdfName: String?,
    crypto: CryptoManager
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    var frontBitmap by remember(frontImagePath) { mutableStateOf<Bitmap?>(null) }
    var backBitmap by remember(backImagePath) { mutableStateOf<Bitmap?>(null) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var activePdfSession by remember { mutableStateOf<Pair<String, ByteArray>?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                clearPdfPreviewCache(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            clearPdfPreviewCache(context)
            activePdfSession?.second?.let { Arrays.fill(it, 0.toByte()) }
            activePdfSession = null
        }
    }

    LaunchedEffect(frontImagePath) {
        frontBitmap = if (!frontImagePath.isNullOrEmpty()) {
            withContext(Dispatchers.IO) {
                crypto.decryptFileToBytes(frontImagePath)?.let { bytes ->
                    decodeSampledBitmap(bytes, 1440)
                }
            }
        } else {
            null
        }
    }

    LaunchedEffect(backImagePath) {
        backBitmap = if (!backImagePath.isNullOrEmpty()) {
            withContext(Dispatchers.IO) {
                crypto.decryptFileToBytes(backImagePath)?.let { bytes ->
                    decodeSampledBitmap(bytes, 1440)
                }
            }
        } else {
            null
        }
    }

    if (frontBitmap != null || backBitmap != null || !pdfPath.isNullOrEmpty()) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = stringResource(R.string.section_attachments),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(12.dp))

                if (frontBitmap != null || backBitmap != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val frontLabel = stringResource(R.string.label_front)
                        val backLabel = stringResource(R.string.label_back)
                        listOfNotNull(
                            frontBitmap?.let { frontLabel to it },
                            backBitmap?.let { backLabel to it }
                        ).forEach { (label, bmp) ->
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = stringResource(R.string.cd_side_image, label),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(120.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { previewBitmap = bmp },
                                    contentScale = ContentScale.Crop
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                if (!pdfPath.isNullOrEmpty()) {
                    if (frontBitmap != null || backBitmap != null) {
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .clickable {
                                coroutineScope.launch {
                                    val bytes = withContext(Dispatchers.IO) {
                                        try {
                                            crypto.decryptFileToBytes(pdfPath)
                                        } catch (_: Exception) {
                                            null
                                        }
                                    }
                                    if (bytes == null) {
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.toast_decrypt_pdf_failed),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    } else {
                                        activePdfSession?.second?.let { Arrays.fill(it, 0.toByte()) }
                                        activePdfSession = (pdfName ?: context.getString(R.string.label_attached_document)) to bytes
                                    }
                                }
                            }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.PictureAsPdf,
                            contentDescription = stringResource(R.string.cd_pdf_document),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pdfName ?: stringResource(R.string.label_attached_document),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.label_tap_to_open_doc),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    activePdfSession?.let { (title, bytes) ->
        PdfViewerDialog(
            title = title,
            pdfBytes = bytes,
            onDismiss = {
                Arrays.fill(bytes, 0.toByte())
                activePdfSession = null
            }
        )
    }

    previewBitmap?.let { bmp ->
        Dialog(
            onDismissRequest = { previewBitmap = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            var scale by remember(bmp) { mutableFloatStateOf(1f) }
            var offset by remember(bmp) { mutableStateOf(Offset.Zero) }
            var entered by remember(bmp) { mutableStateOf(false) }
            LaunchedEffect(bmp) { entered = true }
            val alpha by animateFloatAsState(
                targetValue = if (entered) 1f else 0f,
                animationSpec = tween(180),
                label = "previewAlpha"
            )
            val enterScale by animateFloatAsState(
                targetValue = if (entered) 1f else 0.92f,
                animationSpec = tween(180),
                label = "previewScale"
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { this.alpha = alpha }
                    .background(Color.Black.copy(alpha = 0.92f))
                    .pointerInput(bmp) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val newScale = (scale * zoom).coerceIn(1f, 4f)
                            scale = newScale
                            offset = if (newScale > 1f) offset + pan else Offset.Zero
                        }
                    }
                    .clickable {
                        if (scale <= 1.05f) previewBitmap = null
                        else {
                            scale = 1f
                            offset = Offset.Zero
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = stringResource(R.string.cd_full_image),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                        .graphicsLayer {
                            scaleX = scale * enterScale
                            scaleY = scale * enterScale
                            translationX = offset.x
                            translationY = offset.y
                        },
                    contentScale = ContentScale.Fit
                )
                IconButton(
                    onClick = { previewBitmap = null },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun PdfViewerDialog(
    title: String,
    pdfBytes: ByteArray,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var rendererState by remember(pdfBytes) { mutableStateOf<Pair<ParcelFileDescriptor, PdfRenderer>?>(null) }
    var loadFailed by remember(pdfBytes) { mutableStateOf(false) }

    LaunchedEffect(pdfBytes) {
        val opened = withContext(Dispatchers.IO) {
            try {
                val previewDir = File(context.cacheDir, "pdf_preview").apply { mkdirs() }
                val tmp = File(previewDir, "view_${UUID.randomUUID()}.pdf")
                FileOutputStream(tmp).use { it.write(pdfBytes) }
                val pfd = ParcelFileDescriptor.open(tmp, ParcelFileDescriptor.MODE_READ_ONLY)
                // Unlink immediately while FD remains open so no plaintext file persists on disk.
                tmp.delete()
                pfd to PdfRenderer(pfd)
            } catch (_: Exception) {
                null
            }
        }
        if (opened == null) {
            loadFailed = true
            Toast.makeText(context, context.getString(R.string.toast_cannot_open_pdf), Toast.LENGTH_SHORT).show()
            onDismiss()
        } else {
            rendererState = opened
        }
    }

    DisposableEffect(pdfBytes) {
        onDispose {
            rendererState?.let { (pfd, renderer) ->
                runCatching { renderer.close() }
                runCatching { pfd.close() }
            }
            rendererState = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF111113))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1C1C1F))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = Color.White
                    )
                }
            }

            val state = rendererState
            if (state == null && !loadFailed) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color.White)
                }
            } else if (state != null) {
                val (_, renderer) = state
                val pageCount = renderer.pageCount
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(pageCount) { index ->
                        PdfPageView(renderer = renderer, pageIndex = index, pageCount = pageCount)
                    }
                }
            }
        }
    }
}

@Composable
private fun PdfPageView(
    renderer: PdfRenderer,
    pageIndex: Int,
    pageCount: Int
) {
    var pageBitmap by remember(renderer, pageIndex) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(renderer, pageIndex) {
        pageBitmap = withContext(Dispatchers.IO) {
            synchronized(renderer) {
                renderer.openPage(pageIndex).use { page ->
                    val maxWidth = 1440
                    val scale = if (page.width > 0) minOf(2f, maxWidth.toFloat() / page.width) else 1f
                    val targetW = (page.width * scale).toInt().coerceIn(1, maxWidth)
                    val targetH = (page.height * scale).toInt().coerceIn(1, 4096)
                    val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                    Canvas(bmp).drawColor(android.graphics.Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bmp
                }
            }
        }
    }

    val bmp = pageBitmap
    if (bmp != null) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = stringResource(R.string.pdf_page_indicator, pageIndex + 1, pageCount),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp)),
                contentScale = ContentScale.FillWidth
            )
            Text(
                text = stringResource(R.string.pdf_page_indicator, pageIndex + 1, pageCount),
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 11.sp,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = 4.dp)
            )
        }
    }
}

fun clearPdfPreviewCache(context: Context) {
    val previewDir = File(context.cacheDir, "pdf_preview")
    if (previewDir.exists()) {
        previewDir.listFiles()?.forEach { it.delete() }
    }
}

private fun decodeSampledBitmap(bytes: ByteArray, maxDim: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0 || bounds.outWidth > 8192 || bounds.outHeight > 8192) {
        return null
    }
    var sampleSize = 1
    val largest = maxOf(bounds.outWidth, bounds.outHeight)
    while (largest / sampleSize > maxDim) {
        sampleSize *= 2
    }
    val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
}
