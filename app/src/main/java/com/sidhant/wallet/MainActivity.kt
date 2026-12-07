package com.sidhant.wallet

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sidhant.wallet.crypto.CryptoManager
import com.sidhant.wallet.data.DatabaseHelper
import com.sidhant.wallet.data.IdentityCard
import com.sidhant.wallet.data.PassCard
import com.sidhant.wallet.data.WalletCard
import com.sidhant.wallet.ui.components.LocalAnimatedVisibilityScope
import com.sidhant.wallet.ui.components.LocalSharedTransitionScope
import com.sidhant.wallet.ui.components.clearPdfPreviewCache
import com.sidhant.wallet.ui.screens.AddIdentityScreen
import com.sidhant.wallet.ui.screens.AddPassScreen
import com.sidhant.wallet.ui.screens.AddPaymentScreen
import com.sidhant.wallet.ui.screens.CardDetailsScreen
import com.sidhant.wallet.ui.screens.HomeScreen
import com.sidhant.wallet.ui.screens.IdentityDetailsScreen
import com.sidhant.wallet.ui.screens.PassDetailsScreen
import com.sidhant.wallet.ui.screens.SettingsScreen
import com.sidhant.wallet.ui.theme.WalletTheme
import com.sidhant.wallet.util.BackupManager
import com.sidhant.wallet.util.GoogleWalletJwtImporter
import com.sidhant.wallet.util.LocaleHelper
import com.sidhant.wallet.util.PkpassImportDraft
import com.sidhant.wallet.util.PkpassImporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed class Screen {
    data object Home : Screen()
    data class AddPayment(val editWallet: WalletCard? = null) : Screen()
    data class AddPass(val editPass: PassCard? = null) : Screen()
    data class AddIdentity(val editIdentity: IdentityCard? = null) : Screen()
    data class WalletDetails(val card: WalletCard) : Screen()
    data class PassDetails(val pass: PassCard) : Screen()
    data class IdentityDetails(val identity: IdentityCard) : Screen()
    data object Settings : Screen()
}

sealed class PendingPassImport {
    data class Pkpass(val uri: Uri) : PendingPassImport()
    data class Jwt(val raw: String) : PendingPassImport()
}

sealed class PendingImportApproval {
    abstract val previewPass: PassCard

    data class Pkpass(val draft: PkpassImportDraft) : PendingImportApproval() {
        override val previewPass: PassCard get() = draft.passCard
    }

    data class Jwt(override val previewPass: PassCard) : PendingImportApproval()
}

class MainActivity : FragmentActivity() {

    companion object {
        private var skipBiometricOnce = false
        private var reopenSettingsOnce = false

        fun consumeSkipBiometric(): Boolean {
            val v = skipBiometricOnce
            skipBiometricOnce = false
            return v
        }

        fun consumeReopenSettings(): Boolean {
            val v = reopenSettingsOnce
            reopenSettingsOnce = false
            return v
        }
    }

    private var pendingImport by mutableStateOf<PendingPassImport?>(null)
    private var suppressAutoLockUntilResume = false

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.applyLocale(newBase))
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_VIEW -> {
                val data = intent.data ?: return
                val scheme = data.scheme?.lowercase() ?: return
                when (scheme) {
                    "https" -> {
                        if (data.host.equals("pay.google.com", ignoreCase = true) &&
                            data.path?.startsWith("/gp/v/save/") == true
                        ) {
                            pendingImport = PendingPassImport.Jwt(data.toString())
                        }
                    }
                    "content" -> {
                        pendingImport = PendingPassImport.Pkpass(data)
                    }
                }
            }
            Intent.ACTION_SEND -> {
                val shared = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
                pendingImport = PendingPassImport.Jwt(shared)
            }
        }
    }

    private fun allowedAuthenticators(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        } else {
            BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        }
    }

    private fun canAuthenticateWithDevice(): Int {
        return BiometricManager.from(this).canAuthenticate(allowedAuthenticators())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        clearPdfPreviewCache(applicationContext)
        handleIncomingIntent(intent)
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )
        enableEdgeToEdge()

        val appContext = applicationContext
        val prefs = getSharedPreferences("wallet_settings", Context.MODE_PRIVATE)
        val hasAuthKey = CryptoManager.hasAuthBoundMasterKey(appContext)
        val requireBiometric = prefs.getBoolean("require_biometric", false) || hasAuthKey
        val initialDefaultTab = prefs.getInt("default_home_tab", 0).coerceIn(0, 2)
        val skipBiometric = consumeSkipBiometric()
        val reopenSettings = consumeReopenSettings()

        setContent {
            var deps by remember { mutableStateOf<Triple<CryptoManager, DatabaseHelper, BackupManager>?>(null) }
            var isUnlocked by remember { mutableStateOf(!requireBiometric || skipBiometric) }
            var promptPending by remember { mutableStateOf(requireBiometric && !skipBiometric) }
            var themeMode by remember { mutableStateOf(prefs.getString("theme_mode", "system") ?: "system") }
            var languageCode by remember { mutableStateOf(prefs.getString("app_language", LocaleHelper.SYSTEM_DEFAULT) ?: LocaleHelper.SYSTEM_DEFAULT) }
            var biometricEnabled by remember { mutableStateOf(requireBiometric) }
            var defaultHomeTab by remember { mutableIntStateOf(initialDefaultTab) }
            var useSystemFont by remember { mutableStateOf(prefs.getBoolean("use_system_font", false)) }
            val coroutineScope = rememberCoroutineScope()

            LaunchedEffect(isUnlocked, biometricEnabled) {
                if (!isUnlocked) return@LaunchedEffect
                if (deps != null) return@LaunchedEffect
                val loaded = withContext(Dispatchers.IO) {
                    try {
                        val crypto = CryptoManager(appContext)
                        crypto.unlock(authRequired = biometricEnabled)
                        val db = DatabaseHelper(appContext, crypto)
                        val backup = BackupManager(appContext, db, crypto)
                        Triple(crypto, db, backup)
                    } catch (_: Exception) {
                        null
                    }
                }
                if (loaded == null) {
                    isUnlocked = false
                    promptPending = true
                } else {
                    deps = loaded
                }
            }

            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_STOP -> {
                            val shouldLock = (biometricEnabled || CryptoManager.hasAuthBoundMasterKey(appContext)) &&
                                isUnlocked &&
                                !isChangingConfigurations &&
                                !suppressAutoLockUntilResume
                            if (shouldLock) {
                                isUnlocked = false
                                promptPending = true
                                deps?.first?.lock()
                                runCatching { deps?.second?.close() }
                                deps = null
                            }
                        }
                        Lifecycle.Event.ON_RESUME -> {
                            suppressAutoLockUntilResume = false
                            if (!isUnlocked && promptPending) {
                                promptPending = false
                                showBiometricPrompt { success ->
                                    if (success) isUnlocked = true
                                }
                            }
                        }
                        else -> {}
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                }
            }

            val darkTheme = when (themeMode) {
                "dark" -> true
                "light" -> false
                else -> isSystemInDarkTheme()
            }

            DisposableEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    },
                    navigationBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    }
                )
                onDispose {}
            }

            WalletTheme(darkTheme = darkTheme, useSystemFont = useSystemFont) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AnimatedContent(
                        targetState = isUnlocked,
                        transitionSpec = {
                            (fadeIn(tween(240)) + scaleIn(initialScale = 0.96f, animationSpec = tween(240))) togetherWith fadeOut(tween(180))
                        },
                        label = "unlockTransition"
                    ) { unlocked ->
                        if (!unlocked) {
                            BiometricLockScreen(
                                onAuthenticate = {
                                    showBiometricPrompt { success ->
                                        if (success) isUnlocked = true
                                    }
                                }
                            )
                        } else {
                            val readyDeps = deps
                            if (readyDeps == null) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator()
                                }
                            } else {
                                MainAppContent(
                                    dbHelper = readyDeps.second,
                                    crypto = readyDeps.first,
                                    backupManager = readyDeps.third,
                                    requireBiometric = biometricEnabled,
                                    themeMode = themeMode,
                                    useSystemFont = useSystemFont,
                                    languageCode = languageCode,
                                    defaultHomeTab = defaultHomeTab,
                                    initialOpenSettings = reopenSettings,
                                    pendingImport = pendingImport,
                                    onClearPendingImport = { pendingImport = null },
                                    onBeforeExternalPicker = { suppressAutoLockUntilResume = true },
                                    onAuthenticateAction = { onSuccess ->
                                        showBiometricPrompt { success ->
                                            if (success) onSuccess(true)
                                        }
                                    },
                                    onBiometricToggle = { enabled ->
                                        if (enabled) {
                                            if (canAuthenticateWithDevice() != BiometricManager.BIOMETRIC_SUCCESS) {
                                                Toast.makeText(
                                                    this@MainActivity,
                                                    getString(R.string.biometric_unavailable),
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            } else {
                                                showBiometricPrompt { success ->
                                                    if (success) {
                                                        coroutineScope.launch {
                                                            val ok = withContext(Dispatchers.IO) {
                                                                runCatching { readyDeps.first.enableAuthBoundKey() }.isSuccess
                                                            }
                                                            if (ok) {
                                                                biometricEnabled = true
                                                                prefs.edit().putBoolean("require_biometric", true).apply()
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        } else {
                                            showBiometricPrompt { success ->
                                                if (success) {
                                                    coroutineScope.launch {
                                                        val ok = withContext(Dispatchers.IO) {
                                                            runCatching { readyDeps.first.disableAuthBoundKey() }.isSuccess
                                                        }
                                                        if (ok) {
                                                            biometricEnabled = false
                                                            prefs.edit().putBoolean("require_biometric", false).apply()
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    },
                                    onThemeChange = { mode ->
                                        themeMode = mode
                                        prefs.edit().putString("theme_mode", mode).apply()
                                    },
                                    onLanguageChange = { lang ->
                                        if (lang != languageCode) {
                                            languageCode = lang
                                            prefs.edit().putString("app_language", lang).apply()
                                            if (isUnlocked) {
                                                skipBiometricOnce = true
                                            }
                                            reopenSettingsOnce = true
                                            recreate()
                                        }
                                    },
                                    onDefaultTabChange = { tab ->
                                        defaultHomeTab = tab
                                        prefs.edit().putInt("default_home_tab", tab).apply()
                                    },
                                    onSystemFontToggle = { enabled ->
                                        useSystemFont = enabled
                                        prefs.edit().putBoolean("use_system_font", enabled).apply()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun showBiometricPrompt(callback: (Boolean) -> Unit) {
        if (canAuthenticateWithDevice() != BiometricManager.BIOMETRIC_SUCCESS) {
            Toast.makeText(this, getString(R.string.biometric_unavailable), Toast.LENGTH_LONG).show()
            callback(false)
            return
        }
        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    callback(true)
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    callback(false)
                }

                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()
                    callback(false)
                }
            }
        )

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(getString(R.string.biometric_unlock_title))
            .setSubtitle(getString(R.string.biometric_unlock_subtitle))
            .setAllowedAuthenticators(allowedAuthenticators())
            .build()

        prompt.authenticate(promptInfo)
    }
}

@Composable
fun BiometricLockScreen(onAuthenticate: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        Button(
            onClick = onAuthenticate,
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        ) {
            Icon(Icons.Default.Fingerprint, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.biometric_unlock_title), fontWeight = FontWeight.SemiBold)
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun MainAppContent(
    dbHelper: DatabaseHelper,
    crypto: CryptoManager,
    backupManager: BackupManager,
    requireBiometric: Boolean,
    themeMode: String,
    useSystemFont: Boolean,
    languageCode: String,
    defaultHomeTab: Int,
    initialOpenSettings: Boolean,
    pendingImport: PendingPassImport?,
    onClearPendingImport: () -> Unit,
    onBeforeExternalPicker: () -> Unit,
    onAuthenticateAction: ((Boolean) -> Unit) -> Unit,
    onBiometricToggle: (Boolean) -> Unit,
    onThemeChange: (String) -> Unit,
    onSystemFontToggle: (Boolean) -> Unit,
    onLanguageChange: (String) -> Unit,
    onDefaultTabChange: (Int) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var screenStack by remember {
        mutableStateOf<List<Screen>>(
            if (initialOpenSettings) listOf(Screen.Home, Screen.Settings) else listOf(Screen.Home)
        )
    }
    var selectedHomeTab by remember { mutableIntStateOf(defaultHomeTab) }
    val currentScreen = screenStack.last()
    val coroutineScope = rememberCoroutineScope()

    var wallets by remember { mutableStateOf<List<WalletCard>>(emptyList()) }
    var passes by remember { mutableStateOf<List<PassCard>>(emptyList()) }
    var identities by remember { mutableStateOf<List<IdentityCard>>(emptyList()) }
    var pendingApproval by remember { mutableStateOf<PendingImportApproval?>(null) }

    fun refreshWallets() {
        coroutineScope.launch(Dispatchers.IO) {
            val w = dbHelper.getAllWallets()
            withContext(Dispatchers.Main) { wallets = w }
        }
    }

    fun refreshPasses() {
        coroutineScope.launch(Dispatchers.IO) {
            val p = dbHelper.getAllPasses()
            withContext(Dispatchers.Main) { passes = p }
        }
    }

    fun refreshIdentities() {
        coroutineScope.launch(Dispatchers.IO) {
            val i = dbHelper.getAllIdentities()
            withContext(Dispatchers.Main) { identities = i }
        }
    }

    fun refreshData() {
        coroutineScope.launch(Dispatchers.IO) {
            val w = dbHelper.getAllWallets()
            val p = dbHelper.getAllPasses()
            val i = dbHelper.getAllIdentities()
            withContext(Dispatchers.Main) {
                wallets = w
                passes = p
                identities = i
            }
        }
    }

    LaunchedEffect(Unit) {
        refreshData()
    }

    LaunchedEffect(pendingImport) {
        val item = pendingImport ?: return@LaunchedEffect
        val parsed: PendingImportApproval? = withContext(Dispatchers.IO) {
            when (item) {
                is PendingPassImport.Pkpass -> PkpassImporter.parseDraft(context, item.uri)?.let {
                    PendingImportApproval.Pkpass(it)
                }
                is PendingPassImport.Jwt -> GoogleWalletJwtImporter.import(item.raw)?.let {
                    PendingImportApproval.Jwt(it)
                }
            }
        }
        onClearPendingImport()
        if (parsed != null) {
            pendingApproval = parsed
        } else {
            Toast.makeText(context, context.getString(R.string.unsupported_pass_format), Toast.LENGTH_SHORT).show()
        }
    }

    pendingApproval?.let { approval ->
        val p = approval.previewPass
        AlertDialog(
            onDismissRequest = { pendingApproval = null },
            title = { Text(stringResource(R.string.dialog_import_pass_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(
                            R.string.dialog_import_pass_message,
                            p.organizationName,
                            p.type,
                            p.barcodeValue.take(64)
                        ),
                        fontSize = 13.sp
                    )
                    Text(
                        text = stringResource(R.string.dialog_import_pass_warning),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingApproval = null
                        coroutineScope.launch {
                            val committed = withContext(Dispatchers.IO) {
                                when (approval) {
                                    is PendingImportApproval.Pkpass -> PkpassImporter.commitDraft(context, approval.draft, crypto)
                                    is PendingImportApproval.Jwt -> approval.previewPass
                                }
                            }
                            withContext(Dispatchers.IO) {
                                dbHelper.insertPass(committed)
                            }
                            refreshData()
                            selectedHomeTab = 1
                            screenStack = listOf(Screen.Home)
                            Toast.makeText(context, context.getString(R.string.pass_imported), Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Text(stringResource(R.string.action_import))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingApproval = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    fun navigateTo(screen: Screen) {
        if (screenStack.lastOrNull() != screen) {
            screenStack = screenStack + screen
        }
    }

    fun navigateBack() {
        if (screenStack.size > 1) {
            screenStack = screenStack.dropLast(1)
        }
    }

    BackHandler(enabled = screenStack.size > 1) {
        navigateBack()
    }

    SharedTransitionLayout {
        CompositionLocalProvider(LocalSharedTransitionScope provides this) {
            AnimatedContent(
                targetState = currentScreen,
                transitionSpec = {
                    val isForward = targetState !is Screen.Home &&
                        (initialState is Screen.Home || targetState is Screen.AddPayment || targetState is Screen.AddPass || targetState is Screen.AddIdentity)
                    if (isForward) {
                        (slideInHorizontally(tween(240)) { it / 5 } + fadeIn(tween(240))) togetherWith
                            (slideOutHorizontally(tween(200)) { -it / 6 } + fadeOut(tween(180)))
                    } else {
                        (slideInHorizontally(tween(240)) { -it / 6 } + fadeIn(tween(240))) togetherWith
                            (slideOutHorizontally(tween(200)) { it / 5 } + fadeOut(tween(180)))
                    }
                },
                label = "screenTransition"
            ) { s ->
                CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                    when (s) {
                        is Screen.Home -> {
                            HomeScreen(
                                wallets = wallets,
                                passes = passes,
                                identities = identities,
                                selectedTab = selectedHomeTab,
                                onTabSelected = { selectedHomeTab = it },
                                onAddCard = { tabIndex ->
                                    when (tabIndex) {
                                        0 -> navigateTo(Screen.AddPayment())
                                        1 -> navigateTo(Screen.AddPass())
                                        else -> navigateTo(Screen.AddIdentity())
                                    }
                                },
                                onWalletClick = { card -> navigateTo(Screen.WalletDetails(card)) },
                                onPassClick = { pass -> navigateTo(Screen.PassDetails(pass)) },
                                onIdentityClick = { idCard -> navigateTo(Screen.IdentityDetails(idCard)) },
                                onEditWallet = { card -> navigateTo(Screen.AddPayment(editWallet = card)) },
                                onDeleteWallet = { id ->
                                    wallets = wallets.filterNot { it.id == id }
                                    coroutineScope.launch(Dispatchers.IO) {
                                        dbHelper.deleteWallet(id)
                                        refreshWallets()
                                    }
                                },
                                onEditPass = { pass -> navigateTo(Screen.AddPass(editPass = pass)) },
                                onDeletePass = { id ->
                                    passes = passes.filterNot { it.id == id }
                                    coroutineScope.launch(Dispatchers.IO) {
                                        dbHelper.deletePass(id)
                                        refreshPasses()
                                    }
                                },
                                onEditIdentity = { idCard -> navigateTo(Screen.AddIdentity(editIdentity = idCard)) },
                                onDeleteIdentity = { id ->
                                    identities = identities.filterNot { it.id == id }
                                    coroutineScope.launch(Dispatchers.IO) {
                                        dbHelper.deleteIdentity(id)
                                        refreshIdentities()
                                    }
                                },
                                onReorderWallets = { ids ->
                                    coroutineScope.launch(Dispatchers.IO) {
                                        dbHelper.updateWalletOrder(ids)
                                        refreshWallets()
                                    }
                                },
                                onReorderPasses = { ids ->
                                    coroutineScope.launch(Dispatchers.IO) {
                                        dbHelper.updatePassOrder(ids)
                                        refreshPasses()
                                    }
                                },
                                onReorderIdentities = { ids ->
                                    coroutineScope.launch(Dispatchers.IO) {
                                        dbHelper.updateIdentityOrder(ids)
                                        refreshIdentities()
                                    }
                                },
                                onOpenSettings = { navigateTo(Screen.Settings) },
                                crypto = crypto
                            )
                        }
                        is Screen.AddPayment -> {
                            var isSaving by remember(s) { mutableStateOf(false) }
                            AddPaymentScreen(
                                editWallet = s.editWallet,
                                crypto = crypto,
                                onBack = { navigateBack() },
                                onBeforeExternalPicker = onBeforeExternalPicker,
                                onSave = { card ->
                                    if (!isSaving) {
                                        isSaving = true
                                        coroutineScope.launch {
                                            try {
                                                val savedCard = withContext(Dispatchers.IO) {
                                                    if (card.id != null) {
                                                        dbHelper.updateWallet(card)
                                                        card
                                                    } else {
                                                        val newId = dbHelper.insertWallet(card)
                                                        card.copy(id = newId)
                                                    }
                                                }
                                                wallets = if (card.id != null) {
                                                    wallets.map { if (it.id == savedCard.id) savedCard else it }
                                                } else {
                                                    wallets + savedCard
                                                }
                                                val prev = screenStack.getOrNull(screenStack.size - 2)
                                                if (s.editWallet != null && prev is Screen.WalletDetails) {
                                                    screenStack = screenStack.dropLast(2) + Screen.WalletDetails(savedCard)
                                                } else {
                                                    navigateBack()
                                                }
                                            } finally {
                                                isSaving = false
                                            }
                                        }
                                    }
                                }
                            )
                        }
                        is Screen.AddPass -> {
                            var isSaving by remember(s) { mutableStateOf(false) }
                            AddPassScreen(
                                editPass = s.editPass,
                                crypto = crypto,
                                onBack = { navigateBack() },
                                onBeforeExternalPicker = onBeforeExternalPicker,
                                onSave = { pass ->
                                    if (!isSaving) {
                                        isSaving = true
                                        coroutineScope.launch {
                                            try {
                                                val savedPass = withContext(Dispatchers.IO) {
                                                    if (pass.id != null) {
                                                        dbHelper.updatePass(pass)
                                                        pass
                                                    } else {
                                                        val newId = dbHelper.insertPass(pass)
                                                        pass.copy(id = newId)
                                                    }
                                                }
                                                passes = if (pass.id != null) {
                                                    passes.map { if (it.id == savedPass.id) savedPass else it }
                                                } else {
                                                    passes + savedPass
                                                }
                                                val prev = screenStack.getOrNull(screenStack.size - 2)
                                                if (s.editPass != null && prev is Screen.PassDetails) {
                                                    screenStack = screenStack.dropLast(2) + Screen.PassDetails(savedPass)
                                                } else {
                                                    navigateBack()
                                                }
                                            } finally {
                                                isSaving = false
                                            }
                                        }
                                    }
                                }
                            )
                        }
                        is Screen.AddIdentity -> {
                            var isSaving by remember(s) { mutableStateOf(false) }
                            AddIdentityScreen(
                                editIdentity = s.editIdentity,
                                crypto = crypto,
                                onBack = { navigateBack() },
                                onBeforeExternalPicker = onBeforeExternalPicker,
                                onSave = { idCard ->
                                    if (!isSaving) {
                                        isSaving = true
                                        coroutineScope.launch {
                                            try {
                                                val savedIdentity = withContext(Dispatchers.IO) {
                                                    if (idCard.id != null) {
                                                        dbHelper.updateIdentity(idCard)
                                                        idCard
                                                    } else {
                                                        val newId = dbHelper.insertIdentity(idCard)
                                                        idCard.copy(id = newId)
                                                    }
                                                }
                                                identities = if (idCard.id != null) {
                                                    identities.map { if (it.id == savedIdentity.id) savedIdentity else it }
                                                } else {
                                                    identities + savedIdentity
                                                }
                                                val prev = screenStack.getOrNull(screenStack.size - 2)
                                                if (s.editIdentity != null && prev is Screen.IdentityDetails) {
                                                    screenStack = screenStack.dropLast(2) + Screen.IdentityDetails(savedIdentity)
                                                } else {
                                                    navigateBack()
                                                }
                                            } finally {
                                                isSaving = false
                                            }
                                        }
                                    }
                                }
                            )
                        }
                        is Screen.WalletDetails -> {
                            CardDetailsScreen(
                                card = s.card,
                                crypto = crypto,
                                onBack = { navigateBack() },
                                onEdit = { navigateTo(Screen.AddPayment(editWallet = s.card)) },
                                onDelete = { id ->
                                    wallets = wallets.filterNot { it.id == id }
                                    navigateBack()
                                    coroutineScope.launch(Dispatchers.IO) {
                                        dbHelper.deleteWallet(id)
                                        refreshData()
                                    }
                                }
                            )
                        }
                        is Screen.PassDetails -> {
                            PassDetailsScreen(
                                pass = s.pass,
                                crypto = crypto,
                                onBack = { navigateBack() },
                                onEdit = { navigateTo(Screen.AddPass(editPass = s.pass)) },
                                onDelete = { id ->
                                    passes = passes.filterNot { it.id == id }
                                    navigateBack()
                                    coroutineScope.launch(Dispatchers.IO) {
                                        dbHelper.deletePass(id)
                                        refreshData()
                                    }
                                },
                                onToggleRedeemed = { updatedPass ->
                                    coroutineScope.launch(Dispatchers.IO) {
                                        dbHelper.updatePass(updatedPass)
                                        refreshData()
                                        withContext(Dispatchers.Main) {
                                            screenStack = screenStack.dropLast(1) + Screen.PassDetails(updatedPass)
                                        }
                                    }
                                }
                            )
                        }
                        is Screen.IdentityDetails -> {
                            IdentityDetailsScreen(
                                identity = s.identity,
                                crypto = crypto,
                                onBack = { navigateBack() },
                                onEdit = { navigateTo(Screen.AddIdentity(editIdentity = s.identity)) },
                                onDelete = { id ->
                                    identities = identities.filterNot { it.id == id }
                                    navigateBack()
                                    coroutineScope.launch(Dispatchers.IO) {
                                        dbHelper.deleteIdentity(id)
                                        refreshData()
                                    }
                                }
                            )
                        }
                        is Screen.Settings -> {
                            SettingsScreen(
                                requireBiometric = requireBiometric,
                                themeMode = themeMode,
                                useSystemFont = useSystemFont,
                                languageCode = languageCode,
                                defaultHomeTab = defaultHomeTab,
                                backupManager = backupManager,
                                onBack = { navigateBack() },
                                onBiometricToggle = onBiometricToggle,
                                onThemeChange = onThemeChange,
                                onSystemFontToggle = onSystemFontToggle,
                                onLanguageChange = onLanguageChange,
                                onDefaultTabChange = onDefaultTabChange,
                                onDataRestored = { refreshData() },
                                onRetryMigration = { dbHelper.retryFlutterMigration() },
                                onBeforeExternalPicker = onBeforeExternalPicker,
                                onAuthenticateAction = { onSuccess ->
                                    onAuthenticateAction { ok ->
                                        if (ok) onSuccess()
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
