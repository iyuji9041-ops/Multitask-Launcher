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
import android.text.TextUtils
import android.text.TextWatcher
import android.util.DisplayMetrics
import android.util.TypedValue
import android.view.Display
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
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.multitask.work.ui.theme.AppTheme
import com.multitask.work.ui.theme.BentoThemeTokens
import com.multitask.work.ui.theme.tokensFor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Foreground Service managing the slim Floating Edge Handle pill (kept compact as requested)
 * and the redesigned Bento/Glass/Neumorph/Monolith Floating Overlay Panel.
 *
 * Performance optimizations:
 * - Zero SurfaceFlinger FLAG_BLUR_BEHIND stall when opening the overlay panel.
 * - Keeps FLAG_NOT_FOCUSABLE unless the user explicitly taps the search box (prevents IME/Autofill lag).
 * - Progressive AppCache updates + DiffUtil RecyclerView list/grid switching for instant open.
 */
class FloatingService : Service() {

    companion object {
        const val ACTION_START = "com.multitask.work.action.START_FLOATING"
        const val ACTION_STOP = "com.multitask.work.action.STOP_FLOATING"
        const val ACTION_TOGGLE_MODE = "com.multitask.work.action.TOGGLE_MODE"
        const val ACTION_SET_MODE = "com.multitask.work.action.SET_MODE"
        const val ACTION_OPEN_PANEL = "com.multitask.work.action.OPEN_PANEL"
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
    private lateinit var headerDotView: View
    private lateinit var headerTitleView: TextView
    private lateinit var layoutToggleBtn: ImageView
    private lateinit var closePanelBtn: ImageView
    private lateinit var currentAppSection: LinearLayout
    private lateinit var searchContainer: LinearLayout
    private lateinit var searchIconView: ImageView
    private lateinit var searchBox: EditText
    private lateinit var appsRecyclerView: RecyclerView
    private lateinit var panelAppsAdapter: FloatingPanelAppsAdapter
    private lateinit var modeDividerView: View
    private lateinit var targetModeHeaderView: TextView
    private lateinit var modeSegmentContainer: LinearLayout
    private lateinit var segFloatingBtn: TextView
    private lateinit var segFullscreenBtn: TextView
    private lateinit var segSplitBtn: TextView
    private lateinit var flipSideBtn: TextView
    private lateinit var hideHandleBtn: TextView

    private lateinit var layoutParams: WindowManager.LayoutParams
    private lateinit var displayManager: DisplayManager

    private val serviceScope = CoroutineScope(Dispatchers.Main + Job())
    private val mainHandler = Handler(Looper.getMainLooper())

    private var touchSlop = 0
    private var screenWidth = 0
    private var screenHeight = 0
    private var isExpanded = false
    private var isOnRight = true
    private var isGridMode = false
    private var lastOrientation = Configuration.ORIENTATION_UNDEFINED
    private var activeThemeTokens: BentoThemeTokens = tokensFor(AppTheme.FROSTED_GLASS)

    @Volatile
    private var allPanelItems: List<PanelRowItem> = emptyList()

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) {}
        override fun onDisplayRemoved(displayId: Int) {}
        override fun onDisplayChanged(displayId: Int) {
            if (displayId != Display.DEFAULT_DISPLAY) return
            mainHandler.post {
                onScreenDimensionsOrRotationChanged(orientationActuallyChanged = false)
            }
        }
    }

    private val prefsChangeListener: () -> Unit = {
        mainHandler.post { refreshAppsListAsync() }
    }

    private val appCacheListener: (List<CachedAppEntry>) -> Unit = {
        mainHandler.post { rebuildPanelListFromCache() }
    }

    private val themeChangeListener: (AppTheme) -> Unit = { newTheme ->
        mainHandler.post {
            activeThemeTokens = tokensFor(newTheme)
            applyThemeToOverlayViews()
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
        isGridMode = LauncherPreferences.isOverlayGridMode(this)
        activeThemeTokens = tokensFor(LauncherPreferences.getAppTheme(this))

        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        displayManager = getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        displayManager.registerDisplayListener(displayListener, mainHandler)

        touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        lastOrientation = resources.configuration.orientation
        updateScreenDimensions()
        isOnRight = LauncherPreferences.isEdgeBarOnRight(this)

        LauncherPreferences.addOnChangeListener(prefsChangeListener)
        LauncherPreferences.addOnEdgeConfigChangeListener(edgeConfigListener)
        LauncherPreferences.addOnThemeChangeListener(themeChangeListener)
        AppCache.addUpdateListener(appCacheListener)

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

        // Immediately display anything already cached, then warm remaining apps progressively
        rebuildPanelListFromCache()
        serviceScope.launch {
            AppCache.ensureLoadedAndAutoInitialized(this@FloatingService)
            rebuildPanelListFromCache()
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
            ACTION_OPEN_PANEL -> {
                mainHandler.post {
                    if (!isExpanded && ::rootContainer.isInitialized) {
                        expandPanel()
                    }
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        mainHandler.removeCallbacksAndMessages(null)
        serviceScope.cancel()
        if (::displayManager.isInitialized) {
            displayManager.unregisterDisplayListener(displayListener)
        }
        LauncherPreferences.removeOnChangeListener(prefsChangeListener)
        LauncherPreferences.removeOnEdgeConfigChangeListener(edgeConfigListener)
        LauncherPreferences.removeOnThemeChangeListener(themeChangeListener)
        AppCache.removeUpdateListener(appCacheListener)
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

    private fun dpToPxFloat(dp: Float): Float {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            dp,
            resources.displayMetrics
        )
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
        applyThemeToOverlayViews()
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

        try {
            windowManager.addView(rootContainer, layoutParams)
            applySystemGestureExclusion()
        } catch (_: Exception) {
            Toast.makeText(this, "Unable to show floating edge handle", Toast.LENGTH_SHORT).show()
            stopSelf()
        }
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

    /**
     * Preserves the compact, slim Floating Edge Handle pill styled with active theme tokens.
     */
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
        val t = activeThemeTokens
        return GradientDrawable().apply {
            if (isOnRight) {
                cornerRadii = floatArrayOf(r, r, 0f, 0f, 0f, 0f, r, r)
            } else {
                cornerRadii = floatArrayOf(0f, 0f, r, r, r, r, 0f, 0f)
            }
            setColor(t.overlayPanelArgb)
            setStroke(dpToPx(1), t.borderStrongArgb)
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
        val panelWidth = dpToPx(286)
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                panelWidth,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setPadding(dpToPx(14), dpToPx(12), dpToPx(14), dpToPx(12))
            elevation = dpToPx(16).toFloat()

            // Header Row: [Dot + Title] .... [Grid/List Toggle] [Close]
            val headerRow = LinearLayout(this@FloatingService).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }

            headerDotView = View(this@FloatingService).apply {
                val sz = dpToPx(8)
                layoutParams = LinearLayout.LayoutParams(sz, sz).apply {
                    marginEnd = dpToPx(8)
                }
            }
            headerRow.addView(headerDotView)

            headerTitleView = TextView(this@FloatingService).apply {
                text = "Multitask Launcher"
                textSize = 13.5f
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            headerRow.addView(headerTitleView)

            layoutToggleBtn = ImageView(this@FloatingService).apply {
                val btnSize = dpToPx(30)
                layoutParams = LinearLayout.LayoutParams(btnSize, btnSize).apply {
                    marginEnd = dpToPx(6)
                }
                setPadding(dpToPx(7), dpToPx(7), dpToPx(7), dpToPx(7))
                setOnClickListener { toggleOverlayGridMode() }
            }
            headerRow.addView(layoutToggleBtn)

            closePanelBtn = ImageView(this@FloatingService).apply {
                val btnSize = dpToPx(30)
                layoutParams = LinearLayout.LayoutParams(btnSize, btnSize)
                setPadding(dpToPx(7), dpToPx(7), dpToPx(7), dpToPx(7))
                setImageResource(R.drawable.ic_ui_clear)
                setOnClickListener { collapsePanel() }
            }
            headerRow.addView(closePanelBtn)
            addView(headerRow)

            // Compact Active App Transform Bar (kept super sleek, hidden cleanly when unused)
            currentAppSection = createCurrentAppTransformCard()
            addView(currentAppSection)

            // Inset Search Bar
            searchContainer = LinearLayout(this@FloatingService).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dpToPx(10), dpToPx(7), dpToPx(10), dpToPx(7))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dpToPx(8); bottomMargin = dpToPx(8) }
            }

            searchIconView = ImageView(this@FloatingService).apply {
                val sz = dpToPx(14)
                layoutParams = LinearLayout.LayoutParams(sz, sz).apply { marginEnd = dpToPx(8) }
                setImageResource(R.drawable.ic_ui_search)
            }
            searchContainer.addView(searchIconView)

            searchBox = EditText(this@FloatingService).apply {
                hint = "Search apps..."
                textSize = 12f
                setSingleLine(true)
                background = null
                setPadding(0, 0, 0, 0)
                imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setOnTouchListener { _, event ->
                    if (event.action == MotionEvent.ACTION_UP) {
                        enableSearchKeyboardInput()
                    }
                    false
                }
                setOnEditorActionListener { _, actionId, _ ->
                    if (actionId == EditorInfo.IME_ACTION_DONE || actionId == EditorInfo.IME_ACTION_SEARCH) {
                        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                        imm.hideSoftInputFromWindow(windowToken, 0)
                        clearFocus()
                        setPanelFocusable(false)
                        if (rootContainer.isAttachedToWindow) {
                            try {
                                windowManager.updateViewLayout(rootContainer, layoutParams)
                            } catch (_: Exception) {}
                        }
                        true
                    } else {
                        false
                    }
                }
            }
            searchContainer.addView(searchBox)
            addView(searchContainer)

            // Fast DiffUtil RecyclerView (List or 2-Column Grid)
            panelAppsAdapter = FloatingPanelAppsAdapter(
                onAppClick = { pkg -> launchTargetApp(pkg) },
                onAddAppClick = {
                    collapsePanelImmediate()
                    WindowLaunchHelper.safeStartActivity(
                        this@FloatingService,
                        Intent(this@FloatingService, AppPickerActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    )
                }
            )
            appsRecyclerView = RecyclerView(this@FloatingService).apply {
                layoutManager = createPanelLayoutManager()
                adapter = panelAppsAdapter
                isVerticalScrollBarEnabled = false
                overScrollMode = View.OVER_SCROLL_NEVER
                itemAnimator = null
                setHasFixedSize(false)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dpToPx(220)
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

            modeDividerView = View(this@FloatingService).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dpToPx(1)
                ).apply { setMargins(0, dpToPx(8), 0, dpToPx(6)) }
            }
            addView(modeDividerView)

            targetModeHeaderView = TextView(this@FloatingService).apply {
                text = "TARGET WINDOW MODE"
                textSize = 9.5f
                typeface = Typeface.DEFAULT_BOLD
                letterSpacing = 0.08f
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dpToPx(5) }
            }
            addView(targetModeHeaderView)

            modeSegmentContainer = createModeSegmentBar()
            addView(modeSegmentContainer)

            // Quick utility row matching redesign HTML (Flip Side & Hide)
            val quickActionsRow = LinearLayout(this@FloatingService).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dpToPx(8) }
            }
            flipSideBtn = TextView(this@FloatingService).apply {
                text = "Flip Side"
                textSize = 11.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setPadding(dpToPx(8), dpToPx(8), dpToPx(8), dpToPx(8))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dpToPx(6)
                }
                setOnClickListener {
                    isOnRight = !isOnRight
                    LauncherPreferences.setEdgeBarOnRight(this@FloatingService, isOnRight)
                    if (::edgeHandleView.isInitialized) {
                        edgeHandleView.background = buildHandleDrawable()
                    }
                    if (isExpanded) {
                        applyExpandedPanelLayout()
                    } else {
                        dockHandleToEdge()
                    }
                }
            }
            hideHandleBtn = TextView(this@FloatingService).apply {
                text = "Hide"
                textSize = 11.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setPadding(dpToPx(8), dpToPx(8), dpToPx(8), dpToPx(8))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    Toast.makeText(this@FloatingService, "Edge Handle hidden", Toast.LENGTH_SHORT).show()
                    stopSelf()
                }
            }
            quickActionsRow.addView(flipSideBtn)
            quickActionsRow.addView(hideHandleBtn)
            addView(quickActionsRow)
        }
    }

    private fun createPanelLayoutManager(): RecyclerView.LayoutManager {
        return if (isGridMode) {
            GridLayoutManager(this, 2)
        } else {
            LinearLayoutManager(this)
        }
    }

    private fun toggleOverlayGridMode() {
        isGridMode = !isGridMode
        LauncherPreferences.setOverlayGridMode(this, isGridMode)
        if (::appsRecyclerView.isInitialized) {
            appsRecyclerView.layoutManager = createPanelLayoutManager()
            panelAppsAdapter.setGridMode(isGridMode)
        }
        updateLayoutToggleIcon()
    }

    private fun updateLayoutToggleIcon() {
        if (!::layoutToggleBtn.isInitialized) return
        layoutToggleBtn.setImageResource(
            if (isGridMode) R.drawable.ic_ui_list else R.drawable.ic_ui_grid
        )
        layoutToggleBtn.setColorFilter(activeThemeTokens.textSecondaryArgb)
    }

    private fun createModeSegmentBar(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dpToPx(3), dpToPx(3), dpToPx(3), dpToPx(3))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )

            segFloatingBtn = createSegmentButton("Floating", WindowLaunchHelper.LaunchMode.FLOATING_FREEFORM)
            segFullscreenBtn = createSegmentButton("Fullscreen", WindowLaunchHelper.LaunchMode.FULLSCREEN)
            segSplitBtn = createSegmentButton("Split", WindowLaunchHelper.LaunchMode.SPLIT_SCREEN)

            addView(segFloatingBtn)
            addView(segFullscreenBtn)
            addView(segSplitBtn)
        }
    }

    private fun createSegmentButton(
        label: String,
        mode: WindowLaunchHelper.LaunchMode
    ): TextView {
        return TextView(this).apply {
            text = label
            textSize = 10.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dpToPx(4), dpToPx(7), dpToPx(4), dpToPx(7))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { selectLaunchMode(mode) }
        }
    }

    private fun selectLaunchMode(mode: WindowLaunchHelper.LaunchMode) {
        if (activeLaunchMode == mode) return
        activeLaunchMode = mode
        LauncherPreferences.setDefaultLaunchMode(this, mode)
        updateModeUI()
    }

    fun toggleLaunchMode() {
        val next = when (activeLaunchMode) {
            WindowLaunchHelper.LaunchMode.FLOATING_FREEFORM -> WindowLaunchHelper.LaunchMode.FULLSCREEN
            WindowLaunchHelper.LaunchMode.FULLSCREEN -> WindowLaunchHelper.LaunchMode.SPLIT_SCREEN
            WindowLaunchHelper.LaunchMode.SPLIT_SCREEN -> WindowLaunchHelper.LaunchMode.FLOATING_FREEFORM
        }
        selectLaunchMode(next)
        Toast.makeText(this, "Mode: ${activeLaunchMode.label}", Toast.LENGTH_SHORT).show()
    }

    private fun applyThemeToOverlayViews() {
        if (!::expandedPanel.isInitialized) return
        val t = activeThemeTokens
        val panelRadius = dpToPxFloat(t.cardRadius.value)
        val innerRadius = dpToPxFloat(t.innerRadius.value)

        expandedPanel.background = GradientDrawable().apply {
            cornerRadius = panelRadius
            setColor(t.overlayPanelArgb)
            setStroke(dpToPx(1), t.borderStrongArgb)
        }

        headerDotView.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(t.accentPrimaryArgb)
        }
        headerTitleView.setTextColor(t.accentPrimaryArgb)

        val btnBg = GradientDrawable().apply {
            cornerRadius = dpToPxFloat(8f)
            setColor(t.overlayInsetArgb)
            setStroke(dpToPx(1), t.borderHairlineArgb)
        }
        layoutToggleBtn.background = btnBg.constantState?.newDrawable()?.mutate() ?: btnBg
        closePanelBtn.background = GradientDrawable().apply {
            cornerRadius = dpToPxFloat(8f)
            setColor(t.overlayInsetArgb)
            setStroke(dpToPx(1), t.borderHairlineArgb)
        }
        closePanelBtn.setColorFilter(t.textSecondaryArgb)
        updateLayoutToggleIcon()

        searchContainer.background = GradientDrawable().apply {
            cornerRadius = innerRadius
            setColor(t.overlayInsetArgb)
            setStroke(dpToPx(1), t.borderHairlineArgb)
        }
        searchIconView.setColorFilter(t.textMutedArgb)
        searchBox.setHintTextColor(t.textMutedArgb)
        searchBox.setTextColor(t.textPrimaryArgb)

        modeDividerView.setBackgroundColor(t.borderHairlineArgb)
        targetModeHeaderView.setTextColor(t.textMutedArgb)
        modeSegmentContainer.background = GradientDrawable().apply {
            cornerRadius = dpToPxFloat(12f)
            setColor(t.overlayInsetArgb)
            setStroke(dpToPx(1), t.borderHairlineArgb)
        }

        if (::edgeHandleView.isInitialized) {
            edgeHandleView.background = buildHandleDrawable()
        }
        if (::flipSideBtn.isInitialized) {
            flipSideBtn.background = RippleDrawable(
                ColorStateList.valueOf(t.accentSoftArgb),
                GradientDrawable().apply {
                    cornerRadius = dpToPxFloat(12f)
                    setColor(t.overlayInsetArgb)
                    setStroke(dpToPx(1), t.borderHairlineArgb)
                },
                null
            )
            flipSideBtn.setTextColor(t.textPrimaryArgb)
        }
        if (::hideHandleBtn.isInitialized) {
            hideHandleBtn.background = RippleDrawable(
                ColorStateList.valueOf(t.accentSoftArgb),
                GradientDrawable().apply {
                    cornerRadius = dpToPxFloat(12f)
                    setColor(t.overlayInsetArgb)
                    setStroke(dpToPx(1), t.borderHairlineArgb)
                },
                null
            )
            hideHandleBtn.setTextColor(t.textSecondaryArgb)
        }

        if (::currentAppSection.isInitialized) {
            updateCurrentAppCardContent(currentAppSection)
        }
        if (::panelAppsAdapter.isInitialized) {
            panelAppsAdapter.updateTheme(t)
        }
        updateModeUI()
    }

    private fun applyExpandedPanelLayout() {
        updateScreenDimensions()
        val landscape = isLandscapeNow()
        val panelLp = expandedPanel.layoutParams as FrameLayout.LayoutParams
        val panelWidth = if (landscape) {
            (screenWidth * 0.50f).toInt().coerceIn(dpToPx(260), dpToPx(340))
        } else {
            (screenWidth * 0.84f).toInt().coerceIn(dpToPx(240), dpToPx(312))
        }
        panelLp.width = panelWidth
        expandedPanel.layoutParams = panelLp

        val listLp = appsRecyclerView.layoutParams as LinearLayout.LayoutParams
        listLp.height = if (landscape) {
            (screenHeight * 0.40f).toInt().coerceIn(dpToPx(104), dpToPx(200))
        } else {
            (screenHeight * 0.36f).toInt().coerceIn(dpToPx(170), dpToPx(280))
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
            setPadding(dpToPx(10), dpToPx(8), dpToPx(10), dpToPx(8))
            updateCurrentAppCardContent(this)
        }
    }

    private fun updateCurrentAppCardContent(container: LinearLayout) {
        container.removeAllViews()
        val t = activeThemeTokens
        container.background = GradientDrawable().apply {
            cornerRadius = dpToPxFloat(t.innerRadius.value)
            setColor(t.overlayInsetArgb)
            setStroke(dpToPx(1), t.borderHairlineArgb)
        }

        val activeApp = MultitaskAccessibilityService.getActiveApp(this)
        val isA11yEnabled = MultitaskAccessibilityService.isRunning ||
            MultitaskAccessibilityService.isEnabledInSystemSettings(this)

        if (!isA11yEnabled) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
            row.addView(TextView(this).apply {
                text = "Enable Accessibility for Split & transform"
                textSize = 10.5f
                setTextColor(t.textSecondaryArgb)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            row.addView(TextView(this).apply {
                text = "Enable"
                textSize = 10.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(t.accentPrimaryArgb)
                setPadding(dpToPx(8), dpToPx(2), dpToPx(4), dpToPx(2))
                setOnClickListener {
                    collapsePanelImmediate()
                    WindowLaunchHelper.safeStartActivity(
                        this@FloatingService,
                        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        },
                        fallbackIntent = Intent(Settings.ACTION_SETTINGS).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    )
                }
            })
            container.addView(row)
            return
        }

        if (activeApp == null) {
            container.addView(TextView(this).apply {
                text = "Open any app to transform to Floating / Fullscreen"
                textSize = 10.5f
                setTextColor(t.textSecondaryArgb)
            })
            return
        }

        val (pkg, label) = activeApp
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        row.addView(TextView(this).apply {
            text = label
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(t.textPrimaryArgb)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        row.addView(createCompactPillBtn("Float", t.accentPrimaryArgb, t.accentPrimaryInkArgb) {
            collapsePanelImmediate()
            WindowLaunchHelper.transformAppWindow(this@FloatingService, pkg, toFloating = true)
        })
        row.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dpToPx(6), 1)
        })
        row.addView(createCompactPillBtn("Full", t.overlayPanelArgb, t.textPrimaryArgb, t.borderStrongArgb) {
            collapsePanelImmediate()
            WindowLaunchHelper.transformAppWindow(this@FloatingService, pkg, toFloating = false)
        })
        container.addView(row)
    }

    private fun createCompactPillBtn(
        label: String,
        bgArgb: Int,
        fgArgb: Int,
        strokeArgb: Int? = null,
        onClick: () -> Unit
    ): TextView {
        return TextView(this).apply {
            text = label
            textSize = 10.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(fgArgb)
            setPadding(dpToPx(10), dpToPx(5), dpToPx(10), dpToPx(5))
            background = GradientDrawable().apply {
                cornerRadius = dpToPxFloat(8f)
                setColor(bgArgb)
                if (strokeArgb != null) setStroke(dpToPx(1), strokeArgb)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun rebuildPanelListFromCache() {
        val entries = AppCache.getCachedList()
        if (entries.isEmpty()) {
            allPanelItems = emptyList()
            if (::panelAppsAdapter.isInitialized) {
                panelAppsAdapter.submit(emptyList())
            }
            return
        }

        val pinnedOrder = LauncherPreferences.getPinnedApps(this)
        val pinnedSet = pinnedOrder.toHashSet()
        val entryByPkg = entries.associateBy { it.packageName }

        val rows = ArrayList<PanelRowItem>(entries.size + 1)
        for (pkg in pinnedOrder) {
            val e = entryByPkg[pkg] ?: continue
            rows.add(PanelRowItem.App(e.packageName, e.label, e.label.lowercase(), e.packageName.lowercase(), e.iconDrawable, isPinned = true))
        }
        for (e in entries) {
            if (!pinnedSet.contains(e.packageName)) {
                rows.add(PanelRowItem.App(e.packageName, e.label, e.label.lowercase(), e.packageName.lowercase(), e.iconDrawable, isPinned = false))
            }
        }
        allPanelItems = rows
        applySearchFilter(if (::searchBox.isInitialized) searchBox.text?.toString().orEmpty() else "")
    }

    private fun refreshAppsListAsync() {
        if (!::panelAppsAdapter.isInitialized) return
        if (AppCache.isComplete() && AppCache.getCachedList().isNotEmpty()) {
            rebuildPanelListFromCache()
            return
        }
        serviceScope.launch {
            AppCache.ensureLoadedAndAutoInitialized(this@FloatingService)
            rebuildPanelListFromCache()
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
                    is PanelRowItem.App -> item.labelLower.contains(query) || item.pkgLower.contains(query)
                }
            }
        }
        panelAppsAdapter.submit(filtered)
    }

    private fun getModeColor(): Int {
        val t = activeThemeTokens
        return when (activeLaunchMode) {
            WindowLaunchHelper.LaunchMode.FLOATING_FREEFORM -> t.accentPrimaryArgb
            WindowLaunchHelper.LaunchMode.FULLSCREEN -> t.accentSecondaryArgb
            WindowLaunchHelper.LaunchMode.SPLIT_SCREEN -> t.accentPrimaryArgb
        }
    }

    private fun updateModeUI() {
        if (::handleAccentPill.isInitialized) {
            handleAccentPill.background = GradientDrawable().apply {
                cornerRadius = dpToPx(2).toFloat()
                setColor(getModeColor())
            }
        }
        val t = activeThemeTokens
        if (::segFloatingBtn.isInitialized) {
            styleSegment(segFloatingBtn, activeLaunchMode == WindowLaunchHelper.LaunchMode.FLOATING_FREEFORM, t)
            styleSegment(segFullscreenBtn, activeLaunchMode == WindowLaunchHelper.LaunchMode.FULLSCREEN, t)
            styleSegment(segSplitBtn, activeLaunchMode == WindowLaunchHelper.LaunchMode.SPLIT_SCREEN, t)
        }
        updateNotification()
    }

    private fun styleSegment(btn: TextView, selected: Boolean, t: BentoThemeTokens) {
        if (selected) {
            btn.background = GradientDrawable().apply {
                cornerRadius = dpToPxFloat(9f)
                setColor(t.accentPrimaryArgb)
            }
            btn.setTextColor(t.accentPrimaryInkArgb)
        } else {
            btn.background = null
            btn.setTextColor(t.textSecondaryArgb)
        }
    }

    /**
     * Launch directly without extra frame-post or IME teardown stall for snappy responsiveness.
     */
    private fun launchTargetApp(packageName: String) {
        collapsePanelImmediate()
        val result = WindowLaunchHelper.launchApp(
            context = this,
            targetPackage = packageName,
            mode = activeLaunchMode
        )
        if (!result.success) {
            Toast.makeText(this, result.message, Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Fast-path panel expand:
     * - No WindowManager blur-behind stall
     * - Stays NOT_FOCUSABLE until user taps the search box (prevents IME/Autofill delay)
     */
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

        setPanelFocusable(false)
        applyExpandedPanelLayout()
    }

    private fun enableSearchKeyboardInput() {
        if (!isExpanded || !::searchBox.isInitialized) return
        setPanelFocusable(true)
        if (rootContainer.isAttachedToWindow) {
            try {
                windowManager.updateViewLayout(rootContainer, layoutParams)
            } catch (_: Exception) {}
        }
        searchBox.requestFocus()
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showSoftInput(searchBox, InputMethodManager.SHOW_IMPLICIT)
    }

    private fun collapsePanelImmediate() {
        isExpanded = false
        expandedPanel.visibility = View.GONE
        edgeHandleView.visibility = View.VISIBLE

        if (::searchBox.isInitialized && searchBox.hasFocus()) {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.hideSoftInputFromWindow(searchBox.windowToken, 0)
            searchBox.clearFocus()
        }
        if (::searchBox.isInitialized && !searchBox.text.isNullOrEmpty()) {
            searchBox.setText("")
        }

        setPanelFocusable(false)
        dockHandleToEdge()
    }

    private fun collapsePanel() {
        collapsePanelImmediate()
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
                            try {
                                windowManager.updateViewLayout(rootContainer, layoutParams)
                            } catch (_: Exception) {}
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (!isDragging && event.action == MotionEvent.ACTION_UP) {
                        if (!isExpanded) expandPanel() else collapsePanel()
                    } else if (isDragging) {
                        val safeH = screenHeight.coerceAtLeast(1)
                        val fraction = (layoutParams.y.toFloat() / safeH + 0.5f).coerceIn(0.10f, 0.90f)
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
        data class App(
            val packageName: String,
            val label: String,
            val labelLower: String,
            val pkgLower: String,
            val icon: Drawable,
            val isPinned: Boolean
        ) : PanelRowItem()
    }

    private inner class FloatingPanelAppsAdapter(
        private val onAppClick: (String) -> Unit,
        private val onAddAppClick: () -> Unit
    ) : RecyclerView.Adapter<FloatingPanelAppsAdapter.RowViewHolder>() {

        private var items: List<PanelRowItem> = emptyList()
        private var gridMode: Boolean = isGridMode
        private var tokens: BentoThemeTokens = activeThemeTokens

        fun setGridMode(grid: Boolean) {
            if (gridMode != grid) {
                gridMode = grid
                notifyDataSetChanged()
            }
        }

        fun updateTheme(newTokens: BentoThemeTokens) {
            tokens = newTokens
            notifyDataSetChanged()
        }

        fun submit(newItems: List<PanelRowItem>) {
            val oldItems = items
            val diff = DiffUtil.calculateDiff(object : DiffUtil.Callback() {
                override fun getOldListSize(): Int = oldItems.size
                override fun getNewListSize(): Int = newItems.size
                override fun areItemsTheSame(oldPos: Int, newPos: Int): Boolean {
                    val o = oldItems[oldPos]
                    val n = newItems[newPos]
                    return o is PanelRowItem.App && n is PanelRowItem.App && o.packageName == n.packageName
                }
                override fun areContentsTheSame(oldPos: Int, newPos: Int): Boolean {
                    val o = oldItems[oldPos] as PanelRowItem.App
                    val n = newItems[newPos] as PanelRowItem.App
                    return o.label == n.label && o.isPinned == n.isPinned && o.icon === n.icon
                }
            }, false)
            items = newItems
            diff.dispatchUpdatesTo(this)
        }

        override fun getItemViewType(position: Int): Int = if (gridMode) 1 else 0

        override fun getItemCount(): Int = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RowViewHolder {
            val isGrid = (viewType == 1)
            val cardContainer = LinearLayout(parent.context).apply {
                orientation = if (isGrid) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (isGrid) {
                        setMargins(dpToPx(3), dpToPx(3), dpToPx(3), dpToPx(3))
                    } else {
                        bottomMargin = dpToPx(6)
                    }
                }
                if (isGrid) {
                    setPadding(dpToPx(8), dpToPx(10), dpToPx(8), dpToPx(10))
                } else {
                    setPadding(dpToPx(10), dpToPx(8), dpToPx(10), dpToPx(8))
                }
            }

            val iconFrame = FrameLayout(parent.context).apply {
                val boxSize = dpToPx(32)
                layoutParams = LinearLayout.LayoutParams(boxSize, boxSize)
            }
            val iconView = ImageView(parent.context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
            iconFrame.addView(iconView)
            cardContainer.addView(iconFrame)

            val labelView = TextView(parent.context).apply {
                textSize = if (isGrid) 11f else 12f
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                if (isGrid) {
                    gravity = Gravity.CENTER
                    setPadding(0, dpToPx(6), 0, 0)
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                } else {
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dpToPx(10), 0, dpToPx(6), 0)
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                }
            }
            cardContainer.addView(labelView)

            val chevronView = if (!isGrid) {
                ImageView(parent.context).apply {
                    val sz = dpToPx(14)
                    layoutParams = LinearLayout.LayoutParams(sz, sz)
                    setImageResource(R.drawable.ic_ui_chevron_right)
                }.also { cardContainer.addView(it) }
            } else {
                null
            }

            return RowViewHolder(cardContainer, iconFrame, iconView, labelView, chevronView)
        }

        override fun onBindViewHolder(holder: RowViewHolder, position: Int) {
            val item = items[position] as PanelRowItem.App
            val t = tokens

            val cardBg = GradientDrawable().apply {
                cornerRadius = dpToPxFloat(t.innerRadius.value)
                setColor(t.overlayInsetArgb)
                setStroke(dpToPx(1), t.borderHairlineArgb)
            }
            holder.root.background = RippleDrawable(
                ColorStateList.valueOf(t.accentSoftArgb),
                cardBg,
                null
            )

            holder.iconFrame.background = GradientDrawable().apply {
                cornerRadius = dpToPxFloat(9f)
                setColor(t.accentSoftArgb)
            }

            holder.iconView.setImageDrawable(
                item.icon.constantState?.newDrawable()?.mutate() ?: item.icon
            )
            val p = dpToPx(2)
            holder.iconView.setPadding(p, p, p, p)

            holder.labelView.text = item.label
            holder.labelView.setTextColor(t.textPrimaryArgb)
            holder.chevronView?.setColorFilter(t.textMutedArgb)
            holder.root.setOnClickListener { onAppClick(item.packageName) }
        }

        inner class RowViewHolder(
            val root: LinearLayout,
            val iconFrame: FrameLayout,
            val iconView: ImageView,
            val labelView: TextView,
            val chevronView: ImageView?
        ) : RecyclerView.ViewHolder(root)
    }
}
