# Roadmap

## Current implementation priorities

Build an intelligent camera that helps beginners take professional-looking photos automatically and learn through optional coaching. Use the existing backlog below as implementation context, not a requirement to complete every historical idea.

1. Reliable capture and physical-device validation; continue independent software work when hardware is unavailable (#114, #115).
2. Expand offline scene and subject recognition with confidence and fallback (#113).
3. Unify existing scene, lighting, composition and motion evidence for automatic settings and coaching; avoid unnecessary rewrites.
4. Improve subject-aware lighting, exposure and actionable, stable coaching.
5. Add validated subject-motion analysis and capture assistance (#116).
6. Improve natural, reversible scene-aware enhancement and post-capture feedback.
7. Extend reference photography and learning feedback (#112).

Performance, accessibility, privacy and regression tests apply throughout. RAW and niche editing features are secondary unless they directly improve automatic image quality. Keep planning lightweight and implement the next unblocked improvement.

- [x] Add CameraX exposure compensation with capability-gated controls.
- [x] Add capability-gated pinch zoom and supported zoom presets.
- [x] Add switchable composition guides independent of shooting mode.
- [x] Let photographers choose a framing target and place a manual subject marker.
- [x] Add locally stored photo favorites and a favorites-only library filter.
- [x] Add optional per-channel RGB histograms and clipping estimates.
- [x] Add a read-only photo information panel in Darkroom.
- [x] Add library sorting by import or known capture date with explicit fallback.
- [x] Add an opt-in volume-key shutter while the camera is ready.
- [x] Add an opt-in live camera luma histogram and preview-only shadow/highlight warnings.
- [x] Add capability-gated tap autofocus feedback with an accessible viewfinder reticle.
- [x] Add off, 3-second, and 10-second shutter timers with cancellation and optional haptic ticks.
- [x] Add flash Off/Auto/On and continuous torch controls when supported by the active camera.
- [x] Add a version-tagged GitHub Release workflow for signed APK releases and in-place sideloaded updates.
- [x] Add on-device preview, scene analysis, autofocus, and JPEG checks with a shareable text report.

Camera exposure diagnostics use a fixed 32-bin histogram over the existing 40×40 luma sample at the analyzer's bounded ~5 fps cadence. Thresholds use sampled 8-bit preview luma: deep shadows at or below 8, bright pixels at or above 247, and a warning when at least 5% of samples meet either threshold. These estimates are not RAW sensor clipping measurements.

## 0.1 · Camera and darkroom foundations

- CameraX preview, tap-to-focus, lens switching, JPEG capture, and permission/error handling.
- Thirds, center, and level guides using luminance, concentrated detail, and device orientation.
- Live film color rendering and vignettes, local library, image import, basic editing, and full-resolution JPEG export.
- Gradle verification, GitHub Actions APK artifacts, and device smoke testing.

## 0.2 · Shooting modes and reference overlay

- Seven shooting modes with scene-specific framing, tilt, and low-light thresholds.
- Directional guidance requires consecutive detail measurements.
- Pick a reference photo and adjust opacity, position, and scale. Keep the overlay through rotation and Library navigation.

## 0.3 · Portrait face framing

- Guide groups of two to four confidently detected frontal faces after three consistent readings.

- Guide one confidently detected frontal face toward the upper portrait guide using the device’s offline face detector.

## Camera assistant

- [x] Add a persisted Intelligent Auto / Guided / Pro operating-mode foundation; default new installs to Intelligent Auto and map it onto the existing capability-gated exposure controller.
- [x] Report observed analysis, exposure, focus/metering, flash, and zoom support for the active lens, and limit the Pro summary to controls that lens exposes.
- [x] Authorize exposure requests by their source: armed Intelligent Auto evidence, a Guided confirmation, a Pro adjustment, or the reset into Intelligent Auto.
- [x] Enforce exposure authorization in the CameraSession layer and invalidate stale requests when the operating mode changes.
- [x] Invalidate pending focus, exposure, and flash results when the camera screen pauses; suppress delayed scene/settings callbacks while backgrounded.
- [x] Show observed exposure/zoom ranges and Camera2 manual-sensor/white-balance metadata without presenting those hardware capabilities as active manual controls.
- [x] Offer a post-capture shortcut to a reversible Auto Enhance preview for the newly saved photo.
- [x] Refresh Intelligent Auto exposure checks after capture and offer an opt-in, evidence-based automatic Darkroom edit for the new photo.
- [x] Add opt-in automatic Portrait and Night framing using fresh face or lighting evidence, with Street fallback and a manual override.
- [x] Add persisted creative intentions with reversible film recipes, capability-gated exposure advice, stable evidence for Portrait and Night, explicit framing suggestions, and stale-request cancellation on switches ([#111](https://github.com/aksharghatole/Aperture/issues/111)).
- [x] Cache active-lens camera capabilities and gate supported controls at the session boundary; invalidate outstanding control callbacks on mode/lifecycle/rebind changes and expire scene evidence after 800 ms. Physical camera verification remains open in [#114](https://github.com/aksharghatole/Aperture/issues/114).
- [x] Probe autofocus and exposure metering support without waiting for viewfinder coordinates.
- Complete physical-device validation for native 3A, focus/metering, flash/torch, and preview-to-capture consistency ([#114](https://github.com/aksharghatole/Aperture/issues/114)).
- [x] Evaluate a scene-trained Places365 candidate and document why its 22.8 MB asset and non-Android-10 benchmark are not sufficient for adoption ([evaluation](docs/scene-recognition-model-evaluation.md)).
- [x] Preserve native face-detector confidence in scene readings and reject Portrait suggestions without valid threshold-passing confidence.
- Expand offline scene recognition with an Android 10-budgeted, redistributable model, confidence and fallback behavior ([#113](https://github.com/aksharghatole/Aperture/issues/113)).
- Measure subject motion only where temporal evidence and device performance support it; add opt-in, one-shot auto capture with cancellation and timeout ([#116](https://github.com/aksharghatole/Aperture/issues/116)).
- [x] Gate the opt-in one-shot capture on three fresh, aligned framing samples, successful tap autofocus, and continuing gyroscope/linear-acceleration steadiness; subject motion remains unavailable ([#116](https://github.com/aksharghatole/Aperture/issues/116)).
- [x] Require measured quiet preview changes (both residual and changed-pixel fraction) at the framing gate and session shutter boundary; missing, conflicting, or invalid evidence clears the gate. This is not subject-motion recognition ([#116](https://github.com/aksharghatole/Aperture/issues/116)).
- [x] Add an accessible one-second auto shutter countdown. Recheck the selected framing target and phone steadiness through the countdown, then verify the latest preview and tap focus at the camera boundary ([#116](https://github.com/aksharghatole/Aperture/issues/116)).
- Validate HDR image quality, latency, and interrupted captures on supported physical devices. Consider app-managed bracketing after measuring camera support and memory use ([#115](https://github.com/aksharghatole/Aperture/issues/115)).
- [x] Offer reversible warmth and tint corrections from sufficiently numerous, spatially distributed low-chroma source samples; withhold them on low-support or colorful images and disclose that intentional casts can look similar ([#115](https://github.com/aksharghatole/Aperture/issues/115)).
- [x] Add manual edge-aware denoise as a reversible recipe edit, stream four scanlines, account for their memory, and disclose possible fine-texture softening; no automatic noise diagnosis ([#115](https://github.com/aksharghatole/Aperture/issues/115)).
- [x] Add manual local-contrast sharpening with nearby-channel bounds to limit halos, export memory accounting, and clear warnings that noise may increase and missing detail is not restored ([#115](https://github.com/aksharghatole/Aperture/issues/115)).
- [x] Offer opt-in still HDR through the CameraX extension when the active camera reports support. Restore standard capture if the extension fails to start ([#115](https://github.com/aksharghatole/Aperture/issues/115)).
- [x] Match a reference overlay's position and scale using bounded offline comparison of local grayscale patches. Show uncertainty and keep the manual overlay when evidence is weak ([#112](https://github.com/aksharghatole/Aperture/issues/112)).
- [x] Match small clockwise and counterclockwise rotation of the reference overlay. Offer a Rotation slider and twist gesture for manual alignment ([#112](https://github.com/aksharghatole/Aperture/issues/112)).
- [x] Compare brightness and red-to-blue balance in geometrically matching patches. Only report consistent differences with the Clean preview ([#112](https://github.com/aksharghatole/Aperture/issues/112)).
- [x] Correct modest perspective distortion in the reference overlay when held back patches and multiple image regions confirm an improved match ([#112](https://github.com/aksharghatole/Aperture/issues/112)).
- [x] Pick a reference directly from Aperture’s Library with its saved Darkroom settings and show the current reference in camera settings.
- Measure reference matching on supported phones and expand beyond broad brightness and warmth comparisons to lighting direction and color palettes where evidence supports them ([#112](https://github.com/aksharghatole/Aperture/issues/112)).

- Compare two to six selected original photo previews, with a conservative tonal preference only for similar sampled layouts. Subject expression, focus and artistic ranking remain manual judgments.

- Optional one-tap tonal enhancement with adjustable strength, before/after preview and a single undoable recipe commit. Source bytes, film look and crop are retained.

- Darkroom photo review: bounded rendered-preview tone and detail measurements with practical, non-destructive suggestions. Full-resolution blur/noise and composition assessment require separate validated evidence.

- [x] Add Camera2-backed ISO, shutter, white-balance presets, and manual focus where reported, with preview and capture readback and mode-specific starting points. Verify driver behavior on physical lenses ([#114](https://github.com/aksharghatole/Aperture/issues/114)).
- [x] Guide Pro exposure with three consecutive fresh preview readings and show a handheld shutter hint when the phone moves at a slow shutter speed. Keep suggested settings within the active lens’s range and require a tap before applying them.

- Optional offline scene-mode suggestions based on stable frontal face evidence or sustained dim preview. General food, architecture, landscape and macro recognition remains a separate model/evidence task.

- Motion-sensor steadiness indicator and opt-in one-shot steady shutter with a ten-second timeout. Calibrate thresholds on physical devices before expanding to framing-triggered capture.

- Shooting coach for all seven modes, with framing, light and technique lessons, fresh preview observations, optional focus/metering at detected eyes or a user marker, and a still-scene timer shortcut.

- Guided and opt-in one-shot Auto exposure assistance using stable preview luma and supported compensation. Next: calibrate on real scenes, add shooting-mode-specific lighting and focus coaching, and explore capability-gated shutter/ISO advice.

- Verify accessible camera and Darkroom controls on physical devices with TalkBack, switch access, landscape and 200% font scaling ([#35](https://github.com/aksharghatole/Aperture/issues/35)). Scroll layouts, labeled controls (including spoken RGB curve values), narrow shutter bar and stable screen-reader cue semantics have emulator coverage.
- [x] Wrap primary Library and Darkroom actions at narrow widths and large font sizes.

- Extend offline subject detection beyond single frontal faces and refine framing in other shooting modes.
- Validate lighting and background metrics against representative scenes. Gate distance or translation cues on evidence from calibrated depth or motion when supported.
- [x] Add optional spoken and haptic cues backed by stable preview evidence.

## AnalogLab

- [x] Save, apply, rename, and delete named local Darkroom recipes without copying crop or rotation.
- [x] Add adjustable bloom and halation through the shared Darkroom preview and JPEG export pipeline.
- Add light leaks and evaluate highlight diffusion performance for live camera previews.
- [x] Add deterministic, resolution-relative film grain with saved intensity and size controls.
- Add local virtual rolls and opt-in delayed development.

## PocketDarkroom

- Export sRGB JPEGs with orientation baked into the rendered pixels and source EXIF left in the original.
- Delete unwanted local photos and their saved Darkroom edit histories with confirmation.
- Undo and redo for Darkroom edits, with an option to save and reopen each photo’s edit history.
- Live luminance histogram for the edited preview.
- Before and after comparison with matching crop and rotation and the original capture look as the baseline.
- Darkroom preview inspection with pinch zoom, double tap, pan, and Fit.
- Master RGB and per-channel curves with black, midtone, and white points.
- [x] Resizable edge/corner crops with locked presets, freeform bounds, accessible sliders, and non-destructive export.
- Batch export for selected photos using each saved Darkroom edit.
- [x] Create and restore offline library archives containing original photo bytes and saved edit histories.
- [x] Choose a full-size or limited long edge and JPEG quality for single and batch exports.
- Import multiple photos with progress, per-file results, and storage limits.
- Cache recent thumbnails within a memory budget and restore the Library scroll position.

- Add perspective, HSL, and color grading.
- Add local adjustment masks. Manual sharpening and noise reduction are available as reversible recipe edits. Explore Camera2 RAW capability and DNG decode and export on supported hardware.
- Profile GPU processing, full-resolution memory use, and compatibility on Android 10+ devices.

## Advanced Darkroom and film rolls

- [x] Selective HSL, local radial/linear masks, touch positioning and light leaks with reversible history and export.
- [x] Virtual film roll capture, gallery archive, contact sheet preview and adaptive JPEG export.
- [x] Checksummed roll backup and conflict-aware restore with instrumentation coverage.
- [ ] Validate touch controls, camera film preview consistency and full roll export on physical devices.
- [ ] Detect per-lens RAW capability and compatible capture configurations before implementing DNG capture.
