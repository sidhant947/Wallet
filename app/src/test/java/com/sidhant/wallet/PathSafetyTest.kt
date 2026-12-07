package com.sidhant.wallet

import com.sidhant.wallet.util.PathSafety
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PathSafetyTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun allowsFileInsideAttachmentsDirAndBlocksTraversal() {
        val root = tempFolder.newFolder("app")
        val attachments = File(root, "attachments").apply { mkdirs() }
        val validFile = File(attachments, "att_123.enc").apply { writeText("ok") }
        val sharedPrefs = File(root, "shared_prefs").apply { mkdirs() }
        val prefsFile = File(sharedPrefs, "wallet_settings.xml").apply { writeText("secret") }
        val siblingEvilDir = File(root, "attachments_evil").apply { mkdirs() }
        val siblingEvilFile = File(siblingEvilDir, "evil.txt").apply { writeText("evil") }

        assertTrue(PathSafety.isPathWithinDirectory(validFile.absolutePath, attachments))
        assertFalse(PathSafety.isPathWithinDirectory(attachments.absolutePath, attachments))
        assertFalse(PathSafety.isPathWithinDirectory(prefsFile.absolutePath, attachments))
        assertFalse(
            PathSafety.isPathWithinDirectory(
                File(attachments, "../shared_prefs/wallet_settings.xml").absolutePath,
                attachments
            )
        )
        assertFalse(PathSafety.isPathWithinDirectory(siblingEvilFile.absolutePath, attachments))
        assertFalse(PathSafety.isPathWithinDirectory("", attachments))
        assertFalse(PathSafety.isPathWithinDirectory(null, attachments))
    }
}
