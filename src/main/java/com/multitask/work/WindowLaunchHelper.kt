package com.multitask.work

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.view.WindowManager
import org.lsposed.hiddenapibypass.HiddenApiBypass
import java.lang.reflect.Method

/**
 * Systems helper that configures Intent flags and ActivityOptions to launch applications
 * in Freeform Floating Window, Split Screen, or Fullscreen mode, incorporating Smart Edge's
 * orientation-aware bounds, OEM windowing extras, and AccessibilityService-backed Split Screen.
 */
object WindowLaunchHelper {

    private const val TAG = "WindowLaunchHelper"

    const val WINDOWING_MODE_UNDEFINED = 0
    const val WINDOWING_MODE_FULLSCREEN = 1
    const val WINDOWING_MODE_PINNED = 2
    const val WINDOWING_MODE_SPLIT_SCREEN_PRIMARY = 3
    const val WINDOWING_MODE_SPLIT_SCREEN_SECONDARY = 4
    const val WINDOWING_MODE_FREEFORM = 5
    const val WINDOWING_MODE_MULTI_WINDOW = 6

    const val PACKAGE_YOUTUBE = "com.google.android.youtube"
    const val PACKAGE_GEMINI = "com.google.android.apps.bard"
    const val PACKAGE_CHROME = "com.android.chrome"

    const val URL_YOUTUBE = "https://www.youtube.com"
    const val URL_GEMINI = "https://gemini.google.com"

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

    fun checkFreeformSupport(context: Context): FreeformDiagnostic {
        val pm = context.packageManager
        val hasFeature = pm.hasSystemFeature(PackageManager.FEATURE_FREEFORM_WINDOW_MANAGEMENT)

        val devOptionEnabled = try {
            Settings.Global.getInt(context.contentResolver, "enable_freeform_support", 0) == 1 ||
                Settings.Global.getInt(context.contentResolver, "freeform_window_management", 0) == 1 ||
                Settings.Global.getInt(context.contentResolver, "force_resizable_activities", 0) == 1
        } catch (_: Exception) {
            false
        }

        val desktopModePossible = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) &&
            (hasFeature || devOptionEnabled)

        val notes = when {
            hasFeature -> "Device has native Freeform Window management enabled in OEM firmware."
            devOptionEnabled -> "Developer Options 'Enable freeform windows' is ACTIVE on this device."
            else -> "Turn on 'Enable freeform windows' in Developer Options for best floating window support."
        }

        return FreeformDiagnostic(
            isDeveloperOptionEnabled = devOptionEnabled,
            hasFreeformFeature = hasFeature,
            isDesktopModePossible = desktopModePossible,
            notes = notes
        )
    }

    private fun getScreenDimensions(context: Context): Pair<Int, Int> {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.currentWindowMetrics.bounds
            Pair(bounds.width(), bounds.height())
        } else {
            @Suppress("DEPRECATION")
            val display = wm.defaultDisplay
            val size = android.graphics.Point()
            @Suppress("DEPRECATION")
            display.getRealSize(size)
            Pair(size.x, size.y)
        }
    }

    /**
     * Detects whether a target app's main launcher activity prefers landscape orientation
     * (ported from Smart Edge's PanelAppsAdapter.detectLandscapeOrientation).
     */
    fun detectLandscapeOrientation(context: Context, packageName: String?): Boolean {
        val pkg = packageName ?: return false
        AppCache.getEntry(pkg)?.let { return it.prefersLandscape }
        return try {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(pkg)
            val component = launchIntent?.component ?: return false
            val activityInfo = context.packageManager.getActivityInfo(component, PackageManager.GET_META_DATA)
            when (activityInfo.screenOrientation) {
                ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE,
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
                ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE,
                ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE -> true
                else -> false
            }
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Smart Edge-inspired orientation-aware bounds for Floating Freeform windows:
     * - Landscape apps/games get a 16:9 wide floating window.
     * - Portrait apps (even when the phone itself is horizontal/landscape!) get a crisp
     *   9:16 portrait floating window centered on screen instead of an oversized wide box.
     */
    fun calculateFreeformBounds(
        context: Context,
        targetPackage: String? = null
    ): Rect {
        val (w, h) = getScreenDimensions(context)
        val prefersLandscape = detectLandscapeOrientation(context, targetPackage)
        val factor = 0.80

        return if (prefersLandscape) {
            val targetW = if (w > h) (w * factor).toInt() else (w * 0.90).toInt()
            val targetH = (targetW / 1.77).toInt().coerceAtMost((h * 0.85).toInt())
            val left = (w - targetW) / 2
            val top = ((h - targetH) / 2).coerceAtLeast(48)
            Rect(left, top, left + targetW, top + targetH)
        } else {
            val targetH = (h * (factor + 0.02)).toInt()
            val minReadableW = if (w > h) (w * 0.36).toInt() else (w * 0.72).toInt()
            val targetW = (targetH * 9 / 16)
                .coerceAtLeast(minReadableW)
                .coerceAtMost((w * 0.85).toInt())
            val left = (w - targetW) / 2
            val top = ((h - targetH) / 2).coerceAtLeast(48)
            Rect(left, top, left + targetW, top + targetH)
        }
    }

    /**
     * Orientation-aware Split Screen secondary bounds:
     * - Portrait: bottom half of screen
     * - Landscape/Horizontal: right half of screen
     */
    fun calculateSplitScreenBounds(context: Context): Rect {
        val (w, h) = getScreenDimensions(context)
        return if (w > h) {
            Rect(w / 2, 0, w, h)
        } else {
            Rect(0, h / 2, w, h)
        }
    }

    fun isAppInstalled(context: Context, packageName: String): Boolean {
        return try {
            context.packageManager.getPackageInfo(packageName, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    fun getAppLabel(context: Context, packageName: String): String {
        return try {
            val appInfo = context.packageManager.getApplicationInfo(packageName, 0)
            context.packageManager.getApplicationLabel(appInfo).toString()
        } catch (_: Exception) {
            packageName
        }
    }

    private fun resolveLaunchIntent(context: Context, targetPackage: String): Pair<Intent?, Boolean> {
        AppCache.getEntry(targetPackage)?.launchComponent?.let { component ->
            return Pair(Intent.makeMainActivity(component), false)
        }
        val pm = context.packageManager
        return if (isAppInstalled(context, targetPackage)) {
            Pair(pm.getLaunchIntentForPackage(targetPackage), false)
        } else {
            val fallbackUrl = when (targetPackage) {
                PACKAGE_YOUTUBE -> URL_YOUTUBE
                PACKAGE_GEMINI -> URL_GEMINI
                else -> null
            }
            if (fallbackUrl != null) {
                val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(fallbackUrl)).apply {
                    setPackage(PACKAGE_CHROME)
                }
                if (webIntent.resolveActivity(pm) != null) {
                    Pair(webIntent, true)
                } else {
                    Pair(Intent(Intent.ACTION_VIEW, Uri.parse(fallbackUrl)), true)
                }
            } else {
                Pair(
                    Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$targetPackage")),
                    true
                )
            }
        }
    }

    fun launchApp(
        context: Context,
        targetPackage: String,
        mode: LaunchMode = LaunchMode.FLOATING_FREEFORM,
        customBounds: Rect? = null
    ): LaunchResult {
        val (launchIntent, isFallback) = resolveLaunchIntent(context, targetPackage)
        if (launchIntent == null) {
            return LaunchResult(
                success = false,
                packageName = targetPackage,
                mode = mode,
                message = "Unable to create launch intent for $targetPackage"
            )
        }

        if (mode == LaunchMode.SPLIT_SCREEN) {
            return dispatchSplitScreenLaunch(context, targetPackage, isFallback)
        }

        val activityOptions = ActivityOptions.makeBasic()
        val bounds: Rect?

        if (mode == LaunchMode.FULLSCREEN) {
            launchIntent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
            bounds = null
            applyWindowingMode(activityOptions, WINDOWING_MODE_FULLSCREEN)
            launchIntent.putExtra("android.intent.extra.WINDOWING_MODE", WINDOWING_MODE_FULLSCREEN)
            launchIntent.putExtra("android.intent.extra.LAUNCH_WINDOWING_MODE", WINDOWING_MODE_FULLSCREEN)
        } else {
            launchIntent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK
            bounds = customBounds ?: calculateFreeformBounds(context, targetPackage)
            activityOptions.setLaunchBounds(bounds)
            applyWindowingMode(activityOptions, WINDOWING_MODE_FREEFORM)
            launchIntent.putExtra("android.intent.extra.WINDOWING_MODE", WINDOWING_MODE_FREEFORM)
            launchIntent.putExtra("android.intent.extra.LAUNCH_WINDOWING_MODE", WINDOWING_MODE_FREEFORM)
        }

        return try {
            context.startActivity(launchIntent, activityOptions.toBundle())
            val label = AppCache.getLabel(context, targetPackage)
            LaunchResult(
                success = true,
                packageName = targetPackage,
                mode = mode,
                bounds = bounds,
                isFallbackToWeb = isFallback,
                message = if (isFallback) "Opened web fallback for $label in ${mode.label}"
                else "Launched $label in ${mode.label}"
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch $targetPackage with options, retrying plain", e)
            try {
                context.startActivity(launchIntent)
                LaunchResult(
                    success = true,
                    packageName = targetPackage,
                    mode = mode,
                    bounds = bounds,
                    isFallbackToWeb = isFallback,
                    message = "Launched ${AppCache.getLabel(context, targetPackage)}"
                )
            } catch (e2: Exception) {
                LaunchResult(
                    success = false,
                    packageName = targetPackage,
                    mode = mode,
                    bounds = bounds,
                    isFallbackToWeb = isFallback,
                    message = "Error launching: ${e2.localizedMessage ?: e2.message}"
                )
            }
        }
    }

    fun transformAppWindow(
        context: Context,
        targetPackage: String,
        toFloating: Boolean
    ): LaunchResult {
        val mode = if (toFloating) LaunchMode.FLOATING_FREEFORM else LaunchMode.FULLSCREEN
        return launchApp(context, targetPackage, mode)
    }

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
                    "Enable Accessibility Service in Settings > Setup first"
                } else {
                    "No foreground app detected (open an app first)"
                }
            )
        }
        return transformAppWindow(context, activeApp.first, toFloating)
    }

    private fun dispatchSplitScreenLaunch(
        context: Context,
        targetPackage: String,
        isFallback: Boolean
    ): LaunchResult {
        if (!MultitaskAccessibilityService.isEnabledInSystemSettings(context)) {
            return LaunchResult(
                success = false,
                packageName = targetPackage,
                mode = LaunchMode.SPLIT_SCREEN,
                message = "Split Screen requires Accessibility Service — enable it in Settings > Setup."
            )
        }

        val dispatched = MultitaskAccessibilityService.triggerSplitScreen(context, targetPackage)
        if (!dispatched) {
            return LaunchResult(
                success = false,
                packageName = targetPackage,
                mode = LaunchMode.SPLIT_SCREEN,
                message = "Enable Accessibility Service in Settings > Setup for Split Screen."
            )
        }

        return LaunchResult(
            success = true,
            packageName = targetPackage,
            mode = LaunchMode.SPLIT_SCREEN,
            bounds = calculateSplitScreenBounds(context),
            isFallbackToWeb = isFallback,
            message = "Opening ${AppCache.getLabel(context, targetPackage)} in Split Screen..."
        )
    }

    /**
     * Called directly from MultitaskAccessibilityService (after GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN)
     * so the launch runs with AccessibilityService BAL privilege and Smart Edge's exact flags/extras.
     */
    fun launchSplitScreenTarget(context: Context, targetPackage: String) {
        val (launchIntent, _) = resolveLaunchIntent(context, targetPackage)
        if (launchIntent == null) return

        launchIntent.addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT or
                Intent.FLAG_ACTIVITY_MULTIPLE_TASK
        )
        launchIntent.putExtra("android.intent.extra.WINDOWING_MODE", WINDOWING_MODE_SPLIT_SCREEN_SECONDARY)
        launchIntent.putExtra("android.intent.extra.LAUNCH_WINDOWING_MODE", WINDOWING_MODE_SPLIT_SCREEN_SECONDARY)

        val bounds = calculateSplitScreenBounds(context)
        val options = ActivityOptions.makeBasic()
        options.setLaunchBounds(bounds)
        applyWindowingMode(options, WINDOWING_MODE_SPLIT_SCREEN_SECONDARY)

        try {
            context.startActivity(launchIntent, options.toBundle())
            Log.i(TAG, "Split-screen launched $targetPackage with bounds=$bounds")
        } catch (e: Exception) {
            Log.e(TAG, "Split-screen launch with options failed for $targetPackage", e)
            try {
                context.startActivity(launchIntent)
            } catch (e2: Exception) {
                Log.e(TAG, "Split-screen fallback launch also failed for $targetPackage", e2)
            }
        }
    }

    private fun applyWindowingMode(options: ActivityOptions, windowingMode: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                HiddenApiBypass.invoke(
                    ActivityOptions::class.java,
                    options,
                    "setLaunchWindowingMode",
                    windowingMode
                )
                return
            } catch (e: Throwable) {
                Log.w(TAG, "HiddenApiBypass invocation failed, falling back to reflection", e)
            }
        }
        try {
            val method: Method = ActivityOptions::class.java.getMethod(
                "setLaunchWindowingMode",
                Int::class.javaPrimitiveType
            )
            method.isAccessible = true
            method.invoke(options, windowingMode)
        } catch (e: Exception) {
            Log.w(TAG, "setLaunchWindowingMode reflection failed", e)
        }
    }
}
