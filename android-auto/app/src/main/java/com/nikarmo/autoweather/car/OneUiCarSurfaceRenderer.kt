package com.nikarmo.autoweather.car

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Surface
import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import androidx.car.app.annotations.RequiresCarApi
import androidx.core.graphics.ColorUtils
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.nikarmo.autoweather.data.AirQualityInfo
import com.nikarmo.autoweather.data.AppStrings
import com.nikarmo.autoweather.data.CarCanvasMode
import com.nikarmo.autoweather.data.ImgwWarning
import com.nikarmo.autoweather.data.MockWeatherRepository
import com.nikarmo.autoweather.data.UnitSystem
import com.nikarmo.autoweather.data.WeatherCityData
import com.nikarmo.autoweather.data.WeatherCondition
import com.nikarmo.autoweather.data.WeatherFormatters
import com.nikarmo.autoweather.data.hasLiveData
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Adaptive Day (Light) / Night (Dark) Samsung One UI palette driven by Android Auto's carContext.isDarkMode.
 */
private data class CarUiTheme(
    val isDark: Boolean,
    val bg: Int,
    val cardBg: Int,
    val cardStroke: Int,
    val slotBg: Int,
    val textPrimary: Int,
    val textSecondary: Int,
    val textDetail: Int,
    val divider: Int,
    val guideLine: Int,
    val rainAccent: Int,
    val rainMuted: Int,
    val warmAccent: Int,
    val feelsAccent: Int,
    val advisoryText: Int,
    val dryBar: Int,
    val trackBg: Int,
    val radarBg: Int,
    val radarGrid: Int,
    val radarRoadPrimary: Int,
    val radarRoadSecondary: Int,
    val radarRing: Int,
    val hudBg: Int,
    val hudStroke: Int,
    val vehicleDiscBg: Int,
    val dryStatus: Int,
    val warnStatus: Int,
) {
    companion object {
        fun resolve(
            context: Context,
            isDark: Boolean,
            useDynamicCielo: Boolean = true,
        ): CarUiTheme {
            val base = if (isDark) {
                CarUiTheme(
                    isDark = true,
                    bg = Color.parseColor("#090C11"),
                    cardBg = Color.parseColor("#151A23"),
                    cardStroke = Color.argb(24, 255, 255, 255),
                    slotBg = Color.parseColor("#1D2432"),
                    textPrimary = Color.WHITE,
                    textSecondary = Color.parseColor("#94A3B8"),
                    textDetail = Color.parseColor("#CBD5E1"),
                    divider = Color.argb(20, 255, 255, 255),
                    guideLine = Color.argb(38, 148, 163, 184),
                    rainAccent = Color.parseColor("#38BDF8"),
                    rainMuted = Color.parseColor("#64748B"),
                    warmAccent = Color.parseColor("#FBBF24"),
                    feelsAccent = Color.parseColor("#FCD34D"),
                    advisoryText = Color.parseColor("#FCD34D"),
                    dryBar = Color.parseColor("#2A3446"),
                    trackBg = Color.argb(26, 255, 255, 255),
                    radarBg = Color.parseColor("#0C121D"),
                    radarGrid = Color.argb(20, 148, 163, 184),
                    radarRoadPrimary = Color.argb(95, 148, 163, 184),
                    radarRoadSecondary = Color.argb(52, 148, 163, 184),
                    radarRing = Color.argb(65, 148, 163, 184),
                    hudBg = Color.argb(232, 21, 26, 35),
                    hudStroke = Color.argb(36, 255, 255, 255),
                    vehicleDiscBg = Color.parseColor("#0B0E14"),
                    dryStatus = Color.parseColor("#F8FAFC"),
                    warnStatus = Color.parseColor("#F59E0B"),
                )
            } else {
                CarUiTheme(
                    isDark = false,
                    bg = Color.parseColor("#EEF2F7"),
                    cardBg = Color.parseColor("#FFFFFF"),
                    cardStroke = Color.argb(24, 15, 23, 42),
                    slotBg = Color.parseColor("#F1F5F9"),
                    textPrimary = Color.parseColor("#0F172A"),
                    textSecondary = Color.parseColor("#475569"),
                    textDetail = Color.parseColor("#334155"),
                    divider = Color.argb(22, 15, 23, 42),
                    guideLine = Color.argb(42, 71, 85, 105),
                    rainAccent = Color.parseColor("#0284C7"),
                    rainMuted = Color.parseColor("#64748B"),
                    warmAccent = Color.parseColor("#B45309"),
                    feelsAccent = Color.parseColor("#C2410C"),
                    advisoryText = Color.parseColor("#B45309"),
                    dryBar = Color.parseColor("#DCE4F0"),
                    trackBg = Color.argb(26, 15, 23, 42),
                    radarBg = Color.parseColor("#E6EEF7"),
                    radarGrid = Color.argb(24, 51, 65, 85),
                    radarRoadPrimary = Color.argb(150, 100, 116, 139),
                    radarRoadSecondary = Color.argb(85, 100, 116, 139),
                    radarRing = Color.argb(85, 71, 85, 105),
                    hudBg = Color.argb(242, 255, 255, 255),
                    hudStroke = Color.argb(34, 15, 23, 42),
                    vehicleDiscBg = Color.WHITE,
                    dryStatus = Color.parseColor("#0F172A"),
                    warnStatus = Color.parseColor("#B45309"),
                )
            }

            if (!useDynamicCielo || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                return base
            }

            return try {
                val accent = context.getColor(
                    if (isDark) android.R.color.system_accent1_200
                    else android.R.color.system_accent1_600
                )
                val tonalBg = context.getColor(
                    if (isDark) android.R.color.system_neutral1_900
                    else android.R.color.system_neutral1_50
                )
                val tonalSlot = context.getColor(
                    if (isDark) android.R.color.system_neutral1_800
                    else android.R.color.system_neutral1_100
                )
                if (isDark) {
                    val dynBg = ColorUtils.blendARGB(base.bg, tonalBg, 0.30f)
                    val dynCard = ColorUtils.blendARGB(
                        ColorUtils.blendARGB(base.cardBg, tonalSlot, 0.28f),
                        accent,
                        0.05f,
                    )
                    val dynSlot = ColorUtils.blendARGB(
                        ColorUtils.blendARGB(base.slotBg, tonalSlot, 0.30f),
                        accent,
                        0.08f,
                    )
                    val dynStroke = ColorUtils.setAlphaComponent(
                        ColorUtils.blendARGB(Color.WHITE, accent, 0.45f),
                        34,
                    )
                    val dynHudBg = ColorUtils.setAlphaComponent(dynCard, 234)
                    val dynHudStroke = ColorUtils.setAlphaComponent(
                        ColorUtils.blendARGB(Color.WHITE, accent, 0.55f),
                        52,
                    )
                    base.copy(
                        bg = dynBg,
                        cardBg = dynCard,
                        cardStroke = dynStroke,
                        slotBg = dynSlot,
                        dryBar = ColorUtils.blendARGB(base.dryBar, accent, 0.14f),
                        hudBg = dynHudBg,
                        hudStroke = dynHudStroke,
                    )
                } else {
                    val dynBg = ColorUtils.blendARGB(
                        ColorUtils.blendARGB(base.bg, tonalBg, 0.45f),
                        accent,
                        0.06f,
                    )
                    val dynSlot = ColorUtils.blendARGB(
                        ColorUtils.blendARGB(base.slotBg, tonalSlot, 0.45f),
                        accent,
                        0.07f,
                    )
                    val dynStroke = ColorUtils.setAlphaComponent(
                        ColorUtils.blendARGB(Color.parseColor("#0F172A"), accent, 0.40f),
                        30,
                    )
                    val dynHudStroke = ColorUtils.setAlphaComponent(
                        ColorUtils.blendARGB(Color.parseColor("#0F172A"), accent, 0.50f),
                        44,
                    )
                    base.copy(
                        bg = dynBg,
                        cardStroke = dynStroke,
                        slotBg = dynSlot,
                        dryBar = ColorUtils.blendARGB(base.dryBar, accent, 0.12f),
                        hudStroke = dynHudStroke,
                    )
                }
            } catch (_: Throwable) {
                base
            }
        }
    }
}

/**
 * Full-screen Samsung One UI Multi-Tile Weather Dashboard, Day Rain, Day Temp,
 * 7-Day Outlook & Animated Doppler Rain Radar rendered natively on Android Auto's SurfaceCallback.
 * Automatically adapts to Android Auto's system Day (Light) / Night (Dark) mode via carContext.isDarkMode.
 */
class OneUiCarSurfaceRenderer(
    private val carContext: CarContext,
    lifecycle: Lifecycle,
    /** A panel covers part of the surface, so drawing must stay inside the visible area. */
    private val besidePanel: Boolean = false,
) : DefaultLifecycleObserver, SurfaceCallback {

    companion object {
        private val sessionUnoccludedRightsBySize = mutableMapOf<Pair<Int, Int>, MutableList<Int>>()
        private val observedRightStripInsetBySize = mutableMapOf<Pair<Int, Int>, Int>()
        private const val HIDE_SETTLE_GRACE_MS = 550L
    }

    private var surface: Surface? = null
    private var surfaceWidth: Int = 0
    private var surfaceHeight: Int = 0
    private var dpi: Int = 160
    private val visibleArea = Rect()
    private val stableArea = Rect()
    private var surfaceUsesHardware: Boolean? = null
    private var isRendering: Boolean = false

    private val regularTypeface: Typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    private val mediumTypeface: Typeface = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        Typeface.create(Typeface.SANS_SERIF, 500, false)
    } else {
        Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val semiBoldTypeface: Typeface = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        Typeface.create(Typeface.SANS_SERIF, 600, false)
    } else {
        Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    private val handler = Handler(Looper.getMainLooper())
    private var animTick: Float = 0f
    private var isLoopRunning = false
    private var lastGestureActionMs: Long = 0L
    private var scrollAccumX: Float = 0f
    private var scrollAccumY: Float = 0f
    private var radarFrameIndex: Int = 0
    private var lastRadarStepMs: Long = 0L
    private var lastRadarBundleIdentity: Int = 0
    private var lastRadarRefreshRequestMs: Long = 0L
    private var cachedTheme: CarUiTheme? = null
    private var cachedThemeDark: Boolean = false
    private var cachedThemeDynamic: Boolean = true
    private val radarZoomInRect = RectF()
    private val radarZoomOutRect = RectF()
    private val radarPlayPauseRect = RectF()
    private val bentoHeroRect = RectF()
    private val bentoNowcastRect = RectF()
    private val bentoHourlyRect = RectF()
    private val bentoDrivingRect = RectF()
    private val bentoAdvisoryRect = RectF()
    private val bentoBiometTileRect = RectF()
    @Volatile
    private var showBiometOverlay: Boolean = false

    private val immediateRenderRunnable = Runnable {
        renderFrame()
    }

    private val repoListener: () -> Unit = {
        scheduleRender()
    }

    private val frameRunnable = object : Runnable {
        override fun run() {
            if (!isLoopRunning || surface == null) return
            animTick = (animTick + 0.045f) % 1000f
            renderFrame()
            val delayMs = when (MockWeatherRepository.canvasMode.value) {
                CarCanvasMode.RAIN_RADAR -> 90L
                CarCanvasMode.ONE_UI_DASHBOARD -> 110L
                CarCanvasMode.HIGHWAY_HUD,
                CarCanvasMode.RAIN_OUTLOOK,
                CarCanvasMode.DAY_RAIN,
                CarCanvasMode.DAY_TEMP -> 300L
            }
            if (isLoopRunning && surface != null) {
                handler.postDelayed(this, delayMs)
            }
        }
    }

    init {
        lifecycle.addObserver(this)
    }

    override fun onCreate(owner: LifecycleOwner) {
        try {
            carContext.getCarService(AppManager::class.java).setSurfaceCallback(this)
        } catch (_: Throwable) {
            // Host may not support surface callbacks
        }
        MockWeatherRepository.addChangeListener(repoListener)
    }

    override fun onDestroy(owner: LifecycleOwner) {
        stopLoop()
        handler.removeCallbacksAndMessages(null)
        MockWeatherRepository.removeChangeListener(repoListener)
        try {
            carContext.getCarService(AppManager::class.java).setSurfaceCallback(null)
        } catch (_: Throwable) {
            // Ignore cleanup errors
        }
        surface = null
        surfaceUsesHardware = null
    }

    private fun Float.safeCoerceIn(minVal: Float, maxVal: Float): Float {
        return if (maxVal <= minVal) minVal else coerceIn(minVal, maxVal)
    }

    private fun currentSurfaceKey(): Pair<Int, Int> = Pair(surfaceWidth, surfaceHeight)

    private fun knownRightsForCurrentSurface(): MutableList<Int> {
        return sessionUnoccludedRightsBySize.getOrPut(currentSurfaceKey()) { mutableListOf() }
    }

    override fun onSurfaceAvailable(surfaceContainer: SurfaceContainer) {
        try {
            val nextSurface = surfaceContainer.surface
            if (nextSurface != surface) {
                surfaceUsesHardware = null
            }
            surface = nextSurface
            surfaceWidth = surfaceContainer.width
            surfaceHeight = surfaceContainer.height
            dpi = surfaceContainer.dpi.coerceAtLeast(120)
            visibleArea.set(0, 0, surfaceWidth, surfaceHeight)
            stableArea.set(0, 0, surfaceWidth, surfaceHeight)
            scheduleRender()
            startLoop()
        } catch (_: Throwable) {
            // Never let surface availability callback crash CarAppService
        }
    }

    private fun recordKnownRightEdge(rightPx: Int, confirmedUnoccluded: Boolean) {
        if (rightPx <= 64 || surfaceWidth <= 0) return
        // Never pollute known un-occluded edges while MapActionStrip is visible.
        if (!confirmedUnoccluded) return

        val clamped = rightPx.coerceIn(64, surfaceWidth)
        val maxInset = maxRightStripInsetPx()
        val knownRights = knownRightsForCurrentSurface()
        val sinceHideMs = System.currentTimeMillis() - MockWeatherRepository.lastMapStripHiddenMs

        // During the ~350–500ms slide-out animation right after MapActionStrip hides, Android Auto
        // may still emit intermediate shrunk visibleArea.right values. Ignore them if a larger
        // known edge already sits within maxInset to the right.
        if (sinceHideMs in 0..HIDE_SETTLE_GRACE_MS &&
            knownRights.any { it in (clamped + 1)..(clamped + maxInset) }
        ) {
            return
        }

        // Remove any smaller edge within maxInset below this one (it was an intermediate or
        // strip-occluded version of this exact Coolwalk card), plus near-duplicates within +-20px.
        knownRights.removeAll { existing ->
            (existing in (clamped - maxInset)..clamped) || kotlin.math.abs(existing - clamped) <= 20
        }
        knownRights.add(clamped)
        if (knownRights.size > 6) {
            knownRights.removeAt(0)
        }
    }

    override fun onVisibleAreaChanged(visibleArea: Rect) {
        try {
            if (!visibleArea.isEmpty) {
                val prevTop = this.visibleArea.top
                val prevRight = this.visibleArea.right
                val hadPrev = !this.visibleArea.isEmpty
                this.visibleArea.set(visibleArea)

                // If visibleArea.right shrank cleanly while MapActionStrip is visible, learn the
                // exact pixel width of the host's MapActionStrip for this display size.
                if (hadPrev && MockWeatherRepository.isMapActionStripVisible) {
                    val delta = prevRight - visibleArea.right
                    val maxInset = maxRightStripInsetPx()
                    if (delta in 48..maxInset) {
                        observedRightStripInsetBySize[currentSurfaceKey()] = delta
                    }
                }

                // Record this Coolwalk card's true un-occluded right edge without overwriting edges
                // of other layouts (e.g., Fullscreen vs Coolwalk Split-Screen beside Spotify).
                recordKnownRightEdge(
                    rightPx = visibleArea.right,
                    confirmedUnoccluded = !MockWeatherRepository.isMapActionStripVisible,
                )

                // When the user nudges a touchpad or taps the screen after idle, Android Auto
                // reveals the top ActionStrip and pushes visibleArea.top downward. Wake our
                // auto-hidden side controls in sync with the host.
                if (hadPrev && visibleArea.top - prevTop >= 24) {
                    MockWeatherRepository.notifyCarUserInteraction(fromHostWake = true)
                }
                scheduleRender()
            }
        } catch (_: Throwable) {
            // Ignore transient layout transition errors
        }
    }

    override fun onStableAreaChanged(stableArea: Rect) {
        try {
            if (!stableArea.isEmpty) {
                this.stableArea.set(stableArea)
                scheduleRender()
            }
        } catch (_: Throwable) {
            // Ignore transient layout transition errors
        }
    }

    override fun onSurfaceDestroyed(surfaceContainer: SurfaceContainer) {
        try {
            val destroyed = surfaceContainer.surface
            if (destroyed == null || destroyed == surface) {
                stopLoop()
                handler.removeCallbacks(immediateRenderRunnable)
                surface = null
                surfaceUsesHardware = null
            }
        } catch (_: Throwable) {
            surface = null
            surfaceUsesHardware = null
        }
    }

    /**
     * Handles rotary/D-pad Pan Mode nudges and touch swipes:
     * - On Day Rain / Day Temp: Left/Right steps through the 7 days; Up/Down switches dashboard tabs.
     * - On One UI / 7-Day Outlook / Radar: Left/Right cycles cleanly through all 5 views.
     */
    @RequiresCarApi(2)
    override fun onScroll(distanceX: Float, distanceY: Float) {
        try {
            MockWeatherRepository.notifyCarUserInteraction()
            val now = System.currentTimeMillis()
            if (now - lastGestureActionMs < 300L) return

            scrollAccumX += distanceX
            scrollAccumY += distanceY
            val threshold = 42f
            val absX = kotlin.math.abs(scrollAccumX)
            val absY = kotlin.math.abs(scrollAccumY)
            if (absX < threshold && absY < threshold) return

            val mode = MockWeatherRepository.canvasMode.value
            val isDayView = mode == CarCanvasMode.DAY_RAIN || mode == CarCanvasMode.DAY_TEMP

            if (absX >= absY) {
                val step = if (scrollAccumX > 0f) 1 else -1
                if (isDayView) {
                    if (step > 0) MockWeatherRepository.nextDay() else MockWeatherRepository.previousDay()
                } else {
                    MockWeatherRepository.cycleCanvasMode(step)
                }
            } else {
                val step = if (scrollAccumY > 0f) 1 else -1
                MockWeatherRepository.cycleCanvasMode(step)
            }

            scrollAccumX = 0f
            scrollAccumY = 0f
            lastGestureActionMs = now
        } catch (_: Throwable) {
            // Keep surface gesture handling crash-free
        }
    }

    /**
     * Handles rotary knob rotation while in Pan Mode (clockwise > 1.0, counter-clockwise < 1.0):
     * - On Day Rain / Day Temp: rotates through the 7 days.
     * - On other screens: rotates through all 5 weather tabs.
     */
    @RequiresCarApi(2)
    override fun onScale(focusX: Float, focusY: Float, scaleFactor: Float) {
        try {
            MockWeatherRepository.notifyCarUserInteraction()
            if (kotlin.math.abs(scaleFactor - 1f) < 0.04f) return
            val now = System.currentTimeMillis()
            val mode = MockWeatherRepository.canvasMode.value
            if (mode == CarCanvasMode.RAIN_RADAR) {
                if (now - lastGestureActionMs < 180L) return
                MockWeatherRepository.adjustRadarZoom(if (scaleFactor > 1f) 0.5f else -0.5f)
                lastGestureActionMs = now
                return
            }
            if (now - lastGestureActionMs < 260L) return

            val step = if (scaleFactor > 1f) 1 else -1
            if (mode == CarCanvasMode.DAY_RAIN || mode == CarCanvasMode.DAY_TEMP) {
                if (step > 0) MockWeatherRepository.nextDay() else MockWeatherRepository.previousDay()
            } else {
                MockWeatherRepository.cycleCanvasMode(step)
            }
            lastGestureActionMs = now
        } catch (_: Throwable) {
            // Keep surface scale handling crash-free
        }
    }

    /**
     * Handles direct screen taps on Bento dashboard tiles, the 7-day selector strip,
     * and on-screen radar Play/Pause + zoom buttons.
     */
    @RequiresCarApi(5)
    override fun onClick(x: Float, y: Float) {
        try {
            MockWeatherRepository.notifyCarUserInteraction()
            val mode = shownMode()
            if (!MockWeatherRepository.selectedCity.value.hasLiveData) {
                // No tiles are drawn yet, so a tap anywhere retries the download
                val now = System.currentTimeMillis()
                if (now - lastGestureActionMs < 320L) return
                lastGestureActionMs = now
                MockWeatherRepository.refreshActiveCity()
                return
            }
            val besideViews = besideViewArea()
            if (besideViews != null && !showBiometOverlay) {
                besideTabRects(besideViews).firstOrNull { (_, tab) -> tab.contains(x, y) }?.let { (view, _) ->
                    MockWeatherRepository.setCanvasMode(view)
                    return
                }
                val content = besideContentRect(besideViews)
                if (mode != CarCanvasMode.ONE_UI_DASHBOARD && content.contains(x, y)) {
                    if (mode != CarCanvasMode.RAIN_OUTLOOK) selectDayAt(content, x, y)
                    return
                }
            }
            if (mode == CarCanvasMode.ONE_UI_DASHBOARD || besideViews != null) {
                val now = System.currentTimeMillis()
                if (now - lastGestureActionMs < 320L) return
                val layoutRect = resolveLayoutRect()
                val m = CarMetrics(layoutRect, dpi)
                // Leave generous clearance around the floating top-right ••• menu button
                val menuGuard = m.u(86f).coerceIn(68f, 130f)
                if (!besidePanel && x >= layoutRect.right - menuGuard && y <= layoutRect.top + menuGuard) {
                    return
                }
                if (showBiometOverlay) {
                    lastGestureActionMs = now
                    showBiometOverlay = false
                    scheduleRender()
                    return
                }
                val city = MockWeatherRepository.selectedCity.value
                when {
                    (!bentoAdvisoryRect.isEmpty && bentoAdvisoryRect.contains(x, y)) ||
                        (!bentoBiometTileRect.isEmpty && bentoBiometTileRect.contains(x, y)) -> {
                        lastGestureActionMs = now
                        showBiometOverlay = true
                        scheduleRender()
                    }
                    !bentoHeroRect.isEmpty && bentoHeroRect.contains(x, y) -> {
                        lastGestureActionMs = now
                        val switched = MockWeatherRepository.cycleSavedCity(+1)
                        if (switched != null) {
                            runCatching {
                                CarToast.makeText(carContext, switched.name, CarToast.LENGTH_SHORT).show()
                            }
                        } else {
                            MockWeatherRepository.refreshActiveCity()
                        }
                    }
                    !bentoNowcastRect.isEmpty && bentoNowcastRect.contains(x, y) -> {
                        lastGestureActionMs = now
                        MockWeatherRepository.setCanvasMode(CarCanvasMode.DAY_RAIN)
                    }
                    !bentoHourlyRect.isEmpty && bentoHourlyRect.contains(x, y) -> {
                        lastGestureActionMs = now
                        val hasRain = city.rainRateMmH >= 0.2 || city.nowcast60m.any { it.mmPerHour >= 0.3 }
                        MockWeatherRepository.setCanvasMode(
                            if (hasRain) CarCanvasMode.DAY_RAIN else CarCanvasMode.DAY_TEMP
                        )
                    }
                    !bentoDrivingRect.isEmpty && bentoDrivingRect.contains(x, y) -> {
                        lastGestureActionMs = now
                        MockWeatherRepository.setCanvasMode(CarCanvasMode.HIGHWAY_HUD)
                    }
                }
                return
            }
            if (mode == CarCanvasMode.HIGHWAY_HUD) {
                val now = System.currentTimeMillis()
                if (now - lastGestureActionMs < 320L) return
                val layoutRect = resolveLayoutRect()
                val m = CarMetrics(layoutRect, dpi)
                val menuGuard = m.u(86f).coerceIn(68f, 130f)
                if (x >= layoutRect.right - menuGuard && y <= layoutRect.top + menuGuard) {
                    return
                }
                lastGestureActionMs = now
                MockWeatherRepository.setCanvasMode(CarCanvasMode.ONE_UI_DASHBOARD)
                return
            }
            if (mode == CarCanvasMode.RAIN_RADAR) {
                if (!radarPlayPauseRect.isEmpty && radarPlayPauseRect.contains(x, y)) {
                    MockWeatherRepository.toggleRadarPlayback()
                    return
                }
                if (!radarZoomInRect.isEmpty && radarZoomInRect.contains(x, y)) {
                    MockWeatherRepository.adjustRadarZoom(+0.5f)
                    return
                }
                if (!radarZoomOutRect.isEmpty && radarZoomOutRect.contains(x, y)) {
                    MockWeatherRepository.adjustRadarZoom(-0.5f)
                    return
                }
                return
            }
            if (mode != CarCanvasMode.DAY_RAIN && mode != CarCanvasMode.DAY_TEMP) return
            selectDayAt(resolveLayoutRect(), x, y)
        } catch (_: Throwable) {
            // Never let surface tap callback crash CarAppService
        }
    }

    /** Selects the day under a tap on the day strip at the top of the day views. */
    private fun selectDayAt(area: RectF, x: Float, y: Float) {
        val days = MockWeatherRepository.selectedCity.value.daily
        if (days.isEmpty() || area.width() < 64f || area.height() < 64f) return
        val m = CarMetrics(area, dpi)
        val pad = viewPad(m)
        val left = area.left + pad
        val right = area.right - pad
        val top = viewTop(m, area, pad)
        val totalH = (area.bottom - pad - top).coerceAtLeast(160f)
        val stripH = if (besidePanel) besideTabHeight(area) else m.u(55f).safeCoerceIn(44f, totalH * 0.17f)

        if (x in left..right && y in top..(top + stripH + m.u(8f))) {
            val idx = (((x - left) / (right - left).coerceAtLeast(1f)) * days.size).toInt()
            if (idx in days.indices) {
                MockWeatherRepository.selectDay(idx)
            }
        }
    }

    fun scheduleRender() {
        handler.removeCallbacks(immediateRenderRunnable)
        handler.post(immediateRenderRunnable)
    }

    private fun startLoop() {
        if (isLoopRunning) return
        isLoopRunning = true
        handler.removeCallbacks(frameRunnable)
        handler.postDelayed(frameRunnable, 100L)
    }

    private fun stopLoop() {
        isLoopRunning = false
        handler.removeCallbacks(frameRunnable)
    }

    private fun maxBezelPx(): Int {
        return (24f * (dpi / 160f)).toInt().coerceIn(24, 48)
    }

    private fun maxRightStripInsetPx(): Int {
        if (surfaceWidth <= 0) return 180
        val heightBased = (surfaceHeight * 0.28f).toInt().coerceAtLeast(160)
        val dpiBased = (180f * (dpi / 160f)).toInt().coerceAtLeast(160)
        val widthCapped = (surfaceWidth * 0.26f).toInt().coerceAtLeast(140)
        return min(max(heightBased, dpiBased), widthCapped)
    }

    private fun inferCoolwalkBezelPx(): Int {
        val maxBezel = maxBezelPx()
        val bottomMargin = (surfaceHeight - visibleArea.bottom).coerceAtLeast(0)
        val leftMargin = visibleArea.left.coerceAtLeast(0)
        val rightMargin = (surfaceWidth - visibleArea.right).coerceAtLeast(0)
        val topMargin = visibleArea.top.coerceAtLeast(0)
        val smallMargins = listOf(topMargin, bottomMargin, leftMargin, rightMargin).filter { it in 1..maxBezel }
        return smallMargins.minOrNull() ?: 0
    }

    private fun inferCoolwalkTopEdge(): Float {
        if (surfaceHeight <= 0) return 0f
        val rawTop = visibleArea.top
        val maxBezel = maxBezelPx()
        // If visibleArea.top is already within the Coolwalk card bezel, keep it exact.
        if (rawTop <= maxBezel) return rawTop.coerceAtLeast(0).toFloat()
        // On portrait/tall displays another app may sit above us; on landscape head units the
        // floating ActionStrip + bezel can reach up to ~38% on 480px displays.
        val maxTopFraction = if (surfaceWidth >= surfaceHeight) 0.40f else 0.28f
        if (rawTop > (surfaceHeight * maxTopFraction).toInt()) return rawTop.toFloat()
        // Otherwise visibleArea.top was pushed down by our own floating top ActionStrip.
        // Match the Coolwalk card's outer bezel inferred from any non-taskbar edge.
        return inferCoolwalkBezelPx().toFloat()
    }

    private fun inferCoolwalkRightEdge(): Float {
        if (surfaceWidth <= 0) return visibleArea.right.toFloat()
        val rawRight = visibleArea.right.coerceIn(0, surfaceWidth)
        val rightMargin = (surfaceWidth - rawRight).coerceAtLeast(0)
        val maxBezel = maxBezelPx()

        // Already flush with the right Coolwalk bezel.
        if (rightMargin <= maxBezel) return rawRight.toFloat()

        val maxInset = maxRightStripInsetPx()
        val knownRights = knownRightsForCurrentSurface()

        // Match against the largest previously observed un-occluded Coolwalk card right edge
        // within [rawRight + 1 .. rawRight + maxInset] so Fullscreen, Coolwalk split-screen next
        // to Spotify, and RHD taskbar layouts never shrink or clobber each other.
        val matchedKnownRight = knownRights
            .filter { it in (rawRight + 1)..surfaceWidth && (it - rawRight) <= maxInset }
            .maxOrNull()
        if (matchedKnownRight != null) {
            if (MockWeatherRepository.isMapActionStripVisible) {
                val delta = matchedKnownRight - rawRight
                if (delta in 48..maxInset) {
                    observedRightStripInsetBySize[currentSurfaceKey()] = delta
                }
            }
            return matchedKnownRight.toFloat()
        }

        // If MapActionStrip is visible on a newly entered Coolwalk split-screen card whose
        // un-occluded edge hasn't been seen yet, reclaim the learned host strip width cleanly.
        val learnedInset = observedRightStripInsetBySize[currentSurfaceKey()]
        if (MockWeatherRepository.isMapActionStripVisible && learnedInset != null && learnedInset in 48..maxInset) {
            val reclaimed = (rawRight + learnedInset).coerceAtMost(surfaceWidth - inferCoolwalkBezelPx())
            if (reclaimed > rawRight) {
                return reclaimed.toFloat()
            }
        }

        // If another app (e.g. Spotify in Coolwalk split-screen) occupies the right side
        // (> maxInset), always respect it.
        if (rightMargin > maxInset) return rawRight.toFloat()

        // On initial frame while MapActionStrip is visible on LHD cars (taskbar is on the left
        // or bottom), reclaim the right MapActionStrip inset immediately just like the top strip.
        val hasLeftOrBottomTaskbar = visibleArea.left > maxBezel || (surfaceHeight - visibleArea.bottom) > maxBezel
        if (hasLeftOrBottomTaskbar || MockWeatherRepository.isMapActionStripVisible) {
            val reclaimed = (surfaceWidth - inferCoolwalkBezelPx()).coerceAtLeast(rawRight)
            if ((reclaimed - rawRight) <= maxInset) {
                return reclaimed.toFloat()
            }
        }

        return rawRight.toFloat()
    }

    /**
     * The surface below the side panel. Android Auto reports only the area next to the panel, not the
     * panel's height. Measured in a car: the same margin on every side, and 8.35 of those margins for a
     * row with one line. On a smaller screen the button keeps its size, so the panel never counts as lower
     * than 116 dp. Null when the panel is not on the left.
     */
    private fun areaUnderPanel(safe: RectF): RectF? {
        val margin = surfaceWidth - safe.right
        if (margin < 8f || safe.left < surfaceWidth * 0.3f) return null
        val panelH = max(margin * 8.35f, dpi / 160f * 116f)
        return RectF(margin, safe.top + panelH + margin, safe.left - margin, safe.bottom)
    }

    /** The space Android Auto leaves around the panel; the tiles beside navigation keep the same one. */
    private fun besideSpace(safe: RectF): Float = (surfaceWidth - safe.right).coerceAtLeast(8f)

    /** The column with tabs next to the panel, or null in the full-screen app and in windows too small for tabs. */
    private fun besideViewArea(): RectF? {
        if (!besidePanel) return null
        val safe = resolveLayoutRect()
        val m = CarMetrics(safe, dpi)
        val underPanel = areaUnderPanel(safe) ?: return null
        return safe.takeIf { it.height() >= m.sp(260f) && underPanel.height() >= m.sp(95f) }
    }

    /** A window as low as on an 800x480 screen: each view keeps its chart and leaves out the smaller tiles. */
    private fun isBesideCompact(): Boolean {
        if (!besidePanel) return false
        val safe = resolveLayoutRect()
        return safe.height() < CarMetrics(safe, dpi).sp(480f) || safe.height() <= safe.width()
    }

    private fun shownMode(): CarCanvasMode =
        if (besidePanel && besideViewArea() == null) CarCanvasMode.ONE_UI_DASHBOARD else MockWeatherRepository.canvasMode.value

    private fun besideTabHeight(column: RectF): Float = besideSpace(column) * 3.3f

    private fun besideContentRect(column: RectF) =
        RectF(column.left, column.top + besideTabHeight(column) + besideSpace(column), column.right, column.bottom)

    private fun besideTabRects(column: RectF): List<Pair<CarCanvasMode, RectF>> {
        val tabW = column.width() / BESIDE_NAVIGATION_VIEWS.size
        return BESIDE_NAVIGATION_VIEWS.mapIndexed { i, view ->
            val x = column.left + i * tabW
            view to RectF(x, column.top, x + tabW, column.top + besideTabHeight(column))
        }
    }

    // Beside navigation there are no floating buttons to keep clear of, and the tabs replace the title
    private fun viewPad(m: CarMetrics): Float = if (besidePanel) 0f else m.u(3f).safeCoerceIn(2f, 6f)

    private fun viewTop(m: CarMetrics, safe: RectF, pad: Float): Float =
        if (besidePanel) safe.top else m.contentTop(safe, pad)

    private fun resolveLayoutRect(): RectF {
        // Honor Android Auto's visibleArea on left and bottom (and Coolwalk split-screen apps
        // like Spotify on the right) while reclaiming our own floating top ActionStrip and right
        // MapActionStrip insets so both button bars float cleanly OVER the full-bleed widgets.
        return when {
            besidePanel && visibleArea.width() > 64 && visibleArea.height() > 64 -> RectF(visibleArea)
            visibleArea.width() > 64 && visibleArea.height() > 64 -> RectF(
                visibleArea.left.toFloat(),
                inferCoolwalkTopEdge(),
                inferCoolwalkRightEdge(),
                visibleArea.bottom.toFloat(),
            )
            stableArea.width() > 64 && stableArea.height() > 64 -> RectF(stableArea)
            else -> RectF(0f, 0f, surfaceWidth.toFloat(), surfaceHeight.toFloat())
        }
    }

    /**
     * Viewport- and density-adaptive scaling aligned with Android Auto Car App Library typography
     * across 7" 800x480, 1024x600, ultrawide 1280x480, and high-DPI Coolwalk head units.
     * Scales smoothly with both display height and DPI (no restrictive 1.3x cap) so text matches
     * native Android Auto system cards and media apps like Spotify.
     */
    private class CarMetrics(safe: RectF, dpi: Int) {
        val widthScale: Float = (safe.width() / 780f).coerceIn(0.72f, 2.85f)
        val heightScale: Float = (safe.height() / 470f).coerceIn(0.72f, 2.95f)
        val geomScale: Float = min(widthScale, heightScale).coerceIn(0.72f, 2.80f)
        val dpiFactor: Float = (dpi / 160f).coerceIn(0.95f, 3.00f)
        // Blend vertical viewport scale with geomScale & DPI so Coolwalk split-screen next to
        // Spotify keeps native Android Auto text scale instead of shrinking when Spotify takes 35% width.
        val textViewportScale: Float = geomScale * 0.55f + heightScale * 0.45f
        val baseTextScale: Float = textViewportScale * 0.62f + dpiFactor * 0.38f
        val textScale: Float = (baseTextScale * 1.20f).coerceIn(1.20f, 3.15f)
        val aspectRatio: Float = safe.width() / safe.height().coerceAtLeast(1f)
        val isCompact: Boolean = (safe.width() / dpiFactor) < 720f || (safe.height() / dpiFactor) < 470f
        val isUltraCompact: Boolean = (safe.width() / dpiFactor) < 520f || (safe.height() / dpiFactor) < 400f
        val isUltraWide: Boolean = safe.width() >= 880f && aspectRatio >= 2.15f

        fun u(value: Float): Float = value * geomScale
        fun sp(value: Float, minPx: Float = 14f): Float = (value * textScale).coerceAtLeast(minPx)

        fun contentTop(safe: RectF, pad: Float): Float {
            val headerBand = if (safe.height() <= 490f) {
                max(u(38f), sp(27f, 34f)).coerceIn(34f, 52f)
            } else {
                val maxBand = (safe.height() * 0.095f).coerceAtLeast(56f)
                max(u(46f), sp(31f, 38f)).coerceIn(38f, maxBand)
            }
            return safe.top + max(pad, headerBand)
        }

        fun headerBaseline(safe: RectF, top: Float, textSize: Float): Float {
            return ((safe.top + top) * 0.5f) + textSize * 0.34f
        }

        fun actionStripWidth(safe: RectF): Float = min(u(220f).coerceAtLeast(140f), safe.width() * 0.44f)
    }

    private fun ellipsizeToWidth(text: String, paint: Paint, maxWidth: Float): String {
        if (maxWidth <= 4f || text.isEmpty()) return ""
        if (paint.measureText(text) <= maxWidth) return text
        val ellipsis = "…"
        val ellipsisW = paint.measureText(ellipsis)
        val avail = (maxWidth - ellipsisW).coerceAtLeast(0f)
        val count = paint.breakText(text, true, avail, null)
        return if (count <= 0) ellipsis else text.substring(0, count).trimEnd() + ellipsis
    }

    private fun fitTextSize(
        text: String,
        paint: Paint,
        maxWidth: Float,
        minTextSize: Float,
    ): Float {
        var size = paint.textSize
        if (maxWidth <= 4f || text.isEmpty() || size <= minTextSize) return size
        var measured = paint.measureText(text)
        if (measured <= maxWidth) return size

        // Initial proportional jump with a 3.5% margin to absorb Skia glyph hinting
        val ratio = ((maxWidth / measured) * 0.965f).coerceIn(0.32f, 0.99f)
        size = (size * ratio).coerceAtLeast(minTextSize)
        paint.textSize = size
        measured = paint.measureText(text)

        // Step down cleanly if hinted advances still slightly exceed maxWidth
        var guard = 0
        while (measured > maxWidth && size > minTextSize && guard < 16) {
            size = (size - max(0.75f, size * 0.045f)).coerceAtLeast(minTextSize)
            paint.textSize = size
            measured = paint.measureText(text)
            guard++
        }
        return size
    }

    private fun drawFittedText(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        paint: Paint,
        maxWidth: Float,
        minTextSize: Float = paint.textSize * 0.78f,
    ) {
        if (maxWidth <= 4f || text.isEmpty()) return
        val originalSize = paint.textSize
        fitTextSize(text, paint, maxWidth, minTextSize)
        val measured = paint.measureText(text)
        val finalText = if (measured > maxWidth) ellipsizeToWidth(text, paint, maxWidth) else text
        canvas.drawText(finalText, x, y, paint)
        paint.textSize = originalSize
    }

    private fun wrapTextToLines(
        text: String,
        paint: Paint,
        maxWidth: Float,
        maxLines: Int,
    ): List<String> {
        val clean = text.trim()
        if (clean.isEmpty() || maxWidth <= 4f || maxLines <= 0) return emptyList()
        if (maxLines == 1 || paint.measureText(clean) <= maxWidth) return listOf(clean)

        val words = clean.split(Regex("\\s+"))
        val lines = mutableListOf<String>()
        var current = ""

        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (paint.measureText(candidate) <= maxWidth) {
                current = candidate
            } else if (current.isEmpty()) {
                lines.add(word)
            } else {
                lines.add(current)
                current = word
            }
        }
        if (current.isNotEmpty()) lines.add(current)
        return lines
    }

    private fun drawFittedMultilineText(
        canvas: Canvas,
        text: String,
        x: Float,
        topY: Float,
        bottomY: Float,
        paint: Paint,
        maxWidth: Float,
        maxLines: Int = 2,
        minTextSize: Float = paint.textSize * 0.72f,
    ) {
        val clean = text.trim()
        if (clean.isEmpty() || maxWidth <= 4f) return
        val originalSize = paint.textSize
        var size = originalSize
        val availH = (bottomY - topY).coerceAtLeast(minTextSize)

        var lines = wrapTextToLines(clean, paint, maxWidth, maxLines)
        var guard = 0
        while (
            (lines.size > maxLines ||
                (lines.size == 1 && paint.measureText(lines[0]) > maxWidth) ||
                (lines.size * size * 1.22f > availH + 2f)) &&
            size > minTextSize &&
            guard < 16
        ) {
            size = (size - max(0.75f, size * 0.05f)).coerceAtLeast(minTextSize)
            paint.textSize = size
            lines = wrapTextToLines(clean, paint, maxWidth, maxLines)
            guard++
        }

        val visibleLines = if (lines.size > maxLines) {
            val kept = lines.take(maxLines - 1).toMutableList()
            val remainder = lines.drop(maxLines - 1).joinToString(" ")
            kept.add(ellipsizeToWidth(remainder, paint, maxWidth))
            kept
        } else {
            lines.map { if (paint.measureText(it) > maxWidth) ellipsizeToWidth(it, paint, maxWidth) else it }
        }

        val lineH = size * 1.20f
        val blockH = if (visibleLines.size == 1) size else (visibleLines.size - 1) * lineH + size
        val startTop = topY + ((availH - blockH) * 0.5f).coerceAtLeast(0f)
        visibleLines.forEachIndexed { idx, line ->
            val baseline = startTop + size * 0.84f + idx * lineH
            canvas.drawText(line, x, baseline, paint)
        }
        paint.textSize = originalSize
    }

    private fun drawAdvisoryBlock(
        canvas: Canvas,
        city: WeatherCityData,
        x: Float,
        topY: Float,
        bottomY: Float,
        maxWidth: Float,
        baseTextSize: Float,
        minImgwSize: Float,
        minRoadSize: Float,
        imgwColor: Int,
        roadColor: Int,
        advisoryOnlyColor: Int,
    ) {
        val topImgwWarning: ImgwWarning? = city.imgwWarnings.firstOrNull()
        val availH = (bottomY - topY).coerceAtLeast(minRoadSize * 1.2f)

        if (topImgwWarning != null) {
            val extraTag = if (city.imgwWarnings.size > 1) " +${city.imgwWarnings.size - 1}" else ""
            val untilText = if (topImgwWarning.validToShort.isNotEmpty()) {
                " (${AppStrings.tr("to", "do")} ${topImgwWarning.validToShort})"
            } else {
                ""
            }
            val imgwLine = "IMGW ${topImgwWarning.level}°: ${topImgwWarning.event}$extraTag$untilText"

            val line1Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = imgwColor
                textSize = min(baseTextSize, availH * 0.44f).coerceAtLeast(minImgwSize)
                typeface = semiBoldTypeface
            }
            val line2Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = roadColor
                textSize = min(baseTextSize * 0.90f, availH * 0.39f).coerceAtLeast(minRoadSize)
            }

            // Pick full road advisory if it fits cleanly on line 2, otherwise use the complete first clause before ';'
            var roadText = city.drivingAdvisory.trim()
            val probePaint = Paint(line2Paint)
            fitTextSize(roadText, probePaint, maxWidth, minRoadSize)
            if (probePaint.measureText(roadText) > maxWidth && roadText.contains(';')) {
                val firstClause = roadText.substringBefore(';').trim()
                if (firstClause.isNotEmpty()) {
                    roadText = firstClause
                }
            }

            fitTextSize(imgwLine, line1Paint, maxWidth, minImgwSize)
            fitTextSize(roadText, line2Paint, maxWidth, minRoadSize)

            val lineGap = max(2f, availH * 0.08f)
            val totalBlockH = line1Paint.textSize + lineGap + line2Paint.textSize
            val startTop = topY + ((availH - totalBlockH) * 0.5f).coerceAtLeast(0f)
            val line1Baseline = startTop + line1Paint.textSize * 0.85f
            val line2Baseline = startTop + line1Paint.textSize + lineGap + line2Paint.textSize * 0.85f

            val finalImgw = if (line1Paint.measureText(imgwLine) > maxWidth) ellipsizeToWidth(imgwLine, line1Paint, maxWidth) else imgwLine
            val finalRoad = if (line2Paint.measureText(roadText) > maxWidth) ellipsizeToWidth(roadText, line2Paint, maxWidth) else roadText
            canvas.drawText(finalImgw, x, line1Baseline, line1Paint)
            canvas.drawText(finalRoad, x, line2Baseline, line2Paint)
        } else {
            val advPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = advisoryOnlyColor
                textSize = baseTextSize
                typeface = regularTypeface
            }
            drawFittedMultilineText(
                canvas = canvas,
                text = city.drivingAdvisory,
                x = x,
                topY = topY,
                bottomY = bottomY,
                paint = advPaint,
                maxWidth = maxWidth,
                maxLines = 2,
                minTextSize = minRoadSize,
            )
        }
    }

    private fun compactHourLabel(label: String, narrow: Boolean): String {
        val localized = AppStrings.localizeHourLabel(label)
        if (!narrow) return localized
        return if (localized.endsWith(":00") && localized.length == 5) {
            localized.substring(0, 2) + "h"
        } else {
            localized
        }
    }

    private fun resolveCachedTheme(isDark: Boolean, useDynamicCielo: Boolean): CarUiTheme {
        val existing = cachedTheme
        if (existing != null && cachedThemeDark == isDark && cachedThemeDynamic == useDynamicCielo) {
            return existing
        }
        val resolved = CarUiTheme.resolve(
            context = carContext,
            isDark = isDark,
            useDynamicCielo = useDynamicCielo,
        )
        cachedTheme = resolved
        cachedThemeDark = isDark
        cachedThemeDynamic = useDynamicCielo
        return resolved
    }

    /**
     * Locks a canvas consistently per Surface instance.
     * Never mixes lockHardwareCanvas() and lockCanvas(null) on the same Surface,
     * which triggers native BufferQueue "already connected" crashes during tab transitions.
     * Once a Surface is bound to hardware or software mode, keep that binding until
     * onSurfaceAvailable delivers a brand-new Surface instance or onSurfaceDestroyed runs.
     */
    private fun lockConsistentCanvas(targetSurface: Surface): Canvas? {
        return when (surfaceUsesHardware) {
            true -> try {
                targetSurface.lockHardwareCanvas()
            } catch (_: Throwable) {
                null
            }
            false -> try {
                targetSurface.lockCanvas(null)
            } catch (_: Throwable) {
                null
            }
            null -> try {
                val hw = targetSurface.lockHardwareCanvas()
                surfaceUsesHardware = true
                hw
            } catch (_: Throwable) {
                try {
                    val sw = targetSurface.lockCanvas(null)
                    surfaceUsesHardware = false
                    sw
                } catch (_: Throwable) {
                    null
                }
            }
        }
    }

    fun renderFrame() {
        if (isRendering) return
        val targetSurface = surface ?: return
        if (!targetSurface.isValid || surfaceWidth <= 0 || surfaceHeight <= 0) return

        val layoutRect = resolveLayoutRect()
        if (layoutRect.width() < 64f || layoutRect.height() < 64f) return

        isRendering = true
        var canvas: Canvas? = null
        try {
            canvas = lockConsistentCanvas(targetSurface)
            if (canvas != null) {
                val city = MockWeatherRepository.selectedCity.value
                val units = MockWeatherRepository.units.value
                val mode = shownMode()
                val besideViews = besideViewArea()
                val theme = resolveCachedTheme(
                    isDark = carContext.isDarkMode,
                    useDynamicCielo = MockWeatherRepository.dynamicCieloColorsEnabled.value,
                )

                if (mode != CarCanvasMode.ONE_UI_DASHBOARD && besideViews == null && showBiometOverlay) {
                    showBiometOverlay = false
                }

                if (!city.hasLiveData) {
                    drawNoLiveData(canvas, layoutRect, city, theme)
                } else if (besideViews != null) {
                    drawBesideNavigation(canvas, besideViews, mode, city, units, theme)
                    if (showBiometOverlay) {
                        drawBiometOverlayCard(canvas, layoutRect, city, units, theme)
                    }
                } else when (mode) {
                    CarCanvasMode.ONE_UI_DASHBOARD -> {
                        drawOneUiBentoDashboard(canvas, layoutRect, city, units, theme)
                        if (showBiometOverlay) {
                            drawBiometOverlayCard(canvas, layoutRect, city, units, theme)
                        }
                    }
                    CarCanvasMode.HIGHWAY_HUD -> drawHighwayNightHud(canvas, layoutRect, city, units, theme)
                    CarCanvasMode.DAY_RAIN -> drawDayRainDashboard(
                        canvas,
                        layoutRect,
                        city,
                        units,
                        MockWeatherRepository.selectedDayIndex.value,
                        theme,
                    )
                    CarCanvasMode.DAY_TEMP -> drawDayTempDashboard(
                        canvas,
                        layoutRect,
                        city,
                        units,
                        MockWeatherRepository.selectedDayIndex.value,
                        theme,
                    )
                    CarCanvasMode.RAIN_OUTLOOK -> drawRainOutlookDashboard(canvas, layoutRect, city, units, theme)
                    CarCanvasMode.RAIN_RADAR -> drawRainRadar(canvas, layoutRect, city, units, theme)
                }

                val activeAlert = MockWeatherRepository.activeInDriveAlert.value
                if (activeAlert != null) {
                    val ageMs = System.currentTimeMillis() - activeAlert.createdAtMs
                    if (ageMs in 0L..12_000L) {
                        drawInDriveSafetyBanner(canvas, layoutRect, activeAlert, theme)
                    }
                }
            }
        } catch (_: Throwable) {
            // Skip frame safely if surface transitions mid-draw
        } finally {
            if (canvas != null) {
                try {
                    if (targetSurface.isValid) {
                        targetSurface.unlockCanvasAndPost(canvas)
                    }
                } catch (_: Throwable) {
                    // Ignore unlock failure if surface was destroyed mid-frame
                }
            }
            isRendering = false
        }
    }

    /** Shown until the selected place has real weather, instead of placeholder numbers. */
    private fun drawNoLiveData(canvas: Canvas, rect: RectF, city: WeatherCityData, theme: CarUiTheme) {
        canvas.drawColor(theme.bg)
        val m = CarMetrics(rect, dpi)
        val maxWidth = rect.width() * 0.86f
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textPrimary
            textSize = m.sp(32f, 26f)
            typeface = mediumTypeface
            textAlign = Paint.Align.CENTER
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textSecondary
            textSize = m.sp(20f, 17f)
            typeface = regularTypeface
            textAlign = Paint.Align.CENTER
        }
        val body = if (MockWeatherRepository.isRefreshing.value) {
            AppStrings.tr("Loading live weather…", "Pobieranie pogody na żywo…")
        } else {
            AppStrings.tr("No forecast yet · tap to retry", "Brak prognozy · dotknij, aby ponowić")
        }
        drawFittedText(canvas, city.name, rect.centerX(), rect.centerY(), titlePaint, maxWidth)
        drawFittedText(canvas, body, rect.centerX(), rect.centerY() + titlePaint.textSize * 1.2f, bodyPaint, maxWidth)
    }

    /**
     * Minimalist, low-glare Highway / Night HUD mode for Android Auto.
     * Displays oversized high-contrast telemetry (temp, rain countdown, road surface, visibility /
     * sun glare, crosswind + directional arrow) on a dimmed night palette for effortless scanning.
     */
    private fun drawHighwayNightHud(
        canvas: Canvas,
        safe: RectF,
        city: WeatherCityData,
        units: UnitSystem,
        theme: CarUiTheme,
    ) {
        val m = CarMetrics(safe, dpi)
        val pad = m.u(6f).safeCoerceIn(4f, 12f)
        val gap = m.u(10f).safeCoerceIn(7f, 16f)

        val hudBgColor = Color.parseColor("#05070B")
        val hudCardBg = Color.parseColor("#0D121B")
        val hudStroke = Color.argb(30, 148, 163, 184)
        val hudTextPrimary = Color.parseColor("#F1F5F9")
        val hudTextSecondary = Color.parseColor("#94A3B8")
        val hudTextDetail = Color.parseColor("#CBD5E1")
        val hudRainAccent = Color.parseColor("#38BDF8")
        val hudWarnAccent = Color.parseColor("#F59E0B")
        val hudDangerAccent = Color.parseColor("#F87171")

        canvas.drawColor(hudBgColor)

        val left = safe.left + pad
        val right = safe.right - pad
        val top = safe.top + pad
        val bottom = safe.bottom - pad
        val totalW = (right - left).coerceAtLeast(200f)
        val totalH = (bottom - top).coerceAtLeast(160f)
        val corner = m.u(22f).safeCoerceIn(16f, min(totalW, totalH) * 0.08f)

        val cardFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = hudCardBg }
        val cardBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = hudStroke
            style = Paint.Style.STROKE
            strokeWidth = 1.2f
        }

        val bearingDeg = MockWeatherRepository.getEffectiveRadarBearingDeg()
        val sunGlare = AppStrings.computeSunGlareAdvice(city, bearingDeg)
        val stormHail = AppStrings.computeStormHailAdvice(city)
        val biomet = AppStrings.computeDriverBiometAdvice(city, units)
        val relWind = AppStrings.relativeWindInfo(city.windDirection, bearingDeg)
        val crosswind = AppStrings.crosswindAlert(city.windGustKmh)
        val windshield = AppStrings.windshieldRisk(city.tempC, city.dewPointC, city.humidity)

        val topHazard: Pair<String, Int>? = when {
            stormHail != null -> "${stormHail.headline} · ${stormHail.detail}" to (if (stormHail.level >= 2) hudDangerAccent else hudWarnAccent)
            sunGlare != null && sunGlare.isActiveGlare -> sunGlare.detail to hudWarnAccent
            city.tempC <= 1 && (city.roadCondition == "Icy" || city.roadCondition == "Wet" || city.roadCondition == "Damp" || city.roadCondition == "Slushy") ->
                AppStrings.tr(
                    "Near-freezing ${AppStrings.roadCondition(city.roadCondition)} road — watch bridges",
                    "Blisko 0°C · ${AppStrings.roadCondition(city.roadCondition)} nawierzchnia — uwaga na mosty",
                ) to hudWarnAccent
            city.visibilityKm < 1.5 -> AppStrings.tr(
                "Low visibility (${WeatherFormatters.formatDistance(city.visibilityKm, units)}) — use fog lights",
                "Słaba widoczność (${WeatherFormatters.formatDistance(city.visibilityKm, units)}) — światła przeciwmgłowe",
            ) to hudWarnAccent
            biomet.level >= 2 -> "${biomet.shortTag} · ${biomet.factorsText}" to hudWarnAccent
            else -> null
        }

        val hazardH = if (topHazard != null) m.u(40f).safeCoerceIn(32f, totalH * 0.13f) else 0f
        val availH = totalH - (if (hazardH > 0f) hazardH + gap else 0f)
        val topH = (availH - gap) * 0.45f
        val heroRect = RectF(left, top, right, top + topH)
        val cardsTop = heroRect.bottom + gap
        val cardsBottom = top + availH

        // 1. Top Hero Card: City + Mode badge + Giant Temp + Rain Countdown
        canvas.drawRoundRect(heroRect, corner, corner, cardFill)
        canvas.drawRoundRect(heroRect, corner, corner, cardBorder)

        val hp = m.u(16f).safeCoerceIn(10f, topH * 0.14f)
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = hudTextSecondary
            textSize = (topH * 0.145f).coerceIn(m.sp(14f, 13f), m.sp(19f, 15.5f))
            typeface = regularTypeface
        }
        val modeTagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = hudRainAccent
            textSize = headerPaint.textSize * 0.92f
            typeface = regularTypeface
            textAlign = Paint.Align.RIGHT
        }
        val headerY = heroRect.top + hp + headerPaint.textSize * 0.85f
        val menuClearance = m.u(58f).coerceIn(44f, 92f)
        val hudTag = AppStrings.tr("Highway · Night HUD", "Tryb Autostrada · Noc")
        val cityHeader = if (city.isCurrentLocation) "GPS · ${city.name}" else city.name
        drawFittedText(canvas, cityHeader, heroRect.left + hp, headerY, headerPaint, (heroRect.width() * 0.48f).coerceAtLeast(80f), m.sp(12.5f, 11.5f))
        drawFittedText(canvas, hudTag, heroRect.right - hp - menuClearance, headerY, modeTagPaint, (heroRect.width() * 0.40f).coerceAtLeast(70f), m.sp(11.5f, 11f))

        val tempPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = hudTextPrimary
            textSize = (topH * 0.56f).coerceIn(m.sp(42f, 34f), m.sp(68f, 52f))
            typeface = regularTypeface
        }
        val tempStr = WeatherFormatters.formatTempShort(city.tempC, units)
        val tempY = heroRect.bottom - hp * 0.95f
        canvas.drawText(tempStr, heroRect.left + hp, tempY, tempPaint)
        val tempW = tempPaint.measureText(tempStr)

        val glyphSize = (topH * 0.38f).safeCoerceIn(32f, 76f)
        val glyphCx = heroRect.left + hp + tempW + m.u(16f) + glyphSize * 0.5f
        val glyphCy = tempY - tempPaint.textSize * 0.36f
        drawOneUiWeatherGlyph(canvas, glyphCx, glyphCy, glyphSize, city.condition, onLightSurface = false, isDay = city.isDay)

        // Right-side giant Rain Countdown / Status
        val incomingRain = city.nowcast60m.firstOrNull { it.minuteOffset > 0 && it.mmPerHour >= 0.3 }
        val (rainBig, rainSub, rainBigColor) = when {
            city.rainRateMmH >= 0.3 -> Triple(
                WeatherFormatters.formatRainRate(city.rainRateMmH, units),
                AppStrings.localizeRainHeadline(city.rainSummaryHeadline),
                hudRainAccent,
            )
            incomingRain != null -> Triple(
                AppStrings.tr("Rain in ${incomingRain.minuteOffset}m", "Deszcz za ${incomingRain.minuteOffset} min"),
                AppStrings.tr(
                    "Up to ${WeatherFormatters.formatRainRate(incomingRain.mmPerHour, units)}",
                    "Do ${WeatherFormatters.formatRainRate(incomingRain.mmPerHour, units)}",
                ),
                hudRainAccent,
            )
            else -> Triple(
                AppStrings.tr("No rain 60m", "Brak opadów 60 min"),
                AppStrings.conditionLabel(city.condition, city.conditionLabel),
                hudTextPrimary,
            )
        }
        val rightBlockLeft = glyphCx + glyphSize * 0.55f + m.u(14f)
        val rightBlockW = (heroRect.right - hp - rightBlockLeft).coerceAtLeast(80f)
        val rainBigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = rainBigColor
            textSize = (topH * 0.255f).coerceIn(m.sp(20f, 17f), m.sp(32f, 25f))
            typeface = mediumTypeface
            textAlign = Paint.Align.RIGHT
        }
        val rainSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = hudTextSecondary
            textSize = (topH * 0.145f).coerceIn(m.sp(13.5f, 12.5f), m.sp(18.5f, 15f))
            typeface = regularTypeface
            textAlign = Paint.Align.RIGHT
        }
        val rainBigY = tempY - rainSubPaint.textSize * 1.45f
        drawFittedText(canvas, rainBig, heroRect.right - hp, rainBigY, rainBigPaint, rightBlockW, m.sp(15f, 13.5f))
        drawFittedText(canvas, rainSub, heroRect.right - hp, tempY - hp * 0.12f, rainSubPaint, rightBlockW, m.sp(11.5f, 11f))

        // 2. Bottom 3 Oversized High-Contrast Highway Telemetry Cards
        val cardW = ((totalW - gap * 2f) / 3f).coerceAtLeast(80f)
        val cardH = (cardsBottom - cardsTop).coerceAtLeast(70f)
        val subCorner = (corner * 0.85f).safeCoerceIn(14f, min(cardW, cardH) * 0.26f)

        val roadColor = when (city.roadCondition) {
            "Icy", "Standing Water", "Slushy" -> hudWarnAccent
            "Snowy", "Wet", "Damp" -> hudRainAccent
            else -> hudTextPrimary
        }
        val roadDetail = when {
            windshield != null && windshield.second -> "${windshield.first} · A/C"
            windshield != null -> windshield.first
            else -> AppStrings.tr("Clear glass", "Szyby czyste")
        }
        val visColor = when {
            city.visibilityKm < 1.5 -> hudWarnAccent
            sunGlare != null && sunGlare.isActiveGlare -> hudWarnAccent
            city.visibilityKm < 4.0 -> hudRainAccent
            else -> hudTextPrimary
        }
        val visDetail = when {
            sunGlare != null && sunGlare.isActiveGlare -> sunGlare.shortTag
            else -> AppStrings.visibilityStatus(city.visibilityKm)
        }
        val windColor = if (crosswind != null) hudWarnAccent else hudTextPrimary
        val windDirTag = relWind?.shortTag ?: AppStrings.windDir(city.windDirection)
        val windDetail = "$windDirTag · ${AppStrings.tr("Gusts", "Porywy")} ${WeatherFormatters.formatSpeed(city.windGustKmh, units)}"

        val hudTiles = listOf(
            Triple(AppStrings.tr("Road Surface", "Nawierzchnia"), AppStrings.roadCondition(city.roadCondition), roadDetail) to roadColor,
            Triple(AppStrings.tr("Visibility", "Widoczność"), WeatherFormatters.formatDistance(city.visibilityKm, units), visDetail) to visColor,
            Triple(AppStrings.tr("Wind", "Wiatr"), WeatherFormatters.formatSpeed(city.windKmh, units), windDetail) to windColor,
        )

        hudTiles.forEachIndexed { idx, (info, valColor) ->
            val tx = left + idx * (cardW + gap)
            val tr = RectF(tx, cardsTop, tx + cardW, cardsBottom)
            canvas.drawRoundRect(tr, subCorner, subCorner, cardFill)
            canvas.drawRoundRect(tr, subCorner, subCorner, cardBorder)

            val tp = m.u(14f).safeCoerceIn(9f, min(cardW, cardH) * 0.12f)
            val innerW = (cardW - tp * 2f).coerceAtLeast(48f)

            val lblPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = hudTextSecondary
                textSize = (cardH * 0.165f).coerceIn(m.sp(14f, 13f), m.sp(19f, 15.5f))
                typeface = regularTypeface
            }
            val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = valColor
                textSize = (cardH * 0.34f).coerceIn(m.sp(24f, 20f), m.sp(38f, 29f))
                typeface = mediumTypeface
            }
            val detPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (idx == 1 && sunGlare != null && sunGlare.isActiveGlare) hudWarnAccent else hudTextDetail
                textSize = (cardH * 0.155f).coerceIn(m.sp(13.5f, 12.5f), m.sp(18f, 14.5f))
                typeface = regularTypeface
            }

            val labelMaxW = if (idx == 2 && relWind != null) {
                (innerW - m.u(32f).coerceIn(24f, 44f)).coerceAtLeast(40f)
            } else {
                innerW
            }
            val lblY = tr.top + tp + lblPaint.textSize * 0.85f
            drawFittedText(canvas, info.first, tr.left + tp, lblY, lblPaint, labelMaxW, m.sp(11f, 10.5f))

            if (idx == 2 && relWind != null) {
                val badgeR = (lblPaint.textSize * 0.78f).coerceIn(m.u(11f), m.u(19f))
                val arrowColor = when {
                    crosswind != null || (relWind.isCrosswind && city.windGustKmh >= 40) -> hudWarnAccent
                    relWind.isRelativeToCar -> hudRainAccent
                    else -> hudTextSecondary
                }
                drawDirectionalArrowBadge(
                    canvas = canvas,
                    cx = tr.right - tp - badgeR,
                    cy = tr.top + tp + badgeR * 0.92f,
                    radius = badgeR,
                    angleDeg = relWind.arrowDeg,
                    bgColor = Color.parseColor("#18202E"),
                    arrowColor = arrowColor,
                )
            }

            fitTextSize(info.second, valPaint, innerW, m.sp(15f, 13.5f))
            drawFittedText(canvas, info.second, tr.left + tp, tr.centerY() + valPaint.textSize * 0.34f, valPaint, innerW, m.sp(15f, 13.5f))
            drawFittedText(canvas, info.third, tr.left + tp, tr.bottom - tp * 0.95f, detPaint, innerW, m.sp(11f, 10.5f))
        }

        // 3. Optional Bottom Critical Safety Strip (Storm/Hail, Sun Glare, Black Ice, Dense Fog)
        if (topHazard != null && hazardH > 0f) {
            val stripRect = RectF(left, bottom - hazardH, right, bottom)
            val stripBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = ColorUtils.setAlphaComponent(topHazard.second, 36)
            }
            val stripStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = ColorUtils.setAlphaComponent(topHazard.second, 135)
                style = Paint.Style.STROKE
                strokeWidth = 1.4f
            }
            val stripR = hazardH * 0.35f
            canvas.drawRoundRect(stripRect, stripR, stripR, stripBg)
            canvas.drawRoundRect(stripRect, stripR, stripR, stripStroke)

            val stripPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = topHazard.second
                textSize = (hazardH * 0.46f).coerceIn(m.sp(13.5f, 12.5f), m.sp(18f, 15f))
                typeface = mediumTypeface
            }
            val spPad = m.u(14f).coerceIn(10f, 22f)
            drawFittedText(
                canvas,
                topHazard.first,
                stripRect.left + spPad,
                stripRect.centerY() + stripPaint.textSize * 0.35f,
                stripPaint,
                (stripRect.width() - spPad * 2f).coerceAtLeast(80f),
                m.sp(11.5f, 11f),
            )
        }
    }

    /**
     * Full-Window Adaptive Samsung One UI Multi-Tile Dashboard (scales cleanly across Fullscreen
     * and Coolwalk split-screen alongside apps like Spotify).
     */
    private fun drawOneUiBentoDashboard(
        canvas: Canvas,
        safe: RectF,
        city: WeatherCityData,
        units: UnitSystem,
        theme: CarUiTheme,
    ) {
        canvas.drawColor(theme.bg)
        bentoAdvisoryRect.setEmpty()
        bentoBiometTileRect.setEmpty()
        val m = CarMetrics(safe, dpi)

        val pad = m.u(3f).coerceIn(2f, 6f)
        val gap = m.u(7f).coerceIn(5f, 12f)

        val left = safe.left + pad
        val right = safe.right - pad
        val top = safe.top + pad
        val bottom = safe.bottom - pad
        val totalW = (right - left).coerceAtLeast(160f)
        val totalH = (bottom - top).coerceAtLeast(160f)

        val isUltraWideBento = totalW >= 880f && (totalW / totalH) >= 2.20f
        val isWide = totalW >= totalH * 0.98f && totalW >= 460f
        val corner = m.u(18f).coerceIn(12f, 32f)

        if (isUltraWideBento) {
            // 3-Column Ultrawide Bento tailored for 1280x480 head units:
            // Left: Full-height Hero + Driving Advisory | Middle: Nowcast + Next 5 Hours | Right: Full-height 2x2 Driving Tiles
            val availW = totalW - gap * 2f
            val col1W = availW * 0.305f
            val col2W = availW * 0.385f
            val col1Right = left + col1W
            val col2Left = col1Right + gap
            val col2Right = col2Left + col2W
            val col3Left = col2Right + gap
            val midTopH = (totalH - gap) * 0.51f

            val heroRect = RectF(left, top, col1Right, bottom)
            val nowcastRect = RectF(col2Left, top, col2Right, top + midTopH)
            val hourlyRect = RectF(col2Left, nowcastRect.bottom + gap, col2Right, bottom)
            val drivingRect = RectF(col3Left, top, right, bottom)

            bentoHeroRect.set(heroRect)
            bentoNowcastRect.set(nowcastRect)
            bentoHourlyRect.set(hourlyRect)
            bentoDrivingRect.set(drivingRect)

            drawHeroTile(canvas, heroRect, corner, city, units, theme, m, showAdvisory = true, compactImgwSubtitle = false)
            drawNowcastTile(canvas, nowcastRect, corner, city, units, theme, m)
            drawHourlyTile(canvas, hourlyRect, corner, city, units, theme, m, showAdvisory = false)
            drawDrivingTilesGrid(canvas, drivingRect, corner, gap * 0.85f, city, units, theme, m)
        } else if (isWide) {
            val leftColW = (totalW - gap) * 0.46f
            val topRowH = (totalH - gap) * 0.51f

            val heroRect = RectF(left, top, left + leftColW, top + topRowH)
            val nowcastRect = RectF(heroRect.right + gap, top, right, top + topRowH)
            val drivingRect = RectF(left, heroRect.bottom + gap, left + leftColW, bottom)
            val hourlyRect = RectF(heroRect.right + gap, nowcastRect.bottom + gap, right, bottom)

            bentoHeroRect.set(heroRect)
            bentoNowcastRect.set(nowcastRect)
            bentoHourlyRect.set(hourlyRect)
            bentoDrivingRect.set(drivingRect)

            drawHeroTile(canvas, heroRect, corner, city, units, theme, m, showAdvisory = false, compactImgwSubtitle = false)
            drawNowcastTile(canvas, nowcastRect, corner, city, units, theme, m)
            drawDrivingTilesGrid(canvas, drivingRect, corner, gap * 0.8f, city, units, theme, m)
            drawHourlyTile(canvas, hourlyRect, corner, city, units, theme, m, showAdvisory = true)
        } else if (besidePanel) {
            // A short window has room for two tiles
            val rowH = (safe.height() - gap) * 0.5f
            val heroRect = RectF(safe.left, safe.top, safe.right, safe.top + rowH)
            val nowcastRect = RectF(safe.left, safe.bottom - rowH, safe.right, safe.bottom)
            bentoHeroRect.set(heroRect)
            bentoNowcastRect.setEmpty()
            bentoHourlyRect.setEmpty()
            bentoDrivingRect.setEmpty()
            drawHeroTile(canvas, heroRect, corner, city, units, theme, m, showAdvisory = false, compactImgwSubtitle = true)
            drawNowcastTile(canvas, nowcastRect, corner, city, units, theme, m)
        } else {
            val h1 = (totalH - gap * 2f) * 0.37f
            val h2 = (totalH - gap * 2f) * 0.33f
            val heroRect = RectF(left, top, right, top + h1)
            val nowcastRect = RectF(left, heroRect.bottom + gap, right, heroRect.bottom + gap + h2)
            val drivingRect = RectF(left, nowcastRect.bottom + gap, right, bottom)

            bentoHeroRect.set(heroRect)
            bentoNowcastRect.set(nowcastRect)
            bentoHourlyRect.setEmpty()
            bentoDrivingRect.set(drivingRect)

            drawHeroTile(canvas, heroRect, corner, city, units, theme, m, showAdvisory = false, compactImgwSubtitle = true)
            drawNowcastTile(canvas, nowcastRect, corner, city, units, theme, m)
            drawDrivingTilesGrid(canvas, drivingRect, corner, gap * 0.75f, city, units, theme, m)
        }
    }

    /**
     * The view beside navigation: weather and driving tiles under the panel, and next to it a column
     * with tabs that switch between the current weather and the forecast views.
     */
    private fun drawBesideNavigation(
        canvas: Canvas,
        column: RectF,
        mode: CarCanvasMode,
        city: WeatherCityData,
        units: UnitSystem,
        theme: CarUiTheme,
    ) {
        val underPanel = areaUnderPanel(column) ?: return
        val content = besideContentRect(column)
        val m = CarMetrics(column, dpi)
        val corner = m.u(18f).coerceIn(12f, 32f)
        val space = besideSpace(column)
        bentoAdvisoryRect.setEmpty()
        bentoNowcastRect.setEmpty()
        bentoHourlyRect.setEmpty()

        val compact = isBesideCompact()
        // Both columns break at the middle of the window
        val rowH = (column.height() - space) * 0.5f
        val upperBottom = column.top + rowH
        val lowerTop = column.bottom - rowH
        val dayIndex = MockWeatherRepository.selectedDayIndex.value
        // These views clear the whole canvas, so they go first
        when (mode) {
            CarCanvasMode.DAY_RAIN -> drawDayRainDashboard(canvas, content, city, units, dayIndex, theme)
            CarCanvasMode.DAY_TEMP -> drawDayTempDashboard(canvas, content, city, units, dayIndex, theme)
            CarCanvasMode.RAIN_OUTLOOK -> drawRainOutlookDashboard(canvas, content, city, units, theme)
            else -> {
                canvas.drawColor(theme.bg)
                // The hours need more height than the rain bars to fit their icons
                val compactSplit = content.top + (content.height() - space) * 0.44f
                bentoNowcastRect.set(content.left, content.top, content.right, if (compact) compactSplit else upperBottom)
                bentoHourlyRect.set(content.left, if (compact) compactSplit + space else lowerTop, content.right, content.bottom)
                drawNowcastTile(canvas, bentoNowcastRect, corner, city, units, theme, m)
                drawHourlyTile(canvas, bentoHourlyRect, corner, city, units, theme, m, showAdvisory = !compact)
            }
        }

        // A low window has room under the panel for one row of driving tiles, or none
        val drivingH = if (compact) m.sp(70f) else rowH
        val drivingFits = !compact || underPanel.height() >= drivingH + space + m.sp(105f)
        val heroBottom = when {
            !compact -> upperBottom
            drivingFits -> underPanel.bottom - drivingH - space
            else -> underPanel.bottom
        }
        bentoHeroRect.set(underPanel.left, underPanel.top, underPanel.right, heroBottom)
        drawHeroTile(canvas, bentoHeroRect, corner, city, units, theme, m, showAdvisory = false, compactImgwSubtitle = true)
        bentoDrivingRect.setEmpty()
        bentoBiometTileRect.setEmpty()
        if (drivingFits) {
            bentoDrivingRect.set(underPanel.left, underPanel.bottom - drivingH, underPanel.right, underPanel.bottom)
            drawDrivingTilesGrid(canvas, bentoDrivingRect, corner, space, city, units, theme, m, rows = if (compact) 1 else 2)
        }
        drawBesideTabs(canvas, column, mode, theme, m)
    }

    private fun drawBesideTabs(canvas: Canvas, column: RectF, mode: CarCanvasMode, theme: CarUiTheme, m: CarMetrics) {
        val tabs = besideTabRects(column)
        val bar = RectF(column.left, column.top, column.right, tabs.first().second.bottom)
        val corner = bar.height() * 0.3f
        drawOneUiSurfaceCard(canvas, bar, corner, theme)
        val inset = bar.height() * 0.09f
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
        for ((view, tab) in tabs) {
            val selected = view == mode
            if (selected) {
                val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#2563EB") }
                val pill = RectF(tab).apply { inset(inset, inset) }
                canvas.drawRoundRect(pill, corner - inset, corner - inset, fill)
            }
            labelPaint.color = if (selected) Color.WHITE else theme.textSecondary
            labelPaint.typeface = if (selected) semiBoldTypeface else mediumTypeface
            labelPaint.textSize = m.sp(17f, 14f)
            val label = when (view) {
                CarCanvasMode.DAY_RAIN -> AppStrings.tr("Rain", "Opady")
                CarCanvasMode.DAY_TEMP -> AppStrings.tr("Temp", "Temp.")
                CarCanvasMode.RAIN_OUTLOOK -> AppStrings.tr("7 days", "7 dni")
                else -> AppStrings.nowLabel()
            }
            drawFittedText(canvas, label, tab.centerX(), tab.centerY() + labelPaint.textSize * 0.35f, labelPaint, tab.width() - inset * 4f, 12f)
        }
    }

    /**
     * Glanceable One UI overlay card displaying Biomet & Driver Fatigue score, color-coded bar,
     * primary meteorological factors, and actionable driving advice. Tap anywhere to dismiss.
     */
    private fun drawBiometOverlayCard(
        canvas: Canvas,
        safe: RectF,
        city: WeatherCityData,
        units: UnitSystem,
        theme: CarUiTheme,
    ) {
        val m = CarMetrics(safe, dpi)
        val biomet = AppStrings.computeDriverBiometAdvice(city, units)
        val accentColor = when (biomet.level) {
            2 -> Color.parseColor("#F43F5E")
            1 -> Color.parseColor("#F59E0B")
            else -> Color.parseColor("#10B981")
        }

        // Full-canvas edge-to-edge dimmed backdrop (avoids bright un-dimmed rim around safe insets)
        canvas.drawColor(
            if (theme.isDark) Color.argb(218, 4, 8, 16) else Color.argb(200, 10, 15, 28)
        )

        val cardW = (safe.width() * 0.84f).safeCoerceIn(min(safe.width() - m.u(20f), 320f), 760f)
        val cardH = (safe.height() * 0.58f).safeCoerceIn(min(safe.height() - m.u(24f), 182f), 285f)
        val cx = safe.centerX()
        val cy = safe.centerY()
        val cardRect = RectF(cx - cardW * 0.5f, cy - cardH * 0.5f, cx + cardW * 0.5f, cy + cardH * 0.5f)
        val corner = m.u(22f).safeCoerceIn(16f, 28f)

        // Soft layered elevation shadow behind the floating One UI card
        val shadowOuter = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(58, 0, 0, 0) }
        val shadowInner = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(72, 0, 0, 0) }
        val sOffY = m.u(6f).coerceIn(4f, 10f)
        val sSpread = m.u(6f).coerceIn(4f, 10f)
        canvas.drawRoundRect(
            RectF(cardRect.left - sSpread, cardRect.top - sSpread * 0.4f + sOffY, cardRect.right + sSpread, cardRect.bottom + sSpread + sOffY),
            corner + sSpread * 0.6f,
            corner + sSpread * 0.6f,
            shadowOuter,
        )
        canvas.drawRoundRect(
            RectF(cardRect.left - sSpread * 0.45f, cardRect.top + sOffY * 0.5f, cardRect.right + sSpread * 0.45f, cardRect.bottom + sSpread * 0.55f + sOffY * 0.5f),
            corner + sSpread * 0.25f,
            corner + sSpread * 0.25f,
            shadowInner,
        )

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (theme.isDark) Color.parseColor("#121824") else Color.parseColor("#FFFFFF")
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(if (theme.isDark) 130 else 110, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
            style = Paint.Style.STROKE
            strokeWidth = m.u(1.8f).coerceAtLeast(1.5f)
        }
        canvas.drawRoundRect(cardRect, corner, corner, bgPaint)
        canvas.drawRoundRect(cardRect, corner, corner, borderPaint)

        val padX = m.u(22f).safeCoerceIn(16f, 30f)
        val padY = m.u(18f).safeCoerceIn(13f, 24f)
        val left = cardRect.left + padX
        val right = cardRect.right - padX
        val innerW = (right - left).coerceAtLeast(100f)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textSecondary
            textSize = (cardH * 0.095f).coerceIn(m.sp(14.5f, 13.5f), m.sp(20f, 16.5f))
            typeface = regularTypeface
        }
        val statusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            textSize = titlePaint.textSize * 1.04f
            typeface = semiBoldTypeface
            textAlign = Paint.Align.RIGHT
        }

        val headerY = cardRect.top + padY + titlePaint.textSize * 0.85f
        val statusStr = "${biomet.statusLabel} · ${biomet.score}/100"
        val statusW = statusPaint.measureText(statusStr) + m.u(12f)
        drawFittedText(
            canvas,
            AppStrings.tr("Biomet & Driver Fatigue", "Biomet i zmęczenie kierowcy"),
            left,
            headerY,
            titlePaint,
            (innerW - statusW).coerceAtLeast(80f),
            m.sp(12.5f, 11.5f),
        )
        canvas.drawText(statusStr, right, headerY, statusPaint)

        // Progress bar
        val barTop = headerY + m.u(12f).coerceIn(8f, 16f)
        val barH = m.u(8f).coerceIn(6f, 11f)
        val barRect = RectF(left, barTop, right, barTop + barH)
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (theme.isDark) Color.argb(38, 255, 255, 255) else Color.argb(32, 15, 23, 42)
        }
        canvas.drawRoundRect(barRect, barH, barH, trackPaint)

        val fillW = (innerW * (biomet.score / 100f).coerceIn(0.08f, 1f)).coerceAtLeast(barH)
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
        canvas.drawRoundRect(RectF(left, barTop, left + fillW, barTop + barH), barH, barH, fillPaint)

        // Footer reserved at bottom
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textDetail
            textSize = (cardH * 0.072f).coerceIn(m.sp(11.5f, 10.5f), m.sp(14.5f, 12.5f))
            typeface = regularTypeface
        }
        val footerY = cardRect.bottom - padY * 0.72f
        val footerTop = footerY - footerPaint.textSize * 1.15f
        val cityMeta = "${city.name} · ${city.pressureHpa} hPa"
        val closeHint = AppStrings.tr("Tap anywhere to close", "Dotknij, aby zamknąć")
        val closePaint = Paint(footerPaint).apply { textAlign = Paint.Align.RIGHT }
        val closeW = closePaint.measureText(closeHint) + m.u(10f)
        drawFittedText(canvas, cityMeta, left, footerY, footerPaint, (innerW - closeW).coerceAtLeast(60f), m.sp(10f, 9.5f))
        canvas.drawText(closeHint, right, footerY, closePaint)

        // Body: Factors headline (bold) + Practical driver advice
        val bodyTop = barRect.bottom + m.u(12f).coerceIn(8f, 16f)
        val bodyH = (footerTop - bodyTop).coerceAtLeast(36f)
        val factorsBottom = bodyTop + bodyH * 0.44f
        val adviceTop = factorsBottom + m.u(4f).coerceIn(2f, 8f)

        val factorsPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textPrimary
            textSize = (cardH * 0.112f).coerceIn(m.sp(16f, 14.5f), m.sp(22.5f, 18.5f))
            typeface = semiBoldTypeface
        }
        drawFittedMultilineText(
            canvas = canvas,
            text = biomet.factorsText,
            x = left,
            topY = bodyTop,
            bottomY = factorsBottom,
            paint = factorsPaint,
            maxWidth = innerW,
            maxLines = 2,
            minTextSize = m.sp(13f, 12f),
        )

        val advicePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textSecondary
            textSize = (cardH * 0.094f).coerceIn(m.sp(14f, 13f), m.sp(19f, 15.5f))
            typeface = regularTypeface
        }
        drawFittedMultilineText(
            canvas = canvas,
            text = biomet.advice,
            x = left,
            topY = adviceTop,
            bottomY = footerTop - m.u(4f),
            paint = advicePaint,
            maxWidth = innerW,
            maxLines = 2,
            minTextSize = m.sp(11.5f, 11f),
        )
    }

    private fun drawHeroTile(
        canvas: Canvas,
        rect: RectF,
        corner: Float,
        city: WeatherCityData,
        units: UnitSystem,
        theme: CarUiTheme,
        m: CarMetrics,
        showAdvisory: Boolean = false,
        compactImgwSubtitle: Boolean = false,
    ) {
        val (skyStart, skyMid, skyEnd) = if (!city.isDay && (city.condition == WeatherCondition.CLEAR || city.condition == WeatherCondition.PARTLY_CLOUDY || city.condition == WeatherCondition.CLOUDY)) {
            when (city.condition) {
                WeatherCondition.CLEAR -> Triple("#0B132B", "#162552", "#080D1F")
                WeatherCondition.PARTLY_CLOUDY -> Triple("#111B38", "#1C2C57", "#0D1429")
                else -> Triple("#182236", "#23324D", "#111827")
            }
        } else if (theme.isDark) {
            when (city.condition) {
                WeatherCondition.THUNDERSTORM -> Triple("#17233D", "#1E3156", "#0F172A")
                WeatherCondition.HEAVY_RAIN -> Triple("#162B4D", "#1E3A66", "#101E35")
                WeatherCondition.RAIN -> Triple("#1C4070", "#22518A", "#152E52")
                WeatherCondition.DRIZZLE -> Triple("#27496E", "#2F5A87", "#1C3552")
                WeatherCondition.SLEET -> Triple("#1F3654", "#2E4E73", "#17273D")
                WeatherCondition.SNOW -> Triple("#253F5E", "#365880", "#1B2E45")
                WeatherCondition.FOG -> Triple("#3B4D5E", "#51667A", "#293746")
                WeatherCondition.CLEAR, WeatherCondition.PARTLY_CLOUDY -> Triple("#1E63B8", "#2B7BD6", "#184A8C")
                else -> Triple("#2E435C", "#3A5270", "#203045")
            }
        } else {
            when (city.condition) {
                WeatherCondition.THUNDERSTORM -> Triple("#243B6B", "#314E87", "#1E2F54")
                WeatherCondition.HEAVY_RAIN -> Triple("#1E4B8A", "#2563B5", "#193A6B")
                WeatherCondition.RAIN -> Triple("#2563C2", "#347CE0", "#1E4E99")
                WeatherCondition.DRIZZLE -> Triple("#316AA6", "#4284C9", "#28578A")
                WeatherCondition.SLEET -> Triple("#2D5687", "#3F70A8", "#224269")
                WeatherCondition.SNOW -> Triple("#385E8A", "#4C7BB0", "#2B4A6E")
                WeatherCondition.FOG -> Triple("#5A728A", "#738DA6", "#445A70")
                WeatherCondition.CLEAR, WeatherCondition.PARTLY_CLOUDY -> Triple("#2675E0", "#3B95F7", "#1D5BB3")
                else -> Triple("#476282", "#587699", "#374F6B")
            }
        }

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                rect.left,
                rect.top,
                rect.right.coerceAtLeast(rect.left + 1f),
                rect.bottom.coerceAtLeast(rect.top + 1f),
                intArrayOf(
                    Color.parseColor(skyStart),
                    Color.parseColor(skyMid),
                    Color.parseColor(skyEnd),
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(rect, corner, corner, bgPaint)

        val isRainy = city.condition == WeatherCondition.RAIN ||
            city.condition == WeatherCondition.HEAVY_RAIN ||
            city.condition == WeatherCondition.DRIZZLE ||
            city.condition == WeatherCondition.THUNDERSTORM
        val isSleet = city.condition == WeatherCondition.SLEET
        val isSnowy = city.condition == WeatherCondition.SNOW
        val isFoggy = city.condition == WeatherCondition.FOG
        val isStarryNight = !city.isDay && (city.condition == WeatherCondition.CLEAR || city.condition == WeatherCondition.PARTLY_CLOUDY)
        if (isStarryNight) {
            canvas.save()
            canvas.clipPath(Path().apply { addRoundRect(rect, corner, corner, Path.Direction.CW) })
            val stars = listOf(
                Triple(0.14f, 0.18f, 1.9f),
                Triple(0.34f, 0.14f, 1.5f),
                Triple(0.58f, 0.22f, 2.0f),
                Triple(0.76f, 0.15f, 1.7f),
                Triple(0.89f, 0.30f, 1.8f),
                Triple(0.24f, 0.44f, 1.4f),
                Triple(0.68f, 0.48f, 1.6f),
            )
            val starPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            stars.forEachIndexed { idx, (fx, fy, fr) ->
                val pulse = 0.55f + 0.45f * sin((animTick * 1.4 + idx * 1.1)).toFloat()
                starPaint.color = Color.argb((pulse * 145).toInt().coerceIn(50, 175), 224, 242, 254)
                canvas.drawCircle(rect.left + rect.width() * fx, rect.top + rect.height() * fy, m.u(fr).coerceAtLeast(1.4f), starPaint)
            }
            canvas.restore()
        } else if (isRainy || isSleet) {
            canvas.save()
            canvas.clipPath(Path().apply { addRoundRect(rect, corner, corner, Path.Direction.CW) })
            val streakPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(85, 224, 242, 254)
                strokeWidth = m.u(1.6f).coerceAtLeast(1.2f)
                strokeCap = Paint.Cap.ROUND
            }
            val count = when {
                city.condition == WeatherCondition.HEAVY_RAIN || city.condition == WeatherCondition.THUNDERSTORM -> 10
                isSleet -> 5
                else -> 6
            }
            for (i in 0 until count) {
                val sx = rect.left + ((i + 0.5f) / count) * rect.width()
                val speed = 1.1f + (i % 3) * 0.35f
                val progress = ((animTick * speed + i * 0.37f) % 1.25f) - 0.15f
                val sy = rect.top + progress * rect.height()
                val len = m.u(16f).coerceAtLeast(10f)
                canvas.drawLine(sx, sy, sx - len * 0.25f, sy + len, streakPaint)
            }
            if (isSleet) {
                val snowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(120, 224, 242, 254)
                }
                for (i in 0 until 6) {
                    val speed = 0.52f + (i % 3) * 0.18f
                    val progress = ((animTick * speed + i * 0.31f + 0.2f) % 1.18f) - 0.09f
                    val sway = sin((animTick * 2.0 + i * 1.4)).toFloat() * m.u(7f)
                    val sx = rect.left + ((i + 0.35f) / 6f) * rect.width() + sway
                    val sy = rect.top + progress * rect.height()
                    val flakeR = m.u(2.2f + (i % 2) * 0.8f).coerceAtLeast(1.8f)
                    canvas.drawCircle(sx, sy, flakeR, snowPaint)
                }
            }
            canvas.restore()
        } else if (isSnowy) {
            canvas.save()
            canvas.clipPath(Path().apply { addRoundRect(rect, corner, corner, Path.Direction.CW) })
            val snowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(120, 224, 242, 254)
            }
            val count = 11
            for (i in 0 until count) {
                val speed = 0.45f + (i % 3) * 0.18f
                val progress = ((animTick * speed + i * 0.29f) % 1.18f) - 0.09f
                val sway = sin((animTick * 2.1 + i * 1.3)).toFloat() * m.u(8f)
                val sx = rect.left + ((i + 0.5f) / count) * rect.width() + sway
                val sy = rect.top + progress * rect.height()
                val flakeR = m.u(2.4f + (i % 3) * 0.8f).coerceAtLeast(2f)
                canvas.drawCircle(sx, sy, flakeR, snowPaint)
            }
            canvas.restore()
        } else if (isFoggy) {
            canvas.save()
            canvas.clipPath(Path().apply { addRoundRect(rect, corner, corner, Path.Direction.CW) })
            val bands = listOf(
                Triple(0.24f, 0.72f, 34),
                Triple(0.46f, 0.84f, 44),
                Triple(0.68f, 0.78f, 38),
                Triple(0.86f, 0.90f, 30),
            )
            bands.forEachIndexed { idx, (yFrac, widthFrac, alpha) ->
                val bandW = rect.width() * widthFrac
                val bandH = (rect.height() * 0.13f).coerceIn(m.u(12f), m.u(26f))
                val drift = sin((animTick * 0.65 + idx * 1.5)).toFloat() * rect.width() * 0.08f
                val bx = rect.left + (rect.width() - bandW) * (if (idx % 2 == 0) 0.22f else 0.78f) + drift
                val by = rect.top + rect.height() * yFrac - bandH * 0.5f
                val mistPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        bx,
                        by,
                        bx + bandW,
                        by,
                        intArrayOf(
                            Color.argb(0, 226, 232, 240),
                            Color.argb(alpha, 226, 232, 240),
                            Color.argb(alpha, 241, 245, 249),
                            Color.argb(0, 226, 232, 240),
                        ),
                        floatArrayOf(0f, 0.25f, 0.75f, 1f),
                        Shader.TileMode.CLAMP,
                    )
                }
                canvas.drawRoundRect(RectF(bx, by, bx + bandW, by + bandH), bandH * 0.5f, bandH * 0.5f, mistPaint)
            }
            canvas.restore()
        }

        val p = m.u(14f).safeCoerceIn(10f, min(rect.width(), rect.height()) * 0.08f)
        val h = rect.height()
        val innerW = (rect.width() - p * 2f).coerceAtLeast(40f)
        val isTallHero = showAdvisory || h > rect.width() * 0.85f

        val cityPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = (h * (if (isTallHero) 0.088f else 0.175f)).coerceIn(m.sp(19f, 16.5f), m.sp(31f, 23.5f))
            typeface = semiBoldTypeface
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(240, 239, 246, 255)
            textSize = (h * (if (isTallHero) 0.056f else 0.12f)).coerceIn(m.sp(14.5f, 13.5f), m.sp(20f, 16f))
            typeface = regularTypeface
        }
        val tempPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = (h * (if (isTallHero) 0.24f else 0.445f)).coerceIn(m.sp(44f, 38f), m.sp(78f, 55f))
            typeface = mediumTypeface
        }
        val ratePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#BAE6FD")
            textSize = subPaint.textSize
            typeface = regularTypeface
            textAlign = Paint.Align.RIGHT
        }

        val tx = rect.left + p
        val topY = rect.top + p + cityPaint.textSize * 0.85f
        val ageMin = if (city.lastUpdatedMs > 0L) {
            ((System.currentTimeMillis() - city.lastUpdatedMs) / 60_000L).coerceAtLeast(0L)
        } else {
            0L
        }
        val baseRateStr = WeatherFormatters.formatRainRate(city.rainRateMmH, units)
        val rateStr = if (city.lastUpdatedMs > 0L && ageMin >= 2L) {
            "${AppStrings.formatUpdatedAgo(city.lastUpdatedMs)} · $baseRateStr"
        } else {
            baseRateStr
        }
        val rateW = ratePaint.measureText(rateStr) + m.u(8f)

        drawFittedText(canvas, city.name, tx, topY, cityPaint, (innerW - rateW).coerceAtLeast(40f), m.sp(15f, 14f))
        canvas.drawText(rateStr, rect.right - p, topY, ratePaint)

        val aq: AirQualityInfo? = city.airQuality
        val iconSize = (if (isTallHero) min(h * 0.30f, rect.width() * 0.34f) else min(h * 0.44f, rect.width() * 0.29f)).coerceAtLeast(42f)
        val textColW = (innerW - iconSize - m.u(8f)).coerceAtLeast(innerW * 0.56f)
        val topImgwWarning: ImgwWarning? = city.imgwWarnings.firstOrNull()

        val showWarning = topImgwWarning != null && compactImgwSubtitle && !isTallHero
        // Beside the panel the tile is low, so the temperature gets the room of the region or GPS line
        val showSubtitle = showWarning || !besidePanel
        if (topImgwWarning != null && showWarning) {
            val extraTag = if (city.imgwWarnings.size > 1) " +${city.imgwWarnings.size - 1}" else ""
            val untilText = if (topImgwWarning.validToShort.isNotEmpty()) {
                " · ${AppStrings.tr("to", "do")} ${topImgwWarning.validToShort}"
            } else {
                ""
            }
            val warnSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = when (topImgwWarning.level) {
                    3 -> Color.parseColor("#FCA5A5")
                    2 -> Color.parseColor("#FDBA74")
                    else -> Color.parseColor("#FDE68A")
                }
                textSize = subPaint.textSize
                typeface = semiBoldTypeface
            }
            val compactWarn = "IMGW ${topImgwWarning.level}°: ${topImgwWarning.event}$untilText$extraTag"
            drawFittedText(canvas, compactWarn, tx, topY + subPaint.textSize * 1.28f, warnSubPaint, innerW, m.sp(12.5f, 11.5f))
        } else if (showSubtitle) {
            drawFittedText(canvas, city.routeCorridor, tx, topY + subPaint.textSize * 1.28f, subPaint, innerW, m.sp(12.5f, 11.5f))
        }

        val condLabel = AppStrings.carConditionLabel(city.condition, city.conditionLabel)
        val highLbl = AppStrings.tr("H", "Max")
        val lowLbl = AppStrings.tr("L", "Min")
        val tempText = WeatherFormatters.formatTempShort(city.tempC, units)

        val hasDaylight = city.sunriseTime.isNotEmpty() && city.sunsetTime.isNotEmpty()

        val subRowBottom = topY + subPaint.textSize * (if (showSubtitle) 1.38f else 0.3f)

        if (isTallHero) {
            val condPrimaryPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = m.sp(20f, 16f)
                typeface = mediumTypeface
            }
            val advBoxH = if (showAdvisory) m.u(54f).coerceIn(42f, 82f) else 0f
            val dayBarH = if (hasDaylight) m.u(22f).coerceIn(16f, 44f) else 0f
            val dayBarGap = if (hasDaylight) m.u(14f).coerceIn(11f, 26f) else 0f
            val dayBarBottom = rect.bottom - p - (if (showAdvisory) advBoxH + m.u(8f) else 0f)
            val aboveBarBottom = dayBarBottom - (if (hasDaylight) dayBarH + dayBarGap else 0f)
            val aqRowGap = subPaint.textSize * 1.48f
            val infoBottomY = if (aq != null) aboveBarBottom - aqRowGap else aboveBarBottom
            val condBaseline = infoBottomY - subPaint.textSize * 1.36f

            val bandTop = subRowBottom + m.u(6f)
            val bandBottom = condBaseline - condPrimaryPaint.textSize * 1.05f
            val rowCenterY = (bandTop + bandBottom) * 0.5f

            val tempProbe = Paint(tempPaint)
            fitTextSize(tempText, tempProbe, textColW, m.sp(32f, 28f))
            val tempCapH = tempProbe.textSize * 0.72f
            val tempBaseline = rowCenterY + tempCapH * 0.5f
            drawFittedText(canvas, tempText, tx, tempBaseline, tempPaint, textColW, m.sp(32f, 28f))

            val fittedTallIcon = min(iconSize, (bandBottom - bandTop).coerceAtLeast(38f) * 0.92f)
            drawOneUiWeatherGlyph(
                canvas,
                rect.right - p - fittedTallIcon * 0.50f,
                rowCenterY,
                fittedTallIcon,
                city.condition,
                onLightSurface = false,
                isDay = city.isDay,
            )

            val rangeLine = "${AppStrings.tr("Feels", "Odczuw.")} ${
                WeatherFormatters.formatTempShort(city.feelsLikeC, units)
            } · $highLbl ${WeatherFormatters.formatTempShort(city.highC, units)} / $lowLbl ${
                WeatherFormatters.formatTempShort(city.lowC, units)
            }"
            drawFittedText(canvas, condLabel, tx, condBaseline, condPrimaryPaint, innerW, m.sp(15f, 13.5f))
            drawFittedText(canvas, rangeLine, tx, infoBottomY, subPaint, innerW, m.sp(12.5f, 11.5f))

            if (aq != null) {
                drawHeroAirQualityRow(canvas, aq, tx, rect.right - p, aboveBarBottom, subPaint.textSize * 0.98f, m)
            }

            if (hasDaylight) {
                val barRect = RectF(tx, dayBarBottom - dayBarH, rect.right - p, dayBarBottom)
                drawHeroDaylightBar(canvas, barRect, city, m)
            }

            if (showAdvisory) {
                val advRect = RectF(tx, rect.bottom - p - advBoxH, rect.right - p, rect.bottom - p)
                bentoAdvisoryRect.set(advRect)
                val advCorner = m.u(10f).coerceIn(8f, 18f)
                val advBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(48, 15, 23, 42) }
                canvas.drawRoundRect(advRect, advCorner, advCorner, advBg)
                val advPadX = m.u(9f).coerceAtLeast(7f)
                val advPadY = m.u(5f).coerceAtLeast(4f)
                val warnColor = when (topImgwWarning?.level) {
                    3 -> Color.parseColor("#FCA5A5")
                    2 -> Color.parseColor("#FDBA74")
                    else -> Color.parseColor("#FDE68A")
                }
                val heroBiomet = AppStrings.computeDriverBiometAdvice(city, units)
                val biometDotColor = when (heroBiomet.level) {
                    2 -> Color.parseColor("#F43F5E")
                    1 -> Color.parseColor("#F59E0B")
                    else -> Color.parseColor("#10B981")
                }
                val dotR = m.u(3.8f).coerceIn(3f, 5.5f)
                val dotReserve = dotR * 2f + m.u(8f)
                drawAdvisoryBlock(
                    canvas = canvas,
                    city = city,
                    x = advRect.left + advPadX,
                    topY = advRect.top + advPadY,
                    bottomY = advRect.bottom - advPadY,
                    maxWidth = (advRect.width() - advPadX * 2f - dotReserve).coerceAtLeast(40f),
                    baseTextSize = m.sp(14.5f, 12.5f),
                    minImgwSize = m.sp(10.5f, 10f),
                    minRoadSize = m.sp(10f, 9.5f),
                    imgwColor = warnColor,
                    roadColor = Color.parseColor("#E2E8F0"),
                    advisoryOnlyColor = Color.parseColor("#FDE68A"),
                )
                val dotCx = advRect.right - advPadX - dotR
                val dotCy = advRect.centerY()
                val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = biometDotColor }
                canvas.drawCircle(dotCx, dotCy, dotR, dotPaint)
            }
        } else {
            val showWideDayBar = !compactImgwSubtitle && hasDaylight && h >= m.u(200f)
            val dayBarH = if (showWideDayBar) m.u(22f).coerceIn(16f, 44f) else 0f
            val dayBarGap = if (showWideDayBar) m.u(13f).coerceIn(10f, 24f) else 0f
            val barBottom = rect.bottom - p * 0.65f
            val aboveBarBottom = if (showWideDayBar) barBottom - dayBarH - dayBarGap else rect.bottom - p * 0.85f
            val aqRowGap = subPaint.textSize * 1.48f
            val condY = if (aq != null) aboveBarBottom - aqRowGap else aboveBarBottom

            val bandTop = subRowBottom + m.u(4f)
            val bandBottom = condY - subPaint.textSize * 1.05f
            val bandH = (bandBottom - bandTop).coerceAtLeast(38f)
            val rowCenterY = (bandTop + bandBottom) * 0.5f

            val effectiveIconSize = min(iconSize, bandH * 0.94f).coerceAtLeast(36f)
            val activeTempPaint = Paint(tempPaint).apply {
                textSize = min(textSize, bandH * 0.88f).coerceAtLeast(m.sp(30f, 26f))
            }
            val effectiveTextColW = (innerW - effectiveIconSize - m.u(8f)).coerceAtLeast(innerW * 0.56f)
            val tempProbe = Paint(activeTempPaint)
            fitTextSize(tempText, tempProbe, effectiveTextColW, m.sp(30f, 26f))
            val tempCapH = tempProbe.textSize * 0.72f
            val tempY = rowCenterY + tempCapH * 0.5f
            drawFittedText(canvas, tempText, tx, tempY, activeTempPaint, effectiveTextColW, m.sp(30f, 26f))

            drawOneUiWeatherGlyph(
                canvas,
                rect.right - p - effectiveIconSize * 0.50f,
                rowCenterY,
                effectiveIconSize,
                city.condition,
                onLightSurface = false,
                isDay = city.isDay,
            )

            val compactSunTag = if (hasDaylight && !showWideDayBar) {
                if (city.isDay) " · ${AppStrings.tr("Sunset", "Zachód")} ${city.sunsetTime}"
                else " · ${AppStrings.tr("Sunrise", "Wschód")} ${city.sunriseTime}"
            } else {
                ""
            }
            val feelsLine = if (m.isCompact) {
                "$condLabel · ${WeatherFormatters.formatTempShort(city.highC, units)} / ${
                    WeatherFormatters.formatTempShort(city.lowC, units)
                }$compactSunTag"
            } else {
                "$condLabel · ${AppStrings.tr("Feels", "Odcz.")} ${
                    WeatherFormatters.formatTempShort(city.feelsLikeC, units)
                } · ${WeatherFormatters.formatTempShort(city.highC, units)} / ${
                    WeatherFormatters.formatTempShort(city.lowC, units)
                }$compactSunTag"
            }
            drawFittedText(canvas, feelsLine, tx, condY, subPaint, innerW, m.sp(12.5f, 11.5f))

            if (aq != null) {
                drawHeroAirQualityRow(canvas, aq, tx, rect.right - p, aboveBarBottom, subPaint.textSize * 0.98f, m)
            }

            if (showWideDayBar) {
                val barRect = RectF(tx, barBottom - dayBarH, rect.right - p, barBottom)
                drawHeroDaylightBar(canvas, barRect, city, m)
            }
        }
    }

    private fun drawHeroDaylightBar(
        canvas: Canvas,
        rect: RectF,
        city: WeatherCityData,
        m: CarMetrics,
    ) {
        val textSize = (rect.height() * 0.78f).coerceIn(m.sp(13f, 11.5f), m.sp(16f, 14f))
        val isDay = city.isDay
        val leftPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isDay) Color.argb(235, 254, 243, 199) else Color.argb(235, 199, 210, 254)
            this.textSize = textSize
            typeface = regularTypeface
            textAlign = Paint.Align.LEFT
        }
        val rightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isDay) Color.argb(235, 224, 242, 254) else Color.argb(235, 254, 243, 199)
            this.textSize = textSize
            typeface = regularTypeface
            textAlign = Paint.Align.RIGHT
        }
        val leftLabel = if (isDay) "☀ ${city.sunriseTime}" else "☾ ${city.sunsetTime}"
        val rightLabel = if (isDay) "${city.sunsetTime} ☾" else "${city.sunriseTime} ☀"
        val baseline = rect.centerY() + textSize * 0.34f
        canvas.drawText(leftLabel, rect.left, baseline, leftPaint)
        canvas.drawText(rightLabel, rect.right, baseline, rightPaint)

        val padGap = m.u(8f).coerceIn(6f, 16f)
        val trackLeft = rect.left + leftPaint.measureText(leftLabel) + padGap
        val trackRight = rect.right - rightPaint.measureText(rightLabel) - padGap
        val trackW = trackRight - trackLeft
        if (trackW < m.u(28f)) return

        val trackH = m.u(5f).coerceIn(3.5f, 9f)
        val cy = rect.centerY()
        val trackRect = RectF(trackLeft, cy - trackH * 0.5f, trackRight, cy + trackH * 0.5f)
        val trackBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(62, 255, 255, 255)
        }
        canvas.drawRoundRect(trackRect, trackH, trackH, trackBgPaint)

        val progress = city.daylightProgress?.coerceIn(0f, 1f)
        if (progress != null) {
            val fillRight = (trackLeft + trackW * progress).safeCoerceIn(trackLeft + trackH, trackRight)
            val gradColors = if (isDay) {
                intArrayOf(Color.parseColor("#F59E0B"), Color.parseColor("#FDE047"), Color.parseColor("#FB923C"))
            } else {
                intArrayOf(Color.parseColor("#6366F1"), Color.parseColor("#38BDF8"), Color.parseColor("#FDE68A"))
            }
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    trackLeft,
                    cy,
                    trackRight,
                    cy,
                    gradColors,
                    floatArrayOf(0f, 0.56f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRoundRect(RectF(trackLeft, cy - trackH * 0.5f, fillRight, cy + trackH * 0.5f), trackH, trackH, fillPaint)

            val dotX = (trackLeft + trackW * progress).safeCoerceIn(trackLeft + trackH, trackRight - trackH)
            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isDay) Color.argb(115, 253, 224, 71) else Color.argb(115, 125, 211, 252)
            }
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isDay) Color.parseColor("#FEF08A") else Color.parseColor("#E0F2FE")
            }
            canvas.drawCircle(dotX, cy, trackH * 1.45f, glowPaint)
            canvas.drawCircle(dotX, cy, trackH * 0.90f, dotPaint)
        }
    }

    private fun airQualityDotColor(level: Int): Int = when (level.coerceIn(0, 5)) {
        0, 1 -> Color.parseColor("#4ADE80")
        2 -> Color.parseColor("#FACC15")
        3 -> Color.parseColor("#FB923C")
        4 -> Color.parseColor("#F87171")
        else -> Color.parseColor("#C084FC")
    }

    private fun drawHeroAirQualityRow(
        canvas: Canvas,
        aq: AirQualityInfo,
        leftX: Float,
        rightX: Float,
        baselineY: Float,
        baseSize: Float,
        m: CarMetrics,
    ) {
        val totalW = (rightX - leftX).coerceAtLeast(60f)
        val dotColor = airQualityDotColor(aq.level)
        val smogRecirc = AppStrings.isSmogRecirculationRecommended(aq)
        val pollenRecirc = !smogRecirc && AppStrings.isPollenRecirculationRecommended(aq)
        val recirculate = smogRecirc || pollenRecirc
        val pollenLvl = aq.pollenLevel ?: 0
        val dominantPollen = AppStrings.tr(aq.dominantPollenEn, aq.dominantPollenPl)
        val labelText = when {
            smogRecirc -> "${AppStrings.tr("Air", "Powietrze")}: ${AppStrings.tr(aq.labelEn, aq.labelPl)} · ${AppStrings.tr("Recirculate", "Obieg zamk.")}"
            pollenRecirc -> "${AppStrings.tr("Pollen", "Pyłki")}: ${dominantPollen.ifEmpty { AppStrings.tr("High", "Wysokie") }} · ${AppStrings.tr("Recirculate", "Obieg zamk.")}"
            pollenLvl >= 2 && dominantPollen.isNotEmpty() -> "${AppStrings.tr("Air", "Powietrze")}: ${AppStrings.tr(aq.labelEn, aq.labelPl)} · ${AppStrings.tr("Pollen", "Pyłki")}: $dominantPollen"
            else -> "${AppStrings.tr("Air", "Powietrze")}: ${AppStrings.tr(aq.labelEn, aq.labelPl)}"
        }
        val pmVal = aq.pm25
        val pmPart = if (pmVal != null) "PM2.5 ${Math.round(pmVal)}" else null
        val metaText = when {
            aq.source == "GIOŚ" && pmPart != null -> "GIOŚ · $pmPart"
            aq.source == "GIOŚ" -> "GIOŚ"
            aq.eaqi != null && pmPart != null -> "AQI ${aq.eaqi} · $pmPart"
            aq.eaqi != null -> "AQI ${aq.eaqi}"
            pmPart != null -> pmPart
            else -> aq.source
        }

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (recirculate) Color.parseColor("#FDE68A") else Color.WHITE
            textSize = baseSize.coerceAtLeast(m.sp(12.5f, 11.5f))
            typeface = mediumTypeface
            textAlign = Paint.Align.LEFT
        }
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(215, 224, 242, 254)
            textSize = (baseSize * 0.92f).coerceAtLeast(m.sp(11.5f, 10.5f))
            typeface = regularTypeface
            textAlign = Paint.Align.RIGHT
        }

        val dotRadius = (labelPaint.textSize * 0.28f).coerceIn(3.5f, 10f)
        val dotGap = dotRadius * 2.1f
        val gapBetween = m.u(10f).coerceAtLeast(8f)

        val metaMaxW = totalW * 0.44f
        fitTextSize(metaText, metaPaint, metaMaxW, m.sp(9.5f, 9f))
        val finalMeta = if (metaPaint.measureText(metaText) > metaMaxW) {
            ellipsizeToWidth(metaText, metaPaint, metaMaxW)
        } else {
            metaText
        }
        val metaW = metaPaint.measureText(finalMeta)

        val labelStartX = leftX + dotRadius * 2f + dotGap * 0.72f
        val labelMaxW = (totalW - metaW - gapBetween - (dotRadius * 2f + dotGap * 0.72f)).coerceAtLeast(40f)
        fitTextSize(labelText, labelPaint, labelMaxW, m.sp(10.5f, 10f))
        val finalLabel = if (labelPaint.measureText(labelText) > labelMaxW) {
            ellipsizeToWidth(labelText, labelPaint, labelMaxW)
        } else {
            labelText
        }

        val dotCx = leftX + dotRadius
        val dotCy = baselineY - labelPaint.textSize * 0.34f
        canvas.drawCircle(dotCx, dotCy, dotRadius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = dotColor })
        canvas.drawText(finalLabel, labelStartX, baselineY, labelPaint)
        canvas.drawText(finalMeta, rightX, baselineY, metaPaint)
    }

    private fun drawNowcastTile(
        canvas: Canvas,
        rect: RectF,
        corner: Float,
        city: WeatherCityData,
        units: UnitSystem,
        theme: CarUiTheme,
        m: CarMetrics,
    ) {
        drawOneUiSurfaceCard(canvas, rect, corner, theme)

        val p = m.u(13f).safeCoerceIn(9f, rect.height() * 0.11f)
        val h = rect.height()
        val left = rect.left + p
        val right = rect.right - p
        val innerW = (right - left).coerceAtLeast(40f)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textPrimary
            textSize = (h * 0.135f).coerceIn(m.sp(16.5f, 15f), m.sp(19.5f, 16.5f))
            typeface = regularTypeface
        }
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textSecondary
            textSize = (h * 0.112f).coerceIn(m.sp(14f, 12.5f), m.sp(18f, 14.5f))
        }

        val headerY = rect.top + p + titlePaint.textSize * 0.85f
        val peakRate = city.nowcast60m.maxOfOrNull { it.mmPerHour } ?: 0.0
        val peakStr = "${AppStrings.tr("Peak", "Maks.")} ${WeatherFormatters.formatRainRate(peakRate, units)}"
        val topRightCornerClearance = m.u(68f).coerceIn(48f, 136f)

        drawFittedText(
            canvas,
            AppStrings.localizeRainHeadline(city.rainSummaryHeadline),
            left,
            headerY,
            titlePaint,
            (innerW - topRightCornerClearance).coerceAtLeast(40f),
            m.sp(14f, 13f),
        )

        val subY = headerY + metaPaint.textSize * 1.28f
        val subBase = AppStrings.tr("60-min rain", "Opady 60 min")
        val subWithPeak = "$subBase · $peakStr"
        val subLeftPaint = Paint(metaPaint).apply {
            color = if (peakRate >= 0.15) theme.rainAccent else theme.textSecondary
        }
        drawFittedText(canvas, subWithPeak, left, subY, subLeftPaint, innerW, m.sp(12f, 11f))

        val chartTop = subY + m.u(8f).coerceAtLeast(6f)
        val chartBottom = (rect.bottom - p - metaPaint.textSize * 1.45f).coerceAtLeast(chartTop + 20f)
        val chartH = (chartBottom - chartTop).coerceAtLeast(18f)

        val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.guideLine
            strokeWidth = 1f
            pathEffect = DashPathEffect(floatArrayOf(4f, 4f), 0f)
        }
        canvas.drawLine(left, chartTop + chartH * 0.18f, right, chartTop + chartH * 0.18f, guidePaint)
        canvas.drawLine(left, chartTop + chartH * 0.58f, right, chartTop + chartH * 0.58f, guidePaint)

        val points = city.nowcast60m
        if (points.isNotEmpty()) {
            val maxRate = max(8.0, peakRate)
            val count = points.size
            val barGap = m.u(5f).coerceIn(3f, 8f)
            val barW = (((right - left) - barGap * (count - 1)) / count).coerceAtLeast(4f)
            val barR = m.u(5f).coerceAtMost(barW * 0.45f)
            val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)

            points.forEachIndexed { idx, pt ->
                val frac = if (pt.mmPerHour < 0.1) 0.1f else (pt.mmPerHour / maxRate).toFloat().coerceIn(0.18f, 1f)
                val bh = chartH * frac
                val bx = left + idx * (barW + barGap)
                barPaint.color = when {
                    pt.mmPerHour >= 6.5 -> Color.parseColor("#F59E0B")
                    pt.mmPerHour >= 2.2 -> Color.parseColor("#2563EB")
                    pt.mmPerHour >= 0.15 -> Color.parseColor("#38BDF8")
                    else -> theme.dryBar
                }
                canvas.drawRoundRect(RectF(bx, chartBottom - bh, bx + barW, chartBottom), barR, barR, barPaint)
            }
        }

        val axisY = rect.bottom - p * 0.65f
        val nowLbl = AppStrings.nowLabel()
        val labels = if (innerW < 230f) listOf(nowLbl, "+30m", "+60m") else listOf(nowLbl, "+15m", "+30m", "+45m", "+60m")
        labels.forEachIndexed { idx, lbl ->
            val lp = Paint(metaPaint).apply {
                textAlign = when (idx) {
                    0 -> Paint.Align.LEFT
                    labels.lastIndex -> Paint.Align.RIGHT
                    else -> Paint.Align.CENTER
                }
            }
            val lx = left + (right - left) * (idx.toFloat() / (labels.size - 1))
            canvas.drawText(lbl, lx, axisY, lp)
        }
    }

    private fun drawDrivingTilesGrid(
        canvas: Canvas,
        rect: RectF,
        corner: Float,
        gap: Float,
        city: WeatherCityData,
        units: UnitSystem,
        theme: CarUiTheme,
        m: CarMetrics,
        rows: Int = 2,
    ) {
        val tileW = ((rect.width() - gap) * 0.5f).coerceAtLeast(40f)
        val tileH = ((rect.height() - gap * (rows - 1)) / rows).coerceAtLeast(36f)
        val subCorner = (corner * 0.85f).coerceAtMost(min(tileW, tileH) * 0.28f)

        val roadAccent = when (city.roadCondition) {
            "Icy", "Standing Water", "Slushy" -> theme.warnStatus
            "Snowy", "Wet", "Damp" -> theme.rainAccent
            else -> theme.dryStatus
        }
        val sunGlare = AppStrings.computeSunGlareAdvice(city, MockWeatherRepository.getEffectiveRadarBearingDeg())
        val visAccent = when {
            city.visibilityKm < 1.5 || (city.condition == WeatherCondition.FOG && city.visibilityKm < 4.0) -> theme.warnStatus
            sunGlare != null && sunGlare.isActiveGlare -> theme.warnStatus
            city.visibilityKm < 4.0 || city.condition == WeatherCondition.FOG -> theme.rainAccent
            else -> theme.textPrimary
        }
        val visStatus = if (sunGlare != null && sunGlare.isActiveGlare) {
            sunGlare.shortTag
        } else {
            AppStrings.visibilityStatus(city.visibilityKm)
        }
        val windDir = AppStrings.windDir(city.windDirection)
        val relativeWind = AppStrings.relativeWindInfo(city.windDirection, MockWeatherRepository.getEffectiveRadarBearingDeg())
        val windDirDisplay = relativeWind?.shortTag ?: windDir
        val crosswind = AppStrings.crosswindAlert(city.windGustKmh)
        val windshield = AppStrings.windshieldRisk(city.tempC, city.dewPointC, city.humidity)

        val windAccent = if (crosswind != null) theme.warnStatus else theme.textPrimary
        val windDetail = when {
            crosswind != null && relativeWind != null && relativeWind.isRelativeToCar ->
                "${relativeWind.shortTag} · ${WeatherFormatters.formatSpeed(city.windGustKmh, units)}"
            crosswind != null -> "${crosswind.first} · ${WeatherFormatters.formatSpeed(city.windGustKmh, units)}"
            tileW < 175f -> "$windDirDisplay · ${AppStrings.tr("G", "P")} ${WeatherFormatters.formatSpeed(city.windGustKmh, units)}"
            else -> "$windDirDisplay · ${AppStrings.tr("Gusts", "Porywy")} ${WeatherFormatters.formatSpeed(city.windGustKmh, units)}"
        }

        val windshieldDetail = when {
            windshield != null && windshield.second -> "${windshield.first} · A/C"
            windshield != null -> windshield.first
            else -> AppStrings.tr("Clear glass", "Szyby czyste")
        }
        val humidityAccent = theme.textPrimary
        val pressureArrow = when (city.pressureTrend) {
            "Rising" -> "↗"
            "Falling" -> "↘"
            else -> "→"
        }
        val pressureTrendWord = AppStrings.pressureTrendLabel(city.pressureTrend)
        val pressureBadgeColor = when (city.pressureTrend) {
            "Falling" -> theme.warnStatus
            "Rising" -> theme.rainAccent
            else -> theme.textDetail
        }
        val humidityTag = "${AppStrings.tr("Dew", "Rosa")} ${WeatherFormatters.formatTempShort(city.dewPointC, units)}"
        val humidityTagColor = theme.textSecondary
        val humidityDetail = "${AppStrings.tr("Dew pt", "Punkt rosy")} ${WeatherFormatters.formatTempShort(city.dewPointC, units)}"

        val tiles = listOf(
            Triple(
                AppStrings.tr("Road Surface", "Nawierzchnia"),
                AppStrings.roadCondition(city.roadCondition),
                windshieldDetail,
            ) to roadAccent,
            Triple(AppStrings.tr("Visibility", "Widoczność"), WeatherFormatters.formatDistance(city.visibilityKm, units), visStatus) to visAccent,
            Triple(AppStrings.tr("Wind", "Wiatr"), WeatherFormatters.formatSpeed(city.windKmh, units), windDetail) to windAccent,
            Triple(
                AppStrings.tr("Humidity", "Wilgotność"),
                "${city.humidity}%",
                humidityDetail,
            ) to humidityAccent,
        )

        tiles.take(rows * 2).forEachIndexed { idx, (info, accent) ->
            val col = idx % 2
            val row = idx / 2
            val tx = rect.left + col * (tileW + gap)
            val ty = rect.top + row * (tileH + gap)
            val tr = RectF(tx, ty, tx + tileW, ty + tileH)
            if (idx == 3) {
                bentoBiometTileRect.set(tr)
            }

            drawOneUiSurfaceCard(canvas, tr, subCorner, theme)

            val pad = m.u(11f).safeCoerceIn(8f, min(tileW, tileH) * 0.11f)
            val availW = (tileW - pad * 2f).coerceAtLeast(32f)
            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = theme.textSecondary
                textSize = (tileH * 0.18f).coerceIn(m.sp(13.5f, 12.5f), m.sp(18f, 15f))
                typeface = regularTypeface
            }
            val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accent
                textSize = (tileH * 0.295f).coerceIn(m.sp(19f, 16.5f), m.sp(28f, 22.5f))
                typeface = mediumTypeface
            }
            val detailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = theme.textDetail
                textSize = (tileH * 0.168f).coerceIn(m.sp(13f, 12f), m.sp(17f, 14f))
                typeface = regularTypeface
            }

            val valMinSize = m.sp(11f, 10.5f)
            val labelBaseline = tr.top + pad + labelPaint.textSize * 0.85f

            if (idx == 3 && tileH >= m.u(86f)) {
                val cPad = m.u(9.5f).safeCoerceIn(7f, tileH * 0.095f)
                val stackW = (tileW - cPad * 2f).coerceAtLeast(32f)
                val topLblPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = theme.textSecondary
                    textSize = (tileH * 0.155f).coerceIn(m.sp(12f, 11f), m.sp(16f, 13.5f))
                    typeface = regularTypeface
                }
                val baseTagSize = (topLblPaint.textSize * 0.88f).coerceAtLeast(m.sp(10.5f, 10f))
                val minTagSize = m.sp(9.5f, 9f)
                val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = humidityTagColor
                    textSize = baseTagSize
                    typeface = regularTypeface
                    textAlign = Paint.Align.RIGHT
                }
                val biomet = AppStrings.computeDriverBiometAdvice(city, units)
                val pressTitle = if (biomet.level >= 2) {
                    AppStrings.tr("Biomet ⚠", "Biomet ⚠")
                } else {
                    AppStrings.tr("Pressure", "Ciśnienie")
                }
                val trendDisplay = when {
                    biomet.level >= 2 -> if (tileW < m.u(150f)) "$pressureArrow ${biomet.score}" else AppStrings.tr("Fatigue risk", "Niekorzystny")
                    biomet.level == 1 && tileW >= m.u(150f) -> "$pressureArrow ${AppStrings.tr("Neutral", "Obojętny")}"
                    tileW < m.u(150f) -> pressureArrow
                    else -> pressureTrendWord
                }
                val trendPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (biomet.level >= 2) theme.warnStatus else humidityTagColor
                    textSize = baseTagSize
                    typeface = regularTypeface
                    textAlign = Paint.Align.RIGHT
                }
                val humValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = accent
                    textSize = (tileH * 0.265f).coerceIn(m.sp(17f, 15f), m.sp(27f, 21f))
                    typeface = mediumTypeface
                }
                val pressValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (biomet.level >= 2 || city.pressureTrend == "Falling") theme.warnStatus else theme.textPrimary
                    textSize = (tileH * 0.235f).coerceIn(m.sp(15.5f, 14f), m.sp(24f, 19f))
                    typeface = mediumTypeface
                }

                val topHeaderY = tr.top + cPad + topLblPaint.textSize * 0.85f
                val divY = tr.top + tileH * 0.53f
                val humValY = min(divY - max(5f, tileH * 0.06f), topHeaderY + humValPaint.textSize * 1.12f)

                val tagMaxW = stackW * 0.56f
                fitTextSize(humidityTag, tagPaint, tagMaxW, minTagSize)
                fitTextSize(trendDisplay, trendPaint, tagMaxW, minTagSize)
                val unifiedTagSize = min(tagPaint.textSize, trendPaint.textSize)
                tagPaint.textSize = unifiedTagSize
                trendPaint.textSize = unifiedTagSize

                val humTagText = ellipsizeToWidth(humidityTag, tagPaint, tagMaxW)
                val humTagW = tagPaint.measureText(humTagText) + m.u(6f)
                drawFittedText(canvas, info.first, tr.left + cPad, topHeaderY, topLblPaint, (stackW - humTagW).coerceAtLeast(28f), m.sp(10f, 9.5f))
                canvas.drawText(humTagText, tr.right - cPad, topHeaderY, tagPaint)
                drawFittedText(canvas, info.second, tr.left + cPad, humValY, humValPaint, stackW, m.sp(13f, 12f))

                val divPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = theme.divider
                    strokeWidth = m.u(1f).coerceAtLeast(1f)
                }
                canvas.drawLine(tr.left + cPad, divY, tr.right - cPad, divY, divPaint)

                val pressLblY = divY + max(5f, tileH * 0.055f) + topLblPaint.textSize * 0.85f
                val pressValY = tr.bottom - cPad * 0.72f
                val trendText = ellipsizeToWidth(trendDisplay, trendPaint, tagMaxW)
                val trendW = trendPaint.measureText(trendText) + m.u(6f)

                drawFittedText(canvas, pressTitle, tr.left + cPad, pressLblY, topLblPaint, (stackW - trendW).coerceAtLeast(28f), m.sp(10f, 9.5f))
                canvas.drawText(trendText, tr.right - cPad, pressLblY, trendPaint)
                drawFittedText(canvas, "${city.pressureHpa} hPa", tr.left + cPad, pressValY, pressValPaint, stackW, m.sp(13f, 12f))
                return@forEachIndexed
            }

            if (idx == 3) {
                val pressTitle = AppStrings.tr("Pressure", "Ciśnienie")
                val pressVal = "${city.pressureHpa} hPa $pressureArrow"
                val rightLblPaint = Paint(labelPaint).apply { textAlign = Paint.Align.RIGHT }
                fitTextSize(pressTitle, rightLblPaint, availW * 0.48f, m.sp(10f, 9.5f))
                drawFittedText(canvas, info.first, tr.left + pad, labelBaseline, labelPaint, availW * 0.48f, m.sp(10f, 9.5f))
                canvas.drawText(ellipsizeToWidth(pressTitle, rightLblPaint, availW * 0.48f), tr.right - pad, labelBaseline, rightLblPaint)

                val humShortPaint = Paint(valuePaint).apply { textSize = valuePaint.textSize * 0.88f }
                val pressShortPaint = Paint(valuePaint).apply {
                    color = pressureBadgeColor
                    textSize = valuePaint.textSize * 0.72f
                    textAlign = Paint.Align.RIGHT
                }
                val midY = tr.centerY() + humShortPaint.textSize * 0.34f
                drawFittedText(canvas, info.second, tr.left + pad, midY, humShortPaint, availW * 0.44f, m.sp(12f, 11.5f))
                fitTextSize(pressVal, pressShortPaint, availW * 0.54f, m.sp(11f, 10.5f))
                canvas.drawText(ellipsizeToWidth(pressVal, pressShortPaint, availW * 0.54f), tr.right - pad, midY, pressShortPaint)
                drawFittedText(canvas, info.third, tr.left + pad, tr.bottom - pad * 0.62f, detailPaint, availW, m.sp(10f, 9.5f))
                return@forEachIndexed
            }

            val labelMaxW = if (idx == 2 && relativeWind != null) {
                (availW - m.u(28f).coerceIn(22f, 40f)).coerceAtLeast(36f)
            } else {
                availW
            }
            fitTextSize(info.second, valuePaint, availW, valMinSize)
            drawFittedText(canvas, info.first, tr.left + pad, labelBaseline, labelPaint, labelMaxW, m.sp(10.5f, 10f))
            if (idx == 2 && relativeWind != null) {
                val badgeR = (labelPaint.textSize * 0.72f).coerceIn(m.u(10f), m.u(17f))
                val bcx = tr.right - pad - badgeR
                val bcy = tr.top + pad + badgeR * 0.92f
                val arrowColor = when {
                    crosswind != null || (relativeWind.isCrosswind && city.windGustKmh >= 40) -> theme.warnStatus
                    relativeWind.isRelativeToCar -> theme.rainAccent
                    else -> theme.textSecondary
                }
                drawDirectionalArrowBadge(
                    canvas = canvas,
                    cx = bcx,
                    cy = bcy,
                    radius = badgeR,
                    angleDeg = relativeWind.arrowDeg,
                    bgColor = theme.slotBg,
                    arrowColor = arrowColor,
                )
            }
            drawFittedText(canvas, info.second, tr.left + pad, tr.centerY() + valuePaint.textSize * 0.34f, valuePaint, availW, valMinSize)
            drawFittedText(canvas, info.third, tr.left + pad, tr.bottom - pad * 0.92f, detailPaint, availW, m.sp(10.5f, 10f))
        }
    }

    /**
     * Draws a compact circular badge containing a rotated directional navigation arrow
     * (0° = pointing straight up, 90° = right, 180° = down, 270° = left).
     */
    private fun drawDirectionalArrowBadge(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        angleDeg: Float,
        bgColor: Int,
        arrowColor: Int,
    ) {
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor }
        canvas.drawCircle(cx, cy, radius, bgPaint)
        val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = arrowColor }
        canvas.save()
        canvas.rotate(angleDeg, cx, cy)
        val path = Path().apply {
            moveTo(cx, cy - radius * 0.58f)
            lineTo(cx + radius * 0.44f, cy + radius * 0.44f)
            lineTo(cx, cy + radius * 0.20f)
            lineTo(cx - radius * 0.44f, cy + radius * 0.44f)
            close()
        }
        canvas.drawPath(path, arrowPaint)
        canvas.restore()
    }

    private fun drawInDriveSafetyBanner(
        canvas: Canvas,
        safe: RectF,
        alert: com.nikarmo.autoweather.data.InDriveSafetyAlert,
        theme: CarUiTheme,
    ) {
        val m = CarMetrics(safe, dpi)
        val marginX = m.u(12f).coerceIn(8f, 22f)
        val marginTop = m.u(10f).coerceIn(6f, 18f)
        val bannerW = (safe.width() - marginX * 2f).coerceAtMost(m.u(560f).coerceAtLeast(280f))
        val bannerH = m.u(62f).coerceIn(48f, 84f)
        val left = safe.centerX() - bannerW * 0.5f
        val top = safe.top + marginTop
        val rect = RectF(left, top, left + bannerW, top + bannerH)
        val corner = m.u(16f).coerceIn(12f, 24f)

        val accentColor = when {
            alert.severity >= 3 -> Color.parseColor("#EF4444")
            alert.severity == 2 -> Color.parseColor("#F97316")
            else -> Color.parseColor("#F59E0B")
        }
        val bgColor = if (theme.isDark) Color.argb(242, 18, 24, 36) else Color.argb(246, 255, 255, 255)
        val titleColor = if (theme.isDark) Color.WHITE else Color.parseColor("#0F172A")
        val detailColor = if (theme.isDark) Color.parseColor("#CBD5E1") else Color.parseColor("#334155")

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            style = Paint.Style.STROKE
            strokeWidth = m.u(2.2f).coerceIn(1.8f, 3.5f)
        }
        canvas.drawRoundRect(rect, corner, corner, bgPaint)
        canvas.drawRoundRect(rect, corner, corner, borderPaint)

        // Left severity bar
        val barW = m.u(5f).coerceIn(4f, 8f)
        val barRect = RectF(rect.left + m.u(10f), rect.top + m.u(10f), rect.left + m.u(10f) + barW, rect.bottom - m.u(10f))
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
        canvas.drawRoundRect(barRect, barW, barW, barPaint)

        val textX = barRect.right + m.u(10f)
        val availW = (rect.right - textX - m.u(12f)).coerceAtLeast(60f)
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = titleColor
            textSize = m.sp(17f, 14f)
            typeface = semiBoldTypeface
        }
        val detailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = detailColor
            textSize = m.sp(13.5f, 11.5f)
        }
        drawFittedText(canvas, alert.title, textX, rect.top + bannerH * 0.44f, titlePaint, availW, m.sp(13f, 11.5f))
        drawFittedText(canvas, alert.detail, textX, rect.bottom - bannerH * 0.18f, detailPaint, availW, m.sp(11f, 10f))
    }

    private fun drawHourlyTile(
        canvas: Canvas,
        rect: RectF,
        corner: Float,
        city: WeatherCityData,
        units: UnitSystem,
        theme: CarUiTheme,
        m: CarMetrics,
        showAdvisory: Boolean = true,
    ) {
        drawOneUiSurfaceCard(canvas, rect, corner, theme)

        val p = m.u(13f).safeCoerceIn(9f, rect.height() * 0.11f)
        val h = rect.height()
        val left = rect.left + p
        val right = rect.right - p
        val innerW = (right - left).coerceAtLeast(40f)

        val maxSlots = if (innerW < 305f) 4 else 5
        val slots = city.hourly.take(maxSlots)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textPrimary
            textSize = (h * 0.135f).coerceIn(m.sp(16.5f, 15f), m.sp(19.5f, 16.5f))
            typeface = regularTypeface
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textSecondary
            textSize = (h * 0.118f).coerceIn(m.sp(14f, 13f), m.sp(18.5f, 15f))
            textAlign = Paint.Align.RIGHT
        }

        val headerY = rect.top + p + titlePaint.textSize * 0.85f
        val subStr = AppStrings.tr("Temp · Rain %", "Temp. · Deszcz %")
        val subMaxW = (innerW * 0.44f).coerceAtLeast(40f)
        val subW = min(subPaint.measureText(subStr), subMaxW) + m.u(10f)
        drawFittedText(
            canvas,
            AppStrings.tr("Next $maxSlots Hours", "Kolejne $maxSlots godz."),
            left,
            headerY,
            titlePaint,
            (innerW - subW).coerceAtLeast(40f),
            m.sp(15f, 14f),
        )
        drawFittedText(canvas, subStr, right, headerY, subPaint, subMaxW, m.sp(12.5f, 11.5f))

        val count = slots.size.coerceAtLeast(1)
        val slotGap = m.u(6f).coerceIn(4f, 12f)
        val slotW = ((innerW - slotGap * (count - 1)) / count).coerceAtLeast(32f)
        val slotTop = headerY + titlePaint.textSize * 0.28f + m.u(6f).coerceAtLeast(5f)
        val hasImgw = city.imgwWarnings.isNotEmpty()
        val advisoryH = if (showAdvisory) {
            (h * if (hasImgw) 0.255f else 0.225f).safeCoerceIn(m.sp(34f, 28f), m.sp(66f, 48f))
        } else {
            0f
        }
        val slotBottom = (rect.bottom - p * 0.65f - advisoryH).coerceAtLeast(slotTop + 42f)
        val slotH = (slotBottom - slotTop).coerceAtLeast(36f)
        val narrowSlot = slotW < m.u(68f)

        val slotBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.slotBg }
        val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textSecondary
            textSize = (slotH * 0.21f).coerceIn(m.sp(14.5f, 13f), m.sp(18.5f, 15.5f))
            textAlign = Paint.Align.CENTER
        }
        val tempPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textPrimary
            textSize = (slotH * 0.30f).coerceIn(m.sp(19.5f, 17f), m.sp(26.5f, 21f))
            typeface = mediumTypeface
            textAlign = Paint.Align.CENTER
        }
        val chancePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.rainAccent
            textSize = (slotH * 0.21f).coerceIn(m.sp(14.5f, 13f), m.sp(18.5f, 15.5f))
            typeface = regularTypeface
            textAlign = Paint.Align.CENTER
        }

        val innerPadY = (slotH * 0.08f).safeCoerceIn(m.u(6f), m.u(13f))
        val timeY = slotTop + innerPadY + timePaint.textSize * 0.84f
        val chanceY = slotBottom - innerPadY - chancePaint.textSize * 0.08f
        val tempGap = (slotH * 0.055f).coerceAtLeast(m.u(4f))
        val tempY = (chanceY - chancePaint.textSize * 0.92f - tempGap).coerceAtLeast(timeY + tempPaint.textSize * 1.15f)
        val iconBandTop = timeY + timePaint.textSize * 0.16f
        val iconBandBottom = tempY - tempPaint.textSize * 0.78f
        val iconBandH = (iconBandBottom - iconBandTop).coerceAtLeast(16f)
        val glyphSize = min(slotH * 0.29f, min(slotW * 0.54f, iconBandH * 0.84f)).coerceAtLeast(16f)
        val baseGlyphCy = (iconBandTop + iconBandBottom) * 0.5f

        slots.forEachIndexed { idx, slot ->
            val sx = left + idx * (slotW + slotGap)
            val sr = RectF(sx, slotTop, sx + slotW, slotBottom)
            canvas.drawRoundRect(sr, m.u(12f).coerceIn(8f, 20f), m.u(12f).coerceIn(8f, 20f), slotBg)

            val cx = sr.centerX()
            val lbl = compactHourLabel(slot.time, narrowSlot)
            drawFittedText(canvas, lbl, cx, timeY, timePaint, slotW - m.u(6f), m.sp(12f, 11f))

            val glyphYOffset = if (slot.condition == WeatherCondition.CLOUDY) {
                glyphSize * 0.06f
            } else {
                0f
            }
            drawOneUiWeatherGlyph(canvas, cx, baseGlyphCy + glyphYOffset, glyphSize, slot.condition, onLightSurface = !theme.isDark)

            drawFittedText(
                canvas,
                WeatherFormatters.formatTempShort(slot.tempC, units),
                cx,
                tempY,
                tempPaint,
                slotW - m.u(6f),
                m.sp(15f, 13.5f),
            )
            drawFittedText(canvas, "${slot.rainChance}%", cx, chanceY, chancePaint, slotW - m.u(6f), m.sp(12f, 11f))
        }

        if (showAdvisory) {
            val topImgwWarning: ImgwWarning? = city.imgwWarnings.firstOrNull()
            val warnColor = when (topImgwWarning?.level) {
                3 -> if (theme.isDark) Color.parseColor("#FCA5A5") else Color.parseColor("#B91C1C")
                2 -> if (theme.isDark) Color.parseColor("#FDBA74") else Color.parseColor("#C2410C")
                else -> theme.advisoryText
            }
            val advTop = slotBottom + m.u(5f).coerceAtLeast(4f)
            val advBottom = (rect.bottom - p * 0.45f).coerceAtLeast(advTop + m.sp(18f, 16f))
            bentoAdvisoryRect.set(rect.left + p * 0.5f, advTop - m.u(3f), rect.right - p * 0.5f, rect.bottom - p * 0.2f)
            val hourlyBiomet = AppStrings.computeDriverBiometAdvice(city, units)
            val biometDotColor = when (hourlyBiomet.level) {
                2 -> Color.parseColor("#F43F5E")
                1 -> Color.parseColor("#F59E0B")
                else -> Color.parseColor("#10B981")
            }
            val dotR = m.u(3.8f).coerceIn(3f, 5.5f)
            val dotReserve = dotR * 2f + m.u(8f)
            drawAdvisoryBlock(
                canvas = canvas,
                city = city,
                x = left,
                topY = advTop,
                bottomY = advBottom,
                maxWidth = (innerW - dotReserve).coerceAtLeast(40f),
                baseTextSize = (h * 0.122f).coerceIn(m.sp(14.5f, 13f), m.sp(18.5f, 15.5f)),
                minImgwSize = m.sp(10.5f, 10f),
                minRoadSize = m.sp(10f, 9.5f),
                imgwColor = warnColor,
                roadColor = theme.textSecondary,
                advisoryOnlyColor = theme.advisoryText,
            )
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = biometDotColor }
            canvas.drawCircle(left + innerW - dotR, (advTop + advBottom) * 0.5f, dotR, dotPaint)
        }
    }

    /**
     * Full-Screen Samsung One UI Visual 7-Day Rain Outlook
     */
    private fun drawRainOutlookDashboard(
        canvas: Canvas,
        safe: RectF,
        city: WeatherCityData,
        units: UnitSystem,
        theme: CarUiTheme,
    ) {
        canvas.drawColor(theme.bg)

        val m = CarMetrics(safe, dpi)
        val pad = viewPad(m)
        val gap = if (besidePanel) besideSpace(safe) else m.u(7f).safeCoerceIn(5f, 12f)

        val left = safe.left + pad
        val right = safe.right - pad
        val top = viewTop(m, safe, pad)
        val bottom = safe.bottom - pad
        val totalW = (right - left).coerceAtLeast(160f)
        val totalH = (bottom - top).coerceAtLeast(160f)
        val corner = m.u(20f).safeCoerceIn(14f, min(totalW, totalH) * 0.08f)

        val headerBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textPrimary
            textSize = m.sp(19.5f, 16.5f)
            typeface = semiBoldTypeface
        }
        val headerSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textSecondary
            textSize = m.sp(16f, 13.5f)
        }
        val headerBaseline = m.headerBaseline(safe, top, headerBarPaint.textSize)
        if (top - safe.top >= headerBarPaint.textSize * 1.15f) {
            val availHeaderW = (totalW - m.actionStripWidth(safe) - m.u(14f)).coerceAtLeast(110f)
            val title = if (m.isUltraCompact) {
                "${city.name} · ${AppStrings.tr("7-Day", "7 dni")}"
            } else {
                "${city.name} · ${AppStrings.tr("7-Day Outlook", "Prognoza 7-dniowa")}"
            }
            val titleW = min(headerBarPaint.measureText(title), availHeaderW)
            drawFittedText(canvas, title, left + m.u(4f), headerBaseline, headerBarPaint, availHeaderW, m.sp(15f, 13.5f))
            val subAvailW = availHeaderW - titleW - m.u(14f)
            if (subAvailW > m.u(100f)) {
                drawFittedText(
                    canvas,
                    city.routeCorridor,
                    left + m.u(4f) + titleW + m.u(12f),
                    headerBaseline,
                    headerSubPaint,
                    subAvailW,
                    m.sp(12.5f, 11.5f),
                )
            }
        }

        val isUltraWideOutlook = totalW >= 880f && (totalW / totalH) >= 2.20f
        val isWide = totalW >= totalH * 1.12f && totalW >= 540f
        if (isBesideCompact()) {
            drawSevenDayTempCard(canvas, RectF(left, top, right, bottom), corner, city, units, 7, theme, m)
        } else if (isWide) {
            val leftColW = (totalW - gap) * (if (isUltraWideOutlook) 0.52f else 0.58f)
            val rightTopH = (totalH - gap) * 0.56f

            val listRect = RectF(left, top, left + leftColW, bottom)
            val volRect = RectF(listRect.right + gap, top, right, top + rightTopH)
            val highlightsRect = RectF(listRect.right + gap, volRect.bottom + gap, right, bottom)

            drawSevenDayTempCard(canvas, listRect, corner, city, units, 7, theme, m)
            drawRainfallVolumeCard(canvas, volRect, corner, city, units, theme, m)
            drawOutlookHighlightTiles(canvas, highlightsRect, corner, gap * 0.85f, city, units, theme, m)
        } else {
            val topH = (totalH - gap) * 0.40f
            val volRect = RectF(left, top, right, top + topH)
            val listRect = RectF(left, volRect.bottom + gap, right, bottom)
            drawRainfallVolumeCard(canvas, volRect, corner, city, units, theme, m)
            drawSevenDayTempCard(canvas, listRect, corner, city, units, if (besidePanel) 7 else 5, theme, m)
        }
    }

    private fun drawSevenDayTempCard(
        canvas: Canvas,
        rect: RectF,
        corner: Float,
        city: WeatherCityData,
        units: UnitSystem,
        maxRows: Int,
        theme: CarUiTheme,
        m: CarMetrics,
    ) {
        drawOneUiSurfaceCard(canvas, rect, corner, theme)

        val p = m.u(12f).safeCoerceIn(8f, rect.height() * 0.06f)
        val left = rect.left + p
        val right = rect.right - p
        val w = (right - left).coerceAtLeast(100f)

        val days = city.daily.take(maxRows)
        if (days.isEmpty()) return

        val weekLow = days.minOf { it.lowC }
        val weekHigh = days.maxOf { it.highC }
        val weekSpan = (weekHigh - weekLow).coerceAtLeast(1).toFloat()

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textPrimary
            textSize = (rect.height() * 0.062f).coerceIn(m.sp(16.5f, 15f), m.sp(19.5f, 16.5f))
            typeface = semiBoldTypeface
        }
        val rangeMetaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textSecondary
            textSize = (rect.height() * 0.049f).coerceIn(m.sp(14f, 13f), m.sp(18f, 14.5f))
            textAlign = Paint.Align.RIGHT
        }

        val headerY = rect.top + p + titlePaint.textSize * 0.86f
        val rangeText = "${WeatherFormatters.formatTempShort(weekLow, units)} – ${WeatherFormatters.formatTempShort(weekHigh, units)}"
        val rangeW = min(rangeMetaPaint.measureText(rangeText), w * 0.36f)
        drawFittedText(canvas, AppStrings.tr("Daily Forecast", "Prognoza dzienna"), left, headerY, titlePaint, (w - rangeW - m.u(8f)).coerceAtLeast(60f), m.sp(14.5f, 13.5f))
        drawFittedText(canvas, rangeText, right, headerY, rangeMetaPaint, rangeW + m.u(4f), m.sp(12.5f, 11.5f))

        val rowsTop = headerY + m.u(8f)
        val rowsBottom = rect.bottom - p * 0.65f
        val rowH = ((rowsBottom - rowsTop) / days.size).coerceAtLeast(24f)
        val showDateSecondLine = rowH >= m.u(46f).coerceAtLeast(42f)

        val dayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textPrimary
            textSize = (rowH * (if (showDateSecondLine) 0.42f else 0.52f)).coerceIn(m.sp(15.5f, 14.5f), m.sp(21f, 17.5f))
            typeface = mediumTypeface
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textSecondary
            textSize = (rowH * 0.32f).coerceIn(m.sp(13f, 12f), m.sp(16.5f, 13.5f))
        }
        val rainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.rainAccent
            textSize = (rowH * 0.44f).coerceIn(m.sp(14.5f, 13.5f), m.sp(19f, 15.5f))
            typeface = regularTypeface
            textAlign = Paint.Align.RIGHT
        }
        val lowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textSecondary
            textSize = (rowH * 0.45f).coerceIn(m.sp(15f, 14f), m.sp(19.5f, 16f))
            textAlign = Paint.Align.RIGHT
        }
        val highPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textPrimary
            textSize = (rowH * 0.47f).coerceIn(m.sp(15.5f, 14.5f), m.sp(20.5f, 17f))
            typeface = mediumTypeface
            textAlign = Paint.Align.RIGHT
        }
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.divider
            strokeWidth = 1f
        }
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.trackBg
        }

        val glyphSize = (rowH * 0.64f).safeCoerceIn(18f, m.u(30f))
        val highColW = highPaint.measureText("-20°") + m.u(4f)
        val lowColW = lowPaint.measureText("-20°") + m.u(4f)
        val rainColW = rainPaint.measureText("100%") + m.u(4f)
        val dayColW = (w * 0.24f).safeCoerceIn(m.u(62f), m.u(124f))
        val iconColX = left + dayColW + glyphSize * 0.55f
        val rainColRight = iconColX + glyphSize * 0.55f + rainColW + m.u(4f)
        val lowColRight = rainColRight + m.u(8f) + lowColW
        val barLeft = lowColRight + m.u(7f)
        val highColRight = right
        val barRight = (highColRight - highColW - m.u(6f)).coerceAtLeast(barLeft + m.u(26f))
        val barTrackW = (barRight - barLeft).coerceAtLeast(20f)
        val barH = m.u(7f).safeCoerceIn(5f, rowH * 0.24f)

        days.forEachIndexed { idx, day ->
            val ry = rowsTop + idx * rowH
            val cy = ry + rowH * 0.5f

            if (idx > 0) {
                canvas.drawLine(left, ry, right, ry, dividerPaint)
            }

            val locDay = AppStrings.localizeDayName(day.day)
            if (showDateSecondLine) {
                drawFittedText(canvas, locDay, left, cy - m.u(1.5f), dayPaint, dayColW, m.sp(11f, 10.5f))
                drawFittedText(canvas, day.date, left, cy + subPaint.textSize * 1.08f, subPaint, dayColW, m.sp(9.5f, 9.5f))
            } else {
                val shortDay = if (day.day == "Today" || locDay == "Dziś") locDay else locDay.take(3)
                drawFittedText(canvas, shortDay, left, cy + dayPaint.textSize * 0.35f, dayPaint, dayColW, m.sp(11f, 10.5f))
            }

            drawOneUiWeatherGlyph(canvas, iconColX, cy, glyphSize, day.condition, onLightSurface = !theme.isDark)

            rainPaint.color = if (day.rainChance >= 60) theme.rainAccent else theme.rainMuted
            canvas.drawText("${day.rainChance}%", rainColRight, cy + rainPaint.textSize * 0.35f, rainPaint)

            canvas.drawText(
                WeatherFormatters.formatTempShort(day.lowC, units),
                lowColRight,
                cy + lowPaint.textSize * 0.35f,
                lowPaint,
            )

            val trackRect = RectF(barLeft, cy - barH * 0.5f, barRight, cy + barH * 0.5f)
            canvas.drawRoundRect(trackRect, barH * 0.5f, barH * 0.5f, trackPaint)

            val segStart = barLeft + ((day.lowC - weekLow) / weekSpan) * barTrackW
            val segEnd = max(segStart + barTrackW * 0.14f, barLeft + ((day.highC - weekLow) / weekSpan) * barTrackW)
                .coerceAtMost(barRight)
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    barLeft,
                    cy,
                    barRight.coerceAtLeast(barLeft + 1f),
                    cy,
                    intArrayOf(
                        Color.parseColor("#38BDF8"),
                        Color.parseColor("#2563EB"),
                        Color.parseColor("#F59E0B"),
                    ),
                    floatArrayOf(0f, 0.52f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRoundRect(
                RectF(segStart, cy - barH * 0.5f, segEnd, cy + barH * 0.5f),
                barH * 0.5f,
                barH * 0.5f,
                fillPaint,
            )

            canvas.drawText(
                WeatherFormatters.formatTempShort(day.highC, units),
                highColRight,
                cy + highPaint.textSize * 0.35f,
                highPaint,
            )
        }
    }

    private fun drawRainfallVolumeCard(
        canvas: Canvas,
        rect: RectF,
        corner: Float,
        city: WeatherCityData,
        units: UnitSystem,
        theme: CarUiTheme,
        m: CarMetrics,
    ) {
        drawOneUiSurfaceCard(canvas, rect, corner, theme)

        val p = m.u(12f).safeCoerceIn(8f, rect.height() * 0.10f)
        val h = rect.height()
        val left = rect.left + p
        val right = rect.right - p
        val innerW = (right - left).coerceAtLeast(80f)
        val days = city.daily.take(7)
        if (days.isEmpty()) return

        val totalRainMm = days.sumOf { it.rainTotalMm }
        val maxRainMm = max(12.0, days.maxOf { it.rainTotalMm })

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textPrimary
            textSize = (h * 0.12f).coerceIn(m.sp(16.5f, 15f), m.sp(19.5f, 16.5f))
            typeface = semiBoldTypeface
        }
        val totalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.rainAccent
            textSize = (h * 0.106f).coerceIn(m.sp(14f, 13f), m.sp(18.5f, 15.5f))
            typeface = mediumTypeface
            textAlign = Paint.Align.RIGHT
        }
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textSecondary
            textSize = (h * 0.10f).coerceIn(m.sp(13.5f, 12.5f), m.sp(17f, 14f))
        }

        val headerY = rect.top + p + titlePaint.textSize * 0.86f
        val totalText = "${AppStrings.tr("Total", "Razem")} ${WeatherFormatters.formatRainTotal(totalRainMm, units)}"
        val totalTextW = min(totalPaint.measureText(totalText), innerW * 0.42f)
        drawFittedText(canvas, AppStrings.tr("Rain each day", "Ile spadnie każdego dnia"), left, headerY, titlePaint, (innerW - totalTextW - m.u(8f)).coerceAtLeast(50f), m.sp(14f, 13f))
        drawFittedText(canvas, totalText, right, headerY, totalPaint, totalTextW + m.u(4f), m.sp(12.5f, 11.5f))

        val valSize = (h * 0.096f).coerceIn(m.sp(13f, 12f), m.sp(16.5f, 13.5f))
        // Room for the amount above the tallest bar, clear of the header
        val chartTop = headerY + titlePaint.textSize * 0.3f + valSize + m.u(8f).coerceAtLeast(6f)
        val chartBottom = (rect.bottom - p - metaPaint.textSize * 1.45f).coerceAtLeast(chartTop + 22f)
        val chartH = (chartBottom - chartTop).coerceAtLeast(20f)

        val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.guideLine
            strokeWidth = 1f
            pathEffect = DashPathEffect(floatArrayOf(4f, 4f), 0f)
        }
        canvas.drawLine(left, chartTop + chartH * 0.25f, right, chartTop + chartH * 0.25f, guidePaint)
        canvas.drawLine(left, chartTop + chartH * 0.65f, right, chartTop + chartH * 0.65f, guidePaint)

        val barGap = m.u(6f).coerceIn(4f, 14f)
        val barW = ((innerW - barGap * (days.size - 1)) / days.size).coerceAtLeast(8f)
        val barR = m.u(6f).coerceAtMost(barW * 0.42f)
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textDetail
            textSize = valSize
            typeface = regularTypeface
            textAlign = Paint.Align.CENTER
        }
        val dayLblPaint = Paint(metaPaint).apply { textAlign = Paint.Align.CENTER }

        days.forEachIndexed { idx, day ->
            val frac = if (day.rainTotalMm < 0.2) 0.09f else (day.rainTotalMm / maxRainMm).toFloat().coerceIn(0.18f, 1f)
            val bh = chartH * frac
            val bx = left + idx * (barW + barGap)
            barPaint.color = when {
                day.rainTotalMm >= 18.0 -> Color.parseColor("#F59E0B")
                day.rainTotalMm >= 8.0 -> Color.parseColor("#2563EB")
                day.rainTotalMm >= 0.3 -> Color.parseColor("#38BDF8")
                else -> theme.dryBar
            }
            val barTop = chartBottom - bh
            canvas.drawRoundRect(RectF(bx, barTop, bx + barW, chartBottom), barR, barR, barPaint)

            val amount = WeatherFormatters.formatRainBar(day.rainTotalMm, units)
            if (amount.isNotEmpty()) {
                drawFittedText(canvas, amount, bx + barW * 0.5f, barTop - m.u(4f).coerceAtLeast(3f), valPaint, barW + barGap * 0.8f, 9.5f)
            }

            val locDay = AppStrings.localizeDayName(day.day)
            val shortDay = if (day.day == "Today") AppStrings.tr("Tod", "Dziś") else locDay.take(3)
            drawFittedText(canvas, shortDay, bx + barW * 0.5f, rect.bottom - p * 0.6f, dayLblPaint, barW + barGap * 0.8f, 9.5f)
        }
    }

    private fun drawOutlookHighlightTiles(
        canvas: Canvas,
        rect: RectF,
        corner: Float,
        gap: Float,
        city: WeatherCityData,
        units: UnitSystem,
        theme: CarUiTheme,
        m: CarMetrics,
    ) {
        val days = city.daily
        if (days.isEmpty()) return

        val wettest = days.maxByOrNull { it.rainTotalMm } ?: days.first()
        val driest = days.minByOrNull { it.rainChance * 100 + (it.rainTotalMm * 10).toInt() } ?: days.last()

        val tileW = ((rect.width() - gap) * 0.5f).coerceAtLeast(60f)
        val leftTile = RectF(rect.left, rect.top, rect.left + tileW, rect.bottom)
        val rightTile = RectF(leftTile.right + gap, rect.top, rect.right, rect.bottom)
        val subCorner = (corner * 0.88f).safeCoerceIn(12f, min(tileW, rect.height()) * 0.25f)

        val wetBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                leftTile.left,
                leftTile.top,
                leftTile.right.coerceAtLeast(leftTile.left + 1f),
                leftTile.bottom.coerceAtLeast(leftTile.top + 1f),
                intArrayOf(
                    Color.parseColor(if (theme.isDark) "#1B3B6F" else "#1E56A0"),
                    Color.parseColor(if (theme.isDark) "#13274A" else "#163E75"),
                ),
                null,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(leftTile, subCorner, subCorner, wetBg)

        drawOneUiSurfaceCard(canvas, rightTile, subCorner, theme)

        val pad = m.u(10f).safeCoerceIn(7f, rect.height() * 0.13f)
        val innerW = (tileW - pad * 2f).coerceAtLeast(40f)
        val wetLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#BFDBFE")
            textSize = (rect.height() * 0.18f).coerceIn(m.sp(14f, 13f), m.sp(18f, 15f))
            typeface = regularTypeface
        }
        val wetBigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = (rect.height() * 0.305f).coerceIn(m.sp(20f, 17.5f), m.sp(30f, 23.5f))
            typeface = mediumTypeface
        }
        val wetDetailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E0F2FE")
            textSize = (rect.height() * 0.168f).coerceIn(m.sp(13.5f, 12.5f), m.sp(17f, 14f))
        }
        val dryLabelPaint = Paint(wetLabelPaint).apply { color = theme.dryStatus }
        val dryBigPaint = Paint(wetBigPaint).apply { color = theme.textPrimary }
        val dryDetailPaint = Paint(wetDetailPaint).apply { color = theme.textDetail }

        val wetLocDay = AppStrings.localizeDayName(wettest.day)
        val dryLocDay = AppStrings.localizeDayName(driest.day)
        val wetShortDay = if (wettest.day == "Today" || wetLocDay == "Dziś") wetLocDay else wetLocDay.take(3)
        val dryShortDay = if (driest.day == "Today" || dryLocDay == "Dziś") dryLocDay else dryLocDay.take(3)

        drawFittedText(canvas, AppStrings.tr("Wettest Day", "Najbardziej deszczowo"), leftTile.left + pad, leftTile.top + pad + wetLabelPaint.textSize * 0.85f, wetLabelPaint, innerW, m.sp(10f, 10f))
        drawFittedText(
            canvas,
            "$wetShortDay · ${WeatherFormatters.formatRainTotal(wettest.rainTotalMm, units)}",
            leftTile.left + pad,
            leftTile.centerY() + wetBigPaint.textSize * 0.28f,
            wetBigPaint,
            innerW,
            m.sp(12.5f, 12f),
        )
        drawFittedText(canvas, "${wettest.rainChance}% · ${AppStrings.localizeRainWindow(wettest.rainWindow)}", leftTile.left + pad, leftTile.bottom - pad * 0.92f, wetDetailPaint, innerW, m.sp(10f, 10f))

        drawFittedText(canvas, AppStrings.tr("Best Dry Day", "Najbardziej sucho"), rightTile.left + pad, rightTile.top + pad + dryLabelPaint.textSize * 0.85f, dryLabelPaint, innerW, m.sp(10f, 10f))
        drawFittedText(
            canvas,
            "$dryShortDay · ${driest.rainChance}%",
            rightTile.left + pad,
            rightTile.centerY() + dryBigPaint.textSize * 0.28f,
            dryBigPaint,
            innerW,
            m.sp(12.5f, 12f),
        )
        drawFittedText(
            canvas,
            "${AppStrings.conditionLabel(driest.condition, driest.conditionLabel)} · ${AppStrings.localizeRainWindow(driest.rainWindow)}",
            rightTile.left + pad,
            rightTile.bottom - pad * 0.92f,
            dryDetailPaint,
            innerW,
            m.sp(10f, 10f),
        )
    }

    /**
     * Dedicated Visual Rain-Only Tab for the Chosen Day
     */
    private fun drawDayRainDashboard(
        canvas: Canvas,
        safe: RectF,
        city: WeatherCityData,
        units: UnitSystem,
        dayIndex: Int,
        theme: CarUiTheme,
    ) {
        canvas.drawColor(theme.bg)

        val days = city.daily
        if (days.isEmpty()) return
        val safeIdx = dayIndex.coerceIn(0, days.lastIndex)
        val day = days[safeIdx]
        val timeline = MockWeatherRepository.buildDayRainTimeline(day)
        if (timeline.isEmpty()) return

        val m = CarMetrics(safe, dpi)
        val pad = viewPad(m)
        val gap = if (besidePanel) besideSpace(safe) else m.u(7f).safeCoerceIn(5f, 12f)

        val left = safe.left + pad
        val right = safe.right - pad
        val top = viewTop(m, safe, pad)
        val bottom = safe.bottom - pad
        val totalW = (right - left).coerceAtLeast(160f)
        val totalH = (bottom - top).coerceAtLeast(160f)
        val corner = m.u(20f).safeCoerceIn(14f, min(totalW, totalH) * 0.08f)

        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textPrimary
            textSize = m.sp(19.5f, 16.5f)
            typeface = semiBoldTypeface
        }
        val headerSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.rainAccent
            textSize = m.sp(16.5f, 14f)
            typeface = regularTypeface
        }
        val headerBaseline = m.headerBaseline(safe, top, headerPaint.textSize)
        if (top - safe.top >= headerPaint.textSize * 1.15f) {
            val availHeaderW = (totalW - m.actionStripWidth(safe) - m.u(14f)).coerceAtLeast(110f)
            val locDayName = AppStrings.localizeDayName(day.day)
            val rainTag = AppStrings.tr("Rain", "Deszcz")
            val title = if (m.isUltraCompact) {
                "${city.name} · $locDayName $rainTag"
            } else {
                "${city.name} · $locDayName (${day.date}) · $rainTag"
            }
            val titleW = min(headerPaint.measureText(title), availHeaderW)
            drawFittedText(canvas, title, left + m.u(4f), headerBaseline, headerPaint, availHeaderW, m.sp(15.5f, 14f))
            val subAvailW = availHeaderW - titleW - m.u(14f)
            if (subAvailW > m.u(84f)) {
                drawFittedText(
                    canvas,
                    "${AppStrings.tr("Day", "Dzień")} ${safeIdx + 1}/${days.size}",
                    left + m.u(4f) + titleW + m.u(10f),
                    headerBaseline,
                    headerSubPaint,
                    subAvailW,
                    m.sp(13f, 12f),
                )
            }
        }

        // 1) 7-Day Selector Strip
        val stripH = if (besidePanel) besideTabHeight(safe) else m.u(60f).safeCoerceIn(46f, totalH * 0.175f)
        val stripRect = RectF(left, top, right, top + stripH)
        val chipGap = m.u(6f).coerceIn(4f, 14f)
        val chipCount = days.size.coerceAtLeast(1)
        val chipW = ((stripRect.width() - chipGap * (chipCount - 1)) / chipCount).coerceAtLeast(32f)
        val chipR = m.u(12f).safeCoerceIn(9f, stripH * 0.34f)

        val chipLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = (stripH * 0.445f).coerceIn(m.sp(15f, 13.5f), m.sp(19.5f, 16.5f))
            typeface = mediumTypeface
            textAlign = Paint.Align.CENTER
        }
        val chipRainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = (stripH * 0.35f).coerceIn(m.sp(13f, 12f), m.sp(16.5f, 14f))
            typeface = regularTypeface
            textAlign = Paint.Align.CENTER
        }

        days.forEachIndexed { idx, d ->
            val cx = stripRect.left + idx * (chipW + chipGap)
            val cr = RectF(cx, stripRect.top, cx + chipW, stripRect.bottom)
            val isSelected = idx == safeIdx
            val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isSelected) Color.parseColor("#2563EB") else theme.cardBg
            }
            canvas.drawRoundRect(cr, chipR, chipR, bg)
            if (!isSelected) {
                val brd = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = theme.cardStroke
                    style = Paint.Style.STROKE
                    strokeWidth = 1f
                }
                canvas.drawRoundRect(cr, chipR, chipR, brd)
            }

            chipLabelPaint.color = if (isSelected) Color.WHITE else theme.textPrimary
            chipRainPaint.color = if (isSelected) Color.parseColor("#DBEAFE") else if (d.rainChance >= 50) theme.rainAccent else theme.rainMuted
            val locD = AppStrings.localizeDayName(d.day)
            val shortName = if (d.day == "Today" || locD == "Dziś") {
                if (chipW < 62f) AppStrings.tr("Tod", "Dziś") else locD
            } else {
                locD.take(3)
            }
            drawFittedText(canvas, shortName, cr.centerX(), cr.top + stripH * 0.45f, chipLabelPaint, chipW - 6f, 10f)
            drawFittedText(canvas, "${d.rainChance}%", cr.centerX(), cr.bottom - stripH * 0.15f, chipRainPaint, chipW - 6f, 9.5f)
        }

        // 2) Main Hourly Rain Bar Chart Card (side-by-side with 2x2 metrics on 1280x480 ultrawide)
        val remainTop = stripRect.bottom + gap
        val remainH = (bottom - remainTop).coerceAtLeast(120f)
        val compact = isBesideCompact()
        val isSideBySide = !compact && totalW >= 880f && (totalW / totalH) >= 2.20f
        val isWideTiles = !isSideBySide && totalW >= 540f && totalW >= totalH * 1.10f
        val chartRect: RectF
        val metricsRect: RectF
        if (isSideBySide) {
            val chartW = (totalW - gap) * 0.65f
            chartRect = RectF(left, remainTop, left + chartW, bottom)
            metricsRect = RectF(chartRect.right + gap, remainTop, right, bottom)
        } else {
            val chartCardH = if (compact) bottom - remainTop else (remainH - gap) * (if (isWideTiles) 0.61f else 0.54f)
            chartRect = RectF(left, remainTop, right, remainTop + chartCardH)
            metricsRect = RectF(left, chartRect.bottom + gap, right, bottom)
        }

        drawOneUiSurfaceCard(canvas, chartRect, corner, theme)

        val p = m.u(12f).safeCoerceIn(8f, chartRect.height() * 0.09f)
        val cLeft = chartRect.left + p
        val cRight = chartRect.right - p
        val chartInnerW = (cRight - cLeft).coerceAtLeast(100f)
        val peakSlot = timeline.maxByOrNull { it.mmPerHour }
        val peakRate = peakSlot?.mmPerHour ?: 0.0
        val maxScale = if (peakRate >= 0.15) max(2.5, peakRate * 1.25) else 6.0

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textPrimary
            textSize = (chartRect.height() * 0.112f).coerceIn(m.sp(16.5f, 15f), m.sp(19.5f, 16.5f))
            typeface = semiBoldTypeface
        }
        val peakPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.rainAccent
            textSize = (chartRect.height() * 0.102f).coerceIn(m.sp(15f, 13.5f), m.sp(19.5f, 16f))
            typeface = mediumTypeface
            textAlign = Paint.Align.RIGHT
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textSecondary
            textSize = (chartRect.height() * 0.088f).coerceIn(m.sp(13.5f, 12.5f), m.sp(17f, 14f))
        }

        val headerY = chartRect.top + p + titlePaint.textSize * 0.85f
        val dayCond = AppStrings.conditionLabel(day.condition, day.conditionLabel)
        val dayWindow = AppStrings.localizeRainWindow(day.rainWindow)
        val rainHeadline = if (day.rainTotalMm < 0.1 && day.rainChance <= 20) {
            if (compact) AppStrings.tr("No rain", "Bez deszczu") else AppStrings.tr("No Significant Rain Expected", "Brak istotnych opadów deszczu")
        } else {
            if (compact) dayWindow else "$dayCond · $dayWindow"
        }
        // Without the tiles below, the chart's header is the only place for the daily total
        val peakText = if (compact) {
            "${AppStrings.tr("Expected", "Spadnie")} ${WeatherFormatters.formatRainTotal(day.rainTotalMm, units)}"
        } else "${AppStrings.tr("Peak", "Maks.")} ${WeatherFormatters.formatRainRate(peakRate, units)} · ${WeatherFormatters.formatRainTotal(day.rainTotalMm, units)}"
        val peakTextW = min(peakPaint.measureText(peakText), chartInnerW * 0.44f)
        drawFittedText(canvas, rainHeadline, cLeft, headerY, titlePaint, (chartInnerW - peakTextW - m.u(10f)).coerceAtLeast(60f), m.sp(15f, 14f))
        drawFittedText(canvas, peakText, cRight, headerY, peakPaint, peakTextW + m.u(4f), m.sp(13f, 12f))

        val subY = headerY + subPaint.textSize * 1.24f
        val showChartSub = chartRect.height() >= m.u(175f)
        if (showChartSub) {
            drawFittedText(canvas, AppStrings.tr("24-hour rain intensity & probability · 3-hour blocks", "Natężenie i szansa opadów (24h) · co 3 godz."), cLeft, subY, subPaint, chartInnerW, m.sp(12f, 11.5f))
        }

        val barsTop = (if (showChartSub) subY else headerY) + m.u(21f).coerceAtLeast(17f)
        val axisBlockH = subPaint.textSize * 2.55f
        val barsBottom = (chartRect.bottom - p - axisBlockH).coerceAtLeast(barsTop + 22f)
        val barsH = (barsBottom - barsTop).coerceAtLeast(20f)

        val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.guideLine
            strokeWidth = 1f
            pathEffect = DashPathEffect(floatArrayOf(4f, 4f), 0f)
        }
        canvas.drawLine(cLeft, barsTop + barsH * 0.22f, cRight, barsTop + barsH * 0.22f, guidePaint)
        canvas.drawLine(cLeft, barsTop + barsH * 0.62f, cRight, barsTop + barsH * 0.62f, guidePaint)

        val barGap = m.u(8f).coerceIn(5f, 18f)
        val count = timeline.size.coerceAtLeast(1)
        val barW = ((chartInnerW - barGap * (count - 1)) / count).coerceAtLeast(12f)
        val barR = m.u(7f).coerceAtMost(barW * 0.35f)
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val rateTopPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textPrimary
            textSize = (chartRect.height() * 0.090f).coerceIn(m.sp(13.5f, 12.5f), m.sp(17.5f, 14.5f))
            typeface = regularTypeface
            textAlign = Paint.Align.CENTER
        }
        val timeAxisPaint = Paint(subPaint).apply { textAlign = Paint.Align.CENTER }
        val chanceAxisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = (chartRect.height() * 0.088f).coerceIn(m.sp(13.5f, 12.5f), m.sp(17f, 14f))
            typeface = regularTypeface
            textAlign = Paint.Align.CENTER
        }

        val narrowBars = barW < m.u(58f)
        timeline.forEachIndexed { idx, slot ->
            val frac = if (slot.mmPerHour < 0.1) 0.08f else (slot.mmPerHour / maxScale).toFloat().coerceIn(0.18f, 1f)
            val bh = barsH * frac
            val bx = cLeft + idx * (barW + barGap)
            val barTop = barsBottom - bh

            barPaint.color = when {
                slot.mmPerHour >= 4.5 -> Color.parseColor("#F59E0B")
                slot.mmPerHour >= 1.8 -> Color.parseColor("#2563EB")
                slot.mmPerHour >= 0.1 -> Color.parseColor("#38BDF8")
                else -> theme.dryBar
            }
            canvas.drawRoundRect(RectF(bx, barTop, bx + barW, barsBottom), barR, barR, barPaint)

            if (slot.mmPerHour >= 0.15) {
                val shortRate = if (units == UnitSystem.IMPERIAL) {
                    String.format("%.2f", slot.mmPerHour / 25.4)
                } else {
                    String.format("%.1f", slot.mmPerHour)
                }
                canvas.drawText(shortRate, bx + barW * 0.5f, barTop - m.u(4f).coerceAtLeast(3f), rateTopPaint)
            }

            val axisLbl = compactHourLabel(slot.hourLabel, narrowBars)
            drawFittedText(canvas, axisLbl, bx + barW * 0.5f, barsBottom + subPaint.textSize * 1.15f, timeAxisPaint, barW + barGap * 0.7f, 9.5f)
            chanceAxisPaint.color = if (slot.rainChance >= 50) theme.rainAccent else theme.rainMuted
            drawFittedText(canvas, "${slot.rainChance}%", bx + barW * 0.5f, barsBottom + subPaint.textSize * 2.28f, chanceAxisPaint, barW + barGap * 0.7f, 9.5f)
        }

        // 3) Bottom 4 Dedicated Rain Metric Tiles
        val cols = if (isWideTiles) 4 else 2
        val rows = if (isWideTiles) 1 else 2
        val mGap = gap * 0.85f
        if (compact) return
        val tileW = ((metricsRect.width() - mGap * (cols - 1)) / cols).coerceAtLeast(60f)
        val tileH = ((metricsRect.height() - mGap * (rows - 1)) / rows).coerceAtLeast(48f)
        val subCorner = (corner * 0.85f).safeCoerceIn(12f, min(tileW, tileH) * 0.28f)

        val roadStatus = when {
            day.condition == WeatherCondition.SLEET -> AppStrings.tr("Sleet & Slush", "Śnieg z deszczem")
            day.condition == WeatherCondition.SNOW -> AppStrings.tr("Snowy Roads", "Zaśnieżona droga")
            day.lowC <= 0 && day.rainTotalMm >= 0.3 -> AppStrings.tr("Icy Risk", "Ryzyko oblodzenia")
            day.rainTotalMm >= 20.0 -> AppStrings.tr("Standing Water", "Kałuże na jezdni")
            day.rainTotalMm >= 4.0 -> AppStrings.tr("Wet Roads", "Mokra nawierzchnia")
            day.rainTotalMm >= 0.3 -> AppStrings.tr("Damp Roads", "Wilgotna droga")
            day.condition == WeatherCondition.FOG -> AppStrings.tr("Fog · Low Vis.", "Mgła · słaba wid.")
            else -> AppStrings.tr("Dry Roads", "Sucha droga")
        }
        val dayGlassRisk = when {
            day.lowC <= 1 && (day.rainChance >= 50 || day.condition == WeatherCondition.FOG) ->
                AppStrings.tr("Windshield frost risk", "Ryzyko szronu szyb")
            day.rainChance >= 60 || day.condition == WeatherCondition.FOG ->
                AppStrings.tr("Fogging risk", "Parowanie szyb")
            day.rainChance >= 35 && day.highC <= 14 ->
                AppStrings.tr("Mild fogging", "Możliwe parowanie")
            else -> AppStrings.tr("Clear glass", "Szyby czyste")
        }
        val peakHourText = if (peakRate >= 0.15 && peakSlot != null) {
            AppStrings.tr("Peak at ${peakSlot.hourLabel}", "Szczyt o ${peakSlot.hourLabel}")
        } else {
            AppStrings.tr("Clear all day", "Pogodnie cały dzień")
        }
        val probDesc = when {
            day.rainChance >= 75 -> AppStrings.tr("High rain risk", "Wysokie ryzyko")
            day.rainChance >= 40 -> AppStrings.tr("Scattered showers", "Przelotne opady")
            else -> AppStrings.tr("Low rain risk", "Niskie ryzyko")
        }

        val displayWindow = dayWindow.replace(" – ", "–").replace(" - ", "–")
        val roadTileAccent = when {
            day.condition == WeatherCondition.SLEET || day.condition == WeatherCondition.SNOW || (day.lowC <= 0 && day.rainTotalMm >= 0.3) || day.rainTotalMm >= 20.0 -> theme.warnStatus
            day.rainTotalMm >= 0.3 || day.condition == WeatherCondition.FOG -> theme.rainAccent
            else -> theme.dryStatus
        }

        val tiles = listOf(
            Triple(
                AppStrings.tr("Expected rain", "Ile spadnie"),
                WeatherFormatters.formatRainTotal(day.rainTotalMm, units),
                AppStrings.rainAmountWord(day.rainTotalMm),
            ) to Color.WHITE,
            Triple(AppStrings.tr("Rain Chance", "Szansa opadów"), "${day.rainChance}%", probDesc) to theme.rainAccent,
            Triple(AppStrings.tr("Rain Window", "Godziny opadów"), displayWindow, peakHourText) to theme.textPrimary,
            Triple(AppStrings.tr("Road Surface", "Nawierzchnia"), roadStatus, dayGlassRisk) to roadTileAccent,
        )

        tiles.forEachIndexed { idx, (info, valColor) ->
            val col = idx % cols
            val row = idx / cols
            val tx = metricsRect.left + col * (tileW + mGap)
            val ty = metricsRect.top + row * (tileH + mGap)
            val tr = RectF(tx, ty, tx + tileW, ty + tileH)

            if (idx == 0) {
                val heroBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        tr.left,
                        tr.top,
                        tr.right.coerceAtLeast(tr.left + 1f),
                        tr.bottom.coerceAtLeast(tr.top + 1f),
                        intArrayOf(
                            Color.parseColor(if (theme.isDark) "#1B3B6F" else "#1E56A0"),
                            Color.parseColor(if (theme.isDark) "#122444" else "#163E75"),
                        ),
                        null,
                        Shader.TileMode.CLAMP,
                    )
                }
                canvas.drawRoundRect(tr, subCorner, subCorner, heroBg)
            } else {
                drawOneUiSurfaceCard(canvas, tr, subCorner, theme)
            }

            val tp = m.u(9f).safeCoerceIn(6f, min(tileW, tileH) * 0.10f)
            val innerW = (tileW - tp * 2f).coerceAtLeast(40f)
            val lblPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (idx == 0) Color.parseColor("#BFDBFE") else theme.textSecondary
                textSize = (tileH * 0.205f).coerceIn(m.sp(14f, 13f), m.sp(19f, 15.5f))
                typeface = regularTypeface
            }
            val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = valColor
                textSize = (tileH * 0.365f).coerceIn(m.sp(21.5f, 18f), m.sp(33.5f, 26f))
                typeface = mediumTypeface
            }
            val detPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (idx == 0) Color.parseColor("#E0F2FE") else theme.textDetail
                textSize = (tileH * 0.188f).coerceIn(m.sp(13.5f, 12.5f), m.sp(17.5f, 14.5f))
            }

            val valMinSize = m.sp(10f, 9.5f)
            fitTextSize(info.second, valPaint, innerW, valMinSize)

            drawFittedText(canvas, info.first, tr.left + tp, tr.top + tp + lblPaint.textSize * 0.85f, lblPaint, innerW, m.sp(9.5f, 9f))
            drawFittedText(canvas, info.second, tr.left + tp, tr.centerY() + valPaint.textSize * 0.34f, valPaint, innerW, valMinSize)
            drawFittedText(canvas, info.third, tr.left + tp, tr.bottom - tp * 0.95f, detPaint, innerW, m.sp(9.5f, 9f))
        }
    }

    /**
     * Dedicated Visual Temperature-Only Tab for the Chosen Day
     */
    private fun drawDayTempDashboard(
        canvas: Canvas,
        safe: RectF,
        city: WeatherCityData,
        units: UnitSystem,
        dayIndex: Int,
        theme: CarUiTheme,
    ) {
        canvas.drawColor(theme.bg)

        val days = city.daily
        if (days.isEmpty()) return
        val safeIdx = dayIndex.coerceIn(0, days.lastIndex)
        val day = days[safeIdx]
        val timeline = MockWeatherRepository.buildDayTempTimeline(day)
        if (timeline.isEmpty()) return

        val m = CarMetrics(safe, dpi)
        val pad = viewPad(m)
        val gap = if (besidePanel) besideSpace(safe) else m.u(7f).safeCoerceIn(5f, 12f)

        val left = safe.left + pad
        val right = safe.right - pad
        val top = viewTop(m, safe, pad)
        val bottom = safe.bottom - pad
        val totalW = (right - left).coerceAtLeast(160f)
        val totalH = (bottom - top).coerceAtLeast(160f)
        val corner = m.u(20f).safeCoerceIn(14f, min(totalW, totalH) * 0.08f)

        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textPrimary
            textSize = m.sp(19.5f, 16.5f)
            typeface = semiBoldTypeface
        }
        val headerSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.warmAccent
            textSize = m.sp(16.5f, 14f)
            typeface = regularTypeface
        }
        val headerBaseline = m.headerBaseline(safe, top, headerPaint.textSize)
        if (top - safe.top >= headerPaint.textSize * 1.15f) {
            val availHeaderW = (totalW - m.actionStripWidth(safe) - m.u(14f)).coerceAtLeast(110f)
            val locDayName = AppStrings.localizeDayName(day.day)
            val tempTag = AppStrings.tr("Temp", "Temp.")
            val title = if (m.isUltraCompact) {
                "${city.name} · $locDayName $tempTag"
            } else {
                "${city.name} · $locDayName (${day.date}) · $tempTag"
            }
            val titleW = min(headerPaint.measureText(title), availHeaderW)
            drawFittedText(canvas, title, left + m.u(4f), headerBaseline, headerPaint, availHeaderW, m.sp(15.5f, 14f))
            val subAvailW = availHeaderW - titleW - m.u(14f)
            if (subAvailW > m.u(84f)) {
                drawFittedText(
                    canvas,
                    "${AppStrings.tr("Day", "Dzień")} ${safeIdx + 1}/${days.size}",
                    left + m.u(4f) + titleW + m.u(10f),
                    headerBaseline,
                    headerSubPaint,
                    subAvailW,
                    m.sp(13f, 12f),
                )
            }
        }

        // 1) 7-Day Selector Strip with High / Low
        val stripH = if (besidePanel) besideTabHeight(safe) else m.u(60f).safeCoerceIn(46f, totalH * 0.175f)
        val stripRect = RectF(left, top, right, top + stripH)
        val chipGap = m.u(6f).coerceIn(4f, 14f)
        val chipCount = days.size.coerceAtLeast(1)
        val chipW = ((stripRect.width() - chipGap * (chipCount - 1)) / chipCount).coerceAtLeast(32f)
        val chipR = m.u(12f).safeCoerceIn(9f, stripH * 0.34f)

        val chipLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = (stripH * 0.445f).coerceIn(m.sp(15f, 13.5f), m.sp(19.5f, 16.5f))
            typeface = mediumTypeface
            textAlign = Paint.Align.CENTER
        }
        val chipTempPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = (stripH * 0.35f).coerceIn(m.sp(13f, 12f), m.sp(16.5f, 14f))
            typeface = regularTypeface
            textAlign = Paint.Align.CENTER
        }

        days.forEachIndexed { idx, d ->
            val cx = stripRect.left + idx * (chipW + chipGap)
            val cr = RectF(cx, stripRect.top, cx + chipW, stripRect.bottom)
            val isSelected = idx == safeIdx
            val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isSelected) Color.parseColor("#D97706") else theme.cardBg
            }
            canvas.drawRoundRect(cr, chipR, chipR, bg)
            if (!isSelected) {
                val brd = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = theme.cardStroke
                    style = Paint.Style.STROKE
                    strokeWidth = 1f
                }
                canvas.drawRoundRect(cr, chipR, chipR, brd)
            }

            chipLabelPaint.color = if (isSelected) Color.WHITE else theme.textPrimary
            chipTempPaint.color = if (isSelected) Color.parseColor("#FEF3C7") else theme.warmAccent
            val locD = AppStrings.localizeDayName(d.day)
            val shortName = if (d.day == "Today" || locD == "Dziś") {
                if (chipW < 62f) AppStrings.tr("Tod", "Dziś") else locD
            } else {
                locD.take(3)
            }
            drawFittedText(canvas, shortName, cr.centerX(), cr.top + stripH * 0.45f, chipLabelPaint, chipW - 6f, 10f)
            drawFittedText(
                canvas,
                "${WeatherFormatters.formatTempShort(d.highC, units)}/${WeatherFormatters.formatTempShort(d.lowC, units)}",
                cr.centerX(),
                cr.bottom - stripH * 0.15f,
                chipTempPaint,
                chipW - 6f,
                9.5f,
            )
        }

        // 2) Full-Width or Ultrawide Side-by-Side 24-Hour Smooth Temperature Curve Card
        val remainTop = stripRect.bottom + gap
        val remainH = (bottom - remainTop).coerceAtLeast(120f)
        val compact = isBesideCompact()
        val isSideBySide = !compact && totalW >= 880f && (totalW / totalH) >= 2.20f
        val isWideTiles = !isSideBySide && totalW >= 540f && totalW >= totalH * 1.10f
        val chartRect: RectF
        val metricsRect: RectF
        if (isSideBySide) {
            val chartW = (totalW - gap) * 0.65f
            chartRect = RectF(left, remainTop, left + chartW, bottom)
            metricsRect = RectF(chartRect.right + gap, remainTop, right, bottom)
        } else {
            val chartCardH = if (compact) bottom - remainTop else (remainH - gap) * (if (isWideTiles) 0.61f else 0.54f)
            chartRect = RectF(left, remainTop, right, remainTop + chartCardH)
            metricsRect = RectF(left, chartRect.bottom + gap, right, bottom)
        }

        drawOneUiSurfaceCard(canvas, chartRect, corner, theme)

        val p = m.u(12f).safeCoerceIn(8f, chartRect.height() * 0.09f)
        val cLeft = chartRect.left + p
        val cRight = chartRect.right - p
        val chartInnerW = (cRight - cLeft).coerceAtLeast(100f)

        val feelsMin = timeline.minOfOrNull { it.feelsLikeC } ?: day.lowC
        val feelsMax = timeline.maxOfOrNull { it.feelsLikeC } ?: day.highC
        val swingDisplay = if (units == UnitSystem.IMPERIAL) {
            kotlin.math.round((day.highC - day.lowC) * 9.0 / 5.0).toInt()
        } else {
            day.highC - day.lowC
        }

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textPrimary
            textSize = (chartRect.height() * 0.112f).coerceIn(m.sp(16.5f, 15f), m.sp(19.5f, 16.5f))
            typeface = semiBoldTypeface
        }
        val rangePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.warmAccent
            textSize = (chartRect.height() * 0.102f).coerceIn(m.sp(15f, 13.5f), m.sp(19.5f, 16f))
            typeface = mediumTypeface
            textAlign = Paint.Align.RIGHT
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textSecondary
            textSize = (chartRect.height() * 0.088f).coerceIn(m.sp(13.5f, 12.5f), m.sp(17f, 14f))
        }

        val headerY = chartRect.top + p + titlePaint.textSize * 0.85f
        val leftHeader = (if (compact) "" else "${AppStrings.tr("Temp", "Temp.")} · ") + "${AppStrings.tr("H", "Max")} ${WeatherFormatters.formatTempShort(day.highC, units)} / ${AppStrings.tr("L", "Min")} ${WeatherFormatters.formatTempShort(day.lowC, units)}"
        val rightHeader = "${AppStrings.tr("Feels", "Odczuw.")} ${WeatherFormatters.formatTempShort(feelsMin, units)}–${WeatherFormatters.formatTempShort(feelsMax, units)} · Δ$swingDisplay°"
        val rightHeaderW = min(rangePaint.measureText(rightHeader), chartInnerW * 0.46f)
        drawFittedText(canvas, leftHeader, cLeft, headerY, titlePaint, (chartInnerW - rightHeaderW - m.u(10f)).coerceAtLeast(60f), m.sp(15f, 14f))
        drawFittedText(canvas, rightHeader, cRight, headerY, rangePaint, rightHeaderW + m.u(4f), m.sp(13f, 12f))

        val subY = headerY + subPaint.textSize * 1.24f
        val showChartSub = chartRect.height() >= m.u(175f)
        if (showChartSub) {
            drawFittedText(canvas, AppStrings.tr("24-hour temperature curve & feels-like · 3-hour blocks", "Wykres temperatury i odczuwalnej (24h) · co 3 godz."), cLeft, subY, subPaint, chartInnerW, m.sp(12f, 11.5f))
        }

        val plotTop = (if (showChartSub) subY else headerY) + m.u(25f).coerceAtLeast(21f)
        val axisBlockH = subPaint.textSize * 2.55f
        val plotBottom = (chartRect.bottom - p - axisBlockH).coerceAtLeast(plotTop + 24f)
        val plotH = (plotBottom - plotTop).coerceAtLeast(22f)

        val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.guideLine
            strokeWidth = 1f
            pathEffect = DashPathEffect(floatArrayOf(4f, 4f), 0f)
        }
        canvas.drawLine(cLeft, plotTop + plotH * 0.15f, cRight, plotTop + plotH * 0.15f, guidePaint)
        canvas.drawLine(cLeft, plotTop + plotH * 0.85f, cRight, plotTop + plotH * 0.85f, guidePaint)

        val minT = (day.lowC - 1).toFloat()
        val maxT = (day.highC + 1).toFloat()
        val spanT = (maxT - minT).coerceAtLeast(4f)
        // Half a step on each side in the narrow column, so the first and last labels stay inside the card
        val insetX = if (besidePanel) chartInnerW / (timeline.size * 2f) else m.u(18f).coerceIn(14f, 24f)
        val usableW = (chartInnerW - insetX * 2f).coerceAtLeast(40f)
        val stepX = usableW / (timeline.size - 1).coerceAtLeast(1)

        val ptsX = FloatArray(timeline.size)
        val ptsY = FloatArray(timeline.size)
        timeline.forEachIndexed { idx, slot ->
            ptsX[idx] = cLeft + insetX + idx * stepX
            val norm = ((slot.tempC - minT) / spanT).coerceIn(0f, 1f)
            ptsY[idx] = plotBottom - norm * plotH
        }

        val isColdDay = day.highC <= 6
        val lineColor = if (isColdDay) Color.parseColor("#0284C7") else Color.parseColor("#EA580C")
        val fillTopColor = if (isColdDay) {
            Color.argb(if (theme.isDark) 115 else 85, 56, 189, 248)
        } else {
            Color.argb(if (theme.isDark) 120 else 85, 245, 158, 11)
        }
        val fillBotColor = if (isColdDay) Color.argb(8, 56, 189, 248) else Color.argb(8, 245, 158, 11)

        val linePath = Path()
        val areaPath = Path()
        linePath.moveTo(ptsX[0], ptsY[0])
        areaPath.moveTo(ptsX[0], plotBottom)
        areaPath.lineTo(ptsX[0], ptsY[0])
        for (i in 0 until timeline.size - 1) {
            val midX = (ptsX[i] + ptsX[i + 1]) * 0.5f
            linePath.cubicTo(midX, ptsY[i], midX, ptsY[i + 1], ptsX[i + 1], ptsY[i + 1])
            areaPath.cubicTo(midX, ptsY[i], midX, ptsY[i + 1], ptsX[i + 1], ptsY[i + 1])
        }
        areaPath.lineTo(ptsX.last(), plotBottom)
        areaPath.close()

        val areaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f,
                plotTop,
                0f,
                plotBottom.coerceAtLeast(plotTop + 1f),
                fillTopColor,
                fillBotColor,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawPath(areaPath, areaPaint)

        val curvePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = lineColor
            style = Paint.Style.STROKE
            strokeWidth = m.u(3f).coerceIn(2.4f, 4f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        canvas.drawPath(linePath, curvePaint)

        val nodeOuter = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = lineColor }
        val nodeInner = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.cardBg }
        val tempValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textPrimary
            textSize = (chartRect.height() * 0.095f).coerceIn(m.sp(14f, 13f), m.sp(18.5f, 15.5f))
            typeface = mediumTypeface
            textAlign = Paint.Align.CENTER
        }
        val timeAxisPaint = Paint(subPaint).apply { textAlign = Paint.Align.CENTER }
        val feelsAxisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.feelsAccent
            textSize = (chartRect.height() * 0.085f).coerceIn(m.sp(13f, 12f), m.sp(16.5f, 14f))
            typeface = regularTypeface
            textAlign = Paint.Align.CENTER
        }

        val narrowSteps = stepX < m.u(60f)
        val veryNarrowSteps = stepX < m.u(50f)
        val nodeR = m.u(5.2f).coerceIn(4f, 10f)
        timeline.forEachIndexed { idx, slot ->
            val x = ptsX[idx]
            val y = ptsY[idx]
            canvas.drawCircle(x, y, nodeR, nodeOuter)
            canvas.drawCircle(x, y, nodeR * 0.46f, nodeInner)
            canvas.drawText(
                WeatherFormatters.formatTempShort(slot.tempC, units),
                x,
                y - m.u(7.5f).coerceAtLeast(6f),
                tempValPaint,
            )
            val axisLbl = compactHourLabel(slot.hourLabel, narrowSteps)
            drawFittedText(canvas, axisLbl, x, plotBottom + subPaint.textSize * 1.18f, timeAxisPaint, stepX * 0.94f, 9.5f)
            val flText = if (veryNarrowSteps) {
                WeatherFormatters.formatTempShort(slot.feelsLikeC, units)
            } else {
                "${AppStrings.tr("FL", "Od")} ${WeatherFormatters.formatTempShort(slot.feelsLikeC, units)}"
            }
            drawFittedText(canvas, flText, x, plotBottom + subPaint.textSize * 2.28f, feelsAxisPaint, stepX * 0.94f, 9.5f)
        }

        // 3) Bottom 4 Dedicated Temperature Metric Tiles
        val cols = if (isWideTiles) 4 else 2
        val rows = if (isWideTiles) 1 else 2
        val mGap = gap * 0.85f
        if (compact) return
        val tileW = ((metricsRect.width() - mGap * (cols - 1)) / cols).coerceAtLeast(60f)
        val tileH = ((metricsRect.height() - mGap * (rows - 1)) / rows).coerceAtLeast(48f)
        val subCorner = (corner * 0.85f).safeCoerceIn(12f, min(tileW, tileH) * 0.28f)

        val (frostTitle, frostDetail, frostColor) = when {
            day.lowC <= 1 -> Triple(AppStrings.tr("Freeze Risk", "Ryzyko mrozu"), AppStrings.tr("Watch for black ice", "Uwaga na gołoledź"), theme.rainAccent)
            day.lowC <= 4 -> Triple(AppStrings.tr("Cold Bridges", "Zimne mosty"), AppStrings.tr("Near-frost at dawn", "Przymrozek o świcie"), theme.rainAccent)
            day.highC >= 26 -> Triple(AppStrings.tr("High Heat", "Upał"), AppStrings.tr("Heavy cabin AC load", "Mocna klimatyzacja"), theme.warnStatus)
            else -> Triple(AppStrings.tr("No Frost Risk", "Brak mrozu"), AppStrings.tr("Normal tire grip", "Dobra przyczepność"), theme.dryStatus)
        }

        val tiles = listOf(
            Triple(AppStrings.tr("Day High", "Maks. dzień"), WeatherFormatters.formatTemp(day.highC, units), AppStrings.tr("Peak at 15:00", "Szczyt o 15:00")) to Color.WHITE,
            Triple(AppStrings.tr("Overnight Low", "Min. noc"), WeatherFormatters.formatTemp(day.lowC, units), AppStrings.tr("Coldest at 06:00", "Najzimniej 06:00")) to theme.rainAccent,
            Triple(
                AppStrings.tr("Feels Like", "Odczuwalna"),
                "${WeatherFormatters.formatTempShort(feelsMin, units)} – ${WeatherFormatters.formatTempShort(feelsMax, units)}",
                if (day.rainChance >= 60) AppStrings.tr("Damp chill factor", "Chłodniej przez wilgoć") else AppStrings.tr("Steady comfort", "Stabilny komfort"),
            ) to theme.textPrimary,
            Triple(AppStrings.tr("Road & Frost", "Droga i mróz"), frostTitle, frostDetail) to frostColor,
        )

        tiles.forEachIndexed { idx, (info, valColor) ->
            val col = idx % cols
            val row = idx / cols
            val tx = metricsRect.left + col * (tileW + mGap)
            val ty = metricsRect.top + row * (tileH + mGap)
            val tr = RectF(tx, ty, tx + tileW, ty + tileH)

            if (idx == 0) {
                val warmBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        tr.left,
                        tr.top,
                        tr.right.coerceAtLeast(tr.left + 1f),
                        tr.bottom.coerceAtLeast(tr.top + 1f),
                        intArrayOf(
                            Color.parseColor(if (theme.isDark) "#542B12" else "#D97706"),
                            Color.parseColor(if (theme.isDark) "#26150C" else "#B45309"),
                        ),
                        null,
                        Shader.TileMode.CLAMP,
                    )
                }
                canvas.drawRoundRect(tr, subCorner, subCorner, warmBg)
            } else {
                drawOneUiSurfaceCard(canvas, tr, subCorner, theme)
            }

            val tp = m.u(10f).safeCoerceIn(7f, min(tileW, tileH) * 0.11f)
            val innerW = (tileW - tp * 2f).coerceAtLeast(40f)
            val lblPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (idx == 0) Color.parseColor("#FEF3C7") else theme.textSecondary
                textSize = (tileH * 0.205f).coerceIn(m.sp(14f, 13f), m.sp(19f, 15.5f))
                typeface = regularTypeface
            }
            val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = valColor
                textSize = (tileH * 0.365f).coerceIn(m.sp(21.5f, 18f), m.sp(33.5f, 26f))
                typeface = mediumTypeface
            }
            val detPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (idx == 0) Color.parseColor("#FEF3C7") else theme.textDetail
                textSize = (tileH * 0.188f).coerceIn(m.sp(13.5f, 12.5f), m.sp(17.5f, 14.5f))
            }

            val valMinSize = m.sp(10f, 9.5f)
            fitTextSize(info.second, valPaint, innerW, valMinSize)

            drawFittedText(canvas, info.first, tr.left + tp, tr.top + tp + lblPaint.textSize * 0.85f, lblPaint, innerW, m.sp(9.5f, 9f))
            drawFittedText(canvas, info.second, tr.left + tp, tr.centerY() + valPaint.textSize * 0.34f, valPaint, innerW, valMinSize)
            drawFittedText(canvas, info.third, tr.left + tp, tr.bottom - tp * 0.95f, detPaint, innerW, m.sp(9.5f, 9f))
        }
    }

    private fun drawOneUiSurfaceCard(canvas: Canvas, rect: RectF, corner: Float, theme: CarUiTheme) {
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.cardBg }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.cardStroke
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        canvas.drawRoundRect(rect, corner, corner, fill)
        canvas.drawRoundRect(rect, corner, corner, stroke)
    }

    private fun drawRainRadar(
        canvas: Canvas,
        safe: RectF,
        city: WeatherCityData,
        units: UnitSystem,
        theme: CarUiTheme,
    ) {
        canvas.drawColor(theme.radarBg)

        val m = CarMetrics(safe, dpi)
        val cx = safe.centerX()
        val cy = safe.centerY()
        val radius = min(safe.width(), safe.height()) * 0.46f
        val provider = MockWeatherRepository.provider.value
        val radarPlaying = MockWeatherRepository.radarIsPlaying.value

        val nowForRefresh = System.currentTimeMillis()
        if (nowForRefresh - lastRadarRefreshRequestMs >= 1_500L) {
            lastRadarRefreshRequestMs = nowForRefresh
            val darkFlag = theme.isDark
            handler.post {
                MockWeatherRepository.refreshRadarIfNeeded(darkFlag)
            }
        }
        val bundle = MockWeatherRepository.radarBundle.value
        val liveBundle = if (
            bundle != null &&
            bundle.cityId == city.id &&
            kotlin.math.abs(bundle.lat - city.lat) < 0.02 &&
            kotlin.math.abs(bundle.lng - city.lng) < 0.025 &&
            bundle.provider == provider &&
            bundle.isDark == theme.isDark &&
            !bundle.bitmap.isRecycled &&
            bundle.bitmap.width > 0 &&
            bundle.bitmap.height > 0
        ) {
            bundle
        } else {
            null
        }

        val validFrames = if (liveBundle != null) {
            liveBundle.frames.filter { !it.bitmap.isRecycled && it.bitmap.width > 0 && it.bitmap.height > 0 }
        } else {
            emptyList()
        }
        val activeRadarFrame = if (liveBundle != null && validFrames.isNotEmpty()) {
            val bundleId = System.identityHashCode(liveBundle)
            val nowMs = System.currentTimeMillis()
            if (bundleId != lastRadarBundleIdentity) {
                lastRadarBundleIdentity = bundleId
                radarFrameIndex = 0
                lastRadarStepMs = nowMs
            } else if (radarPlaying && validFrames.size > 1 && nowMs - lastRadarStepMs >= 1_450L) {
                radarFrameIndex = (radarFrameIndex + 1) % validFrames.size
                lastRadarStepMs = nowMs
            }
            validFrames[radarFrameIndex % validFrames.size]
        } else {
            null
        }

        val mapZoom = MockWeatherRepository.radarZoom.value
        val visualScale = if (liveBundle != null) {
            2.0.pow((mapZoom - liveBundle.tileZoom).toDouble()).toFloat().coerceIn(0.60f, 3.2f)
        } else {
            1f
        }

        if (liveBundle != null) {
            val bmp = activeRadarFrame?.bitmap ?: liveBundle.bitmap
            val spanX = max(cx, (surfaceWidth.toFloat() - cx)).coerceAtLeast(safe.width() * 0.5f) * 2f
            val spanY = max(cy, (surfaceHeight.toFloat() - cy)).coerceAtLeast(safe.height() * 0.5f) * 2f
            val scale = max(spanX / bmp.width.toFloat(), spanY / bmp.height.toFloat()) * visualScale
            val drawW = bmp.width * scale
            val drawH = bmp.height * scale
            val dst = RectF(
                cx - drawW * 0.5f,
                cy - drawH * 0.5f,
                cx + drawW * 0.5f,
                cy + drawH * 0.5f,
            )
            canvas.drawBitmap(bmp, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
        } else {
            val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = theme.radarGrid
                strokeWidth = 1f
            }
            val step = m.u(42f).coerceAtLeast(28f)
            var gx = safe.left
            while (gx < safe.right) {
                canvas.drawLine(gx, 0f, gx, surfaceHeight.toFloat(), gridPaint)
                gx += step
            }
            var gy = safe.top
            while (gy < safe.bottom) {
                canvas.drawLine(0f, gy, surfaceWidth.toFloat(), gy, gridPaint)
                gy += step
            }

            val roadPrimary = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = theme.radarRoadPrimary
                strokeWidth = m.u(3f).coerceAtLeast(2f)
                strokeCap = Paint.Cap.ROUND
                style = Paint.Style.STROKE
            }
            val roadSecondary = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = theme.radarRoadSecondary
                strokeWidth = m.u(1.6f).coerceAtLeast(1.2f)
                style = Paint.Style.STROKE
            }
            canvas.drawLine(cx - radius * 0.15f, safe.top, cx + radius * 0.18f, safe.bottom, roadPrimary)
            canvas.drawLine(safe.left, cy + radius * 0.12f, safe.right, cy - radius * 0.18f, roadPrimary)
            canvas.drawCircle(cx, cy, radius * 0.62f, roadSecondary)
        }

        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.radarRing
            style = Paint.Style.STROKE
            strokeWidth = 1.2f
            pathEffect = DashPathEffect(floatArrayOf(5f, 6f), 0f)
        }
        canvas.drawCircle(cx, cy, radius * 0.42f, ringPaint)
        canvas.drawCircle(cx, cy, radius * 0.84f, ringPaint)

        val cycle = (animTick * 0.6f) % 1.0f
        val offsetMin = -30 + (cycle * 120f).toInt()
        val drift = (offsetMin / 60f) * radius * 0.65f
        val peak = city.nowcast60m.maxOfOrNull { it.mmPerHour } ?: 0.0

        if (liveBundle == null && peak > 0.15) {
            val cells = listOf(
                Triple(-0.32f, 0.25f, if (peak >= 6.5) 1.0f else 0.72f),
                Triple(-0.62f, 0.52f, 0.65f),
                Triple(0.28f, -0.35f, 0.45f),
            )
            val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            for ((ox, oy, intensity) in cells) {
                val sx = cx + ox * radius + drift * 0.9f
                val sy = cy + oy * radius - drift * 0.55f
                val cr = (radius * (0.42f + intensity * 0.18f)).coerceAtLeast(1f)
                val colors = if (intensity >= 0.85f) {
                    intArrayOf(
                        Color.argb(200, 249, 115, 22),
                        Color.argb(175, 250, 204, 21),
                        Color.argb(150, 37, 99, 235),
                        Color.argb(85, 56, 189, 248),
                        Color.argb(0, 56, 189, 248),
                    )
                } else {
                    intArrayOf(
                        Color.argb(175, 37, 99, 235),
                        Color.argb(130, 59, 130, 246),
                        Color.argb(75, 56, 189, 248),
                        Color.argb(0, 56, 189, 248),
                    )
                }
                cellPaint.shader = RadialGradient(sx, sy, cr, colors, null, Shader.TileMode.CLAMP)
                canvas.drawCircle(sx, sy, cr, cellPaint)
            }
        }

        // Heading-Up Driving Cone + Rotated Vehicle Chevron
        val effectiveBearing = MockWeatherRepository.getEffectiveRadarBearingDeg()
        val headingDeg = effectiveBearing ?: 0f
        if (effectiveBearing != null) {
            val coneRadius = (radius * 0.82f).coerceAtLeast(48f)
            val coneRect = RectF(cx - coneRadius, cy - coneRadius, cx + coneRadius, cy + coneRadius)
            val conePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    cx,
                    cy,
                    coneRadius,
                    intArrayOf(
                        Color.argb(95, 56, 189, 248),
                        Color.argb(42, 37, 99, 235),
                        Color.argb(0, 37, 99, 235),
                    ),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            val startAngle = headingDeg - 90f - 24f
            canvas.drawArc(coneRect, startAngle, 48f, true, conePaint)
        }

        val discBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.vehicleDiscBg }
        val discRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2563EB")
            style = Paint.Style.STROKE
            strokeWidth = m.u(2.8f).coerceIn(2f, 6f)
        }
        val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#2563EB") }
        val r = m.u(14f).coerceIn(11f, 32f)
        canvas.drawCircle(cx, cy, r, discBg)
        canvas.drawCircle(cx, cy, r, discRing)
        canvas.save()
        canvas.rotate(headingDeg, cx, cy)
        val chevron = Path().apply {
            moveTo(cx, cy - r * 0.52f)
            lineTo(cx + r * 0.42f, cy + r * 0.38f)
            lineTo(cx, cy + r * 0.18f)
            lineTo(cx - r * 0.42f, cy + r * 0.38f)
            close()
        }
        canvas.drawPath(chevron, arrowPaint)
        canvas.restore()

        // Floating One UI Radar HUD Card anchored inside visibleArea (adapts to Coolwalk split-screen)
        val hudPad = m.u(8f).coerceIn(6f, 18f)
        val hudH = m.u(56f).coerceIn(46f, 114f)
        val fullHudW = (safe.width() - hudPad * 2f).coerceAtLeast(160f)
        val hudW = if (m.isUltraWide) min(fullHudW, m.u(820f).coerceIn(660f, 1400f)) else fullHudW
        val hudLeft = safe.centerX() - hudW * 0.5f
        val hudRect = RectF(
            hudLeft,
            safe.bottom - hudPad - hudH,
            hudLeft + hudW,
            safe.bottom - hudPad,
        )
        val hudBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.hudBg }
        val hudBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.hudStroke
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val hudCorner = m.u(18f).coerceIn(14f, 34f)
        canvas.drawRoundRect(hudRect, hudCorner, hudCorner, hudBg)
        canvas.drawRoundRect(hudRect, hudCorner, hudCorner, hudBorder)

        val offsetLabel = if (liveBundle != null) {
            if (activeRadarFrame != null && validFrames.size > 1) {
                val phaseTag = if (activeRadarFrame.isNowcast) {
                    AppStrings.tr("Forecast", "Prognoza")
                } else {
                    AppStrings.tr("Live", "Na żywo")
                }
                "${activeRadarFrame.label} · $phaseTag"
            } else {
                liveBundle.frameLabel
            }
        } else {
            when {
                offsetMin in -2..2 -> AppStrings.nowLabel()
                offsetMin > 0 -> "+$offsetMin min"
                else -> "$offsetMin min"
            }
        }
        val hudTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textPrimary
            textSize = m.sp(19.5f, 16.5f)
            typeface = semiBoldTypeface
        }
        val hudSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (activeRadarFrame?.isNowcast == true) theme.warmAccent else theme.rainAccent
            textSize = m.sp(18f, 14.5f)
            typeface = mediumTypeface
            textAlign = Paint.Align.RIGHT
        }
        val hudInnerPad = m.u(16f).coerceIn(10f, 34f)
        val hudInnerW = (hudRect.width() - hudInnerPad * 2f).coerceAtLeast(100f)
        val rightText = "$offsetLabel · ${WeatherFormatters.formatRainRate(city.rainRateMmH, units)}"
        val leftText = "${provider.radarLabel} · ${city.name} (${AppStrings.localizeRainHeadline(city.rainSummaryHeadline)})"
        val rightMaxW = min(hudSub.measureText(rightText), hudInnerW * 0.48f)
        val leftMaxW = (hudInnerW - rightMaxW - m.u(12f)).coerceAtLeast(60f)
        val textY = hudRect.centerY() + hudTitle.textSize * 0.35f

        drawFittedText(canvas, leftText, hudRect.left + hudInnerPad, textY, hudTitle, leftMaxW, m.sp(14.5f, 13.5f))
        drawFittedText(canvas, rightText, hudRect.right - hudInnerPad, textY, hudSub, rightMaxW + m.u(4f), m.sp(13.5f, 12.5f))

        // Subtle loop progress dots just above the HUD card when multiple radar frames are animating
        if (validFrames.size > 1) {
            val dotR = m.u(4.2f).coerceIn(3f, 8f)
            val activeW = dotR * 3.8f
            val dotGap = m.u(7f).coerceIn(5f, 12f)
            val totalDotsW = (validFrames.size - 1) * (dotR * 2f) + activeW + (validFrames.size - 1) * dotGap
            val pillPadX = m.u(10f).coerceIn(7f, 16f)
            val pillPadY = m.u(5f).coerceIn(4f, 9f)
            val pillH = dotR * 2f + pillPadY * 2f
            val pillW = totalDotsW + pillPadX * 2f
            val pillRect = RectF(
                hudRect.centerX() - pillW * 0.5f,
                hudRect.top - m.u(8f).coerceIn(5f, 14f) - pillH,
                hudRect.centerX() + pillW * 0.5f,
                hudRect.top - m.u(8f).coerceIn(5f, 14f),
            )
            canvas.drawRoundRect(pillRect, pillH * 0.5f, pillH * 0.5f, hudBg)
            canvas.drawRoundRect(pillRect, pillH * 0.5f, pillH * 0.5f, hudBorder)

            var cursorX = pillRect.left + pillPadX
            val dotCy = pillRect.centerY()
            val activeIdx = radarFrameIndex % validFrames.size
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            for (idx in validFrames.indices) {
                val frame = validFrames[idx]
                val isCurrent = idx == activeIdx
                if (isCurrent) {
                    dotPaint.color = if (frame.isNowcast) theme.warmAccent else theme.rainAccent
                    canvas.drawRoundRect(
                        RectF(cursorX, dotCy - dotR, cursorX + activeW, dotCy + dotR),
                        dotR,
                        dotR,
                        dotPaint,
                    )
                    cursorX += activeW + dotGap
                } else {
                    dotPaint.color = if (frame.isNowcast) {
                        Color.argb(110, 245, 158, 11)
                    } else {
                        Color.argb(110, 148, 163, 184)
                    }
                    canvas.drawCircle(cursorX + dotR, dotCy, dotR, dotPaint)
                    cursorX += dotR * 2f + dotGap
                }
            }
        }

        // Compact range + heading corridor badge above left of HUD
        val rangeKm = ((40075.0 * cos(city.lat * PI / 180.0) / 2.0.pow(mapZoom.toDouble())) * 0.76)
            .coerceIn(15.0, 700.0)
        val rangePart = "${AppStrings.tr("Range", "Zasięg")}: ${WeatherFormatters.formatDistance(rangeKm, units)}"
        val rangeLabel = if (effectiveBearing != null) {
            val compass = AppStrings.bearingToCompass(effectiveBearing)
            val incomingSlot = city.nowcast60m.firstOrNull { it.minuteOffset > 0 && it.mmPerHour >= 0.4 }
            val aheadStatus = when {
                city.rainRateMmH >= 0.3 -> AppStrings.tr("Rain on route", "Opady na kursie")
                incomingSlot != null -> AppStrings.tr("Rain ~${incomingSlot.minuteOffset}m", "Deszcz ~${incomingSlot.minuteOffset}m")
                else -> AppStrings.tr("Clear ahead", "Czysto przed Tobą")
            }
            "${AppStrings.tr("Heading", "Kurs")} $compass · $aheadStatus · $rangePart"
        } else {
            rangePart
        }
        val rangePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textPrimary
            textSize = m.sp(14.5f, 12.5f)
            typeface = regularTypeface
        }
        val rangePadX = m.u(12f).coerceIn(8f, 20f)
        val rangeH = m.u(30f).coerceIn(24f, 44f)
        val maxRangeW = (hudRect.width() * 0.58f).coerceAtLeast(120f)
        val rangeW = min(rangePaint.measureText(rangeLabel) + rangePadX * 2f, maxRangeW)
        val rangeRect = RectF(
            hudRect.left,
            hudRect.top - m.u(8f).coerceIn(5f, 14f) - rangeH,
            hudRect.left + rangeW,
            hudRect.top - m.u(8f).coerceIn(5f, 14f),
        )
        canvas.drawRoundRect(rangeRect, rangeH * 0.5f, rangeH * 0.5f, hudBg)
        canvas.drawRoundRect(rangeRect, rangeH * 0.5f, rangeH * 0.5f, hudBorder)
        drawFittedText(
            canvas,
            rangeLabel,
            rangeRect.left + rangePadX,
            rangeRect.centerY() + rangePaint.textSize * 0.35f,
            rangePaint,
            rangeW - rangePadX * 2f,
            m.sp(11.5f, 11f),
        )

        // Top-left Rain Front / Storm Movement Direction Pill
        val frontInfo = AppStrings.radarFrontIndicator(city)
        if (frontInfo != null) {
            val frontPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (frontInfo.isApproaching) theme.rainAccent else theme.textPrimary
                textSize = m.sp(14.5f, 12.5f)
                typeface = if (frontInfo.isApproaching) mediumTypeface else regularTypeface
            }
            val fPadX = m.u(10f).coerceIn(7f, 18f)
            val fH = m.u(32f).coerceIn(26f, 46f)
            val arrowR = (fH * 0.36f).coerceIn(8f, 16f)
            val arrowGap = m.u(7f).coerceIn(5f, 12f)
            val maxFrontW = (safe.width() * 0.52f).coerceAtLeast(140f)
            val fTextW = frontPaint.measureText(frontInfo.label)
            val fW = min(fPadX * 2f + arrowR * 2f + arrowGap + fTextW, maxFrontW)
            val fRect = RectF(
                hudRect.left,
                safe.top + hudPad,
                hudRect.left + fW,
                safe.top + hudPad + fH,
            )
            canvas.drawRoundRect(fRect, fH * 0.5f, fH * 0.5f, hudBg)
            canvas.drawRoundRect(fRect, fH * 0.5f, fH * 0.5f, hudBorder)
            val arrowColor = if (frontInfo.isApproaching) theme.rainAccent else theme.textSecondary
            drawDirectionalArrowBadge(
                canvas = canvas,
                cx = fRect.left + fPadX + arrowR,
                cy = fRect.centerY(),
                radius = arrowR,
                angleDeg = frontInfo.moveDeg,
                bgColor = theme.slotBg,
                arrowColor = arrowColor,
            )
            val fTextX = fRect.left + fPadX + arrowR * 2f + arrowGap
            drawFittedText(
                canvas,
                frontInfo.label,
                fTextX,
                fRect.centerY() + frontPaint.textSize * 0.35f,
                frontPaint,
                (fRect.right - fPadX - fTextX).coerceAtLeast(40f),
                m.sp(11.5f, 11f),
            )

            // Storm / Hail risk zone badge directly under the rain-front pill when thunderstorm/CAPE is active
            val stormHail = AppStrings.computeStormHailAdvice(city)
            if (stormHail != null) {
                val stormAccent = if (stormHail.level >= 2) {
                    Color.parseColor("#EF4444")
                } else {
                    Color.parseColor("#F59E0B")
                }
                val sRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = ColorUtils.setAlphaComponent(stormAccent, 125)
                    style = Paint.Style.STROKE
                    strokeWidth = m.u(2.2f).coerceIn(1.8f, 4f)
                    pathEffect = DashPathEffect(floatArrayOf(m.u(10f), m.u(7f)), animTick * 4f)
                }
                canvas.drawCircle(cx, cy, radius * 0.62f, sRingPaint)

                val sPillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = ColorUtils.setAlphaComponent(stormAccent, if (theme.isDark) 215 else 230)
                }
                val sTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = m.sp(13.5f, 12f)
                    typeface = mediumTypeface
                }
                val sPadX = m.u(10f).coerceIn(7f, 16f)
                val sH = m.u(28f).coerceIn(24f, 40f)
                val sTop = fRect.bottom + m.u(6f).coerceIn(4f, 10f)
                val sW = min(sTextPaint.measureText(stormHail.radarTag) + sPadX * 2f, maxFrontW)
                val sRect = RectF(hudRect.left, sTop, hudRect.left + sW, sTop + sH)
                canvas.drawRoundRect(sRect, sH * 0.5f, sH * 0.5f, sPillBg)
                drawFittedText(
                    canvas,
                    stormHail.radarTag,
                    sRect.left + sPadX,
                    sRect.centerY() + sTextPaint.textSize * 0.35f,
                    sTextPaint,
                    (sW - sPadX * 2f).coerceAtLeast(40f),
                    m.sp(11f, 10.5f),
                )
            }
        }

        // Touchable Play/Pause + +/- zoom buttons on the right when MapActionStrip is hidden
        if (!MockWeatherRepository.isMapActionStripVisible) {
            val btnSize = m.u(44f).coerceIn(36f, 64f)
            val btnGap = m.u(8f).coerceIn(6f, 14f)
            val btnRight = hudRect.right
            val btnBottom = hudRect.top - m.u(10f).coerceIn(6f, 16f)
            radarPlayPauseRect.set(btnRight - btnSize, btnBottom - btnSize, btnRight, btnBottom)
            radarZoomOutRect.set(
                btnRight - btnSize,
                radarPlayPauseRect.top - btnGap - btnSize,
                btnRight,
                radarPlayPauseRect.top - btnGap,
            )
            radarZoomInRect.set(
                btnRight - btnSize,
                radarZoomOutRect.top - btnGap - btnSize,
                btnRight,
                radarZoomOutRect.top - btnGap,
            )
            val btnCorner = m.u(14f).coerceIn(10f, 22f)
            val btnTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = theme.textPrimary
                textSize = m.sp(24f, 19f)
                typeface = mediumTypeface
                textAlign = Paint.Align.CENTER
            }
            canvas.drawRoundRect(radarZoomInRect, btnCorner, btnCorner, hudBg)
            canvas.drawRoundRect(radarZoomInRect, btnCorner, btnCorner, hudBorder)
            canvas.drawText(
                "+",
                radarZoomInRect.centerX(),
                radarZoomInRect.centerY() + btnTextPaint.textSize * 0.34f,
                btnTextPaint,
            )
            canvas.drawRoundRect(radarZoomOutRect, btnCorner, btnCorner, hudBg)
            canvas.drawRoundRect(radarZoomOutRect, btnCorner, btnCorner, hudBorder)
            canvas.drawText(
                "−",
                radarZoomOutRect.centerX(),
                radarZoomOutRect.centerY() + btnTextPaint.textSize * 0.34f,
                btnTextPaint,
            )

            // Play/Pause button
            val playFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (radarPlaying) theme.hudBg else Color.parseColor("#2563EB")
            }
            canvas.drawRoundRect(radarPlayPauseRect, btnCorner, btnCorner, playFill)
            canvas.drawRoundRect(radarPlayPauseRect, btnCorner, btnCorner, hudBorder)
            val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (radarPlaying) theme.rainAccent else Color.WHITE
            }
            val pcx = radarPlayPauseRect.centerX()
            val pcy = radarPlayPauseRect.centerY()
            val iconR = btnSize * 0.22f
            if (radarPlaying) {
                val barW = iconR * 0.45f
                val gapBar = iconR * 0.42f
                canvas.drawRoundRect(RectF(pcx - gapBar - barW, pcy - iconR, pcx - gapBar, pcy + iconR), 3f, 3f, iconPaint)
                canvas.drawRoundRect(RectF(pcx + gapBar, pcy - iconR, pcx + gapBar + barW, pcy + iconR), 3f, 3f, iconPaint)
            } else {
                val tri = Path().apply {
                    moveTo(pcx - iconR * 0.65f, pcy - iconR)
                    lineTo(pcx + iconR * 0.95f, pcy)
                    lineTo(pcx - iconR * 0.65f, pcy + iconR)
                    close()
                }
                canvas.drawPath(tri, iconPaint)
            }
        } else {
            radarZoomInRect.setEmpty()
            radarZoomOutRect.setEmpty()
            radarPlayPauseRect.setEmpty()
        }
    }

    private fun drawOneUiWeatherGlyph(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        size: Float,
        condition: WeatherCondition,
        onLightSurface: Boolean = false,
        isDay: Boolean = true,
    ) {
        val r = (size * 0.5f).coerceAtLeast(4f)

        fun drawMoon(mx: Float, my: Float, mr: Float) {
            val innerCx = mx + mr * 0.44f
            val innerCy = my - mr * 0.32f
            val innerR = mr * 0.84f
            val moonPath = Path().apply {
                arcTo(
                    RectF(mx - mr, my - mr, mx + mr, my + mr),
                    21.11f,
                    245.72f,
                    true,
                )
                arcTo(
                    RectF(innerCx - innerR, innerCy - innerR, innerCx + innerR, innerCy + innerR),
                    -126.13f,
                    -179.80f,
                    false,
                )
                close()
            }
            val moonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#FDE047")
            }
            canvas.drawPath(moonPath, moonPaint)
        }

        if (condition == WeatherCondition.CLEAR || condition == WeatherCondition.PARTLY_CLOUDY) {
            if (isDay) {
                val sunX = if (condition == WeatherCondition.CLEAR) cx else cx + r * 0.34f
                val sunY = if (condition == WeatherCondition.CLEAR) cy else cy - r * 0.28f
                val sunR = (if (condition == WeatherCondition.CLEAR) r * 0.55f else r * 0.36f).coerceAtLeast(2f)
                val sunPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        sunX - sunR,
                        sunY - sunR,
                        sunX + sunR,
                        sunY + sunR,
                        Color.parseColor("#FFE169"),
                        Color.parseColor("#F59E0B"),
                        Shader.TileMode.CLAMP,
                    )
                }
                canvas.drawCircle(sunX, sunY, sunR, sunPaint)
                if (condition == WeatherCondition.CLEAR) return
            } else {
                if (condition == WeatherCondition.CLEAR) {
                    drawMoon(cx, cy, r * 0.66f)
                    return
                } else {
                    drawMoon(cx + r * 0.32f, cy - r * 0.32f, r * 0.38f)
                }
            }
        }

        val isStormy = condition == WeatherCondition.THUNDERSTORM || condition == WeatherCondition.HEAVY_RAIN
        val cloudColorTop = when {
            isStormy -> Color.parseColor(if (onLightSurface) "#64748B" else "#CBD5E1")
            onLightSurface -> Color.parseColor("#94A3B8")
            else -> Color.WHITE
        }
        val cloudColorBot = when {
            isStormy -> Color.parseColor(if (onLightSurface) "#334155" else "#64748B")
            onLightSurface -> Color.parseColor("#64748B")
            else -> Color.parseColor("#CBD5E1")
        }
        val cloudPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(cx, cy - r * 0.5f, cx, cy + r * 0.35f, cloudColorTop, cloudColorBot, Shader.TileMode.CLAMP)
        }
        canvas.drawCircle(cx - r * 0.32f, cy + r * 0.02f, r * 0.32f, cloudPaint)
        canvas.drawCircle(cx + r * 0.04f, cy - r * 0.14f, r * 0.42f, cloudPaint)
        canvas.drawCircle(cx + r * 0.40f, cy + r * 0.04f, r * 0.30f, cloudPaint)
        canvas.drawRoundRect(
            RectF(cx - r * 0.60f, cy - r * 0.02f, cx + r * 0.66f, cy + r * 0.34f),
            r * 0.24f,
            r * 0.24f,
            cloudPaint,
        )

        if (condition == WeatherCondition.FOG) {
            val fogStroke = (size * 0.068f).coerceAtLeast(1.8f)
            val fogBase = if (onLightSurface) Color.parseColor("#64748B") else Color.parseColor("#CBD5E1")
            val bar1 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = fogBase
                strokeWidth = fogStroke
                strokeCap = Paint.Cap.ROUND
            }
            val bar2 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(if (onLightSurface) 205 else 210, Color.red(fogBase), Color.green(fogBase), Color.blue(fogBase))
                strokeWidth = fogStroke
                strokeCap = Paint.Cap.ROUND
            }
            val bar3 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(if (onLightSurface) 150 else 160, Color.red(fogBase), Color.green(fogBase), Color.blue(fogBase))
                strokeWidth = fogStroke
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawLine(cx - r * 0.58f, cy + r * 0.50f, cx + r * 0.58f, cy + r * 0.50f, bar1)
            canvas.drawLine(cx - r * 0.44f, cy + r * 0.70f, cx + r * 0.50f, cy + r * 0.70f, bar2)
            canvas.drawLine(cx - r * 0.30f, cy + r * 0.90f, cx + r * 0.34f, cy + r * 0.90f, bar3)
        }

        if (condition == WeatherCondition.DRIZZLE ||
            condition == WeatherCondition.RAIN ||
            condition == WeatherCondition.HEAVY_RAIN ||
            condition == WeatherCondition.THUNDERSTORM
        ) {
            val dropPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor(if (onLightSurface) "#0284C7" else "#38BDF8")
                strokeWidth = (size * 0.068f).coerceAtLeast(1.8f)
                strokeCap = Paint.Cap.ROUND
            }
            val offsets = listOf(-0.34f, 0.0f, 0.34f)
            offsets.forEachIndexed { idx, ox ->
                if (condition == WeatherCondition.THUNDERSTORM && idx == 1) return@forEachIndexed
                val dx = cx + ox * r
                val dy = cy + r * 0.46f
                canvas.drawLine(dx, dy, dx - r * 0.14f, dy + r * 0.34f, dropPaint)
            }
        }

        if (condition == WeatherCondition.SLEET) {
            val dropPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor(if (onLightSurface) "#0284C7" else "#38BDF8")
                strokeWidth = (size * 0.068f).coerceAtLeast(1.8f)
                strokeCap = Paint.Cap.ROUND
            }
            listOf(-0.38f, 0.38f).forEach { ox ->
                val dx = cx + ox * r
                val dy = cy + r * 0.46f
                canvas.drawLine(dx, dy, dx - r * 0.13f, dy + r * 0.34f, dropPaint)
            }
            val flakePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor(if (onLightSurface) "#0369A1" else "#E0F2FE")
                strokeWidth = (size * 0.055f).coerceAtLeast(1.5f)
                strokeCap = Paint.Cap.ROUND
            }
            val fr = r * 0.165f
            val fy = cy + r * 0.68f
            for (arm in 0 until 3) {
                val angle = arm * PI / 3.0
                val dx = cos(angle).toFloat() * fr
                val dy = sin(angle).toFloat() * fr
                canvas.drawLine(cx - dx, fy - dy, cx + dx, fy + dy, flakePaint)
            }
        }

        if (condition == WeatherCondition.SNOW) {
            val flakePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor(if (onLightSurface) "#0284C7" else "#E0F2FE")
                strokeWidth = (size * 0.052f).coerceAtLeast(1.5f)
                strokeCap = Paint.Cap.ROUND
            }
            val fr = r * 0.145f
            val centers = listOf(
                Pair(cx - r * 0.34f, cy + r * 0.58f),
                Pair(cx, cy + r * 0.72f),
                Pair(cx + r * 0.34f, cy + r * 0.58f),
            )
            centers.forEach { (fx, fy) ->
                for (arm in 0 until 3) {
                    val angle = arm * PI / 3.0
                    val dx = cos(angle).toFloat() * fr
                    val dy = sin(angle).toFloat() * fr
                    canvas.drawLine(fx - dx, fy - dy, fx + dx, fy + dy, flakePaint)
                }
            }
        }

        if (condition == WeatherCondition.THUNDERSTORM) {
            val boltPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F59E0B") }
            val bolt = Path().apply {
                moveTo(cx + r * 0.06f, cy + r * 0.26f)
                lineTo(cx - r * 0.16f, cy + r * 0.60f)
                lineTo(cx + r * 0.02f, cy + r * 0.60f)
                lineTo(cx - r * 0.10f, cy + r * 0.92f)
                lineTo(cx + r * 0.22f, cy + r * 0.50f)
                lineTo(cx + r * 0.04f, cy + r * 0.50f)
                close()
            }
            canvas.drawPath(bolt, boltPaint)
        }
    }
}
