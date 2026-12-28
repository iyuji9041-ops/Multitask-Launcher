package com.multitask.work

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

enum class AppCategory(val label: String) {
    ALL("All"),
    DEV("Dev Tools"),
    BROWSERS("Browsers & Net"),
    MEDIA("Media & Social"),
    SYSTEM("System")
}

data class CachedAppEntry(
    val packageName: String,
    val label: String,
    val category: AppCategory,
    val prefersLandscape: Boolean,
    val launchComponent: ComponentName?,
    val iconBitmap: ImageBitmap,
    val iconDrawable: Drawable
)

/**
 * Ultra-fast, thread-safe, 2-stage parallel application cache shared across MainActivity,
 * AppPickerActivity, and FloatingService.
 *
 * Performance design:
 * 1. Priority-loads pinned/first 18 apps concurrently so FloatingService and Quick Launch render
 *    in <100ms instead of stalling until every installed app bitmap is rasterized.
 * 2. Caches launchComponent & prefersLandscape directly from ResolveInfo to eliminate synchronous
 *    PackageManager Binder IPCs when tapping an app in the floating panel.
 */
object AppCache {

    private val loadMutex = Mutex()
    private val entryByPackage = ConcurrentHashMap<String, CachedAppEntry>()
    private val updateListeners = mutableSetOf<(List<CachedAppEntry>) -> Unit>()

    @Volatile
    private var cachedList: List<CachedAppEntry> = emptyList()

    @Volatile
    private var isFullyLoaded: Boolean = false

    fun getCachedList(): List<CachedAppEntry> = cachedList

    fun isComplete(): Boolean = isFullyLoaded

    fun getEntry(packageName: String): CachedAppEntry? = entryByPackage[packageName]

    fun getLabel(context: Context, packageName: String): String {
        return entryByPackage[packageName]?.label ?: WindowLaunchHelper.getAppLabel(context, packageName)
    }

    fun getDrawable(packageName: String): Drawable? = entryByPackage[packageName]?.iconDrawable

    fun getBitmap(packageName: String): ImageBitmap? = entryByPackage[packageName]?.iconBitmap

    fun addUpdateListener(listener: (List<CachedAppEntry>) -> Unit) {
        synchronized(updateListeners) { updateListeners.add(listener) }
    }

    fun removeUpdateListener(listener: (List<CachedAppEntry>) -> Unit) {
        synchronized(updateListeners) { updateListeners.remove(listener) }
    }

    private fun notifyUpdated(entries: List<CachedAppEntry>) {
        val copy = synchronized(updateListeners) { updateListeners.toList() }
        for (l in copy) {
            try { l.invoke(entries) } catch (_: Exception) {}
        }
    }

    suspend fun ensureLoadedAndAutoInitialized(
        context: Context,
        forceRefresh: Boolean = false
    ): List<CachedAppEntry> = withContext(Dispatchers.IO) {
        val apps = loadAllLaunchableApps(context, forceRefresh)
        if (!LauncherPreferences.hasInitializedAllApps(context) && apps.isNotEmpty()) {
            LauncherPreferences.addAllFavorites(context, apps.map { it.packageName })
            LauncherPreferences.setInitializedAllApps(context, true)
        }
        if (!LauncherPreferences.hasInitializedPins(context) && apps.isNotEmpty()) {
            val existingFavs = LauncherPreferences.getFavoriteApps(context)
            val initialPins = if (existingFavs.size in 1..12) {
                existingFavs
            } else {
                // Curate up to 8 diverse pinned apps (non-system apps + utilities first)
                val nonSystem = apps.filter { it.category != AppCategory.SYSTEM }.take(6)
                val remainder = (8 - nonSystem.size).coerceAtLeast(0)
                val extra = apps.filterNot { candidate -> nonSystem.any { it.packageName == candidate.packageName } }
                    .take(remainder)
                (nonSystem + extra).map { it.packageName }
            }
            LauncherPreferences.setPinnedApps(context, initialPins)
            LauncherPreferences.setInitializedPins(context, true)
        }
        apps
    }

    suspend fun loadAllLaunchableApps(
        context: Context,
        forceRefresh: Boolean = false
    ): List<CachedAppEntry> = withContext(Dispatchers.IO) {
        if (!forceRefresh && isFullyLoaded && cachedList.isNotEmpty()) {
            return@withContext cachedList
        }

        loadMutex.withLock {
            if (!forceRefresh && isFullyLoaded && cachedList.isNotEmpty()) {
                return@withLock cachedList
            }
            if (forceRefresh) {
                isFullyLoaded = false
            }

            val appContext = context.applicationContext
            val pm = appContext.packageManager
            val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolvedApps = pm.queryIntentActivities(launcherIntent, PackageManager.MATCH_ALL)

            val uniqueResolved = resolvedApps
                .asSequence()
                .filter { it.activityInfo.packageName != appContext.packageName }
                .distinctBy { it.activityInfo.packageName }
                .toList()

            val pinnedSet = LauncherPreferences.getPinnedApps(appContext).toHashSet()

            // Stage 1: Partition priority (pinned + top 18) vs rest for immediate first paint
            val priorityInfos = uniqueResolved.filter {
                pinnedSet.contains(it.activityInfo.packageName)
            }.ifEmpty { uniqueResolved.take(18) }

            val priorityPkgSet = priorityInfos.map { it.activityInfo.packageName }.toHashSet()
            val remainingInfos = uniqueResolved.filterNot {
                priorityPkgSet.contains(it.activityInfo.packageName)
            }

            val priorityEntries = loadEntriesParallel(pm, priorityInfos, forceRefresh)
            if (priorityEntries.isNotEmpty() && remainingInfos.isNotEmpty()) {
                val sortedPartial = priorityEntries.sortedBy { it.label.lowercase() }
                cachedList = sortedPartial
                notifyUpdated(sortedPartial)
            }

            val remainingEntries = loadEntriesParallel(pm, remainingInfos, forceRefresh)
            val allEntries = (priorityEntries + remainingEntries)
                .distinctBy { it.packageName }
                .sortedBy { it.label.lowercase() }

            cachedList = allEntries
            isFullyLoaded = true
            notifyUpdated(allEntries)
            allEntries
        }
    }

    private suspend fun loadEntriesParallel(
        pm: PackageManager,
        infos: List<ResolveInfo>,
        forceRefresh: Boolean
    ): List<CachedAppEntry> = coroutineScope {
        if (infos.isEmpty()) return@coroutineScope emptyList()
        val semaphore = Semaphore(4)
        infos.map { info ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    buildEntry(pm, info, forceRefresh)
                }
            }
        }.awaitAll().filterNotNull()
    }

    private fun buildEntry(
        pm: PackageManager,
        info: ResolveInfo,
        forceRefresh: Boolean
    ): CachedAppEntry? {
        val actInfo = info.activityInfo
        val pkg = actInfo.packageName
        if (!forceRefresh) {
            entryByPackage[pkg]?.let { return it }
        }

        val label = try {
            info.loadLabel(pm).toString().ifBlank { pkg }
        } catch (_: Exception) {
            pkg
        }
        val drawable = try {
            info.loadIcon(pm)
        } catch (_: Exception) {
            null
        } ?: return null

        val prefersLandscape = when (actInfo.screenOrientation) {
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE,
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
            ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE,
            ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE -> true
            else -> false
        }

        val category = classifyApp(pkg, label, actInfo.applicationInfo)
        val bitmap = drawable.toSafeImageBitmap(84)

        return CachedAppEntry(
            packageName = pkg,
            label = label,
            category = category,
            prefersLandscape = prefersLandscape,
            launchComponent = ComponentName(pkg, actInfo.name),
            iconBitmap = bitmap,
            iconDrawable = drawable
        ).also { entryByPackage[pkg] = it }
    }

    private fun classifyApp(
        pkg: String,
        label: String,
        appInfo: ApplicationInfo?
    ): AppCategory {
        val p = pkg.lowercase()
        val l = label.lowercase()

        if (
            p.contains("termux") || p.contains("acode") || p.contains("apktool") ||
            p.contains("antisplit") || p.contains("github") || p.contains("vscode") ||
            p.contains("aide") || p.contains("androidstudio") || p.contains("adb") ||
            p.contains("shizuku") || p.contains("git") || p.contains("ssh") ||
            p.contains("dev") || p.contains("code") || l.contains("terminal") ||
            l.contains("editor") || l.contains("antigem")
        ) {
            return AppCategory.DEV
        }

        if (
            p.contains("browser") || p.contains("chrome") || p.contains("brave") ||
            p.contains("firefox") || p.contains("opera") || p.contains("edge") ||
            p.contains("duckduckgo") || p.contains("vivaldi") || p.contains("kiwi") ||
            p.contains("cloudflare") || p.contains("vpn") || p.contains("wireguard") ||
            p.contains("tor") || p.contains("net") || l.contains("1.1.1.1")
        ) {
            return AppCategory.BROWSERS
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && appInfo != null) {
            when (appInfo.category) {
                ApplicationInfo.CATEGORY_AUDIO,
                ApplicationInfo.CATEGORY_VIDEO,
                ApplicationInfo.CATEGORY_IMAGE,
                ApplicationInfo.CATEGORY_SOCIAL,
                ApplicationInfo.CATEGORY_GAME -> return AppCategory.MEDIA
                else -> {}
            }
        }

        if (
            p.contains("youtube") || p.contains("music") || p.contains("spotify") ||
            p.contains("whatsapp") || p.contains("telegram") || p.contains("instagram") ||
            p.contains("discord") || p.contains("reddit") || p.contains("camera") ||
            p.contains("gallery") || p.contains("netflix") || p.contains("vlc") ||
            p.contains("mxtech") || p.contains("photos") || p.contains("twitter")
        ) {
            return AppCategory.MEDIA
        }

        val isSystemFlag = appInfo != null && (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
        if (
            isSystemFlag || p.startsWith("com.android.") || p.startsWith("com.miui.") ||
            p.startsWith("com.xiaomi.") || p.startsWith("com.coloros.") ||
            p.startsWith("com.oplus.") || p.startsWith("com.samsung.") ||
            p.contains("calculator") || p.contains("calendar") || p.contains("settings") ||
            p.contains("clock") || p.contains("contacts") || p.contains("dialer") ||
            p.contains("cursor")
        ) {
            return AppCategory.SYSTEM
        }

        return AppCategory.DEV
    }

    suspend fun onPackageChanged(context: Context, packageName: String, removed: Boolean) {
        withContext(Dispatchers.IO) {
            if (removed) {
                entryByPackage.remove(packageName)
                LauncherPreferences.removeFavorite(context, packageName)
                cachedList = cachedList.filterNot { it.packageName == packageName }
                notifyUpdated(cachedList)
            } else {
                entryByPackage.remove(packageName)
                loadAllLaunchableApps(context, forceRefresh = true)
                val pm = context.packageManager
                if (pm.getLaunchIntentForPackage(packageName) != null) {
                    LauncherPreferences.addFavorite(context, packageName)
                }
            }
        }
    }

    internal fun Drawable.toSafeImageBitmap(size: Int = 84): ImageBitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        setBounds(0, 0, size, size)
        draw(canvas)
        return bitmap.asImageBitmap()
    }
}
