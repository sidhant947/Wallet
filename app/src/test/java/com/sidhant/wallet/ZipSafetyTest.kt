package com.sidhant.wallet

import com.sidhant.wallet.util.SizeLimitExceededException
import com.sidhant.wallet.util.ZipSafety
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ZipSafetyTest {
    @Test(expected = SizeLimitExceededException::class)
    fun readStreamBoundedRejectsOversizedStream() {
        val data = ByteArray(1024) { 1 }
        ZipSafety.readStreamBounded(ByteArrayInputStream(data), 512)
    }

    @Test
    fun readStreamBoundedAcceptsValidStream() {
        val data = "hello-wallet".toByteArray()
        val read = ZipSafety.readStreamBounded(ByteArrayInputStream(data), 1024)
        assertArrayEquals(data, read)
    }

    @Test(expected = SizeLimitExceededException::class)
    fun readZipRejectsOversizedEntry() {
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { zos ->
            zos.putNextEntry(ZipEntry("big.bin"))
            zos.write(ByteArray(2048) { 42 })
            zos.closeEntry()
        }
        ZipSafety.readZipEntriesBounded(
            input = ByteArrayInputStream(bos.toByteArray()),
            maxEntries = 10,
            maxEntryBytes = 1024,
            maxTotalBytes = 4096
        )
    }

    @Test(expected = SizeLimitExceededException::class)
    fun readZipRejectsTooManyEntries() {
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { zos ->
            repeat(5) { idx ->
                zos.putNextEntry(ZipEntry("f$idx.txt"))
                zos.write("x".toByteArray())
                zos.closeEntry()
            }
        }
        ZipSafety.readZipEntriesBounded(
            input = ByteArrayInputStream(bos.toByteArray()),
            maxEntries = 3,
            maxEntryBytes = 1024,
            maxTotalBytes = 4096
        )
    }

    @Test
    fun readZipReadsValidArchive() {
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { zos ->
            zos.putNextEntry(ZipEntry("pass.json"))
            zos.write("{\"ok\":true}".toByteArray())
            zos.closeEntry()
        }
        val entries = ZipSafety.readZipEntriesBounded(
            input = ByteArrayInputStream(bos.toByteArray()),
            maxEntries = 10,
            maxEntryBytes = 1024,
            maxTotalBytes = 4096
        )
        assertEquals(1, entries.size)
        assertEquals("{\"ok\":true}", String(entries["pass.json"]!!))
    }
}
