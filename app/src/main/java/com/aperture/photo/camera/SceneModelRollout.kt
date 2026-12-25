package com.aperture.photo.camera

import com.aperture.photo.BuildConfig

/**
 * Model rollout controls. Semantic inference stays opt-in until the pinned model asset,
 * image preprocessing contract, and representative Android-device benchmarks ship together.
 */
internal object SceneModelRollout {
    const val Places365AssetName = "places_fp16.tflite"
    const val Places365LabelsAssetName = "places365_categories.txt"
    const val Places365InputSize = 224
    const val Places365ClassCount = 365

    // Enable only in builds invoked with -PincludePlaces365Model=true; Gradle pins and verifies bytes.
    const val Places365Enabled = BuildConfig.PLACES365_ENABLED

    // MobileCLIP2 is a separate image/text encoder experiment, not a drop-in classifier.
    const val MobileClipEnabled = false
}
