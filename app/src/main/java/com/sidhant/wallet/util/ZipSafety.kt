package com.sidhant.wallet.util

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

class SizeLimitExceededException(message: String) : IOException(message)

/**
 * Bounded stream and ZIP readers to prevent OOM / Zip-Bomb DoS from untrusted backups or .pkpass files.
 */
object ZipSafety {
    const val MAX_BACKUP_FILE_BYTES = 50L * 1024 * 1024
    const val MAX_BACKUP_ENTRIES = 500
    const val MAX_BACKUP_ENTRY_BYTES = 20L * 1024 * 1024
    const val MAX_BACKUP_TOTAL_BYTES = 100L * 1024 * 1024

    const val MAX_PKPASS_ENTRIES = 100
    const val MAX_PKPASS_ENTRY_BYTES = 10L * 1024 * 1024
    const val MAX_PKPASS_TOTAL_BYTES = 25L * 1024 * 1024

    fun readStreamBounded(input: InputStream, maxBytes: Long): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                throw SizeLimitExceededException("Stream exceeds maximum allowed size ($maxBytes bytes)")
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    fun readZipEntriesBounded(
        input: InputStream,
        maxEntries: Int,
        maxEntryBytes: Long,
        maxTotalBytes: Long,
        filter: (String) -> Boolean = { true }
    ): Map<String, ByteArray> {
        val result = linkedMapOf<String, ByteArray>()
        var entryCount = 0
        var totalBytes = 0L
        val buffer = ByteArray(8192)

        ZipInputStream(input).use { zis ->
            var entry: ZipEntry? = zis.nextEntry
            while (entry != null) {
                entryCount++
                if (entryCount > maxEntries) {
                    throw SizeLimitExceededException("ZIP exceeds maximum entry count ($maxEntries)")
                }
                if (!entry.isDirectory && filter(entry.name)) {
                    val out = ByteArrayOutputStream()
                    var entryBytes = 0L
                    while (true) {
                        val read = zis.read(buffer)
                        if (read == -1) break
                        entryBytes += read
                        totalBytes += read
                        if (entryBytes > maxEntryBytes) {
                            throw SizeLimitExceededException("ZIP entry '${entry.name}' exceeds limit ($maxEntryBytes bytes)")
                        }
                        if (totalBytes > maxTotalBytes) {
                            throw SizeLimitExceededException("ZIP total uncompressed size exceeds limit ($maxTotalBytes bytes)")
                        }
                        out.write(buffer, 0, read)
                    }
                    result[entry.name] = out.toByteArray()
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return result
    }
}
