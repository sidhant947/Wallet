package com.sidhant.wallet.util

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle

/**
 * Copies sensitive strings with Android's EXTRA_IS_SENSITIVE flag and automatically clears
 * the clipboard after [clearDelayMs] if the clipboard still holds the same value.
 */
object SecureClipboard {
    private const val LEGACY_EXTRA_IS_SENSITIVE = "android.content.extra.IS_SENSITIVE"
    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingClear: Runnable? = null

    fun copySensitive(
        context: Context,
        label: String,
        text: String,
        clearDelayMs: Long = 45_000L
    ) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText(label, text).apply {
            val extras = PersistableBundle().apply {
                val key = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    ClipDescription.EXTRA_IS_SENSITIVE
                } else {
                    LEGACY_EXTRA_IS_SENSITIVE
                }
                putBoolean(key, true)
            }
            description.extras = extras
        }
        clipboard.setPrimaryClip(clip)

        pendingClear?.let { mainHandler.removeCallbacks(it) }
        val appContext = context.applicationContext
        val clearTask = Runnable {
            try {
                val cm = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val current = cm.primaryClip
                val currentText = if (current != null && current.itemCount > 0) {
                    current.getItemAt(0).text?.toString()
                } else null
                if (currentText == text) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        cm.clearPrimaryClip()
                    } else {
                        cm.setPrimaryClip(ClipData.newPlainText("", ""))
                    }
                }
            } catch (_: Exception) {
            }
        }
        pendingClear = clearTask
        mainHandler.postDelayed(clearTask, clearDelayMs)
    }
}
