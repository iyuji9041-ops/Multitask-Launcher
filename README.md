# Multitask Launcher 🚀

> **High-Performance Freeform Floating Window Engine & Smart Edge Panel for Android**  
> Transform any Android app into a floating window, dock apps in split screen, and access your favorite apps instantly via an ultra-compact, customizable edge bar.

[![Android](https://img.shields.io/badge/Android-7.0%2B%20(API%2024%2B)-3DDC84?logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-1.9.22-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)
[![Size](https://img.shields.io/badge/Release%20APK-1.2%20MB-success)](https://github.com)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)

---

## 📸 Screenshots

<table>
  <tr>
    <td align="center"><b>Launcher Dashboard</b></td>
    <td align="center"><b>Ready Panel Apps</b></td>
    <td align="center"><b>Floating Edge Panel</b></td>
    <td align="center"><b>Multi-Floating Windows</b></td>
  </tr>
  <tr>
    <td align="center"><img src="screenshots/launcher-tab.jpg" width="200" alt="Launcher Dashboard"/></td>
    <td align="center"><img src="screenshots/apps-tab.jpg" width="200" alt="Ready Panel Apps"/></td>
    <td align="center"><img src="screenshots/floating-edge-panel.jpg" width="200" alt="Floating Edge Panel"/></td>
    <td align="center"><img src="screenshots/multi-floating-windows.jpg" width="200" alt="Multi-Floating Windows"/></td>
  </tr>
</table>

---

## ✨ Features

- **📱 Sleek Edge Bar Handle (Samsung Edge / Smart Edge Style):**  
  Replaces intrusive floating bubbles with an ultra-compact vertical glass bar docked flush against screen borders.
- **🔄 Transform Currently Open Apps:**  
  Instant 1-tap switching between **Fullscreen** and **Floating Freeform Windows**, or docked **Split-Screen**.
- **🎮 Full Game & Landscape Support:**  
  Active display rotation monitoring via `DisplayManager.DisplayListener`. Works flawlessly in immersive fullscreen games without getting hidden or pushed into the center of the display. Supports display cutouts (notches / punch-holes) via `LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS`.
- **📐 Universal Corner & Edge Docking:**  
  Drag and dock the handle anywhere:
  - Top-Left or Top-Right corners
  - Bottom-Left or Bottom-Right corners
  - Anywhere along either vertical side
- **⚡ 0ms Lag-Free Edge Panel:**  
  Thread-safe in-memory icon/label caching (`AppInfoCache`) prevents IPC stalls on the main UI thread. Opening the panel is instantaneous (120 FPS).
- **🔘 Instant Quick Settings Tile:**  
  Toggle the overlay directly from Android's Quick Settings notification shade with zero latency and optimistic visual feedback.
- **🔍 Dedicated App Search & Generic App Picker:**  
  Search installed apps on the fly and pin ANY installed app to the launcher panel.
- **🔒 Privacy-Focused & Minimal Permissions:**  
  Accessibility service requests **zero** screen content inspection permissions (`canRetrieveWindowContent="false"`) and **zero** gesture emulation permissions (`canPerformGestures="false"`).

---

## 🏛️ Project Architecture & Structure

```
nimble-lovelace/
├── src/
│   └── main/
│       ├── AndroidManifest.xml
│       ├── java/com/multitask/work/
│       │   ├── AppPickerActivity.kt           # High-performance Compose app picker with async icon caching
│       │   ├── FloatingService.kt             # Core overlay service: edge handle, expandable panel, touch & display events
│       │   ├── LauncherPreferences.kt         # In-memory cached SharedPreferences (favorites & handle positioning)
│       │   ├── MainActivity.kt                # Modern Material 3 dashboard, permission handlers & freeform diagnostics
│       │   ├── MultitaskAccessibilityService.kt # Lightweight service tracking active foreground package & split-screen global action
│       │   ├── MultitaskTileService.kt        # Instant Quick Settings tile toggle service
│       │   ├── WindowLaunchHelper.kt          # Windowing engine: ActivityOptions, Freeform modes & HiddenApiBypass
│       │   └── ui/theme/                      # Material 3 theme, colors, typography
│       └── res/
│           ├── drawable/                      # Vector drawables & icons
│           ├── values/                        # Strings, colors, styles
│           └── xml/
│               └── accessibility_service_config.xml # Minimal security declaration for accessibility
├── release/
│   └── MultitaskLauncher-v1.0-release.apk     # Official signed release APK (1.2 MB)
├── build.gradle.kts                           # Gradle build script (AGP 8.5.2, Kotlin 1.9.22, Compose)
├── keystore.properties.example                # Template for configuring local signing credentials
├── proguard-rules.pro                         # R8 Proguard rules for HiddenApiBypass, reflection & Compose
└── settings.gradle.kts                        # Gradle project settings
```

### Core Components Breakdown

| Component | Responsibility |
| :--- | :--- |
| **`FloatingService`** | Manages the persistent `TYPE_APPLICATION_OVERLAY` window. Creates the edge handle tab, handles touch dragging & corner docking, listens to screen rotation via `DisplayManager.DisplayListener`, and renders the expandable multitasking menu. |
| **`WindowLaunchHelper`** | The windowing engine. Utilizes Android's hidden `setLaunchWindowingMode(WINDOWING_MODE_FREEFORM)` via `HiddenApiBypass`, configures `ActivityOptions.setLaunchBounds(...)`, and dispatches split-screen docking. |
| **`MultitaskAccessibilityService`** | Declares `typeWindowStateChanged` to detect the currently active application package name so the user can transform it into a floating window. Also triggers `GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN`. |
| **`MultitaskTileService`** | Binds to the system Quick Settings panel (`android.service.quicksettings.TileService`), providing instant 0ms toggle feedback. |
| **`LauncherPreferences`** | Maintains an in-memory cache of user-selected favorite apps and handle coordinates (`edge_bar_y_fraction`, `edge_bar_on_right`) to eliminate disk I/O on UI interactions. |
| **`AppPickerActivity`** | Pure Compose UI with background coroutines on `Dispatchers.IO` to scan and pre-rasterize installed app icons into immutable Bitmaps. |

---

## 🛠️ How Floating & Freeform Windows Work

Android natively supports Freeform Windowing in AOSP (commonly used in Desktop Mode, Samsung DeX, and Pop-up view).

1. **Windowing Mode Constants:**
   - Standard Fullscreen: `WINDOWING_MODE_FULLSCREEN = 1`
   - Docked Split-Screen: `WINDOWING_MODE_SPLIT_SCREEN_SECONDARY = 4`
   - Freeform Floating Window: `WINDOWING_MODE_FREEFORM = 5`
2. **Hidden API Invocation:**  
   Google restricts access to `ActivityOptions.setLaunchWindowingMode` via hidden API blacklists. We bypass this restriction safely using [LSPosed HiddenApiBypass](https://github.com/LSPosed/AndroidHiddenApiBypass):
   ```kotlin
   HiddenApiBypass.invoke(
       ActivityOptions::class.java,
       activityOptions,
       "setLaunchWindowingMode",
       WINDOWING_MODE_FREEFORM
   )
   ```
3. **Launch Bounds:**  
   Calculates centered floating window bounds (e.g. 75% width, 65% height) via `activityOptions.setLaunchBounds(rect)`.
4. **Developer Options Hint:**  
   On stock AOSP/Pixel ROMs where OEM freeform is not enabled out of the box, enable **"Enable freeform windows"** under **Settings > Developer Options** (or run `adb shell settings put global enable_freeform_support 1`).

---

## 🎮 Game & Landscape Handling

Many Android games lock screen orientation or run in immersive sticky fullscreen mode. Standard Android Services do not update their `resources.configuration` when external activities force landscape.

To solve this:
1. **`DisplayManager.DisplayListener`:**  
   Registered in `FloatingService` to catch physical display rotations instantly, independent of system auto-rotate settings.
2. **Real Display Metrics:**  
   Queries `currentWindowMetrics.bounds` (Android 11+) or `defaultDisplay.getRealMetrics` to read physical display bounds directly from SurfaceFlinger.
3. **Immersive Cutout Flags:**
   ```kotlin
   flags = FLAG_LAYOUT_IN_SCREEN or FLAG_LAYOUT_NO_LIMITS or FLAG_HARDWARE_ACCELERATED
   layoutInDisplayCutoutMode = LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
   ```
   Ensures the handle extends seamlessly across notch/cutout zones and doesn't get pushed inwards or letterboxed by game engines.

---

## 🔒 Security & Privacy

Unlike traditional accessibility utilities, Multitask Launcher is designed with strict least-privilege principles:

- `android:canRetrieveWindowContent="false"`: The app **CANNOT** read what is displayed on your screen, nor can it read passwords, keystrokes, or private messages.
- `android:canPerformGestures="false"`: The app **CANNOT** tap, swipe, or interact with screens on your behalf.
- `typeWindowStateChanged`: Only used to detect the foreground application package name to enable the "Transform to Floating Window" feature.

---

## 🚀 Building & Forking

### Prerequisites
- JDK 17
- Android SDK 35 (Build-tools 35.0.0)
- Gradle 8.5+

### 1. Clone the Repository
```bash
git clone https://github.com/your-username/multitask-launcher.git
cd multitask-launcher
```

### 2. Configure Signing (For Release Builds)
To sign release APKs locally without committing your keys or passwords to git:
1. Copy the template:
   ```bash
   cp keystore.properties.example keystore.properties
   ```
2. Generate your release keystore (if you don't have one):
   ```bash
   keytool -genkeypair -v -keystore release.keystore -alias multitask -keyalg RSA -keysize 2048 -validity 10000
   ```
3. Update `keystore.properties`:
   ```properties
   storeFile=release.keystore
   storePassword=your_password
   keyAlias=multitask
   keyPassword=your_password
   ```
   > ⚠️ **Important:** `keystore.properties` and `*.keystore` are strictly included in `.gitignore` and must **NEVER** be committed to public repositories.

### 3. Build APK
- **Debug Build:**
  ```bash
  ./gradlew assembleDebug
  ```
- **Optimized Release Build (R8 Minified):**
  ```bash
  ./gradlew assembleRelease
  ```
  The signed output APK will be generated at:
  `build/outputs/apk/release/MultitaskLauncher-release.apk` (Size: **~1.2 MB**)

---

## 📄 License

This project is licensed under the **GNU General Public License v3.0 (GPL-3.0)** — see the [LICENSE](LICENSE) file for details.
