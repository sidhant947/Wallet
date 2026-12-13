package com.sidhant.wallet.ui.screens

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sidhant.wallet.R
import com.sidhant.wallet.ui.theme.DarkBackground
import com.sidhant.wallet.ui.theme.DarkBorder
import com.sidhant.wallet.ui.theme.DarkCardSurface
import com.sidhant.wallet.ui.theme.DarkElevatedSurface
import com.sidhant.wallet.ui.theme.LightBorder
import com.sidhant.wallet.ui.theme.LightElevatedSurface
import com.sidhant.wallet.ui.theme.LightSurface
import com.sidhant.wallet.util.BackupManager
import com.sidhant.wallet.util.LocaleHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    requireBiometric: Boolean,
    themeMode: String,
    useSystemFont: Boolean,
    showPassBarcode: Boolean,
    paymentCardsOnly: Boolean,
    languageCode: String,
    defaultHomeTab: Int,
    backupManager: BackupManager,
    onBack: () -> Unit,
    onBiometricToggle: (Boolean) -> Unit,
    onThemeChange: (String) -> Unit,
    onSystemFontToggle: (Boolean) -> Unit,
    onShowPassBarcodeToggle: (Boolean) -> Unit,
    onPaymentCardsOnlyToggle: (Boolean) -> Unit,
    onLanguageChange: (String) -> Unit,
    onDefaultTabChange: (Int) -> Unit,
    onDataRestored: () -> Unit,
    onRetryMigration: () -> Int
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val isDark = MaterialTheme.colorScheme.background == DarkBackground

    var isBackupBusy by remember { mutableStateOf(false) }
    var showExportPasswordDialog by remember { mutableStateOf(false) }
    var showImportPasswordDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showDefaultTabDialog by remember { mutableStateOf(false) }
    var showTrademarkDialog by remember { mutableStateOf(false) }

    var selectedImportUri by remember { mutableStateOf<Uri?>(null) }
    var pendingExportPassword by remember { mutableStateOf("") }
    var exportPasswordInput by remember { mutableStateOf("") }
    var importPasswordInput by remember { mutableStateOf("") }

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri = result.data?.data
            if (uri != null) {
                isBackupBusy = true
                coroutineScope.launch(Dispatchers.IO) {
                    val errorMessage = try {
                        val bytes = backupManager.createBackup(pendingExportPassword)
                        context.contentResolver.openOutputStream(uri)?.use { os ->
                            os.write(bytes)
                        } ?: throw IllegalStateException(context.getString(R.string.error_open_output_file))
                        null
                    } catch (e: Exception) {
                        e.message ?: context.getString(R.string.error_unknown)
                    }
                    withContext(Dispatchers.Main) {
                        isBackupBusy = false
                        if (errorMessage == null) {
                            Toast.makeText(context, context.getString(R.string.toast_backup_exported), Toast.LENGTH_LONG).show()
                        } else {
                            Toast.makeText(context, context.getString(R.string.toast_export_failed, errorMessage), Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
        }
    }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri = result.data?.data
            if (uri != null) {
                selectedImportUri = uri
                showImportPasswordDialog = true
            }
        }
    }

    if (showExportPasswordDialog) {
        AlertDialog(
            onDismissRequest = { showExportPasswordDialog = false },
            containerColor = if (isDark) DarkCardSurface else LightSurface,
            title = { Text(stringResource(R.string.dialog_export_title), fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(stringResource(R.string.dialog_export_message), fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = exportPasswordInput,
                        onValueChange = { exportPasswordInput = it },
                        label = { Text(stringResource(R.string.field_password)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (exportPasswordInput.isNotEmpty()) {
                            pendingExportPassword = exportPasswordInput
                            showExportPasswordDialog = false
                            exportPasswordInput = ""
                            val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                                addCategory(Intent.CATEGORY_OPENABLE)
                                type = "application/octet-stream"
                                putExtra(Intent.EXTRA_TITLE, "wallet_backup_${System.currentTimeMillis()}.wbk")
                            }
                            createDocumentLauncher.launch(intent)
                        }
                    }
                ) {
                    Text(stringResource(R.string.action_export))
                }
            },
            dismissButton = {
                TextButton(onClick = { showExportPasswordDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showImportPasswordDialog) {
        AlertDialog(
            onDismissRequest = { showImportPasswordDialog = false },
            containerColor = if (isDark) DarkCardSurface else LightSurface,
            title = { Text(stringResource(R.string.dialog_restore_title), fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(stringResource(R.string.dialog_restore_message), fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = importPasswordInput,
                        onValueChange = { importPasswordInput = it },
                        label = { Text(stringResource(R.string.field_password)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val uri = selectedImportUri
                        val password = importPasswordInput
                        if (uri != null && password.isNotEmpty()) {
                            showImportPasswordDialog = false
                            importPasswordInput = ""
                            selectedImportUri = null
                            isBackupBusy = true
                            coroutineScope.launch(Dispatchers.IO) {
                                var errorMessage: String? = null
                                val success = try {
                                    val bytes = context.contentResolver.openInputStream(uri)?.use {
                                        it.readBytes()
                                    } ?: throw IllegalStateException(context.getString(R.string.error_read_backup_file))
                                    backupManager.restoreBackup(bytes, password)
                                } catch (e: Exception) {
                                    errorMessage = e.message ?: context.getString(R.string.error_unknown)
                                    false
                                }
                                withContext(Dispatchers.Main) {
                                    isBackupBusy = false
                                    if (errorMessage != null) {
                                        Toast.makeText(context, context.getString(R.string.toast_restore_failed, errorMessage), Toast.LENGTH_LONG).show()
                                    } else if (success) {
                                        Toast.makeText(context, context.getString(R.string.toast_backup_restored), Toast.LENGTH_SHORT).show()
                                        onDataRestored()
                                    } else {
                                        Toast.makeText(context, context.getString(R.string.toast_incorrect_password), Toast.LENGTH_LONG).show()
                                    }
                                }
                            }
                        }
                    }
                ) {
                    Text(stringResource(R.string.action_restore))
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportPasswordDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (isBackupBusy) {
        AlertDialog(
            onDismissRequest = {},
            containerColor = if (isDark) DarkCardSurface else LightSurface,
            text = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                    Text(stringResource(R.string.progress_processing_backup), fontSize = 14.sp)
                }
            },
            confirmButton = {}
        )
    }

    if (showDefaultTabDialog) {
        AlertDialog(
            onDismissRequest = { showDefaultTabDialog = false },
            containerColor = if (isDark) DarkCardSurface else LightSurface,
            title = { Text(stringResource(R.string.setting_default_screen), fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    listOf(
                        0 to stringResource(R.string.tab_cards),
                        1 to stringResource(R.string.tab_passes),
                        2 to stringResource(R.string.tab_identity)
                    ).forEach { (tab, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = defaultHomeTab == tab,
                                    onClick = {
                                        onDefaultTabChange(tab)
                                        showDefaultTabDialog = false
                                    }
                                )
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = defaultHomeTab == tab,
                                onClick = {
                                    onDefaultTabChange(tab)
                                    showDefaultTabDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(label, fontSize = 15.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDefaultTabDialog = false }) {
                    Text(stringResource(R.string.action_close))
                }
            }
        )
    }

    if (showThemeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            containerColor = if (isDark) DarkCardSurface else LightSurface,
            title = { Text(stringResource(R.string.dialog_choose_theme), fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    listOf(
                        "system" to stringResource(R.string.option_follow_system),
                        "dark" to stringResource(R.string.option_dark),
                        "light" to stringResource(R.string.option_light)
                    ).forEach { (mode, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = themeMode == mode,
                                    onClick = {
                                        onThemeChange(mode)
                                        showThemeDialog = false
                                    }
                                )
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = themeMode == mode,
                                onClick = {
                                    onThemeChange(mode)
                                    showThemeDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = label, fontSize = 15.sp)
                        }
                    }
                }
            },
            confirmButton = {}
        )
    }

    if (showLanguageDialog) {
        val languageOptions = listOf(LocaleHelper.SYSTEM_DEFAULT to stringResource(R.string.option_follow_system)) +
            LocaleHelper.supportedLanguages.map { it.code to it.nativeName }
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            containerColor = if (isDark) DarkCardSurface else LightSurface,
            title = { Text(stringResource(R.string.dialog_choose_language), fontWeight = FontWeight.Bold) },
            text = {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                ) {
                    items(languageOptions) { (code, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = languageCode == code,
                                    onClick = {
                                        showLanguageDialog = false
                                        onLanguageChange(code)
                                    }
                                )
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = languageCode == code,
                                onClick = null
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(text = label, fontSize = 15.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguageDialog = false }) {
                    Text(stringResource(R.string.action_close))
                }
            }
        )
    }

    if (showTrademarkDialog) {
        AlertDialog(
            onDismissRequest = { showTrademarkDialog = false },
            containerColor = if (isDark) DarkCardSurface else LightSurface,
            title = { Text(stringResource(R.string.dialog_trademark_title), fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    stringResource(R.string.dialog_trademark_body),
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )
            },
            confirmButton = {
                TextButton(onClick = { showTrademarkDialog = false }) {
                    Text(stringResource(R.string.action_close))
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.title_settings), fontWeight = FontWeight.SemiBold) },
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
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (isDark) DarkCardSurface else LightSurface)
                    .border(0.5.dp, if (isDark) DarkBorder else LightBorder, RoundedCornerShape(16.dp))
                    .clickable {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://ko-fi.com/sidhant947"))
                        context.startActivity(intent)
                    }
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.LocalCafe,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = if (isDark) Color.White.copy(alpha = 0.7f) else Color.Black.copy(alpha = 0.87f)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.setting_buy_coffee),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (isDark) Color.White else Color.Black,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = if (isDark) Color.White.copy(alpha = 0.3f) else Color.Black.copy(alpha = 0.38f)
                    )
                }
            }

            LiquidGlassSection(
                title = stringResource(R.string.section_startup_layout),
                icon = Icons.Default.RocketLaunch,
                isDark = isDark
            ) {
                LiquidGlassTile(
                    icon = Icons.Default.Shield,
                    title = stringResource(R.string.setting_auth_screen),
                    subtitle = stringResource(R.string.setting_auth_subtitle),
                    trailing = {
                        Switch(
                            checked = requireBiometric,
                            onCheckedChange = onBiometricToggle
                        )
                    },
                    isDark = isDark
                )
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = if (isDark) DarkBorder else LightBorder
                )
                LiquidGlassTile(
                    icon = Icons.Default.CreditCard,
                    title = stringResource(R.string.setting_payment_cards_only),
                    subtitle = stringResource(R.string.setting_payment_cards_only_subtitle),
                    trailing = {
                        Switch(
                            checked = paymentCardsOnly,
                            onCheckedChange = onPaymentCardsOnlyToggle
                        )
                    },
                    isDark = isDark
                )
                if (!paymentCardsOnly) {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = if (isDark) DarkBorder else LightBorder
                    )
                    val defaultTabLabel = when (defaultHomeTab) {
                        1 -> stringResource(R.string.tab_passes)
                        2 -> stringResource(R.string.tab_identity)
                        else -> stringResource(R.string.tab_cards)
                    }
                    LiquidGlassTile(
                        icon = Icons.Default.Home,
                        title = stringResource(R.string.setting_default_screen),
                        subtitle = defaultTabLabel,
                        onTap = { showDefaultTabDialog = true },
                        isDark = isDark
                    )
                }
            }

            LiquidGlassSection(
                title = stringResource(R.string.section_appearance),
                icon = Icons.Default.Palette,
                isDark = isDark
            ) {
                val themeLabel = when (themeMode) {
                    "light" -> stringResource(R.string.option_light)
                    "dark" -> stringResource(R.string.option_dark)
                    else -> stringResource(R.string.option_follow_system)
                }
                LiquidGlassTile(
                    icon = Icons.Default.Brightness6,
                    title = stringResource(R.string.setting_app_theme),
                    subtitle = themeLabel,
                    onTap = { showThemeDialog = true },
                    isDark = isDark
                )
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = if (isDark) DarkBorder else LightBorder
                )
                val languageLabel = if (languageCode == LocaleHelper.SYSTEM_DEFAULT) {
                    stringResource(R.string.option_follow_system)
                } else {
                    LocaleHelper.displayNameFor(languageCode) ?: stringResource(R.string.option_follow_system)
                }
                LiquidGlassTile(
                    icon = Icons.Default.Language,
                    title = stringResource(R.string.setting_language),
                    subtitle = languageLabel,
                    onTap = { showLanguageDialog = true },
                    isDark = isDark
                )
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = if (isDark) DarkBorder else LightBorder
                )
                LiquidGlassTile(
                    icon = Icons.Default.TextFields,
                    title = stringResource(R.string.setting_system_font),
                    subtitle = stringResource(R.string.setting_system_font_subtitle),
                    trailing = {
                        Switch(
                            checked = useSystemFont,
                            onCheckedChange = onSystemFontToggle
                        )
                    },
                    isDark = isDark
                )
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = if (isDark) DarkBorder else LightBorder
                )
                LiquidGlassTile(
                    icon = Icons.Default.QrCode2,
                    title = stringResource(R.string.setting_show_barcode),
                    subtitle = stringResource(R.string.setting_show_barcode_subtitle),
                    trailing = {
                        Switch(
                            checked = showPassBarcode,
                            onCheckedChange = onShowPassBarcodeToggle
                        )
                    },
                    isDark = isDark
                )
            }

            LiquidGlassSection(
                title = stringResource(R.string.section_data_management),
                icon = Icons.Default.Storage,
                isDark = isDark
            ) {
                LiquidGlassTile(
                    icon = Icons.Default.Backup,
                    title = stringResource(R.string.setting_create_backup),
                    subtitle = stringResource(R.string.setting_create_backup_subtitle),
                    onTap = { showExportPasswordDialog = true },
                    isDark = isDark
                )
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = if (isDark) DarkBorder else LightBorder
                )
                LiquidGlassTile(
                    icon = Icons.Default.Restore,
                    title = stringResource(R.string.setting_restore_backup),
                    subtitle = stringResource(R.string.setting_restore_backup_subtitle),
                    onTap = {
                        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                            addCategory(Intent.CATEGORY_OPENABLE)
                            type = "*/*"
                        }
                        openDocumentLauncher.launch(intent)
                    },
                    isDark = isDark
                )
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = if (isDark) DarkBorder else LightBorder
                )
                LiquidGlassTile(
                    icon = Icons.Default.Info,
                    title = stringResource(R.string.setting_trademark_notice),
                    subtitle = stringResource(R.string.setting_trademark_subtitle),
                    onTap = { showTrademarkDialog = true },
                    isDark = isDark
                )
            }

            LiquidGlassSection(
                title = stringResource(R.string.section_about),
                icon = Icons.Default.Info,
                isDark = isDark
            ) {
                LiquidGlassTile(
                    icon = Icons.Default.BugReport,
                    title = stringResource(R.string.setting_report_error),
                    subtitle = stringResource(R.string.setting_report_error_subtitle),
                    onTap = {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/sidhant947/Wallet/issues"))
                        context.startActivity(intent)
                    },
                    isDark = isDark
                )
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = if (isDark) DarkBorder else LightBorder
                )
                LiquidGlassTile(
                    icon = Icons.Default.Sync,
                    title = stringResource(R.string.setting_retry_migration),
                    subtitle = stringResource(R.string.setting_retry_migration_subtitle),
                    onTap = {
                        coroutineScope.launch(Dispatchers.IO) {
                            val migratedCount = onRetryMigration()
                            withContext(Dispatchers.Main) {
                                if (migratedCount > 0) {
                                    onDataRestored()
                                }
                                val message = when {
                                    migratedCount > 0 -> context.getString(R.string.toast_migration_success, migratedCount)
                                    migratedCount == 0 -> context.getString(R.string.toast_migration_up_to_date)
                                    else -> context.getString(R.string.toast_migration_no_data)
                                }
                                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    isDark = isDark
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
fun LiquidGlassSection(
    title: String,
    icon: ImageVector? = null,
    isDark: Boolean,
    content: @Composable () -> Unit
) {
    val headerColor = if (isDark) Color.White.copy(alpha = 0.38f) else Color.Black.copy(alpha = 0.38f)

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = headerColor
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = title.uppercase(),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = headerColor,
                letterSpacing = 1.2.sp
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(if (isDark) DarkCardSurface else LightSurface)
                .border(0.5.dp, if (isDark) DarkBorder else LightBorder, RoundedCornerShape(20.dp))
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                content()
            }
        }
    }
}

@Composable
fun LiquidGlassTile(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    onTap: (() -> Unit)? = null,
    isDark: Boolean
) {
    val textColor = if (isDark) Color.White else Color.Black
    val iconContainerBg = if (isDark) DarkElevatedSurface else LightElevatedSurface

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onTap != null) Modifier.clickable(onClick = onTap) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(iconContainerBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = textColor,
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = textColor
            )
            if (subtitle != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = if (isDark) Color.White.copy(alpha = 0.54f) else Color.Black.copy(alpha = 0.54f)
                )
            }
        }

        if (trailing != null) {
            trailing()
        } else if (onTap != null) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = if (isDark) Color.White.copy(alpha = 0.30f) else Color.Black.copy(alpha = 0.26f)
            )
        }
    }
}
