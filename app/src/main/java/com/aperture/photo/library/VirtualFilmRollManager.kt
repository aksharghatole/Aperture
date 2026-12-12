package com.aperture.photo.library

import com.aperture.photo.imaging.Film
import java.util.UUID

/** Use one manager per library. A failed save never publishes a changed roll. */
internal class VirtualFilmRollManager(private val store: VirtualFilmRollStore) {
    @Synchronized fun rolls(): List<VirtualFilmRoll> = store.load()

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
