# Aperture

Aperture is an offline photography app for Android. Choose Intelligent Auto, Guided, or Pro camera assistance, use film looks while shooting, then make reversible edits in the on-device darkroom. After a shot, open a suggested Auto Enhance preview directly from the camera and choose whether to apply it.

In **Intelligent Auto**, Aperture automatically checks the light for a supported exposure correction and checks again after each capture. Turn on **Auto edit** beneath **Camera mode** to save an undoable tonal adjustment with each eligible photo. Use **Review auto edit** to open it in Darkroom, then use **Before** to compare it with the capture look.

Choose **Auto scene** in the shooting-mode row to let Intelligent Auto select Portrait framing from stable face evidence or Night framing from sustained low light. Street supplies general framing while the app waits for evidence. Tap any named shooting mode to take over manually.

Select **Pro** to see the active lens’s reported controls. On supported lenses you can lock the preview’s ISO and shutter, try a faster handheld starting point, choose a white-balance preset, or set focus distance. The **Pro settings** panel checks preview confirmation and shows reported settings confirmation for the last capture. Manual exposure uses the reported sensor range up to one second to keep the viewfinder responsive.

While you frame a shot in **Pro**, the settings panel can flag repeated near-white highlights, a dark preview, or phone movement at a slow shutter speed. Tap a suggested exposure or shutter and ISO pair to apply it. The light check uses sampled preview brightness and the steadiness hint uses phone sensors.

- Choose Natural, Cinematic, Action, Detail, Portrait, Night, or Analog creative intention. Portrait and Night suggestions wait for stable offline scene evidence; unsupported controls remain automatic.
- Frame a shot with composition and level guides, guided exposure, optional scene-mode suggestions and a shooting coach for seven photography modes.
- Browse your photos and adjust color, crop, curves, and more.
- Keep the original and export an edited JPEG when you’re ready.

Darkroom’s **Bloom** spreads a neutral glow around bright areas. **Halation** adds a tighter warm fringe. Adjust either effect in the edit tools, save it in an AnalogLab preset, or export it in the finished JPEG.

Camera controls are gated by the active lens's reported capabilities. Physical lens behavior, preview-to-capture agreement, and manufacturer-specific differences still need verification on actual devices.

Open **Reference → Choose from Aperture Library** to use a saved Aperture photo, including its saved Darkroom edits. **Choose from device** opens Android’s photo picker. The **Reference** panel shows the currently selected photo.

To match a reference setup, choose **Reference → Align in viewfinder → Match overlay** while pointing at the same scene. Aperture compares local grayscale detail offline and can adjust the overlay’s position, scale, and rotation within 10° in either direction. Drag, pinch, and twist to align manually, or use the sliders in **Reference**. Captures contain the camera image only.

A strong match can also correct small differences in perspective when details across the image support the correction. Use **Remove perspective correction** in **Reference** to keep the other alignment settings.

After a strong match with the **Clean** look, Aperture can also tell you whether corresponding areas in the camera preview look brighter, darker, warmer, or cooler than the reference. These comparisons describe image appearance and leave camera settings to you.

After successful tap focus, **Auto capture** can arm one shot on cameras with preview analysis and supported motion sensors. Keep the phone still and framing aligned through the one-second countdown. Tap the shutter or press Back to cancel. Camera steadiness comes from phone sensors. Subject motion remains unmeasured.

The **HDR capture** switch appears when the active camera reports a CameraX HDR extension. It uses the device manufacturer's still-photo processing and saves a JPEG. Live scene analysis, automatic capture, and manual camera controls pause until standard capture resumes. Switching lenses returns to standard capture. HDR image quality and latency depend on the device and still need physical-device testing.


### Advanced Darkroom and virtual film rolls

Use **HSL** to adjust hue, saturation and lightness for eight color bands. **Masks** supports radial and linear local exposure, contrast and saturation, with geometry controls and optional touch positioning. **Light leak** adds adjustable edge warmth. Edits are reversible and included in JPEG exports.

Open the camera film roll controls to start a 12, 24 or 36-frame roll with a fixed capture film. Browse rolls in Library, preview numbered contact sheets and export them as JPEGs. Export resolution adapts to estimated available memory. Library backups include roll metadata; restored rolls are archived and conflicting rolls are skipped. Physical camera and low-memory device validation remain open.

### Check your phone's camera

Open **More → Diagnostics → Start camera check** and aim at a well-lit subject with visible detail. Once the preview starts, try **Test center autofocus** if available and **Take test photo**. Aperture checks that the temporary JPEG decodes and discards it after the check. Use **Copy report** or **Share text report** to send results. To check the other camera, copy the current report first, then choose **Switch camera and start new checks**. The report contains your phone model, Android and app versions, and camera and sensor results.

### Build it

You’ll need JDK 17 or 21 and Android SDK Platform 35. Build and check the app with:

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
```

GitHub Actions also builds a debug APK for testing. Versioned, signed APK releases can be published from GitHub Releases; see the [release setup](README-REFERENCE.md#installing-and-updating-release-apks). See [Actions](https://github.com/aksharghatole/Aperture/actions), the [roadmap](ROADMAP.md), or the [project reference](README-REFERENCE.md) for more detail.
