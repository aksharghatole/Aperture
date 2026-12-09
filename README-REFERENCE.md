# Aperture

[Build and install](#build-and-install) · [Camera and darkroom](#camera-and-darkroom) · [Image format policy](#imported-images-and-jpeg-transparency) · [Device verification](#device-verification) · [Actions](https://github.com/aksharghatole/Aperture/actions)

Aperture is an offline photography app for Android 10 and newer. It includes a CameraX viewfinder, composition and level guidance, live film looks, an on-device library, and a basic darkroom.

## Build and install

Use JDK 17 or 21, Android SDK Platform 35, and Build Tools 35.0.0. Set `ANDROID_HOME` to the SDK path or create an Android Studio `local.properties` file.

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

GitHub Actions runs the build checks and uploads an installable debug APK. With a device or emulator connected, run `./gradlew connectedDebugAndroidTest` to verify that a full-resolution export preserves the original. Subsequent milestones are in [ROADMAP.md](ROADMAP.md).

## Installing and updating release APKs

The debug APK from Actions is for testing. A release APK keeps the package name `com.aperture.photo` and must be signed with the same private Android signing key for every update. The `Release APK` workflow builds and publishes a signed APK and SHA-256 checksum to GitHub Releases when a version tag is pushed. Increase `versionCode`, update `versionName`, and make the tag match it (for example, `v0.3.1`) for every release. The workflow tests and verifies the APK signature before publication.

Before the first release, create a long-lived upload key in a secure location and configure these four repository Actions secrets: `APK_SIGNING_KEYSTORE_BASE64` (the base64-encoded keystore file), `APK_SIGNING_STORE_PASSWORD`, `APK_SIGNING_KEY_ALIAS`, and `APK_SIGNING_KEY_PASSWORD`. For example, create the key with `keytool -genkeypair -keystore aperture-release.jks -alias aperture -keyalg RSA -keysize 2048 -validity 10000`, then encode the file with `base64 -w 0 < aperture-release.jks` and save its output as the keystore secret. Store the passwords directly as Actions secrets. Keep a secure offline backup of the keystore and passwords; never commit them or replace the key after distributing an APK. Losing the key prevents Android from installing future releases over the existing app.

Once the secrets are set, push the matching tag to publish: `git tag v0.3.1 && git push origin v0.3.1`. Users can install that APK over an existing Aperture installation signed with the same key. Android may require allowing APK installation from the browser or file manager used to download it. GitHub Releases provides a stable download page, but sideloaded APKs do not update automatically; automatic installs require distributing Aperture through Google Play (or another managed app store).

## Camera and darkroom

1. Open Aperture and enable the camera. New installs start in **Intelligent Auto**; choose **Guided** to review and apply suggestions yourself, or **Pro** to control supported exposure compensation. Your camera mode is saved. Native CameraX exposure, focus, and white balance stay automatic unless Aperture has a verified supported control.
2. Select Portrait, Landscape, Street, Architecture, Food, Macro, or Night. These scene modes set a framing target or level tolerance and stay separate from the Auto / Guided / Pro operating mode.
3. Intelligent Auto keeps native camera 3A enabled and may apply one bounded exposure-compensation correction after three stable preview readings. It starts a new light check after capture. Use **Recheck light** to start another check before a shot. Guided shows the same evidence and asks you to tap **Try** to apply it. Pro provides the active lens’s available controls and can suggest a handheld ISO and shutter pair from the measured preview.
4. Tap the preview to focus, choose a film look, and take a photo. Flip is available on devices with both front and rear cameras.
5. Open Library, select a capture, or import an image. Darkroom adjusts exposure, shadows, highlights, contrast, saturation, warmth, vignette, and rotation.
6. Export a full-resolution JPEG to `Pictures/Aperture`. The captured or imported original stays in the app library. Darkroom keeps up to 40 edit states for undo and redo. Use **Save edits** to restore that history when reopening the photo. Toggle **Histogram** to see the edited preview’s luminance distribution and sampled near-black and near-white percentages. Use **Crop** to resize an edge or corner, or drag inside to move the frame. Choose Freeform to edit width and height independently, or select a ratio to lock it. Labeled width/height or size and horizontal/vertical position sliders provide an alternative to dragging. The dialog shows the original-pixel crop dimensions; **Reset full photo** restores the full frame. **Apply** commits one undoable crop. Open **Curves** to map black, midtone, and white levels for RGB or an individual channel. If saved edits cannot be opened, Darkroom preserves the edit file and offers an original export. Darkroom asks before leaving an unsaved edit history. Returning to Library shows the saved version of each photo.
7. To export several photos, tap **Select** in Library, pick the photos, and tap **Export**. Batch export uses each photo’s saved edits. Failed and unprocessed photos stay selected for retry.

Use **Reference** to pick an image and adjust its opacity, scale, and position. Choose **Align in viewfinder** to drag or pinch the overlay over the live preview. Tap **Done** to resume normal focus and zoom gestures. The overlay and its settings persist through rotation and trips to Library during the camera session. Captures contain only the camera image.

Open **Presets** in Darkroom to save the current film, color, tone, curves, vignette, and grain as a named look. Apply a saved look to another photo as one undoable edit; crop and rotation are never copied. Rename or delete up to 50 named presets separately from photos and saved edit histories. Presets remain on-device across restarts. If the preset index is damaged or unreadable, Aperture preserves it and offers Retry instead of overwriting it.

In Darkroom, toggle **Before** to compare the current edits with the original tones or the film look chosen at capture. Both views use the current crop and rotation. Saving and exporting use the current edits in either view.

Pinch, double-tap, or use the zoom buttons to inspect a photo in Darkroom. Drag to pan while zoomed. **Fit** restores the full edited frame. Before and After share the same inspection position. Changing the crop or rotation returns to Fit. Inspection magnifies the preview, which is decoded at up to 1,400 pixels on its longest edge. Export uses the original photo.

Portrait mode uses Android’s offline frontal face detector. A single face shows an eye marker after two consistent readings. Groups of two to four confidently detected faces show an approximate framing box after three consistent readings. Profiles, small faces, overlaps, partial faces, and groups at the frame edge can be missed or withheld. Use the upper guide and check that everyone is visible.

The camera assistant uses frame luminance, a heuristic for concentrated image detail, and available gravity or accelerometer readings. Directional cues describe where to aim the camera within the frame. Performance and capture resolution depend on the device. If camera analysis stalls or returns an invalid frame, Aperture drops its scene cues and keeps manual guides available.

Open **Target** in the camera guide controls to choose Auto, Center, or one of the four thirds intersections. Auto uses the current shooting mode and available scene estimates. **Mark subject manually** lets you tap to draw a fixed viewfinder box. The box stays at that screen position while you compose. Clear or move it from the same menu. A camera rebind, zoom change, or leaving the camera clears the box. Regular taps still focus the camera.

**Steadiness** estimates whether the phone is moving using both its gyroscope and linear-acceleration sensor. **Steady shot** explicitly arms just one photo when the timer is off and the camera is ready. It requires at least 900 ms of fresh low-motion readings after arming and times out after 10 seconds. The shutter, Back, camera-setting changes that affect the shot, and leaving the viewfinder cancel the request. If either sensor is missing or stops reporting, Aperture cannot establish steadiness; use the ordinary shutter. This does not detect subject movement, focus accuracy, or guarantee a sharp photo.

## Library backup and restore

Aperture stores original photos and their saved edit histories in private app storage. Uninstalling the app or losing the device can remove the only copy. In Library, select **More → Backup & restore → Create backup** and choose a destination in the Android document picker. Store that file somewhere safe, preferably separate from your phone. **Restore** opens an Aperture archive and adds its original photos and saved undo/redo histories. Existing filenames or their sidecars are skipped, including when there is a newer local edit.

The versioned `.aperture-backup` archive is uncompressed and not encrypted; use a location you trust. It preserves original bytes (including their metadata) and bounded raw edit sidecars, including unsupported edit versions. It does not include favorites, custom presets, or unsaved editor changes. Automatic cloud backup remains disabled; the user's selected document provider determines where the archive is saved.

Aperture verifies the archive's SHA-256 checksum, all record names and lengths, and supported still images in private staging before installing any photos. Restore requires enough free local storage for staging the whole archive plus a 16 MiB reserve. Limits are 10,000 photos, 256 MiB per original, 12,288 bytes per edit sidecar, and 16 GiB of payload. A corrupt or incomplete archive is rejected without replacing existing files. If the app process is interrupted during installation, already installed photos remain intact; retrying skips existing names. Incomplete staging is cleaned on startup. Discard an incomplete backup file if writing to the document provider fails. The checksum detects corruption, not authenticity.

## Imported images and JPEG transparency

Use **Import** in Library to pick up to 50 images at a time. A single successful import opens in Darkroom. For a batch, Library shows the result for each processed file. **Stop** finishes the current file and skips the rest. Imports copy up to 256 MiB per file and keep a free storage reserve.

Aperture uses Android’s image decoder for still photos, including JPEG, PNG, and WebP. It rejects animations the decoder recognizes, such as animated GIF and WebP. Extract a still frame before importing one. Imports preserve the source file bytes. JPEG exports use a white background in transparent areas, including batch exports.

## JPEG export policy

Tap **Export** in Darkroom or after selecting photos in Library. Full resolution and JPEG quality 96 remain the defaults. Choose 2,048 px, 1,024 px, or a custom long edge (1–32,768 px) and quality from 1 to 100. The dialog shows each planned output’s dimensions after crop and rotation; smaller originals are never enlarged. JPEG file size depends on the image and is not known until encoding. Batch settings apply to each saved edit. If the chosen size exceeds the memory budget, Darkroom offers a strictly smaller long edge without changing the requested quality; batch failures stay selected for a retry.

Exports are new sRGB JPEGs. Aperture converts embedded source profiles to sRGB before applying edits, then writes the crop and rotation into the pixels. Source EXIF orientation is applied when decoding. The exported JPEG carries no copied capture date, camera settings, camera identifiers, GPS coordinates, orientation, or source dimensions. Aperture keeps the original bytes and metadata in its local library.

Library keeps recently rendered thumbnails in a bounded memory cache and restores the scroll position when you return from Darkroom or the camera. For library performance checks, the Android test suite measures listing and sampled viewport loads with 100, 1,000, and 5,000 synthetic local photos. Its timings cover the thumbnail workload. UI frame pacing depends on the device.

## Device verification

| Target | Recorded verification | Limits |
| --- | --- | --- |
| Android 10 x86_64 emulator in GitHub Actions | Instrumentation and Android build checks pass. | Covers policy, Compose controls, and photo workflows; does not establish real AF/AE regions, flash/torch behavior, or preview-to-capture consistency. |
| realme RMX3563, Android 14 (API 34), Aperture 0.3.22 | Front and rear preview, scene analysis, and temporary JPEG capture passed. CameraX returned success for rear center autofocus on a repeat run. Reference matching aligned one test scene. | Rear focus availability varied across runs. Front center autofocus and the HDR extension were unconfirmed. Flash firing, subject motion, and preview-to-capture agreement still need device checks. |

Pro controls use CameraX’s Camera2 request options for preview and still capture. Available controls depend on the active lens’s request keys, result keys, and ranges. ISO and shutter work as a pair, with a one-second ceiling for the live viewfinder. Turn flash and torch off to use manual exposure. Use **Restore automatic controls** before enabling HDR. Switching lenses, leaving Pro, or backgrounding the camera restores native settings. Preview confirmation and still capture confirmation are displayed separately. Test these requests and their readback on each physical lens before treating the hardware as verified.

Use **Cues** in the viewfinder controls to enable spoken or haptic composition guidance. Both start off. Spoken cues use an installed offline English voice. Haptic cues follow system touch feedback settings. Aim uses one tick, level uses two, and lighting uses a click. Stable cues pause while using a manual subject marker, setting up a shot, or leaving the camera.

For steady shutter verification, hold the device still and confirm precisely one capture after arming. Move the phone before the hold completes and verify that it waits; continue moving until timeout. Arm again, tap focus or change zoom, switch lenses, press the shutter or Back, and background the app: confirm no delayed capture. On a device missing either motion sensor, check that steady shutter is unavailable and normal capture still works. Motion thresholds and real-world sharpness require physical-device calibration.

When touch exploration is enabled and Aperture’s own spoken cues are not active, the camera exposes only stable framing cues as polite screen-reader announcements. The visual hint can still update immediately. Announcements use the same fresh-sample stability and cooldown gate as voice and haptics; they are suppressed during capture, timers, steady shutter, manual marking and camera dialogs.

For cue verification, enable each option and hold a scene with a clear aim or level correction. Confirm that changing the framing or backgrounding Aperture stops speech, and that the visual hint stays available with cues off or without an offline voice or vibration motor. Check with airplane mode enabled.

For group portraits, frame two to four people in Portrait mode with the rear and front cameras. Check that the box follows the visible group in portrait and landscape, and that the direction agrees with the mirrored preview. Have someone turn away, move into the frame edge, or step out. Check that the box disappears until the detector has enough consistent readings. Verify the single face marker with one person.

For accessibility verification, enable TalkBack and 200% font scaling, then test the camera in portrait, landscape and narrow multi-window mode. Check that Photos/Library, shutter (including cancellation), Flip and focus-center remain reachable, that the exposure slider announces its EV value, and that stable framing cues do not chatter or duplicate the app’s own voice. Repeat with switch access or keyboard traversal and without available scene analysis. Confirm Darkroom crop, edit, export, and navigation at the same font scale. Emulator tests verify narrow shutter-panel touch targets and cue semantics, but actual assistive-service speech and device focus order still require manual verification.

For a device smoke test, grant and deny camera permission, verify every film look and a capture in the preview, inspect it in Library, change the edit settings, and confirm the exported JPEG in system photos. Test switching lenses where supported and confirm that flat or low-detail scenes suppress unsupported guidance.

For backup: save a crop and an undo/redo history, create a backup with the Android document picker, and restore it after deleting only the test photos. Check the original capture look and saved edit history, repeat the restore, and confirm an existing edit is not overwritten. Try a damaged backup and a low-storage device; verify the existing library stays intact.

For crop: try every edge and corner, Freeform and a locked ratio, the position and size sliders, and Reset. Try a small photo and an extreme aspect ratio; check that minimum size and image boundaries are respected. Rotate after applying, save, reopen, undo/redo, and compare the preview with the exported JPEG. Verify the labeled sliders with TalkBack or keyboard/switch navigation.

For export settings: check full-resolution, 1,024 px, a custom size, and low/high quality on rotated and cropped originals. Export a batch with mixed aspect ratios and verify the displayed output dimensions, including an image smaller than the chosen limit. Verify that originals and histories are unchanged.

For presets: save a look from a cropped photo, close and reopen the app, apply it to a different rotated/cropped photo, and check Undo/Redo. Rename and delete the preset, then confirm the saved photo edits and original are unchanged.

For reference alignment:

- Select a reference with recognizable edges, adjust its opacity, and drag and pinch it in the viewfinder. Exit alignment and confirm that tap focus and camera pinch zoom respond again.
- Rotate to landscape and back, then open Library and return. Check that the chosen image, opacity, and relative alignment are retained.
- With the overlay visible, take a photo and export it from Darkroom. Check that both images contain only the captured scene. Reset the alignment, then remove the reference and verify that it stays cleared after navigating to Library and back.

Aperture checks for interrupted work on startup. It removes its recognized temporary files and orphan edit files after 24 hours. It also checks for old pending JPEG exports in Pictures/Aperture and only removes rows with verified app ownership and pending status.

CameraX refreshes preview, analysis, and capture when the display rotates, even if the viewfinder keeps the same dimensions. Camera luma fixtures cover the four rotations, front-camera mirroring, and cropped, padded camera buffers. Preview, tap-to-focus, and capture alignment still need verification on physical cameras across those rotations.

Darkroom checks export dimensions before allocating full-resolution buffers. If the estimated memory exceeds the available budget, it offers a smaller JPEG and waits for confirmation. Batch export keeps photos that exceed the budget selected so you can retry with a smaller size. At 12, 48, and 108 megapixels, the uncropped buffer estimate is about 153, 565, and 1,252 MiB respectively, including a 16 MiB allowance. These are estimates. Actual peak memory still needs measurement on a constrained Android device.

Captures and exports report their results after activity recreation. Aperture blocks navigation during a capture or a single export. In a batch, **Stop** or Back lets the current photo finish and leaves the rest selected. Camera interruptions can cancel an in-flight capture. A terminated app process uses the startup recovery rules described above.


Darkroom grain is generated locally with a fixed-seed deterministic pattern. Its intensity defaults to zero, and grain size is scaled to the rendered image dimensions so preview and full-resolution exports keep the same grain character. Saved edit history written by this version uses a new versioned format and older versions load with grain disabled.
