package com.multitask.work

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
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
import android.service.quicksettings.TileService
import android.text.Editable
import android.text.TextWatcher
import android.util.DisplayMetrics
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Foreground Service managing the Edge Bar Handle and expandable Multitask Launcher Panel.
 *
 * Incorporates Smart Edge's orientation-aware docking, separate portrait/landscape Y offsets,
 * systemGestureExclusionRects, dynamic landscape panel sizing, background RecyclerView app list,
 * and automatic package installation syncing.
 */
class FloatingService : Service() {

    companion object {
        const val ACTION_START = "com.multitask.work.action.START_FLOATING"
        const val ACTION_STOP = "com.multitask.work.action.STOP_FLOATING"
        const val ACTION_TOGGLE_MODE = "com.multitask.work.action.TOGGLE_MODE"
        const val ACTION_SET_MODE = "com.multitask.work.action.SET_MODE"
        const val EXTRA_MODE = "launch_mode"

        const val CHANNEL_ID = "multitask_floating_overlay_channel"
        const val NOTIFICATION_ID = 9021

        @Volatile
        var isRunning = false
            private set

        @Volatile
        var activeLaunchMode = WindowLaunchHelper.LaunchMode.FLOATING_FREEFORM
            private set
    }

    private lateinit var windowManager: WindowManager
    private lateinit var rootContainer: FrameLayout
    private lateinit var edgeHandleView: FrameLayout
    private lateinit var handleAccentPill: View

    private lateinit var expandedPanel: LinearLayout
    private lateinit var currentAppSection: LinearLayout
    private lateinit var appsRecyclerView: RecyclerView
    private lateinit var panelAppsAdapter: FloatingPanelAppsAdapter
    private lateinit var toggleModeButton: LinearLayout
    private lateinit var toggleModeLabel: TextView
    private lateinit var searchBox: EditText

    private lateinit var layoutParams: WindowManager.LayoutParams
    private lateinit var displayManager: DisplayManager

    private val serviceScope = CoroutineScope(Dispatchers.Main + Job())
    private val mainHandler = Handler(Looper.getMainLooper())

    private var touchSlop = 0
    private var screenWidth = 0
    private var screenHeight = 0
    private var isExpanded = false
    private var isOnRight = true
    private var lastOrientation = Configuration.ORIENTATION_UNDEFINED
    private var allPanelItems: List<PanelRowItem> = emptyList()

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) {}
        override fun onDisplayRemoved(displayId: Int) {}
        override fun onDisplayChanged(displayId: Int) {
            mainHandler.post {
                onScreenDimensionsOrRotationChanged(orientationActuallyChanged = false)
            }
        }
    }

    private val prefsChangeListener: () -> Unit = {
        mainHandler.post {
            refreshAppsListAsync()
        }
    }

    private val edgeConfigListener: () -> Unit = {
        mainHandler.post {
            val newRight = LauncherPreferences.isEdgeBarOnRight(this)
            if (newRight != isOnRight) {
                isOnRight = newRight
                if (::edgeHandleView.isInitialized && !isExpanded) {
                    updateHandleAppearanceAndDock()
                }
            } else if (!isExpanded && ::rootContainer.isInitialized && rootContainer.isAttachedToWindow) {
                dockHandleToEdge()
            }
        }
    }

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            val pkg = intent.data?.schemeSpecificPart ?: return
            val isReplacing = intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)
            if (action == Intent.ACTION_PACKAGE_REMOVED && isReplacing) return

            serviceScope.launch {
                AppCache.onPackageChanged(
                    this@FloatingService,
                    pkg,
                    removed = (action == Intent.ACTION_PACKAGE_REMOVED)
                )
                refreshAppsListAsync()
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        activeLaunchMode = LauncherPreferences.getDefaultLaunchMode(this)
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        displayManager = getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        displayManager.registerDisplayListener(displayListener, mainHandler)

        touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        lastOrientation = resources.configuration.orientation
        updateScreenDimensions()
        isOnRight = LauncherPreferences.isEdgeBarOnRight(this)

        LauncherPreferences.addOnChangeListener(prefsChangeListener)
        LauncherPreferences.addOnEdgeConfigChangeListener(edgeConfigListener)

        val pkgFilter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(packageReceiver, pkgFilter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(packageReceiver, pkgFilter)
        }

        createNotificationChannel()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                buildNotification(),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, buildNotification())
        }

        setupOverlayViews()
        notifyTileUpdate()

        // Pre-warm AppCache & auto-populate all installed apps off the main thread
        serviceScope.launch {
            AppCache.ensureLoadedAndAutoInitialized(this@FloatingService)
            refreshAppsListAsync()
        }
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
            ACTION_SET_MODE -> {
                val modeName = intent.getStringExtra(EXTRA_MODE)
                val parsed = WindowLaunchHelper.LaunchMode.entries.firstOrNull { it.name == modeName }
                if (parsed != null && parsed != activeLaunchMode) {
                    activeLaunchMode = parsed
                    LauncherPreferences.setDefaultLaunchMode(this, parsed)
                    updateModeUI()
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        serviceScope.cancel()
        if (::displayManager.isInitialized) {
            displayManager.unregisterDisplayListener(displayListener)
        }
        LauncherPreferences.removeOnChangeListener(prefsChangeListener)
        LauncherPreferences.removeOnEdgeConfigChangeListener(edgeConfigListener)
        try {
            unregisterReceiver(packageReceiver)
        } catch (_: Exception) {}
        if (::rootContainer.isInitialized && rootContainer.isAttachedToWindow) {
            try {
                windowManager.removeViewImmediate(rootContainer)
            } catch (_: Exception) {}
        }
        notifyTileUpdate()
    }

    private fun notifyTileUpdate() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                TileService.requestListeningState(
                    this,
                    ComponentName(this, MultitaskTileService::class.java)
                )
            } catch (_: Exception) {}
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val orientationChanged = lastOrientation != Configuration.ORIENTATION_UNDEFINED &&
            newConfig.orientation != lastOrientation
        lastOrientation = newConfig.orientation
        onScreenDimensionsOrRotationChanged(orientationActuallyChanged = orientationChanged)
    }

    private fun isLandscapeNow(): Boolean {
        return resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE ||
            screenWidth > screenHeight
    }

    /**
     * Handles portrait <-> horizontal rotation cleanly like Smart Edge:
     * - Closes expanded panel on real orientation changes so layout/bounds never clip
     * - Restores the orientation-specific Y offset and re-docks flush to the screen edge
     */
    private fun onScreenDimensionsOrRotationChanged(orientationActuallyChanged: Boolean) {
        if (!::windowManager.isInitialized || !::rootContainer.isInitialized) return
        if (!rootContainer.isAttachedToWindow) return

        updateScreenDimensions()

        if (orientationActuallyChanged && isExpanded) {
            collapsePanelImmediate()
        }

        if (isExpanded) {
            applyExpandedPanelLayout()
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
            this, 0, openAppIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = Intent(this, FloatingService::class.java).apply { action = ACTION_STOP }
        val stopPendingIntent = PendingIntent.getService(
            this, 1, stopIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val toggleIntent = Intent(this, FloatingService::class.java).apply { action = ACTION_TOGGLE_MODE }
        val togglePendingIntent = PendingIntent.getService(
            this, 2, toggleIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Multitask Edge Launcher • ${activeLaunchMode.label}")
            .setContentText("Tap the edge handle to launch apps")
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

    private fun computeCollapsedYOffsetPx(): Int {
        val handleH = dpToPx(72)
        val safeMargin = dpToPx(10)
        val maxOffset = ((screenHeight / 2) - (handleH / 2) - safeMargin).coerceAtLeast(0)
        val fraction = LauncherPreferences.getEdgeBarYFraction(this, isLandscapeNow())
        val requested = ((fraction - 0.5f) * screenHeight).toInt()
        return requested.coerceIn(-maxOffset, maxOffset)
    }

    private fun getCollapsedGravity(): Int {
        return if (isOnRight) {
            Gravity.END or Gravity.CENTER_VERTICAL
        } else {
            Gravity.START or Gravity.CENTER_VERTICAL
        }
    }

    private fun setupOverlayViews() {
        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = getCollapsedGravity()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            x = 0
            y = computeCollapsedYOffsetPx()
        }

        rootContainer = FrameLayout(this).apply {
            clipChildren = false
            clipToPadding = false
        }

        edgeHandleView = createEdgeHandleView()
        rootContainer.addView(edgeHandleView)

        expandedPanel = createExpandedPanelView()
        expandedPanel.visibility = View.GONE
        rootContainer.addView(expandedPanel)

        attachHandleTouchListener(edgeHandleView)

        rootContainer.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_OUTSIDE && isExpanded) {
                collapsePanel()
                true
            } else {
                false
            }
        }

        windowManager.addView(rootContainer, layoutParams)
        applySystemGestureExclusion()
    }

    private fun applySystemGestureExclusion() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && ::edgeHandleView.isInitialized) {
            edgeHandleView.post {
                if (edgeHandleView.width > 0 && edgeHandleView.height > 0) {
                    edgeHandleView.systemGestureExclusionRects =
                        listOf(Rect(0, 0, edgeHandleView.width, edgeHandleView.height))
                }
            }
        }
    }

    private fun createEdgeHandleView(): FrameLayout {
        val handleW = dpToPx(14)
        val handleH = dpToPx(72)

        return FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(handleW, handleH)
            background = buildHandleDrawable()
            elevation = dpToPx(8).toFloat()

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

    private fun buildHandleDrawable(): GradientDrawable {
        val r = dpToPx(7).toFloat()
        return GradientDrawable().apply {
            if (isOnRight) {
                cornerRadii = floatArrayOf(r, r, 0f, 0f, 0f, 0f, r, r)
            } else {
                cornerRadii = floatArrayOf(0f, 0f, r, r, r, r, 0f, 0f)
            }
            setColor(Color.parseColor("#F20B0D11"))
            setStroke(dpToPx(1), Color.parseColor("#807BE8DF"))
        }
    }

    private fun updateHandleAppearanceAndDock() {
        edgeHandleView.background = buildHandleDrawable()
        dockHandleToEdge()
    }

    private fun dockHandleToEdge() {
        updateScreenDimensions()
        layoutParams.gravity = getCollapsedGravity()
        layoutParams.x = 0
        layoutParams.y = computeCollapsedYOffsetPx()
        if (rootContainer.isAttachedToWindow) {
            try {
                windowManager.updateViewLayout(rootContainer, layoutParams)
            } catch (_: Exception) {}
        }
        applySystemGestureExclusion()
    }

    private fun createExpandedPanelView(): LinearLayout {
        val panelWidth = dpToPx(270)
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                panelWidth,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            background = GradientDrawable().apply {
                cornerRadius = dpToPx(18).toFloat()
                setColor(Color.parseColor("#F7101319"))
                setStroke(dpToPx(1), Color.parseColor("#337BE8DF"))
            }
            setPadding(dpToPx(14), dpToPx(12), dpToPx(14), dpToPx(12))
            elevation = dpToPx(14).toFloat()

            // Header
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
                setPadding(dpToPx(8), dpToPx(4), dpToPx(6), dpToPx(4))
                setOnClickListener { collapsePanel() }
            }
            headerRow.addView(closeButton)
            addView(headerRow)

            // Current Active App Card
            currentAppSection = createCurrentAppTransformCard()
            addView(currentAppSection)

            // Search Box
            searchBox = EditText(this@FloatingService).apply {
                hint = "Search apps..."
                setHintTextColor(Color.parseColor("#A5AEBC"))
                setTextColor(Color.WHITE)
                textSize = 13f
                setSingleLine(true)
                imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
                setPadding(dpToPx(12), dpToPx(8), dpToPx(12), dpToPx(8))
                background = GradientDrawable().apply {
                    cornerRadius = dpToPx(10).toFloat()
                    setColor(Color.parseColor("#161A22"))
                    setStroke(dpToPx(1), Color.parseColor("#3E4654"))
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dpToPx(8); bottomMargin = dpToPx(6) }
            }
            addView(searchBox)

            // Fast RecyclerView App List (binds only visible items -> 0ms lag with 100+ apps)
            panelAppsAdapter = FloatingPanelAppsAdapter(
                onAppClick = { pkg -> launchTargetApp(pkg) },
                onAddAppClick = {
                    collapsePanel()
                    startActivity(Intent(this@FloatingService, AppPickerActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    })
                }
            )
            appsRecyclerView = RecyclerView(this@FloatingService).apply {
                layoutManager = LinearLayoutManager(this@FloatingService)
                adapter = panelAppsAdapter
                isVerticalScrollBarEnabled = false
                overScrollMode = View.OVER_SCROLL_NEVER
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dpToPx(240)
                )
            }
            addView(appsRecyclerView)

            searchBox.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    applySearchFilter(s?.toString().orEmpty())
                }
                override fun afterTextChanged(s: Editable?) {}
            })

            val divider = View(this@FloatingService).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dpToPx(1)
                ).apply { setMargins(0, dpToPx(8), 0, dpToPx(8)) }
                setBackgroundColor(Color.parseColor("#232833"))
            }
            addView(divider)

            toggleModeButton = createToggleModeCard()
            addView(toggleModeButton)
        }
    }

    private fun applyExpandedPanelLayout() {
        updateScreenDimensions()
        val landscape = isLandscapeNow()
        val panelLp = expandedPanel.layoutParams as FrameLayout.LayoutParams
        val panelWidth = if (landscape) {
            dpToPx(310).coerceAtMost((screenWidth * 0.56f).toInt())
        } else {
            dpToPx(272).coerceAtMost((screenWidth * 0.82f).toInt())
        }
        panelLp.width = panelWidth
        expandedPanel.layoutParams = panelLp

        val listLp = appsRecyclerView.layoutParams as LinearLayout.LayoutParams
        listLp.height = if (landscape) {
            (screenHeight * 0.40f).toInt().coerceIn(dpToPx(92), dpToPx(200))
        } else {
            (screenHeight * 0.36f).toInt().coerceIn(dpToPx(180), dpToPx(280))
        }
        appsRecyclerView.layoutParams = listLp

        layoutParams.gravity = getCollapsedGravity()
        layoutParams.x = dpToPx(8)
        layoutParams.y = 0
        if (rootContainer.isAttachedToWindow) {
            try {
                windowManager.updateViewLayout(rootContainer, layoutParams)
            } catch (_: Exception) {}
        }
    }

    private fun createCurrentAppTransformCard(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dpToPx(8) }

            background = GradientDrawable().apply {
                cornerRadius = dpToPx(12).toFloat()
                colors = intArrayOf(Color.parseColor("#222E42"), Color.parseColor("#182030"))
                gradientType = GradientDrawable.LINEAR_GRADIENT
                setStroke(dpToPx(1), Color.parseColor("#445577"))
            }
            setPadding(dpToPx(10), dpToPx(8), dpToPx(10), dpToPx(8))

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
                text = "Enable Accessibility for Split Screen & active app controls"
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

        val header = TextView(this).apply {
            text = "Active App: $label"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            maxLines = 1
            setPadding(0, 0, 0, dpToPx(6))
        }
        container.addView(header)

        val actionsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val floatBtn = createActionPillButton("Float Window", Color.parseColor("#00E5FF")) {
            collapsePanel()
            mainHandler.post {
                val res = WindowLaunchHelper.transformAppWindow(this@FloatingService, pkg, toFloating = true)
                Toast.makeText(this@FloatingService, res.message, Toast.LENGTH_SHORT).show()
            }
        }
        actionsRow.addView(floatBtn)

        val spacer = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dpToPx(8), 1)
        }
        actionsRow.addView(spacer)

        val fullscreenBtn = createActionPillButton("Fullscreen", Color.parseColor("#10B981")) {
            collapsePanel()
            mainHandler.post {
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
            background = GradientDrawable().apply {
                cornerRadius = dpToPx(8).toFloat()
                setColor(Color.parseColor("#161A22"))
                setStroke(dpToPx(1), accentColor)
            }
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { onClick() }
        }
    }

    private fun refreshAppsListAsync() {
        if (!::panelAppsAdapter.isInitialized) return
        serviceScope.launch {
            AppCache.ensureLoadedAndAutoInitialized(this@FloatingService)
            val favorites = LauncherPreferences.getFavoriteApps(this@FloatingService)
            val rows = mutableListOf<PanelRowItem>()
            for (pkg in favorites) {
                val entry = AppCache.getEntry(pkg)
                val icon = entry?.iconDrawable ?: continue
                rows.add(PanelRowItem.App(packageName = pkg, label = entry.label, icon = icon))
            }
            rows.add(
                PanelRowItem.AddButton(
                    icon = ContextCompat.getDrawable(this@FloatingService, android.R.drawable.ic_input_add)!!
                )
            )
            allPanelItems = rows
            applySearchFilter(if (::searchBox.isInitialized) searchBox.text?.toString().orEmpty() else "")
        }
    }

    private fun applySearchFilter(rawQuery: String) {
        if (!::panelAppsAdapter.isInitialized) return
        val query = rawQuery.trim().lowercase()
        val filtered = if (query.isEmpty()) {
            allPanelItems
        } else {
            allPanelItems.filter { item ->
                when (item) {
                    is PanelRowItem.App -> item.label.lowercase().contains(query) || item.packageName.lowercase().contains(query)
                    is PanelRowItem.AddButton -> true
                }
            }
        }
        panelAppsAdapter.submit(filtered)
    }

    private fun createToggleModeCard(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            background = GradientDrawable().apply {
                cornerRadius = dpToPx(10).toFloat()
                setColor(Color.parseColor("#161A22"))
                setStroke(dpToPx(1), getModeColor())
            }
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
                text = "Tap to switch: Floating Window / Fullscreen / Split Screen"
            }
            addView(subLabel)

            setOnClickListener { toggleLaunchMode() }
        }
    }

    private fun getModeColor(): Int {
        return when (activeLaunchMode) {
            WindowLaunchHelper.LaunchMode.FLOATING_FREEFORM -> Color.parseColor("#7BE8DF")
            WindowLaunchHelper.LaunchMode.FULLSCREEN -> Color.parseColor("#AEC6FF")
            WindowLaunchHelper.LaunchMode.SPLIT_SCREEN -> Color.parseColor("#A7C6C4")
        }
    }

    private fun getModeTitle(): String = "Mode: ${activeLaunchMode.label}"

    private fun updateModeUI() {
        if (::handleAccentPill.isInitialized) {
            handleAccentPill.background = GradientDrawable().apply {
                cornerRadius = dpToPx(2).toFloat()
                setColor(getModeColor())
            }
        }
        if (::toggleModeButton.isInitialized && ::toggleModeLabel.isInitialized) {
            toggleModeLabel.text = getModeTitle()
            toggleModeButton.background = GradientDrawable().apply {
                cornerRadius = dpToPx(10).toFloat()
                setColor(Color.parseColor("#161A22"))
                setStroke(dpToPx(1), getModeColor())
            }
        }
        updateNotification()
    }

    fun toggleLaunchMode() {
        activeLaunchMode = when (activeLaunchMode) {
            WindowLaunchHelper.LaunchMode.FLOATING_FREEFORM -> WindowLaunchHelper.LaunchMode.FULLSCREEN
            WindowLaunchHelper.LaunchMode.FULLSCREEN -> WindowLaunchHelper.LaunchMode.SPLIT_SCREEN
            WindowLaunchHelper.LaunchMode.SPLIT_SCREEN -> WindowLaunchHelper.LaunchMode.FLOATING_FREEFORM
        }
        LauncherPreferences.setDefaultLaunchMode(this, activeLaunchMode)
        updateModeUI()
        Toast.makeText(this, "Mode: ${activeLaunchMode.label}", Toast.LENGTH_SHORT).show()
    }

    private fun launchTargetApp(packageName: String) {
        collapsePanelImmediate()
        mainHandler.post {
            val result = WindowLaunchHelper.launchApp(
                context = this,
                targetPackage = packageName,
                mode = activeLaunchMode
            )
            Toast.makeText(this, result.message, Toast.LENGTH_SHORT).show()
        }
    }

    private fun expandPanel() {
        isExpanded = true
        edgeHandleView.visibility = View.GONE
        expandedPanel.visibility = View.VISIBLE

        if (::currentAppSection.isInitialized) {
            updateCurrentAppCardContent(currentAppSection)
        }
        if (allPanelItems.isEmpty()) {
            refreshAppsListAsync()
        }

        setPanelFocusable(true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            layoutParams.flags = layoutParams.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
            layoutParams.blurBehindRadius = dpToPx(16)
        }
        applyExpandedPanelLayout()
    }

    private fun collapsePanelImmediate() {
        isExpanded = false
        expandedPanel.visibility = View.GONE
        edgeHandleView.visibility = View.VISIBLE

        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(searchBox.windowToken, 0)
        searchBox.clearFocus()
        if (searchBox.text.isNotEmpty()) {
            searchBox.setText("")
        }

        setPanelFocusable(false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            layoutParams.flags = layoutParams.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
            layoutParams.blurBehindRadius = 0
        }
        dockHandleToEdge()
    }

    private fun collapsePanel() {
        isExpanded = false
        expandedPanel.visibility = View.GONE
        edgeHandleView.visibility = View.VISIBLE

        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(searchBox.windowToken, 0)
        searchBox.clearFocus()
        if (searchBox.text.isNotEmpty()) {
            searchBox.setText("")
        }

        mainHandler.postDelayed({
            setPanelFocusable(false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                layoutParams.flags = layoutParams.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
                layoutParams.blurBehindRadius = 0
            }
            dockHandleToEdge()
        }, 80)
    }

    private fun setPanelFocusable(focusable: Boolean) {
        layoutParams.flags = if (focusable) {
            layoutParams.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
        } else {
            layoutParams.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
    }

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
                        val safeMargin = dpToPx(10)
                        val maxOffset = ((screenHeight / 2) - (handleH / 2) - safeMargin).coerceAtLeast(0)
                        layoutParams.y = (initialY + deltaY).coerceIn(-maxOffset, maxOffset)

                        val nowOnRight = event.rawX > screenWidth / 2f
                        if (nowOnRight != isOnRight) {
                            isOnRight = nowOnRight
                            layoutParams.gravity = getCollapsedGravity()
                            edgeHandleView.background = buildHandleDrawable()
                        }
                        if (rootContainer.isAttachedToWindow) {
                            windowManager.updateViewLayout(rootContainer, layoutParams)
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (!isDragging && event.action == MotionEvent.ACTION_UP) {
                        if (!isExpanded) expandPanel() else collapsePanel()
                    } else if (isDragging) {
                        val safeH = screenHeight.coerceAtLeast(1)
                        val fraction = (layoutParams.y.toFloat() / safeH + 0.5f).coerceIn(0.05f, 0.95f)
                        LauncherPreferences.setEdgeBarYFraction(this@FloatingService, fraction, isLandscapeNow())
                        LauncherPreferences.setEdgeBarOnRight(this@FloatingService, isOnRight)
                        dockHandleToEdge()
                    }
                    true
                }
                else -> false
            }
        }
    }

    private sealed class PanelRowItem {
        data class App(val packageName: String, val label: String, val icon: Drawable) : PanelRowItem()
        data class AddButton(val icon: Drawable) : PanelRowItem()
    }

    private inner class FloatingPanelAppsAdapter(
        private val onAppClick: (String) -> Unit,
        private val onAddAppClick: () -> Unit
    ) : RecyclerView.Adapter<FloatingPanelAppsAdapter.RowViewHolder>() {

        private var items: List<PanelRowItem> = emptyList()

        fun submit(newItems: List<PanelRowItem>) {
            items = newItems
            notifyDataSetChanged()
        }

        override fun getItemCount(): Int = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RowViewHolder {
            val row = LinearLayout(parent.context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                setPadding(dpToPx(8), dpToPx(7), dpToPx(8), dpToPx(7))
                val rowBg = GradientDrawable().apply {
                    cornerRadius = dpToPx(10).toFloat()
                    setColor(Color.TRANSPARENT)
                }
                background = RippleDrawable(ColorStateList.valueOf(Color.parseColor("#3F3F46")), rowBg, null)
            }

            val iconFrame = FrameLayout(parent.context).apply {
                val boxSize = dpToPx(34)
                layoutParams = LinearLayout.LayoutParams(boxSize, boxSize)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#27272A"))
                }
            }
            val iconView = ImageView(parent.context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
            iconFrame.addView(iconView)
            row.addView(iconFrame)

            val labelView = TextView(parent.context).apply {
                textSize = 13f
                maxLines = 1
                setTextColor(Color.parseColor("#E2E8F0"))
                setPadding(dpToPx(12), 0, 0, 0)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            row.addView(labelView)

            return RowViewHolder(row, iconView, labelView)
        }

        override fun onBindViewHolder(holder: RowViewHolder, position: Int) {
            when (val item = items[position]) {
                is PanelRowItem.App -> {
                    holder.iconView.setImageDrawable(item.icon)
                    holder.iconView.clearColorFilter()
                    val p = dpToPx(1)
                    holder.iconView.setPadding(p, p, p, p)
                    holder.labelView.text = item.label
                    holder.itemView.setOnClickListener { onAppClick(item.packageName) }
                }
                is PanelRowItem.AddButton -> {
                    holder.iconView.setImageDrawable(item.icon)
                    holder.iconView.setColorFilter(Color.WHITE)
                    val p = dpToPx(7)
                    holder.iconView.setPadding(p, p, p, p)
                    holder.labelView.text = "Manage Apps"
                    holder.itemView.setOnClickListener { onAddAppClick() }
                }
            }
        }

        inner class RowViewHolder(
            root: View,
            val iconView: ImageView,
            val labelView: TextView
        ) : RecyclerView.ViewHolder(root)
    }
}
