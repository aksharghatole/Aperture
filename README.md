# Aperture

Aperture is an Android camera app I'm building to help people take better photos.

The idea is simple: the camera should do more than capture a picture. It should help you notice the light, improve your framing, keep the shot steady, and learn a little about photography along the way.

## What it can do

- **Intelligent Auto, Guided and Pro** camera modes.
- Shooting modes for portraits, landscapes, street, architecture, food, macro and night photography.
- Composition guides, level indicators, focus feedback and shooting tips.
- Film looks while shooting.
- A built-in Darkroom for editing photos with curves, HSL, masks, crop and other adjustments.
- Reference-photo alignment to help recreate a composition.
- Local photo library, virtual film rolls and backup tools.
- Camera diagnostics to help test how the app works on different phones.

Aperture works offline for its camera analysis and editing features. Edits are reversible, and your original photos are kept.

## Still a work in progress

I'm building this in the open, so not everything is finished. Automatic scene recognition is still limited, and camera features can behave differently from one phone to another. I want to test things properly rather than claim they work everywhere.

The bigger goal is to make Aperture feel like a helpful photography companion: understand more scenes, make smarter capture suggestions, and give useful feedback without taking creative control away from you.

## Build it

You'll need JDK 17 or 21 and Android SDK Platform 35.

```sh
./gradlew assembleDebug
```

Run the tests with:

```sh
./gradlew testDebugUnitTest
./gradlew lintDebug
```

## Get involved

Found a bug or have an idea? [Open an issue](https://github.com/aksharghatole/Aperture/issues).

For more detail, see the [project roadmap](ROADMAP.md) and [development notes](README-REFERENCE.md).

---

Built with Kotlin, Jetpack Compose and CameraX.
