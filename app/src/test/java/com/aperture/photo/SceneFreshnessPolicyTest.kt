package com.aperture.photo

import com.aperture.photo.camera.Scene
import com.aperture.photo.camera.SceneFreshnessPolicy
import com.aperture.photo.camera.SceneReading
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneFreshnessPolicyTest {
    @Test fun onlyTheLatestUnexpiredObservationCanAuthorizeCapture() {
        val policy = SceneFreshnessPolicy()
        val first = SceneReading(Scene(120, .2f, .04f, null), 1_000)
        val second = first.copy(sampledAtMillis = 1_200)
        policy.offer(first, 1_000)
        assertTrue(policy.isCurrent(first, 1_199))
        policy.offer(second, 1_200)
        assertFalse(policy.isCurrent(first, 1_200))
        assertFalse(policy.isCurrent(second, 2_000))
        policy.clear()
        assertFalse(policy.isCurrent(second, 1_250))
    }

    @Test fun expiresTheCurrentSampleAtItsAgeLimitAndOnlyOnce() {
        val policy = SceneFreshnessPolicy()
        val token = policy.offer(SceneReading(Scene(120, .2f, .04f, null), 1_000), 1_000)!!

        assertFalse(policy.expire(token, 1_799))
        assertTrue(policy.expire(token, 1_800))
        assertFalse(policy.expire(token, 1_801))
    }

    @Test fun aNewSampleOrExplicitClearInvalidatesThePreviousExpiry() {
        val policy = SceneFreshnessPolicy()
        val first = policy.offer(SceneReading(Scene(120, .2f, .04f, null), 1_000), 1_000)!!
        val second = policy.offer(SceneReading(Scene(130, .2f, .04f, null), 1_300), 1_300)!!

        assertFalse(policy.expire(first, 1_800))
        assertFalse(policy.expire(second, 2_000))
        policy.clear()
        assertFalse(policy.expire(second, 2_100))
    }

    @Test fun staleOrMissingSamplesCannotArmExpiry() {
        val policy = SceneFreshnessPolicy()

        assertNull(policy.offer(SceneReading(Scene(120, .2f, .04f, null), 1_000), 1_800))
        assertNull(policy.offer(null, 1_900))
    }
}
