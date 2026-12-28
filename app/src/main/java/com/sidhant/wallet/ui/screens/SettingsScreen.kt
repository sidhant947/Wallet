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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Check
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
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import com.sidhant.wallet.ui.components.groupedItemShape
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsScreen(
    requireBiometric: Boolean,
    screenProtection: Boolean,
    themeMode: String,
    useSystemFont: Boolean,
    showPassBarcode: Boolean,
    paymentCardsOnly: Boolean,
    languageCode: String,
    defaultHomeTab: Int,
    backupManager: BackupManager,
    onBack: () -> Unit,
    onBiometricToggle: (Boolean) -> Unit,
    onScreenProtectionToggle: (Boolean) -> Unit,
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
            shape = RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text(stringResource(R.string.dialog_export_title), style = MaterialTheme.typography.headlineSmall) },
            text = {
                Column {
                    Text(stringResource(R.string.dialog_export_message), style = MaterialTheme.typography.bodyMedium)
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = exportPasswordInput,
                        onValueChange = { exportPasswordInput = it },
                        label = { Text(stringResource(R.string.field_password)) },
                        shape = RoundedCornerShape(16.dp),
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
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
                    },
                    shapes = ButtonDefaults.shapes()
                ) {
                    Text(stringResource(R.string.action_export))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showExportPasswordDialog = false },
                    shapes = ButtonDefaults.shapes()
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showImportPasswordDialog) {
        AlertDialog(
            onDismissRequest = { showImportPasswordDialog = false },
            shape = RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text(stringResource(R.string.dialog_restore_title), style = MaterialTheme.typography.headlineSmall) },
            text = {
                Column {
                    Text(stringResource(R.string.dialog_restore_message), style = MaterialTheme.typography.bodyMedium)
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = importPasswordInput,
                        onValueChange = { importPasswordInput = it },
                        label = { Text(stringResource(R.string.field_password)) },
                        shape = RoundedCornerShape(16.dp),
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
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
                    },
                    shapes = ButtonDefaults.shapes()
                ) {
                    Text(stringResource(R.string.action_restore))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showImportPasswordDialog = false },
                    shapes = ButtonDefaults.shapes()
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (isBackupBusy) {
        AlertDialog(
            onDismissRequest = {},
            shape = RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            text = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    LoadingIndicator(modifier = Modifier.size(36.dp))
                    Text(stringResource(R.string.progress_processing_backup), style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {}
        )
    }

    if (showDefaultTabDialog) {
        AlertDialog(
            onDismissRequest = { showDefaultTabDialog = false },
            shape = RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text(stringResource(R.string.setting_default_screen), style = MaterialTheme.typography.headlineSmall) },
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
                                .clip(RoundedCornerShape(14.dp))
                                .selectable(
                                    selected = defaultHomeTab == tab,
                                    onClick = {
                                        onDefaultTabChange(tab)
                                        showDefaultTabDialog = false
                                    }
                                )
                                .padding(horizontal = 8.dp, vertical = 10.dp),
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
                            Text(label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showDefaultTabDialog = false },
                    shapes = ButtonDefaults.shapes()
                ) {
                    Text(stringResource(R.string.action_close))
                }
            }
        )
    }

    if (showThemeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            shape = RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text(stringResource(R.string.dialog_choose_theme), style = MaterialTheme.typography.headlineSmall) },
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
                                .clip(RoundedCornerShape(14.dp))
                                .selectable(
                                    selected = themeMode == mode,
                                    onClick = {
                                        onThemeChange(mode)
                                        showThemeDialog = false
                                    }
                                )
                                .padding(horizontal = 8.dp, vertical = 10.dp),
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
                            Text(text = label, style = MaterialTheme.typography.bodyLarge)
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
            shape = RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text(stringResource(R.string.dialog_choose_language), style = MaterialTheme.typography.headlineSmall) },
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
                                .clip(RoundedCornerShape(14.dp))
                                .selectable(
                                    selected = languageCode == code,
                                    onClick = {
                                        showLanguageDialog = false
                                        onLanguageChange(code)
                                    }
                                )
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = languageCode == code,
                                onClick = null
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(text = label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showLanguageDialog = false },
                    shapes = ButtonDefaults.shapes()
                ) {
                    Text(stringResource(R.string.action_close))
                }
            }
        )
    }

    if (showTrademarkDialog) {
        AlertDialog(
            onDismissRequest = { showTrademarkDialog = false },
            shape = RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text(stringResource(R.string.dialog_trademark_title), style = MaterialTheme.typography.headlineSmall) },
            text = {
                Text(
                    stringResource(R.string.dialog_trademark_body),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { showTrademarkDialog = false },
                    shapes = ButtonDefaults.shapes()
                ) {
                    Text(stringResource(R.string.action_close))
                }
            }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.title_settings), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    FilledTonalIconButton(
                        onClick = onBack,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier.padding(start = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBackIos,
                            contentDescription = stringResource(R.string.cd_back),
                            modifier = Modifier.size(18.dp).offset(x = 3.dp)
                        )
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
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .clickable {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://ko-fi.com/sidhant947"))
                        context.startActivity(intent)
                    },
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocalCafe,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Text(
                        text = stringResource(R.string.setting_buy_coffee),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                    )
                }
            }

            LiquidGlassSection(
                title = stringResource(R.string.section_startup_layout),
                icon = Icons.Default.RocketLaunch,
                isDark = isDark
            ) {
                val itemCount = if (!paymentCardsOnly) 4 else 3
                LiquidGlassTile(
                    icon = Icons.Default.Shield,
                    title = stringResource(R.string.setting_auth_screen),
                    subtitle = stringResource(R.string.setting_auth_subtitle),
                    trailing = {
                        ExpressiveSwitch(
                            checked = requireBiometric,
                            onCheckedChange = onBiometricToggle
                        )
                    },
                    isDark = isDark,
                    index = 0,
                    count = itemCount
                )
                LiquidGlassTile(
                    icon = Icons.Default.VisibilityOff,
                    title = stringResource(R.string.setting_screen_protection),
                    subtitle = stringResource(R.string.setting_screen_protection_subtitle),
                    trailing = {
                        ExpressiveSwitch(
                            checked = screenProtection,
                            onCheckedChange = onScreenProtectionToggle
                        )
                    },
                    isDark = isDark,
                    index = 1,
                    count = itemCount
                )
                LiquidGlassTile(
                    icon = Icons.Default.CreditCard,
                    title = stringResource(R.string.setting_payment_cards_only),
                    subtitle = stringResource(R.string.setting_payment_cards_only_subtitle),
                    trailing = {
                        ExpressiveSwitch(
                            checked = paymentCardsOnly,
                            onCheckedChange = onPaymentCardsOnlyToggle
                        )
                    },
                    isDark = isDark,
                    index = 2,
                    count = itemCount
                )
                if (!paymentCardsOnly) {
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
                        isDark = isDark,
                        index = 3,
                        count = itemCount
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
                    isDark = isDark,
                    index = 0,
                    count = 4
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
                    isDark = isDark,
                    index = 1,
                    count = 4
                )
                LiquidGlassTile(
                    icon = Icons.Default.TextFields,
                    title = stringResource(R.string.setting_system_font),
                    subtitle = stringResource(R.string.setting_system_font_subtitle),
                    trailing = {
                        ExpressiveSwitch(
                            checked = useSystemFont,
                            onCheckedChange = onSystemFontToggle
                        )
                    },
                    isDark = isDark,
                    index = 2,
                    count = 4
                )
                LiquidGlassTile(
                    icon = Icons.Default.QrCode2,
                    title = stringResource(R.string.setting_show_barcode),
                    subtitle = stringResource(R.string.setting_show_barcode_subtitle),
                    trailing = {
                        ExpressiveSwitch(
                            checked = showPassBarcode,
                            onCheckedChange = onShowPassBarcodeToggle
                        )
                    },
                    isDark = isDark,
                    index = 3,
                    count = 4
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
                    isDark = isDark,
                    index = 0,
                    count = 3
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
                    isDark = isDark,
                    index = 1,
                    count = 3
                )
                LiquidGlassTile(
                    icon = Icons.Default.Info,
                    title = stringResource(R.string.setting_trademark_notice),
                    subtitle = stringResource(R.string.setting_trademark_subtitle),
                    onTap = { showTrademarkDialog = true },
                    isDark = isDark,
                    index = 2,
                    count = 3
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
                    isDark = isDark,
                    index = 0,
                    count = 2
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
                    isDark = isDark,
                    index = 1,
                    count = 2
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ExpressiveSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        thumbContent = if (checked) {
            {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(SwitchDefaults.IconSize)
                )
            }
        } else {
            null
        }
    )
}

@Composable
fun LiquidGlassSection(
    title: String,
    icon: ImageVector? = null,
    isDark: Boolean,
    content: @Composable () -> Unit
) {
    val headerColor = MaterialTheme.colorScheme.primary

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(start = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = headerColor
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = headerColor
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            content()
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
    isDark: Boolean,
    index: Int = 0,
    count: Int = 1
) {
    val shape = groupedItemShape(index, count)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .then(if (onTap != null) Modifier.clickable(onClick = onTap) else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (subtitle != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
            )
        }
    }
}
