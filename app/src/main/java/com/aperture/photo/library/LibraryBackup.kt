package com.aperture.photo.library

import com.aperture.photo.imaging.EditHistoryCodec
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.UTFDataFormatException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.security.DigestInputStream
import java.security.DigestOutputStream
import java.security.MessageDigest

internal class BackupException(message: String, cause: Throwable? = null) : IOException(message, cause)
internal data class BackupPhoto(val name: String, val original: File, val sidecar: File?)
internal data class RestoreResult(val restored: Int, val skipped: Int, val rollMetadata: ByteArray? = null)

/**
 * A streaming, uncompressed local archive. No archive-controlled directories or executable data.
 * Version 1: magic, version, record count; each record has a basename, length + original bytes,
 * then sidecar length (-1 denotes absence) + sidecar bytes. SHA-256 covers the entire preceding stream.
 */
internal object LibraryBackup {
    private const val Magic = 0x4150424B // APBK
    private const val Version = 1
    private const val MetadataVersion = 2
    internal const val MaxMetadataBytes = 4 * 1024 * 1024
    private data class Verified(val photos: List<BackupPhoto>, val metadata: ByteArray?)
    const val MaxPhotos = 10_000
    const val MaxOriginalBytes = 256L * 1024 * 1024
    const val MaxPayloadBytes = 16L * 1024 * 1024 * 1024
    private const val Reserve = 16L * 1024 * 1024
    private const val DigestBytes = 32
    private val photoName = Regex("[A-Za-z0-9_-]{1,180}\\.photo")

    fun validName(name: String): Boolean = photoName.matches(name)

    fun write(output: OutputStream, photos: List<BackupPhoto>, rollMetadata: ByteArray? = null): Int {
        if (rollMetadata != null && rollMetadata.size !in 1..MaxMetadataBytes) throw BackupException("Invalid roll metadata size.")
        validateCount(photos.size)
        val names = HashSet<String>()
        var total = 0L
        val sizes = photos.map { photo ->
            if (!validName(photo.name) || !names.add(photo.name)) throw BackupException("Invalid or duplicate photo name.")
            val original = photo.original.length()
            val sidecar = photo.sidecar?.length() ?: -1L
            if (!photo.original.isFile || (photo.sidecar != null && !photo.sidecar.isFile)) {
                throw BackupException("A library file could not be read.")
            }
            total = checkedTotal(total, original, sidecar)
            original to sidecar
        }
        val digest = MessageDigest.getInstance("SHA-256")
        val hashed = DigestOutputStream(BufferedOutputStream(output), digest)
        val data = DataOutputStream(hashed)
        data.writeInt(Magic)
        data.writeInt(if (rollMetadata == null) Version else MetadataVersion)
        data.writeInt(photos.size)
        photos.forEachIndexed { index, photo ->
            val (original, sidecar) = sizes[index]
            data.writeUTF(photo.name)
            data.writeLong(original)
            copySource(photo.original, original, data)
            data.writeInt(sidecar.toInt())
            photo.sidecar?.let { copySource(it, sidecar, data) }
        }
        if (rollMetadata != null) {
            data.writeInt(rollMetadata.size)
            data.write(rollMetadata)
        }
        hashed.on(false)
        data.write(digest.digest())
        data.flush()
        return photos.size
    }

    /** All records and their checksum are verified before any library file is created. */
    fun restore(
        input: InputStream,
        directory: File,
        stagingRoot: File,
        availableBytes: () -> Long = { stagingRoot.usableSpace },
        validateRollMetadata: (ByteArray) -> Unit = { throw BackupException("Film roll metadata is not supported by this restore path.") },
        validatePhoto: (File) -> Unit = {}
    ): RestoreResult {
        if (!directory.isDirectory || (!stagingRoot.isDirectory && !stagingRoot.mkdirs())) {
            throw BackupException("Could not prepare local backup storage.")
        }
        checkStorage(0L, availableBytes())
        val staging = Files.createTempDirectory(stagingRoot.toPath(), "restore-").toFile()
        try {
            val archive = read(input, staging, availableBytes)
            archive.metadata?.let(validateRollMetadata)
            val verified = archive.photos
            for (entry in verified) validatePhoto(entry.original)
            val moved = mutableListOf<File>()
            var restored = 0
            var skipped = 0
            try {
                for (entry in verified) {
                    val original = File(directory, entry.name)
                    val sidecar = File(directory, "${entry.name}.edits")
                    // Treat even an existing sidecar without its original as a conflict.
                    if (listOf(original, sidecar, File(sidecar.path + ".bak"), File(sidecar.path + ".new"))
                            .any { Files.exists(it.toPath(), LinkOption.NOFOLLOW_LINKS) }) {
                        skipped++
                        continue
                    }
                    // Same-volume moves preserve bytes; install the edit sidecar before exposing
                    // its original to the library. Never use REPLACE_EXISTING.
                    entry.sidecar?.let {
                        Files.move(it.toPath(), sidecar.toPath())
                        moved.add(sidecar)
                    }
                    Files.move(entry.original.toPath(), original.toPath())
                    moved.add(original)
                    restored++
                }
            } catch (failure: Throwable) {
                var cleaned = true
                moved.asReversed().forEach {
                    if (!runCatching { it.delete() || !it.exists() }.getOrDefault(false)) cleaned = false
                }
                if (!cleaned) throw BackupException(
                    "Restore interrupted during installation. Existing files were not overwritten; some verified files may remain.",
                    failure
                )
                throw failure
            }
            return RestoreResult(restored, skipped, archive.metadata)
        } finally {
            staging.deleteRecursively()
        }
    }

    private fun read(input: InputStream, staging: File, availableBytes: () -> Long): Verified {
        val digest = MessageDigest.getInstance("SHA-256")
        val hashed = DigestInputStream(BufferedInputStream(input), digest)
        val data = DataInputStream(hashed)
        try {
            val magic = data.readInt()
            val version = data.readInt()
            if (magic != Magic || version !in Version..MetadataVersion) {
                throw BackupException("Not a supported Aperture backup.")
            }
            val count = data.readInt()
            validateCount(count)
            val names = HashSet<String>()
            val photos = ArrayList<BackupPhoto>(count)
            var total = 0L
            repeat(count) {
                val name = data.readUTF()
                if (!validName(name) || !names.add(name)) throw BackupException("Invalid or duplicate photo name.")
                val originalBytes = data.readLong()
                total = checkedTotal(total, originalBytes, -1)
                val original = File(staging, name)
                writeStaged(data, original, originalBytes, availableBytes)
                val sidecarBytes = data.readInt().toLong()
                if (sidecarBytes !in -1L..EditHistoryCodec.MaxEncodedSize.toLong()) {
                    throw BackupException("Invalid edit-history size.")
                }
                val sidecar = if (sidecarBytes >= 0) {
                    if (sidecarBytes > MaxPayloadBytes - total) throw BackupException("Backup exceeds the size limit.")
                    total += sidecarBytes
                    File(staging, "$name.edits").also { writeStaged(data, it, sidecarBytes, availableBytes) }
                } else null
                photos.add(BackupPhoto(name, original, sidecar))
            }
            val metadata = if (version == MetadataVersion) {
                val size = data.readInt()
                if (size !in 1..MaxMetadataBytes) throw BackupException("Invalid roll metadata size.")
                ByteArray(size).also { data.readFully(it) }
            } else null
            hashed.on(false)
            val expected = ByteArray(DigestBytes)
            data.readFully(expected)
            if (!MessageDigest.isEqual(expected, digest.digest()) || data.read() != -1) {
                throw BackupException("Backup checksum or length does not match.")
            }
            return Verified(photos, metadata)
        } catch (failure: EOFException) {
            throw BackupException("Backup is incomplete or damaged.", failure)
        } catch (failure: UTFDataFormatException) {
            throw BackupException("Invalid backup file name.", failure)
        }
    }

    private fun validateCount(count: Int) {
        if (count !in 0..MaxPhotos) throw BackupException("Backup exceeds the photo-count limit or is invalid.")
    }

    private fun checkedTotal(total: Long, original: Long, sidecar: Long): Long {
        if (original !in 1..MaxOriginalBytes || sidecar !in -1L..EditHistoryCodec.MaxEncodedSize.toLong()) {
            throw BackupException("A photo or edit history exceeds the backup size limit or is invalid.")
        }
        val added = original + sidecar.coerceAtLeast(0)
        if (added > MaxPayloadBytes - total) throw BackupException("Backup exceeds the 16 GiB size limit.")
        return total + added
    }

    private fun checkStorage(bytes: Long, available: Long) {
        if (available < Reserve || bytes > available - Reserve) {
            throw BackupException("Not enough free local storage to validate and restore this backup.")
        }
    }

    private fun copySource(file: File, size: Long, output: OutputStream) {
        file.inputStream().use { source ->
            copyExact(source, output, size) { }
            if (source.read() != -1) throw BackupException("A library file changed during backup.")
        }
    }

    private fun writeStaged(input: InputStream, file: File, size: Long, availableBytes: () -> Long) {
        checkStorage(size, availableBytes())
        file.outputStream().use { output ->
            copyExact(input, output, size) { bytes -> checkStorage(bytes, availableBytes()) }
        }
    }

    private fun copyExact(input: InputStream, output: OutputStream, size: Long, beforeWrite: (Long) -> Unit) {
        val buffer = ByteArray(64 * 1024)
        var remaining = size
        while (remaining > 0) {
            val count = input.read(buffer, 0, minOf(remaining, buffer.size.toLong()).toInt())
            if (count <= 0) throw EOFException("Incomplete backup stream.")
            beforeWrite(count.toLong())
            output.write(buffer, 0, count)
            remaining -= count
        }
    }
}
