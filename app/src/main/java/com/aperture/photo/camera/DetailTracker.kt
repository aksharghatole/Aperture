package com.aperture.photo.camera

import kotlin.math.hypot

/** Requires consecutive nearby measurements and drops the cue as soon as evidence disappears. */
class DetailTracker {
    private var previous: FocusRegion? = null

    fun update(measured: FocusRegion?): FocusRegion? {
        val valid = measured?.takeIf { it.x.isFinite() && it.y.isFinite() && it.x in 0f..1f && it.y in 0f..1f }
        val last = previous
        previous = valid
        if (last == null || valid == null || hypot(last.x - valid.x, last.y - valid.y) > .16f) {
            return null
        }
        return FocusRegion((last.x + valid.x) / 2f, (last.y + valid.y) / 2f)
    }
}
