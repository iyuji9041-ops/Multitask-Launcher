package com.multitask.work

import android.content.Context
import android.content.res.Configuration

/**
 * Persists the user's chosen favorite apps (ordered list), edge bar preferences,
 * quick tile status, and launch mode with in-memory caching to eliminate redundant disk I/O.
 */
object LauncherPreferences {

    private const val PREFS_NAME = "multitask_launcher_prefs"
    private const val KEY_FAVORITE_APPS = "favorite_apps_ordered"
    private const val KEY_INITIALIZED_ALL_APPS = "initialized_all_apps"
    private const val KEY_EDGE_BAR_Y = "edge_bar_y_fraction"
    private const val KEY_EDGE_BAR_Y_LANDSCAPE = "edge_bar_y_fraction_landscape"
    private const val KEY_EDGE_BAR_ON_RIGHT = "edge_bar_on_right"
    private const val KEY_QUICK_TILE_ADDED = "quick_tile_added"
    private const val KEY_DEFAULT_LAUNCH_MODE = "default_launch_mode"
    private const val DELIMITER = "|"

    @Volatile
    private var inMemoryFavorites: MutableList<String>? = null

    private val changeListeners = mutableSetOf<() -> Unit>()
    private val edgeConfigListeners = mutableSetOf<() -> Unit>()
    private val tileStateListeners = mutableSetOf<(Boolean) -> Unit>()

    fun addOnChangeListener(listener: () -> Unit) {
        synchronized(changeListeners) {
            changeListeners.add(listener)
        }
    }

    fun removeOnChangeListener(listener: () -> Unit) {
        synchronized(changeListeners) {
            changeListeners.remove(listener)
        }
    }

    fun addOnEdgeConfigChangeListener(listener: () -> Unit) {
        synchronized(edgeConfigListeners) {
            edgeConfigListeners.add(listener)
        }
    }

    fun removeOnEdgeConfigChangeListener(listener: () -> Unit) {
        synchronized(edgeConfigListeners) {
            edgeConfigListeners.remove(listener)
        }
    }

    fun addOnTileStateListener(listener: (Boolean) -> Unit) {
        synchronized(tileStateListeners) {
            tileStateListeners.add(listener)
        }
    }

    fun removeOnTileStateListener(listener: (Boolean) -> Unit) {
        synchronized(tileStateListeners) {
            tileStateListeners.remove(listener)
        }
    }

    private fun notifyChanged() {
        val listenersCopy = synchronized(changeListeners) { changeListeners.toList() }
        for (l in listenersCopy) {
            try { l.invoke() } catch (_: Exception) {}
        }
    }

    private fun notifyEdgeConfigChanged() {
        val listenersCopy = synchronized(edgeConfigListeners) { edgeConfigListeners.toList() }
        for (l in listenersCopy) {
            try { l.invoke() } catch (_: Exception) {}
        }
    }

    private fun notifyTileStateChanged(added: Boolean) {
        val listenersCopy = synchronized(tileStateListeners) { tileStateListeners.toList() }
        for (l in listenersCopy) {
            try { l.invoke(added) } catch (_: Exception) {}
        }
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** Returns the favorite package names in order (from memory cache if available). */
    fun getFavoriteApps(context: Context): List<String> {
        val cached = inMemoryFavorites
        if (cached != null) return cached.toList()

        val raw = prefs(context).getString(KEY_FAVORITE_APPS, "") ?: ""
        val list = if (raw.isBlank()) {
            mutableListOf()
        } else {
            raw.split(DELIMITER).filter { it.isNotBlank() }.toMutableList()
        }
        inMemoryFavorites = list
        return list.toList()
    }

    fun isFavorite(context: Context, packageName: String): Boolean =
        getFavoriteApps(context).contains(packageName)

    fun addFavorite(context: Context, packageName: String) {
        val current = getFavoriteApps(context).toMutableList()
        if (!current.contains(packageName)) {
            current.add(packageName)
            saveFavorites(context, current)
        }
    }

    fun removeFavorite(context: Context, packageName: String) {
        val current = getFavoriteApps(context).toMutableList()
        if (current.remove(packageName)) {
            saveFavorites(context, current)
        }
    }

    fun toggleFavorite(context: Context, packageName: String): Boolean {
        return if (isFavorite(context, packageName)) {
            removeFavorite(context, packageName)
            false
        } else {
            addFavorite(context, packageName)
            true
        }
    }

    fun addAllFavorites(context: Context, packageNames: List<String>) {
        val current = getFavoriteApps(context).toMutableList()
        var changed = false
        for (pkg in packageNames) {
            if (!current.contains(pkg)) {
                current.add(pkg)
                changed = true
            }
        }
        if (changed) saveFavorites(context, current)
    }

    fun removeAllFavorites(context: Context, packageNames: List<String>) {
        val current = getFavoriteApps(context).toMutableList()
        if (current.removeAll(packageNames.toSet())) {
            saveFavorites(context, current)
        }
    }

    private fun saveFavorites(context: Context, list: List<String>) {
        inMemoryFavorites = list.toMutableList()
        prefs(context).edit().putString(KEY_FAVORITE_APPS, list.joinToString(DELIMITER)).apply()
        notifyChanged()
    }

    fun hasInitializedAllApps(context: Context): Boolean =
        prefs(context).getBoolean(KEY_INITIALIZED_ALL_APPS, false)

    fun setInitializedAllApps(context: Context, initialized: Boolean) {
        prefs(context).edit().putBoolean(KEY_INITIALIZED_ALL_APPS, initialized).apply()
    }

    // Quick Settings Tile added state
    fun isQuickTileAdded(context: Context): Boolean =
        prefs(context).getBoolean(KEY_QUICK_TILE_ADDED, false)

    fun setQuickTileAdded(context: Context, added: Boolean) {
        val p = prefs(context)
        if (p.getBoolean(KEY_QUICK_TILE_ADDED, false) != added) {
            p.edit().putBoolean(KEY_QUICK_TILE_ADDED, added).apply()
        }
        notifyTileStateChanged(added)
    }

    // Default Launch Mode persistence (defaults to FLOATING_FREEFORM)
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

    // Edge Bar position settings (separate portrait & landscape Y fractions, like Smart Edge)
    fun getEdgeBarYFraction(
        context: Context,
        isLandscape: Boolean = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    ): Float {
        return if (isLandscape) {
            prefs(context).getFloat(KEY_EDGE_BAR_Y_LANDSCAPE, 0.50f)
        } else {
            prefs(context).getFloat(KEY_EDGE_BAR_Y, 0.38f)
        }
    }

    fun setEdgeBarYFraction(
        context: Context,
        fraction: Float,
        isLandscape: Boolean = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    ) {
        val key = if (isLandscape) KEY_EDGE_BAR_Y_LANDSCAPE else KEY_EDGE_BAR_Y
        prefs(context).edit().putFloat(key, fraction.coerceIn(0.05f, 0.95f)).apply()
        notifyEdgeConfigChanged()
    }

    fun isEdgeBarOnRight(context: Context): Boolean =
        prefs(context).getBoolean(KEY_EDGE_BAR_ON_RIGHT, true)

    fun setEdgeBarOnRight(context: Context, onRight: Boolean) {
        prefs(context).edit().putBoolean(KEY_EDGE_BAR_ON_RIGHT, onRight).apply()
        notifyEdgeConfigChanged()
    }
}
