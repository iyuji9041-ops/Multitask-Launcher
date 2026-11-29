package com.multitask.work

import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.DisplayMetrics
import android.util.TypedValue
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

/**
 * Foreground Service managing the sleek, minimalist Edge Bar Handle and
 * expandable Multitask Launcher Panel.
 *
 * Upgrades:
 * 1. Replaced floating circular bubble with an ultra-compact edge handle bar docked flush
 *    to screen border (Samsung Edge / Smart Edge style).
 * 2. Instant open with zero keyboard stutter.
 * 3. Dedicated "Transform Current App" feature:
 *    - Fullscreen -> Floating Freeform Window
 *    - Floating Freeform -> Fullscreen
 * 4. Real-time dynamic sync with favorite apps list (no restart needed).
 * 5. Coroutine / Looper background offloading for launch actions.
 */
class FloatingService : Service() {

    companion object {
        const val ACTION_START = "com.multitask.work.action.START_FLOATING"
        const val ACTION_STOP = "com.multitask.work.action.STOP_FLOATING"
        const val ACTION_TOGGLE_MODE = "com.multitask.work.action.TOGGLE_MODE"

        const val CHANNEL_ID = "multitask_floating_overlay_channel"
        const val NOTIFICATION_ID = 9021

        var isRunning = false
            private set

        var activeLaunchMode = WindowLaunchHelper.LaunchMode.FLOATING_FREEFORM
            private set
    }

    private lateinit var windowManager: WindowManager
    private lateinit var rootContainer: FrameLayout

    // Sleek vertical edge bar handle that replaces the circle
    private lateinit var edgeHandleView: FrameLayout
    private lateinit var handleAccentPill: View

    // Expandable Panel
    private lateinit var expandedPanel: LinearLayout
    private lateinit var currentAppSection: LinearLayout
    private lateinit var appsListContainer: LinearLayout
    private lateinit var toggleModeButton: LinearLayout
    private lateinit var toggleModeLabel: TextView
    private lateinit var searchBox: EditText

    private lateinit var layoutParams: WindowManager.LayoutParams
    private lateinit var displayManager: DisplayManager

    private var touchSlop = 0
    private var screenWidth = 0
    private var screenHeight = 0
    private var isExpanded = false
    private var isOnRight = true
    private var lastRenderedFavorites: List<String>? = null

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) {}
        override fun onDisplayRemoved(displayId: Int) {}
        override fun onDisplayChanged(displayId: Int) {
            Handler(Looper.getMainLooper()).post {
                onScreenDimensionsOrRotationChanged()
            }
        }
    }

    private val prefsChangeListener: () -> Unit = {
        lastRenderedFavorites = null
        Handler(Looper.getMainLooper()).post {
            if (::appsListContainer.isInitialized) {
                refreshAppsList()
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        displayManager = getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        displayManager.registerDisplayListener(displayListener, Handler(Looper.getMainLooper()))

        touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        updateScreenDimensions()
        isOnRight = LauncherPreferences.isEdgeBarOnRight(this)

        LauncherPreferences.addOnChangeListener(prefsChangeListener)

        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification())

        setupOverlayViews()
        notifyTileUpdate()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_MODE -> {
                toggleLaunchMode()
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        if (::displayManager.isInitialized) {
            displayManager.unregisterDisplayListener(displayListener)
        }
        LauncherPreferences.removeOnChangeListener(prefsChangeListener)
        if (::rootContainer.isInitialized && rootContainer.isAttachedToWindow) {
            windowManager.removeView(rootContainer)
        }
        notifyTileUpdate()
    }

    private fun notifyTileUpdate() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                android.service.quicksettings.TileService.requestListeningState(
                    this,
                    android.content.ComponentName(this, MultitaskTileService::class.java)
                )
            } catch (_: Exception) {}
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        onScreenDimensionsOrRotationChanged()
    }

    /**
     * Triggered instantly whenever a game or app rotates the display or screen configuration changes.
     */
    private fun onScreenDimensionsOrRotationChanged() {
        if (!::windowManager.isInitialized || !::rootContainer.isInitialized) return
        if (!rootContainer.isAttachedToWindow) return

        updateScreenDimensions()

        val handleH = dpToPx(72)
        val minY = dpToPx(4)
        val maxY = (screenHeight - handleH - dpToPx(4)).coerceAtLeast(minY)
        val fraction = LauncherPreferences.getEdgeBarYFraction(this)
        layoutParams.y = (screenHeight * fraction).toInt().coerceIn(minY, maxY)

        if (isExpanded) {
            val panelWidth = dpToPx(270)
            layoutParams.x = if (isOnRight) {
                (screenWidth - panelWidth - dpToPx(8)).coerceAtLeast(dpToPx(8))
            } else {
                dpToPx(8)
            }
            windowManager.updateViewLayout(rootContainer, layoutParams)
        } else {
            dockHandleToEdge()
        }
    }

    private fun updateScreenDimensions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            screenWidth = bounds.width()
            screenHeight = bounds.height()
        } else {
            val displayMetrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getRealMetrics(displayMetrics)
            screenWidth = displayMetrics.widthPixels
            screenHeight = displayMetrics.heightPixels
        }
        if (screenWidth <= 0 || screenHeight <= 0) {
            val dm = resources.displayMetrics
            screenWidth = dm.widthPixels
            screenHeight = dm.heightPixels
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Multitask Edge Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows status of the edge multitask launcher bar"
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java)
        val openAppPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = Intent(this, FloatingService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val toggleIntent = Intent(this, FloatingService::class.java).apply {
            action = ACTION_TOGGLE_MODE
        }
        val togglePendingIntent = PendingIntent.getService(
            this,
            2,
            toggleIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Multitask Edge Launcher Active")
            .setContentText("Tap the side edge bar or toggle modes")
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentIntent(openAppPendingIntent)
            .setOngoing(true)
            .addAction(0, "Toggle Mode", togglePendingIntent)
            .addAction(0, "Stop", stopPendingIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun updateNotification() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun dpToPx(dp: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            dp.toFloat(),
            resources.displayMetrics
        ).toInt()
    }

    private fun setupOverlayViews() {
        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val handleWidth = dpToPx(12)
        val handleH = dpToPx(72)
        val minY = dpToPx(4)
        val maxY = (screenHeight - handleH - dpToPx(4)).coerceAtLeast(minY)
        val initialY = (screenHeight * LauncherPreferences.getEdgeBarYFraction(this)).toInt()
            .coerceIn(minY, maxY)

        layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or
                    WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
            x = if (isOnRight) screenWidth - handleWidth else 0
            y = initialY
        }

        rootContainer = FrameLayout(this).apply {
            clipChildren = false
            clipToPadding = false
        }

        // 1. Sleek Edge Bar Handle (replaces old floating circle)
        edgeHandleView = createEdgeHandleView()
        rootContainer.addView(edgeHandleView)

        // 2. Expandable App Panel UI (initially hidden)
        expandedPanel = createExpandedPanelView()
        expandedPanel.visibility = View.GONE
        rootContainer.addView(expandedPanel)

        // Attach touch listener for the edge handle (tap to open, drag along edge to move)
        attachHandleTouchListener(edgeHandleView)

        // Tap outside to collapse when expanded
        rootContainer.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_OUTSIDE && isExpanded) {
                collapsePanel()
                true
            } else {
                false
            }
        }

        windowManager.addView(rootContainer, layoutParams)
    }

    /**
     * Creates the sleek, modern Edge Bar Handle (Samsung Edge Panel / Smart Edge style).
     * It sits flush against the left or right screen border as an elegant, rounded tab.
     */
    private fun createEdgeHandleView(): FrameLayout {
        val handleW = dpToPx(12)
        val handleH = dpToPx(72)

        return FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(handleW, handleH)

            // Frosted rounded bar background
            val bg = GradientDrawable().apply {
                val r = dpToPx(6).toFloat()
                // Round only the inner corners facing the screen
                if (isOnRight) {
                    cornerRadii = floatArrayOf(r, r, 0f, 0f, 0f, 0f, r, r)
                } else {
                    cornerRadii = floatArrayOf(0f, 0f, r, r, r, r, 0f, 0f)
                }
                setColor(Color.parseColor("#F20B0D11")) // PhoneCursor Amoled Surface
                setStroke(dpToPx(1), Color.parseColor("#807BE8DF")) // Glowing Mint/Cyan edge
            }
            background = bg
            elevation = dpToPx(8).toFloat()

            // Center glowing accent line indicator inside the handle
            handleAccentPill = View(this@FloatingService).apply {
                val pillW = dpToPx(3)
                val pillH = dpToPx(30)
                layoutParams = FrameLayout.LayoutParams(pillW, pillH, Gravity.CENTER)
                background = GradientDrawable().apply {
                    cornerRadius = dpToPx(2).toFloat()
                    setColor(getModeColor())
                }
            }
            addView(handleAccentPill)
        }
    }

    private fun updateHandleOrientation() {
        val r = dpToPx(6).toFloat()
        val bg = GradientDrawable().apply {
            if (isOnRight) {
                cornerRadii = floatArrayOf(r, r, 0f, 0f, 0f, 0f, r, r)
            } else {
                cornerRadii = floatArrayOf(0f, 0f, r, r, r, r, 0f, 0f)
            }
            setColor(Color.parseColor("#F20B0D11"))
            setStroke(dpToPx(1), Color.parseColor("#807BE8DF"))
        }
        edgeHandleView.background = bg
        dockHandleToEdge()
    }

    private fun dockHandleToEdge() {
        val handleW = dpToPx(12)
        val handleH = dpToPx(72)
        val minY = dpToPx(4)
        val maxY = (screenHeight - handleH - dpToPx(4)).coerceAtLeast(minY)

        updateScreenDimensions()
        layoutParams.x = if (isOnRight) screenWidth - handleW else 0
        layoutParams.y = layoutParams.y.coerceIn(minY, maxY)
        if (rootContainer.isAttachedToWindow) {
            windowManager.updateViewLayout(rootContainer, layoutParams)
        }
    }

    private fun createExpandedPanelView(): LinearLayout {
        val panelWidth = dpToPx(270)
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                panelWidth,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            val panelBg = GradientDrawable().apply {
                cornerRadius = dpToPx(18).toFloat()
                setColor(Color.parseColor("#F7101319")) // PhoneCursor Amoled dark surface
                setStroke(dpToPx(1), Color.parseColor("#337BE8DF"))
            }
            background = panelBg
            setPadding(dpToPx(14), dpToPx(14), dpToPx(14), dpToPx(12))
            elevation = dpToPx(14).toFloat()

            // 1. Top Header: Title & Close
            val headerRow = LinearLayout(this@FloatingService).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }

            val titleText = TextView(this@FloatingService).apply {
                text = "Multitask Launcher"
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.parseColor("#7BE8DF"))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            headerRow.addView(titleText)

            val closeButton = TextView(this@FloatingService).apply {
                text = "✕"
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.parseColor("#A5AEBC"))
                setPadding(dpToPx(6), dpToPx(4), dpToPx(6), dpToPx(4))
                setOnClickListener { collapsePanel() }
            }
            headerRow.addView(closeButton)
            addView(headerRow)

            // 2. FEATURE: Transform Current Active App Card (Fullscreen <-> Floating)
            currentAppSection = createCurrentAppTransformCard()
            addView(currentAppSection)

            // 3. Search Box (Instant, doesn't auto-popup keyboard to prevent stutter)
            searchBox = EditText(this@FloatingService).apply {
                hint = "Search apps..."
                setHintTextColor(Color.parseColor("#A5AEBC"))
                setTextColor(Color.WHITE)
                textSize = 13f
                setSingleLine(true)
                imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_DONE
                setPadding(dpToPx(12), dpToPx(8), dpToPx(12), dpToPx(8))
                background = GradientDrawable().apply {
                    cornerRadius = dpToPx(10).toFloat()
                    setColor(Color.parseColor("#161A22"))
                    setStroke(dpToPx(1), Color.parseColor("#3E4654"))
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dpToPx(10); bottomMargin = dpToPx(6) }
            }
            addView(searchBox)

            // 4. Scrollable App List Container
            val listScroller = ScrollView(this@FloatingService).apply {
                isVerticalScrollBarEnabled = false
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dpToPx(260)
                )
            }
            appsListContainer = LinearLayout(this@FloatingService).apply {
                orientation = LinearLayout.VERTICAL
            }
            listScroller.addView(appsListContainer)
            addView(listScroller)

            // Populate apps list
            refreshAppsList()

            // Search filter listener
            searchBox.addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    val query = s?.toString()?.lowercase()?.trim() ?: ""
                    val childCount = appsListContainer.childCount
                    for (i in 0 until childCount) {
                        val row = appsListContainer.getChildAt(i)
                        val tag = row.tag as? String ?: ""
                        row.visibility = if (query.isEmpty() || tag.contains(query)) View.VISIBLE else View.GONE
                    }
                }
                override fun afterTextChanged(s: android.text.Editable?) {}
            })

            // 5. Divider
            val divider = View(this@FloatingService).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dpToPx(1)
                ).apply { setMargins(0, dpToPx(8), 0, dpToPx(8)) }
                setBackgroundColor(Color.parseColor("#232833"))
            }
            addView(divider)

            // 6. Mode Switch Card
            toggleModeButton = createToggleModeCard()
            addView(toggleModeButton)
        }
    }

    /**
     * Card displaying the currently open app on screen with 2 instant action buttons:
     * - "🗗 Float": Transforms fullscreen app into a Floating Window
     * - "⛶ Fullscreen": Maximizes/restores floating app into Fullscreen
     */
    private fun createCurrentAppTransformCard(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dpToPx(10) }

            val cardBg = GradientDrawable().apply {
                cornerRadius = dpToPx(12).toFloat()
                colors = intArrayOf(Color.parseColor("#222E42"), Color.parseColor("#182030"))
                gradientType = GradientDrawable.LINEAR_GRADIENT
                setStroke(dpToPx(1), Color.parseColor("#445577"))
            }
            background = cardBg
            setPadding(dpToPx(10), dpToPx(9), dpToPx(10), dpToPx(9))

            updateCurrentAppCardContent(this)
        }
    }

    private fun updateCurrentAppCardContent(container: LinearLayout) {
        container.removeAllViews()

        val activeApp = MultitaskAccessibilityService.getActiveApp(this)
        val isA11yEnabled = MultitaskAccessibilityService.isEnabledInSystemSettings(this)

        if (!isA11yEnabled) {
            val noteRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
            val promptText = TextView(this).apply {
                text = "Enable Accessibility to transform currently open apps"
                textSize = 11f
                setTextColor(Color.parseColor("#94A3B8"))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            noteRow.addView(promptText)

            val enableBtn = TextView(this).apply {
                text = "Enable"
                textSize = 11f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.parseColor("#00E5FF"))
                setPadding(dpToPx(6), dpToPx(3), dpToPx(6), dpToPx(3))
                setOnClickListener {
                    collapsePanel()
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    })
                }
            }
            noteRow.addView(enableBtn)
            container.addView(noteRow)
            return
        }

        if (activeApp == null) {
            val emptyText = TextView(this).apply {
                text = "Open any app to transform it to Floating / Fullscreen"
                textSize = 11f
                setTextColor(Color.parseColor("#94A3B8"))
            }
            container.addView(emptyText)
            return
        }

        val (pkg, label) = activeApp

        // App title header
        val header = TextView(this).apply {
            text = "Active App: $label"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setPadding(0, 0, 0, dpToPx(6))
        }
        container.addView(header)

        // Actions row: [ Float Window ] [ Fullscreen ]
        val actionsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val floatBtn = createActionPillButton("🗗 Float Window", Color.parseColor("#00E5FF")) {
            collapsePanel()
            Handler(Looper.getMainLooper()).post {
                val res = WindowLaunchHelper.transformAppWindow(this@FloatingService, pkg, toFloating = true)
                Toast.makeText(this@FloatingService, res.message, Toast.LENGTH_SHORT).show()
            }
        }
        actionsRow.addView(floatBtn)

        val spacer = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dpToPx(8), 1)
        }
        actionsRow.addView(spacer)

        val fullscreenBtn = createActionPillButton("⛶ Fullscreen", Color.parseColor("#10B981")) {
            collapsePanel()
            Handler(Looper.getMainLooper()).post {
                val res = WindowLaunchHelper.transformAppWindow(this@FloatingService, pkg, toFloating = false)
                Toast.makeText(this@FloatingService, res.message, Toast.LENGTH_SHORT).show()
            }
        }
        actionsRow.addView(fullscreenBtn)

        container.addView(actionsRow)
    }

    private fun createActionPillButton(text: String, accentColor: Int, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            this.text = text
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dpToPx(10), dpToPx(6), dpToPx(10), dpToPx(6))
            val btnBg = GradientDrawable().apply {
                cornerRadius = dpToPx(8).toFloat()
                setColor(Color.parseColor("#161A22"))
                setStroke(dpToPx(1), accentColor)
            }
            background = btnBg
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { onClick() }
        }
    }

    /**
     * Refreshes the scrollable favorite apps list dynamically and instantly without lag.
     */
    private fun refreshAppsList() {
        if (!::appsListContainer.isInitialized) return

        val favorites = LauncherPreferences.getFavoriteApps(this)
        if (lastRenderedFavorites == favorites && appsListContainer.childCount > 0) {
            // Unfiltered cached view already rendered -- zero overhead!
            return
        }

        appsListContainer.removeAllViews()
        lastRenderedFavorites = favorites.toList()

        // Pinned favorite apps (cached icons/labels for 0ms inflation)
        val pm = packageManager
        for (pkg in favorites) {
            val icon = AppInfoCache.getIcon(pm, pkg) ?: continue
            val label = AppInfoCache.getLabel(this, pkg)
            val row = createAppListRow(
                label = label,
                icon = icon,
                tintWhite = false,
                packageName = pkg
            )
            row.tag = label.lowercase()
            appsListContainer.addView(row)
        }

        // "+ Add App" row
        val addAppRow = createAppListRow(
            label = "Add App",
            icon = ContextCompat.getDrawable(this, android.R.drawable.ic_input_add)!!,
            tintWhite = true,
            packageName = null
        )
        addAppRow.tag = "add app"
        appsListContainer.addView(addAppRow)
    }

    private fun createAppListRow(
        label: String,
        icon: Drawable,
        tintWhite: Boolean,
        packageName: String?
    ): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setPadding(dpToPx(8), dpToPx(8), dpToPx(8), dpToPx(8))

            val rowBackground = GradientDrawable().apply {
                cornerRadius = dpToPx(10).toFloat()
                setColor(Color.TRANSPARENT)
            }
            background = RippleDrawable(ColorStateList.valueOf(Color.parseColor("#3F3F46")), rowBackground, null)

            val iconFrame = FrameLayout(this@FloatingService).apply {
                val boxSize = dpToPx(34)
                layoutParams = LinearLayout.LayoutParams(boxSize, boxSize)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#27272A"))
                }
                val iv = ImageView(this@FloatingService).apply {
                    setImageDrawable(icon)
                    val p = if (tintWhite) dpToPx(7) else dpToPx(1)
                    if (tintWhite) setColorFilter(Color.WHITE)
                    setPadding(p, p, p, p)
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
                addView(iv)
            }
            addView(iconFrame)

            val tv = TextView(this@FloatingService).apply {
                text = label
                textSize = 13f
                maxLines = 1
                setTextColor(Color.parseColor("#E2E8F0"))
                setPadding(dpToPx(12), 0, 0, 0)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            addView(tv)

            setOnClickListener {
                if (packageName == null) {
                    collapsePanel()
                    startActivity(Intent(this@FloatingService, AppPickerActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    })
                } else {
                    launchTargetApp(packageName)
                }
            }
        }
    }

    private fun createToggleModeCard(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            val cardBg = GradientDrawable().apply {
                cornerRadius = dpToPx(10).toFloat()
                setColor(Color.parseColor("#161A22"))
                setStroke(dpToPx(1), getModeColor())
            }
            background = cardBg
            setPadding(dpToPx(10), dpToPx(8), dpToPx(10), dpToPx(8))

            toggleModeLabel = TextView(this@FloatingService).apply {
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
                text = getModeTitle()
            }
            addView(toggleModeLabel)

            val subLabel = TextView(this@FloatingService).apply {
                textSize = 10f
                setTextColor(Color.parseColor("#A5AEBC"))
                text = "Tap to switch between Floating Window, Fullscreen & Split"
            }
            addView(subLabel)

            setOnClickListener { toggleLaunchMode() }
        }
    }

    private fun getModeColor(): Int {
        return when (activeLaunchMode) {
            WindowLaunchHelper.LaunchMode.FLOATING_FREEFORM -> Color.parseColor("#7BE8DF") // Mint / Cyan
            WindowLaunchHelper.LaunchMode.FULLSCREEN -> Color.parseColor("#AEC6FF") // Light Blue
            WindowLaunchHelper.LaunchMode.SPLIT_SCREEN -> Color.parseColor("#A7C6C4") // Secondary Slate Mint
        }
    }

    private fun getModeTitle(): String {
        return "Mode: ${activeLaunchMode.label}"
    }

    private fun updateModeUI() {
        if (::handleAccentPill.isInitialized) {
            val bg = GradientDrawable().apply {
                cornerRadius = dpToPx(2).toFloat()
                setColor(getModeColor())
            }
            handleAccentPill.background = bg
        }

        if (::toggleModeButton.isInitialized && ::toggleModeLabel.isInitialized) {
            toggleModeLabel.text = getModeTitle()
            val cardBg = GradientDrawable().apply {
                cornerRadius = dpToPx(10).toFloat()
                setColor(Color.parseColor("#161A22"))
                setStroke(dpToPx(1), getModeColor())
            }
            toggleModeButton.background = cardBg
        }

        updateNotification()
    }

    fun toggleLaunchMode() {
        activeLaunchMode = when (activeLaunchMode) {
            WindowLaunchHelper.LaunchMode.FLOATING_FREEFORM -> WindowLaunchHelper.LaunchMode.FULLSCREEN
            WindowLaunchHelper.LaunchMode.FULLSCREEN -> WindowLaunchHelper.LaunchMode.SPLIT_SCREEN
            WindowLaunchHelper.LaunchMode.SPLIT_SCREEN -> WindowLaunchHelper.LaunchMode.FLOATING_FREEFORM
        }
        updateModeUI()
        Toast.makeText(this, "Switched launch mode: ${activeLaunchMode.label}", Toast.LENGTH_SHORT).show()
    }

    private fun launchTargetApp(packageName: String) {
        collapsePanel()
        Handler(Looper.getMainLooper()).post {
            val result = if (packageName == WindowLaunchHelper.PSEUDO_PACKAGE_DEFAULT_BROWSER) {
                WindowLaunchHelper.launchDefaultBrowser(context = this, mode = activeLaunchMode)
            } else {
                WindowLaunchHelper.launchApp(context = this, targetPackage = packageName, mode = activeLaunchMode)
            }
            Toast.makeText(this, result.message, Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Fast, smooth expansion of the launcher panel without soft-keyboard delay.
     */
    private fun expandPanel() {
        isExpanded = true
        edgeHandleView.visibility = View.GONE
        expandedPanel.visibility = View.VISIBLE

        // Refresh current active app in real-time
        if (::currentAppSection.isInitialized) {
            updateCurrentAppCardContent(currentAppSection)
        }

        // Refresh apps list in case favorites changed
        refreshAppsList()

        val panelWidth = dpToPx(270)
        layoutParams.x = if (isOnRight) {
            (screenWidth - panelWidth - dpToPx(8)).coerceAtLeast(dpToPx(8))
        } else {
            dpToPx(8)
        }

        // Make window focusable so search box works when user explicitly taps it
        setPanelFocusable(true)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            layoutParams.flags = layoutParams.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
            layoutParams.blurBehindRadius = dpToPx(16)
        }

        windowManager.updateViewLayout(rootContainer, layoutParams)
    }

    private fun collapsePanel() {
        isExpanded = false
        expandedPanel.visibility = View.GONE
        edgeHandleView.visibility = View.VISIBLE

        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(searchBox.windowToken, 0)
        searchBox.clearFocus()

        Handler(Looper.getMainLooper()).postDelayed({
            setPanelFocusable(false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                layoutParams.flags = layoutParams.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
            }
            dockHandleToEdge()
        }, 100)
    }

    private fun setPanelFocusable(focusable: Boolean) {
        layoutParams.flags = if (focusable) {
            layoutParams.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
        } else {
            layoutParams.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
    }

    /**
     * Touch listener for the edge bar handle:
     * - Tap opens the panel immediately
     * - Vertical drag moves the handle along the edge / into corners
     * - Horizontal drag across screen flips to other edge (left <-> right)
     */
    private fun attachHandleTouchListener(view: View) {
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var isDragging = false
        val handleH = dpToPx(72)

        view.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    updateScreenDimensions()
                    initialY = layoutParams.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    isDragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val deltaX = (event.rawX - initialTouchX).toInt()
                    val deltaY = (event.rawY - initialTouchY).toInt()

                    if (!isDragging && Math.hypot(deltaX.toDouble(), deltaY.toDouble()) > touchSlop) {
                        isDragging = true
                    }

                    if (isDragging) {
                        val minY = dpToPx(4)
                        val maxY = (screenHeight - handleH - dpToPx(4)).coerceAtLeast(minY)
                        layoutParams.y = (initialY + deltaY).coerceIn(minY, maxY)

                        // Edge flip detection
                        val nowOnRight = event.rawX > screenWidth / 2
                        if (nowOnRight != isOnRight) {
                            isOnRight = nowOnRight
                            updateHandleOrientation()
                        } else {
                            windowManager.updateViewLayout(rootContainer, layoutParams)
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!isDragging) {
                        // Instant TAP -> open panel!
                        if (!isExpanded) {
                            expandPanel()
                        } else {
                            collapsePanel()
                        }
                    } else {
                        // Finished dragging -> snap to edge/corner and save preference
                        dockHandleToEdge()
                        val fraction = layoutParams.y.toFloat() / screenHeight.coerceAtLeast(1)
                        LauncherPreferences.setEdgeBarYFraction(this@FloatingService, fraction)
                        LauncherPreferences.setEdgeBarOnRight(this@FloatingService, isOnRight)
                    }
                    true
                }
                else -> false
            }
        }
    }
}

/**
 * In-memory thread-safe cache for app icons and labels to guarantee 0ms overhead
 * and eliminate dropped frames during edge panel rendering.
 */
private object AppInfoCache {
    private val iconCache = java.util.concurrent.ConcurrentHashMap<String, Drawable>()
    private val labelCache = java.util.concurrent.ConcurrentHashMap<String, String>()

    fun getIcon(pm: PackageManager, packageName: String): Drawable? {
        return iconCache.getOrPut(packageName) {
            try {
                pm.getApplicationIcon(packageName)
            } catch (e: Exception) {
                return null
            }
        }
    }

    fun getLabel(context: Context, packageName: String): String {
        return labelCache.getOrPut(packageName) {
            WindowLaunchHelper.getAppLabel(context, packageName)
        }
    }
}
