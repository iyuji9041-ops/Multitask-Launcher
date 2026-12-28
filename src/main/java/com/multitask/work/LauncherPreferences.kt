package com.multitask.work

import android.content.Context
import android.content.res.Configuration
import com.multitask.work.ui.theme.AppTheme

/**
 * Persists user preferences with in-memory caching for instant UI and FloatingService updates:
 * - Ready Panel Apps & user-curated Pinned Quick Launch apps
 * - Edge handle dock side & separate portrait/landscape Y positions
 * - Quick Settings tile added state
 * - Default launch mode & Floating Overlay grid/list mode
 * - Selected UI Theme Mode (Tonal Bento, Frosted Glass, Soft Neumorph, Monolith Studio)
 */
object LauncherPreferences {

    private const val PREFS_NAME = "multitask_launcher_prefs"
    private const val KEY_FAVORITE_APPS = "favorite_apps_ordered"
    private const val KEY_PINNED_APPS = "pinned_apps_ordered"
    private const val KEY_INITIALIZED_ALL_APPS = "initialized_all_apps"
    private const val KEY_INITIALIZED_PINS = "initialized_pins"
    private const val KEY_EDGE_BAR_Y = "edge_bar_y_fraction"
    private const val KEY_EDGE_BAR_Y_LANDSCAPE = "edge_bar_y_fraction_landscape"
    private const val KEY_EDGE_BAR_ON_RIGHT = "edge_bar_on_right"
    private const val KEY_QUICK_TILE_ADDED = "quick_tile_added"
    private const val KEY_DEFAULT_LAUNCH_MODE = "default_launch_mode"
    private const val KEY_APP_THEME = "app_theme_mode"
    private const val KEY_OVERLAY_GRID_MODE = "overlay_grid_mode"
    private const val DELIMITER = "|"

    @Volatile
    private var inMemoryFavorites: MutableList<String>? = null

    @Volatile
    private var inMemoryPinned: MutableList<String>? = null

    @Volatile
    private var inMemoryTheme: AppTheme? = null

    private val changeListeners = mutableSetOf<() -> Unit>()
    private val edgeConfigListeners = mutableSetOf<() -> Unit>()
    private val tileStateListeners = mutableSetOf<(Boolean) -> Unit>()
    private val themeListeners = mutableSetOf<(AppTheme) -> Unit>()

    fun addOnChangeListener(listener: () -> Unit) {
        synchronized(changeListeners) { changeListeners.add(listener) }
    }

    fun removeOnChangeListener(listener: () -> Unit) {
        synchronized(changeListeners) { changeListeners.remove(listener) }
    }

    fun addOnEdgeConfigChangeListener(listener: () -> Unit) {
        synchronized(edgeConfigListeners) { edgeConfigListeners.add(listener) }
    }

    fun removeOnEdgeConfigChangeListener(listener: () -> Unit) {
        synchronized(edgeConfigListeners) { edgeConfigListeners.remove(listener) }
    }

    fun addOnTileStateListener(listener: (Boolean) -> Unit) {
        synchronized(tileStateListeners) { tileStateListeners.add(listener) }
    }

    fun removeOnTileStateListener(listener: (Boolean) -> Unit) {
        synchronized(tileStateListeners) { tileStateListeners.remove(listener) }
    }

    fun addOnThemeChangeListener(listener: (AppTheme) -> Unit) {
        synchronized(themeListeners) { themeListeners.add(listener) }
    }

    fun removeOnThemeChangeListener(listener: (AppTheme) -> Unit) {
        synchronized(themeListeners) { themeListeners.remove(listener) }
    }

    private fun notifyChanged() {
        val copy = synchronized(changeListeners) { changeListeners.toList() }
        for (l in copy) {
            try { l.invoke() } catch (_: Exception) {}
        }
    }

    private fun notifyEdgeConfigChanged() {
        val copy = synchronized(edgeConfigListeners) { edgeConfigListeners.toList() }
        for (l in copy) {
            try { l.invoke() } catch (_: Exception) {}
        }
    }

    private fun notifyTileStateChanged(added: Boolean) {
        val copy = synchronized(tileStateListeners) { tileStateListeners.toList() }
        for (l in copy) {
            try { l.invoke(added) } catch (_: Exception) {}
        }
    }

    private fun notifyThemeChanged(theme: AppTheme) {
        val copy = synchronized(themeListeners) { themeListeners.toList() }
        for (l in copy) {
            try { l.invoke(theme) } catch (_: Exception) {}
        }
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val prefsLock = Any()

    // ----- Ready / Panel Apps (all launchable apps on device) -----

    fun getFavoriteApps(context: Context): List<String> = synchronized(prefsLock) {
        val cached = inMemoryFavorites
        if (cached != null) return cached.toList()

        val raw = prefs(context).getString(KEY_FAVORITE_APPS, "") ?: ""
        val list = if (raw.isBlank()) {
            mutableListOf()
        } else {
            raw.split(DELIMITER).filter { it.isNotBlank() }.toMutableList()
        }
        inMemoryFavorites = list
        list.toList()
    }

    fun isFavorite(context: Context, packageName: String): Boolean =
        getFavoriteApps(context).contains(packageName)

    fun addFavorite(context: Context, packageName: String) {
        val changed = synchronized(prefsLock) {
            val current = getFavoriteAppsLocked(context)
            if (!current.contains(packageName)) {
                current.add(packageName)
                saveFavoritesLocked(context, current)
                true
            } else {
                false
            }
        }
        if (changed) notifyChanged()
    }

    fun removeFavorite(context: Context, packageName: String) {
        val changed = synchronized(prefsLock) {
            val current = getFavoriteAppsLocked(context)
            val removedFav = current.remove(packageName)
            if (removedFav) saveFavoritesLocked(context, current)
            val pinned = getPinnedAppsLocked(context)
            val removedPin = pinned.remove(packageName)
            if (removedPin) savePinnedLocked(context, pinned)
            removedFav || removedPin
        }
        if (changed) notifyChanged()
    }

    fun toggleFavorite(context: Context, packageName: String): Boolean {
        val result = synchronized(prefsLock) {
            val current = getFavoriteAppsLocked(context)
            val added = if (current.contains(packageName)) {
                current.remove(packageName)
                false
            } else {
                current.add(packageName)
                true
            }
            saveFavoritesLocked(context, current)
            added
        }
        notifyChanged()
        return result
    }

    fun addAllFavorites(context: Context, packageNames: List<String>) {
        val changed = synchronized(prefsLock) {
            val current = getFavoriteAppsLocked(context)
            val set = current.toHashSet()
            var didChange = false
            for (pkg in packageNames) {
                if (set.add(pkg)) {
                    current.add(pkg)
                    didChange = true
                }
            }
            if (didChange) saveFavoritesLocked(context, current)
            didChange
        }
        if (changed) notifyChanged()
    }

    fun removeAllFavorites(context: Context, packageNames: List<String>) {
        val changed = synchronized(prefsLock) {
            val current = getFavoriteAppsLocked(context)
            val pkgSet = packageNames.toSet()
            val didChange = current.removeAll(pkgSet)
            if (didChange) saveFavoritesLocked(context, current)
            didChange
        }
        if (changed) notifyChanged()
    }

    private fun getFavoriteAppsLocked(context: Context): MutableList<String> {
        val cached = inMemoryFavorites
        if (cached != null) return cached
        val raw = prefs(context).getString(KEY_FAVORITE_APPS, "") ?: ""
        return (if (raw.isBlank()) mutableListOf() else raw.split(DELIMITER).filter { it.isNotBlank() }.toMutableList())
            .also { inMemoryFavorites = it }
    }

    private fun saveFavoritesLocked(context: Context, list: MutableList<String>) {
        inMemoryFavorites = list
        prefs(context).edit().putString(KEY_FAVORITE_APPS, list.joinToString(DELIMITER)).apply()
    }

    // ----- Pinned Quick Launch & Top-of-Panel Apps -----

    fun getPinnedApps(context: Context): List<String> = synchronized(prefsLock) {
        getPinnedAppsLocked(context).toList()
    }

    private fun getPinnedAppsLocked(context: Context): MutableList<String> {
        val cached = inMemoryPinned
        if (cached != null) return cached
        val raw = prefs(context).getString(KEY_PINNED_APPS, "") ?: ""
        return (if (raw.isBlank()) mutableListOf() else raw.split(DELIMITER).filter { it.isNotBlank() }.toMutableList())
            .also { inMemoryPinned = it }
    }

    fun isPinned(context: Context, packageName: String): Boolean =
        getPinnedApps(context).contains(packageName)

    fun togglePinned(context: Context, packageName: String): Boolean {
        val added = synchronized(prefsLock) {
            val current = getPinnedAppsLocked(context)
            val isAdding: Boolean
            if (current.contains(packageName)) {
                current.remove(packageName)
                isAdding = false
            } else {
                current.add(packageName)
                val favs = getFavoriteAppsLocked(context)
                if (!favs.contains(packageName)) {
                    favs.add(packageName)
                    saveFavoritesLocked(context, favs)
                }
                isAdding = true
            }
            savePinnedLocked(context, current)
            isAdding
        }
        notifyChanged()
        return added
    }

    fun removePinned(context: Context, packageName: String) {
        val changed = synchronized(prefsLock) {
            val current = getPinnedAppsLocked(context)
            val didChange = current.remove(packageName)
            if (didChange) savePinnedLocked(context, current)
            didChange
        }
        if (changed) notifyChanged()
    }

    fun setPinnedApps(context: Context, packageNames: List<String>) {
        synchronized(prefsLock) {
            savePinnedLocked(context, packageNames.distinct().toMutableList())
        }
        notifyChanged()
    }

    private fun savePinnedLocked(context: Context, list: MutableList<String>) {
        inMemoryPinned = list
        prefs(context).edit().putString(KEY_PINNED_APPS, list.joinToString(DELIMITER)).apply()
    }

    fun hasInitializedAllApps(context: Context): Boolean =
        prefs(context).getBoolean(KEY_INITIALIZED_ALL_APPS, false)

    fun setInitializedAllApps(context: Context, initialized: Boolean) {
        prefs(context).edit().putBoolean(KEY_INITIALIZED_ALL_APPS, initialized).apply()
    }

    fun hasInitializedPins(context: Context): Boolean =
        prefs(context).getBoolean(KEY_INITIALIZED_PINS, false)

    fun setInitializedPins(context: Context, initialized: Boolean) {
        prefs(context).edit().putBoolean(KEY_INITIALIZED_PINS, initialized).apply()
    }

    // ----- Quick Settings Tile State -----

    fun isQuickTileAdded(context: Context): Boolean =
        prefs(context).getBoolean(KEY_QUICK_TILE_ADDED, false)

    fun setQuickTileAdded(context: Context, added: Boolean) {
        val p = prefs(context)
        if (p.getBoolean(KEY_QUICK_TILE_ADDED, false) != added) {
            p.edit().putBoolean(KEY_QUICK_TILE_ADDED, added).apply()
        }
        notifyTileStateChanged(added)
    }

    // ----- Default Launch Mode & Overlay View Mode -----

    fun getDefaultLaunchMode(context: Context): WindowLaunchHelper.LaunchMode {
        val savedName = prefs(context).getString(
            KEY_DEFAULT_LAUNCH_MODE,
            WindowLaunchHelper.LaunchMode.FLOATING_FREEFORM.name
        )
        return WindowLaunchHelper.LaunchMode.entries.firstOrNull { it.name == savedName }
            ?: WindowLaunchHelper.LaunchMode.FLOATING_FREEFORM
    }

    fun setDefaultLaunchMode(context: Context, mode: WindowLaunchHelper.LaunchMode) {
        prefs(context).edit().putString(KEY_DEFAULT_LAUNCH_MODE, mode.name).apply()
    }

    fun isOverlayGridMode(context: Context): Boolean =
        prefs(context).getBoolean(KEY_OVERLAY_GRID_MODE, false)

    fun setOverlayGridMode(context: Context, gridMode: Boolean) {
        prefs(context).edit().putBoolean(KEY_OVERLAY_GRID_MODE, gridMode).apply()
    }

    // ----- Theme Mode Selection -----

    fun getAppTheme(context: Context): AppTheme {
        val cached = inMemoryTheme
        if (cached != null) return cached
        val key = prefs(context).getString(KEY_APP_THEME, AppTheme.FROSTED_GLASS.key)
        return AppTheme.fromKey(key).also { inMemoryTheme = it }
    }

    fun setAppTheme(context: Context, theme: AppTheme) {
        if (inMemoryTheme != theme) {
            inMemoryTheme = theme
            prefs(context).edit().putString(KEY_APP_THEME, theme.key).apply()
            notifyThemeChanged(theme)
        }
    }

    // ----- Edge Bar Position Settings (portrait & landscape separated) -----

    fun getEdgeBarYFraction(
        context: Context,
        isLandscape: Boolean = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    ): Float {
        return if (isLandscape) {
            prefs(context).getFloat(KEY_EDGE_BAR_Y_LANDSCAPE, 0.46f)
        } else {
            prefs(context).getFloat(KEY_EDGE_BAR_Y, 0.28f)
        }
    }

    fun setEdgeBarYFraction(
        context: Context,
        fraction: Float,
        isLandscape: Boolean = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    ) {
        val key = if (isLandscape) KEY_EDGE_BAR_Y_LANDSCAPE else KEY_EDGE_BAR_Y
        prefs(context).edit().putFloat(key, fraction.coerceIn(0.10f, 0.90f)).apply()
        notifyEdgeConfigChanged()
    }

    fun isEdgeBarOnRight(context: Context): Boolean =
        prefs(context).getBoolean(KEY_EDGE_BAR_ON_RIGHT, true)

    fun setEdgeBarOnRight(context: Context, onRight: Boolean) {
        prefs(context).edit().putBoolean(KEY_EDGE_BAR_ON_RIGHT, onRight).apply()
        notifyEdgeConfigChanged()
    }
}
