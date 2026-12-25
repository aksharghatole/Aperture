# Subject-aware motion guidance

## Model candidate

Aperture's optional subject detector uses MediaPipe EfficientDet-Lite0 INT8:

- Artifact: `efficientdet_lite0_int8.tflite`
- Size: 4,602,795 bytes
- SHA-256: `0720bf247bd76e6594ea28fa9c6f7c5242be774818997dbbeffc4da460c723bb`
- Input: 320 × 320 RGB
- Labels: COCO object categories embedded in TFLite metadata
- Weight license declared by the LiteRT Community model card: Apache-2.0
- Model storage: Google MediaPipe model registry; the download task verifies the byte hash before packaging.
- Runtime: MediaPipe Tasks Vision 0.10.35 (pre-LiteRT-v2), compatible with the repository's Kotlin 2.0 toolchain. The Tasks Android path supports API 24+; Aperture minSdk is 29.
- The opt-in dependency graph overrides the older transitive Guava and protobuf-javalite versions with Android Guava 33.8.0 and protobuf-javalite 4.27.5 to address known advisories in the published 0.10.35 dependency tree.

References:
- [Model card and artifact metadata](https://huggingface.co/litert-community/MediaPipe-ObjectDetector-EfficientDet-Lite0)
- [Google MediaPipe Object Detector Android API](https://developers.google.com/edge/mediapipe/solutions/vision/object_detector)
- [MediaPipe Android setup and minimum SDK](https://developers.google.com/edge/mediapipe/solutions/setup_android)
- [EfficientDet-Lite model comparison](https://developers.google.com/edge/litert/libraries/modify/object_detection)

The model card identifies 80 COCO classes (90 label slots) and the 320 × 320 input. Google Model Maker's published comparison reports 37 ms for Lite0 on a Pixel 4 CPU using four threads. This is a reference result, not an Aperture measurement or a low-end Android 10 guarantee. The dataset imagery is not packaged with Aperture; model-weight licensing and dataset image rights are separate questions.

## Build and rollout

The model, its MediaPipe runtime and adapter are opt-in so normal APK builds do not pay their download, native-library, or model-size cost.

```sh
./gradlew assembleDebug -PincludeSubjectDetectorModel=true
./gradlew connectedDebugAndroidTest -PincludeSubjectDetectorModel=true
```

The Gradle task downloads the Google-hosted artifact only for opted-in builds and verifies both exact size and SHA-256 before packaging. The model remains disabled in normal builds until real-device performance, memory, battery and thermal measurements justify rollout.

## Live pipeline

1. CameraX provides YUV_420_888 frames. Aperture copies the cropped, upright, front-camera-corrected frame into a 320 × 320 RGB bitmap with aspect-preserving letterboxing before the ImageProxy is closed.
2. A single background executor owns the MediaPipe VIDEO-mode detector. It accepts at most one inference every 500 ms and never queues old frames behind newer ones.
3. The detector returns labels, scores and bounding boxes. Boxes are mapped back from the letterboxed model input to normalized viewfinder coordinates.
4. The tracker follows one salient, motion-relevant detection using category agreement and bounding-box IoU. It requires confidence ≥0.62, normalized box area ≥0.003, distinct fresh samples, and a maximum 900 ms gap. Movement is measured cumulatively from a stable box anchor and requires two consecutive intervals beyond 2.5% normalized center displacement or a 12% logarithmic box-scale change, so alternating box jitter cannot qualify. A broad frame-wide change (at least 50% of preview samples changed with sufficient residual) resets tracking even when the IMU reports steady.
5. Subject-motion evidence is emitted only while the phone's gyroscope and linear-acceleration tracker reports STEADY. Unknown, stale, lost, low-confidence or unsteady evidence produces no subject-motion claim.
6. The live advisor can suggest a faster shutter starting point (1/500 s for people and common animals/vehicles; 1/1000 s for selected fast-action classes). In Pro, it proposes an ISO/shutter pair only when the active lens advertises a compatible range and ISO can compensate for the shorter exposure. The photographer must apply it explicitly.

The 1/500 s and 1/1000 s values are conservative coaching starting points, not a measured estimate of actual subject velocity. Aperture does not claim optical tracking, perfect camera-motion compensation, or guaranteed motion-freezing. This feature does not trigger automatic capture.

## Current validation

- Unit tests cover steady-phone gating, repeated movement, stale readings, low-confidence detections, lost associations, duplicate timestamps and static categories.
- The regular Android workflow tests the default build without the detector dependency.
- The opt-in Android build verifies the model checksum and compiles the MediaPipe adapter.
- A separate API 29 emulator instrumentation test loads the actual INT8 model and runs one offline inference.
- Physical-device benchmarking and representative photo-sequence validation are still required before default enablement.
