package com.aperture.photo.library

import com.aperture.photo.imaging.Film
import java.util.UUID

/** Use one manager per library. A failed save never publishes a changed roll. */
internal class VirtualFilmRollManager(private val store: VirtualFilmRollStore) {
    @Synchronized fun rolls(): List<VirtualFilmRoll> = store.load()

    @Synchronized fun backupMetadata(): ByteArray? = store.load().takeIf { it.isNotEmpty() }?.let(store::encode)

    fun validateBackupMetadata(bytes: ByteArray) {
        try {
            val rolls = store.decode(bytes)
            val ids = rolls.flatMap { it.photoIds }
            require(ids.all(LibraryBackup::validName) && ids.distinct().size == ids.size)
            require(rolls.count { it.canCapture } <= 1)
        } catch (failure: Exception) {
            throw BackupException("Invalid film roll metadata.", failure)
        }
    }

    @Synchronized fun restoreMetadata(bytes: ByteArray): Int {
        validateBackupMetadata(bytes)
        val existing = store.load()
        val ids = existing.map { it.id }.toMutableSet()
        val photos = existing.flatMap { it.photoIds }.toMutableSet()
        val added = mutableListOf<VirtualFilmRoll>()
        for (roll in store.decode(bytes)) {
            if (roll.id in ids || roll.photoIds.any { it in photos }) continue
            // Imported rolls are archival; never replace or compete with the local active roll.
            added.add(roll.finish())
            ids.add(roll.id)
            photos.addAll(roll.photoIds)
        }
        if (added.isNotEmpty()) store.save(existing + added)
        return added.size
    }

    @Synchronized fun active(): VirtualFilmRoll? = store.load().singleOrNull { it.canCapture }

    @Synchronized fun start(name: String, film: Film, capacity: Int): VirtualFilmRoll {
        val rolls = store.load()
        check(rolls.none { it.canCapture }) { "Finish the active roll first" }
        val roll = VirtualFilmRoll(UUID.randomUUID().toString(), name.trim(), film, capacity)
        store.save(rolls + roll)
        return roll
    }

    @Synchronized fun record(rollId: String, photoId: String): VirtualFilmRoll {
        val rolls = store.load()
        val roll = rolls.single { it.id == rollId }
        check(rolls.none { it.id != rollId && photoId in it.photoIds }) { "Photo already belongs to another roll" }
        val updated = roll.record(photoId)
        if (updated != roll) store.save(rolls.map { if (it.id == rollId) updated else it })
        return updated
    }

    @Synchronized fun finish(rollId: String): VirtualFilmRoll {
        val rolls = store.load()
        val roll = rolls.single { it.id == rollId }
        val updated = roll.finish()
        if (updated != roll) store.save(rolls.map { if (it.id == rollId) updated else it })
        return updated
    }
}
