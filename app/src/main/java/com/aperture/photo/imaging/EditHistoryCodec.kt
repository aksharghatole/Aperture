package com.aperture.photo.imaging

/** Versioned local format. Each line after the header represents one complete edit. */
internal object EditHistoryCodec {
    fun encode(history: EditHistory): String = buildString {
        val hasGlow = history.snapshots.any { it.bloom != 0f || it.halation != 0f }
        val hasLeak = history.snapshots.any { it.lightLeak != LightLeak() }
        val hasMasks = hasLeak || history.snapshots.any { it.localAdjustments.isNotEmpty() }
        val hasHsl = hasMasks || history.snapshots.any { it.hsl.isNotEmpty() }
        append(if (hasLeak) "12," else if (hasMasks) "11," else if (hasHsl) "10," else if (hasGlow) "9," else "8,").append(history.cursor)
        for (recipe in history.snapshots) {
            append('\n').append(recipe.film.name)
            append(',').append(recipe.exposure).append(',').append(recipe.contrast)
            append(',').append(recipe.saturation).append(',').append(recipe.warmth)
            append(',').append(recipe.vignette).append(',').append(recipe.quarterTurns)
            append(',').append(recipe.crop.left).append(',').append(recipe.crop.top)
            append(',').append(recipe.crop.right).append(',').append(recipe.crop.bottom)
            append(',').append(recipe.shadows).append(',').append(recipe.highlights)
            for (curve in with(recipe.curves) { listOf(master, red, green, blue) }) {
                append(',').append(curve.black).append(',').append(curve.midtone).append(',').append(curve.white)
            }
            append(',').append(recipe.grainIntensity).append(',').append(recipe.grainSize)
            append(',').append(recipe.tint).append(',').append(recipe.noiseReduction)
                .append(',').append(recipe.sharpening)
            if (hasGlow || hasHsl) append(',').append(recipe.bloom).append(',').append(recipe.halation)
            if (hasHsl) for (band in HueBand.entries) {
                val adjustment = recipe.hsl[band]
                append(',').append(adjustment?.hue ?: "-")
                append(',').append(adjustment?.saturation ?: "-")
                append(',').append(adjustment?.luminance ?: "-")
            }
            if (hasMasks) append(',').append(encodeMasks(recipe.localAdjustments))
            if (hasLeak) append(',').append(recipe.lightLeak.intensity).append(',').append(recipe.lightLeak.edge.name).append(',').append(recipe.lightLeak.spread)
        }
    }

    fun decode(encoded: String): EditHistory? {
        if (encoded.length > MaxEncodedSize) return null
        val lines = encoded.lines()
        val header = lines.first().split(',')
        if (header.size != 2) return null
        val fieldCount = fieldsForVersion(header[0]) ?: return null
        val cursor = header[1].toIntOrNull() ?: return null
        val snapshots = lines.drop(1).map { decodeRecipe(it, fieldCount) ?: return null }
        return EditHistory.restore(snapshots, cursor)
    }

    fun isUnsupportedVersion(encoded: String): Boolean {
        val header = encoded.lineSequence().first().split(',')
        val version = header.firstOrNull()?.toIntOrNull() ?: return false
        return version > 0 && header.size == 2 && header[1].toIntOrNull() != null &&
            fieldsForVersion(header[0]) == null
    }

    private fun fieldsForVersion(version: String): Int? = when (version) {
        "1" -> 7
        "2" -> 11
        "3" -> 13
        "4" -> 25
        "5" -> 27
        "6" -> 28
        "7" -> 29
        "8" -> 30
        "9" -> 32
        "10" -> 56
        "11" -> 57
        "12" -> 60
        else -> null
    }

    private fun decodeRecipe(line: String, fieldCount: Int): Recipe? {
        val parts = line.split(',')
        if (parts.size != fieldCount) return null
        val film = Film.entries.firstOrNull { it.name == parts[0] } ?: return null
        val values = parts.subList(1, 6).map { it.toFloatOrNull() ?: return null }
        val (exposure, contrast, saturation, warmth, vignette) = values
        val turns = parts[6].toIntOrNull() ?: return null
        if (exposure !in -2f..2f || contrast !in -0.5f..0.5f || saturation !in -1f..1f ||
            warmth !in -1f..1f || vignette !in 0f..1f || turns !in 0..3) return null
        val crop = if (fieldCount >= 11) {
            val positions = parts.subList(7, 11).map { it.toFloatOrNull() ?: return null }
            try {
                CropWindow(positions[0], positions[1], positions[2], positions[3])
            } catch (_: IllegalArgumentException) {
                return null
            }
        } else CropWindow.Full
        val shadows = if (fieldCount >= 13) parts[11].toFloatOrNull() ?: return null else 0f
        val highlights = if (fieldCount >= 13) parts[12].toFloatOrNull() ?: return null else 0f
        if (shadows !in -1f..1f || highlights !in -1f..1f) return null
        val curves = if (fieldCount >= 25) {
            val channels = parts.subList(13, 25).chunked(3).map { points ->
                val (black, midtone, white) = points.map { it.toIntOrNull() ?: return null }
                try {
                    ToneCurve(black, midtone, white)
                } catch (_: IllegalArgumentException) {
                    return null
                }
            }
            RgbCurves(channels[0], channels[1], channels[2], channels[3])
        } else RgbCurves()
        val grainIntensity = if (fieldCount >= 27) parts[25].toFloatOrNull() ?: return null else 0f
        val grainSize = if (fieldCount >= 27) parts[26].toFloatOrNull() ?: return null else 0f
        val tint = if (fieldCount >= 28) parts[27].toFloatOrNull() ?: return null else 0f
        val noiseReduction = if (fieldCount >= 29) parts[28].toFloatOrNull() ?: return null else 0f
        val sharpening = if (fieldCount >= 30) parts[29].toFloatOrNull() ?: return null else 0f
        val bloom = if (fieldCount >= 32) parts[30].toFloatOrNull() ?: return null else 0f
        val halation = if (fieldCount >= 32) parts[31].toFloatOrNull() ?: return null else 0f
        if (grainIntensity !in 0f..1f || grainSize !in 0f..1f || tint !in -1f..1f ||
            noiseReduction !in 0f..1f || sharpening !in 0f..1f || bloom !in 0f..1f || halation !in 0f..1f) return null
        val hsl = mutableMapOf<HueBand, HslAdjustment>()
        if (fieldCount >= 56) for ((index, band) in HueBand.entries.withIndex()) {
            val fields = parts.subList(32 + index * 3, 35 + index * 3)
            if (fields.all { it == "-" }) continue
            val values = fields.map { it.toFloatOrNull() ?: return null }
            if (values.any { !it.isFinite() || it !in -1f..1f }) return null
            hsl[band] = HslAdjustment(values[0], values[1], values[2])
        }
        val leak = if (fieldCount >= 60) {
            val intensity = parts[57].toFloatOrNull() ?: return null
            val edge = LeakEdge.entries.firstOrNull { it.name == parts[58] } ?: return null
            val spread = parts[59].toFloatOrNull() ?: return null
            try { LightLeak(intensity, edge, spread) } catch (_: IllegalArgumentException) { return null }
        } else LightLeak()
        return Recipe(film, exposure, contrast, saturation, warmth, vignette, turns, crop, shadows,
            highlights, curves, grainIntensity, grainSize, tint, noiseReduction, sharpening, bloom, halation, hsl.toMap(),
            if (fieldCount >= 57) decodeMasks(parts[56]) ?: return null else emptyList(), leak)
    }

    private fun encodeMasks(masks: List<LocalAdjustment>): String =
        if (masks.isEmpty()) "-" else masks.joinToString(";") { a ->
            val geometry = when (val m = a.mask) {
                is LocalMask.Radial -> listOf("R", m.centerX, m.centerY, m.radiusX, m.radiusY, m.feather, m.inverted)
                is LocalMask.Linear -> listOf("L", m.startX, m.startY, m.endX, m.endY, m.inverted)
            }
            (geometry + listOf(a.exposure, a.contrast, a.saturation)).joinToString(":")
        }

    private fun decodeMasks(encoded: String): List<LocalAdjustment>? {
        if (encoded == "-") return emptyList()
        val entries = encoded.split(';')
        if (entries.size > 8) return null
        return entries.map { entry ->
            val p = entry.split(':')
            try {
                fun n(i: Int) = p[i].toFloat()
                val mask = when {
                    p.size == 10 && p[0] == "R" -> LocalMask.Radial(n(1), n(2), n(3), n(4), n(5), p[6].toBooleanStrict())
                    p.size == 9 && p[0] == "L" -> LocalMask.Linear(n(1), n(2), n(3), n(4), p[5].toBooleanStrict())
                    else -> return null
                }
                LocalAdjustment(mask, n(p.size - 3), n(p.size - 2), n(p.size - 1))
            } catch (_: IllegalArgumentException) {
                return null
            }
        }
    }

    const val MaxEncodedSize = 65_536
}
