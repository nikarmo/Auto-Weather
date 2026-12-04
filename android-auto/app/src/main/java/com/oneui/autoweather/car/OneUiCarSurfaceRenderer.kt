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
 * Full-screen Samsung One UI Multi-Tile Weather Dashboard & Animated Doppler Rain Radar
 * rendered natively on Android Auto's SurfaceCallback inside NavigationTemplate (no host side pane).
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
            val delayMs = if (MockWeatherRepository.canvasMode.value == CarCanvasMode.RAIN_RADAR) {
                65L
            } else {
                90L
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

                val safeRect = if (visibleArea.width() > 100 && visibleArea.height() > 100) {
                    RectF(visibleArea)
                } else {
                    RectF(0f, 0f, surfaceWidth.toFloat(), surfaceHeight.toFloat())
                }

                when (mode) {
                    CarCanvasMode.ONE_UI_DASHBOARD -> drawOneUiBentoDashboard(canvas, safeRect, city, units)
                    CarCanvasMode.RAIN_RADAR -> drawRainRadar(canvas, safeRect, city, units)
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
     * Full-Screen 2x2 Samsung One UI Multi-Tile Dashboard:
     * - Top-Left: Weather Hero Tile (Dynamic sky + rain streaks + giant temp + icon)
     * - Top-Right: 60-Minute Rain Forecast Bar Chart Tile
     * - Bottom-Left: 2x2 Driving Conditions Tiles (Road/Wipers, Visibility, Wind/Gusts, Humidity/Dew)
     * - Bottom-Right: Next 5 Hours Rain Strip + Driving Advisory Tile
     */
    private fun drawOneUiBentoDashboard(
        canvas: Canvas,
        safe: RectF,
        city: WeatherCityData,
        units: UnitSystem,
    ) {
        canvas.drawColor(Color.parseColor("#090C11"))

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
            // 2-Column x 2-Row Widescreen Android Auto Bento Grid
            val leftColW = (totalW - gap) * 0.46f
            val topRowH = (totalH - gap) * 0.51f

            val heroRect = RectF(left, top, left + leftColW, top + topRowH)
            val nowcastRect = RectF(heroRect.right + gap, top, right, top + topRowH)
            val drivingRect = RectF(left, heroRect.bottom + gap, left + leftColW, bottom)
            val hourlyRect = RectF(heroRect.right + gap, nowcastRect.bottom + gap, right, bottom)

            drawHeroTile(canvas, heroRect, corner, city, units)
            drawNowcastTile(canvas, nowcastRect, corner, city, units)
            drawDrivingTilesGrid(canvas, drivingRect, corner, gap * 0.8f, city, units)
            drawHourlyTile(canvas, hourlyRect, corner, city, units)
        } else {
            // Compact vertical/square fallback (Hero + 60-Min Rain + Driving Strip)
            val h1 = (totalH - gap * 2f) * 0.38f
            val h2 = (totalH - gap * 2f) * 0.34f
            val heroRect = RectF(left, top, right, top + h1)
            val nowcastRect = RectF(left, heroRect.bottom + gap, right, heroRect.bottom + gap + h2)
            val drivingRect = RectF(left, nowcastRect.bottom + gap, right, bottom)

            drawHeroTile(canvas, heroRect, corner, city, units)
            drawNowcastTile(canvas, nowcastRect, corner, city, units)
            drawDrivingTilesGrid(canvas, drivingRect, corner, gap * 0.75f, city, units)
        }
    }

    private fun drawHeroTile(
        canvas: Canvas,
        rect: RectF,
        corner: Float,
        city: WeatherCityData,
        units: UnitSystem,
    ) {
        val (skyStart, skyMid, skyEnd) = when (city.condition) {
            WeatherCondition.THUNDERSTORM -> Triple("#17233D", "#1E3156", "#0F172A")
            WeatherCondition.HEAVY_RAIN -> Triple("#162B4D", "#1E3A66", "#101E35")
            WeatherCondition.RAIN -> Triple("#1C4070", "#22518A", "#152E52")
            WeatherCondition.DRIZZLE -> Triple("#27496E", "#2F5A87", "#1C3552")
            WeatherCondition.CLEAR, WeatherCondition.PARTLY_CLOUDY -> Triple("#1E63B8", "#2B7BD6", "#184A8C")
            else -> Triple("#2E435C", "#3A5270", "#203045")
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

        // Subtle falling rain streaks when rainy
        val isRainy = city.condition == WeatherCondition.RAIN ||
            city.condition == WeatherCondition.HEAVY_RAIN ||
            city.condition == WeatherCondition.DRIZZLE ||
            city.condition == WeatherCondition.THUNDERSTORM
        if (isRainy) {
            canvas.save()
            canvas.clipPath(Path().apply { addRoundRect(rect, corner, corner, Path.Direction.CW) })
            val streakPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(78, 186, 230, 253)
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
            color = Color.argb(215, 219, 234, 254)
            textSize = (h * 0.088f).coerceIn(dp(10f), dp(14f))
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val tempPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = (h * 0.42f).coerceIn(dp(30f), dp(66f))
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val condPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = (h * 0.115f).coerceIn(dp(12f), dp(18f))
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

        val tx = rect.left + p
        val topY = rect.top + p + cityPaint.textSize * 0.85f
        canvas.drawText(city.name, tx, topY, cityPaint)
        canvas.drawText(city.routeCorridor, tx, topY + subPaint.textSize * 1.35f, subPaint)

        val tempY = rect.bottom - p - subPaint.textSize * 1.35f
        val tempStr = WeatherFormatters.formatTempShort(city.tempC, units)
        canvas.drawText(tempStr, tx, tempY, tempPaint)

        val condY = rect.bottom - p * 0.72f
        val feelsLine = "${city.conditionLabel} · Feels ${
            WeatherFormatters.formatTempShort(city.feelsLikeC, units)
        } · H ${WeatherFormatters.formatTempShort(city.highC, units)} / L ${
            WeatherFormatters.formatTempShort(city.lowC, units)
        }"
        canvas.drawText(feelsLine, tx, condY, subPaint)

        // Sculpted One UI Weather Icon on Right
        val iconSize = (h * 0.46f).coerceAtMost(rect.width() * 0.28f)
        drawOneUiWeatherGlyph(
            canvas,
            rect.right - p - iconSize * 0.52f,
            rect.centerY() - dp(4f),
            iconSize,
            city.condition,
        )

        // Subtle Rain Rate top-right
        val ratePaint = Paint(condPaint).apply {
            color = Color.parseColor("#7DD3FC")
            textSize = subPaint.textSize
            textAlign = Paint.Align.RIGHT
        }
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
    ) {
        drawOneUiSurfaceCard(canvas, rect, corner)

        val p = dp(14f).coerceAtMost(rect.height() * 0.11f)
        val h = rect.height()
        val left = rect.left + p
        val right = rect.right - p

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = (h * 0.125f).coerceIn(dp(12f), dp(20f))
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#94A3B8")
            textSize = (h * 0.085f).coerceIn(dp(9.5f), dp(13.5f))
        }
        val peakPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#38BDF8")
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
            color = Color.argb(38, 148, 163, 184)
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
                pt.mmPerHour >= 6.5 -> Color.parseColor("#FBBF24")
                pt.mmPerHour >= 2.2 -> Color.parseColor("#3B82F6")
                pt.mmPerHour >= 0.15 -> Color.parseColor("#38BDF8")
                else -> Color.parseColor("#2A3446")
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

    /**
     * 2x2 One UI Driving Conditions Tile Grid:
     * 1) Road Surface & Wipers  2) Visibility
     * 3) Wind & Gusts           4) Humidity & Dew Point
     */
    private fun drawDrivingTilesGrid(
        canvas: Canvas,
        rect: RectF,
        corner: Float,
        gap: Float,
        city: WeatherCityData,
        units: UnitSystem,
    ) {
        val tileW = (rect.width() - gap) * 0.5f
        val tileH = (rect.height() - gap) * 0.5f
        val subCorner = (corner * 0.85f).coerceAtMost(min(tileW, tileH) * 0.28f)

        val roadAccent = when (city.roadCondition) {
            "Standing Water" -> Color.parseColor("#F59E0B")
            "Wet" -> Color.parseColor("#38BDF8")
            "Damp" -> Color.parseColor("#60A5FA")
            else -> Color.parseColor("#34D399")
        }
        val visStatus = when {
            city.visibilityKm < 5.0 -> "Reduced"
            city.visibilityKm < 9.0 -> "Moderate"
            else -> "Clear"
        }

        val tiles = listOf(
            Triple("Road Surface", city.roadCondition, "Wipers: ${city.wiperRecommendation}") to roadAccent,
            Triple("Visibility", WeatherFormatters.formatDistance(city.visibilityKm, units), visStatus) to Color.parseColor("#38BDF8"),
            Triple("Wind", WeatherFormatters.formatSpeed(city.windKmh, units), "${city.windDirection} · Gusts ${WeatherFormatters.formatSpeed(city.windGustKmh, units)}") to Color.parseColor("#60A5FA"),
            Triple("Humidity", "${city.humidity}%", "Dew pt ${WeatherFormatters.formatTempShort(city.dewPointC, units)}") to Color.parseColor("#38BDF8"),
        )

        tiles.forEachIndexed { idx, (info, accent) ->
            val col = idx % 2
            val row = idx / 2
            val tx = rect.left + col * (tileW + gap)
            val ty = rect.top + row * (tileH + gap)
            val tr = RectF(tx, ty, tx + tileW, ty + tileH)

            drawOneUiSurfaceCard(canvas, tr, subCorner)

            val pad = dp(11f).coerceAtMost(tileH * 0.15f)
            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#94A3B8")
                textSize = (tileH * 0.16f).coerceIn(dp(9.5f), dp(13f))
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (idx == 0) accent else Color.WHITE
                textSize = (tileH * 0.28f).coerceIn(dp(13f), dp(22f))
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val detailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#CBD5E1")
                textSize = (tileH * 0.15f).coerceIn(dp(9f), dp(12.5f))
            }

            canvas.drawText(info.first, tr.left + pad, tr.top + pad + labelPaint.textSize * 0.85f, labelPaint)
            canvas.drawText(info.second, tr.left + pad, tr.centerY() + valuePaint.textSize * 0.36f, valuePaint)
            canvas.drawText(info.third, tr.left + pad, tr.bottom - pad * 0.72f, detailPaint)
        }
    }

    /**
     * Bottom-Right One UI Tile: Next 5 Hours Rain Strip + Driving Safety Advisory
     */
    private fun drawHourlyTile(
        canvas: Canvas,
        rect: RectF,
        corner: Float,
        city: WeatherCityData,
        units: UnitSystem,
    ) {
        drawOneUiSurfaceCard(canvas, rect, corner)

        val p = dp(14f).coerceAtMost(rect.height() * 0.11f)
        val h = rect.height()
        val left = rect.left + p
        val right = rect.right - p

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = (h * 0.125f).coerceIn(dp(12f), dp(19f))
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#94A3B8")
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

        val slotBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1D2432") }
        val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#94A3B8")
            textSize = (slotH * 0.15f).coerceIn(dp(9f), dp(12.5f))
            textAlign = Paint.Align.CENTER
        }
        val tempPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = (slotH * 0.22f).coerceIn(dp(12f), dp(17f))
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val chancePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#38BDF8")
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
            drawOneUiWeatherGlyph(canvas, cx, sr.top + slotH * 0.44f, glyphSize, slot.condition)

            canvas.drawText(
                WeatherFormatters.formatTempShort(slot.tempC, units),
                cx,
                sr.bottom - chancePaint.textSize * 1.45f - dp(4f),
                tempPaint,
            )
            canvas.drawText("${slot.rainChance}%", cx, sr.bottom - dp(6f), chancePaint)
        }

        // Bottom Driving Advisory Line
        val advPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FCD34D")
            textSize = (h * 0.088f).coerceIn(dp(10f), dp(13.5f))
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val advText = city.drivingAdvisory
        val maxChars = ((right - left) / (advPaint.textSize * 0.54f)).toInt().coerceAtLeast(24)
        val clippedAdv = if (advText.length > maxChars) advText.take(maxChars - 1) + "…" else advText
        canvas.drawText(clippedAdv, left, rect.bottom - p * 0.65f, advPaint)
    }

    private fun drawOneUiSurfaceCard(canvas: Canvas, rect: RectF, corner: Float) {
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#151A23") }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(24, 255, 255, 255)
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
    ) {
        canvas.drawColor(Color.parseColor("#0C121D"))

        val cx = safe.centerX()
        val cy = safe.centerY()
        val radius = min(safe.width(), safe.height()) * 0.46f

        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(20, 148, 163, 184)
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
            color = Color.argb(95, 148, 163, 184)
            strokeWidth = dp(3f)
            strokeCap = Paint.Cap.ROUND
            style = Paint.Style.STROKE
        }
        val roadSecondary = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(52, 148, 163, 184)
            strokeWidth = dp(1.6f)
            style = Paint.Style.STROKE
        }
        canvas.drawLine(cx - radius * 0.15f, safe.top, cx + radius * 0.18f, safe.bottom, roadPrimary)
        canvas.drawLine(safe.left, cy + radius * 0.12f, safe.right, cy - radius * 0.18f, roadPrimary)
        canvas.drawCircle(cx, cy, radius * 0.62f, roadSecondary)

        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(65, 148, 163, 184)
            style = Paint.Style.STROKE
            strokeWidth = dp(1.2f)
            pathEffect = DashPathEffect(floatArrayOf(dp(5f), dp(6f)), 0f)
        }
        canvas.drawCircle(cx, cy, radius * 0.42f, ringPaint)
        canvas.drawCircle(cx, cy, radius * 0.84f, ringPaint)

        // Animated Doppler Storm Cells (-30m to +90m sweep)
        val cycle = (animTick * 0.6f) % 1.0f
        val offsetMin = -30 + (cycle * 120f).toInt()
        val drift = (offsetMin / 60f) * radius * 0.65f
        val peak = city.nowcast60m.maxOfOrNull { it.mmPerHour } ?: 0.0

        if (peak > 0.15) {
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
        val discBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0B0E14") }
        val discRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#3B82F6")
            style = Paint.Style.STROKE
            strokeWidth = dp(2.8f)
        }
        val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#3B82F6") }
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
        val hudBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(230, 21, 26, 35) }
        val hudBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(36, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = dp(1f)
        }
        canvas.drawRoundRect(hudRect, dp(18f), dp(18f), hudBg)
        canvas.drawRoundRect(hudRect, dp(18f), dp(18f), hudBorder)

        val offsetLabel = when {
            offsetMin in -2..2 -> "Now"
            offsetMin > 0 -> "+$offsetMin min"
            else -> "$offsetMin min"
        }
        val hudTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = dp(14f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val hudSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#38BDF8")
            textSize = dp(13f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val textY = hudRect.centerY() + hudTitle.textSize * 0.35f
        canvas.drawText("Rain Radar · ${city.name} (${city.rainSummaryHeadline})", hudRect.left + dp(16f), textY, hudTitle)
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

        val cloudColorTop = if (condition == WeatherCondition.THUNDERSTORM || condition == WeatherCondition.HEAVY_RAIN) {
            Color.parseColor("#CBD5E1")
        } else {
            Color.WHITE
        }
        val cloudColorBot = if (condition == WeatherCondition.THUNDERSTORM || condition == WeatherCondition.HEAVY_RAIN) {
            Color.parseColor("#64748B")
        } else {
            Color.parseColor("#CBD5E1")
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
                color = Color.parseColor("#38BDF8")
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
            val boltPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FBBF24") }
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
