package com.smyddevstudio.kanako.data.tokenizer

import android.content.Context
import com.smyddevstudio.kanako.BuildConfig
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.InterruptedIOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/** Installs the public packaged dictionary, never OCR images or user text. Called on a worker. */
internal object SudachiDictionaryFile {
    @Synchronized
    fun prepare(context: Context, forceVerify: Boolean = false): File =
        prepare(
            directory = File(context.noBackupFilesDir, "sudachi"),
            expectedVersion = BuildConfig.SUDACHI_DICTIONARY_VERSION,
            expectedBytes = BuildConfig.SUDACHI_DICTIONARY_BYTES,
            expectedSha256 = BuildConfig.SUDACHI_DICTIONARY_SHA256,
            openSource = { context.assets.open("sudachi/system_full.dic") },
            forceVerify = forceVerify
        )

    @Synchronized
    internal fun prepare(
        directory: File,
        expectedVersion: String,
        expectedBytes: Long,
        expectedSha256: String,
        openSource: () -> InputStream,
        forceVerify: Boolean = false
    ): File {
        check(directory.isDirectory || directory.mkdirs()) { "Cannot create dictionary directory" }
        val target = File(directory, "system-$expectedVersion.dic")
        val marker = File(directory, "${target.name}.verified")

        if (!forceVerify && target.isFile && target.length() == expectedBytes) {
            if (isMarkerValid(marker, expectedVersion, expectedBytes, expectedSha256, target.lastModified())) {
                cleanupStaleFiles(directory, target.name, marker.name)
                return target
            }
            if (target.inputStream().buffered().use { sha256(it) } == expectedSha256) {
                writeMarker(marker, expectedVersion, expectedBytes, expectedSha256, target.lastModified())
                cleanupStaleFiles(directory, target.name, marker.name)
                return target
            }
        }

        val temporary = File(directory, target.name + ".tmp")
        try {
            openSource().buffered().use { input ->
                FileOutputStream(temporary).use { output ->
                    val digest = MessageDigest.getInstance("SHA-256")
                    val buffer = ByteArray(64 * 1024)
                    var bytes = 0L
                    while (true) {
                        if (Thread.currentThread().isInterrupted) throw InterruptedIOException("Dictionary installation interrupted")
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        digest.update(buffer, 0, count)
                        bytes += count
                    }
                    check(bytes == expectedBytes && digest.digest().hex() == expectedSha256) {
                        "Packaged Sudachi dictionary integrity check failed"
                    }
                    output.fd.sync()
                }
            }
            try {
                Files.move(
                    temporary.toPath(),
                    target.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(
                    temporary.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING
                )
            }
            writeMarker(marker, expectedVersion, expectedBytes, expectedSha256, target.lastModified())
            cleanupStaleFiles(directory, target.name, marker.name)
            return target
        } finally {
            temporary.delete()
        }
    }

    private fun isMarkerValid(
        marker: File,
        expectedVersion: String,
        expectedBytes: Long,
        expectedSha256: String,
        lastModified: Long
    ): Boolean {
        if (!marker.isFile) return false
        val expected = "$expectedVersion\n$expectedBytes\n$expectedSha256\n$lastModified"
        return runCatching { marker.readText(Charsets.UTF_8) == expected }.getOrDefault(false)
    }

    private fun writeMarker(
        marker: File,
        expectedVersion: String,
        expectedBytes: Long,
        expectedSha256: String,
        lastModified: Long
    ) {
        val content = "$expectedVersion\n$expectedBytes\n$expectedSha256\n$lastModified"
        val temporary = File(marker.parentFile, marker.name + ".tmp")
        try {
            temporary.writeText(content, Charsets.UTF_8)
            try {
                Files.move(
                    temporary.toPath(),
                    marker.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(
                    temporary.toPath(),
                    marker.toPath(),
                    StandardCopyOption.REPLACE_EXISTING
                )
            }
        } finally {
            temporary.delete()
        }
    }

    private fun cleanupStaleFiles(directory: File, keepDicName: String, keepMarkerName: String) {
        directory.listFiles()?.forEach { file ->
            val name = file.name
            if (file.isFile && name.startsWith("system-") &&
                (name.endsWith(".dic") || name.endsWith(".dic.verified") || name.endsWith(".tmp")) &&
                name != keepDicName && name != keepMarkerName
            ) {
                file.delete()
            }
        }
    }

    private fun sha256(input: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        while (true) {
            if (Thread.currentThread().isInterrupted) throw InterruptedIOException("Dictionary verification interrupted")
            val count = input.read(buffer)
            if (count < 0) break
            digest.update(buffer, 0, count)
        }
        return digest.digest().hex()
    }

    private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }
}
