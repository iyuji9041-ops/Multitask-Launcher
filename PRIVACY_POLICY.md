# Privacy Policy — Multitask Launcher

**Effective Date:** November 29, 2026

Multitask Launcher is designed with strict privacy by default. **We do not collect, store, track, sell, or share any personal data, usage analytics, or screen content.**

## 1. 100% Offline — No Internet Access
- Multitask Launcher does **not** request the `android.permission.INTERNET` permission.
- The app cannot send any data over the network. All preferences (favorite apps list, edge handle side/position, and default launch mode) are stored strictly locally on your device.

## 2. How Permissions Are Used Locally
- **Display Over Other Apps (`SYSTEM_ALERT_WINDOW`):** Used solely to show the floating edge handle and quick launcher panel on your screen.
- **Accessibility Service (`BIND_ACCESSIBILITY_SERVICE`):** Used strictly locally to trigger Android's built-in Split Screen action and detect the current foreground app package name so you can switch it between Fullscreen and Floating Window. No screen text, passwords, keystrokes, or personal content are read or logged (`canRetrieveWindowContent="false"`).
- **Query All Packages (`QUERY_ALL_PACKAGES`):** Used strictly locally on your device to display installed apps and their icons in your launcher panel. Your app list never leaves your phone.
- **Foreground Service & Notifications (`FOREGROUND_SERVICE`, `POST_NOTIFICATIONS`):** Used solely to keep the persistent edge handle running smoothly in the background.

## 3. Third-Party Services & Analytics
- Multitask Launcher contains **no ads**, **no third-party analytics SDKs**, and **no crash/telemetry trackers**.

## 4. Contact
If you have any questions about this Privacy Policy, you can open an issue in the project's GitHub repository.
