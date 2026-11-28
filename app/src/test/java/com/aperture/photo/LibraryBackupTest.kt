package com.aperture.photo

import com.aperture.photo.library.BackupException
import com.aperture.photo.library.BackupPhoto
import com.aperture.photo.library.LibraryBackup
import com.aperture.photo.library.RestoreResult
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile

class LibraryBackupTest {
    @get:Rule val temp = TemporaryFolder()

    private fun fixture(): Pair<List<BackupPhoto>, ByteArray> {
        val folder = temp.newFolder()
        val a = File(folder, "1_CLEAN.photo").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        val edits = File(folder, "1_CLEAN.photo.edits").apply { writeText("saved undo and redo history") }
        val b = File(folder, "2_AMBER.photo").apply { writeBytes(byteArrayOf(5, 6, 7)) }
        val photos = listOf(BackupPhoto(a.name, a, edits), BackupPhoto(b.name, b, null))
        val archive = ByteArrayOutputStream().apply { assertEquals(2, LibraryBackup.write(this, photos)) }.toByteArray()
        return photos to archive
    }

    @Test fun roundTripAndRepeatRestorePreserveBytesAndExistingEdits() {
        val (photos, archive) = fixture()
        val library = temp.newFolder()
        val staging = temp.newFolder()
        val validated = mutableListOf<String>()
        assertEquals(RestoreResult(2, 0), LibraryBackup.restore(ByteArrayInputStream(archive), library, staging,
            validatePhoto = { validated.add(it.name) }))
        assertEquals(photos.map { it.name }, validated)
        for (photo in photos) {
            assertArrayEquals(photo.original.readBytes(), File(library, photo.name).readBytes())
            val edits = File(library, "${photo.name}.edits")
            if (photo.sidecar == null) assertFalse(edits.exists())
            else assertArrayEquals(photo.sidecar.readBytes(), edits.readBytes())
        }
        val newer = File(library, "${photos[0].name}.edits")
        newer.writeText("new local history")
        assertEquals(RestoreResult(0, 2), LibraryBackup.restore(ByteArrayInputStream(archive), library, staging))
        assertEquals("new local history", newer.readText())
        assertTrue(staging.listFiles().orEmpty().isEmpty())
    }

    @Test fun malformedTruncatedAndTrailingDataNeverChangeLibrary() {
        val (photos, archive) = fixture()
        val corrupt = archive.copyOf().apply { this[lastIndex] = (this[lastIndex].toInt() xor 1).toByte() }
        val firstPayload = 12 + 2 + photos[0].name.toByteArray().size + 8
        val corruptPayload = archive.copyOf().apply { this[firstPayload] = (this[firstPayload].toInt() xor 1).toByte() }
        val invalid = listOf(corrupt, corruptPayload, archive.copyOf(archive.size - 1), archive.copyOf(archive.size / 2),
            archive + byteArrayOf(0), archive.copyOf().apply { this[7] = 2 })
        val library = temp.newFolder()
        val existing = File(library, "existing_CLEAN.photo").apply { writeText("existing photo") }
        val staging = temp.newFolder()
        for (bytes in invalid) {
            assertThrows(BackupException::class.java) { LibraryBackup.restore(ByteArrayInputStream(bytes), library, staging) }
            assertArrayEquals(arrayOf(existing.name), library.list())
            assertEquals("existing photo", existing.readText())
            assertTrue(staging.listFiles().orEmpty().isEmpty())
        }
    }

    @Test fun lowStorageAndFailedImageValidationDoNotCommitAnyFiles() {
        val (_, archive) = fixture()
        val library = temp.newFolder()
        val staging = temp.newFolder()
        var checks = 0
        val lowSpace = assertThrows(BackupException::class.java) {
            LibraryBackup.restore(ByteArrayInputStream(archive), library, staging, availableBytes = {
                if (++checks <= 3) 64L * 1024 * 1024 else 0L
            })
        }
        assertTrue(lowSpace.message.orEmpty().contains("storage"))
        assertTrue(library.listFiles().orEmpty().isEmpty())
        assertTrue(staging.listFiles().orEmpty().isEmpty())
        assertThrows(IOException::class.java) {
            LibraryBackup.restore(ByteArrayInputStream(archive), library, staging,
                validatePhoto = { throw IOException("unsupported photo") })
        }
        assertTrue(library.listFiles().orEmpty().isEmpty())
        assertTrue(staging.listFiles().orEmpty().isEmpty())
    }

    @Test fun validatesBasenamesDuplicatesAndSizeBeforeWriting() {
        val (photos, _) = fixture()
        assertTrue(LibraryBackup.validName("123-abc_CLEAN.photo"))
        assertFalse(LibraryBackup.validName("folder/123_CLEAN.photo"))
        assertFalse(LibraryBackup.validName("notes.txt"))
        assertFalse(LibraryBackup.validName("a".repeat(181) + ".photo"))
        assertThrows(BackupException::class.java) {
            LibraryBackup.write(ByteArrayOutputStream(), listOf(photos[0], photos[0]))
        }
        val oversized = temp.newFile("large.photo")
        RandomAccessFile(oversized, "rw").use { it.setLength(LibraryBackup.MaxOriginalBytes + 1) }
        val output = ByteArrayOutputStream()
        assertThrows(BackupException::class.java) {
            LibraryBackup.write(output, listOf(BackupPhoto(oversized.name, oversized, null)))
        }
        assertEquals(0, output.size())
    }

    @Test fun existingSidecarAloneIsAlsoAConflict() {
        val (photos, archive) = fixture()
        val library = temp.newFolder()
        val staging = temp.newFolder()
        val orphan = File(library, "${photos[0].name}.edits").apply { writeText("existing history") }
        assertEquals(RestoreResult(1, 1), LibraryBackup.restore(ByteArrayInputStream(archive), library, staging))
        assertEquals("existing history", orphan.readText())
        assertFalse(File(library, photos[0].name).exists())
        assertTrue(File(library, photos[1].name).isFile)
    }
}
