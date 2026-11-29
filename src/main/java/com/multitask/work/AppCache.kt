package com.multitask.work

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

data class CachedAppEntry(
    val packageName: String,
    val label: String,
    val iconBitmap: ImageBitmap,
    val iconDrawable: Drawable
)

/**
 * Thread-safe, zero-jank application cache shared across MainActivity tabs, AppPickerActivity,
 * and FloatingService. All PackageManager queries and icon bitmap rasterization run on
 * Dispatchers.IO so UI composition and tab switching stay completely lag-free.
 */
object AppCache {

    private val loadMutex = Mutex()
    private val entryByPackage = ConcurrentHashMap<String, CachedAppEntry>()

    @Volatile
    private var cachedList: List<CachedAppEntry> = emptyList()

    fun getCachedList(): List<CachedAppEntry> = cachedList

    fun getEntry(packageName: String): CachedAppEntry? = entryByPackage[packageName]

    fun getLabel(context: Context, packageName: String): String {
        return entryByPackage[packageName]?.label ?: WindowLaunchHelper.getAppLabel(context, packageName)
    }

    fun getDrawable(packageName: String): Drawable? = entryByPackage[packageName]?.iconDrawable

    fun getBitmap(packageName: String): ImageBitmap? = entryByPackage[packageName]?.iconBitmap

    /**
     * Loads all launchable installed apps on Dispatchers.IO, populates the shared memory cache,
     * and auto-adds all installed apps to LauncherPreferences on initial setup so every app is
     * immediately ready for floating window launch (matching Smart Edge out-of-the-box readiness).
     */
    suspend fun ensureLoadedAndAutoInitialized(
        context: Context,
        forceRefresh: Boolean = false
    ): List<CachedAppEntry> = withContext(Dispatchers.IO) {
        val apps = loadAllLaunchableApps(context, forceRefresh)
        if (!LauncherPreferences.hasInitializedAllApps(context) && apps.isNotEmpty()) {
            LauncherPreferences.addAllFavorites(context, apps.map { it.packageName })
            LauncherPreferences.setInitializedAllApps(context, true)
        }
        apps
    }

    suspend fun loadAllLaunchableApps(
        context: Context,
        forceRefresh: Boolean = false
    ): List<CachedAppEntry> = withContext(Dispatchers.IO) {
        if (!forceRefresh && cachedList.isNotEmpty()) {
            return@withContext cachedList
        }

        loadMutex.withLock {
            if (!forceRefresh && cachedList.isNotEmpty()) {
                return@withLock cachedList
            }

            val appContext = context.applicationContext
            val pm = appContext.packageManager
            val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolvedApps = pm.queryIntentActivities(launcherIntent, PackageManager.MATCH_ALL)

            val entries = resolvedApps
                .asSequence()
                .filter { it.activityInfo.packageName != appContext.packageName }
                .distinctBy { it.activityInfo.packageName }
                .mapNotNull { info ->
                    val pkg = info.activityInfo.packageName
                    val existing = if (!forceRefresh) entryByPackage[pkg] else null
                    if (existing != null) return@mapNotNull existing

                    val label = try {
                        info.loadLabel(pm).toString().ifBlank { pkg }
                    } catch (_: Exception) {
                        pkg
                    }
                    val drawable = try {
                        info.loadIcon(pm)
                    } catch (_: Exception) {
                        null
                    } ?: return@mapNotNull null

                    val bitmap = drawable.toSafeImageBitmap(96)
                    CachedAppEntry(
                        packageName = pkg,
                        label = label,
                        iconBitmap = bitmap,
                        iconDrawable = drawable
                    ).also { entryByPackage[pkg] = it }
                }
                .sortedBy { it.label.lowercase() }
                .toList()

            cachedList = entries
            entries
        }
    }

    suspend fun onPackageChanged(context: Context, packageName: String, removed: Boolean) {
        withContext(Dispatchers.IO) {
            if (removed) {
                entryByPackage.remove(packageName)
                LauncherPreferences.removeFavorite(context, packageName)
                cachedList = cachedList.filterNot { it.packageName == packageName }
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

    internal fun Drawable.toSafeImageBitmap(size: Int = 96): ImageBitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        setBounds(0, 0, size, size)
        draw(canvas)
        return bitmap.asImageBitmap()
    }
}
