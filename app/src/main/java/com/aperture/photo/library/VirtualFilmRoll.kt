package com.aperture.photo.library

import com.aperture.photo.imaging.Film

/** A digital roll groups captures without deleting or modifying their originals. */
internal data class VirtualFilmRoll(
    val id: String,
    val name: String,
    val film: Film,
    val capacity: Int = 36,
    val photoIds: List<String> = emptyList(),
    val closed: Boolean = false
) {
    init {
        require(id.isNotBlank() && name.isNotBlank())
        require(capacity in setOf(12, 24, 36))
        require(photoIds.size <= capacity)
        require(photoIds.all { it.isNotBlank() } && photoIds.distinct().size == photoIds.size)
    }

    val remaining: Int get() = capacity - photoIds.size
    val canCapture: Boolean get() = !closed && remaining > 0

    /** Record only a successfully committed capture; duplicate callbacks are harmless. */
    fun record(photoId: String): VirtualFilmRoll {
        require(photoId.isNotBlank())
        if (photoId in photoIds) return this
        check(canCapture) { "Film roll is closed or full" }
        return copy(photoIds = photoIds + photoId)
    }

    fun finish(): VirtualFilmRoll = copy(closed = true)
}
