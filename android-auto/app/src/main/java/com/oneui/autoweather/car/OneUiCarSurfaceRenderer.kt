package com.oneui.autoweather.car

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
import android.os.Handler
import android.os.Looper
import android.view.Surface
import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.oneui.autoweather.data.CarCanvasMode
import com.oneui.autoweather.data.MockWeatherRepository
import com.oneui.autoweather.data.UnitSystem
import com.oneui.autoweather.data.WeatherCityData
import com.oneui.autoweather.data.WeatherCondition
import com.oneui.autoweather.data.WeatherFormatters
import kotlin.math.max
import kotlin.math.min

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
        fun resolve(isDark: Boolean): CarUiTheme = if (isDark) {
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
                dryStatus = Color.parseColor("#34D399"),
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
                dryStatus = Color.parseColor("#059669"),
                warnStatus = Color.parseColor("#B45309"),
            )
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
) : DefaultLifecycleObserver, SurfaceCallback {

    private var surface: Surface? = null
    private var surfaceWidth: Int = 0
    private var surfaceHeight: Int = 0
    private var dpi: Int = 160
    private val visibleArea = Rect()

    private val handler = Handler(Looper.getMainLooper())
    private var animTick: Float = 0f
    private var isLoopRunning = false

    private val repoListener: () -> Unit = {
        handler.post { renderFrame() }
    }

    private val frameRunnable = object : Runnable {
        override fun run() {
            if (!isLoopRunning || surface == null) return
            animTick = (animTick + 0.045f) % 1000f
            renderFrame()
            val delayMs = when (MockWeatherRepository.canvasMode.value) {
                CarCanvasMode.RAIN_RADAR -> 65L
                CarCanvasMode.ONE_UI_DASHBOARD -> 90L
                CarCanvasMode.RAIN_OUTLOOK, CarCanvasMode.DAY_RAIN, CarCanvasMode.DAY_TEMP -> 250L
            }
            handler.postDelayed(this, delayMs)
        }
    }

    init {
        lifecycle.addObserver(this)
    }

    override fun onCreate(owner: LifecycleOwner) {
        try {
            carContext.getCarService(AppManager::class.java).setSurfaceCallback(this)
        } catch (_: Exception) {
            // Host may not support surface callbacks
        }
        MockWeatherRepository.addChangeListener(repoListener)
    }

    override fun onDestroy(owner: LifecycleOwner) {
        stopLoop()
        MockWeatherRepository.removeChangeListener(repoListener)
        try {
            carContext.getCarService(AppManager::class.java).setSurfaceCallback(null)
        } catch (_: Exception) {
            // Ignore cleanup errors
        }
        surface = null
    }

    override fun onSurfaceAvailable(surfaceContainer: SurfaceContainer) {
        surface = surfaceContainer.surface
        surfaceWidth = surfaceContainer.width
        surfaceHeight = surfaceContainer.height
        dpi = surfaceContainer.dpi.coerceAtLeast(120)
        if (visibleArea.isEmpty) {
            visibleArea.set(0, 0, surfaceWidth, surfaceHeight)
        }
        renderFrame()
        startLoop()
    }

    override fun onVisibleAreaChanged(visibleArea: Rect) {
        this.visibleArea.set(visibleArea)
        renderFrame()
    }

    override fun onStableAreaChanged(stableArea: Rect) {
        if (!stableArea.isEmpty) {
            this.visibleArea.set(stableArea)
            renderFrame()
        }
    }

    override fun onSurfaceDestroyed(surfaceContainer: SurfaceContainer) {
        stopLoop()
        surface = null
    }

    private fun startLoop() {
        if (isLoopRunning) return
        isLoopRunning = true
        handler.removeCallbacks(frameRunnable)
        handler.postDelayed(frameRunnable, 80L)
    }

    private fun stopLoop() {
        isLoopRunning = false
        handler.removeCallbacks(frameRunnable)
    }

    private fun dp(value: Float): Float = value * (dpi / 160f)

    fun renderFrame() {
        val targetSurface = surface ?: return
        if (!targetSurface.isValid || surfaceWidth <= 0 || surfaceHeight <= 0) return

        var canvas: Canvas? = null
        try {
            canvas = try {
                targetSurface.lockHardwareCanvas()
            } catch (_: Exception) {
                targetSurface.lockCanvas(null)
            }
            if (canvas != null) {
                val city = MockWeatherRepository.selectedCity.value
                val units = MockWeatherRepository.units.value
                val mode = MockWeatherRepository.canvasMode.value
                val theme = CarUiTheme.resolve(carContext.isDarkMode)

                val safeRect = if (visibleArea.width() > 100 && visibleArea.height() > 100) {
                    RectF(visibleArea)
                } else {
                    RectF(0f, 0f, surfaceWidth.toFloat(), surfaceHeight.toFloat())
                }

                when (mode) {
                    CarCanvasMode.ONE_UI_DASHBOARD -> drawOneUiBentoDashboard(canvas, safeRect, city, units, theme)
                    CarCanvasMode.DAY_RAIN -> drawDayRainDashboard(
                        canvas,
                        safeRect,
                        city,
                        units,
                        MockWeatherRepository.selectedDayIndex.value,
                        theme,
                    )
                    CarCanvasMode.DAY_TEMP -> drawDayTempDashboard(
                        canvas,
                        safeRect,
                        city,
                        units,
                        MockWeatherRepository.selectedDayIndex.value,
                        theme,
                    )
                    CarCanvasMode.RAIN_OUTLOOK -> drawRainOutlookDashboard(canvas, safeRect, city, units, theme)
                    CarCanvasMode.RAIN_RADAR -> drawRainRadar(canvas, safeRect, city, units, theme)
                }
            }
        } catch (_: Exception) {
            // Skip frame if surface transitions mid-draw
        } finally {
            if (canvas != null) {
                try {
                    targetSurface.unlockCanvasAndPost(canvas)
                } catch (_: Exception) {
                    // Ignore unlock failure
                }
            }
        }
    }

    /**
     * Full-Screen 2x2 Samsung One UI Multi-Tile Dashboard
     */
    private fun drawOneUiBentoDashboard(
        canvas: Canvas,
        safe: RectF,
        city: WeatherCityData,
        units: UnitSystem,
        theme: CarUiTheme,
    ) {
        canvas.drawColor(theme.bg)

        val pad = dp(12f).coerceAtMost(min(safe.width(), safe.height()) * 0.04f)
        val gap = dp(10f).coerceAtMost(min(safe.width(), safe.height()) * 0.03f)

        val left = safe.left + pad
        val right = safe.right - pad
        val top = max(safe.top + pad, dp(56f))
        val bottom = safe.bottom - pad
        val totalW = (right - left).coerceAtLeast(160f)
        val totalH = (bottom - top).coerceAtLeast(160f)

        val isWide = totalW >= totalH * 1.15f
        val corner = dp(22f).coerceAtMost(min(totalW, totalH) * 0.08f)

        if (isWide) {
            val leftColW = (totalW - gap) * 0.46f
            val topRowH = (totalH - gap) * 0.51f

            val heroRect = RectF(left, top, left + leftColW, top + topRowH)
            val nowcastRect = RectF(heroRect.right + gap, top, right, top + topRowH)
            val drivingRect = RectF(left, heroRect.bottom + gap, left + leftColW, bottom)
            val hourlyRect = RectF(heroRect.right + gap, nowcastRect.bottom + gap, right, bottom)

            drawHeroTile(canvas, heroRect, corner, city, units, theme)
            drawNowcastTile(canvas, nowcastRect, corner, city, units, theme)
            drawDrivingTilesGrid(canvas, drivingRect, corner, gap * 0.8f, city, units, theme)
            drawHourlyTile(canvas, hourlyRect, corner, city, units, theme)
        } else {
            val h1 = (totalH - gap * 2f) * 0.38f
            val h2 = (totalH - gap * 2f) * 0.34f
            val heroRect = RectF(left, top, right, top + h1)
            val nowcastRect = RectF(left, heroRect.bottom + gap, right, heroRect.bottom + gap + h2)
            val drivingRect = RectF(left, nowcastRect.bottom + gap, right, bottom)

            drawHeroTile(canvas, heroRect, corner, city, units, theme)
            drawNowcastTile(canvas, nowcastRect, corner, city, units, theme)
            drawDrivingTilesGrid(canvas, drivingRect, corner, gap * 0.75f, city, units, theme)
        }
    }

    private fun drawHeroTile(
        canvas: Canvas,
        rect: RectF,
        corner: Float,
        city: WeatherCityData,
        units: UnitSystem,
        theme: CarUiTheme,
    ) {
        val (skyStart, skyMid, skyEnd) = if (theme.isDark) {
            when (city.condition) {
                WeatherCondition.THUNDERSTORM -> Triple("#17233D", "#1E3156", "#0F172A")
                WeatherCondition.HEAVY_RAIN -> Triple("#162B4D", "#1E3A66", "#101E35")
                WeatherCondition.RAIN -> Triple("#1C4070", "#22518A", "#152E52")
                WeatherCondition.DRIZZLE -> Triple("#27496E", "#2F5A87", "#1C3552")
                WeatherCondition.CLEAR, WeatherCondition.PARTLY_CLOUDY -> Triple("#1E63B8", "#2B7BD6", "#184A8C")
                else -> Triple("#2E435C", "#3A5270", "#203045")
            }
        } else {
            when (city.condition) {
                WeatherCondition.THUNDERSTORM -> Triple("#243B6B", "#314E87", "#1E2F54")
                WeatherCondition.HEAVY_RAIN -> Triple("#1E4B8A", "#2563B5", "#193A6B")
                WeatherCondition.RAIN -> Triple("#2563C2", "#347CE0", "#1E4E99")
                WeatherCondition.DRIZZLE -> Triple("#316AA6", "#4284C9", "#28578A")
                WeatherCondition.CLEAR, WeatherCondition.PARTLY_CLOUDY -> Triple("#2675E0", "#3B95F7", "#1D5BB3")
                else -> Triple("#476282", "#587699", "#374F6B")
            }
        }

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                rect.left,
                rect.top,
                rect.right,
                rect.bottom,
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
        if (isRainy) {
            canvas.save()
            canvas.clipPath(Path().apply { addRoundRect(rect, corner, corner, Path.Direction.CW) })
            val streakPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(85, 224, 242, 254)
                strokeWidth = dp(1.6f)
                strokeCap = Paint.Cap.ROUND
            }
            val count = if (city.condition == WeatherCondition.HEAVY_RAIN || city.condition == WeatherCondition.THUNDERSTORM) 10 else 6
            for (i in 0 until count) {
                val sx = rect.left + ((i + 0.5f) / count) * rect.width()
                val speed = 1.1f + (i % 3) * 0.35f
                val progress = ((animTick * speed + i * 0.37f) % 1.25f) - 0.15f
                val sy = rect.top + progress * rect.height()
                val len = dp(18f)
                canvas.drawLine(sx, sy, sx - len * 0.25f, sy + len, streakPaint)
            }
            canvas.restore()
        }

        val p = dp(15f).coerceAtMost(rect.height() * 0.12f)
        val h = rect.height()

        val cityPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = (h * 0.135f).coerceIn(dp(13f), dp(22f))
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(230, 239, 246, 255)
            textSize = (h * 0.088f).coerceIn(dp(10f), dp(14f))
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val tempPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = (h * 0.42f).coerceIn(dp(30f), dp(66f))
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val ratePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#BAE6FD")
            textSize = subPaint.textSize
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }

        val tx = rect.left + p
        val topY = rect.top + p + cityPaint.textSize * 0.85f
        canvas.drawText(city.name, tx, topY, cityPaint)
        canvas.drawText(city.routeCorridor, tx, topY + subPaint.textSize * 1.35f, subPaint)

        val tempY = rect.bottom - p - subPaint.textSize * 1.35f
        canvas.drawText(WeatherFormatters.formatTempShort(city.tempC, units), tx, tempY, tempPaint)

        val condY = rect.bottom - p * 0.72f
        val feelsLine = "${city.conditionLabel} · Feels ${
            WeatherFormatters.formatTempShort(city.feelsLikeC, units)
        } · H ${WeatherFormatters.formatTempShort(city.highC, units)} / L ${
            WeatherFormatters.formatTempShort(city.lowC, units)
        }"
        canvas.drawText(feelsLine, tx, condY, subPaint)

        val iconSize = (h * 0.46f).coerceAtMost(rect.width() * 0.28f)
        drawOneUiWeatherGlyph(
            canvas,
            rect.right - p - iconSize * 0.52f,
            rect.centerY() - dp(4f),
            iconSize,
            city.condition,
            onLightSurface = false,
        )

        canvas.drawText(
            WeatherFormatters.formatRainRate(city.rainRateMmH, units),
            rect.right - p,
            topY,
            ratePaint,
        )
    }

    private fun drawNowcastTile(
        canvas: Canvas,
        rect: RectF,
        corner: Float,
        city: WeatherCityData,
        units: UnitSystem,
        theme: CarUiTheme,
    ) {
        drawOneUiSurfaceCard(canvas, rect, corner, theme)

        val p = dp(14f).coerceAtMost(rect.height() * 0.11f)
        val h = rect.height()
        val left = rect.left + p
        val right = rect.right - p

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textPrimary
            textSize = (h * 0.125f).coerceIn(dp(12f), dp(20f))
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textSecondary
            textSize = (h * 0.085f).coerceIn(dp(9.5f), dp(13.5f))
        }
        val peakPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.rainAccent
            textSize = metaPaint.textSize
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }

        val headerY = rect.top + p + titlePaint.textSize * 0.85f
        canvas.drawText(city.rainSummaryHeadline, left, headerY, titlePaint)

        val peakRate = city.nowcast60m.maxOfOrNull { it.mmPerHour } ?: 0.0
        canvas.drawText("Peak ${WeatherFormatters.formatRainRate(peakRate, units)}", right, headerY, peakPaint)

        val subY = headerY + metaPaint.textSize * 1.35f
        canvas.drawText("60-min rain intensity · 5-min intervals", left, subY, metaPaint)

        val chartTop = subY + dp(10f)
        val chartBottom = (rect.bottom - p - metaPaint.textSize * 1.45f).coerceAtLeast(chartTop + dp(24f))
        val chartH = (chartBottom - chartTop).coerceAtLeast(20f)

        val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.guideLine
            strokeWidth = dp(1f)
            pathEffect = DashPathEffect(floatArrayOf(dp(4f), dp(4f)), 0f)
        }
        canvas.drawLine(left, chartTop + chartH * 0.18f, right, chartTop + chartH * 0.18f, guidePaint)
        canvas.drawLine(left, chartTop + chartH * 0.58f, right, chartTop + chartH * 0.58f, guidePaint)

        val points = city.nowcast60m
        val maxRate = max(8.0, peakRate)
        val count = points.size.coerceAtLeast(1)
        val barGap = dp(6f)
        val barW = ((right - left) - barGap * (count - 1)) / count
        val barR = dp(5f).coerceAtMost(barW * 0.45f)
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

        val axisY = rect.bottom - p * 0.65f
        val labels = listOf("Now", "+15m", "+30m", "+45m", "+60m")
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
    ) {
        val tileW = (rect.width() - gap) * 0.5f
        val tileH = (rect.height() - gap) * 0.5f
        val subCorner = (corner * 0.85f).coerceAtMost(min(tileW, tileH) * 0.28f)

        val roadAccent = when (city.roadCondition) {
            "Standing Water" -> theme.warnStatus
            "Wet" -> theme.rainAccent
            "Damp" -> Color.parseColor("#2563EB")
            else -> theme.dryStatus
        }
        val visStatus = when {
            city.visibilityKm < 5.0 -> "Reduced"
            city.visibilityKm < 9.0 -> "Moderate"
            else -> "Clear"
        }

        val tiles = listOf(
            Triple("Road Surface", city.roadCondition, "Wipers: ${city.wiperRecommendation}") to roadAccent,
            Triple("Visibility", WeatherFormatters.formatDistance(city.visibilityKm, units), visStatus) to theme.textPrimary,
            Triple("Wind", WeatherFormatters.formatSpeed(city.windKmh, units), "${city.windDirection} · Gusts ${WeatherFormatters.formatSpeed(city.windGustKmh, units)}") to theme.textPrimary,
            Triple("Humidity", "${city.humidity}%", "Dew pt ${WeatherFormatters.formatTempShort(city.dewPointC, units)}") to theme.textPrimary,
        )

        tiles.forEachIndexed { idx, (info, accent) ->
            val col = idx % 2
            val row = idx / 2
            val tx = rect.left + col * (tileW + gap)
            val ty = rect.top + row * (tileH + gap)
            val tr = RectF(tx, ty, tx + tileW, ty + tileH)

            drawOneUiSurfaceCard(canvas, tr, subCorner, theme)

            val pad = dp(11f).coerceAtMost(tileH * 0.15f)
            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = theme.textSecondary
                textSize = (tileH * 0.16f).coerceIn(dp(9.5f), dp(13f))
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (idx == 0) accent else theme.textPrimary
                textSize = (tileH * 0.28f).coerceIn(dp(13f), dp(22f))
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val detailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = theme.textDetail
                textSize = (tileH * 0.15f).coerceIn(dp(9f), dp(12.5f))
            }

            canvas.drawText(info.first, tr.left + pad, tr.top + pad + labelPaint.textSize * 0.85f, labelPaint)
            canvas.drawText(info.second, tr.left + pad, tr.centerY() + valuePaint.textSize * 0.36f, valuePaint)
            canvas.drawText(info.third, tr.left + pad, tr.bottom - pad * 0.72f, detailPaint)
        }
    }

    private fun drawHourlyTile(
        canvas: Canvas,
        rect: RectF,
        corner: Float,
        city: WeatherCityData,
        units: UnitSystem,
        theme: CarUiTheme,
    ) {
        drawOneUiSurfaceCard(canvas, rect, corner, theme)

        val p = dp(14f).coerceAtMost(rect.height() * 0.11f)
        val h = rect.height()
        val left = rect.left + p
        val right = rect.right - p

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textPrimary
            textSize = (h * 0.125f).coerceIn(dp(12f), dp(19f))
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textSecondary
            textSize = (h * 0.085f).coerceIn(dp(9.5f), dp(13f))
            textAlign = Paint.Align.RIGHT
        }

        val headerY = rect.top + p + titlePaint.textSize * 0.85f
        canvas.drawText("Next 5 Hours", left, headerY, titlePaint)
        canvas.drawText("Temp · Rain %", right, headerY, subPaint)

        val slots = city.hourly.take(5)
        val count = slots.size.coerceAtLeast(1)
        val slotGap = dp(7f)
        val slotW = ((right - left) - slotGap * (count - 1)) / count
        val slotTop = headerY + dp(10f)
        val advisoryH = (h * 0.16f).coerceIn(dp(18f), dp(26f))
        val slotBottom = (rect.bottom - p - advisoryH).coerceAtLeast(slotTop + dp(44f))
        val slotH = slotBottom - slotTop

        val slotBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.slotBg }
        val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textSecondary
            textSize = (slotH * 0.15f).coerceIn(dp(9f), dp(12.5f))
            textAlign = Paint.Align.CENTER
        }
        val tempPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textPrimary
            textSize = (slotH * 0.22f).coerceIn(dp(12f), dp(17f))
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val chancePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.rainAccent
            textSize = (slotH * 0.15f).coerceIn(dp(9.5f), dp(12.5f))
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }

        slots.forEachIndexed { idx, slot ->
            val sx = left + idx * (slotW + slotGap)
            val sr = RectF(sx, slotTop, sx + slotW, slotBottom)
            canvas.drawRoundRect(sr, dp(14f), dp(14f), slotBg)

            val cx = sr.centerX()
            canvas.drawText(slot.time, cx, sr.top + dp(6f) + timePaint.textSize, timePaint)

            val glyphSize = (slotH * 0.30f).coerceAtMost(slotW * 0.52f)
            drawOneUiWeatherGlyph(canvas, cx, sr.top + slotH * 0.44f, glyphSize, slot.condition, onLightSurface = !theme.isDark)

            canvas.drawText(
                WeatherFormatters.formatTempShort(slot.tempC, units),
                cx,
                sr.bottom - chancePaint.textSize * 1.45f - dp(4f),
                tempPaint,
            )
            canvas.drawText("${slot.rainChance}%", cx, sr.bottom - dp(6f), chancePaint)
        }

        val advPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.advisoryText
            textSize = (h * 0.088f).coerceIn(dp(10f), dp(13.5f))
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val advText = city.drivingAdvisory
        val maxChars = ((right - left) / (advPaint.textSize * 0.54f)).toInt().coerceAtLeast(24)
        val clippedAdv = if (advText.length > maxChars) advText.take(maxChars - 1) + "…" else advText
        canvas.drawText(clippedAdv, left, rect.bottom - p * 0.65f, advPaint)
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

        val pad = dp(12f).coerceAtMost(min(safe.width(), safe.height()) * 0.04f)
        val gap = dp(10f).coerceAtMost(min(safe.width(), safe.height()) * 0.03f)

        val left = safe.left + pad
        val right = safe.right - pad
        val top = max(safe.top + pad, dp(56f))
        val bottom = safe.bottom - pad
        val totalW = (right - left).coerceAtLeast(160f)
        val totalH = (bottom - top).coerceAtLeast(160f)
        val corner = dp(22f).coerceAtMost(min(totalW, totalH) * 0.08f)

        val headerBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textPrimary
            textSize = dp(16f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val headerSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textSecondary
            textSize = dp(12f)
        }
        val headerBaseline = top - dp(16f)
        if (headerBaseline > safe.top + dp(14f)) {
            val title = "${city.name} · 7-Day Rain Outlook"
            canvas.drawText(title, left + dp(4f), headerBaseline, headerBarPaint)
            val titleW = headerBarPaint.measureText(title)
            if (left + titleW + dp(180f) < right) {
                canvas.drawText(city.routeCorridor, left + titleW + dp(14f), headerBaseline, headerSubPaint)
            }
        }

        val isWide = totalW >= totalH * 1.15f
        if (isWide) {
            val leftColW = (totalW - gap) * 0.57f
            val rightTopH = (totalH - gap) * 0.56f

            val listRect = RectF(left, top, left + leftColW, bottom)
            val volRect = RectF(listRect.right + gap, top, right, top + rightTopH)
            val highlightsRect = RectF(listRect.right + gap, volRect.bottom + gap, right, bottom)

            drawSevenDayTempCard(canvas, listRect, corner, city, units, 7, theme)
            drawRainfallVolumeCard(canvas, volRect, corner, city, units, theme)
            drawOutlookHighlightTiles(canvas, highlightsRect, corner, gap * 0.85f, city, units, theme)
        } else {
            val topH = (totalH - gap) * 0.42f
            val volRect = RectF(left, top, right, top + topH)
            val listRect = RectF(left, volRect.bottom + gap, right, bottom)
            drawRainfallVolumeCard(canvas, volRect, corner, city, units, theme)
            drawSevenDayTempCard(canvas, listRect, corner, city, units, 5, theme)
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
    ) {
        drawOneUiSurfaceCard(canvas, rect, corner, theme)

        val p = dp(14f).coerceAtMost(rect.height() * 0.08f)
        val left = rect.left + p
        val right = rect.right - p
        val w = right - left

        val days = city.daily.take(maxRows)
        if (days.isEmpty()) return

        val weekLow = days.minOf { it.lowC }
        val weekHigh = days.maxOf { it.highC }
        val weekSpan = (weekHigh - weekLow).coerceAtLeast(1).toFloat()

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textPrimary
            textSize = (rect.height() * 0.055f).coerceIn(dp(12f), dp(17f))
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val rangeMetaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textSecondary
            textSize = (rect.height() * 0.038f).coerceIn(dp(9.5f), dp(12.5f))
            textAlign = Paint.Align.RIGHT
        }

        val headerY = rect.top + p + titlePaint.textSize * 0.85f
        canvas.drawText("Daily Temperature & Rain", left, headerY, titlePaint)
        canvas.drawText(
            "Range ${WeatherFormatters.formatTempShort(weekLow, units)} – ${WeatherFormatters.formatTempShort(weekHigh, units)}",
            right,
            headerY,
            rangeMetaPaint,
        )

        val rowsTop = headerY + dp(10f)
        val rowsBottom = rect.bottom - p * 0.7f
        val rowH = ((rowsBottom - rowsTop) / days.size).coerceAtLeast(dp(26f))

        val dayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textPrimary
            textSize = (rowH * 0.36f).coerceIn(dp(11f), dp(15f))
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textSecondary
            textSize = (rowH * 0.25f).coerceIn(dp(8.5f), dp(11.5f))
        }
        val rainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.rainAccent
            textSize = (rowH * 0.32f).coerceIn(dp(10f), dp(13.5f))
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val lowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textSecondary
            textSize = (rowH * 0.33f).coerceIn(dp(10.5f), dp(14f))
            textAlign = Paint.Align.RIGHT
        }
        val highPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textPrimary
            textSize = (rowH * 0.34f).coerceIn(dp(10.5f), dp(14.5f))
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.divider
            strokeWidth = dp(1f)
        }
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.trackBg
        }

        val iconColX = left + w * 0.31f
        val rainColRight = left + w * 0.48f
        val lowColRight = left + w * 0.59f
        val barLeft = lowColRight + dp(8f)
        val highColRight = right
        val barRight = (highColRight - dp(34f)).coerceAtLeast(barLeft + dp(30f))
        val barTrackW = barRight - barLeft
        val barH = dp(6.5f).coerceAtMost(rowH * 0.22f)

        days.forEachIndexed { idx, day ->
            val ry = rowsTop + idx * rowH
            val cy = ry + rowH * 0.5f

            if (idx > 0) {
                canvas.drawLine(left, ry, right, ry, dividerPaint)
            }

            canvas.drawText(day.day, left, cy - dp(1f), dayPaint)
            canvas.drawText(day.date, left, cy + subPaint.textSize * 1.15f, subPaint)

            val glyphSize = (rowH * 0.62f).coerceAtMost(dp(26f))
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
                    barRight,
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
    ) {
        drawOneUiSurfaceCard(canvas, rect, corner, theme)

        val p = dp(14f).coerceAtMost(rect.height() * 0.11f)
        val h = rect.height()
        val left = rect.left + p
        val right = rect.right - p
        val days = city.daily.take(7)
        if (days.isEmpty()) return

        val totalRainMm = days.sumOf { it.rainTotalMm }
        val maxRainMm = max(12.0, days.maxOf { it.rainTotalMm })

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textPrimary
            textSize = (h * 0.105f).coerceIn(dp(12f), dp(17f))
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val totalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.rainAccent
            textSize = (h * 0.085f).coerceIn(dp(10f), dp(13.5f))
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textSecondary
            textSize = (h * 0.075f).coerceIn(dp(9f), dp(12f))
        }

        val headerY = rect.top + p + titlePaint.textSize * 0.85f
        canvas.drawText("Daily Rainfall Volume", left, headerY, titlePaint)
        canvas.drawText("${WeatherFormatters.formatRainTotal(totalRainMm, units)} week", right, headerY, totalPaint)

        val chartTop = headerY + dp(20f)
        val chartBottom = (rect.bottom - p - metaPaint.textSize * 1.45f).coerceAtLeast(chartTop + dp(28f))
        val chartH = (chartBottom - chartTop).coerceAtLeast(24f)

        val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.guideLine
            strokeWidth = dp(1f)
            pathEffect = DashPathEffect(floatArrayOf(dp(4f), dp(4f)), 0f)
        }
        canvas.drawLine(left, chartTop + chartH * 0.25f, right, chartTop + chartH * 0.25f, guidePaint)
        canvas.drawLine(left, chartTop + chartH * 0.65f, right, chartTop + chartH * 0.65f, guidePaint)

        val barGap = dp(8f)
        val barW = ((right - left) - barGap * (days.size - 1)) / days.size
        val barR = dp(6f).coerceAtMost(barW * 0.42f)
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textDetail
            textSize = (h * 0.068f).coerceIn(dp(8.5f), dp(11.5f))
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

            if (day.rainTotalMm >= 0.4) {
                val shortVol = if (units == UnitSystem.IMPERIAL) {
                    String.format("%.1f\"", day.rainTotalMm / 25.4)
                } else {
                    String.format("%.0f", day.rainTotalMm)
                }
                canvas.drawText(shortVol, bx + barW * 0.5f, barTop - dp(4f), valPaint)
            }

            val shortDay = if (day.day == "Today") "Tod" else day.day.take(3)
            canvas.drawText(shortDay, bx + barW * 0.5f, rect.bottom - p * 0.65f, dayLblPaint)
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
    ) {
        val days = city.daily
        if (days.isEmpty()) return

        val wettest = days.maxByOrNull { it.rainTotalMm } ?: days.first()
        val driest = days.minByOrNull { it.rainChance * 100 + (it.rainTotalMm * 10).toInt() } ?: days.last()

        val tileW = (rect.width() - gap) * 0.5f
        val leftTile = RectF(rect.left, rect.top, rect.left + tileW, rect.bottom)
        val rightTile = RectF(leftTile.right + gap, rect.top, rect.right, rect.bottom)
        val subCorner = (corner * 0.9f).coerceAtMost(min(tileW, rect.height()) * 0.25f)

        val wetBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                leftTile.left,
                leftTile.top,
                leftTile.right,
                leftTile.bottom,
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

        val pad = dp(12f).coerceAtMost(rect.height() * 0.14f)
        val wetLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#BFDBFE")
            textSize = (rect.height() * 0.12f).coerceIn(dp(9.5f), dp(13f))
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val wetBigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = (rect.height() * 0.22f).coerceIn(dp(14f), dp(22f))
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val wetDetailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E0F2FE")
            textSize = (rect.height() * 0.115f).coerceIn(dp(9f), dp(12.5f))
        }
        val dryLabelPaint = Paint(wetLabelPaint).apply { color = theme.dryStatus }
        val dryBigPaint = Paint(wetBigPaint).apply { color = theme.textPrimary }
        val dryDetailPaint = Paint(wetDetailPaint).apply { color = theme.textDetail }

        val maxDetailChars = ((tileW - pad * 2f) / (wetDetailPaint.textSize * 0.56f)).toInt().coerceAtLeast(14)
        val wetDetailRaw = "${wettest.rainChance}% · ${wettest.rainWindow}"
        val wetDetail = if (wetDetailRaw.length > maxDetailChars) wetDetailRaw.take(maxDetailChars - 1) + "…" else wetDetailRaw
        val dryDetailRaw = "${driest.conditionLabel} · ${driest.rainWindow}"
        val dryDetail = if (dryDetailRaw.length > maxDetailChars) dryDetailRaw.take(maxDetailChars - 1) + "…" else dryDetailRaw

        canvas.drawText("Wettest Day", leftTile.left + pad, leftTile.top + pad + wetLabelPaint.textSize * 0.85f, wetLabelPaint)
        canvas.drawText(
            "${wettest.day} · ${WeatherFormatters.formatRainTotal(wettest.rainTotalMm, units)}",
            leftTile.left + pad,
            leftTile.centerY() + wetBigPaint.textSize * 0.28f,
            wetBigPaint,
        )
        canvas.drawText(wetDetail, leftTile.left + pad, leftTile.bottom - pad * 0.72f, wetDetailPaint)

        canvas.drawText("Best Dry Day", rightTile.left + pad, rightTile.top + pad + dryLabelPaint.textSize * 0.85f, dryLabelPaint)
        canvas.drawText(
            "${driest.day} · ${driest.rainChance}%",
            rightTile.left + pad,
            rightTile.centerY() + dryBigPaint.textSize * 0.28f,
            dryBigPaint,
        )
        canvas.drawText(dryDetail, rightTile.left + pad, rightTile.bottom - pad * 0.72f, dryDetailPaint)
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

        val pad = dp(12f).coerceAtMost(min(safe.width(), safe.height()) * 0.04f)
        val gap = dp(10f).coerceAtMost(min(safe.width(), safe.height()) * 0.03f)

        val left = safe.left + pad
        val right = safe.right - pad
        val top = max(safe.top + pad, dp(56f))
        val bottom = safe.bottom - pad
        val totalW = (right - left).coerceAtLeast(160f)
        val totalH = (bottom - top).coerceAtLeast(160f)
        val corner = dp(22f).coerceAtMost(min(totalW, totalH) * 0.08f)

        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textPrimary
            textSize = dp(16f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val headerSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.rainAccent
            textSize = dp(12.5f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val headerBaseline = top - dp(16f)
        if (headerBaseline > safe.top + dp(14f)) {
            val title = "${city.name} · ${day.day} (${day.date}) Rain"
            canvas.drawText(title, left + dp(4f), headerBaseline, headerPaint)
            val titleW = headerPaint.measureText(title)
            if (left + titleW + dp(140f) < right) {
                canvas.drawText("Day ${safeIdx + 1} of ${days.size}", left + titleW + dp(12f), headerBaseline, headerSubPaint)
            }
        }

        // 1) Compact 7-Day Selector Strip
        val stripH = dp(38f).coerceAtMost(totalH * 0.14f)
        val stripRect = RectF(left, top, right, top + stripH)
        val chipGap = dp(6f)
        val chipCount = days.size.coerceAtLeast(1)
        val chipW = (stripRect.width() - chipGap * (chipCount - 1)) / chipCount
        val chipR = dp(12f).coerceAtMost(stripH * 0.35f)

        val chipLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = (stripH * 0.34f).coerceIn(dp(10f), dp(13f))
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val chipRainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = (stripH * 0.25f).coerceIn(dp(8.5f), dp(10.5f))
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
                    strokeWidth = dp(1f)
                }
                canvas.drawRoundRect(cr, chipR, chipR, brd)
            }

            chipLabelPaint.color = if (isSelected) Color.WHITE else theme.textPrimary
            chipRainPaint.color = if (isSelected) Color.parseColor("#DBEAFE") else if (d.rainChance >= 50) theme.rainAccent else theme.rainMuted
            val shortName = if (d.day == "Today") "Today" else d.day.take(3)
            canvas.drawText(shortName, cr.centerX(), cr.top + stripH * 0.45f, chipLabelPaint)
            canvas.drawText("${d.rainChance}%", cr.centerX(), cr.bottom - stripH * 0.16f, chipRainPaint)
        }

        // 2) Main Hourly Rain Bar Chart Card
        val remainTop = stripRect.bottom + gap
        val remainH = (bottom - remainTop).coerceAtLeast(120f)
        val chartCardH = (remainH - gap) * 0.60f
        val chartRect = RectF(left, remainTop, right, remainTop + chartCardH)
        val metricsRect = RectF(left, chartRect.bottom + gap, right, bottom)

        drawOneUiSurfaceCard(canvas, chartRect, corner, theme)

        val p = dp(14f).coerceAtMost(chartRect.height() * 0.10f)
        val cLeft = chartRect.left + p
        val cRight = chartRect.right - p
        val peakSlot = timeline.maxByOrNull { it.mmPerHour }
        val peakRate = peakSlot?.mmPerHour ?: 0.0
        val maxScale = max(6.0, peakRate)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textPrimary
            textSize = (chartRect.height() * 0.105f).coerceIn(dp(12.5f), dp(19f))
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val peakPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.rainAccent
            textSize = (chartRect.height() * 0.075f).coerceIn(dp(10f), dp(13.5f))
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textSecondary
            textSize = (chartRect.height() * 0.068f).coerceIn(dp(9.5f), dp(12.5f))
        }

        val headerY = chartRect.top + p + titlePaint.textSize * 0.85f
        val rainHeadline = if (day.rainTotalMm < 0.1 && day.rainChance <= 20) {
            "No Significant Rain Expected"
        } else {
            "${day.conditionLabel} · ${day.rainWindow}"
        }
        canvas.drawText(rainHeadline, cLeft, headerY, titlePaint)
        canvas.drawText(
            "Peak ${WeatherFormatters.formatRainRate(peakRate, units)} · ${WeatherFormatters.formatRainTotal(day.rainTotalMm, units)}",
            cRight,
            headerY,
            peakPaint,
        )

        val subY = headerY + subPaint.textSize * 1.35f
        canvas.drawText("24-hour rain intensity & probability · 3-hour blocks", cLeft, subY, subPaint)

        val barsTop = subY + dp(18f)
        val axisBlockH = subPaint.textSize * 2.55f
        val barsBottom = (chartRect.bottom - p - axisBlockH).coerceAtLeast(barsTop + dp(26f))
        val barsH = (barsBottom - barsTop).coerceAtLeast(22f)

        val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.guideLine
            strokeWidth = dp(1f)
            pathEffect = DashPathEffect(floatArrayOf(dp(4f), dp(4f)), 0f)
        }
        canvas.drawLine(cLeft, barsTop + barsH * 0.22f, cRight, barsTop + barsH * 0.22f, guidePaint)
        canvas.drawLine(cLeft, barsTop + barsH * 0.62f, cRight, barsTop + barsH * 0.62f, guidePaint)

        val barGap = dp(10f)
        val count = timeline.size.coerceAtLeast(1)
        val barW = ((cRight - cLeft) - barGap * (count - 1)) / count
        val barR = dp(8f).coerceAtMost(barW * 0.35f)
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val rateTopPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textPrimary
            textSize = (chartRect.height() * 0.062f).coerceIn(dp(9f), dp(12f))
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val timeAxisPaint = Paint(subPaint).apply { textAlign = Paint.Align.CENTER }
        val chanceAxisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = (chartRect.height() * 0.062f).coerceIn(dp(9f), dp(11.5f))
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }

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
                canvas.drawText(shortRate, bx + barW * 0.5f, barTop - dp(5f), rateTopPaint)
            }

            canvas.drawText(slot.hourLabel, bx + barW * 0.5f, barsBottom + subPaint.textSize * 1.2f, timeAxisPaint)
            chanceAxisPaint.color = if (slot.rainChance >= 50) theme.rainAccent else theme.rainMuted
            canvas.drawText("${slot.rainChance}%", bx + barW * 0.5f, barsBottom + subPaint.textSize * 2.35f, chanceAxisPaint)
        }

        // 3) Bottom 4 Dedicated Rain Metric Tiles
        val isWide = totalW >= totalH * 1.15f
        val cols = if (isWide) 4 else 2
        val rows = if (isWide) 1 else 2
        val mGap = gap * 0.85f
        val tileW = (metricsRect.width() - mGap * (cols - 1)) / cols
        val tileH = (metricsRect.height() - mGap * (rows - 1)) / rows
        val subCorner = (corner * 0.85f).coerceAtMost(min(tileW, tileH) * 0.28f)

        val wiperMode = when {
            peakRate >= 4.5 -> "High"
            peakRate >= 1.6 -> "Normal"
            peakRate >= 0.15 -> "Intermittent"
            else -> "Off"
        }
        val roadStatus = when {
            day.rainTotalMm >= 20.0 -> "Standing Water"
            day.rainTotalMm >= 4.0 -> "Wet Roads"
            day.rainTotalMm >= 0.3 -> "Damp Roads"
            else -> "Dry Roads"
        }
        val peakHourText = if (peakRate >= 0.15 && peakSlot != null) "Peak at ${peakSlot.hourLabel}" else "Clear all day"
        val probDesc = when {
            day.rainChance >= 75 -> "High rain risk"
            day.rainChance >= 40 -> "Scattered showers"
            else -> "Low rain risk"
        }

        val tiles = listOf(
            Triple("Total Rain", WeatherFormatters.formatRainTotal(day.rainTotalMm, units), day.conditionLabel) to Color.WHITE,
            Triple("Rain Chance", "${day.rainChance}%", probDesc) to theme.rainAccent,
            Triple("Rain Window", day.rainWindow, peakHourText) to theme.textPrimary,
            Triple("Wipers & Road", wiperMode, roadStatus) to if (peakRate >= 4.5) theme.warnStatus else theme.dryStatus,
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
                        tr.right,
                        tr.bottom,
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

            val tp = dp(11f).coerceAtMost(tileH * 0.14f)
            val lblPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (idx == 0) Color.parseColor("#BFDBFE") else theme.textSecondary
                textSize = (tileH * 0.145f).coerceIn(dp(9.5f), dp(12.5f))
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = valColor
                textSize = (tileH * 0.24f).coerceIn(dp(12.5f), dp(21f))
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val detPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (idx == 0) Color.parseColor("#E0F2FE") else theme.textDetail
                textSize = (tileH * 0.14f).coerceIn(dp(9f), dp(12f))
            }

            val maxValChars = ((tileW - tp * 2f) / (valPaint.textSize * 0.56f)).toInt().coerceAtLeast(10)
            val maxDetChars = ((tileW - tp * 2f) / (detPaint.textSize * 0.56f)).toInt().coerceAtLeast(12)
            val clippedVal = if (info.second.length > maxValChars) info.second.take(maxValChars - 1) + "…" else info.second
            val clippedDet = if (info.third.length > maxDetChars) info.third.take(maxDetChars - 1) + "…" else info.third

            canvas.drawText(info.first, tr.left + tp, tr.top + tp + lblPaint.textSize * 0.85f, lblPaint)
            canvas.drawText(clippedVal, tr.left + tp, tr.centerY() + valPaint.textSize * 0.34f, valPaint)
            canvas.drawText(clippedDet, tr.left + tp, tr.bottom - tp * 0.72f, detPaint)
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

        val pad = dp(12f).coerceAtMost(min(safe.width(), safe.height()) * 0.04f)
        val gap = dp(10f).coerceAtMost(min(safe.width(), safe.height()) * 0.03f)

        val left = safe.left + pad
        val right = safe.right - pad
        val top = max(safe.top + pad, dp(56f))
        val bottom = safe.bottom - pad
        val totalW = (right - left).coerceAtLeast(160f)
        val totalH = (bottom - top).coerceAtLeast(160f)
        val corner = dp(22f).coerceAtMost(min(totalW, totalH) * 0.08f)

        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textPrimary
            textSize = dp(16f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val headerSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.warmAccent
            textSize = dp(12.5f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val headerBaseline = top - dp(16f)
        if (headerBaseline > safe.top + dp(14f)) {
            val title = "${city.name} · ${day.day} (${day.date}) Temp"
            canvas.drawText(title, left + dp(4f), headerBaseline, headerPaint)
            val titleW = headerPaint.measureText(title)
            if (left + titleW + dp(140f) < right) {
                canvas.drawText("Day ${safeIdx + 1} of ${days.size}", left + titleW + dp(12f), headerBaseline, headerSubPaint)
            }
        }

        // 1) Compact 7-Day Selector Strip with High / Low
        val stripH = dp(38f).coerceAtMost(totalH * 0.14f)
        val stripRect = RectF(left, top, right, top + stripH)
        val chipGap = dp(6f)
        val chipCount = days.size.coerceAtLeast(1)
        val chipW = (stripRect.width() - chipGap * (chipCount - 1)) / chipCount
        val chipR = dp(12f).coerceAtMost(stripH * 0.35f)

        val chipLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = (stripH * 0.34f).coerceIn(dp(10f), dp(13f))
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val chipTempPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = (stripH * 0.25f).coerceIn(dp(8.5f), dp(10.5f))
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
                    strokeWidth = dp(1f)
                }
                canvas.drawRoundRect(cr, chipR, chipR, brd)
            }

            chipLabelPaint.color = if (isSelected) Color.WHITE else theme.textPrimary
            chipTempPaint.color = if (isSelected) Color.parseColor("#FEF3C7") else theme.warmAccent
            val shortName = if (d.day == "Today") "Today" else d.day.take(3)
            canvas.drawText(shortName, cr.centerX(), cr.top + stripH * 0.45f, chipLabelPaint)
            canvas.drawText(
                "${WeatherFormatters.formatTempShort(d.highC, units)}/${WeatherFormatters.formatTempShort(d.lowC, units)}",
                cr.centerX(),
                cr.bottom - stripH * 0.16f,
                chipTempPaint,
            )
        }

        // 2) Full-Width 24-Hour Smooth Temperature Curve Card
        val remainTop = stripRect.bottom + gap
        val remainH = (bottom - remainTop).coerceAtLeast(120f)
        val chartCardH = (remainH - gap) * 0.60f
        val chartRect = RectF(left, remainTop, right, remainTop + chartCardH)
        val metricsRect = RectF(left, chartRect.bottom + gap, right, bottom)

        drawOneUiSurfaceCard(canvas, chartRect, corner, theme)

        val p = dp(14f).coerceAtMost(chartRect.height() * 0.10f)
        val cLeft = chartRect.left + p
        val cRight = chartRect.right - p

        val feelsMin = timeline.minOf { it.feelsLikeC }
        val feelsMax = timeline.maxOf { it.feelsLikeC }
        val swingDisplay = if (units == UnitSystem.IMPERIAL) {
            kotlin.math.round((day.highC - day.lowC) * 9.0 / 5.0).toInt()
        } else {
            day.highC - day.lowC
        }

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textPrimary
            textSize = (chartRect.height() * 0.105f).coerceIn(dp(12.5f), dp(19f))
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val rangePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.warmAccent
            textSize = (chartRect.height() * 0.075f).coerceIn(dp(10f), dp(13.5f))
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textSecondary
            textSize = (chartRect.height() * 0.068f).coerceIn(dp(9.5f), dp(12.5f))
        }

        val headerY = chartRect.top + p + titlePaint.textSize * 0.85f
        canvas.drawText(
            "Hourly Temperature · High ${WeatherFormatters.formatTempShort(day.highC, units)} / Low ${WeatherFormatters.formatTempShort(day.lowC, units)}",
            cLeft,
            headerY,
            titlePaint,
        )
        canvas.drawText(
            "Feels ${WeatherFormatters.formatTempShort(feelsMin, units)} – ${WeatherFormatters.formatTempShort(feelsMax, units)} · Swing $swingDisplay°",
            cRight,
            headerY,
            rangePaint,
        )

        val subY = headerY + subPaint.textSize * 1.35f
        canvas.drawText("24-hour temperature curve & feels-like · 3-hour blocks", cLeft, subY, subPaint)

        val plotTop = subY + dp(22f)
        val axisBlockH = subPaint.textSize * 2.55f
        val plotBottom = (chartRect.bottom - p - axisBlockH).coerceAtLeast(plotTop + dp(28f))
        val plotH = (plotBottom - plotTop).coerceAtLeast(24f)

        val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.guideLine
            strokeWidth = dp(1f)
            pathEffect = DashPathEffect(floatArrayOf(dp(4f), dp(4f)), 0f)
        }
        canvas.drawLine(cLeft, plotTop + plotH * 0.15f, cRight, plotTop + plotH * 0.15f, guidePaint)
        canvas.drawLine(cLeft, plotTop + plotH * 0.85f, cRight, plotTop + plotH * 0.85f, guidePaint)

        val minT = (day.lowC - 1).toFloat()
        val maxT = (day.highC + 1).toFloat()
        val spanT = (maxT - minT).coerceAtLeast(4f)
        val insetX = dp(20f)
        val usableW = (cRight - cLeft - insetX * 2f).coerceAtLeast(40f)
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
        if (timeline.isNotEmpty()) {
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
        }

        val areaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, plotTop, 0f, plotBottom, fillTopColor, fillBotColor, Shader.TileMode.CLAMP)
        }
        canvas.drawPath(areaPath, areaPaint)

        val curvePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = lineColor
            style = Paint.Style.STROKE
            strokeWidth = dp(3f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        canvas.drawPath(linePath, curvePaint)

        val nodeOuter = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = lineColor }
        val nodeInner = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.cardBg }
        val tempValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textPrimary
            textSize = (chartRect.height() * 0.068f).coerceIn(dp(9.5f), dp(13f))
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val timeAxisPaint = Paint(subPaint).apply { textAlign = Paint.Align.CENTER }
        val feelsAxisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.feelsAccent
            textSize = (chartRect.height() * 0.06f).coerceIn(dp(8.5f), dp(11.5f))
            textAlign = Paint.Align.CENTER
        }

        timeline.forEachIndexed { idx, slot ->
            val x = ptsX[idx]
            val y = ptsY[idx]
            canvas.drawCircle(x, y, dp(4.8f), nodeOuter)
            canvas.drawCircle(x, y, dp(2.2f), nodeInner)
            canvas.drawText(
                WeatherFormatters.formatTempShort(slot.tempC, units),
                x,
                y - dp(8f),
                tempValPaint,
            )
            canvas.drawText(slot.hourLabel, x, plotBottom + subPaint.textSize * 1.25f, timeAxisPaint)
            canvas.drawText(
                "FL ${WeatherFormatters.formatTempShort(slot.feelsLikeC, units)}",
                x,
                plotBottom + subPaint.textSize * 2.35f,
                feelsAxisPaint,
            )
        }

        // 3) Bottom 4 Dedicated Temperature Metric Tiles
        val isWide = totalW >= totalH * 1.15f
        val cols = if (isWide) 4 else 2
        val rows = if (isWide) 1 else 2
        val mGap = gap * 0.85f
        val tileW = (metricsRect.width() - mGap * (cols - 1)) / cols
        val tileH = (metricsRect.height() - mGap * (rows - 1)) / rows
        val subCorner = (corner * 0.85f).coerceAtMost(min(tileW, tileH) * 0.28f)

        val (frostTitle, frostDetail, frostColor) = when {
            day.lowC <= 1 -> Triple("Freeze Risk", "Watch for black ice", theme.rainAccent)
            day.lowC <= 4 -> Triple("Cold Bridges", "Near-frost at dawn", Color.parseColor("#2563EB"))
            day.highC >= 26 -> Triple("High Heat", "Heavy cabin AC load", theme.warnStatus)
            else -> Triple("No Frost Risk", "Normal tire grip", theme.dryStatus)
        }

        val tiles = listOf(
            Triple("Day High", WeatherFormatters.formatTemp(day.highC, units), "Peak at 15:00") to Color.WHITE,
            Triple("Overnight Low", WeatherFormatters.formatTemp(day.lowC, units), "Coldest at 06:00") to theme.rainAccent,
            Triple(
                "Feels Like",
                "${WeatherFormatters.formatTempShort(feelsMin, units)} – ${WeatherFormatters.formatTempShort(feelsMax, units)}",
                if (day.rainChance >= 60) "Damp chill factor" else "Steady comfort",
            ) to theme.textPrimary,
            Triple("Road & Frost", frostTitle, frostDetail) to frostColor,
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
                        tr.right,
                        tr.bottom,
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

            val tp = dp(11f).coerceAtMost(tileH * 0.14f)
            val lblPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (idx == 0) Color.parseColor("#FEF3C7") else theme.textSecondary
                textSize = (tileH * 0.145f).coerceIn(dp(9.5f), dp(12.5f))
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = valColor
                textSize = (tileH * 0.24f).coerceIn(dp(12.5f), dp(21f))
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val detPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (idx == 0) Color.parseColor("#FEF3C7") else theme.textDetail
                textSize = (tileH * 0.14f).coerceIn(dp(9f), dp(12f))
            }

            val maxValChars = ((tileW - tp * 2f) / (valPaint.textSize * 0.56f)).toInt().coerceAtLeast(10)
            val maxDetChars = ((tileW - tp * 2f) / (detPaint.textSize * 0.56f)).toInt().coerceAtLeast(12)
            val clippedVal = if (info.second.length > maxValChars) info.second.take(maxValChars - 1) + "…" else info.second
            val clippedDet = if (info.third.length > maxDetChars) info.third.take(maxDetChars - 1) + "…" else info.third

            canvas.drawText(info.first, tr.left + tp, tr.top + tp + lblPaint.textSize * 0.85f, lblPaint)
            canvas.drawText(clippedVal, tr.left + tp, tr.centerY() + valPaint.textSize * 0.34f, valPaint)
            canvas.drawText(clippedDet, tr.left + tp, tr.bottom - tp * 0.72f, detPaint)
        }
    }

    private fun drawOneUiSurfaceCard(canvas: Canvas, rect: RectF, corner: Float, theme: CarUiTheme) {
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.cardBg }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.cardStroke
            style = Paint.Style.STROKE
            strokeWidth = dp(1f)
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

        val cx = safe.centerX()
        val cy = safe.centerY()
        val radius = min(safe.width(), safe.height()) * 0.46f
        val provider = MockWeatherRepository.provider.value

        MockWeatherRepository.refreshRadarIfNeeded(theme.isDark)
        val bundle = MockWeatherRepository.radarBundle.value
        val hasLiveBitmap = bundle != null &&
            bundle.cityId == city.id &&
            bundle.provider == provider &&
            bundle.isDark == theme.isDark &&
            !bundle.bitmap.isRecycled

        if (hasLiveBitmap && bundle != null) {
            val bmp = bundle.bitmap
            val scale = max(safe.width() / bmp.width.toFloat(), safe.height() / bmp.height.toFloat())
            val drawW = bmp.width * scale
            val drawH = bmp.height * scale
            val dst = RectF(
                cx - drawW * 0.5f,
                cy - drawH * 0.5f,
                cx + drawW * 0.5f,
                cy + drawH * 0.5f,
            )
            canvas.save()
            canvas.clipRect(safe)
            canvas.drawBitmap(bmp, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
            canvas.restore()
        } else {
            val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = theme.radarGrid
                strokeWidth = dp(1f)
            }
            val step = dp(42f)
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
                strokeWidth = dp(3f)
                strokeCap = Paint.Cap.ROUND
                style = Paint.Style.STROKE
            }
            val roadSecondary = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = theme.radarRoadSecondary
                strokeWidth = dp(1.6f)
                style = Paint.Style.STROKE
            }
            canvas.drawLine(cx - radius * 0.15f, safe.top, cx + radius * 0.18f, safe.bottom, roadPrimary)
            canvas.drawLine(safe.left, cy + radius * 0.12f, safe.right, cy - radius * 0.18f, roadPrimary)
            canvas.drawCircle(cx, cy, radius * 0.62f, roadSecondary)
        }

        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.radarRing
            style = Paint.Style.STROKE
            strokeWidth = dp(1.2f)
            pathEffect = DashPathEffect(floatArrayOf(dp(5f), dp(6f)), 0f)
        }
        canvas.drawCircle(cx, cy, radius * 0.42f, ringPaint)
        canvas.drawCircle(cx, cy, radius * 0.84f, ringPaint)

        val cycle = (animTick * 0.6f) % 1.0f
        val offsetMin = -30 + (cycle * 120f).toInt()
        val drift = (offsetMin / 60f) * radius * 0.65f
        val peak = city.nowcast60m.maxOfOrNull { it.mmPerHour } ?: 0.0

        if (!hasLiveBitmap && peak > 0.15) {
            val cells = listOf(
                Triple(-0.32f, 0.25f, if (peak >= 6.5) 1.0f else 0.72f),
                Triple(-0.62f, 0.52f, 0.65f),
                Triple(0.28f, -0.35f, 0.45f),
            )
            val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            for ((ox, oy, intensity) in cells) {
                val sx = cx + ox * radius + drift * 0.9f
                val sy = cy + oy * radius - drift * 0.55f
                val cr = radius * (0.42f + intensity * 0.18f)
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

        // Vehicle Chevron
        val discBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.vehicleDiscBg }
        val discRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2563EB")
            style = Paint.Style.STROKE
            strokeWidth = dp(2.8f)
        }
        val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#2563EB") }
        val r = dp(13f)
        canvas.drawCircle(cx, cy, r, discBg)
        canvas.drawCircle(cx, cy, r, discRing)
        val chevron = Path().apply {
            moveTo(cx, cy - r * 0.52f)
            lineTo(cx + r * 0.42f, cy + r * 0.38f)
            lineTo(cx, cy + r * 0.18f)
            lineTo(cx - r * 0.42f, cy + r * 0.38f)
            close()
        }
        canvas.drawPath(chevron, arrowPaint)

        // Floating One UI Radar HUD Card at Bottom
        val hudPad = dp(14f)
        val hudH = dp(52f)
        val hudRect = RectF(
            safe.left + hudPad,
            safe.bottom - hudPad - hudH,
            safe.right - hudPad,
            safe.bottom - hudPad,
        )
        val hudBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.hudBg }
        val hudBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.hudStroke
            style = Paint.Style.STROKE
            strokeWidth = dp(1f)
        }
        canvas.drawRoundRect(hudRect, dp(18f), dp(18f), hudBg)
        canvas.drawRoundRect(hudRect, dp(18f), dp(18f), hudBorder)

        val offsetLabel = if (hasLiveBitmap && bundle != null) {
            bundle.frameLabel
        } else {
            when {
                offsetMin in -2..2 -> "Now"
                offsetMin > 0 -> "+$offsetMin min"
                else -> "$offsetMin min"
            }
        }
        val hudTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textPrimary
            textSize = dp(14f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val hudSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.rainAccent
            textSize = dp(13f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val textY = hudRect.centerY() + hudTitle.textSize * 0.35f
        canvas.drawText(
            "${provider.radarLabel} · ${city.name} (${city.rainSummaryHeadline})",
            hudRect.left + dp(16f),
            textY,
            hudTitle,
        )
        canvas.drawText(
            "$offsetLabel · ${WeatherFormatters.formatRainRate(city.rainRateMmH, units)}",
            hudRect.right - dp(16f),
            textY,
            hudSub,
        )
    }

    private fun drawOneUiWeatherGlyph(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        size: Float,
        condition: WeatherCondition,
        onLightSurface: Boolean = false,
    ) {
        val r = size * 0.5f

        if (condition == WeatherCondition.CLEAR || condition == WeatherCondition.PARTLY_CLOUDY) {
            val sunX = if (condition == WeatherCondition.CLEAR) cx else cx + r * 0.34f
            val sunY = if (condition == WeatherCondition.CLEAR) cy else cy - r * 0.28f
            val sunR = if (condition == WeatherCondition.CLEAR) r * 0.55f else r * 0.36f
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

        if (condition == WeatherCondition.DRIZZLE ||
            condition == WeatherCondition.RAIN ||
            condition == WeatherCondition.HEAVY_RAIN ||
            condition == WeatherCondition.THUNDERSTORM
        ) {
            val dropPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor(if (onLightSurface) "#0284C7" else "#38BDF8")
                strokeWidth = (size * 0.068f).coerceAtLeast(dp(2.2f))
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
