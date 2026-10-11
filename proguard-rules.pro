# CodeAssist's Release build type references this file directly, so it must exist even
# though this project has no Gradle to auto-generate one.

# --- HiddenApiBypass ---
# We call this directly (HiddenApiBypass.invoke(...)), so R8 would normally keep it as
# "reachable" -- but its own internal JNI/reflection trampoline can get pruned or renamed if
# R8's optimizer decides parts of it look unused from a static-analysis standpoint. Freeform
# windowing (and Split Screen) both depend on this call succeeding at runtime, so it is kept
# in full, unrenamed, exactly as the ANR/hang without any crash log suggested was happening.
-keep class org.lsposed.hiddenapibypass.** { *; }
-dontwarn org.lsposed.hiddenapibypass.**

# --- This app's own reflection targets ---
# WindowLaunchHelper resolves android.app.ActivityOptions#setLaunchWindowingMode(int) by name
# via getMethod(...) as a pre-Android-P fallback. ActivityOptions itself is a platform class
# R8 never touches, but keeping our own calling code unobfuscated here removes one more
# variable while diagnosing reflection-related failures.
-keep class com.multitask.work.WindowLaunchHelper { *; }
-keep class com.multitask.work.WindowLaunchHelper$* { *; }

# --- App components ---
# proguard-android-optimize.txt already keeps manifest-declared Activity/Service subclasses
# by default, but the accessibility service and tile service are also looked up by the system
# via string references in their manifest <meta-data>/intent-filter entries, so keep them
# explicitly rather than relying only on the default rule set.
-keep class com.multitask.work.MultitaskAccessibilityService { *; }
-keep class com.multitask.work.MultitaskTileService { *; }
-keep class com.multitask.work.FloatingService { *; }

# --- Jetpack Compose ---
# Standard keep rules; Compose's runtime uses reflection for state/slot tables in some paths.
-keep class androidx.compose.runtime.** { *; }
-dontwarn androidx.compose.**
