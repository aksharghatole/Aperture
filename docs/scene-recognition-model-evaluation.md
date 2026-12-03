# Offline scene recognition model evaluation

## Decision

Do not bundle the currently evaluated Places365 candidate yet. It is a genuine scene classifier, but its measured footprint and hardware evidence do not meet Aperture's Android 10+ budget.

## Candidate reviewed

- Model: [Places365-ResNet18-LiteRT](https://huggingface.co/litert-community/Places365-ResNet18-LiteRT/tree/84c7567db15cf832bbeae925a0e53ddc3df9008a)
- Task: 365 Places365 scene categories (not ImageNet object labels).
- Model card license: MIT; it identifies [CSAILVision/places365](https://github.com/CSAILVision/places365) as the upstream model and license.
- Asset: `places_fp16.tflite`, 22,775,088 bytes at the reviewed revision.
- Runtime/API: LiteRT `CompiledModel`; the card's Android GPU timing is from a Pixel 8a and its CPU memory/latency measurement is from a Raspberry Pi 5, not an Android 10 device.
- Published CPU measurement: 138 MB peak memory and 34 ms median on Raspberry Pi 5. The card's very low GPU measurements use newer devices and do not establish support or latency on Android 10 hardware.

The model is semantically relevant and offline, but it is too large to adopt without measuring peak memory, cold-start time, CPU latency, and GPU fallback on representative Android 10 hardware. The model card's license is useful provenance, but the packaged model's upstream conversion and redistribution chain also needs to be pinned and reviewed before inclusion.

## Current behavior and safeguards

The shipped analyzer remains deliberately narrow: frontal-face evidence comes from Android's local face detector, and dim-light evidence comes from measured preview luma. The native detector's confidence now travels with face readings and the Portrait suggestion is rejected if that confidence is absent, invalid, or below the detector's single-face/group threshold. Luma heuristics are not scene recognition. Suggestions require three fresh, consistent samples and explicit photographer confirmation; there are no landscape, architecture, food, macro, street, action, pet, backlight, or document labels yet.

## Requirements for the next candidate

1. Prefer a smaller scene-trained model, or a measured quantized variant with a documented, redistributable training and conversion chain.
2. Pin the model bytes and label map; record model, runtime, and asset licenses in the repository.
3. Benchmark cold start, steady-state latency, and peak memory on Android 10 CPU, plus GPU where available. Keep inference off the UI thread and stop it when the camera screen is not visible.
4. Emit a scene label only when model confidence and the margin over competing labels pass thresholds on repeated fresh frames. Otherwise return no scene suggestion. Keep brightness and other sensor heuristics in separate evidence paths.
5. Add positive, negative, and ambiguous image fixtures and lifecycle cancellation instrumentation before exposing new scene modes.
