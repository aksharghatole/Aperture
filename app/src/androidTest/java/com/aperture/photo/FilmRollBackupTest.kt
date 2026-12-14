package com.aperture.photo

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.aperture.photo.imaging.Film
import com.aperture.photo.library.*
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FilmRollBackupTest {
    @Test fun restoresRollAndPhotoWithoutReplacingActiveRoll() {
        val root = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, UUID.randomUUID().toString())
        assertTrue(root.mkdirs())
        try {
            val source = VirtualFilmRollManager(VirtualFilmRollStore(File(root, "source.json")))
            val roll = source.start("Holiday", Film.CLEAN, 12)
            source.record(roll.id, "frame_CLEAN.photo")
            val original = File(root, "original").apply { writeBytes(byteArrayOf(1, 2, 3)) }
            val archive = ByteArrayOutputStream()
            LibraryBackup.write(archive, listOf(BackupPhoto("frame_CLEAN.photo", original, null)), source.backupMetadata())
            val destination = VirtualFilmRollManager(VirtualFilmRollStore(File(root, "destination.json")))
            val active = destination.start("Local", Film.CLEAN, 24)
            val photos = File(root, "photos").apply { mkdirs() }
            val staging = File(root, "staging")
            val result = LibraryBackup.restore(ByteArrayInputStream(archive.toByteArray()), photos, staging,
                availableBytes = { Long.MAX_VALUE }, validateRollMetadata = destination::validateBackupMetadata)
            assertEquals(1, result.restored)
            assertArrayEquals(original.readBytes(), File(photos, "frame_CLEAN.photo").readBytes())
            assertEquals(1, destination.restoreMetadata(requireNotNull(result.rollMetadata)))
            assertEquals(active, destination.active())
            assertEquals(roll.id, destination.rolls().last().id)
            assertTrue(destination.rolls().last().closed)
            assertEquals(listOf("frame_CLEAN.photo"), destination.rolls().last().photoIds)
            assertEquals(0, destination.restoreMetadata(requireNotNull(result.rollMetadata)))
            assertEquals(active, destination.active())
            assertEquals(1, destination.rolls().count { it.id == roll.id })
        } finally { root.deleteRecursively() }
    }

    @Test fun invalidMetadataPreventsPhotoInstallation() {
        val root = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, UUID.randomUUID().toString())
        assertTrue(root.mkdirs())
        try {
            val original = File(root, "original").apply { writeBytes(byteArrayOf(1)) }
            val archive = ByteArrayOutputStream()
            LibraryBackup.write(archive, listOf(BackupPhoto("frame_CLEAN.photo", original, null)), "invalid".toByteArray())
            val manager = VirtualFilmRollManager(VirtualFilmRollStore(File(root, "rolls.json")))
            val photos = File(root, "photos").apply { mkdirs() }
            try {
                LibraryBackup.restore(ByteArrayInputStream(archive.toByteArray()), photos, File(root, "staging"),
                    availableBytes = { Long.MAX_VALUE }, validateRollMetadata = manager::validateBackupMetadata)
                fail("Expected invalid metadata rejection")
            } catch (_: BackupException) { }
            assertTrue(photos.listFiles().orEmpty().isEmpty())
            assertTrue(manager.rolls().isEmpty())
        } finally { root.deleteRecursively() }
    }
}
