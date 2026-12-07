package com.sidhant.wallet.util

import android.content.Context
import java.io.File

/**
 * Path confinement helpers. Attachment paths are stored in the database (and in backup files),
 * so they must never be trusted blindly: anything outside the app's attachment directory must
 * neither be read, decrypted nor deleted.
 */
object PathSafety {

    /** Returns true if [candidatePath] resolves (after symlink/`..` normalisation) to a regular file inside [allowedDir]. */
    fun isPathWithinDirectory(candidatePath: String?, allowedDir: File): Boolean {
        if (candidatePath.isNullOrBlank()) return false
        return try {
            val base = allowedDir.canonicalFile
            val target = File(candidatePath).canonicalFile
            target.path.startsWith(base.path + File.separator) && !target.isDirectory
        } catch (_: Exception) {
            false
        }
    }

    fun attachmentsDir(context: Context): File = File(context.filesDir, "attachments")

    fun legacyFlutterDir(context: Context): File = File(context.filesDir.parentFile, "app_flutter")

    /**
     * True if [path] is inside the native attachment directory, or (only when [allowLegacyFlutter]
     * is set) inside the legacy Flutter documents directory.
     */
    fun isAllowedAttachmentFile(context: Context, path: String?, allowLegacyFlutter: Boolean = false): Boolean {
        if (isPathWithinDirectory(path, attachmentsDir(context))) return true
        return allowLegacyFlutter && isPathWithinDirectory(path, legacyFlutterDir(context))
    }
}
