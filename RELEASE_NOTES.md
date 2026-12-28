## What's New in v1.3.0

### Smooth UI Redesign
- **4 Curated Themes with smooth animated transitions:** Obsidian Glass (default), Tonal Bento, Monolith Studio, and Soft Daylight (with live 2×2 visual mini-swatch selector).
- **Floating Pill Bottom Navigation Dock:** Continuous pager-linked sliding indicator with progressive bottom scroll fade.
- **Sticky Top App Bar:** Scroll-aware hairline divider, animated subtitle transitions, quick Panel button, theme switcher, and refresh.
- **Launcher Control Deck:** Hero Freeform Engine card with pulsing live status dot, spring `SlidingSegmentedControl` for launch modes, compact transform buttons, and 4-column squircle Quick Launch grid.
- **Apps Library:** `Pinned Only` filter chip, focus-highlighted search capsule, category filter chips, grouped rounded list rows, inline bookmark pin toggle, and `Open` pill button.
- **Settings & Calibration:** Animated System Calibration readiness progress bar, 2×2 visual theme swatches, and **live animated Mini-Phone Edge Handle preview**.
- **Edge Panel Enhancements:** Theme-synced compact edge handle plus quick `Flip Side` and `Hide` buttons.

### Security Hardening
- Removed hardcoded release keystore credential fallbacks from `build.gradle.kts` (signing now strictly uses `keystore.properties` or CI secrets).
- Set `android:allowBackup="false"` and explicitly excluded `sharedpref` in backup and data extraction rules.
- Removed unused `KILL_BACKGROUND_PROCESSES` permission and unused `flagRetrieveInteractiveWindows` accessibility flag.
- Added package name validation (`isValidPackageName`) and `Uri.encode()` for `market://` fallback URIs.

### Bug Fixes
- Fixed partial Stage-1 `AppCache` completion bug with `isComplete()` tracking and live updates in `AppPickerActivity`.
- Made `LauncherPreferences` favorites/pinned operations thread-safe (`prefsLock`), eliminated duplicate notifications in `togglePinned`, and cleaned up pinned entries on app uninstall.
- Cancelled pending `Handler` callbacks on service teardown (`MultitaskAccessibilityService` & `FloatingService`).
- Guarded `addView`, `updateViewLayout`, `startForegroundService`, and OEM Settings intents (`safeStartActivity`) against runtime crashes.
- Fixed stale UI state for edge dock side, Y%, active foreground app, and notification permission across `ON_RESUME` and live listeners.
- Added `IME_ACTION_DONE` / `IME_ACTION_SEARCH` keyboard handling, `Display.DEFAULT_DISPLAY` listener filter, fresh launch intent retry on stale cached components, and `DiffUtil` icon equality check with safe drawable cloning.
