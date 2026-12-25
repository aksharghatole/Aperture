package com.aperture.photo

import com.aperture.photo.camera.Places365LabelMapper
import com.aperture.photo.camera.Places365OutputDecoder
import org.junit.Assert.*
import org.junit.Test

class Places365OutputDecoderTest {
    @Test fun mapsKnownSceneClassesAndRejectsUnknownClasses() {
        assertEquals("landscape", Places365LabelMapper.canonicalLabel("beach"))
        assertEquals("architecture", Places365LabelMapper.canonicalLabel("building_facade"))
        assertEquals("food", Places365LabelMapper.canonicalLabel("restaurant"))
        assertEquals("architecture", Places365LabelMapper.canonicalLabel("church/indoor"))
        assertEquals("landscape", Places365LabelMapper.canonicalLabel("lake/natural"))
        assertEquals("action", Places365LabelMapper.canonicalLabel("basketball_court/indoor"))
        assertNull(Places365LabelMapper.canonicalLabel("bedroom"))
        assertNull(Places365LabelMapper.canonicalLabel("classroom"))
        assertNull(Places365LabelMapper.canonicalLabel("unknown_scene"))
    }

    @Test fun mapsExactSlashDelimitedPlaces365Labels() {
        assertEquals("landscape", Places365LabelMapper.canonicalLabel("forest/broadleaf"))
        assertEquals("architecture", Places365LabelMapper.canonicalLabel("church/indoor"))
        assertEquals("architecture", Places365LabelMapper.canonicalLabel("church/outdoor"))
        assertEquals("architecture", Places365LabelMapper.canonicalLabel("  CHURCH/INDOOR  "))
    }

    @Test fun convertsLogitsToCanonicalPrediction() {
        val labels = listOf("beach", "mountain", "restaurant")
        val result = Places365OutputDecoder.decode(labels, floatArrayOf(4f, 1f, 0f), 500L)
        assertNotNull(result)
        assertEquals("landscape", result?.label)
        assertTrue(result!!.confidence > result.runnerUpConfidence)
        assertEquals(500L, result.sampledAtMillis)
    }

    @Test fun aggregatesPlacesClassesThatShareACoachingCategory() {
        val result = Places365OutputDecoder.decode(
            listOf("beach", "mountain", "restaurant"), floatArrayOf(4f, 3f, 0f), 500L
        )
        assertNotNull(result)
        assertEquals("landscape", result?.label)
        assertTrue(result!!.confidence > result.runnerUpConfidence)
    }

    @Test fun rejectsMalformedScoresAndTimestamps() {
        assertNull(Places365OutputDecoder.decode(listOf("beach"), floatArrayOf(Float.NaN), 1L))
        assertNull(Places365OutputDecoder.decode(listOf("beach"), floatArrayOf(1f), -1L))
        assertNull(Places365OutputDecoder.decode(listOf("beach"), floatArrayOf(1f, 0f), 1L))
        assertNull(Places365OutputDecoder.decode(listOf("unknown"), floatArrayOf(1f), 1L))
    }
}
