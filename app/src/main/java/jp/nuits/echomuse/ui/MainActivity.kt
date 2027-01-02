package jp.nuits.echomuse.ui

import android.Manifest
import jp.nuits.echomuse.BuildConfig
import jp.nuits.echomuse.R
import android.app.Activity
import android.app.KeyguardManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Outline
import android.graphics.SurfaceTexture
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.ViewOutlineProvider
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import jp.nuits.echomuse.service.ChatTargets
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import jp.nuits.echomuse.service.CallPhase
import jp.nuits.echomuse.service.CommandPermissions
import jp.nuits.echomuse.service.EchoMuseRuntime
import jp.nuits.echomuse.service.EchoMuseService
import jp.nuits.echomuse.service.EchoMuseUiState
import jp.nuits.echomuse.service.ErrorSeverity
import jp.nuits.echomuse.service.MediaAccessService
import jp.nuits.echomuse.service.ScreenStage
import jp.nuits.echomuse.service.SwitchBotClient
import jp.nuits.echomuse.service.SwitchBotDevice
import jp.nuits.echomuse.service.SwitchBotRoomReading
import jp.nuits.echomuse.service.SwitchBotSnapshot
import jp.nuits.echomuse.service.Turn
import jp.nuits.echomuse.service.callTurn
import jp.nuits.muse.protocol.AvatarAssets
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class MainActivity : Activity() {
    private val uiExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e("EchoMuse", "Unhandled UI coroutine exception", throwable)
    }
    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + uiExceptionHandler)
    private var clockJob: Job? = null

    private lateinit var rootFrame: FrameLayout
    private var commandBanner: TextView? = null
    private lateinit var dimScrimView: View

    private lateinit var standbyContainer: FrameLayout
    private lateinit var suspendedPanel: FrameLayout
    private lateinit var callContainer: FrameLayout
    private lateinit var setupContainer: FrameLayout
    private lateinit var settings: SettingsView
    private lateinit var voiceFlow: VoiceFlow
    private lateinit var tokenEntry: TokenEntryView
    private enum class StandbyPage { HOME, WEATHER, SWITCHBOT }

    private lateinit var dashboardContainer: FrameLayout
    private lateinit var dashboardWebView: WebView
    private lateinit var switchBotContainer: FrameLayout
    private lateinit var switchBotUpdatedView: TextView
    private lateinit var switchBotRefreshBtn: TextView
    private lateinit var switchBotGrid: LinearLayout
    private lateinit var switchBotEmptyView: TextView
    private var standbyPage: StandbyPage = StandbyPage.HOME
    private var dashboardLoaded = false
    private var switchBotDevices: List<SwitchBotDevice>? = null
    private var switchBotSnapshot: SwitchBotSnapshot? = null
    private var switchBotFetching = false
    private val switchBotConfigured: Boolean
        get() = BuildConfig.SWITCHBOT_TOKEN.isNotBlank() && BuildConfig.SWITCHBOT_SECRET.isNotBlank()
    private lateinit var notifyOverlay: FrameLayout
    private lateinit var notifyTitleView: TextView
    private lateinit var notifyTextView: TextView
    private var renderedNotifyId: Long? = null
    private var swipeDownX = 0f
    private var swipeDownY = 0f
    private var touchHeld = false
    private var nextAutoSwitchAt = 0L

    private lateinit var micState: TextView
    private lateinit var walk: StandbyMotion
    private lateinit var clockTextView: TextView
    private lateinit var dateTextView: TextView
    private lateinit var pinnedNoticeView: TextView
    private lateinit var standbyNightBtn: TextView
    private lateinit var weatherBtn: WeatherIconView
    private lateinit var dashboardBackBtn: TextView
    private lateinit var switchBotBtn: TextView
    private lateinit var sideMenuBar: FrameLayout
    private lateinit var standbyRing: MuseRingView
    private lateinit var standbyPrimaryCard: FrameLayout
    private lateinit var standbyAvatarImage: ImageView
    private lateinit var standbyAvatarVideo: TextureView
    private lateinit var standbyPrimaryTitle: TextView

    private lateinit var callView: CallView
    private lateinit var callLiveVideoView: TextureView
    private lateinit var callLiveVideoCover: View
    private lateinit var callClipShade: View

    private var loadedStillKey: String? = null
    private var loadedStillBitmap: Bitmap? = null
    private var faceJob: Job? = null
    private lateinit var callAvatarVideo: TextureView
    private var clipPlayer: MediaPlayer? = null
    private var clipTarget: TextureView? = null
    private var playingClip: File? = null
    private var playingAssets: AvatarAssets? = null
    private var clipVideoW: Int = 0
    private var clipVideoH: Int = 0
    private val clipGen = java.util.concurrent.atomic.AtomicLong(0L)
    private val clipMediaExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "echomuse-clip-media").apply { isDaemon = true }
    }
    private var resumed = false
    private var callLiveSurface: Surface? = null
    private var lastLiveVideoW: Int = 0
    private var lastLiveVideoH: Int = 0

    private lateinit var setupStepHeader: TextView
    private lateinit var setupCloseBtn: TextView
    private lateinit var setupTitle: TextView
    private lateinit var setupStatus: TextView
    private lateinit var setupPrimaryBtn: TextView
    private lateinit var setupSecondaryBtn: TextView
    private lateinit var setupHelpTitle: TextView
    private lateinit var setupHelp: TextView

    private lateinit var chatLabel: TextView


    companion object {
        private val TIME_FMT = DateTimeFormatter.ofPattern("HH:mm")
        private const val REQ_PERMISSIONS = 2001
        private const val SIDE_MENU_WIDTH = 82
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ensureScreenUnlockedAndAwake()

        EchoMuseRuntime.initialize(this)
        EchoMuseService.start(this)
        uiScope.launch(Dispatchers.Default) { Backdrop.warmUp(this@MainActivity) }

        buildLayout()
        applyImmersiveFullscreen()
        window.decorView.post { applyImmersiveFullscreen() }
        requestRuntimePermissionsIfNeeded()

        uiScope.launch {
            EchoMuseRuntime.state.collect { st ->
                renderState(st)
            }
        }
        clockJob = uiScope.launch {
            while (isActive) {
                updateClockText()
                walk.tick(standbyContainer.isShown && standbyPage == StandbyPage.HOME && hasWindowFocus() && !hasOpenOverlay(),
                    EchoMuseRuntime.state.value.nightDimEnabled)
                maybeAutoSwitchScreen()
                delay(1000L)
            }
        }
        uiScope.launch { weatherFetchLoop() }
        uiScope.launch { switchBotFetchLoop() }
    }

    private suspend fun switchBotFetchLoop() {
        while (true) {
            if (switchBotConfigured) {
                refreshSwitchBotData(forceReloadDevices = false)
                delay(5 * 60_000L)
            } else {
                renderSwitchBotSnapshot()
                delay(60 * 60_000L)
            }
        }
    }

    private fun triggerSwitchBotManualRefresh() {
        if (switchBotFetching) return
        uiScope.launch {
            refreshSwitchBotData(forceReloadDevices = true)
        }
    }

    private suspend fun refreshSwitchBotData(forceReloadDevices: Boolean) {
        if (!switchBotConfigured) {
            renderSwitchBotSnapshot()
            return
        }
        if (switchBotFetching) return
        switchBotFetching = true
        if (::switchBotRefreshBtn.isInitialized) {
            switchBotRefreshBtn.isEnabled = false
            switchBotRefreshBtn.text = "更新中..."
        }
        try {
            val cached = if (forceReloadDevices) null else switchBotDevices
            val (devices, snapshot) = withContext(Dispatchers.IO) {
                SwitchBotClient.fetchSnapshot(
                    token = BuildConfig.SWITCHBOT_TOKEN,
                    secret = BuildConfig.SWITCHBOT_SECRET,
                    cachedDevices = cached,
                    roomConfigSpec = BuildConfig.SWITCHBOT_ROOMS,
                )
            }
            switchBotDevices = devices
            switchBotSnapshot = snapshot
        } catch (e: Exception) {
            val prev = switchBotSnapshot
            switchBotSnapshot = SwitchBotSnapshot(
                rooms = prev?.rooms.orEmpty(),
                updatedAt = prev?.updatedAt.orEmpty(),
                error = e.message ?: "取得エラー",
            )
        } finally {
            switchBotFetching = false
            if (::switchBotRefreshBtn.isInitialized) {
                switchBotRefreshBtn.isEnabled = true
                switchBotRefreshBtn.text = "更新"
            }
            renderSwitchBotSnapshot()
        }
    }

    // Current weather for Yamagata City (same location as the dashboard),
    // shown as an icon on the standby dashboard button. Refreshed every
    // 30 minutes; on failure the previous icon (or the "天気" text
    // fallback) stays and the fetch is retried after 5 minutes.
    private suspend fun weatherFetchLoop() {
        while (true) {
            val kind = withContext(Dispatchers.IO) { fetchWeatherKind() }
            if (kind != null) {
                weatherBtn.kind = kind
                weatherBtn.contentDescription =
                    "現在の天気: " + kind.label + "。ダッシュボードを表示"
                delay(30 * 60_000L)
            } else {
                delay(5 * 60_000L)
            }
        }
    }

    private fun fetchWeatherKind(): WeatherKind? = try {
        val url = URL(
            "https://api.open-meteo.com/v1/forecast" +
                "?latitude=35.681&longitude=139.767&current=weather_code",
        )
        val conn = url.openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 10_000
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                null
            } else {
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val code = JSONObject(body).getJSONObject("current").getInt("weather_code")
                weatherKindForCode(code)
            }
        } finally {
            conn.disconnect()
        }
    } catch (_: Exception) {
        null
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        ensureScreenUnlockedAndAwake()
        applyImmersiveFullscreen()
    }

    private fun ensureScreenUnlockedAndAwake() {
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        getSystemService(KeyguardManager::class.java)?.requestDismissKeyguard(this, null)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        renderState(EchoMuseRuntime.state.value)
        applyImmersiveFullscreen()
        EchoMuseRuntime.refreshPermissions()
        val permissions = EchoMuseRuntime.commandPermissions
        permissions.openSettings = ::openCommandSettings
        val command = permissions.takeOnReturn() ?: return
        uiScope.launch {
            val message = withContext(Dispatchers.IO) {
                command.retry(SystemClock.elapsedRealtime(), this@MainActivity) { name, params, owner ->
                    EchoMuseRuntime.executeDeviceCommand(name, params, owner)
                }
            }
            showCommandResult(message)
        }
    }

    private fun openCommandSettings(command: CommandPermissions.Pending): Boolean {
        val intent = if (command.brightness) {
            Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName"))
        } else {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                    Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                    ComponentName(this, MediaAccessService::class.java).flattenToString(),
                )
            } else {
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            }
        }
        return try {
            startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    private fun showCommandResult(message: String) {
        commandBanner?.let { rootFrame.removeView(it) }
        val banner = label(message, 23, true).apply {
            setTextColor(ink)
            background = roundedBg(mint, 25f)
            setPadding(24, 12, 24, 12)
            maxWidth = 864
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        commandBanner = banner
        val layout = FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
        layout.bottomMargin = 32
        rootFrame.addView(banner, layout)
        banner.postDelayed({
            if (commandBanner === banner) {
                rootFrame.removeView(banner)
                commandBanner = null
            }
        }, 5_000L)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        applyImmersiveFullscreen()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyImmersiveFullscreen()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (::notifyOverlay.isInitialized && notifyOverlay.visibility == View.VISIBLE) {
            EchoMuseRuntime.dismissNotifyCard()
            return
        }
        when {
            tokenEntry.isOpen -> return tokenEntry.close()
            voiceFlow.isOpen -> return voiceFlow.close()
            settings.isOpen -> return settings.back()
        }
        if (::dashboardContainer.isInitialized && standbyPage != StandbyPage.HOME) {
            setStandbyPage(StandbyPage.HOME)
            return
        }
        val st = EchoMuseRuntime.state.value
        when (st.effectiveStage) {
            ScreenStage.CALL -> {
                EchoMuseRuntime.hangupCall("back_button")
                return
            }
            ScreenStage.SETUP -> {
                if (st.setupOverrideStep != null && st.hasSdkToken && st.isPaired) {
                    EchoMuseRuntime.openSetupStep(null)
                    return
                }
            }
            ScreenStage.STANDBY -> {
                // Ignore Back on STANDBY so the resident display never leaves the screen.
                return
            }
        }
        @Suppress("DEPRECATION")
        super.onBackPressed()
    }

    override fun onPause() {
        resumed = false
        voiceFlow.close()
        settings.pause()
        EchoMuseRuntime.commandPermissions.openSettings = null
        super.onPause()
        walk.stop()
        releaseClip()
    }

    override fun onDestroy() {
        if (::dashboardWebView.isInitialized) dashboardWebView.destroy()
        releaseClip()
        clipMediaExecutor.shutdown()
        EchoMuseRuntime.attachVideoSurface(null)
        callLiveSurface?.release()
        callLiveSurface = null
        clockJob?.cancel()
        uiScope.cancel()
        super.onDestroy()
    }

    private fun applyImmersiveFullscreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.insetsController?.let { ctrl ->
                ctrl.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
                ctrl.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            // Android 9-10 (Fire OS 7) has no WindowInsetsController
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_FULLSCREEN
                )
        }
    }

    private fun requestRuntimePermissionsIfNeeded() {
        val required = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_ADVERTISE)
                add(Manifest.permission.BLUETOOTH_CONNECT)
            }
        }
        val needed = required.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }

        if (needed.isNotEmpty()) {
            requestPermissions(needed.toTypedArray(), REQ_PERMISSIONS)
        } else {
            EchoMuseRuntime.refreshPermissions()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        EchoMuseRuntime.refreshPermissions()
    }

    private fun buildLayout() {
        rootFrame = FrameLayout(this).apply {
            setBackgroundColor(0xFF11172E.toInt())
        }
        // The window may still be portrait here, so take the landscape size from the physical display.
        val screen = android.graphics.Point().also {
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getRealSize(it)
        }
        val screenW = maxOf(screen.x, screen.y)
        val screenH = minOf(screen.x, screen.y)
        val uiScale = minOf(screenW / 960f, screenH / 480f)
        extraH = (kotlin.math.ceil(screenH / uiScale).toInt() - 480).coerceAtLeast(0)
        val stage = FrameLayout(this).apply {
            pivotX = 0f
            pivotY = 0f
            scaleX = uiScale
            scaleY = uiScale
            translationX = (screenW - 960 * uiScale) / 2f
        }

        standbyContainer = buildStandbyLayout()
        callContainer = buildCallLayout()
        setupContainer = buildSetupLayout()
        suspendedPanel = buildSuspendedLayout()
        dashboardContainer = buildDashboardLayout()
        switchBotContainer = buildSwitchBotLayout()
        sideMenuBar = buildSideMenuBar()
        val engine = EchoMuseRuntime.requireWakeEngine()
        val syncOverlay = {
            if (!rendering) {
                if (resumed) renderState(EchoMuseRuntime.state.value) else if (hasOpenOverlay()) releaseClip()
            }
        }
        tokenEntry = TokenEntryView(this, onOpenChanged = syncOverlay)
        settings = SettingsView(
            this, uiScope, engine, flow = { voiceFlow }, enterToken = tokenEntry::open, onOpenChanged = syncOverlay,
        )
        voiceFlow = VoiceFlow(this, uiScope, engine, onOpenChanged = syncOverlay) { exit ->
            when (exit) {
                VoiceFlow.Exit.BACK -> settings.render(EchoMuseRuntime.state.value)
                VoiceFlow.Exit.VOICES -> settings.open(SettingsView.Page.VOICES)
                VoiceFlow.Exit.TRY -> settings.open(SettingsView.Page.TRY)
                VoiceFlow.Exit.HOME -> settings.close()
            }
        }
        notifyOverlay = buildNotifyLayout()

        dimScrimView = View(this).apply {
            setBackgroundColor(0x66000000)
            visibility = View.GONE
            isClickable = false
        }

        stage.addView(standbyContainer, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        stage.addView(callContainer, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        stage.addView(setupContainer, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        stage.addView(suspendedPanel, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        stage.addView(dashboardContainer, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        stage.addView(switchBotContainer, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        stage.place(sideMenuBar, 0, 0, SIDE_MENU_WIDTH, 480)
        for (overlay in listOf(settings, voiceFlow, tokenEntry)) {
            stage.addView(overlay, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        }
        stage.addView(notifyOverlay, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        rootFrame.addView(stage, FrameLayout.LayoutParams(960, 480 + extraH))
        rootFrame.addView(dimScrimView, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        setContentView(rootFrame)
        updateClockText()
    }

    private val mint = 0xFF9AF4E3.toInt()
    private val ink = 0xFF072E36.toInt()

    private fun label(value: String, size: Int, bold: Boolean = false) = TextView(this).apply {
        text = value
        setTextSize(TypedValue.COMPLEX_UNIT_PX, size.toFloat())
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        includeFontPadding = false
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun TextView.icon(id: Int, size: Int, color: Int = Color.WHITE) {
        val image = getDrawable(id)!!.mutate()
        image.setTint(color)
        image.setBounds(0, 0, size, size)
        compoundDrawablePadding = 10
        setCompoundDrawables(image, null, null, null)
    }

    // Extra design-space height on panels taller than 2:1 (0 on the Echo Show, 83 on a 1024x600 Fire 7).
    private var extraH = 0

    private fun roundButton(id: Int, description: String, action: () -> Unit) = label("", 1).apply {
        background = roundedBg(0x12FFFFFF, 27f, 0x2BFFFFFF, 1)
        icon(id, 26)
        setPadding(14, 0, 14, 0)
        contentDescription = description
        setOnClickListener { action() }
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            touchHeld = true
            walk.touch(true)
            swipeDownX = event.x
            swipeDownY = event.y
        }
        if (event.actionMasked == MotionEvent.ACTION_UP) {
            val dx = event.x - swipeDownX
            val dy = event.y - swipeDownY
            val stage = EchoMuseRuntime.state.value.effectiveStage
            if (kotlin.math.abs(dx) > 160f && kotlin.math.abs(dy) < 90f &&
                stage == ScreenStage.STANDBY &&
                !hasOpenOverlay()) {
                if (dx < 0) {
                    when (standbyPage) {
                        StandbyPage.HOME -> setStandbyPage(StandbyPage.WEATHER)
                        StandbyPage.WEATHER -> setStandbyPage(StandbyPage.SWITCHBOT)
                        StandbyPage.SWITCHBOT -> {}
                    }
                } else if (dx > 0) {
                    when (standbyPage) {
                        StandbyPage.SWITCHBOT -> setStandbyPage(StandbyPage.WEATHER)
                        StandbyPage.WEATHER -> setStandbyPage(StandbyPage.HOME)
                        StandbyPage.HOME -> {}
                    }
                }
            }
        }
        val handled = super.dispatchTouchEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            touchHeld = false
            walk.touch(false)
        }
        return handled
    }

    private fun buildSuspendedLayout() = FrameLayout(this).apply {
        visibility = View.GONE
        addView(ImageView(context).apply {
            setImageResource(R.drawable.lake)
            scaleType = ImageView.ScaleType.CENTER_CROP
        }, MATCH_PARENT, MATCH_PARENT)
        addView(View(context).apply { setBackgroundColor(0xB509152D.toInt()) }, MATCH_PARENT, MATCH_PARENT)
        place(label(getString(R.string.app_name), 24, true).apply {
            icon(R.drawable.ic_wave, 34, mint)
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            maxLines = 1
        }, 36, 24, 240, 54)
        place(roundButton(R.drawable.ic_gear, getString(R.string.cd_settings)) {
            settings.open()
        }, 866, 24, 54, 54)
        place(label(getString(R.string.suspended_title), 46, true), 0, 91 + extraH / 2, 960, 66)
        place(label(getString(R.string.suspended_subtitle), 30), 0, 170 + extraH / 2, 960, 54)
        place(label("muse.ai", 88, true).apply { setTextColor(mint) }, 0, 230 + extraH / 2, 960, 114)
        place(label(getString(R.string.suspended_footer), 24), 0, 383 + extraH / 2, 960, 48)
    }

    private fun buildStandbyLayout() = FrameLayout(this).apply {
        val lake = ImageView(context).apply {
            setImageResource(R.drawable.lake)
            scaleType = ImageView.ScaleType.CENTER_CROP
            translationX = 55f
        }
        place(lake, -67, -34, 1094, 548 + extraH)
        val shade = View(context).apply {
            background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(0x000A1536, 0x9E0A1536.toInt(), 0xBB0B1639.toInt()))
            alpha = 0f
        }
        place(shade, 240, 0, 720, 480 + extraH)
        val panel = FrameLayout(context).apply { clipChildren = false }
        addView(panel, MATCH_PARENT, MATCH_PARENT)
        val brand = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            chatLabel = label(getString(R.string.app_name), 24, true).apply {
                icon(R.drawable.ic_wave, 34, mint)
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            addView(chatLabel, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f))
            micState = label("", 17, true).apply { setPadding(12, 0, 0, 0) }
            addView(micState)
        }
        panel.place(brand, 104, 28, 396, 54)
        val clock = FrameLayout(context).apply {
            clockTextView = label("", 132).apply {
                typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
                letterSpacing = -0.04f
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
            }
            place(clockTextView, 0, 0, 396, 160)
            dateTextView = label("", 26).apply { gravity = Gravity.START or Gravity.CENTER_VERTICAL }
            place(dateTextView, 8, 152, 390, 42)
            pinnedNoticeView = label("", 17).apply { gravity = Gravity.START or Gravity.CENTER_VERTICAL }
            place(pinnedNoticeView, 8, 196, 394, 56)
        }
        panel.place(clock, 100, 135 + extraH / 2, 404, 256)
        clock.pivotY = 105f
        clock.pivotX = 172f
        val portrait = FrameLayout(context).apply {
            background = roundedBg(0x17FFFFFF, 212f)
        }
        panel.place(portrait, 514, 28 + extraH / 2, 424, 424)
        val rim = View(context).apply { background = roundedBg(0x75FFFFFF, 202f) }
        portrait.place(rim, 10, 10, 404, 404)
        standbyRing = MuseRingView(context)
        portrait.addView(standbyRing, MATCH_PARENT, MATCH_PARENT)
        standbyPrimaryCard = object : FrameLayout(context) {
            override fun dispatchTouchEvent(event: MotionEvent): Boolean {
                if (event.actionMasked == MotionEvent.ACTION_DOWN &&
                    kotlin.math.hypot(event.x - width / 2f, event.y - height / 2f) > width / 2f) return false
                return super.dispatchTouchEvent(event)
            }
        }.apply {
            background = roundedBg(Color.WHITE, 198f)
            outlineProvider = roundedOutline(198f)
            clipToOutline = true
            contentDescription = getString(R.string.cd_talk_with_muse)
        }
        portrait.place(standbyPrimaryCard, 14, 14, 396, 396)
        standbyAvatarImage = ImageView(context).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
        standbyPrimaryCard.place(standbyAvatarImage, 18, 34, 360, 360)
        standbyAvatarVideo = avatarVideo()
        standbyPrimaryCard.place(standbyAvatarVideo, 18, 34, 360, 360)
        standbyPrimaryTitle = label("", 23, true).apply {
            setTextColor(ink)
            setPadding(44, 0, 44, 0)
        }
        standbyPrimaryCard.addView(standbyPrimaryTitle, MATCH_PARENT, MATCH_PARENT)
        walk = StandbyMotion(panel)
    }

    private fun buildSideMenuBar() = FrameLayout(this).apply {
        setBackgroundColor(0xCC0A1228.toInt())
        val divider = View(context).apply { setBackgroundColor(0x26FFFFFF) }
        place(divider, SIDE_MENU_WIDTH - 1, 0, 1, 480)

        // Top-left: weather icon (home/switchbot) / back button (weather) at identical coordinates.
        weatherBtn = WeatherIconView(context).apply {
            background = roundedBg(0x12FFFFFF, 27f, 0x2BFFFFFF, 1)
            contentDescription = "天気ダッシュボードを表示"
            setOnClickListener { setStandbyPage(StandbyPage.WEATHER) }
        }
        place(weatherBtn, 14, 24, 54, 54)

        dashboardBackBtn = roundButton(R.drawable.ic_back, "待機画面に戻る") {
            setStandbyPage(StandbyPage.HOME)
        }.apply {
            background = roundedBg(0x339AF4E3, 27f, mint, 2)
            icon(R.drawable.ic_back, 26, mint)
            visibility = View.GONE
        }
        place(dashboardBackBtn, 14, 24, 54, 54)

        // Second from top: SwitchBot room temperature/humidity page toggle.
        switchBotBtn = roundButton(R.drawable.ic_home, "部屋の温湿度を表示") {
            if (standbyPage == StandbyPage.SWITCHBOT) {
                setStandbyPage(StandbyPage.HOME)
            } else {
                setStandbyPage(StandbyPage.SWITCHBOT)
            }
        }
        place(switchBotBtn, 14, 92, 54, 54)

        // Bottom-left (above settings): night-dim / brightness toggle.
        standbyNightBtn = roundButton(R.drawable.ic_moon, getString(R.string.cd_night_mode)) {
            EchoMuseRuntime.toggleNightDim()
        }
        place(standbyNightBtn, 14, 334, 54, 54)

        // Bottom-left: settings button.
        val gear = roundButton(R.drawable.ic_gear, getString(R.string.cd_settings)) {
            walk.stop()
            settings.open()
        }
        place(gear, 14, 402, 54, 54)
    }

    // Burn-in protection: automatically alternate between the standby
    // (avatar) screen and the dashboard (weather) screen at the same
    // random 5-10 minute interval the former left/right swap motion used
    // (Random.nextLong(300_000, 600_001)). Paused during calls, notify
    // cards, setup/suspended screens, settings, and while touching.
    private fun scheduleAutoSwitch() {
        nextAutoSwitchAt = SystemClock.uptimeMillis() +
            kotlin.random.Random.nextLong(300_000, 600_001)
    }

    private fun maybeAutoSwitchScreen() {
        if (nextAutoSwitchAt == 0L) {
            scheduleAutoSwitch()
            return
        }
        val st = EchoMuseRuntime.state.value
        val blocked = st.effectiveStage != ScreenStage.STANDBY ||
            st.suspendedVmId != null ||
            st.notifyCard != null ||
            hasOpenOverlay() ||
            touchHeld ||
            !hasWindowFocus()
        if (blocked) {
            // Pause the countdown (clock loop ticks once per second).
            nextAutoSwitchAt += 1000L
            return
        }
        if (SystemClock.uptimeMillis() >= nextAutoSwitchAt) {
            val next = when (standbyPage) {
                StandbyPage.HOME -> StandbyPage.WEATHER
                StandbyPage.WEATHER -> if (switchBotConfigured) StandbyPage.SWITCHBOT else StandbyPage.HOME
                StandbyPage.SWITCHBOT -> StandbyPage.HOME
            }
            setStandbyPage(next, manual = false)
            scheduleAutoSwitch()
        }
    }

    private fun updateSideMenuButtons() {
        weatherBtn.visibility = if (standbyPage == StandbyPage.WEATHER) View.GONE else View.VISIBLE
        dashboardBackBtn.visibility = if (standbyPage == StandbyPage.WEATHER) View.VISIBLE else View.GONE
        val sbActive = standbyPage == StandbyPage.SWITCHBOT
        switchBotBtn.background = if (sbActive) {
            roundedBg(0x339AF4E3, 27f, mint, 2)
        } else {
            roundedBg(0x12FFFFFF, 27f, 0x2BFFFFFF, 1)
        }
        switchBotBtn.icon(
            if (sbActive) R.drawable.ic_back else R.drawable.ic_home,
            26,
            if (sbActive) mint else Color.WHITE,
        )
        switchBotBtn.contentDescription = if (sbActive) "待機画面に戻る" else "部屋の温湿度を表示"
    }

    private fun setStandbyPage(page: StandbyPage, manual: Boolean = true) {
        if (manual) scheduleAutoSwitch()
        standbyPage = page
        updateSideMenuButtons()
        if (page != StandbyPage.HOME) {
            walk.stop()
        }
        if (page == StandbyPage.WEATHER) {
            if (!dashboardLoaded) {
                dashboardLoaded = true
                dashboardWebView.loadUrl("file:///android_asset/echo-clock.html")
            }
            dashboardContainer.visibility = View.VISIBLE
            switchBotContainer.visibility = View.GONE
        } else if (page == StandbyPage.SWITCHBOT) {
            dashboardContainer.visibility = View.GONE
            switchBotContainer.visibility = View.VISIBLE
            renderSwitchBotSnapshot()
            if (switchBotConfigured && switchBotSnapshot == null && !switchBotFetching) {
                triggerSwitchBotManualRefresh()
            }
        } else {
            dashboardContainer.visibility = View.GONE
            switchBotContainer.visibility = View.GONE
        }
    }

    private fun buildSwitchBotLayout() = FrameLayout(this).apply {
        visibility = View.GONE
        setBackgroundColor(0xFF0B1020.toInt())

        val content = FrameLayout(context)
        place(content, SIDE_MENU_WIDTH, 0, 960 - SIDE_MENU_WIDTH, 480)

        // Header bar
        val title = label("部屋の温湿度", 28, true).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setTextColor(0xFFE8EDF9.toInt())
        }
        content.place(title, 24, 16, 360, 44)

        switchBotUpdatedView = label("", 18).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setTextColor(0xFF9AA8C7.toInt())
        }
        content.place(switchBotUpdatedView, 400, 16, 330, 44)

        switchBotRefreshBtn = label("更新", 18, true).apply {
            background = roundedBg(0x18FFFFFF, 20f, 0x33FFFFFF, 1)
            setTextColor(0xFFE8EDF9.toInt())
            setOnClickListener { triggerSwitchBotManualRefresh() }
        }
        content.place(switchBotRefreshBtn, 744, 18, 108, 40)

        val divider = View(context).apply { setBackgroundColor(0xFF2A3557.toInt()) }
        content.place(divider, 24, 70, 830, 1)

        val scroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        switchBotGrid = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 18, 24, 20)
        }
        scroll.addView(switchBotGrid, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        content.place(scroll, 0, 72, 960 - SIDE_MENU_WIDTH, 408)

        switchBotEmptyView = label("", 22).apply {
            setTextColor(0xFF9AA8C7.toInt())
            gravity = Gravity.CENTER
            setPadding(40, 20, 40, 20)
        }
        content.place(switchBotEmptyView, 24, 96, 830, 340)
    }

    private fun renderSwitchBotSnapshot() {
        if (!::switchBotGrid.isInitialized) return
        switchBotGrid.removeAllViews()

        if (!switchBotConfigured) {
            switchBotUpdatedView.text = "未設定"
            switchBotEmptyView.visibility = View.VISIBLE
            switchBotEmptyView.text =
                "SwitchBot API が未設定です。\nlocal.properties に switchbot.token と switchbot.secret を設定して再ビルドしてください。"
            return
        }

        val snap = switchBotSnapshot
        if (snap == null) {
            switchBotUpdatedView.text = if (switchBotFetching) "取得中..." else ""
            switchBotEmptyView.visibility = View.VISIBLE
            switchBotEmptyView.text = "SwitchBot から各部屋の温湿度を取得しています..."
            return
        }

        switchBotUpdatedView.text = buildString {
            if (snap.updatedAt.isNotEmpty()) append("${snap.updatedAt} 更新")
            if (!snap.error.isNullOrBlank()) {
                if (isNotEmpty()) append("  ")
                append("⚠ 通信エラー")
            }
        }

        val rooms = snap.rooms
        if (rooms.isEmpty()) {
            switchBotEmptyView.visibility = View.VISIBLE
            switchBotEmptyView.text = if (!snap.error.isNullOrBlank()) {
                "データ取得に失敗しました\n${snap.error}"
            } else {
                "温湿度計デバイスが見つかりませんでした"
            }
            return
        }

        switchBotEmptyView.visibility = View.GONE
        val cols = if (rooms.size <= 4) 2 else 3
        val gap = 16
        val rowCount = (rooms.size + cols - 1) / cols
        val cardHeight = if (rowCount <= 2) 178 else 160

        for (r in 0 until rowCount) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            val rowLp = LinearLayout.LayoutParams(MATCH_PARENT, cardHeight).apply {
                if (r > 0) topMargin = gap
            }
            for (c in 0 until cols) {
                val idx = r * cols + c
                val cellLp = LinearLayout.LayoutParams(0, MATCH_PARENT, 1f).apply {
                    if (c > 0) leftMargin = gap
                }
                if (idx < rooms.size) {
                    row.addView(buildSwitchBotRoomCard(rooms[idx], compact = cols >= 3), cellLp)
                } else {
                    row.addView(View(this), cellLp)
                }
            }
            switchBotGrid.addView(row, rowLp)
        }
    }

    private fun buildSwitchBotRoomCard(room: SwitchBotRoomReading, compact: Boolean): LinearLayout {
        val tempColor = when {
            room.temperature == null -> 0xFF9AA8C7.toInt()
            room.temperature >= 28.0 -> 0xFFFF949A.toInt()
            room.temperature <= 16.0 -> 0xFF79B8FF.toInt()
            else -> 0xFFF5C97D.toInt()
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(0xFF141D35.toInt(), 18f, 0xFF2A3557.toInt(), 1)
            setPadding(20, 14, 20, 14)

            val nameView = label(room.name, if (compact) 20 else 24, true).apply {
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                setTextColor(0xFFE8EDF9.toInt())
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            addView(nameView, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

            val metricsRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.BOTTOM
            }
            val tempText = room.temperature?.let { String.format(java.util.Locale.US, "%.1f°C", it) } ?: "--.-°C"
            val tempView = label(tempText, if (compact) 38 else 48, true).apply {
                gravity = Gravity.START or Gravity.BOTTOM
                setTextColor(tempColor)
                maxLines = 1
            }
            metricsRow.addView(tempView, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))

            val humText = room.humidity?.let { "$it%" } ?: "--%"
            val humView = label(humText, if (compact) 24 else 30, true).apply {
                gravity = Gravity.END or Gravity.BOTTOM
                setTextColor(mint)
                maxLines = 1
            }
            metricsRow.addView(humView, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
            addView(
                metricsRow,
                LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f).apply { topMargin = 6 },
            )

            val subParts = mutableListOf<String>()
            room.co2?.let { subParts += "CO2 ${it} ppm" }
            room.battery?.let { subParts += "電池 ${it}%" }
            if (subParts.isEmpty()) subParts += room.deviceType
            val subWarn = (room.co2 != null && room.co2 >= 1000) || (room.battery != null && room.battery <= 20)
            val subView = label(subParts.joinToString("   "), if (compact) 15 else 17).apply {
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                setTextColor(if (subWarn) 0xFFFF949A.toInt() else 0xFF9AA8C7.toInt())
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            addView(subView, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = 6 })
        }
    }

    private fun buildDashboardLayout() = FrameLayout(this).apply {
        visibility = View.GONE
        setBackgroundColor(0xFF0B1020.toInt())
        dashboardWebView = WebView(context).apply {
            setBackgroundColor(0xFF0B1020.toInt())
            webViewClient = WebViewClient()
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.allowFileAccess = true
            settings.allowContentAccess = true
            settings.textZoom = 100
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        place(dashboardWebView, SIDE_MENU_WIDTH, 0, 960 - SIDE_MENU_WIDTH, 480)
        val talkBtn = label("話す", 24, true).apply {
            setTextColor(ink)
            background = roundedBg(mint, 32f)
            contentDescription = "Muse と話す"
            setOnClickListener { EchoMuseRuntime.startVoiceCall() }
        }
        place(talkBtn, 104, 396, 150, 64)
    }

    private fun buildNotifyLayout() = FrameLayout(this).apply {
        visibility = View.GONE
        // Dim scrim: visual only, touches outside the card fall through so
        // underlying controls (e.g. call hang-up) stay reachable.
        addView(View(context).apply {
            setBackgroundColor(0x73000000)
            isClickable = false
        }, MATCH_PARENT, MATCH_PARENT)
        val card = FrameLayout(context).apply {
            background = roundedBg(0xFF151C33.toInt(), 28f, 0xFF2A3557.toInt(), 2)
            isClickable = true
        }
        place(card, 140, 84, 680, 300)
        notifyTitleView = label("", 40, true).apply {
            setTextColor(0xFFF5C97D.toInt())
            setPadding(36, 0, 36, 0)
        }
        card.place(notifyTitleView, 0, 28, 680, 58)
        notifyTextView = label("", 32).apply {
            setPadding(36, 0, 36, 0)
        }
        card.place(notifyTextView, 0, 96, 680, 104)
        val closeBtn = label("閉じる", 26, true).apply {
            setTextColor(ink)
            background = roundedBg(mint, 32f)
            contentDescription = "通知を閉じる"
            setOnClickListener { EchoMuseRuntime.dismissNotifyCard() }
        }
        card.place(closeBtn, 230, 212, 220, 64)
    }

    private fun buildCallLayout() = FrameLayout(this).apply {
        visibility = View.GONE
        addView(Backdrop(context), MATCH_PARENT, MATCH_PARENT)
        callLiveVideoView = TextureView(context).apply {
            visibility = View.GONE
            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                    callLiveSurface?.release()
                    val surf = Surface(st)
                    callLiveSurface = surf
                    // Wait for any queued avatar MediaPlayer.release() on clipMediaExecutor so MT8163B hardware
                    // H.264 decoder is guaranteed free before AndroidH264SurfaceDecoder opens.
                    runCatching {
                        clipMediaExecutor.execute {
                            runOnUiThread {
                                if (callLiveSurface === surf) {
                                    EchoMuseRuntime.attachVideoSurface(surf)
                                    if (lastLiveVideoW > 0 && lastLiveVideoH > 0) {
                                        applyAspectFitMatrix(callLiveVideoView, lastLiveVideoW, lastLiveVideoH)
                                    }
                                }
                            }
                        }
                    }.onFailure {
                        EchoMuseRuntime.attachVideoSurface(surf)
                        if (lastLiveVideoW > 0 && lastLiveVideoH > 0) {
                            applyAspectFitMatrix(callLiveVideoView, lastLiveVideoW, lastLiveVideoH)
                        }
                    }
                }

                override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {
                    if (lastLiveVideoW > 0 && lastLiveVideoH > 0) {
                        applyAspectFitMatrix(callLiveVideoView, lastLiveVideoW, lastLiveVideoH)
                    }
                }

                override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                    EchoMuseRuntime.attachVideoSurface(null)
                    callLiveSurface?.release()
                    callLiveSurface = null
                    return true
                }

                override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
            }
        }
        callView = CallView(context)
        val disc = callView.orb.disc
        // Below the still picture: live video on white, hidden by a cover until it starts.
        disc.addView(View(context).apply { setBackgroundColor(Color.WHITE) }, 0, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        disc.addView(callLiveVideoView, 1, FrameLayout.LayoutParams(350, 350, Gravity.CENTER))
        callLiveVideoCover = View(context).apply { setBackgroundColor(0xFF11172E.toInt()) }
        disc.addView(callLiveVideoCover, 2, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        callAvatarVideo = avatarVideo()
        disc.place(callAvatarVideo, 19, 38, 382, 382)
        callClipShade = View(context).apply { setBackgroundColor(0x66000000) }
        disc.addView(callClipShade, MATCH_PARENT, MATCH_PARENT)
        addView(callView, FrameLayout.LayoutParams(960, 480, Gravity.CENTER))
    }

    private fun buildSetupLayout() = FrameLayout(this).apply {
        visibility = View.GONE
        setupStepHeader = label("", 30, true).apply { gravity = Gravity.CENTER_VERTICAL }
        place(setupStepHeader, 40, 28, 750, 54)
        setupCloseBtn = roundButton(R.drawable.ic_close, getString(R.string.cd_back_to_standby)) { EchoMuseRuntime.openSetupStep(null) }
        place(setupCloseBtn, 866, 28, 54, 54)
        setupTitle = label("", 26, true)
        place(setupTitle, 40, 94 + extraH / 2, 880, 44)
        setupStatus = label("", 20).apply { setTextColor(mint) }
        place(setupStatus, 40, 140 + extraH / 2, 880, 74)
        setupHelpTitle = label("", 20, true)
        place(setupHelpTitle, 40, 218 + extraH / 2, 880, 36)
        setupHelp = label("", 19).apply {
            setTextColor(0xFFD4DAEF.toInt())
            setLineSpacing(6f, 1f)
        }
        place(setupHelp, 40, 256 + extraH / 2, 880, 108)
        val actions = LinearLayout(context).apply { gravity = Gravity.CENTER }
        setupSecondaryBtn = label("", 20, true).apply {
            background = roundedBg(0x12FFFFFF, 30f, 0x2BFFFFFF, 1)
            setPadding(26, 0, 26, 0)
        }
        actions.addView(setupSecondaryBtn, LinearLayout.LayoutParams(WRAP_CONTENT, 60).apply { marginEnd = 16 })
        setupPrimaryBtn = label("", 20, true).apply {
            setTextColor(ink)
            setPadding(30, 0, 30, 0)
        }
        actions.addView(setupPrimaryBtn, WRAP_CONTENT, 60)
        place(actions, 40, 380 + extraH / 2, 880, 60)
    }

    private fun updateClockText() {
        if (!::clockTextView.isInitialized) return
        val now = LocalDateTime.now()
        val timeText = TIME_FMT.format(now)
        val dateText = DateTimeFormatter.ofPattern(getString(R.string.standby_date_pattern), Locale.getDefault()).format(now)
        if (clockTextView.text.toString() != timeText) {
            clockTextView.text = timeText
        }
        if (dateTextView.text.toString() != dateText) {
            dateTextView.text = dateText
        }
    }

    private var lastAppliedDimBrightness: Boolean? = null
    private var lastRenderedStage: ScreenStage? = null
    private var rendering = false

    private fun renderState(st: EchoMuseUiState) {
        if (rendering) return
        rendering = true
        try {
            renderStateLocked(st)
        } finally {
            rendering = false
        }
    }

    private fun renderStateLocked(st: EchoMuseUiState) {
        val stage = st.effectiveStage
        if (st.setupOverrideStep == 3 && settings.isPairing) {
            // Pairing again from the settings ends where it started, not in the first-time setup.
            settings.showPaired()
            EchoMuseRuntime.openSetupStep(null)
            return
        }
        if (stage != ScreenStage.STANDBY || !st.isPaired) {
            if (settings.isOpen) tokenEntry.close()
            voiceFlow.close(VoiceFlow.Exit.HOME)
            settings.close()
        }
        if (stage != lastRenderedStage) {
            lastRenderedStage = stage
            applyImmersiveFullscreen()
            if (stage == ScreenStage.CALL) {
                tokenEntry.close()
                callView.start()
                lastLiveVideoW = 0
                lastLiveVideoH = 0
            }
        }
        val applyLowBrightness = st.nightDimEnabled && stage != ScreenStage.CALL && !st.wakeTuning
        dimScrimView.visibility = if (applyLowBrightness) View.VISIBLE else View.GONE
        if (lastAppliedDimBrightness != applyLowBrightness) {
            lastAppliedDimBrightness = applyLowBrightness
            val lp = window.attributes
            lp.screenBrightness = if (applyLowBrightness) 0.02f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            window.attributes = lp
        }

        val showSuspended = stage == ScreenStage.STANDBY && st.suspendedVmId != null
        val showStandby = stage == ScreenStage.STANDBY && !showSuspended
        if (!showStandby) standbyPage = StandbyPage.HOME
        dashboardContainer.visibility =
            if (standbyPage == StandbyPage.WEATHER && showStandby) View.VISIBLE else View.GONE
        switchBotContainer.visibility =
            if (standbyPage == StandbyPage.SWITCHBOT && showStandby) View.VISIBLE else View.GONE
        sideMenuBar.visibility = if (showStandby) View.VISIBLE else View.GONE
        updateSideMenuButtons()
        suspendedPanel.visibility = if (showSuspended) View.VISIBLE else View.GONE
        standbyContainer.visibility = if (showStandby) View.VISIBLE else View.GONE
        callContainer.visibility = if (stage == ScreenStage.CALL) View.VISIBLE else View.GONE
        setupContainer.visibility = if (stage == ScreenStage.SETUP) View.VISIBLE else View.GONE

        val notify = st.notifyCard
        if (notify == null) {
            notifyOverlay.visibility = View.GONE
            renderedNotifyId = null
        } else {
            if (renderedNotifyId != notify.id) {
                renderedNotifyId = notify.id
                notifyTitleView.text = notify.title
                notifyTextView.text = notify.text
            }
            notifyOverlay.visibility = View.VISIBLE
        }

        if (stage == ScreenStage.STANDBY) {
            val pending = st.pendingWakeEnrollment
            if (resumed && pending != null && st.isPaired && !voiceFlow.isOpen) {
                EchoMuseRuntime.consumePendingWakeEnrollment(pending.id)?.let { request ->
                    settings.close()
                    voiceFlow.continueFromCall(request)
                }
            }
        }

        val overlayOpen = hasOpenOverlay()
        if (stage != ScreenStage.STANDBY || showSuspended || overlayOpen) walk.stop()
        // Live H.264 and avatar clips share the hardware decoder, so release the clip first.
        if (stage == ScreenStage.SETUP || (stage == ScreenStage.CALL && st.videoCallEnabled) || overlayOpen) releaseClip()
        ensureStillBitmapLoaded(st.avatarAssets)

        when (stage) {
            ScreenStage.STANDBY -> if (!showSuspended) renderStandby(st, overlayOpen) else releaseClip()
            ScreenStage.CALL -> renderCall(st)
            ScreenStage.SETUP -> renderSetup(st)
        }
        settings.render(st)
    }

    private fun hasOpenOverlay(): Boolean = settings.isOpen || voiceFlow.isOpen || tokenEntry.isOpen

    private fun renderStandby(st: EchoMuseUiState, overlayOpen: Boolean) {
        val label = when (val selected = st.chats?.selected) {
            ChatTargets.MAIN -> getString(R.string.app_name)
            null -> getString(R.string.standby_chat_load_error)
            else -> selected
        }
        if (chatLabel.text != label) chatLabel.text = label
        val muted = st.hardwareMicMuted
        val blocked = muted && st.errorSeverity == ErrorSeverity.NONE
        standbyPrimaryCard.isEnabled = !blocked
        if (micState.tag != muted) {
            micState.tag = muted
            micState.text = if (muted) getString(R.string.standby_mic_off) else ""
            micState.contentDescription = if (muted) getString(R.string.cd_mic_off) else getString(R.string.cd_mic_on)
            micState.setTextColor(0xFFFF949A.toInt())
            micState.icon(if (muted) R.drawable.ic_muted else R.drawable.ic_mic, 25,
                if (muted) 0xFFFF949A.toInt() else mint)
        }
        if (standbyNightBtn.tag != st.nightDimEnabled) {
            standbyNightBtn.tag = st.nightDimEnabled
            standbyNightBtn.icon(if (st.nightDimEnabled) R.drawable.ic_sun else R.drawable.ic_moon, 26)
            standbyNightBtn.contentDescription = if (st.nightDimEnabled) getString(R.string.cd_normal_brightness) else getString(R.string.cd_night_mode)
        }
        pinnedNoticeView.text = st.pinnedNotice.ifEmpty { if (!st.linkConnected) st.linkStatusText else "" }
        val hasAvatar = st.errorSeverity == ErrorSeverity.NONE && st.avatarAssets.hasAnyMedia
        standbyRing.showProblem(st.errorSeverity, nightDim = st.nightDimEnabled)
        standbyPrimaryTitle.visibility = if (hasAvatar) View.GONE else View.VISIBLE
        if (hasAvatar) {
            if (loadedStillBitmap != null) {
                standbyAvatarImage.setImageBitmap(loadedStillBitmap)
                standbyAvatarImage.visibility = View.VISIBLE
            } else {
                standbyAvatarImage.visibility = View.GONE
            }
            if (overlayOpen) releaseClip() else showClip(standbyAvatarVideo, st.avatarAssets.idleClip, st.avatarAssets)
            standbyPrimaryCard.setOnClickListener {
                EchoMuseRuntime.startVoiceCall()
            }
            standbyPrimaryCard.setOnLongClickListener(null)
        } else {
            releaseClip()
            standbyAvatarVideo.visibility = View.GONE
            standbyAvatarImage.visibility = View.GONE
            standbyPrimaryTitle.text = st.errorMessage.ifEmpty { st.museName } +
                if (st.errorSeverity == ErrorSeverity.NETWORK_WARNING) getString(R.string.standby_long_press_wifi) else ""
            standbyPrimaryCard.setOnClickListener {
                when (st.errorSeverity) {
                    ErrorSeverity.AUTH_REQUIRED -> EchoMuseRuntime.openSetupStep(2)
                    ErrorSeverity.NETWORK_WARNING -> EchoMuseRuntime.reconnectNow()
                    else -> EchoMuseRuntime.startVoiceCall()
                }
            }
            standbyPrimaryCard.setOnLongClickListener(null)
            if (st.errorSeverity == ErrorSeverity.NETWORK_WARNING) {
                standbyPrimaryCard.setOnLongClickListener {
                    startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
                    true
                }
            }
        }
    }

    private fun renderCall(st: EchoMuseUiState) {
        // TextureView only creates its surface while VISIBLE, so a cover hides it until live video starts.
        val live = st.videoCallEnabled && st.liveVideoActive
        callLiveVideoView.visibility = if (st.videoCallEnabled) View.VISIBLE else View.GONE
        val muted = st.callTurn == Turn.WARN
        callLiveVideoCover.visibility = if (live && !muted) View.GONE else View.VISIBLE
        if (live && st.liveVideoWidth > 0 && st.liveVideoHeight > 0 &&
            (st.liveVideoWidth != lastLiveVideoW || st.liveVideoHeight != lastLiveVideoH)) {
            lastLiveVideoW = st.liveVideoWidth
            lastLiveVideoH = st.liveVideoHeight
            applyAspectFitMatrix(callLiveVideoView, lastLiveVideoW, lastLiveVideoH)
        }
        val assets = st.avatarAssets
        val clip = if (st.videoCallEnabled || muted) null else when (st.callPhase) {
            CallPhase.CONNECTING, CallPhase.WAKING_VM -> assets.wakingClip
            CallPhase.THINKING -> assets.workingClip
            else -> assets.idleClip
        }
        showClip(callAvatarVideo, clip, assets)
        callClipShade.visibility = if (clip != null && st.callTurn == Turn.WAIT) View.VISIBLE else View.GONE
        callView.render(st, live)
    }

    private fun renderSetup(st: EchoMuseUiState) {
        val step = st.effectiveSetupStep
        setupCloseBtn.visibility = if (st.hasSdkToken && st.isPaired) View.VISIBLE else View.GONE
        setupStatus.setTextColor(when (st.errorSeverity) {
            ErrorSeverity.AUTH_REQUIRED -> 0xFFEF4444.toInt()
            ErrorSeverity.NETWORK_WARNING -> 0xFFF59E0B.toInt()
            ErrorSeverity.NONE -> mint
        })

        setupPrimaryBtn.background = roundedBg(if (step == 2 && st.pairingWindowOpen) 0xFFF59E0B.toInt() else mint, 30f)
        when (step) {
            1 -> {
                setupStepHeader.text = getString(R.string.setup_step1_header)
                setupTitle.text = getString(R.string.setup_step1_title)
                setupStatus.text = if (st.hasSdkToken) {
                    getString(R.string.setup_step1_registered, st.sdkTokenMasked, st.sdkTokenFingerprint)
                } else {
                    getString(R.string.setup_step1_prompt)
                }
                if (st.hasSdkToken) {
                    setupPrimaryBtn.text = getString(R.string.setup_step1_next)
                    setupPrimaryBtn.setOnClickListener { EchoMuseRuntime.openSetupStep(2) }
                    setupSecondaryBtn.visibility = View.VISIBLE
                    setupSecondaryBtn.text = getString(R.string.settings_action_change)
                    setupSecondaryBtn.setOnClickListener { tokenEntry.open() }
                } else {
                    setupPrimaryBtn.text = getString(R.string.setup_step1_enter_on_screen)
                    setupPrimaryBtn.setOnClickListener { tokenEntry.open() }
                    setupSecondaryBtn.visibility = View.GONE
                }

                setupHelpTitle.text = getString(R.string.setup_step1_help_title)
                setupHelp.text = getString(R.string.setup_step1_help_body)
            }
            2 -> {
                setupStepHeader.text = getString(R.string.setup_step2_header)
                setupTitle.text = "${st.bleName}"
                if (st.pairingWindowOpen) {
                    val mm = st.pairingRemainingSec / 60
                    val ss = st.pairingRemainingSec % 60
                    setupStatus.text = getString(R.string.setup_step2_open_status, mm, ss, st.pairingStatusText)
                    setupPrimaryBtn.text = getString(R.string.setup_step2_stop)

                    setupPrimaryBtn.setOnClickListener { EchoMuseRuntime.stopBlePairing() }
                } else {
                    setupStatus.text = st.pairingStatusText.ifEmpty {
                        if (st.needsPairingRepair) getString(R.string.setup_step2_repair_notice)
                        else getString(R.string.setup_step2_idle_notice)
                    }
                    setupPrimaryBtn.text = getString(
                        if (st.isPaired || st.needsPairingRepair) R.string.setup_step2_start_repair else R.string.setup_step2_start,
                    )
                    setupPrimaryBtn.setOnClickListener { EchoMuseRuntime.startBlePairing(force = st.isPaired) }
                }
                setupSecondaryBtn.visibility = View.VISIBLE
                setupSecondaryBtn.text = getString(R.string.setup_step2_back_token)
                setupSecondaryBtn.setOnClickListener {
                    EchoMuseRuntime.stopBlePairing()
                    EchoMuseRuntime.openSetupStep(1)
                }

                setupHelpTitle.text = getString(R.string.setup_step2_help_title)
                setupHelp.text = getString(R.string.setup_step2_help_body)
            }
            else -> {
                setupStepHeader.text = getString(R.string.setup_step3_header)
                setupTitle.text = getString(R.string.setup_step3_title, st.museName)
                setupStatus.text = getString(R.string.setup_step3_status, st.nodeId, st.linkStatusText)
                setupPrimaryBtn.text = getString(R.string.setup_step3_start)

                setupPrimaryBtn.setOnClickListener { EchoMuseRuntime.openSetupStep(null) }
                setupSecondaryBtn.visibility = View.GONE

                setupHelpTitle.text = getString(R.string.setup_step3_help_title)
                setupHelp.text = getString(R.string.setup_step3_help_body)
            }
        }
    }

    private fun stillCacheKey(assets: AvatarAssets): String? {
        val file = assets.stillFile?.takeIf { it.isFile } ?: assets.idleClip ?: return null
        return "${assets.idleClip?.path}|${assets.idleVersion}|${assets.ownerKey}|${file.absolutePath}|${assets.revision}|${assets.stillVersion}|${file.lastModified()}|${file.length()}"
    }

    private fun ensureStillBitmapLoaded(assets: AvatarAssets) {
        val key = stillCacheKey(assets)
        if (key == loadedStillKey) return
        loadedStillKey = key
        val path = assets.stillFile?.takeIf { it.isFile }?.absolutePath
        loadedStillBitmap = if (path != null) {
            try {
                BitmapFactory.decodeFile(path)
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }
        loadFace(assets.idleClip?.takeIf { it.isFile })
    }

    /** The still can show the whole body, so the face comes from the clip that the standby screen plays. */
    private fun loadFace(clip: File?) {
        MuseFace.bitmap = loadedStillBitmap
        faceJob?.cancel()
        if (clip == null) return
        faceJob = uiScope.launch {
            val frame = withContext(Dispatchers.IO) {
                val reader = MediaMetadataRetriever()
                try {
                    reader.setDataSource(clip.absolutePath)
                    reader.getFrameAtTime(0L)
                } catch (e: RuntimeException) {
                    Log.w("EchoMuse", "Muse's face was not read: ${e.message}")
                    null
                } finally {
                    reader.release()
                }
            } ?: return@launch
            MuseFace.bitmap = frame
            renderState(EchoMuseRuntime.state.value)
        }
    }

    private fun avatarVideo() = TextureView(this).apply {
        visibility = View.GONE
        isOpaque = false
        val view = this
        surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                if (resumed && view.isShown) renderState(EchoMuseRuntime.state.value)
            }

            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {
                if (view === clipTarget && clipVideoW > 0 && clipVideoH > 0) {
                    applyAspectFitMatrix(view, clipVideoW, clipVideoH)
                }
            }

            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                if (view === clipTarget && clipPlayer != null) {
                    releaseClip(surfaceTextureToRelease = st)
                    return false
                }
                return true
            }

            override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
        }
    }

    private fun showClip(view: TextureView, file: File?, assets: AvatarAssets) {
        view.visibility = if (file == null) View.GONE else View.VISIBLE
        if (view === clipTarget && playingClip == file && playingAssets == assets) return
        releaseClip()
        if (!resumed || file == null) return
        val texture = view.surfaceTexture ?: return
        val surface = try {
            Surface(texture)
        } catch (_: Exception) {
            view.visibility = View.GONE
            return
        }
        val gen = clipGen.incrementAndGet()
        val player = MediaPlayer()
        clipPlayer = player
        clipTarget = view
        playingClip = file
        playingAssets = assets
        clipVideoW = 0
        clipVideoH = 0
        player.setOnVideoSizeChangedListener { mp, w, h ->
            if (mp === clipPlayer) {
                clipVideoW = w
                clipVideoH = h
                applyAspectFitMatrix(view, w, h)
            }
        }
        player.setOnPreparedListener { mp ->
            if (mp === clipPlayer && clipGen.get() == gen) {
                runCatching { mp.start() }
            }
        }
        player.setOnErrorListener { mp, _, _ ->
            if (mp === clipPlayer) {
                view.visibility = View.GONE
                releaseClip()
            }
            true
        }
        val path = file.absolutePath
        runCatching {
            clipMediaExecutor.execute {
                try {
                    if (clipGen.get() != gen) {
                        runCatching { player.release() }
                        return@execute
                    }
                    player.setDataSource(path)
                    player.setSurface(surface)
                    player.setVolume(0f, 0f)
                    player.isLooping = true
                    if (clipGen.get() != gen) {
                        runCatching { player.release() }
                        return@execute
                    }
                    player.prepareAsync()
                } catch (_: Exception) {
                    runCatching { player.release() }
                    runOnUiThread {
                        if (clipPlayer === player) {
                            view.visibility = View.GONE
                            clipPlayer = null
                            clipTarget = null
                            playingClip = null
                            playingAssets = null
                        }
                    }
                } finally {
                    runCatching { surface.release() }
                }
            }
        }.onFailure {
            runCatching { surface.release() }
            runCatching { player.release() }
            view.visibility = View.GONE
            clipPlayer = null
            clipTarget = null
            playingClip = null
            playingAssets = null
        }
    }

    private fun releaseClip(surfaceTextureToRelease: SurfaceTexture? = null) {
        clipGen.incrementAndGet()
        val player = clipPlayer
        clipPlayer = null
        clipTarget = null
        playingClip = null
        playingAssets = null
        clipVideoW = 0
        clipVideoH = 0
        if (player != null || surfaceTextureToRelease != null) {
            runCatching {
                clipMediaExecutor.execute {
                    if (player != null) runCatching { player.release() }
                    if (surfaceTextureToRelease != null) runCatching { surfaceTextureToRelease.release() }
                }
            }.onFailure {
                if (player != null) runCatching { player.release() }
                if (surfaceTextureToRelease != null) runCatching { surfaceTextureToRelease.release() }
            }
        }
    }

    private fun applyAspectFitMatrix(view: TextureView, videoW: Int, videoH: Int) {
        val vw = view.width.toFloat()
        val vh = view.height.toFloat()
        if (vw <= 0f || vh <= 0f || videoW <= 0 || videoH <= 0) return
        val videoAspect = videoW.toFloat() / videoH.toFloat()
        val viewAspect = vw / vh
        val scaleX: Float
        val scaleY: Float
        if (videoAspect > viewAspect) {
            scaleX = 1f
            scaleY = viewAspect / videoAspect
        } else {
            scaleX = videoAspect / viewAspect
            scaleY = 1f
        }
        val m = Matrix()
        m.setScale(scaleX, scaleY, vw / 2f, vh / 2f)
        view.setTransform(m)
    }

    private fun roundedOutline(radiusPx: Float): ViewOutlineProvider = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) {
            outline.setRoundRect(0, 0, view.width, view.height, radiusPx)
        }
    }

    private fun roundedBg(
        fillColor: Int,
        radiusPx: Float,
        strokeColor: Int = 0,
        strokeWidthPx: Int = 0,
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = radiusPx
        setColor(fillColor)
        if (strokeWidthPx > 0) setStroke(strokeWidthPx, strokeColor)
    }
}
