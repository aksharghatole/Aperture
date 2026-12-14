# Aperture development

- Build from the existing checkout. Run `./gradlew testDebugUnitTest lintDebug assembleDebug` before closing a milestone.
- Use Kotlin, Jetpack Compose, CameraX, and Android 10+ APIs. Keep the camera, imaging, storage, and UI code separated.
- Keep the default workflow offline. Gate every camera capability and compose guidance on observed evidence. Keep camera transforms and displayed coordinates aligned.
- Preserve original images. Test full-resolution exports and track known device restrictions in the README.
- Add regression tests for image math and guidance. Check actual preview, capture, import, and export on an Android device when available.
- Update ROADMAP.md and CHANGELOG.md as milestones change.

## Product direction and execution

- Aperture is an intelligent offline camera for ordinary people to take professional-looking photographs automatically, with real-time coaching that teaches photography. Intelligent Auto is the default; Guided teaches and Pro preserves manual control.
- Prioritize reliable capture, scene/subject/light/motion understanding, shared evidence-based decisions, automatic settings, concise coaching and natural reversible enhancement over niche features.
- Each development run: inspect open PRs and CI, finish eligible work, then implement the highest-priority unblocked roadmap item or existing issue. Reuse existing code; research only as needed to deliver working improvements. Keep roughly 5–10 actionable issues rather than a speculative backlog.
- Prefer substantive code and regression tests over documentation-only work. Do not repeatedly poll pending CI when independent work is available. Merge only after required checks pass; report actual changes and remaining blockers. Physical-device validation must never be claimed from emulator tests; record blockers and continue independent work.
- Share scene evidence across auto settings and coaching; require confidence, freshness, capability checks, stable recommendations and graceful fallback. Keep coaching nonintrusive, understandable and optional. Preserve originals and user control. Measure latency, memory and battery impact where practical.
