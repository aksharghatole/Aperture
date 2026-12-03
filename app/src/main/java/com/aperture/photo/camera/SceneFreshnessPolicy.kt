package com.aperture.photo.camera

/** Tracks which preview sample may still drive guidance and camera-control decisions. */
internal class SceneFreshnessPolicy {
    private var generation = 0L
    private var current: SceneReading? = null

    fun offer(reading: SceneReading?, nowMillis: Long): Long? {
        generation++
        current = SceneReading.accept(reading, nowMillis)
        return generation.takeIf { current != null }
    }

    fun clear() {
        generation++
        current = null
    }

    fun isCurrent(reading: SceneReading, nowMillis: Long): Boolean =
        current === reading && SceneReading.accept(reading, nowMillis) != null

    /** Returns true once for the current sample when its 800 ms lifetime has elapsed. */
    fun expire(token: Long, nowMillis: Long): Boolean {
        if (token != generation || current == null) return false
        if (SceneReading.accept(current, nowMillis) != null) return false
        clear()
        return true
    }
}
