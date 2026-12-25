# Aperture

**A camera that helps you make better photographs—not just take more of them.**

Aperture is an offline-first Android photography app built around one idea: make thoughtful photography easier for everyday people. It combines an intelligent camera assistant, practical shooting guidance, creative looks, and a non-destructive darkroom in one place.

Instead of hiding every decision behind a filter, Aperture reads the live preview, explains what it can reliably infer, and helps you make the next useful adjustment. Automatic behavior is bounded by evidence and the capabilities reported by the active camera. When confidence is low or a device does not expose a control, Aperture falls back rather than pretending it knows.

> **Status:** Active development. Features are evolving, and camera behavior must still be verified across physical devices and lenses.

## What makes Aperture different

- **Photography-first assistance:** guidance is based on the scene, light, framing, focus, and device motion—not a one-size-fits-all preset.
- **Evidence before automation:** automatic suggestions require fresh, stable readings. Unsupported or uncertain conclusions are withheld.
- **You stay in control:** Intelligent Auto, Guided, and Pro provide different levels of intervention. Manual choices take precedence where expected.
- **Offline by design:** preview analysis, scene evidence, editing, and library workflows are designed to run on-device.
- **Reversible editing:** edits are stored as recipes so you can review, change, undo, and export without replacing the original capture.
- **Real-device discipline:** reported camera capabilities are not treated as proof that a physical lens behaves correctly. Hardware-specific behavior remains a validation task.

## Camera assistant

Aperture separates the way you want the camera to help from the kind of photograph you are trying to make.

### Operating modes

| Mode | How it works |
| --- | --- |
| **Intelligent Auto** | Uses fresh preview evidence for bounded exposure assistance and supported automatic framing. |
| **Guided** | Presents evidence-based suggestions and waits for you to apply them. |
| **Pro** | Exposes controls reported by the active lens, including supported ISO, shutter, white-balance, focus, and exposure options. |

The active lens determines which controls are available. Aperture keeps native camera autofocus and auto-exposure behavior where manual control is unavailable, and invalidates stale requests when the camera session or operating mode changes.

### Shooting modes

Choose a framing target for the photograph you want to make:

- **Portrait** — face-aware framing for an individual or a small group.
- **Landscape** — a wider composition and level guidance.
- **Street** — general-purpose framing while scene evidence is inconclusive.
- **Architecture** — framing and alignment for built environments.
- **Food** — a closer subject-oriented composition.
- **Macro** — close-detail framing.
- **Night** — low-light framing and steadiness guidance.

The available automatic scene selection is deliberately narrower than the full list of shooting modes. At present, stable face evidence can support Portrait framing and sustained low-light evidence can support Night framing; other modes can be selected manually. Broader semantic scene recognition is a roadmap item, not a claim that every scene is already recognized.

### Composition and capture tools

- Composition grids, center guidance, horizon/level feedback, and a manual subject marker.
- Tap-to-focus feedback and capability-aware camera controls.
- Optional spoken and haptic framing cues.
- Flash, torch, zoom, timers, and volume-key shutter where supported.
- Pro exposure suggestions based on preview brightness and phone steadiness.
- Optional one-shot steady capture after successful focus and fresh framing evidence. Subject motion is not yet reliably measured.
- Still HDR through a CameraX HDR extension when the active camera reports support.

## Learn while you shoot

Aperture includes a shooting coach for seven photography modes. Its guidance is intended to be practical: improve the framing, notice the light, keep the phone steady, or try a more useful camera setting.

The assistant distinguishes measurements from interpretation. Preview brightness is not a RAW clipping measurement; phone movement is not the same as subject movement; and an image statistic is not proof that a face, object, or scene has been understood. When evidence is insufficient, guidance should be withheld.

## Reference photography

Use a photo from Aperture Library or Android's photo picker as a visual reference.

- Align the reference over the live viewfinder.
- Adjust opacity, position, scale, and rotation manually.
- Let offline image matching suggest a bounded alignment when local image details support it.
- Apply a modest perspective correction only when separate image regions support the match.
- Compare corresponding areas for broad brightness and color-balance differences when geometry is reliable.

The reference is an alignment aid: it is never included in the captured photograph.

## Darkroom and creative tools

Aperture's Darkroom keeps the original photo and stores edits as reversible settings.

### Everyday adjustments

- Exposure, shadows, highlights, contrast, saturation, warmth, tint, and vignette.
- Crop, rotation, and framing changes.
- RGB curves and color-channel controls.
- HSL adjustments across eight color bands.
- Radial and linear local masks with touch positioning.
- Manual denoise and sharpening, with warnings about texture loss and halos.

### Creative looks

Choose a film look while shooting, then refine the result in Darkroom. AnalogLab recipes can be saved, renamed, applied, and deleted. Effects include deterministic film grain, bloom, halation, and light leaks.

### Export

- Export edited images as sRGB JPEGs.
- Choose output dimensions and JPEG quality.
- Export individual photos or batches.
- Preview planned output dimensions and receive a smaller-size option when the estimated memory budget is exceeded.
- Keep the original file and saved edit history in the local library.

Exports bake orientation, crop, and rotation into the rendered pixels. Source EXIF metadata is not copied into exported JPEGs; this avoids silently carrying GPS and device identifiers into a shared image. The original remains in the library with its source metadata.

## Library, film rolls, and backup

The local Library supports browsing, sorting, favorites, image import, and saved Darkroom edits. Aperture also includes virtual film rolls:

- Start a 12-, 24-, or 36-frame roll with a selected capture look.
- Browse numbered frames and preview a contact sheet.
- Export a roll as JPEGs.
- Back up and restore roll metadata with checksums and conflict-aware restore behavior.

The app includes local library archive workflows for original image bytes and saved edit histories. Backup checksums detect accidental corruption; they do not establish authenticity.

## Camera diagnostics

Use **More → Diagnostics → Start camera check** to inspect the current device's camera and sensor capabilities. The check can exercise preview startup, scene analysis, autofocus where available, and temporary JPEG capture.

The report includes device, Android, app, camera, and sensor information. Copy or share the text report when reporting a device-specific problem. Temporary test captures are discarded after the check.

## Platform and technical overview

| Area | Current approach |
| --- | --- |
| Platform | Android 10+ (minimum SDK 29) |
| Language | Kotlin |
| UI | Jetpack Compose and Material 3 |
| Camera | CameraX with Camera2 interop where supported |
| Image workflow | On-device decoding, reversible edit recipes, rendered JPEG export |
| Scene evidence | Bounded preview analysis and native face detection; broader offline scene-model integration is in progress |
| Build | Gradle, JDK 17, Android SDK Platform 35 |
| CI | GitHub Actions build and test workflows |

The project favors small, testable policies around evidence freshness, confidence, camera capabilities, lifecycle changes, and export memory. A feature should not apply a camera setting merely because a control exists in the UI: the active device must report the capability, the request must still be current, and the result should be checked where the API permits it.

## Build and run

### Requirements

- JDK 17 or 21
- Android SDK Platform 35
- Android Build Tools 35.0.0
- Android Studio or a configured Android SDK command-line environment

Set `ANDROID_HOME` to your SDK directory, or create a local `local.properties` file with the SDK path.

### Build and test

From the repository root:

```sh
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleDebug
```

Or run the complete local verification sequence:

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
```

Install the debug APK on a connected device:

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

For connected instrumentation tests:

```sh
./gradlew connectedDebugAndroidTest
```

GitHub Actions runs the repository's configured checks and publishes a debug APK artifact for testing. See [Actions](https://github.com/aksharghatole/Aperture/actions).

### Release builds

Signed release APKs use a persistent Android signing key supplied through repository Actions secrets. A version tag triggers the release workflow, which verifies and publishes the APK and its SHA-256 checksum. Read [README-REFERENCE.md](README-REFERENCE.md#installing-and-updating-release-apks) before configuring signing or distributing release builds. Never commit a keystore or signing credentials.

## Device testing matters

Emulator tests cover application logic, UI semantics, and repeatable image workflows. They cannot prove that every manufacturer's camera driver behaves consistently.

Before treating a camera feature as verified, test it on the physical front and rear lenses. Important checks include:

- Preview-to-capture exposure, focus, color, and orientation consistency.
- Autofocus and metering behavior, including missing or partial capability support.
- Flash and torch operation.
- ISO, shutter, white balance, and focus readback on supported lenses.
- Sensor units, calibration, noise, and steadiness thresholds.
- HDR quality, latency, and interruption recovery.
- Large-image export memory use and JPEG output.
- TalkBack, switch access, keyboard navigation, and large font scaling.

A device report from **More → Diagnostics** is useful when comparing behavior across phones. See the [device verification guide](README-REFERENCE.md#device-verification) for detailed test procedures and known limits.

## Roadmap

Aperture is being developed toward a camera that can understand more scenes, make better capture decisions, and teach useful photographic habits without taking control away from the photographer.

Current roadmap themes:

1. **Reliable camera foundation** — validate controls and capture consistency across real devices.
2. **Offline scene intelligence** — add a compact, redistributable on-device model with calibrated confidence and safe fallbacks.
3. **Subject-aware capture** — improve understanding of subjects, light, framing, and motion without confusing camera movement with subject movement.
4. **Intelligent coaching** — combine scene, composition, exposure, and focus evidence into stable, actionable guidance.
5. **Natural image enhancement** — make conservative, reversible improvements and explain what changed.
6. **Reference and learning tools** — expand reliable visual comparisons and feedback.

See [ROADMAP.md](ROADMAP.md) for implementation priorities and the [open issues](https://github.com/aksharghatole/Aperture/issues) for tracked work. Roadmap items are goals, not promises of features already shipped.

## Contributing and reporting issues

Bug reports are most useful when they include:

- Phone model and Android version.
- Aperture version and whether the issue occurs on the front camera, rear camera, or both.
- Exact steps to reproduce and what you expected versus what happened.
- Whether the issue is repeatable.
- A diagnostics text report when camera or sensor behavior is involved (remove any information you do not want to share).

For feature proposals, describe the photography problem first, the situation in which it occurs, and what evidence would make the suggestion trustworthy. Prefer a small, testable change over a broad feature that claims more certainty than the camera can provide.

- [Report a bug or request a feature](https://github.com/aksharghatole/Aperture/issues/new/choose)
- [Browse open issues](https://github.com/aksharghatole/Aperture/issues)
- [View the project roadmap](ROADMAP.md)

## Project documentation

- [Detailed usage, export behavior, and device verification](README-REFERENCE.md)
- [Development roadmap and implementation checklist](ROADMAP.md)
- [Scene-recognition model evaluation](docs/scene-recognition-model-evaluation.md)
- [GitHub Actions workflows](.github/workflows/)

---

Aperture is an evolving photography project. The goal is not to automate every creative decision; it is to make good decisions easier, explainable, and available to more people.
