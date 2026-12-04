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
 * Renders a native Samsung One UI Weather & Animated Rain Radar GUI directly onto
 * Android Auto's SurfaceCallback canvas inside MapWithContentTemplate.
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
            // Host may not support surface callbacks on lower API levels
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

                val safeRect = if (visibleArea.width() > 80 && visibleArea.height() > 80) {
                    RectF(visibleArea)
                } else {
                    RectF(0f, 0f, surfaceWidth.toFloat(), surfaceHeight.toFloat())
                }

                when (mode) {
                    CarCanvasMode.ONE_UI_DASHBOARD -> drawOneUiDashboard(canvas, safeRect, city, units)
                    CarCanvasMode.RAIN_RADAR -> drawRainRadar(canvas, safeRect, city, units)
                }
            }
        } catch (_: Exception) {
            // Surface may be transitioning; skip frame safely
        } finally {
            if (canvas != null) {
                try {
                    targetSurface.unlockCanvasAndPost(canvas)
                } catch (_: Exception) {
                    // Ignore unlock failure on destroyed surface
                }
            }
        }
    }

    private fun drawOneUiDashboard(
        canvas: Canvas,
        safe: RectF,
        city: WeatherCityData,
        units: UnitSystem,
    ) {
        // 1. Deep One UI Obsidian Backdrop across entire surface
        canvas.drawColor(Color.parseColor("#090C11"))

        val pad = dp(14f).coerceAtMost(min(safe.width(), safe.height()) * 0.05f)
        val gap = dp(12f).coerceAtMost(safe.height() * 0.04f)
        val contentLeft = safe.left + pad
        val contentRight = safe.right - pad
        val contentTop = safe.top + pad
        val contentBottom = safe.bottom - pad
        val contentW = (contentRight - contentLeft).coerceAtLeast(120f)
        val contentH = (contentBottom - contentTop).coerceAtLeast(120f)

        val heroH = contentH * 0.48f
        val heroRect = RectF(contentLeft, contentTop, contentRight, contentTop + heroH)
        val nowcastRect = RectF(contentLeft, heroRect.bottom + gap, contentRight, contentBottom)
        val corner = dp(24f).coerceAtMost(heroH * 0.22f)

        // 2. Top One UI Atmospheric Weather Hero Card
        val (skyStart, skyMid, skyEnd) = when (city.condition) {
            WeatherCondition.THUNDERSTORM -> Triple("#17233D", "#1E3156", "#0F172A")
            WeatherCondition.HEAVY_RAIN -> Triple("#162B4D", "#1E3A66", "#101E35")
            WeatherCondition.RAIN -> Triple("#1C4070", "#22518A", "#152E52")
            WeatherCondition.DRIZZLE -> Triple("#27496E", "#2F5A87", "#1C3552")
            WeatherCondition.CLEAR, WeatherCondition.PARTLY_CLOUDY -> Triple("#1E63B8", "#2B7BD6", "#184A8C")
            else -> Triple("#2E435C", "#3A5270", "#203045")
        }

        val heroPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                heroRect.left,
                heroRect.top,
                heroRect.right,
                heroRect.bottom,
                intArrayOf(
                    Color.parseColor(skyStart),
                    Color.parseColor(skyMid),
                    Color.parseColor(skyEnd),
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(heroRect, corner, corner, heroPaint)

        // Animated rain streaks clipped inside Hero Card when raining
        val isRainy = city.condition == WeatherCondition.RAIN ||
            city.condition == WeatherCondition.HEAVY_RAIN ||
            city.condition == WeatherCondition.DRIZZLE ||
            city.condition == WeatherCondition.THUNDERSTORM
        if (isRainy) {
            canvas.save()
            val clipPath = Path().apply { addRoundRect(heroRect, corner, corner, Path.Direction.CW) }
            canvas.clipPath(clipPath)
            val streakPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(82, 186, 230, 253)
                strokeWidth = dp(1.8f)
                strokeCap = Paint.Cap.ROUND
            }
            val streakCount = if (city.condition == WeatherCondition.HEAVY_RAIN || city.condition == WeatherCondition.THUNDERSTORM) 12 else 7
            for (i in 0 until streakCount) {
                val fracX = ((i + 0.5f) / streakCount)
                val sx = heroRect.left + fracX * heroRect.width()
                val speed = 1.1f + (i % 3) * 0.35f
                val progress = ((animTick * speed + i * 0.37f) % 1.25f) - 0.15f
                val sy = heroRect.top + progress * heroRect.height()
                val len = dp(22f)
                canvas.drawLine(sx, sy, sx - len * 0.25f, sy + len, streakPaint)
            }
            canvas.restore()
        }

        // Hero Card Inner Layout
        val innerPad = dp(18f).coerceAtMost(heroH * 0.14f)
        val heroTextLeft = heroRect.left + innerPad

        val cityPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = (heroH * 0.135f).coerceIn(dp(15f), dp(24f))
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(210, 219, 234, 254)
            textSize = (heroH * 0.088f).coerceIn(dp(11f), dp(16f))
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val tempPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = (heroH * 0.42f).coerceIn(dp(34f), dp(74f))
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val condPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = (heroH * 0.125f).coerceIn(dp(13f), dp(21f))
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

        val topY = heroRect.top + innerPad + cityPaint.textSize * 0.85f
        canvas.drawText("${city.name} · ${city.region}", heroTextLeft, topY, cityPaint)
        canvas.drawText(city.routeCorridor, heroTextLeft, topY + subPaint.textSize * 1.35f, subPaint)

        val tempY = heroRect.bottom - innerPad - subPaint.textSize * 1.6f
        val tempStr = WeatherFormatters.formatTempShort(city.tempC, units)
        canvas.drawText(tempStr, heroTextLeft, tempY, tempPaint)

        val tempWidth = tempPaint.measureText(tempStr)
        val condX = heroTextLeft + tempWidth + dp(14f)
        canvas.drawText(city.conditionLabel, condX, tempY - condPaint.textSize * 1.25f, condPaint)
        val feelsLine = "Feels ${WeatherFormatters.formatTempShort(city.feelsLikeC, units)} · H ${
            WeatherFormatters.formatTempShort(city.highC, units)
        } / L ${WeatherFormatters.formatTempShort(city.lowC, units)}"
        canvas.drawText(feelsLine, condX, tempY - dp(2f), subPaint)

        // Bottom advisory line inside Hero Card
        val advisoryPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FCD34D")
            textSize = (heroH * 0.088f).coerceIn(dp(11f), dp(15f))
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText(
            "Road ${city.roadCondition} · Wipers ${city.wiperRecommendation}",
            heroTextLeft,
            heroRect.bottom - innerPad * 0.65f,
            advisoryPaint,
        )

        // Right-side Custom One UI Weather Glyph
        val iconSize = (heroH * 0.48f).coerceAtMost(contentW * 0.22f)
        val iconCx = heroRect.right - innerPad - iconSize * 0.55f
        val iconCy = heroRect.centerY() - dp(4f)
        drawOneUiWeatherGlyph(canvas, iconCx, iconCy, iconSize, city.condition)

        // 3. Bottom One UI 60-Minute Rain Nowcast Card
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#151A23")
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(26, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = dp(1f)
        }
        canvas.drawRoundRect(nowcastRect, corner, corner, cardPaint)
        canvas.drawRoundRect(nowcastRect, corner, corner, borderPaint)

        val ncPad = dp(16f).coerceAtMost(nowcastRect.height() * 0.12f)
        val ncLeft = nowcastRect.left + ncPad
        val ncRight = nowcastRect.right - ncPad
        val ncH = nowcastRect.height()

        val headlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = (ncH * 0.135f).coerceIn(dp(14f), dp(22f))
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#94A3B8")
            textSize = (ncH * 0.088f).coerceIn(dp(10f), dp(14f))
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val accentMetaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#38BDF8")
            textSize = (ncH * 0.095f).coerceIn(dp(11f), dp(15f))
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }

        val headerY = nowcastRect.top + ncPad + headlinePaint.textSize * 0.85f
        canvas.drawText(city.rainSummaryHeadline, ncLeft, headerY, headlinePaint)

        val peakRate = city.nowcast60m.maxOfOrNull { it.mmPerHour } ?: 0.0
        canvas.drawText(
            "Peak ${WeatherFormatters.formatRainRate(peakRate, units)}",
            ncRight,
            headerY,
            accentMetaPaint,
        )

        // Bar Chart Area
        val chartTop = headerY + dp(14f)
        val footerHeight = metaPaint.textSize * 2.8f
        val chartBottom = (nowcastRect.bottom - ncPad - footerHeight).coerceAtLeast(chartTop + dp(28f))
        val chartH = (chartBottom - chartTop).coerceAtLeast(24f)

        // Subtle dashed Moderate / Heavy reference lines
        val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(36, 148, 163, 184)
            strokeWidth = dp(1f)
            pathEffect = DashPathEffect(floatArrayOf(dp(5f), dp(5f)), 0f)
        }
        canvas.drawLine(ncLeft, chartTop + chartH * 0.15f, ncRight, chartTop + chartH * 0.15f, guidePaint)
        canvas.drawLine(ncLeft, chartTop + chartH * 0.55f, ncRight, chartTop + chartH * 0.55f, guidePaint)

        val points = city.nowcast60m
        val maxRate = max(8.0, peakRate)
        val barCount = points.size.coerceAtLeast(1)
        val barGap = dp(7f)
        val barWidth = ((ncRight - ncLeft) - barGap * (barCount - 1)) / barCount
        val barRadius = dp(6f).coerceAtMost(barWidth * 0.45f)

        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        points.forEachIndexed { idx, pt ->
            val frac = if (pt.mmPerHour < 0.1) 0.09f else (pt.mmPerHour / maxRate).toFloat().coerceIn(0.16f, 1.0f)
            val bh = chartH * frac
            val bx = ncLeft + idx * (barWidth + barGap)
            barPaint.color = when {
                pt.mmPerHour >= 6.5 -> Color.parseColor("#FBBF24")
                pt.mmPerHour >= 2.2 -> Color.parseColor("#3B82F6")
                pt.mmPerHour >= 0.15 -> Color.parseColor("#38BDF8")
                else -> Color.parseColor("#2A3446")
            }
            val rect = RectF(bx, chartBottom - bh, bx + barWidth, chartBottom)
            canvas.drawRoundRect(rect, barRadius, barRadius, barPaint)
        }

        // X-axis Time Labels
        val axisY = chartBottom + metaPaint.textSize * 1.2f
        val axisLabels = listOf("Now", "+15m", "+30m", "+45m", "+60m")
        axisLabels.forEachIndexed { idx, label ->
            val alignPaint = Paint(metaPaint).apply {
                textAlign = when (idx) {
                    0 -> Paint.Align.LEFT
                    axisLabels.lastIndex -> Paint.Align.RIGHT
                    else -> Paint.Align.CENTER
                }
            }
            val lx = ncLeft + (ncRight - ncLeft) * (idx.toFloat() / (axisLabels.size - 1))
            canvas.drawText(label, lx, axisY, alignPaint)
        }

        // Bottom Driving Summary Footer
        val footerY = nowcastRect.bottom - ncPad * 0.65f
        val footerText = "Vis ${WeatherFormatters.formatDistance(city.visibilityKm, units)} · Wind ${
            WeatherFormatters.formatSpeed(city.windKmh, units)
        } ${city.windDirection} · Humidity ${city.humidity}% · Tap Live Radar for map"
        canvas.drawText(footerText, ncLeft, footerY, metaPaint)
    }

    private fun drawRainRadar(
        canvas: Canvas,
        safe: RectF,
        city: WeatherCityData,
        units: UnitSystem,
    ) {
        // 1. Deep Automotive Radar Canvas
        canvas.drawColor(Color.parseColor("#0C121D"))

        val cx = safe.centerX()
        val cy = safe.centerY()
        val radius = min(safe.width(), safe.height()) * 0.45f

        // Subtle Grid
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

        // Stylized Highway Corridors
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

        // Range Rings
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(65, 148, 163, 184)
            style = Paint.Style.STROKE
            strokeWidth = dp(1.2f)
            pathEffect = DashPathEffect(floatArrayOf(dp(5f), dp(6f)), 0f)
        }
        canvas.drawCircle(cx, cy, radius * 0.42f, ringPaint)
        canvas.drawCircle(cx, cy, radius * 0.84f, ringPaint)

        // 2. Animated Doppler Storm Cells (-30m to +90m sweep)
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

        // 3. Vehicle Heading Chevron at Center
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

        // 4. Floating One UI Radar HUD Pill at Bottom of Safe Area
        val hudPad = dp(14f)
        val hudH = dp(52f)
        val hudRect = RectF(
            safe.left + hudPad,
            safe.bottom - hudPad - hudH,
            safe.right - hudPad,
            safe.bottom - hudPad,
        )
        val hudBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(225, 21, 26, 35) }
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
        canvas.drawText("Rain Radar · ${city.name}", hudRect.left + dp(16f), textY, hudTitle)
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

        // Sun glow for Clear / Partly Cloudy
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

        // Sculpted One UI Cloud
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

        // Raindrops
        if (condition == WeatherCondition.DRIZZLE ||
            condition == WeatherCondition.RAIN ||
            condition == WeatherCondition.HEAVY_RAIN ||
            condition == WeatherCondition.THUNDERSTORM
        ) {
            val dropPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#38BDF8")
                strokeWidth = (size * 0.068f).coerceAtLeast(dp(2.5f))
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

        // Lightning Bolt for Thunderstorm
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
