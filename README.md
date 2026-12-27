# AlwaysOn Island

A lightweight Android app that renders a persistent, iOS Dynamic Island-style black pill over your phone's punch-hole camera—even when no music or Live Alerts are running in the background.

Built specifically with OnePlus / OxygenOS users in mind, though it works on any Android device with a centered punch-hole camera.

## Features
- Draws a permanent rounded black pill over the front camera cutout using `SYSTEM_ALERT_WINDOW`.
- Runs inside a lightweight foreground service so Android keeps it visible.
- Simple one-tap enable/disable controls.

## Project Structure
```text
AlwaysOnIsland/
├── app/
│   ├── src/main/
│   │   ├── java/com/example/alwaysonisland/
│   │   │   ├── MainActivity.kt
│   │   │   └── IslandService.kt
│   │   ├── res/values/
│   │   │   ├── strings.xml
│   │   │   └── themes.xml
│   │   └── AndroidManifest.xml
│   ├── build.gradle.kts
│   └── proguard-rules.pro
├── build.gradle.kts
├── gradle.properties
├── settings.gradle.kts
├── .gitignore
└── README.md
```

## How to Build & Run
1. Extract this repository and open the folder in **Android Studio**.
2. Wait for Gradle to sync (if prompted, let Android Studio generate the Gradle Wrapper files automatically).
3. Connect your Android phone via USB with **USB Debugging** enabled.
4. Click **Run** to build and install the app.
5. Open **AlwaysOn Island**, tap **Enable Always-On Island**, grant the **Display over other apps** permission, and tap the button again.

## OnePlus / OxygenOS Tip
To prevent OxygenOS from killing the overlay in the background:
- Go to **Settings → Apps → App management → AlwaysOn Island → Battery usage** and allow **Background activity**.

## Customization
Open `app/src/main/java/com/example/alwaysonisland/IslandService.kt` and tweak:
- `widthPx` (default `105 * density`)
- `heightPx` (default `32 * density`)
- `yOffsetPx` (default `8 * density`)

to align the pill precisely with your device's camera cutout.
# dynamic-island
