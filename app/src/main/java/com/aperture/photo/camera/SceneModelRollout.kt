package com.aperture.photo.camera

/**
 * Model rollout controls. Semantic inference stays opt-in until the pinned model asset,
 * image preprocessing contract, and representative Android-device benchmarks ship together.
 */
internal object SceneModelRollout {
    const val Places365AssetName = "places_fp16.tflite"
    const val Places365LabelsAssetName = "places365_categories.txt"
    const val Places365InputSize = 224
    const val Places365ClassCount = 365

    // Keep false until the actual model and matching ordered labels are packaged and verified.
    const val Places365Enabled = false

    // MobileCLIP2 is a separate image/text encoder experiment, not a drop-in classifier.
    const val MobileClipEnabled = false
}
