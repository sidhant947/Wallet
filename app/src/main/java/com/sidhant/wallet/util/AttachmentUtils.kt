package com.sidhant.wallet.util

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.sidhant.wallet.crypto.CryptoManager
import java.io.File
import java.util.UUID

object AttachmentUtils {
    fun saveAttachment(context: Context, uri: Uri, crypto: CryptoManager): String? {
        return try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
            saveBytes(context, bytes, crypto)
        } catch (_: Exception) {
            null
        }
    }

    fun saveBytes(context: Context, bytes: ByteArray, crypto: CryptoManager): String? {
        return try {
            val dir = File(context.filesDir, "attachments").apply { mkdirs() }
            val file = File(dir, "att_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}")
            val encrypted = crypto.encryptBytes(bytes)
            file.writeBytes(encrypted)
            file.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    fun getFileName(context: Context, uri: Uri): String? {
        var name: String? = null
        if (uri.scheme == "content") {
            try {
                val cursor = context.contentResolver.query(uri, null, null, null, null)
                cursor?.use {
                    if (it.moveToFirst()) {
                        val index = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (index != -1) {
                            name = it.getString(index)
                        }
                    }
                }
            } catch (_: Exception) {}
        }
        if (name == null) {
            name = uri.path?.let { File(it).name }
        }
        return name
    }
}
