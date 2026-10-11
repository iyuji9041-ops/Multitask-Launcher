package com.multitask.work

import android.app.ActivityManager
import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.view.WindowManager
import java.lang.reflect.Method
import org.lsposed.hiddenapibypass.HiddenApiBypass

/**
 * Dedicated systems helper that configures Intent flags and ActivityOptions
 * to launch applications in either Freeform/Floating window mode or standard Fullscreen mode.
 *
 * Mimics the architecture of advanced edge-panel launcher systems (e.g., Samsung Pop-up View,
 * Xiaomi Freeform, and AOSP Desktop/Freeform mode).
 */
object WindowLaunchHelper {

    private const val TAG = "WindowLaunchHelper"

    // AOSP WindowConfiguration constants (hidden from public SDK)
    const val WINDOWING_MODE_UNDEFINED = 0
    const val WINDOWING_MODE_FULLSCREEN = 1
    const val WINDOWING_MODE_PINNED = 2          // Picture-in-Picture
    const val WINDOWING_MODE_SPLIT_SCREEN_PRIMARY = 3
    const val WINDOWING_MODE_SPLIT_SCREEN_SECONDARY = 4
    const val WINDOWING_MODE_FREEFORM = 5        // Freeform Floating Window mode
    const val WINDOWING_MODE_MULTI_WINDOW = 6

    // Predefined package targets
    const val PACKAGE_YOUTUBE = "com.google.android.youtube"
    const val PACKAGE_GEMINI = "com.google.android.apps.bard"
    const val PACKAGE_CHROME = "com.android.chrome"
    const val PACKAGE_CALCULATOR = "com.google.android.calculator"

    // Web fallbacks if native apps are not installed
    const val URL_YOUTUBE = "https://www.youtube.com"
    const val URL_GEMINI = "https://gemini.google.com"

    // Sentinel "package" id for the generic default-browser launcher.
    // It is deliberately NOT a real package name (like PACKAGE_CHROME) because we don't
    // want to hardcode one specific browser -- see launchDefaultBrowser() below.
    const val PSEUDO_PACKAGE_DEFAULT_BROWSER = "system://default-browser"
    const val URL_DEFAULT_BROWSER_HOME = "https://www.google.com"

    enum class LaunchMode(val label: String, val modeId: Int) {
        FLOATING_FREEFORM("Floating Window", WINDOWING_MODE_FREEFORM),
        FULLSCREEN("Fullscreen", WINDOWING_MODE_FULLSCREEN),
        SPLIT_SCREEN("Split Screen", WINDOWING_MODE_SPLIT_SCREEN_SECONDARY)
    }

    data class LaunchResult(
        val success: Boolean,
        val packageName: String,
        val mode: LaunchMode,
        val bounds: Rect? = null,
        val isFallbackToWeb: Boolean = false,
        val message: String
    )

    data class FreeformDiagnostic(
        val isDeveloperOptionEnabled: Boolean,
        val hasFreeformFeature: Boolean,
        val isDesktopModePossible: Boolean,
        val notes: String
    )

    /**
     * Inspects system properties and package manager to evaluate Freeform Windowing status.
     */
    fun checkFreeformSupport(context: Context): FreeformDiagnostic {
        val pm = context.packageManager
        val hasFeature = pm.hasSystemFeature(PackageManager.FEATURE_FREEFORM_WINDOW_MANAGEMENT)

        val devOptionEnabled = try {
            Settings.Global.getInt(
                context.contentResolver,
                "enable_freeform_support",
                0
            ) == 1
        } catch (e: Exception) {
            false
        }

        val desktopModePossible = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) &&
                (hasFeature || devOptionEnabled)

        val notes = when {
            hasFeature -> "Device has native Freeform Window management enabled in OEM firmware."
            devOptionEnabled -> "Developer Options 'Enable freeform windows' is ACTIVE on this device."
            else -> "Freeform windowing is not globally active by default. Enable 'Enable freeform windows' in Developer Options or via 'adb shell settings put global enable_freeform_support 1'."
        }

        return FreeformDiagnostic(
            isDeveloperOptionEnabled = devOptionEnabled,
            hasFreeformFeature = hasFeature,
            isDesktopModePossible = desktopModePossible,
            notes = notes
        )
    }

    /**
     * Calculates a centered bounding rectangle for the floating window based on screen dimensions.
     *
     * @param context Context to access WindowManager
     * @param widthRatio Fraction of screen width for the window (default: 0.75 or 75%)
     * @param heightRatio Fraction of screen height for the window (default: 0.65 or 65%)
     * @param yOffsetFraction Vertical offset fraction from center (-0.5 to 0.5)
     */
    fun calculateFreeformBounds(
        context: Context,
        widthRatio: Float = 0.75f,
        heightRatio: Float = 0.65f,
        yOffsetFraction: Float = -0.05f
    ): Rect {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val (screenWidth, screenHeight) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.currentWindowMetrics.bounds
            Pair(bounds.width(), bounds.height())
        } else {
            @Suppress("DEPRECATION")
            val display = wm.defaultDisplay
            val size = android.graphics.Point()
            @Suppress("DEPRECATION")
            display.getSize(size)
            Pair(size.x, size.y)
        }

        val windowWidth = (screenWidth * widthRatio.coerceIn(0.3f, 0.95f)).toInt()
        val windowHeight = (screenHeight * heightRatio.coerceIn(0.3f, 0.95f)).toInt()

        val left = (screenWidth - windowWidth) / 2
        val top = ((screenHeight - windowHeight) / 2 + (screenHeight * yOffsetFraction)).toInt()
            .coerceAtLeast(60) // Keep below standard status bar

        val right = left + windowWidth
        val bottom = top + windowHeight

        return Rect(left, top, right, bottom)
    }

    /**
     * Checks if a package is installed on the device.
     */
    fun isAppInstalled(context: Context, packageName: String): Boolean {
        return try {
            context.packageManager.getPackageInfo(packageName, 0)
            true
        } catch (e: PackageManager.NameNotFoundException) {
            false
        }
    }

    /**
     * Retrieves the user-friendly application label.
     */
    fun getAppLabel(context: Context, packageName: String): String {
        return try {
            val appInfo = context.packageManager.getApplicationInfo(packageName, 0)
            context.packageManager.getApplicationLabel(appInfo).toString()
        } catch (e: Exception) {
            packageName
        }
    }

    /**
     * Launches a package in either Freeform Floating Window mode or standard Fullscreen mode.
     *
     * @param context Context (can be Service, Application, or Activity)
     * @param targetPackage The package name to launch
     * @param mode LaunchMode.FLOATING_FREEFORM or LaunchMode.SPLIT_SCREEN
     * @param customBounds Optional custom Rect bounds for floating mode (defaults to calculated bounds)
     */
    fun launchApp(
        context: Context,
        targetPackage: String,
        mode: LaunchMode = LaunchMode.FLOATING_FREEFORM,
        customBounds: Rect? = null
    ): LaunchResult {
        val pm = context.packageManager
        val isInstalled = isAppInstalled(context, targetPackage)

        // 1. Resolve Launch Intent or Web fallback
        val (launchIntent, isFallback) = if (isInstalled) {
            val intent = pm.getLaunchIntentForPackage(targetPackage)
            Pair(intent, false)
        } else {
            // Provide fallback web intent for popular services (YouTube, Gemini)
            val fallbackUrl = when (targetPackage) {
                PACKAGE_YOUTUBE -> URL_YOUTUBE
                PACKAGE_GEMINI -> URL_GEMINI
                else -> null
            }

            if (fallbackUrl != null) {
                val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(fallbackUrl)).apply {
                    setPackage(PACKAGE_CHROME)
                }
                // Check if Chrome can handle it, otherwise generic VIEW intent
                if (webIntent.resolveActivity(pm) != null) {
                    Pair(webIntent, true)
                } else {
                    Pair(Intent(Intent.ACTION_VIEW, Uri.parse(fallbackUrl)), true)
                }
            } else {
                // If not installed and no fallback, open Play Store page
                val storeIntent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("market://details?id=$targetPackage")
                )
                Pair(storeIntent, true)
            }
        }

        if (launchIntent == null) {
            return LaunchResult(
                success = false,
                packageName = targetPackage,
                mode = mode,
                message = "Unable to create launch intent for $targetPackage"
            )
        }

        // 2. Split Screen takes a completely different, asynchronous path (it needs to
        // toggle the system into split mode first via Accessibility, then dock this app
        // into the freed half) -- handle it here and return early.
        if (mode == LaunchMode.SPLIT_SCREEN) {
            return dispatchSplitScreenLaunch(context, launchIntent, targetPackage, isFallback)
        }

        // 3. Configure Task Management Flags
        val activityOptions = ActivityOptions.makeBasic()
        val bounds: Rect?

        if (mode == LaunchMode.FULLSCREEN) {
            launchIntent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
            bounds = null
            applyWindowingMode(activityOptions, WINDOWING_MODE_FULLSCREEN)
        } else {
            // Freeform Floating path
            launchIntent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK
            bounds = customBounds ?: calculateFreeformBounds(context)
            activityOptions.setLaunchBounds(bounds)
            Log.d(TAG, "Configured ActivityOptions.setLaunchBounds: $bounds")
            applyWindowingMode(activityOptions, WINDOWING_MODE_FREEFORM)
        }

        // 4. Dispatch the Activity launch
        return try {
            context.startActivity(launchIntent, activityOptions.toBundle())
            Log.i(TAG, "Successfully started $targetPackage in mode $mode")
            LaunchResult(
                success = true,
                packageName = targetPackage,
                mode = mode,
                bounds = bounds,
                isFallbackToWeb = isFallback,
                message = if (isFallback) {
                    "Opened web fallback for $targetPackage in ${mode.label}"
                } else {
                    "Launched $targetPackage in ${mode.label}"
                }
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch $targetPackage", e)
            LaunchResult(
                success = false,
                packageName = targetPackage,
                mode = mode,
                bounds = bounds,
                isFallbackToWeb = isFallback,
                message = "Error launching: ${e.localizedMessage ?: e.message}"
            )
        }
    }

    /**
     * Transforms an application window into either Floating Freeform or Fullscreen mode.
     */
    fun transformAppWindow(
        context: Context,
        targetPackage: String,
        toFloating: Boolean
    ): LaunchResult {
        val mode = if (toFloating) LaunchMode.FLOATING_FREEFORM else LaunchMode.FULLSCREEN
        return launchApp(context, targetPackage, mode)
    }

    /**
     * Transforms the currently active foreground app (auto-detected via Accessibility).
     */
    fun transformCurrentApp(
        context: Context,
        toFloating: Boolean
    ): LaunchResult {
        val activeApp = MultitaskAccessibilityService.getActiveApp(context)
        if (activeApp == null) {
            val isA11yEnabled = MultitaskAccessibilityService.isEnabledInSystemSettings(context)
            return LaunchResult(
                success = false,
                packageName = "",
                mode = if (toFloating) LaunchMode.FLOATING_FREEFORM else LaunchMode.FULLSCREEN,
                message = if (!isA11yEnabled) {
                    "Enable Accessibility Service in Dashboard to auto-detect the current app"
                } else {
                    "No foreground app active (open any app first)"
                }
            )
        }
        return transformAppWindow(context, activeApp.first, toFloating)
    }

    /**
     * Split Screen has no synchronous public API (see MultitaskAccessibilityService for why),
     * so this path is fire-and-forget: trigger the system split-screen toggle via Accessibility,
     * give the docking animation a moment to settle, then launch the target app adjacent to it.
     */
    private fun dispatchSplitScreenLaunch(
        context: Context,
        launchIntent: Intent,
        targetPackage: String,
        isFallback: Boolean
    ): LaunchResult {
        if (!MultitaskAccessibilityService.isEnabledInSystemSettings(context)) {
            return LaunchResult(
                success = false,
                packageName = targetPackage,
                mode = LaunchMode.SPLIT_SCREEN,
                message = "Split Screen needs the Accessibility permission -- enable it once from the dashboard."
            )
        }

        val toggleIntent = Intent(context, MultitaskAccessibilityService::class.java).apply {
            action = MultitaskAccessibilityService.ACTION_ENTER_SPLIT_SCREEN
        }
        context.startService(toggleIntent)

        launchIntent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or
            Intent.FLAG_ACTIVITY_MULTIPLE_TASK or
            Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT

        val bounds = calculateBottomHalfBounds(context)
        val activityOptions = ActivityOptions.makeBasic()
        activityOptions.setLaunchBounds(bounds)
        applyWindowingMode(activityOptions, WINDOWING_MODE_SPLIT_SCREEN_SECONDARY)

        // The GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN animation needs time to settle before ATM will
        // accept a second app docking into the freed half -- 900ms mirrors what Smart Edge uses.
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            try {
                context.startActivity(launchIntent, activityOptions.toBundle())
                Log.i(TAG, "Docked $targetPackage into split screen")
            } catch (e: Exception) {
                Log.e(TAG, "Split-screen launch failed for $targetPackage", e)
            }
        }, 900L)

        return LaunchResult(
            success = true,
            packageName = targetPackage,
            mode = LaunchMode.SPLIT_SCREEN,
            bounds = bounds,
            isFallbackToWeb = isFallback,
            message = "Entering split screen with ${getAppLabel(context, targetPackage)}..."
        )
    }

    /** Bottom-half-of-screen bounds used to dock the second app in Split Screen mode. */
    private fun calculateBottomHalfBounds(context: Context): Rect {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val (screenWidth, screenHeight) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.currentWindowMetrics.bounds
            Pair(bounds.width(), bounds.height())
        } else {
            @Suppress("DEPRECATION")
            val display = wm.defaultDisplay
            val size = android.graphics.Point()
            @Suppress("DEPRECATION")
            display.getSize(size)
            Pair(size.x, size.y)
        }
        return Rect(0, screenHeight / 2, screenWidth, screenHeight)
    }

    /**
     * Invokes the internal ActivityOptions.setLaunchWindowingMode(int).
     *
     * In AOSP (Android 10+), ActivityTaskManager tracks window configurations per Task.
     * While ActivityOptions.setLaunchBounds(Rect) is a public API, setLaunchWindowingMode(int)
     * is a hidden method annotated with @UnsupportedAppUsage.
     *
     * WHY HiddenApiBypass instead of plain reflection (this is the critical fix):
     * Starting Android 9 (API 28), the platform enforces a hidden-API greylist/blacklist at the
     * JNI/ART level. Plain `method.isAccessible = true; method.invoke(...)` on a restricted method
     * throws NoSuchMethodException on P+ even though the method genuinely exists -- it's not a
     * missing-method problem, it's a runtime *enforcement* problem. This is exactly why a naive
     * reflection call can silently fail to enter freeform on modern devices while looking fine in
     * code review. HiddenApiBypass (LSPosed) exploits a JNI trampoline loophole to disable this
     * enforcement for the current process before invoking the method, which is the same technique
     * Smart Edge relies on for its freeform launches. Below API 28 there's no enforcement to bypass,
     * so plain reflection is kept as a lightweight fallback for those older devices.
     */
    private fun applyWindowingMode(options: ActivityOptions, windowingMode: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                HiddenApiBypass.invoke(
                    ActivityOptions::class.java,
                    options,
                    "setLaunchWindowingMode",
                    windowingMode
                )
                Log.d(TAG, "HiddenApiBypass: setLaunchWindowingMode($windowingMode) succeeded")
                return
            } catch (e: Throwable) {
                // Some OEM ROMs (MIUI/ColorOS/OneUI forks) patch this differently; fall through
                // to plain reflection rather than crashing the launch entirely.
                Log.w(TAG, "HiddenApiBypass invocation failed, falling back to raw reflection", e)
            }
        }
        try {
            val method: Method = ActivityOptions::class.java.getMethod(
                "setLaunchWindowingMode",
                Int::class.javaPrimitiveType
            )
            method.isAccessible = true
            method.invoke(options, windowingMode)
            Log.d(TAG, "Reflection: setLaunchWindowingMode($windowingMode) succeeded")
        } catch (e: NoSuchMethodException) {
            Log.w(TAG, "setLaunchWindowingMode(int) not found on this Android runtime", e)
        } catch (e: Exception) {
            Log.w(TAG, "Reflection invocation on setLaunchWindowingMode failed", e)
        }
    }

    /**
     * Opens the device's actual DEFAULT browser (not a hardcoded Chrome package) in Freeform
     * floating mode or Fullscreen, resolved generically via PackageManager.
     *
     * This is the feature Smart Edge does NOT have yet: Smart Edge's app-picker only lets you
     * force freeform on apps you explicitly picked from the installed-apps list, and its "Chrome"
     * style shortcuts are usually pinned to one specific browser package. Here we instead ask
     * Android "who is ACTION_VIEW + https:// resolved to by default?" -- so this works correctly
     * whether the user's default is Chrome, Firefox, Brave, Edge, or Samsung Internet, with zero
     * hardcoded package names.
     *
     * @param url Page to open on launch (defaults to a safe home page).
     */
    /**
     * Resolves just the display name of the current default browser (e.g. "Brave", "Chrome"),
     * without launching anything. Used so panel/dashboard rows show the real browser name
     * instead of a generic "Browser" label that hides which app will actually open.
     */
    fun getDefaultBrowserLabel(context: Context): String {
        val pm = context.packageManager
        val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(URL_DEFAULT_BROWSER_HOME))
        val resolvedPackage = pm.resolveActivity(viewIntent, PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName ?: return "Browser"
        return getAppLabel(context, resolvedPackage)
    }

    fun launchDefaultBrowser(
        context: Context,
        mode: LaunchMode = LaunchMode.FLOATING_FREEFORM,
        url: String = URL_DEFAULT_BROWSER_HOME,
        customBounds: Rect? = null
    ): LaunchResult {
        val pm = context.packageManager
        val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url))

        // Ask the system which Activity actually handles ACTION_VIEW for https:// by default.
        val resolvedInfo = pm.resolveActivity(viewIntent, PackageManager.MATCH_DEFAULT_ONLY)
        val resolvedPackage = resolvedInfo?.activityInfo?.packageName

        if (resolvedPackage == null) {
            return LaunchResult(
                success = false,
                packageName = "unresolved-browser",
                mode = mode,
                message = "No default browser is set on this device. Set one in Settings > Apps > Default apps."
            )
        }

        // Pin the intent to the resolved package so ATM launches that exact browser,
        // not a disambiguation chooser (a chooser can't be placed into freeform bounds).
        viewIntent.setPackage(resolvedPackage)

        if (mode == LaunchMode.SPLIT_SCREEN) {
            return dispatchSplitScreenLaunch(context, viewIntent, resolvedPackage, isFallback = false)
        }

        // Almost every browser (Brave, Chrome, Firefox...) declares its main activity as
        // launchMode="singleTask". If an instance is already running, Android ignores our
        // FLAG_ACTIVITY_MULTIPLE_TASK request entirely and just brings that EXISTING task
        // forward in its original (fullscreen) windowing mode -- this is a hard platform rule
        // for singleTask activities that Intent flags cannot override, which is exactly why the
        // browser kept opening fullscreen while other (non-singleTask) apps floated correctly.
        // Killing the browser's background process first forces the next launch to be a genuine
        // cold start, which creates a brand-new task that DOES honor our windowing mode request.
        // The browser's own tab-restore brings the session back, so this is far less disruptive
        // than it sounds -- and it only touches the browser, not other apps.
        try {
            val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            activityManager.killBackgroundProcesses(resolvedPackage)
        } catch (e: Exception) {
            Log.w(TAG, "Could not pre-kill $resolvedPackage before floating launch", e)
        }

        viewIntent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK

        val activityOptions = ActivityOptions.makeBasic()
        val bounds = customBounds ?: calculateFreeformBounds(context)
        activityOptions.setLaunchBounds(bounds)
        applyWindowingMode(activityOptions, WINDOWING_MODE_FREEFORM)

        return try {
            context.startActivity(viewIntent, activityOptions.toBundle())
            val label = getAppLabel(context, resolvedPackage)
            Log.i(TAG, "Launched default browser ($resolvedPackage) in mode $mode")
            LaunchResult(
                success = true,
                packageName = resolvedPackage,
                mode = mode,
                bounds = bounds,
                message = "Opened $label in ${mode.label}"
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch default browser", e)
            LaunchResult(
                success = false,
                packageName = resolvedPackage,
                mode = mode,
                bounds = bounds,
                message = "Error launching browser: ${e.localizedMessage ?: e.message}"
            )
        }
    }
}
