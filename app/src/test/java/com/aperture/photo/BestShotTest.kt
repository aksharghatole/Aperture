package com.aperture.photo

import com.aperture.photo.imaging.*
import org.junit.Assert.*
import org.junit.Test

class BestShotTest {
    private val grid = List(64) { if (it % 2 == 0) 40 else 180 }
    private fun evidence(dark: Int, white: Int, color: Int = white, pattern: List<Int> = grid,
        aspect: Double = 1.5) = ShotEvidence(aspect, pattern,
        PhotoReview(4096, 120, dark, white, color, 140, 15, emptyList()))

    @Test fun comparableUniqueTonalCandidate() {
        assertEquals(0, BestShot.recommend(listOf(evidence(1, 2), evidence(8, 4))))
        assertEquals(1, BestShot.recommend(listOf(evidence(10, 7), evidence(2, 1), evidence(8, 3))))
    }

    @Test fun tiesTradeoffsAndColorClippingDoNotProduceWinner() {
        assertNull(BestShot.recommend(listOf(evidence(2, 2), evidence(3, 3))))
        assertNull(BestShot.recommend(listOf(evidence(1, 12), evidence(12, 1))))
        assertNull(BestShot.recommend(listOf(evidence(1, 1, 30), evidence(10, 10, 10))))
    }

    @Test fun refusesUnrelatedAmbiguousOrMissingSamples() {
        assertNull(BestShot.recommend(listOf(evidence(1, 1), evidence(10, 10, pattern = grid.reversed()))))
        assertNull(BestShot.recommend(listOf(evidence(1, 1), evidence(10, 10, aspect = 1.0))))
        assertNull(BestShot.recommend(listOf(evidence(1, 1), null)))
        assertNull(BestShot.recommend(listOf(evidence(1, 1, pattern = List(64) { 120 }),
            evidence(10, 10, pattern = List(64) { 130 }))))
    }
}
