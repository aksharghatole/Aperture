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

## Runtime compatibility update (2026-12-25)

The runtime itself is no longer an Android-version blocker:

- Current LiteRT 2.x documentation lists Android API 24+ as the minimum, so the project's minSdk 29 is within the supported range.
- The recommended modern interface is the `CompiledModel` API. LiteRT 2.x supports CPU execution in the core package; GPU acceleration is an optional package/runtime capability and must be tested with CPU fallback.
- Two deployment choices exist: bundle the standalone LiteRT runtime, or use LiteRT from Google Play services. The latter can reduce APK size and receives runtime updates through Play services, but it introduces a Google Play services availability dependency. It should not be the only execution path if Aperture intends to support devices without GMS.
- These compatibility facts do not establish model performance on Android 10 hardware. The candidate still needs cold-start, sustained CPU latency, peak-memory, thermal, and GPU-fallback measurements on representative API 29 devices.

References:
- [LiteRT Android overview and minimum SDK](https://developers.google.com/edge/litert/overview)
- [LiteRT migration guide and CompiledModel CPU/GPU behavior](https://developers.google.com/edge/litert/migration)
- [LiteRT in Google Play services](https://developers.google.com/edge/litert/android/compiled_model_java)

### Revised evaluation order

1. Keep the current Places365 FP16 model unbundled until a representative low-end/API 29 benchmark exists.
2. Search for a genuinely smaller scene-trained model or reproducibly quantize the pinned Places365 source; verify top-k agreement and class-level accuracy on a held-out scene fixture set before comparing size.
3. Prototype the same model with standalone LiteRT CPU first. Add GPU as an optional acceleration path only after testing device compatibility and fallback behavior.
4. Treat Play-services LiteRT as an optional runtime distribution strategy, not a prerequisite for offline inference or the only supported runtime.

## Smaller-model survey (2026-12-25)

No ready-to-ship smaller scene classifier passed the current provenance and task-fit gates in this survey.

| Candidate | Evidence | Decision |
|---|---|---|
| Arm MobileNetV3-Small INT8 LiteRT | About 2.8 MB; BSD-3-Clause source checkpoint; mobile CPU target and published Android-device measurements. It is an ImageNet-1K object classifier, not Places scene recognition. | Useful backbone/size reference only. Do not map its object labels to scene modes. Fine-tuning would require a separately reviewed training pipeline and evaluation. |
| LiteRT Community MobileNetV3-Small | FP32 and weight-only INT8 LiteRT artifacts; static INT8 is explicitly unavailable because naive activation quantization caused severe accuracy loss. The model card says the original license information was missing. | Reject as a bundled candidate until license provenance is resolved; also ImageNet object classification, not scene classification. |
| IBM MAX Scene Classifier | Places365 ResNet18 scene classifier; model weights are identified as CC BY via upstream Places365, while the serving repository is Apache-2.0. The repository was archived in 2026 and its deployment guidance recommends 2 GB RAM / 2 CPUs. | Semantically correct task, but not a mobile-ready LiteRT artifact and unsuitable as-is for Aperture's low-end Android target. |
| Existing Places365 ResNet18 LiteRT FP16 | 22.8 MB; genuine 365-class scene classifier; Pixel 8a GPU verification only. | Keep as accuracy/semantic baseline, not default deployment. |

### Licensing and training-data caution

The official CSAILVision Places365 repository says its pretrained Places-CNN models are available under CC BY attribution, while the copyright of dataset images remains with their respective image owners. Do not assume that the code repository's MIT license grants unrestricted redistribution rights for training images or every converted artifact. Record model-weight provenance and required attribution separately from code and dataset permissions.

### Most credible next experiment

Fine-tune a compact, permissively licensed mobile backbone (MobileNetV3-Small is a candidate) on a legally usable, scene-labelled dataset, then export and validate a LiteRT CPU model. This is a research experiment, not an adopted model. Before training, verify the exact dataset image-use terms and whether redistribution of derived weights is permitted. Compare:
- model file size and cold-start / sustained CPU latency / peak memory on API 29 hardware;
- top-1 and top-5 scene accuracy on a held-out set, including Aperture's target classes and ambiguous frames;
- quantized-vs-float top-k agreement and per-class regressions;
- false scene suggestions under mixed indoor/outdoor, close-up food/object, portrait, document, and low-light conditions.

Do not infer scene labels from ImageNet object classes or accept a small file size as evidence of task suitability.
