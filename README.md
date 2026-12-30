# PoseSense

Real-time on-device photography pose coach for Android, built with Kotlin 2.0, Jetpack Compose Material 3, CameraX, and Google ML Kit.

## Features
- Instant CameraX preview, back/front switching, flash, rule-of-thirds grid, and high-quality MediaStore capture to `Pictures/PoseSense`.
- ML Kit Pose Detection (`STREAM_MODE`), Object Detection (multiple objects + classification), and debounced Image Labeling (1500 ms, confidence > 0.65).
- 28-pose local catalog (`app/src/main/assets/poses.json`) spanning solo, sitting, walking, portrait, props, nature, couples, and groups.
- Sticky context-aware recommendations, vector silhouette overlay, opacity/mirror controls, live joint-angle alignment score, and emerald haptic lock-in feedback.

## Build
1. Open in Android Studio Ladybug (or newer) with JDK 17 and Android SDK 35.
2. Allow Gradle sync, then run the `app` configuration on a physical Android device (minSdk 26).

All inference and pose catalog matching run on-device; no photos leave the device.
