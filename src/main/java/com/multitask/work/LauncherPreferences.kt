package com.multitask.work

import android.content.Context

/**
 * Persists the user's chosen favorite apps (ordered list) and edge bar preferences
 * with high-performance in-memory caching to eliminate redundant disk I/O.
 */
object LauncherPreferences {

    private const val PREFS_NAME = "multitask_launcher_prefs"
    private const val KEY_FAVORITE_APPS = "favorite_apps_ordered"
    private const val KEY_EDGE_BAR_Y = "edge_bar_y_fraction"
    private const val KEY_EDGE_BAR_ON_RIGHT = "edge_bar_on_right"
    private const val DELIMITER = "|"

    // In-memory cache to guarantee 0ms lookups during UI rendering and search
    @Volatile
    private var inMemoryFavorites: MutableList<String>? = null

    // Listeners for real-time synchronization with FloatingService
    private val changeListeners = mutableSetOf<() -> Unit>()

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

    private fun notifyChanged() {
        val listenersCopy = synchronized(changeListeners) { changeListeners.toList() }
        for (l in listenersCopy) {
            try { l.invoke() } catch (_: Exception) {}
        }
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** Returns the favorite package names in the order the user added them (from cache if available). */
    fun getFavoriteApps(context: Context): List<String> {
        val cached = inMemoryFavorites
        if (cached != null) return cached.toList()

        val raw = prefs(context).getString(KEY_FAVORITE_APPS, "") ?: ""
        val list = if (raw.isBlank()) mutableListOf() else raw.split(DELIMITER).filter { it.isNotBlank() }.toMutableList()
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

    // Edge Bar position settings
    fun getEdgeBarYFraction(context: Context): Float =
        prefs(context).getFloat(KEY_EDGE_BAR_Y, 0.35f)

    fun setEdgeBarYFraction(context: Context, fraction: Float) {
        prefs(context).edit().putFloat(KEY_EDGE_BAR_Y, fraction.coerceIn(0.0f, 1.0f)).apply()
    }

    fun isEdgeBarOnRight(context: Context): Boolean =
        prefs(context).getBoolean(KEY_EDGE_BAR_ON_RIGHT, true)

    fun setEdgeBarOnRight(context: Context, onRight: Boolean) {
        prefs(context).edit().putBoolean(KEY_EDGE_BAR_ON_RIGHT, onRight).apply()
    }
}
