# Aperture

Aperture is an offline photography app for Android. Choose Intelligent Auto, Guided, or Pro camera assistance, use film looks while shooting, then make reversible edits in the on-device darkroom. After a shot, open a suggested Auto Enhance preview directly from the camera and choose whether to apply it.

- Choose Natural, Cinematic, Action, Detail, Portrait, Night, or Analog creative intention. Portrait and Night suggestions wait for stable offline scene evidence; unsupported controls remain automatic.
- Frame a shot with composition and level guides, guided exposure, optional scene-mode suggestions and a shooting coach for seven photography modes.
- Browse your photos and adjust color, crop, curves, and more.
- Keep the original and export an edited JPEG when you’re ready.

Camera controls are gated by the active lens's reported capabilities. Physical lens behavior, preview-to-capture agreement, and manufacturer-specific differences still need verification on actual devices.

### Build it

You’ll need JDK 17 or 21 and Android SDK Platform 35. Build and check the app with:

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
```

GitHub Actions also builds a debug APK for testing. Versioned, signed APK releases can be published from GitHub Releases; see the [release setup](README-REFERENCE.md#installing-and-updating-release-apks). See [Actions](https://github.com/aksharghatole/Aperture/actions), the [roadmap](ROADMAP.md), or the [project reference](README-REFERENCE.md) for more detail.
