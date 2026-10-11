package com.multitask.work

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.text.TextUtils
import android.view.accessibility.AccessibilityEvent

/**
 * Multitask Accessibility Service:
 * 1. Triggers Android split-screen docking via GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN.
 * 2. Monitors the active foreground application package and label so that the user
 *    can transform the currently active app between Fullscreen and Floating Freeform window modes.
 */
class MultitaskAccessibilityService : AccessibilityService() {

    companion object {
        const val ACTION_ENTER_SPLIT_SCREEN = "com.multitask.work.action.ENTER_SPLIT_SCREEN"

        @Volatile
        var isRunning = false
            private set

        @Volatile
        var currentForegroundPackage: String? = null
            private set

        @Volatile
        var currentForegroundLabel: String? = null
            private set

        // Common launcher and system UI package prefixes to filter out so we detect actual user apps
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
         * Checks whether the user has actually flipped this service on in
         * Settings > Accessibility, independent of whether it's connected right now.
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
            val label = currentForegroundLabel ?: WindowLaunchHelper.getAppLabel(context, pkg)
            return Pair(pkg, label)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        isRunning = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_ENTER_SPLIT_SCREEN) {
            @Suppress("DEPRECATION")
            performGlobalAction(GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN)
        }
        return START_NOT_STICKY
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val eventPackage = event.packageName?.toString() ?: return
        if (eventPackage.isBlank() || eventPackage in SYSTEM_IGNORED_PACKAGES) return

        currentForegroundPackage = eventPackage
        try {
            val appInfo = packageManager.getApplicationInfo(eventPackage, 0)
            currentForegroundLabel = packageManager.getApplicationLabel(appInfo).toString()
        } catch (e: Exception) {
            currentForegroundLabel = eventPackage
        }
    }

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        isRunning = false
        currentForegroundPackage = null
        currentForegroundLabel = null
        return super.onUnbind(intent)
    }
}
