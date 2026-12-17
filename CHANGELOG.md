# Changelog

## Unreleased

- Prevent the opt-in steady shutter from firing on missing, conflicting, or ambiguous preview-motion evidence. Three fresh, aligned frames must provide quiet measured preview change; this is not a subject-motion diagnosis.

- Add selective HSL color editing, radial and linear local masks, and adjustable light leaks with saved edit history and JPEG rendering.
- Add virtual film rolls with 12/24/36-frame capacities, capture membership, gallery filtering, numbered contact sheets and memory-aware JPEG export.
- Include film roll metadata in checksummed library backups, preserving existing rolls and importing restored rolls as archives.
- Refine Pro guidance for high ISO, slow Night exposures, motion evidence and exhausted exposure compensation.

## 0.3.29

- Add a live shot check under Pro settings. Sustained preview readings can suggest a small exposure adjustment. Measured phone movement at a slow shutter can prompt you to brace the phone or try a supported faster shutter and ISO pair. Tap the suggestion to apply it.

## 0.3.28

- Add camera-reported ISO, shutter-speed, white-balance preset, and focus-distance controls in Pro mode. Check live and still capture metadata and restore automatic settings after a failed request.
- Add a Pro shooting guide with observed preview settings, a handheld shutter starting point, and a supported shutter and ISO pair when the preview provides enough evidence.

## 0.3.27

- Add **Auto scene** in Intelligent Auto. Use stable frontal-face evidence for Portrait and sustained dim previews for Night. Fall back to Street for general framing, and tap any shooting mode to take over manually.

## 0.3.26

- Intelligent Auto keeps checking the light for a supported exposure correction and starts a new check after a saved capture. Its automatic corrections target a fixed offset from native exposure.
- Add optional **Auto edit** for Intelligent Auto captures. Save small tonal adjustments as an undoable Darkroom edit and show a review shortcut after the photo is saved.

## 0.3.25

- Add adjustable **Bloom** and **Halation** in Darkroom. Both use the same highlight diffusion in previews, saved AnalogLab recipes, and JPEG exports, with bounded working memory.

## 0.3.24

- Choose a reference directly from the Aperture Library, including its saved Darkroom crop, rotation, and look. See the current reference in its settings.
- Keep Library import and Darkroom enhancement, export, and sharing within reach on narrow screens. Open sorting, backup, and photo details from **More**.

## 0.3.23

- Check camera focus and exposure metering support independently of preview startup. Require the active lens to report the autofocus mode used for tap focus. Diagnostics reflects the active lens's support before you run a focus test.

## 0.3.22

- Add on-device camera diagnostics in **More → Diagnostics**. Check live preview, scene readings, center autofocus, and a temporary JPEG, then copy or share a text report with lens and capability details.

## 0.3.21

- Correct small perspective differences in a reference overlay when the correction improves a strong match across multiple areas, including patches held back from fitting. Remove the correction from **Reference** to keep the position, scale, and rotation alone.

## 0.3.20

- Compare brightness and warm or cool color in matched areas of a reference photo with the Clean camera preview. Show a cue when several matching areas agree.

## 0.3.19

- Match small rotations of the reference overlay along with position and scale. Adjust the overlay angle manually with the Rotation slider or a two-finger twist.

## 0.3.18

- Match a reference overlay to nearby position and scale in the viewfinder using offline grayscale comparisons. Keep manual alignment available when the scene lacks detail or has more than one plausible match.

## 0.3.17

- Add a cancellable one-second countdown to the opt-in auto shutter. Recheck framing, phone steadiness, and recent tap focus before capture.

## 0.3.16

- Offer HDR still capture on cameras that report the manufacturer HDR extension. Restore standard capture if HDR fails to start and discard interrupted HDR shots.

## 0.3.15

- Add manual, reversible Darkroom sharpening with local-range halo protection and a warning about noise and unrecoverable detail.

## 0.3.14

- Add a manual, non-destructive edge-aware denoise control with scanline-bounded processing and memory estimates; preview warns that fine texture can soften.

## 0.3.13

- Give Darkroom curve sliders spoken labels and current-value announcements, with keyboard/semantics progress regression coverage.

## 0.3.12

- Add an adjustable tint control and an optional, reversible green/magenta correction when distributed low-chroma source pixels support it; preserve prior edit histories and withhold uncertain estimates.

## 0.3.11

- Add an optional, reversible warmth correction to Auto Enhance when distributed low-chroma source pixels support it; show uncertainty and do not adjust ambiguous or strongly colored images.

## 0.3.10

- Gate the opt-in one-shot auto capture on three fresh aligned framing samples, successful tap autofocus, and current motion-sensor evidence; cancel on stale sensor readings. Subject motion is not measured.

## 0.3.9
- Preserve native face-detector confidence through scene analysis and require valid confidence above the existing single-face or group threshold before offering Portrait mode.
- Evaluate a Places365 scene classifier and document why its 22.8 MB model asset and lack of Android 10 measurements make it unsuitable for bundling yet.

## 0.3.8

- Gate focus, zoom, flash/torch and exposure controls on the active lens capability snapshot. Invalidate pending control callbacks on camera mode changes and expire preview evidence after 800 ms so stale samples cannot authorize exposure guidance.

## 0.3.7

- Add persisted Natural, Cinematic, Action, Detail, Portrait, Night, and Analog intentions with reversible film recipes, explicit shooting-mode suggestions, capability-gated exposure guidance, and stable offline evidence for Portrait and Night. Unsupported physical controls remain under native camera automation.

## 0.3.6

- Offer a direct post-capture route to the reversible Auto Enhance preview in Darkroom, with explicit Apply or Cancel and no automatic change to the original.

## 0.3.5

- Show CameraX exposure and zoom ranges plus Camera2-reported manual-sensor and white-balance metadata in Pro mode, clearly labeling manual sensor and white-balance options as hardware metadata while controls remain automatic.

## 0.3.4

- Invalidate pending camera callbacks on pause, ignore delayed scene and exposure telemetry while backgrounded, and turn off torch when the camera screen backgrounds.

## 0.3.3

- Enforce camera exposure request policy again at the CameraSession boundary, invalidate pending exposure callbacks on operating-mode changes, and distinguish lens-rebind resets from photographer requests.

## 0.3.1

- Add a persisted Intelligent Auto, Guided, and Pro camera operating mode. Intelligent Auto is the default for new installs, preserves native camera 3A, and can make one bounded exposure correction from stable preview evidence; Guided waits for confirmation and Pro selects supported exposure compensation.
- Report observed analysis, exposure, focus/metering, flash, and zoom support for the active lens, and limit the Pro summary to controls that lens exposes.

## 0.3.2

- Gate exposure requests by the active operating mode and request source so Auto evidence, Guided confirmation, Pro controls, and the return-to-Auto reset cannot authorize each other's changes.

## Previous Unreleased
- Added library shot comparison for 2–6 selected photos, with original previews, tonal measurements and a candidate only when coarse layouts match and extreme tones clearly improve. No automatic deletion or changes.

- Adapted camera shutter actions to narrow layouts and exposed stable, throttled screen-reader framing hints without duplicating app voice cues.

- Added user-initiated offline library backup and restore with integrity checks, bounded staging, and non-overwriting duplicate handling.

- Added Auto Enhance in the Darkroom: conservative exposure, contrast, shadow and highlight suggestions with adjustable strength, before/after preview and undo. The original remains unchanged.

- Added a Darkroom photo review dialog for the displayed before/edited preview, with shadow, highlight, color-channel, tonal-range and coarse-detail observations. Review is offline, read-only, and does not claim to diagnose blur or noise.

- Added live preview ISO and shutter-speed information when available, with shooting-mode-specific starting points and advice about lighting, noise and motion. CameraX automatic exposure remains unchanged.

- Added optional scene-mode suggestions for detected frontal faces and sustained dim lighting; require repeated fresh evidence and explicit confirmation before switching modes.

- Added a motion-sensor steadiness indicator and optional one-shot steady shutter using fresh gyroscope and linear acceleration readings. Subject motion is not measured; ordinary capture remains available without sensors.

- Added a seven-mode shooting coach with practical lighting, framing and technique advice, fresh preview observations, explicit eye/marker focus actions and a still-scene timer shortcut.

- Added Guided, Auto and Manual exposure assistance. Guided recommends small supported exposure adjustments; Auto applies at most one correction per explicit activation and avoids mixed lighting and deliberate night scenes.

- Keep the camera shutter outside scrollable settings, offer center focus without gestures, expose labeled Darkroom sliders and scroll compact editor layouts; separate Library and Darkroom headers from their action rows.

- Added adjustable edge/corner crop handles, ratio locking, freeform sizing, labeled position and size sliders, and original-pixel dimensions.

- Add a version-tagged GitHub Release workflow for testing and publishing persistently signed APKs.
- Configure release signing through repository Actions secrets without storing private signing material in the source tree.
- Added export size presets, custom long-edge limits, quality controls and post-crop dimensions in single and batch JPEG exports.

- Added reusable named AnalogLab presets for Darkroom looks; applying one is undoable and preserves crop and rotation.
- Added an approximate group framing box and aim cues in Portrait mode for stable detections of two to four frontal faces.

- Added deterministic, resolution-relative film grain with intensity and size controls; saved edits remain compatible with earlier history formats.

- Retained reference overlays through rotation and Library navigation, with manual drag, pinch, sliders, and alignment reset.
- Scaled export workspace estimates for small images so they can export with less available heap.

- Added camera exposure compensation in EV steps when supported by the active lens, with reset and failure feedback.
- Added an opt-in live camera luma histogram and sampled-preview shadow/highlight estimates, capability-gated on frame analysis.
- Added optional spoken and haptic composition cues that use fresh, consistent preview evidence.
- Added capability-gated tap autofocus with a positioned progress/result reticle and stale request cancellation.
- Added an optional cancellable 3- or 10-second shutter countdown with snapshotted film/camera settings and haptic ticks.
- Added capability-gated still flash Off/Auto/On and torch modes; torch is disabled on camera rebind and shutdown.
- Added pinch-to-zoom and accessible zoom presets limited to each camera's observed range.
- Added an optional RGB channel histogram with per-channel near-black and near-white estimates and accessible text summaries.
- Added a Darkroom Before toggle that keeps the current crop and rotation and shows the capture look for comparison.
- Added zoom and pan for inspecting the Darkroom preview, with a shared position across Before and After.
- Added import-date and EXIF capture-date sorting options to the library.
- Added durable local favorites with an All/Favorites library filter and Darkroom toggle.
- Added multi-photo imports with progress, a stop control, per-file outcomes, and limits for low storage and oversized inputs.
- Cached recent library thumbnails, moved photo listing off the UI thread, and preserved scroll position across navigation.
- Added persistent camera guide choices for automatic, thirds, center, diagonal, golden-ratio, and off overlays.
- Added explicit composition targets and a manual subject marker separate from tap focus.
- Added a Darkroom photo information panel with original pixel dimensions, format, file size and date, and available EXIF capture details.
- Added an opt-in volume-key shutter shortcut, disabled by default and active only while the camera can capture.
- Reject recognized animations on import and fill transparent pixels with white for JPEG export.
- Normalize embedded color profiles to sRGB and document orientation and source metadata handling for JPEG exports.
- Retain capture outcomes, single exports, and batch progress across Activity recreation.
- Check export memory before decoding and offer an explicit smaller JPEG when needed.
- Recover stale Aperture temporary files, orphan edit files, and verified unfinished exports.
- Added regression fixtures for cropped, rotated, and mirrored camera luma sampling.
- Added Master RGB and individual red, green, and blue curves with live previews.
- Clear frame-analysis guidance after invalid frames or 800 ms without a fresh reading.
- Rebind all CameraX use cases on display rotation, including same-size 180° changes, and measure roll in display coordinates.
- Added a confirmed Delete action in Darkroom that removes a photo and its saved edit history from the local library.
- Added Library batch export for selected photos with full-resolution output and saved edits.
- Added non-destructive crop presets with drag positioning and full-resolution export.
- Added a live Darkroom luminance histogram with near-black and near-white percentages.
- Added a Save edits action that restores a photo’s undo and redo history when reopened.
- Preserve unreadable Darkroom edit files and offer original export or confirmed replacement.
- Prompt before leaving unsaved Darkroom edits and associate save and share status with the edits that were actually saved or exported.
- Show saved Darkroom edits in Library thumbnails and use the original framing if the edit file fails to load.
- Added Darkroom undo and redo for film selection, adjustments, rotation, and reset. A slider gesture creates one history step.

## 0.3.0

- Added offline frontal face framing in Portrait mode, with confidence and stability checks before showing aim cues.

## 0.2.0

- Added seven shooting modes with framing, level, and lighting guidance.
- Stabilized directional cues by requiring consecutive detail measurements.
- Added a manual reference-photo overlay with adjustable opacity.

## 0.1.0

- Added a native CameraX viewfinder with tap-to-focus, lens switching, JPEG capture, and camera capability handling.
- Added real-time level, brightness, and framing cues.
- Added five live film looks, a local photo library with import, and a non-destructive darkroom with full-resolution JPEG export.
- Added composition tests and GitHub Actions APK builds.
