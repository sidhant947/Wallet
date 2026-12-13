package com.sidhant.wallet.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sidhant.wallet.R
import com.sidhant.wallet.crypto.CryptoManager
import com.sidhant.wallet.data.IdentityCard
import com.sidhant.wallet.data.PassCard
import com.sidhant.wallet.data.WalletCard
import com.sidhant.wallet.ui.components.CameraScanDialog
import com.sidhant.wallet.ui.components.GlassCard
import com.sidhant.wallet.ui.components.IdentityCardWidget
import com.sidhant.wallet.ui.components.PassCardWidget
import com.sidhant.wallet.ui.components.getCardGradient
import com.sidhant.wallet.ui.theme.DarkBackground
import com.sidhant.wallet.ui.theme.DarkElevatedSurface
import com.sidhant.wallet.ui.theme.LightElevatedSurface
import com.sidhant.wallet.util.AttachmentUtils
import com.sidhant.wallet.util.PkpassImporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val PaletteColors = listOf(
    "#0F0F0F", "#0F172A", "#1E293B", "#1E1B4B",
    "#2E1065", "#0C4A6E", "#134E4A", "#064E3B",
    "#78350F", "#4C0519", "#2563EB", "#7C3AED",
    "#DB2777", "#DC2626", "#D97706", "#059669"
)

class CardNumberVisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val trimmed = if (text.text.length >= 19) text.text.substring(0, 19) else text.text
        val out = StringBuilder()
        for (i in trimmed.indices) {
            out.append(trimmed[i])
            if ((i + 1) % 4 == 0 && i + 1 != trimmed.length) {
                out.append(' ')
            }
        }
        val offsetTranslator = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                if (offset <= 0) return 0
                val spaces = (offset - 1) / 4
                return (offset + spaces).coerceAtMost(out.length)
            }
            override fun transformedToOriginal(offset: Int): Int {
                if (offset <= 0) return 0
                val spaces = offset / 5
                return (offset - spaces).coerceAtMost(trimmed.length)
            }
        }
        return TransformedText(AnnotatedString(out.toString()), offsetTranslator)
    }
}

class ExpiryDateVisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val trimmed = if (text.text.length >= 4) text.text.substring(0, 4) else text.text
        val out = StringBuilder()
        for (i in trimmed.indices) {
            out.append(trimmed[i])
            if (i == 1 && trimmed.length > 2) {
                out.append('/')
            }
        }
        val offsetTranslator = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                if (offset <= 1) return offset
                return (offset + 1).coerceAtMost(out.length)
            }
            override fun transformedToOriginal(offset: Int): Int {
                if (offset <= 2) return offset
                return (offset - 1).coerceAtMost(trimmed.length)
            }
        }
        return TransformedText(AnnotatedString(out.toString()), offsetTranslator)
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(
        text = text,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun NoteTextField(
    value: String,
    onValueChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(R.string.field_additional_note)) },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        minLines = 2,
        maxLines = 4
    )
}

@Composable
private fun ColorThemePicker(
    selectedColor: String,
    onSelect: (String) -> Unit
) {
    Text(stringResource(R.string.section_color_theme), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        for (hex in PaletteColors) {
            val gradient = getCardGradient(hex)
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(gradient)
                    .border(
                        width = if (selectedColor == hex) 2.5.dp else 1.dp,
                        color = if (selectedColor == hex) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.2f),
                        shape = CircleShape
                    )
                    .clickable { onSelect(hex) },
                contentAlignment = Alignment.Center
            ) {
                if (selectedColor == hex) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IndividualAddScaffold(
    title: String,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable () -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background == DarkBackground
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, fontWeight = FontWeight.SemiBold) },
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
                                modifier = Modifier.size(18.dp).offset(x = 4.dp)
                            )
                        }
                    }
                },
                actions = actions,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            content()
        }
    }
}

@Composable
fun AddPaymentScreen(
    editWallet: WalletCard? = null,
    crypto: CryptoManager,
    onBack: () -> Unit,
    onSave: (WalletCard) -> Unit
) {
    IndividualAddScaffold(
        title = stringResource(if (editWallet != null) R.string.title_edit_card else R.string.title_add_payment),
        onBack = onBack
    ) {
        AddWalletForm(editWallet = editWallet, crypto = crypto, onSave = onSave)
    }
}

@Composable
fun AddPassScreen(
    editPass: PassCard? = null,
    crypto: CryptoManager,
    onBack: () -> Unit,
    onSave: (PassCard) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val isDark = MaterialTheme.colorScheme.background == DarkBackground

    val pkpassLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            coroutineScope.launch(Dispatchers.IO) {
                val imported = PkpassImporter.import(context, uri, crypto)
                withContext(Dispatchers.Main) {
                    if (imported != null) {
                        Toast.makeText(context, context.getString(R.string.pass_imported), Toast.LENGTH_SHORT).show()
                        onSave(imported)
                    } else {
                        Toast.makeText(context, context.getString(R.string.invalid_pkpass_file), Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    IndividualAddScaffold(
        title = stringResource(if (editPass != null) R.string.title_edit_pass else R.string.title_add_pass),
        onBack = onBack,
        actions = {
            if (editPass == null) {
                Box(
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isDark) DarkElevatedSurface else LightElevatedSurface),
                    contentAlignment = Alignment.Center
                ) {
                    IconButton(onClick = { pkpassLauncher.launch(arrayOf("*/*")) }) {
                        Icon(
                            imageVector = Icons.Default.FileOpen,
                            contentDescription = stringResource(R.string.cd_import_pkpass),
                            tint = if (isDark) Color.White else Color.Black,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    ) {
        AddPassForm(editPass = editPass, crypto = crypto, onSave = onSave)
    }
}

@Composable
fun AddIdentityScreen(
    editIdentity: IdentityCard? = null,
    crypto: CryptoManager,
    onBack: () -> Unit,
    onSave: (IdentityCard) -> Unit
) {
    IndividualAddScaffold(
        title = stringResource(if (editIdentity != null) R.string.title_edit_identity else R.string.title_add_identity),
        onBack = onBack
    ) {
        AddIdentityForm(editIdentity = editIdentity, crypto = crypto, onSave = onSave)
    }
}

@Composable
fun AttachmentPickerSection(
    frontImagePath: String?,
    backImagePath: String?,
    pdfPath: String?,
    pdfName: String?,
    onPickFront: () -> Unit,
    onPickBack: () -> Unit,
    onPickPdf: () -> Unit,
    onClearFront: () -> Unit,
    onClearBack: () -> Unit,
    onClearPdf: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.section_attachments),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.2.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AttachmentButton(
                label = stringResource(if (frontImagePath != null) R.string.attachment_front_attached else R.string.attachment_front_image),
                hasAttachment = frontImagePath != null,
                icon = Icons.Default.Image,
                onClick = onPickFront,
                onClear = onClearFront,
                modifier = Modifier.weight(1f)
            )

            AttachmentButton(
                label = stringResource(if (backImagePath != null) R.string.attachment_back_attached else R.string.attachment_back_image),
                hasAttachment = backImagePath != null,
                icon = Icons.Default.Image,
                onClick = onPickBack,
                onClear = onClearBack,
                modifier = Modifier.weight(1f)
            )
        }

        AttachmentButton(
            label = if (pdfPath != null) (pdfName ?: stringResource(R.string.attachment_pdf_attached)) else stringResource(R.string.attachment_attach_pdf),
            hasAttachment = pdfPath != null,
            icon = Icons.Default.PictureAsPdf,
            onClick = onPickPdf,
            onClear = onClearPdf,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun AttachmentButton(
    label: String,
    hasAttachment: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (hasAttachment) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                else MaterialTheme.colorScheme.surfaceVariant
            )
            .border(
                1.dp,
                if (hasAttachment) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                else Color.Transparent,
                RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f, fill = false)
        ) {
            Icon(
                imageVector = if (hasAttachment) Icons.Default.Check else icon,
                contentDescription = null,
                tint = if (hasAttachment) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = if (hasAttachment) FontWeight.Bold else FontWeight.Medium,
                color = if (hasAttachment) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
        if (hasAttachment) {
            IconButton(
                onClick = onClear,
                modifier = Modifier.size(20.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.cd_remove),
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun rememberAttachmentLauncher(
    crypto: CryptoManager,
    resolveFileName: Boolean = false,
    onSaved: (path: String, fileName: String?) -> Unit
): androidx.activity.result.ActivityResultLauncher<String> {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    return rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val result = withContext(Dispatchers.IO) {
                    val path = AttachmentUtils.saveAttachment(context, uri, crypto) ?: return@withContext null
                    val name = if (resolveFileName) AttachmentUtils.getFileName(context, uri) else null
                    path to name
                }
                if (result != null) {
                    onSaved(result.first, result.second)
                }
            }
        }
    }
}

@Composable
private fun rememberImagePicker(
    crypto: CryptoManager,
    onSaved: (path: String) -> Unit
): () -> Unit {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var showSourceDialog by remember { mutableStateOf(false) }
    var pendingCaptureFile by remember { mutableStateOf<File?>(null) }
    var pendingCaptureUri by remember { mutableStateOf<Uri?>(null) }

    val galleryLauncher = rememberAttachmentLauncher(crypto) { path, _ ->
        onSaved(path)
    }

    val takePictureLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val uri = pendingCaptureUri
        val file = pendingCaptureFile
        pendingCaptureUri = null
        pendingCaptureFile = null
        if (success && uri != null) {
            coroutineScope.launch {
                val path = withContext(Dispatchers.IO) {
                    try {
                        AttachmentUtils.saveAttachment(context, uri, crypto)
                    } finally {
                        file?.delete()
                    }
                }
                if (path != null) {
                    onSaved(path)
                }
            }
        } else {
            file?.delete()
        }
    }

    fun launchCamera() {
        val file = File.createTempFile("capture_", ".jpg", context.cacheDir)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        pendingCaptureFile = file
        pendingCaptureUri = uri
        takePictureLauncher.launch(uri)
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            launchCamera()
        } else {
            Toast.makeText(context, context.getString(R.string.camera_permission_required_photo), Toast.LENGTH_SHORT).show()
        }
    }

    if (showSourceDialog) {
        AlertDialog(
            onDismissRequest = { showSourceDialog = false },
            title = { Text(stringResource(R.string.attachment_image_source_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                showSourceDialog = false
                                if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                                    launchCamera()
                                } else {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(imageVector = Icons.Default.CameraAlt, contentDescription = null)
                        Text(stringResource(R.string.attachment_take_photo))
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                showSourceDialog = false
                                galleryLauncher.launch("image/*")
                            }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Image, contentDescription = null)
                        Text(stringResource(R.string.attachment_choose_gallery))
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showSourceDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    return { showSourceDialog = true }
}

@Composable
private fun AddWalletForm(
    editWallet: WalletCard? = null,
    crypto: CryptoManager,
    onSave: (WalletCard) -> Unit
) {
    var name by remember { mutableStateOf(editWallet?.name ?: "") }
    var number by remember { mutableStateOf(editWallet?.number ?: "") }
    var allowLongNumber by remember {
        mutableStateOf((editWallet?.number?.filter { it.isDigit() }?.length ?: 0) > 16)
    }
    var expiry by remember { mutableStateOf(editWallet?.expiry ?: "") }
    var issuer by remember { mutableStateOf(editWallet?.issuer ?: "") }
    var network by remember { mutableStateOf(editWallet?.network ?: "visa") }
    var cardType by remember { mutableStateOf(editWallet?.cardtype) }
    var selectedColor by remember { mutableStateOf(editWallet?.color ?: "#0F0F0F") }
    var note by remember { mutableStateOf(editWallet?.note ?: "") }
    var frontImagePath by remember { mutableStateOf(editWallet?.frontImagePath) }
    var backImagePath by remember { mutableStateOf(editWallet?.backImagePath) }
    var pdfPath by remember { mutableStateOf(editWallet?.pdfPath) }
    var pdfName by remember { mutableStateOf(editWallet?.pdfName) }

    val pickFront = rememberImagePicker(crypto) { path ->
        frontImagePath = path
    }

    val pickBack = rememberImagePicker(crypto) { path ->
        backImagePath = path
    }

    val pdfLauncher = rememberAttachmentLauncher(crypto, resolveFileName = true) { path, name ->
        pdfPath = path
        pdfName = name ?: "Card Document.pdf"
    }

    val networks = listOf("visa", "mastercard", "rupay", "amex", "discover", "unionpay")

    fun detectNetwork(num: String): String? {
        val clean = num.replace(" ", "")
        return when {
            clean.startsWith("4") -> "visa"
            clean.startsWith("51") || clean.startsWith("52") || clean.startsWith("53") ||
            clean.startsWith("54") || clean.startsWith("55") || clean.startsWith("2") -> "mastercard"
            clean.startsWith("34") || clean.startsWith("37") -> "amex"
            clean.startsWith("6011") || clean.startsWith("644") -> "discover"
            clean.startsWith("60") || clean.startsWith("65") || clean.startsWith("81") ||
            clean.startsWith("82") || clean.startsWith("508") -> "rupay"
            clean.startsWith("62") -> "unionpay"
            else -> null
        }
    }

    val previewCard = WalletCard(
        id = editWallet?.id,
        name = name.ifEmpty { stringResource(R.string.preview_card_name) },
        number = number.padEnd(16, '•'),
        expiry = expiry.ifEmpty { "••••" },
        issuer = issuer.ifEmpty { null },
        network = network,
        color = selectedColor,
        frontImagePath = frontImagePath,
        backImagePath = backImagePath,
        pdfPath = pdfPath,
        pdfName = pdfName
    )

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        GlassCard(
            card = previewCard,
            maskNumber = false
        )

        ColorThemePicker(selectedColor = selectedColor, onSelect = { selectedColor = it })

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(stringResource(R.string.field_cardholder_name)) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            singleLine = true
        )

        val maxCardDigits = if (allowLongNumber) 19 else 16
        OutlinedTextField(
            value = number,
            onValueChange = { input ->
                val digits = input.filter { it.isDigit() }.take(maxCardDigits)
                number = digits
                val detected = detectNetwork(digits)
                if (detected != null) network = detected
            },
            label = { Text(stringResource(R.string.field_card_number)) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            singleLine = true,
            visualTransformation = CardNumberVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.label_allow_long_number),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Switch(
                checked = allowLongNumber,
                onCheckedChange = { enabled ->
                    allowLongNumber = enabled
                    if (!enabled && number.length > 16) {
                        number = number.take(16)
                    }
                }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = expiry,
                onValueChange = { expiry = it.filter { c -> c.isDigit() }.take(4) },
                label = { FieldLabel(stringResource(R.string.field_expiry)) },
                placeholder = { Text(stringResource(R.string.placeholder_expiry)) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(16.dp),
                singleLine = true,
                visualTransformation = ExpiryDateVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )

            OutlinedTextField(
                value = issuer,
                onValueChange = { issuer = it },
                label = { FieldLabel(stringResource(R.string.field_issuer)) },
                placeholder = { Text("Chase") },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(16.dp),
                singleLine = true
            )
        }

        Text(stringResource(R.string.section_card_network), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (net in networks) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (network == net) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                        .clickable { network = net }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = net.uppercase(),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (network == net) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        val cardTypes = listOf(
            "Credit Card" to stringResource(R.string.card_type_credit),
            "Debit Card" to stringResource(R.string.card_type_debit),
            "Prepaid Card" to stringResource(R.string.card_type_prepaid)
        )
        Text(stringResource(R.string.section_card_type_optional), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for ((value, label) in cardTypes) {
                val isSelected = cardType == value
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                        .clickable { cardType = if (isSelected) null else value }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        NoteTextField(value = note, onValueChange = { note = it })

        AttachmentPickerSection(
            frontImagePath = frontImagePath,
            backImagePath = backImagePath,
            pdfPath = pdfPath,
            pdfName = pdfName,
            onPickFront = pickFront,
            onPickBack = pickBack,
            onPickPdf = { pdfLauncher.launch("application/pdf") },
            onClearFront = { frontImagePath = null },
            onClearBack = { backImagePath = null },
            onClearPdf = {
                pdfPath = null
                pdfName = null
            }
        )

        Spacer(modifier = Modifier.height(8.dp))

        Button(
            onClick = {
                if (name.isNotEmpty() && number.isNotEmpty() && expiry.isNotEmpty()) {
                    onSave(
                        WalletCard(
                            id = editWallet?.id,
                            name = name,
                            number = number,
                            expiry = expiry,
                            issuer = issuer.ifEmpty { null },
                            network = network,
                            cardtype = cardType,
                            color = selectedColor,
                            maxlimit = editWallet?.maxlimit,
                            billdate = editWallet?.billdate,
                            frontImagePath = frontImagePath,
                            backImagePath = backImagePath,
                            pdfPath = pdfPath,
                            pdfName = pdfName,
                            note = note.ifBlank { null },
                            orderIndex = editWallet?.orderIndex ?: 0
                        )
                    )
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            enabled = name.isNotBlank() && number.isNotBlank() && expiry.isNotBlank()
        ) {
            Text(stringResource(if (editWallet != null) R.string.action_update_card else R.string.action_save_card), fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }
    }
}

@Composable
private fun AddPassForm(
    editPass: PassCard? = null,
    crypto: CryptoManager,
    onSave: (PassCard) -> Unit
) {
    val context = LocalContext.current
    var orgName by remember { mutableStateOf(editPass?.organizationName ?: "") }
    var logoText by remember { mutableStateOf(editPass?.logoText ?: "") }
    var barcodeValue by remember { mutableStateOf(editPass?.barcodeValue ?: "") }
    var barcodeAltText by remember { mutableStateOf(editPass?.barcodeAltText ?: "") }
    var description by remember { mutableStateOf(editPass?.description ?: "") }
    var relevantDate by remember { mutableStateOf(editPass?.relevantDate ?: "") }
    var passType by remember { mutableStateOf(editPass?.type ?: "generic") }
    var transitType by remember { mutableStateOf(editPass?.transitType ?: "RAIL") }
    var barcodeFormat by remember { mutableStateOf(editPass?.barcodeFormat ?: "QR_CODE") }
    var selectedColor by remember { mutableStateOf(editPass?.backgroundColor ?: "") }

    fun initField(vararg keys: String): String {
        val map = editPass?.fields ?: return ""
        for (k in keys) {
            val v = map[k]?.toString()
            if (!v.isNullOrEmpty()) return v
        }
        return ""
    }

    var origin by remember { mutableStateOf(initField("origin", "departure")) }
    var originName by remember { mutableStateOf(initField("originName", "originCity", "originCode")) }
    var originTerminal by remember { mutableStateOf(initField("originTerminal")) }
    var destination by remember { mutableStateOf(initField("destination", "arrival")) }
    var destinationName by remember { mutableStateOf(initField("destinationName", "destinationCity", "destinationCode")) }
    var destinationTerminal by remember { mutableStateOf(initField("destinationTerminal")) }
    var carrierCode by remember { mutableStateOf(initField("carrierCode")) }
    var flightNumber by remember { mutableStateOf(initField("flightNumber", "flight")) }
    var gate by remember { mutableStateOf(initField("gate")) }
    var boardingGroup by remember { mutableStateOf(initField("boardingGroup")) }
    var boardingTime by remember { mutableStateOf(initField("boardingTime")) }
    var seat by remember { mutableStateOf(initField("seat")) }
    var seatClass by remember { mutableStateOf(initField("seatClass")) }
    var passengerName by remember { mutableStateOf(initField("passengerName", "holderName", "memberName", "accountName")) }
    var confirmationCode by remember { mutableStateOf(initField("confirmationCode")) }

    var venue by remember { mutableStateOf(initField("venue", "location")) }
    var venueAddress by remember { mutableStateOf(initField("venueAddress")) }
    var section by remember { mutableStateOf(initField("section")) }
    var row by remember { mutableStateOf(initField("row")) }
    var ticketNumber by remember { mutableStateOf(initField("ticketNumber")) }
    var ticketType by remember { mutableStateOf(initField("ticketType")) }

    var accountId by remember { mutableStateOf(initField("accountId")) }
    var points by remember { mutableStateOf(initField("points")) }
    var pointsLabel by remember { mutableStateOf(initField("pointsLabel")) }
    var secondaryPoints by remember { mutableStateOf(initField("secondaryPoints")) }
    var secondaryPointsLabel by remember { mutableStateOf(initField("secondaryPointsLabel")) }
    var tier by remember { mutableStateOf(initField("tier", "level")) }

    var balance by remember { mutableStateOf(initField("balance")) }
    var currencyCode by remember { mutableStateOf(initField("currencyCode")) }
    var cardNumber by remember { mutableStateOf(initField("cardNumber")) }
    var pin by remember { mutableStateOf(initField("pin")) }

    var tripType by remember { mutableStateOf(initField("tripType")) }
    var zone by remember { mutableStateOf(initField("zone")) }
    var fare by remember { mutableStateOf(initField("fare")) }

    var offerTitle by remember { mutableStateOf(initField("offerTitle", "discount")) }
    var promoCode by remember { mutableStateOf(initField("promoCode")) }
    var redemptionChannel by remember { mutableStateOf(initField("redemptionChannel")) }
    var validFrom by remember { mutableStateOf(initField("validFrom")) }
    var terms by remember { mutableStateOf(initField("terms")) }

    var header by remember { mutableStateOf(initField("header")) }
    var subheader by remember { mutableStateOf(initField("subheader")) }
    var row1Label by remember { mutableStateOf(initField("row1Label")) }
    var row1Value by remember { mutableStateOf(initField("row1Value")) }
    var row2Label by remember { mutableStateOf(initField("row2Label")) }
    var row2Value by remember { mutableStateOf(initField("row2Value")) }
    var row3Label by remember { mutableStateOf(initField("row3Label")) }
    var row3Value by remember { mutableStateOf(initField("row3Value")) }

    var frontImagePath by remember { mutableStateOf(editPass?.frontImagePath) }
    var backImagePath by remember { mutableStateOf(editPass?.backImagePath) }
    var pdfPath by remember { mutableStateOf(editPass?.fields?.get("pdfPath") as? String) }
    var showScanner by remember { mutableStateOf(false) }
    var showAdditionalInfo by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf(editPass?.note ?: "") }

    fun MutableMap<String, Any?>.putOrRemove(key: String, value: String) {
        if (value.isNotBlank()) put(key, value.trim()) else remove(key)
    }

    fun buildPassFields(): Map<String, Any?>? {
        val map = (editPass?.fields?.toMutableMap() ?: mutableMapOf()).apply {
            if (pdfPath != null) put("pdfPath", pdfPath) else remove("pdfPath")
            when (passType) {
                "boardingPass" -> {
                    putOrRemove("origin", origin)
                    putOrRemove("originName", originName)
                    putOrRemove("originTerminal", originTerminal)
                    putOrRemove("destination", destination)
                    putOrRemove("destinationName", destinationName)
                    putOrRemove("destinationTerminal", destinationTerminal)
                    putOrRemove("carrierCode", carrierCode)
                    putOrRemove("flightNumber", flightNumber)
                    putOrRemove("gate", gate)
                    putOrRemove("boardingGroup", boardingGroup)
                    putOrRemove("boardingTime", boardingTime)
                    putOrRemove("seat", seat)
                    putOrRemove("seatClass", seatClass)
                    putOrRemove("passengerName", passengerName)
                    putOrRemove("confirmationCode", confirmationCode)
                }
                "eventTicket" -> {
                    putOrRemove("venue", venue)
                    putOrRemove("venueAddress", venueAddress)
                    putOrRemove("section", section)
                    putOrRemove("row", row)
                    putOrRemove("seat", seat)
                    putOrRemove("gate", gate)
                    putOrRemove("holderName", passengerName)
                    putOrRemove("ticketNumber", ticketNumber)
                    putOrRemove("ticketType", ticketType)
                    putOrRemove("confirmationCode", confirmationCode)
                }
                "giftCard" -> {
                    putOrRemove("balance", balance)
                    putOrRemove("currencyCode", currencyCode)
                    putOrRemove("cardNumber", cardNumber)
                    putOrRemove("pin", pin)
                }
                "storeCard", "loyaltyCard" -> {
                    putOrRemove("memberName", passengerName)
                    putOrRemove("accountId", accountId)
                    putOrRemove("points", points)
                    putOrRemove("pointsLabel", pointsLabel)
                    putOrRemove("secondaryPoints", secondaryPoints)
                    putOrRemove("secondaryPointsLabel", secondaryPointsLabel)
                    putOrRemove("tier", tier)
                }
                "transit" -> {
                    putOrRemove("ticketType", ticketType)
                    putOrRemove("tripType", tripType)
                    putOrRemove("origin", origin)
                    putOrRemove("originCode", originName)
                    putOrRemove("destination", destination)
                    putOrRemove("destinationCode", destinationName)
                    putOrRemove("zone", zone)
                    putOrRemove("fare", fare)
                    putOrRemove("passengerName", passengerName)
                    putOrRemove("seat", seat)
                }
                "coupon", "offer" -> {
                    putOrRemove("offerTitle", offerTitle)
                    putOrRemove("promoCode", promoCode)
                    putOrRemove("redemptionChannel", redemptionChannel)
                    putOrRemove("validFrom", validFrom)
                    putOrRemove("terms", terms)
                }
                else -> {
                    putOrRemove("header", header)
                    putOrRemove("subheader", subheader)
                    putOrRemove("row1Label", row1Label)
                    putOrRemove("row1Value", row1Value)
                    putOrRemove("row2Label", row2Label)
                    putOrRemove("row2Value", row2Value)
                    putOrRemove("row3Label", row3Label)
                    putOrRemove("row3Value", row3Value)
                }
            }
        }
        return if (map.isNotEmpty()) map else null
    }

    val pickFront = rememberImagePicker(crypto) { path ->
        frontImagePath = path
    }

    val pickBack = rememberImagePicker(crypto) { path ->
        backImagePath = path
    }

    val pdfLauncher = rememberAttachmentLauncher(crypto) { path, _ ->
        pdfPath = path
    }

    if (showScanner) {
        CameraScanDialog(
            onDismiss = { showScanner = false },
            onBarcodeScanned = { raw, format ->
                showScanner = false
                barcodeValue = raw
                barcodeFormat = format
            }
        )
    }

    val previewPass = PassCard(
        id = editPass?.id,
        organizationName = orgName.ifEmpty { stringResource(R.string.preview_organization_name) },
        logoText = logoText.ifEmpty { null },
        barcodeValue = barcodeValue.ifEmpty { "WALLET-PASS-PREVIEW" },
        barcodeAltText = barcodeAltText.ifEmpty { null },
        description = description.ifEmpty { null },
        relevantDate = relevantDate.ifEmpty { null },
        transitType = if (passType == "transit") transitType else null,
        backgroundColor = selectedColor.ifEmpty { null },
        type = passType,
        barcodeFormat = barcodeFormat,
        frontImagePath = frontImagePath,
        backImagePath = backImagePath,
        fields = buildPassFields()
    )

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PassCardWidget(
            pass = previewPass,
            showBarcode = false,
            crypto = crypto,
            onClick = {}
        )

        Text(stringResource(R.string.section_pass_color), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val passColors = listOf("", "#1E3A5F", "#0F3D5E", "#3B1D5E", "#14532D", "#0E4D64", "#7C2D12", "#1F2937", "#B91C1C")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            for (hex in passColors) {
                val isSelected = selectedColor == hex
                val displayColor = if (hex.isEmpty()) MaterialTheme.colorScheme.surfaceVariant else Color(android.graphics.Color.parseColor(hex))
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(displayColor)
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.25f),
                            shape = CircleShape
                        )
                        .clickable { selectedColor = hex },
                    contentAlignment = Alignment.Center
                ) {
                    if (hex.isEmpty()) {
                        Text("A", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        OutlinedTextField(
            value = orgName,
            onValueChange = { orgName = it },
            label = { Text(stringResource(R.string.field_pass_name)) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            singleLine = true
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = barcodeValue,
                onValueChange = { barcodeValue = it },
                label = { Text(stringResource(R.string.field_code_value)) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(16.dp),
                singleLine = true
            )

            IconButton(onClick = { showScanner = true }) {
                Icon(Icons.Default.QrCodeScanner, contentDescription = stringResource(R.string.cd_scan))
            }
        }

        Text(stringResource(R.string.section_pass_type), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val passTypes = listOf("generic", "storeCard", "giftCard", "coupon", "eventTicket", "boardingPass", "transit")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (pt in passTypes) {
                val label = when (pt) {
                    "storeCard" -> stringResource(R.string.pass_cat_loyalty)
                    "giftCard" -> stringResource(R.string.pass_cat_gift_card)
                    "coupon" -> stringResource(R.string.pass_cat_offer)
                    "eventTicket" -> stringResource(R.string.pass_cat_event_ticket)
                    "boardingPass" -> stringResource(R.string.pass_cat_boarding_pass)
                    "transit" -> stringResource(R.string.pass_cat_transit)
                    else -> stringResource(R.string.pass_cat_generic)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (passType == pt) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                        .clickable { passType = pt }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (passType == pt) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        when (passType) {
            "boardingPass" -> {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = origin, onValueChange = { origin = it }, label = { FieldLabel(stringResource(R.string.field_origin_code)) }, placeholder = { Text("SFO") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), singleLine = true)
                    OutlinedTextField(value = destination, onValueChange = { destination = it }, label = { FieldLabel(stringResource(R.string.field_dest_code)) }, placeholder = { Text("JFK") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), singleLine = true)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = originName, onValueChange = { originName = it }, label = { FieldLabel(stringResource(R.string.field_origin_city)) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), singleLine = true)
                    OutlinedTextField(value = destinationName, onValueChange = { destinationName = it }, label = { FieldLabel(stringResource(R.string.field_dest_city)) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), singleLine = true)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = originTerminal, onValueChange = { originTerminal = it }, label = { FieldLabel(stringResource(R.string.field_dep_terminal)) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), singleLine = true)
                    OutlinedTextField(value = destinationTerminal, onValueChange = { destinationTerminal = it }, label = { FieldLabel(stringResource(R.string.field_arr_terminal)) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), singleLine = true)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = carrierCode, onValueChange = { carrierCode = it }, label = { FieldLabel(stringResource(R.string.field_carrier)) }, placeholder = { Text("DL") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), singleLine = true)
                    OutlinedTextField(value = flightNumber, onValueChange = { flightNumber = it }, label = { FieldLabel(stringResource(R.string.field_flight_num)) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), singleLine = true)
                    OutlinedTextField(value = gate, onValueChange = { gate = it }, label = { FieldLabel(stringResource(R.string.field_gate)) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), singleLine = true)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = seat, onValueChange = { seat = it }, label = { FieldLabel(stringResource(R.string.field_seat)) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), singleLine = true)
                    OutlinedTextField(value = boardingGroup, onValueChange = { boardingGroup = it }, label = { FieldLabel(stringResource(R.string.field_group)) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), singleLine = true)
                    OutlinedTextField(value = boardingTime, onValueChange = { boardingTime = it }, label = { FieldLabel(stringResource(R.string.field_boarding)) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), singleLine = true)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = passengerName, onValueChange = { passengerName = it }, label = { FieldLabel(stringResource(R.string.field_passenger_name)) }, modifier = Modifier.weight(1.3f), shape = RoundedCornerShape(16.dp), singleLine = true)
                    OutlinedTextField(value = seatClass, onValueChange = { seatClass = it }, label = { FieldLabel(stringResource(R.string.field_cabin_class)) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), singleLine = true)
                }
                OutlinedTextField(value = confirmationCode, onValueChange = { confirmationCode = it }, label = { FieldLabel(stringResource(R.string.field_confirmation_pnr)) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), singleLine = true)
            }
            "eventTicket" -> {
                OutlinedTextField(value = venue, onValueChange = { venue = it }, label = { FieldLabel(stringResource(R.string.field_venue_name)) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), singleLine = true)
                OutlinedTextField(value = venueAddress, onValueChange = { venueAddress = it }, label = { FieldLabel(stringResource(R.string.field_venue_address)) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), singleLine = true)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = section, onValueChange = { section = it }, label = { FieldLabel(stringResource(R.string.field_section)) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), singleLine = true)
                    OutlinedTextField(value = row, onValueChange = { row = it }, label = { FieldLabel(stringResource(R.string.field_row)) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), singleLine = true)
                    OutlinedTextField(value = seat, onValueChange = { seat = it }, label = { FieldLabel(stringResource(R.string.field_seat)) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), singleLine = true)
                    OutlinedTextField(value = gate, onValueChange = { gate = it }, label = { FieldLabel(stringResource(R.string.field_gate)) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), singleLine = true)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = passengerName, onValueChange = { passengerName = it }, label = { FieldLabel(stringResource(R.string.field_holder_name)) }, modifier = Modifier.weight(1.2f), shape = RoundedCornerShape(16.dp), singleLine = true)
                    OutlinedTextField(value = ticketType, onValueChange = { ticketType = it }, label = { FieldLabel(stringResource(R.string.field_ticket_type)) }, placeholder = { Text("VIP") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), singleLine = true)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = ticketNumber, onValueChange = { ticketNumber = it }, label = { FieldLabel(stringResource(R.string.field_ticket_number)) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), singleLine = true)
                    OutlinedTextField(value = confirmationCode, onValueChange = { confirmationCode = it }, label = { FieldLabel(stringResource(R.string.field_confirmation)) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), singleLine = true)
                }
            }
            "giftCard" -> {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = balance, onValueChange = { balance = it }, label = { FieldLabel(stringResource(R.string.field_balance)) }, placeholder = { Text("50.00") }, modifier = Modifier.weight(1.2f), shape = RoundedCornerShape(16.dp), singleLine = true)
                    OutlinedTextField(value = currencyCode, onValueChange = { currencyCode = it }, label = { FieldLabel(stringResource(R.string.field_currency)) }, placeholder = { Text("USD") }, modifier = Modifier.weight(0.8f), shape = RoundedCornerShape(16.dp), singleLine = true)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = cardNumber, onValueChange = { cardNumber = it }, label = { FieldLabel(stringResource(R.string.field_card_number)) }, modifier = Modifier.weight(1.2f), shape = RoundedCornerShape(16.dp), singleLine = true)
                    OutlinedTextField(value = pin, onValueChange = { pin = it }, label = { FieldLabel(stringResource(R.string.field_pin)) }, modifier = Modifier.weight(0.8f), shape = RoundedCornerShape(16.dp), singleLine = true)
                }
            }
            "storeCard", "loyaltyCard" -> {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = passengerName, onValueChange = { passengerName = it }, label = { FieldLabel(stringResource(R.string.field_account_name)) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), singleLine = true)
                    OutlinedTextField(value = accountId, onValueChange = { accountId = it }, label = { FieldLabel(stringResource(R.string.field_account_id)) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), singleLine = true)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = points, onValueChange = { points = it }, label = { FieldLabel(stringResource(R.string.field_points)) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), singleLine = true)
                    OutlinedTextField(value = pointsLabel, onValueChange = { pointsLabel = it }, label = { FieldLabel(stringResource(R.string.field_points_label)) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), singleLine = true)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = secondaryPoints, onValueChange = { secondaryPoints = it }, label = { FieldLabel(stringResource(R.string.field_second_points)) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), singleLine = true)
                    OutlinedTextField(value = secondaryPointsLabel, onValueChange = { secondaryPointsLabel = it }, label = { FieldLabel(stringResource(R.string.field_second_label)) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), singleLine = true)
                }
                OutlinedTextField(value = tier, onValueChange = { tier = it }, label = { FieldLabel(stringResource(R.string.field_membership_tier)) }, placeholder = { Text("Gold") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), singleLine = true)
            }
            "transit" -> {
                val transitLabels = mapOf(
                    "RAIL" to stringResource(R.string.transit_rail),
                    "BUS" to stringResource(R.string.transit_bus),
                    "SUBWAY" to stringResource(R.string.transit_subway),
                    "TRAM" to stringResource(R.string.transit_tram),
                    "FERRY" to stringResource(R.string.transit_ferry)
                )
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("RAIL", "BUS", "SUBWAY", "TRAM", "FERRY").forEach { mode ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (transitType == mode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { transitType = mode }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(transitLabels[mode] ?: mode, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (transitType == mode) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = ticketType, onValueChange = { ticketType = it }, label = { FieldLabel(stringResource(R.string.field_ticket_type)) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), singleLine = true)
                    OutlinedTextField(value = tripType, onValueChange = { tripType = it }, label = { FieldLabel(stringResource(R.string.field_trip_type)) }, placeholder = { Text("ONE_WAY") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), singleLine = true)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = origin, onValueChange = { origin = it }, label = { FieldLabel(stringResource(R.string.field_origin_station)) }, modifier = Modifier.weight(1.2f), shape = RoundedCornerShape(16.dp), singleLine = true)
                    OutlinedTextField(value = originName, onValueChange = { originName = it }, label = { FieldLabel(stringResource(R.string.field_code)) }, modifier = Modifier.weight(0.8f), shape = RoundedCornerShape(16.dp), singleLine = true)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = destination, onValueChange = { destination = it }, label = { FieldLabel(stringResource(R.string.field_dest_station)) }, modifier = Modifier.weight(1.2f), shape = RoundedCornerShape(16.dp), singleLine = true)
                    OutlinedTextField(value = destinationName, onValueChange = { destinationName = it }, label = { FieldLabel(stringResource(R.string.field_code)) }, modifier = Modifier.weight(0.8f), shape = RoundedCornerShape(16.dp), singleLine = true)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = zone, onValueChange = { zone = it }, label = { FieldLabel(stringResource(R.string.field_zone)) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), singleLine = true)
                    OutlinedTextField(value = fare, onValueChange = { fare = it }, label = { FieldLabel(stringResource(R.string.field_fare)) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), singleLine = true)
                    OutlinedTextField(value = seat, onValueChange = { seat = it }, label = { FieldLabel(stringResource(R.string.field_seat)) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), singleLine = true)
                }
                OutlinedTextField(value = passengerName, onValueChange = { passengerName = it }, label = { FieldLabel(stringResource(R.string.field_passenger_name)) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), singleLine = true)
            }
            "coupon", "offer" -> {
                OutlinedTextField(value = offerTitle, onValueChange = { offerTitle = it }, label = { FieldLabel(stringResource(R.string.field_offer_headline)) }, placeholder = { Text("20% OFF") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), singleLine = true)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = promoCode, onValueChange = { promoCode = it }, label = { FieldLabel(stringResource(R.string.field_promo_code)) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), singleLine = true)
                    OutlinedTextField(value = redemptionChannel, onValueChange = { redemptionChannel = it }, label = { FieldLabel(stringResource(R.string.field_channel)) }, placeholder = { Text("IN_STORE") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), singleLine = true)
                }
                OutlinedTextField(value = validFrom, onValueChange = { validFrom = it }, label = { FieldLabel(stringResource(R.string.field_valid_from)) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), singleLine = true)
                OutlinedTextField(value = terms, onValueChange = { terms = it }, label = { FieldLabel(stringResource(R.string.field_terms)) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), singleLine = true)
            }
        }

        if (editPass != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                    .clickable { showAdditionalInfo = !showAdditionalInfo }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.label_additional_info),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Icon(
                    imageVector = if (showAdditionalInfo) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = showAdditionalInfo) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    OutlinedTextField(
                        value = logoText,
                        onValueChange = { logoText = it },
                        label = { Text(stringResource(R.string.field_card_title_event)) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = barcodeAltText,
                        onValueChange = { barcodeAltText = it },
                        label = { Text(stringResource(R.string.field_barcode_alt_text)) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text(stringResource(R.string.field_description_note)) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = relevantDate,
                        onValueChange = { relevantDate = it },
                        label = { Text(stringResource(R.string.field_date_validity)) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        singleLine = true
                    )
                }
            }
        }

        Text(stringResource(R.string.section_barcode_format), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val formats = remember(barcodeFormat) {
            (listOf("QR_CODE", "CODE_128", "AZTEC", "PDF_417", "EAN_13") + barcodeFormat).distinct()
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (fmt in formats) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (barcodeFormat == fmt) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                        .clickable { barcodeFormat = fmt }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = fmt.replace("_", " "),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (barcodeFormat == fmt) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        NoteTextField(value = note, onValueChange = { note = it })

        AttachmentPickerSection(
            frontImagePath = frontImagePath,
            backImagePath = backImagePath,
            pdfPath = pdfPath,
            pdfName = "Pass Document.pdf",
            onPickFront = pickFront,
            onPickBack = pickBack,
            onPickPdf = { pdfLauncher.launch("application/pdf") },
            onClearFront = { frontImagePath = null },
            onClearBack = { backImagePath = null },
            onClearPdf = { pdfPath = null }
        )

        Spacer(modifier = Modifier.height(8.dp))

        Button(
            onClick = {
                if (orgName.isNotEmpty() && barcodeValue.isNotEmpty()) {
                    onSave(
                        PassCard(
                            id = editPass?.id,
                            organizationName = orgName,
                            logoText = logoText.ifEmpty { null },
                            barcodeValue = barcodeValue,
                            barcodeAltText = barcodeAltText.ifEmpty { null },
                            description = description.ifEmpty { null },
                            relevantDate = relevantDate.ifEmpty { null },
                            transitType = if (passType == "transit") transitType else null,
                            backgroundColor = selectedColor.ifEmpty { null },
                            type = passType,
                            barcodeFormat = barcodeFormat,
                            frontImagePath = frontImagePath,
                            backImagePath = backImagePath,
                            fields = buildPassFields(),
                            note = note.ifBlank { null },
                            orderIndex = editPass?.orderIndex ?: 0
                        )
                    )
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            enabled = orgName.isNotBlank() && barcodeValue.isNotBlank()
        ) {
            Text(stringResource(if (editPass != null) R.string.action_update_pass else R.string.action_save_pass), fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }
    }
}

@Composable
private fun AddIdentityForm(
    editIdentity: IdentityCard? = null,
    crypto: CryptoManager,
    onSave: (IdentityCard) -> Unit
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(editIdentity?.name ?: "") }
    var value by remember { mutableStateOf(editIdentity?.value ?: "") }
    var cardType by remember { mutableStateOf(editIdentity?.cardType ?: "Passport") }
    var selectedColor by remember { mutableStateOf(editIdentity?.color ?: "#0F0F0F") }
    var note by remember { mutableStateOf(editIdentity?.note ?: "") }
    var frontImagePath by remember { mutableStateOf(editIdentity?.frontImagePath) }
    var backImagePath by remember { mutableStateOf(editIdentity?.backImagePath) }
    var pdfPath by remember { mutableStateOf(editIdentity?.pdfPath) }
    var pdfName by remember { mutableStateOf(editIdentity?.pdfName) }

    val pickFront = rememberImagePicker(crypto) { path ->
        frontImagePath = path
    }

    val pickBack = rememberImagePicker(crypto) { path ->
        backImagePath = path
    }

    val pdfLauncher = rememberAttachmentLauncher(crypto, resolveFileName = true) { path, name ->
        pdfPath = path
        pdfName = name ?: "Identity Document.pdf"
    }

    val types = listOf("Passport", "Driver's License", "National ID", "Aadhaar", "Other")

    val previewIdentity = IdentityCard(
        id = editIdentity?.id,
        name = name.ifEmpty { stringResource(R.string.preview_full_name) },
        value = value.ifEmpty { "ID-1234-5678" },
        cardType = cardType,
        color = selectedColor,
        frontImagePath = frontImagePath,
        backImagePath = backImagePath,
        pdfPath = pdfPath,
        pdfName = pdfName
    )

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        IdentityCardWidget(
            identity = previewIdentity,
            onClick = {}
        )

        ColorThemePicker(selectedColor = selectedColor, onSelect = { selectedColor = it })

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(stringResource(R.string.field_full_name)) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            singleLine = true
        )

        OutlinedTextField(
            value = value,
            onValueChange = { value = it },
            label = { Text(stringResource(R.string.field_id_number)) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            singleLine = true
        )

        Text(stringResource(R.string.section_id_card_type), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val typeLabels = mapOf(
            "Passport" to stringResource(R.string.id_type_passport),
            "Driver's License" to stringResource(R.string.id_type_drivers_license),
            "National ID" to stringResource(R.string.id_type_national_id),
            "Aadhaar" to stringResource(R.string.id_type_aadhaar),
            "Other" to stringResource(R.string.id_type_other)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (t in types) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (cardType == t) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                        .clickable { cardType = t }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = typeLabels[t] ?: t,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (cardType == t) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        NoteTextField(value = note, onValueChange = { note = it })

        AttachmentPickerSection(
            frontImagePath = frontImagePath,
            backImagePath = backImagePath,
            pdfPath = pdfPath,
            pdfName = pdfName,
            onPickFront = pickFront,
            onPickBack = pickBack,
            onPickPdf = { pdfLauncher.launch("application/pdf") },
            onClearFront = { frontImagePath = null },
            onClearBack = { backImagePath = null },
            onClearPdf = {
                pdfPath = null
                pdfName = null
            }
        )

        Spacer(modifier = Modifier.height(8.dp))

        Button(
            onClick = {
                if (name.isNotEmpty() && value.isNotEmpty()) {
                    onSave(
                        IdentityCard(
                            id = editIdentity?.id,
                            name = name,
                            value = value,
                            cardType = cardType,
                            color = selectedColor,
                            frontImagePath = frontImagePath,
                            backImagePath = backImagePath,
                            pdfPath = pdfPath,
                            pdfName = pdfName,
                            note = note.ifBlank { null },
                            orderIndex = editIdentity?.orderIndex ?: 0
                        )
                    )
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            enabled = name.isNotBlank() && value.isNotBlank()
        ) {
            Text(stringResource(if (editIdentity != null) R.string.action_update_identity else R.string.action_save_identity), fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }
    }
}
