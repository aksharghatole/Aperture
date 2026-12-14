package com.aperture.photo.library

import android.util.AtomicFile
import com.aperture.photo.imaging.Film
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Separate metadata file; never modifies captured photos. */
internal class VirtualFilmRollStore(file: File) {
    private val atomic = AtomicFile(file)

    @Synchronized fun load(): List<VirtualFilmRoll> {
        if (!atomic.baseFile.exists() && !File(atomic.baseFile.path + ".bak").exists()) return emptyList()
        return decode(atomic.readFully())
    }

    fun decode(bytes: ByteArray): List<VirtualFilmRoll> {
        require(bytes.size <= LibraryBackup.MaxMetadataBytes)
        val root = JSONObject(bytes.toString(Charsets.UTF_8))
        require(root.getInt("version") == 1)
        val rows = root.getJSONArray("rolls")
        val rolls = List(rows.length()) { i ->
            val row = rows.getJSONObject(i)
            val photos = row.getJSONArray("photos")
            VirtualFilmRoll(row.getString("id"), row.getString("name"),
                Film.valueOf(row.getString("film")), row.getInt("capacity"),
                List(photos.length()) { photos.getString(it) }, row.getBoolean("closed"))
        }
        require(rolls.map { it.id }.distinct().size == rolls.size)
        return rolls
    }

    fun encode(rolls: List<VirtualFilmRoll>): ByteArray {
        require(rolls.map { it.id }.distinct().size == rolls.size)
        val rows = JSONArray()
        for (roll in rolls) {
            rows.put(JSONObject().put("id", roll.id).put("name", roll.name)
                .put("film", roll.film.name).put("capacity", roll.capacity)
                .put("photos", JSONArray(roll.photoIds)).put("closed", roll.closed))
        }
        return JSONObject().put("version", 1).put("rolls", rows).toString().toByteArray(Charsets.UTF_8)
    }

    @Synchronized fun save(rolls: List<VirtualFilmRoll>) {
        val bytes = encode(rolls)
        val stream = atomic.startWrite()
        try {
            stream.write(bytes)
            atomic.finishWrite(stream)
        } catch (failure: Exception) {
            atomic.failWrite(stream)
            throw failure
        }
    }
}
