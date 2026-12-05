# Now Playing Widget

A minimal, fully transparent Android home screen widget for currently playing audio with Material 3 Expressive controls.

![Playing widget preview](docs/preview-playing.png)

![Paused multi-app preview](docs/preview-paused.png)

## Features
- **Completely transparent & resizable**: Adapts across compact (art + play/pause), medium (hides previous), and full widths.
- **Multi-app paused mode**: Collapses to greyscale art button(s) when paused, showing up to 4 active media apps so you can tap any circle to resume that player.
- **Material 3 Expressive controls**: Prominent squircle Play/Pause button with tonal circular skip buttons, selectable between **Album Art** colors and **Material You** dynamic system colors.
- **App icon badges**: Displays the playing app's circular icon badge on the bottom-right rim of the album art.
- **Customizable appearance**: Sliders for text size (`75%`-`160%`), album art size (`70%`-`150%`), art shape (**Circle**, **Squircle**, **Cookie**, **Square**), and light/dark text contrast (**Auto**, **Light**, **Dark**), with a real-time **Live Preview**.
- **Widget-only settings**: No app drawer launcher icon; long-press the widget and tap **Settings** (or **Reconfigure**) to adjust preferences.

## Build & Setup
```bash
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

1. Add the **Now Playing** widget to your home screen.
2. Long-press the widget > **Settings** (or tap it on first run) and tap **Grant Access** to enable Notification access.
   - If Android 13+ blocks the toggle for a sideloaded APK, open **App Info** > 3-dot menu > **Allow restricted settings**, then enable Notification access.
