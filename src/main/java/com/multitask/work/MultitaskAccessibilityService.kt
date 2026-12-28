package com.multitask.work

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.view.accessibility.AccessibilityEvent

/**
 * Multitask Accessibility Service:
 * 1. Triggers Android split-screen docking via GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN (mirroring
 *    Smart Edge's PanelAccessibilityService strategy: direct AccessibilityService context for
 *    BAL exemption, toggle result check, and Vivo/iQOO handling).
 * 2. Monitors the active foreground application package and label so the user can transform
 *    the currently active app between Fullscreen and Floating Freeform window modes.
 */
class MultitaskAccessibilityService : AccessibilityService() {

    companion object {
        const val ACTION_ENTER_SPLIT_SCREEN = "com.multitask.work.action.ENTER_SPLIT_SCREEN"
        const val ACTION_SPLIT_SCREEN = "com.multitask.work.action.SPLIT_SCREEN"
        const val EXTRA_PKG = "pkg"

        @Volatile
        var instance: MultitaskAccessibilityService? = null
            private set

        @Volatile
        var isRunning = false
            private set

        @Volatile
        var currentForegroundPackage: String? = null
            private set

        @Volatile
        var currentForegroundLabel: String? = null
            private set

        private val SYSTEM_IGNORED_PACKAGES = setOf(
            "com.multitask.work",
            "com.android.systemui",
            "com.google.android.apps.nexuslauncher",
            "com.android.launcher3",
            "com.sec.android.app.launcher",
            "com.miui.home",
            "com.oppo.launcher",
            "com.huawei.android.launcher",
            "com.oneplus.launcher"
        )

        /**
         * Checks whether the user has flipped this service on in Settings > Accessibility.
         */
        fun isEnabledInSystemSettings(context: Context): Boolean {
            if (isRunning) return true
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false

            val splitter = TextUtils.SimpleStringSplitter(':')
            splitter.setString(enabledServices)
            val target = "${context.packageName}/${MultitaskAccessibilityService::class.java.name}"
            while (splitter.hasNext()) {
                if (splitter.next().equals(target, ignoreCase = true)) return true
            }
            return false
        }

        fun getActiveApp(context: Context): Pair<String, String>? {
            val pkg = currentForegroundPackage ?: return null
            val label = currentForegroundLabel ?: AppCache.getLabel(context, pkg)
            return Pair(pkg, label)
        }

        private fun isVivoDevice(): Boolean {
            val manufacturer = Build.MANUFACTURER.lowercase()
            return manufacturer.contains("vivo") || manufacturer.contains("iqoo")
        }

        /**
         * Directly triggers Split Screen from the active AccessibilityService instance if connected
         * (matching Smart Edge's PanelAccessibilityService.triggerSplitScreen).
         */
        fun triggerSplitScreen(context: Context, targetPackage: String): Boolean {
            if (!WindowLaunchHelper.isValidPackageName(targetPackage)) return false
            val service = instance
            if (service != null) {
                service.performSplitScreenLaunch(targetPackage)
                return true
            }
            if (!isEnabledInSystemSettings(context)) return false
            return try {
                val intent = Intent(context, MultitaskAccessibilityService::class.java).apply {
                    action = ACTION_SPLIT_SCREEN
                    putExtra(EXTRA_PKG, targetPackage)
                }
                context.startService(intent)
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        isRunning = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_ENTER_SPLIT_SCREEN -> {
                @Suppress("DEPRECATION")
                performGlobalAction(GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN)
            }
            ACTION_SPLIT_SCREEN -> {
                val pkg = intent.getStringExtra(EXTRA_PKG)
                if (pkg != null && WindowLaunchHelper.isValidPackageName(pkg)) {
                    performSplitScreenLaunch(pkg)
                }
            }
        }
        return START_NOT_STICKY
    }

    /**
     * Strategy ported from Smart Edge (PanelAccessibilityService.triggerSplitScreen):
     * - On Vivo/OriginOS/FuntouchOS, GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN blocks/glitches split;
     *   launch directly with split-screen windowing flags & bounds.
     * - On standard AOSP/MIUI/OneUI/ColorOS, call GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN, inspect
     *   whether it succeeded (1000ms settle delay if true, 500ms if false), and launch the
     *   second app from this AccessibilityService context (exempt from Android 14+ BAL blocks).
     */
    fun performSplitScreenLaunch(targetPackage: String) {
        if (!WindowLaunchHelper.isValidPackageName(targetPackage)) return
        if (targetPackage == packageName) return
        if (isVivoDevice()) {
            WindowLaunchHelper.launchSplitScreenTarget(this, targetPackage)
            return
        }

        @Suppress("DEPRECATION")
        val toggled = performGlobalAction(GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN)
        val delayMs = if (toggled) 1000L else 500L
        mainHandler.postDelayed({
            if (isRunning && instance === this) {
                WindowLaunchHelper.launchSplitScreenTarget(this, targetPackage)
            }
        }, delayMs)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val eventPackage = event.packageName?.toString() ?: return
        if (eventPackage.isBlank() || eventPackage in SYSTEM_IGNORED_PACKAGES) return

        currentForegroundPackage = eventPackage
        currentForegroundLabel = AppCache.getEntry(eventPackage)?.label ?: try {
            val appInfo = packageManager.getApplicationInfo(eventPackage, 0)
            packageManager.getApplicationLabel(appInfo).toString()
        } catch (_: Exception) {
            eventPackage
        }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        super.onDestroy()
        mainHandler.removeCallbacksAndMessages(null)
        if (instance === this) {
            instance = null
        }
        isRunning = false
    }

    override fun onUnbind(intent: Intent?): Boolean {
        mainHandler.removeCallbacksAndMessages(null)
        if (instance === this) {
            instance = null
        }
        isRunning = false
        currentForegroundPackage = null
        currentForegroundLabel = null
        return super.onUnbind(intent)
    }
}
