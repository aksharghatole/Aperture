package com.aperture.photo.camera

import android.content.Context
import java.io.FileInputStream
import java.nio.channels.FileChannel

/** Loads the packaged model and its matching ordered labels without network access. */
internal object Places365ModelAssets {
    fun createRunner(context: Context): Places365LiteRtRunner {
        val labels = context.assets.open(SceneModelRollout.Places365LabelsAssetName)
            .bufferedReader().use { it.readLines().filter(String::isNotBlank) }
        require(labels.size == SceneModelRollout.Places365ClassCount) {
            "Places365 label asset must contain exactly 365 classes."
        }
        val modelBuffer = context.assets.openFd(SceneModelRollout.Places365AssetName).use { asset ->
            FileInputStream(asset.fileDescriptor).channel.use { channel ->
                channel.map(FileChannel.MapMode.READ_ONLY, asset.startOffset, asset.length)
            }
        }
        return Places365LiteRtRunner(modelBuffer, labels)
    }
}
