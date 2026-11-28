package com.sidhant.wallet.ui.screens

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import com.sidhant.wallet.R
import com.sidhant.wallet.ui.components.sharedCardElement
import kotlinx.coroutines.delay
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sidhant.wallet.crypto.CryptoManager
import com.sidhant.wallet.data.PassCard
import com.sidhant.wallet.ui.components.AttachmentSection
import com.sidhant.wallet.ui.components.PassCardWidget
import com.sidhant.wallet.ui.theme.DarkBackground
import com.sidhant.wallet.ui.theme.DarkBorder
import com.sidhant.wallet.ui.theme.DarkCardSurface
import com.sidhant.wallet.ui.theme.DarkElevatedSurface
import com.sidhant.wallet.ui.theme.ErrorRed
import com.sidhant.wallet.ui.theme.LightBorder
import com.sidhant.wallet.ui.theme.LightElevatedSurface
import com.sidhant.wallet.ui.theme.LightSurface
import com.sidhant.wallet.util.BarcodeUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PassDetailsScreen(
    pass: PassCard,
    crypto: CryptoManager,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onDelete: (Long) -> Unit,
    onToggleRedeemed: (PassCard) -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val isDark = MaterialTheme.colorScheme.background == DarkBackground
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showFullscreenBarcode by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1500)
            copied = false
        }
    }

    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

    fun copyToClipboard(text: String) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val clip = ClipData.newPlainText("Barcode", text).apply {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                description.extras = android.os.PersistableBundle().apply {
                    putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE, true)
                }
            }
        }
        clipboard.setPrimaryClip(clip)
        copied = true
        Toast.makeText(context, context.getString(R.string.toast_barcode_copied), Toast.LENGTH_SHORT).show()
    }

    val isSquareBarcode = pass.barcodeFormat?.contains("qr", ignoreCase = true) == true ||
        pass.barcodeFormat == "PKBarcodeFormatQR" ||
        pass.barcodeFormat?.contains("aztec", ignoreCase = true) == true

    var barcodeBitmap by remember(pass.barcodeValue, pass.barcodeFormat) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(pass.barcodeValue, pass.barcodeFormat) {
        barcodeBitmap = withContext(Dispatchers.Default) {
            BarcodeUtils.generateBarcodeBitmap(
                content = pass.barcodeValue,
                formatName = pass.barcodeFormat,
                width = if (isSquareBarcode) 800 else 960,
                height = if (isSquareBarcode) 800 else 360,
                foregroundColor = android.graphics.Color.BLACK,
                backgroundColor = android.graphics.Color.WHITE
            )
        }
    }

    val activeBarcode = barcodeBitmap
    if (showFullscreenBarcode && activeBarcode != null) {
        DisposableEffect(Unit) {
            val window = (context as? Activity)?.window
            val previousBrightness = window?.attributes?.screenBrightness ?: -1f
            if (window != null) {
                window.attributes = window.attributes.apply { screenBrightness = 1.0f }
            }
            onDispose {
                if (window != null) {
                    window.attributes = window.attributes.apply { screenBrightness = previousBrightness }
                }
            }
        }

        Dialog(
            onDismissRequest = { showFullscreenBarcode = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { showFullscreenBarcode = false }
                    .padding(24.dp)
            ) {
                IconButton(
                    onClick = { showFullscreenBarcode = false },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = Color.Black
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    Image(
                        bitmap = activeBarcode.asImageBitmap(),
                        contentDescription = null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (isSquareBarcode) 280.dp else 180.dp),
                        contentScale = ContentScale.Fit
                    )

                    Text(
                        text = pass.barcodeAltText?.takeIf { it.isNotBlank() } ?: pass.barcodeValue,
                        color = Color.Black,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = FontFamily.Monospace,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = if (isDark) DarkCardSurface else LightSurface,
            title = { Text(stringResource(R.string.delete_pass_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.delete_confirm_message, pass.organizationName)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        pass.id?.let { onDelete(it) }
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = ErrorRed)
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(pass.organizationName, fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    Box(
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isDark) DarkElevatedSurface else LightElevatedSurface),
                        contentAlignment = Alignment.Center
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBackIos,
                                contentDescription = stringResource(R.string.cd_back),
                                tint = if (isDark) Color.White else Color.Black,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                },
                actions = {
                    Box(
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isDark) DarkElevatedSurface else LightElevatedSurface),
                        contentAlignment = Alignment.Center
                    ) {
                        IconButton(onClick = onEdit) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = stringResource(R.string.action_edit),
                                tint = if (isDark) Color.White else Color.Black,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isDark) DarkElevatedSurface else LightElevatedSurface),
                        contentAlignment = Alignment.Center
                    ) {
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = stringResource(R.string.action_delete),
                                tint = ErrorRed,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            PassCardWidget(
                pass = pass,
                modifier = Modifier.sharedCardElement(pass.id?.let { "pass-$it" }),
                onClick = { copyToClipboard(pass.barcodeValue) }
            )

            if (barcodeBitmap != null) {
                FilledTonalButton(
                    onClick = { showFullscreenBarcode = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.action_show_barcode), modifier = Modifier.padding(start = 8.dp), fontSize = 13.sp)
                }
            }

            val isRedeemed = pass.fields?.get("isRedeemed") == true
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = { copyToClipboard(pass.barcodeValue) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Default.Check else Icons.Default.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (copied) stringResource(R.string.action_copied) else stringResource(R.string.action_copy_code),
                        modifier = Modifier.padding(start = 6.dp),
                        fontSize = 12.sp
                    )
                }

                FilledTonalButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        val updatedFields = (pass.fields?.toMutableMap() ?: mutableMapOf()).apply {
                            put("isRedeemed", !isRedeemed)
                        }
                        onToggleRedeemed(pass.copy(fields = updatedFields))
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = if (isRedeemed) Icons.Default.Replay else Icons.Default.CheckCircleOutline,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (isRedeemed) stringResource(R.string.action_mark_active) else stringResource(R.string.action_mark_redeemed),
                        modifier = Modifier.padding(start = 6.dp),
                        fontSize = 12.sp
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (isDark) DarkCardSurface else LightSurface)
                    .border(0.5.dp, if (isDark) DarkBorder else LightBorder, RoundedCornerShape(20.dp))
                    .padding(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = stringResource(R.string.section_pass_details),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                        color = if (isDark) Color.White.copy(alpha = 0.38f) else Color.Black.copy(alpha = 0.38f)
                    )

                    DetailRow(label = stringResource(R.string.detail_organization), value = pass.organizationName)
                    HorizontalDivider(thickness = 0.5.dp, color = if (isDark) DarkBorder else LightBorder)
                    DetailRow(label = stringResource(R.string.detail_barcode_value), value = pass.barcodeValue, isMonospace = true)

                    pass.barcodeFormat?.let {
                        HorizontalDivider(thickness = 0.5.dp, color = if (isDark) DarkBorder else LightBorder)
                        DetailRow(label = stringResource(R.string.detail_format), value = it)
                    }
                    pass.barcodeAltText?.let {
                        HorizontalDivider(thickness = 0.5.dp, color = if (isDark) DarkBorder else LightBorder)
                        DetailRow(label = stringResource(R.string.detail_alt_text), value = it)
                    }
                    HorizontalDivider(thickness = 0.5.dp, color = if (isDark) DarkBorder else LightBorder)
                    DetailRow(label = stringResource(R.string.detail_pass_type), value = pass.type)

                    pass.description?.let {
                        HorizontalDivider(thickness = 0.5.dp, color = if (isDark) DarkBorder else LightBorder)
                        DetailRow(label = stringResource(R.string.detail_description), value = it)
                    }
                    pass.relevantDate?.let {
                        HorizontalDivider(thickness = 0.5.dp, color = if (isDark) DarkBorder else LightBorder)
                        DetailRow(label = stringResource(R.string.detail_relevant_date), value = it)
                    }

                    if (pass.fields != null) {
                        for ((k, v) in pass.fields) {
                            if (v != null && k != "pdfPath" && k != "isRedeemed") {
                                val label = k.replace(Regex("([a-z])([A-Z])"), "$1 $2")
                                    .replaceFirstChar { it.uppercase() }
                                HorizontalDivider(thickness = 0.5.dp, color = if (isDark) DarkBorder else LightBorder)
                                DetailRow(label = label, value = v.toString())
                            }
                        }
                    }

                    pass.note?.takeIf { it.isNotBlank() }?.let {
                        HorizontalDivider(thickness = 0.5.dp, color = if (isDark) DarkBorder else LightBorder)
                        DetailRow(label = stringResource(R.string.detail_note), value = it)
                    }
                }
            }

            AttachmentSection(
                frontImagePath = pass.frontImagePath,
                backImagePath = pass.backImagePath,
                pdfPath = pass.fields?.get("pdfPath") as? String,
                pdfName = "Pass Document.pdf",
                crypto = crypto
            )

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
