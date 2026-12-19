package com.smyddevstudio.kanako.data.tokenizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.security.MessageDigest

class SudachiDictionaryFileTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    @Test
    fun firstPrepareExtractsAndWritesVerifiedMarkerThenReusesFastPath() {
        val dir = tempFolder.newFolder("sudachi")
        val payload = "sudachi-test-dictionary-content".toByteArray(Charsets.UTF_8)
        val expectedHash = sha256(payload)
        var openCount = 0

        val first = SudachiDictionaryFile.prepare(
            directory = dir,
            expectedVersion = "v2",
            expectedBytes = payload.size.toLong(),
            expectedSha256 = expectedHash,
            openSource = {
                openCount++
                ByteArrayInputStream(payload)
            }
        )
        assertTrue(first.isFile)
        assertEquals(1, openCount)
        assertTrue(File(dir, "${first.name}.verified").isFile)
        assertEquals(payload.toList(), first.readBytes().toList())

        val second = SudachiDictionaryFile.prepare(
            directory = dir,
            expectedVersion = "v2",
            expectedBytes = payload.size.toLong(),
            expectedSha256 = expectedHash,
            openSource = {
                openCount++
                ByteArrayInputStream(payload)
            }
        )
        assertEquals(first, second)
        assertEquals(1, openCount)
    }

    @Test
    fun staleVersionsAndTempFilesAreDeleted() {
        val dir = tempFolder.newFolder("sudachi-cleanup")
        val staleDic = File(dir, "system-old.dic").apply { writeText("old") }
        val staleMarker = File(dir, "system-old.dic.verified").apply { writeText("old") }
        val staleTmp = File(dir, "system-old.dic.tmp").apply { writeText("tmp") }
        val payload = "current-dict".toByteArray(Charsets.UTF_8)

        val current = SudachiDictionaryFile.prepare(
            directory = dir,
            expectedVersion = "current",
            expectedBytes = payload.size.toLong(),
            expectedSha256 = sha256(payload),
            openSource = { ByteArrayInputStream(payload) }
        )

        assertTrue(current.isFile)
        assertTrue(File(dir, "${current.name}.verified").isFile)
        assertFalse(staleDic.exists())
        assertFalse(staleMarker.exists())
        assertFalse(staleTmp.exists())
    }

    @Test
    fun forceVerifyReExtractsCorruptedDictionary() {
        val dir = tempFolder.newFolder("sudachi-repair")
        val payload = "valid-dictionary-bytes".toByteArray(Charsets.UTF_8)
        val expectedHash = sha256(payload)
        var openCount = 0

        val installed = SudachiDictionaryFile.prepare(
            directory = dir,
            expectedVersion = "v3",
            expectedBytes = payload.size.toLong(),
            expectedSha256 = expectedHash,
            openSource = {
                openCount++
                ByteArrayInputStream(payload)
            }
        )
        // Corrupt with same length so fast-path wouldn't catch it without forceVerify.
        val corrupted = ByteArray(payload.size) { 'X'.code.toByte() }
        installed.writeBytes(corrupted)
        // Restore lastModified? Doesn't matter because forceVerify bypasses marker.

        val repaired = SudachiDictionaryFile.prepare(
            directory = dir,
            expectedVersion = "v3",
            expectedBytes = payload.size.toLong(),
            expectedSha256 = expectedHash,
            openSource = {
                openCount++
                ByteArrayInputStream(payload)
            },
            forceVerify = true
        )
        assertEquals(2, openCount)
        assertEquals(payload.toList(), repaired.readBytes().toList())
    }
}
