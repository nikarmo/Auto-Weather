package com.nikarmo.autoweather.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nikarmo.autoweather.R
import com.nikarmo.autoweather.data.WeatherCondition
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class MobileTab {
    NOW,
    RADAR,
    FORECAST,
    PLACES,
}

data class MobilePalette(
    val isDark: Boolean,
    val bg: Color,
    val headerBg: Color,
    val bottomBarBg: Color,
    val cardBg: Color,
    val cardBorder: Color,
    val slotBg: Color,
    val slotSelectedBg: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accentBlue: Color,
    val accentSky: Color,
    val accentAmber: Color,
    val accentEmerald: Color,
    val divider: Color,
    val dryBar: Color,
    val trackBg: Color,
    val activeTabBg: Color,
    val activeTabContent: Color,
    val inactiveTabContent: Color,
)

fun resolveMobilePalette(isDark: Boolean): MobilePalette {
    return if (isDark) {
        MobilePalette(
            isDark = true,
            bg = Color(0xFF090C11),
            headerBg = Color(0xFF0E1219),
            bottomBarBg = Color(0xFF0E1219),
            cardBg = Color(0xFF151A23),
            cardBorder = Color(0x14FFFFFF),
            slotBg = Color(0xFF1C2330),
            slotSelectedBg = Color(0x2E38BDF8),
            textPrimary = Color(0xFFF4F7FB),
            textSecondary = Color(0xFF94A3B8),
            textMuted = Color(0xFF64748B),
            accentBlue = Color(0xFF2563EB),
            accentSky = Color(0xFF38BDF8),
            accentAmber = Color(0xFFFBBF24),
            accentEmerald = Color(0xFF34D399),
            divider = Color(0x14FFFFFF),
            dryBar = Color(0xFF2C3648),
            trackBg = Color(0x1AFFFFFF),
            activeTabBg = Color(0x263B82F6),
            activeTabContent = Color(0xFF38BDF8),
            inactiveTabContent = Color(0xFF94A3B8),
        )
    } else {
        MobilePalette(
            isDark = false,
            bg = Color(0xFFF1F4F9),
            headerBg = Color(0xFFFFFFFF),
            bottomBarBg = Color(0xFFFFFFFF),
            cardBg = Color(0xFFFFFFFF),
            cardBorder = Color(0x140F172A),
            slotBg = Color(0xFFF3F6FA),
            slotSelectedBg = Color(0x1F2563EB),
            textPrimary = Color(0xFF0F172A),
            textSecondary = Color(0xFF475569),
            textMuted = Color(0xFF64748B),
            accentBlue = Color(0xFF2563EB),
            accentSky = Color(0xFF0284C7),
            accentAmber = Color(0xFFD97706),
            accentEmerald = Color(0xFF059669),
            divider = Color(0x120F172A),
            dryBar = Color(0xFFDCE4F0),
            trackBg = Color(0x140F172A),
            activeTabBg = Color(0xFFEFF6FF),
            activeTabContent = Color(0xFF2563EB),
            inactiveTabContent = Color(0xFF64748B),
        )
    }
}

fun heroGradientForCondition(condition: WeatherCondition, isDay: Boolean = true): List<Color> = when (condition) {
    WeatherCondition.THUNDERSTORM -> listOf(Color(0xFF162038), Color(0xFF1C2A48), Color(0xFF0F172A))
    WeatherCondition.HEAVY_RAIN -> listOf(Color(0xFF172844), Color(0xFF1D3557), Color(0xFF111E33))
    WeatherCondition.RAIN -> listOf(Color(0xFF1B3A63), Color(0xFF214B7D), Color(0xFF162D4E))
    WeatherCondition.DRIZZLE -> listOf(Color(0xFF28486B), Color(0xFF315880), Color(0xFF1D3550))
    WeatherCondition.SLEET -> listOf(Color(0xFF1F3654), Color(0xFF2E4E73), Color(0xFF17273D))
    WeatherCondition.SNOW -> listOf(Color(0xFF274263), Color(0xFF3A5D85), Color(0xFF1E324B))
    WeatherCondition.FOG -> listOf(Color(0xFF3B4D5E), Color(0xFF51667A), Color(0xFF293746))
    WeatherCondition.CLEAR -> if (isDay) {
        listOf(Color(0xFF1E63B8), Color(0xFF2A7AD4), Color(0xFF1A4E94))
    } else {
        listOf(Color(0xFF0C142E), Color(0xFF162552), Color(0xFF090F24))
    }
    WeatherCondition.PARTLY_CLOUDY -> if (isDay) {
        listOf(Color(0xFF245B9E), Color(0xFF2E6DB5), Color(0xFF1E467A))
    } else {
        listOf(Color(0xFF121C3A), Color(0xFF1D2D59), Color(0xFF0E152B))
    }
    else -> if (isDay) {
        listOf(Color(0xFF334863), Color(0xFF3E5573), Color(0xFF24344A))
    } else {
        listOf(Color(0xFF182236), Color(0xFF23324D), Color(0xFF111827))
    }
}

@Composable
fun WeatherGlyphIcon(
    condition: WeatherCondition,
    size: Dp = 36.dp,
    onLightSurface: Boolean = false,
    isDay: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w * 0.5f
        val cy = h * 0.48f
        val r = minOf(w, h) * 0.46f

        fun drawCrescentMoon(mx: Float, my: Float, mr: Float) {
            val moonColor = Color(0xFFFDE047)
            val innerCx = mx + mr * 0.44f
            val innerCy = my - mr * 0.32f
            val innerR = mr * 0.84f
            val moonPath = Path().apply {
                arcTo(
                    rect = Rect(mx - mr, my - mr, mx + mr, my + mr),
                    startAngleDegrees = 21.11f,
                    sweepAngleDegrees = 245.72f,
                    forceMoveTo = true,
                )
                arcTo(
                    rect = Rect(innerCx - innerR, innerCy - innerR, innerCx + innerR, innerCy + innerR),
                    startAngleDegrees = -126.13f,
                    sweepAngleDegrees = -179.80f,
                    forceMoveTo = false,
                )
                close()
            }
            drawPath(path = moonPath, color = moonColor)
        }

        if (condition == WeatherCondition.CLEAR || condition == WeatherCondition.PARTLY_CLOUDY) {
            if (isDay) {
                val sunX = if (condition == WeatherCondition.CLEAR) cx else cx + r * 0.34f
                val sunY = if (condition == WeatherCondition.CLEAR) cy else cy - r * 0.28f
                val sunR = if (condition == WeatherCondition.CLEAR) r * 0.52f else r * 0.35f
                drawCircle(
                    brush = Brush.linearGradient(
                        colors = listOf(Color(0xFFFFE169), Color(0xFFF59E0B)),
                        start = Offset(sunX - sunR, sunY - sunR),
                        end = Offset(sunX + sunR, sunY + sunR),
                    ),
                    radius = sunR,
                    center = Offset(sunX, sunY),
                )
                if (condition == WeatherCondition.CLEAR) {
                    val rayCount = 8
                    for (i in 0 until rayCount) {
                        val angle = (i * 2.0 * PI / rayCount)
                        val x0 = sunX + cos(angle).toFloat() * sunR * 1.28f
                        val y0 = sunY + sin(angle).toFloat() * sunR * 1.28f
                        val x1 = sunX + cos(angle).toFloat() * sunR * 1.56f
                        val y1 = sunY + sin(angle).toFloat() * sunR * 1.56f
                        drawLine(
                            color = Color(0xFFFBBF24),
                            start = Offset(x0, y0),
                            end = Offset(x1, y1),
                            strokeWidth = (w * 0.06f).coerceAtLeast(1.8f),
                            cap = StrokeCap.Round,
                        )
                    }
                    return@Canvas
                }
            } else {
                if (condition == WeatherCondition.CLEAR) {
                    drawCrescentMoon(cx, cy, r * 0.66f)
                    return@Canvas
                } else {
                    drawCrescentMoon(cx + r * 0.32f, cy - r * 0.32f, r * 0.38f)
                }
            }
        }

        val isStormy = condition == WeatherCondition.THUNDERSTORM || condition == WeatherCondition.HEAVY_RAIN
        val cloudTop = when {
            isStormy && onLightSurface -> Color(0xFF64748B)
            isStormy -> Color(0xFFCBD5E1)
            onLightSurface -> Color(0xFF94A3B8)
            else -> Color(0xFFFFFFFF)
        }
        val cloudBottom = when {
            isStormy && onLightSurface -> Color(0xFF334155)
            isStormy -> Color(0xFF64748B)
            onLightSurface -> Color(0xFF64748B)
            else -> Color(0xFFCBD5E1)
        }
        val cloudBrush = Brush.verticalGradient(
            colors = listOf(cloudTop, cloudBottom),
            startY = cy - r * 0.55f,
            endY = cy + r * 0.35f,
        )

        drawCircle(brush = cloudBrush, radius = r * 0.32f, center = Offset(cx - r * 0.32f, cy + r * 0.02f))
        drawCircle(brush = cloudBrush, radius = r * 0.42f, center = Offset(cx + r * 0.04f, cy - r * 0.14f))
        drawCircle(brush = cloudBrush, radius = r * 0.30f, center = Offset(cx + r * 0.40f, cy + r * 0.04f))
        drawRoundRect(
            brush = cloudBrush,
            topLeft = Offset(cx - r * 0.60f, cy - r * 0.02f),
            size = Size(r * 1.26f, r * 0.36f),
            cornerRadius = CornerRadius(r * 0.2f, r * 0.2f),
        )

        if (condition == WeatherCondition.FOG) {
            val fogColor = if (onLightSurface) Color(0xFF64748B) else Color(0xFFCBD5E1)
            val stroke = (w * 0.068f).coerceAtLeast(1.8f)
            drawLine(fogColor, Offset(cx - r * 0.58f, cy + r * 0.50f), Offset(cx + r * 0.58f, cy + r * 0.50f), stroke, StrokeCap.Round)
            drawLine(fogColor.copy(alpha = 0.80f), Offset(cx - r * 0.44f, cy + r * 0.70f), Offset(cx + r * 0.50f, cy + r * 0.70f), stroke, StrokeCap.Round)
            drawLine(fogColor.copy(alpha = 0.58f), Offset(cx - r * 0.30f, cy + r * 0.90f), Offset(cx + r * 0.34f, cy + r * 0.90f), stroke, StrokeCap.Round)
        }

        if (condition == WeatherCondition.DRIZZLE ||
            condition == WeatherCondition.RAIN ||
            condition == WeatherCondition.HEAVY_RAIN ||
            condition == WeatherCondition.THUNDERSTORM
        ) {
            val dropColor = if (onLightSurface) Color(0xFF0284C7) else Color(0xFF38BDF8)
            val dropWidth = (w * 0.07f).coerceAtLeast(2f)
            val offsets = listOf(-0.34f, 0f, 0.34f)
            offsets.forEachIndexed { idx, ox ->
                if (!(condition == WeatherCondition.THUNDERSTORM && idx == 1)) {
                    val dx = cx + ox * r
                    val dy = cy + r * 0.46f
                    drawLine(
                        color = dropColor,
                        start = Offset(dx, dy),
                        end = Offset(dx - r * 0.14f, dy + r * 0.34f),
                        strokeWidth = dropWidth,
                        cap = StrokeCap.Round,
                    )
                }
            }
        }

        if (condition == WeatherCondition.SLEET) {
            val dropColor = if (onLightSurface) Color(0xFF0284C7) else Color(0xFF38BDF8)
            val dropWidth = (w * 0.07f).coerceAtLeast(2f)
            listOf(-0.38f, 0.38f).forEach { ox ->
                val dx = cx + ox * r
                val dy = cy + r * 0.46f
                drawLine(
                    color = dropColor,
                    start = Offset(dx, dy),
                    end = Offset(dx - r * 0.13f, dy + r * 0.34f),
                    strokeWidth = dropWidth,
                    cap = StrokeCap.Round,
                )
            }
            val flakeColor = if (onLightSurface) Color(0xFF0369A1) else Color(0xFFE0F2FE)
            val flakeStroke = (w * 0.055f).coerceAtLeast(1.5f)
            val flakeRadius = r * 0.165f
            val fy = cy + r * 0.68f
            for (arm in 0 until 3) {
                val angle = arm * PI / 3.0
                val dx = cos(angle).toFloat() * flakeRadius
                val dy = sin(angle).toFloat() * flakeRadius
                drawLine(
                    color = flakeColor,
                    start = Offset(cx - dx, fy - dy),
                    end = Offset(cx + dx, fy + dy),
                    strokeWidth = flakeStroke,
                    cap = StrokeCap.Round,
                )
            }
        }

        if (condition == WeatherCondition.SNOW) {
            val flakeColor = if (onLightSurface) Color(0xFF0284C7) else Color(0xFFE0F2FE)
            val flakeStroke = (w * 0.055f).coerceAtLeast(1.5f)
            val flakeRadius = r * 0.14f
            val flakes = listOf(
                Offset(cx - r * 0.34f, cy + r * 0.58f),
                Offset(cx, cy + r * 0.72f),
                Offset(cx + r * 0.34f, cy + r * 0.58f),
            )
            flakes.forEach { center ->
                for (arm in 0 until 3) {
                    val angle = arm * PI / 3.0
                    val dx = cos(angle).toFloat() * flakeRadius
                    val dy = sin(angle).toFloat() * flakeRadius
                    drawLine(
                        color = flakeColor,
                        start = Offset(center.x - dx, center.y - dy),
                        end = Offset(center.x + dx, center.y + dy),
                        strokeWidth = flakeStroke,
                        cap = StrokeCap.Round,
                    )
                }
            }
        }

        if (condition == WeatherCondition.THUNDERSTORM) {
            val bolt = Path().apply {
                moveTo(cx + r * 0.06f, cy + r * 0.26f)
                lineTo(cx - r * 0.16f, cy + r * 0.60f)
                lineTo(cx + r * 0.02f, cy + r * 0.60f)
                lineTo(cx - r * 0.10f, cy + r * 0.92f)
                lineTo(cx + r * 0.22f, cy + r * 0.50f)
                lineTo(cx + r * 0.04f, cy + r * 0.50f)
                close()
            }
            drawPath(path = bolt, color = Color(0xFFF59E0B))
        }
    }
}

@Composable
fun TabNowIcon(
    condition: WeatherCondition = WeatherCondition.PARTLY_CLOUDY,
    color: Color,
    size: Dp = 22.dp,
    isDay: Boolean = true,
) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.095f
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)

        fun drawCloudOutline(yShift: Float = 0f, scale: Float = 1f, xShift: Float = 0f) {
            val ox = w * 0.5f + xShift
            val oy = h * 0.42f + yShift
            fun px(fx: Float) = ox + (fx - 0.5f) * w * scale
            fun py(fy: Float) = oy + (fy - 0.42f) * h * scale
            val cloud = Path().apply {
                moveTo(px(0.26f), py(0.62f))
                lineTo(px(0.74f), py(0.62f))
                cubicTo(px(0.88f), py(0.62f), px(0.88f), py(0.36f), px(0.70f), py(0.36f))
                cubicTo(px(0.66f), py(0.16f), px(0.36f), py(0.16f), px(0.32f), py(0.36f))
                cubicTo(px(0.14f), py(0.36f), px(0.14f), py(0.62f), px(0.26f), py(0.62f))
                close()
            }
            drawPath(cloud, color = color, style = stroke)
        }

        when (condition) {
            WeatherCondition.CLEAR -> {
                if (isDay) {
                    val cx = w * 0.5f
                    val cy = h * 0.5f
                    drawCircle(color = color, radius = w * 0.21f, center = Offset(cx, cy), style = Stroke(sw))
                    for (i in 0 until 8) {
                        val a = i * PI / 4.0
                        drawLine(
                            color = color,
                            start = Offset(cx + cos(a).toFloat() * w * 0.33f, cy + sin(a).toFloat() * w * 0.33f),
                            end = Offset(cx + cos(a).toFloat() * w * 0.44f, cy + sin(a).toFloat() * w * 0.44f),
                            strokeWidth = sw,
                            cap = StrokeCap.Round,
                        )
                    }
                } else {
                    val mx = w * 0.52f
                    val my = h * 0.50f
                    val mr = w * 0.34f
                    val innerCx = mx + mr * 0.44f
                    val innerCy = my - mr * 0.32f
                    val innerR = mr * 0.84f
                    val moon = Path().apply {
                        arcTo(
                            rect = Rect(mx - mr, my - mr, mx + mr, my + mr),
                            startAngleDegrees = 21.11f,
                            sweepAngleDegrees = 245.72f,
                            forceMoveTo = true,
                        )
                        arcTo(
                            rect = Rect(innerCx - innerR, innerCy - innerR, innerCx + innerR, innerCy + innerR),
                            startAngleDegrees = -126.13f,
                            sweepAngleDegrees = -179.80f,
                            forceMoveTo = false,
                        )
                        close()
                    }
                    drawPath(moon, color = color, style = stroke)
                }
            }

            WeatherCondition.PARTLY_CLOUDY -> {
                if (isDay) {
                    val sunCx = w * 0.67f
                    val sunCy = h * 0.32f
                    val sunR = w * 0.14f
                    drawArc(
                        color = color,
                        startAngle = -140f,
                        sweepAngle = 215f,
                        useCenter = false,
                        topLeft = Offset(sunCx - sunR, sunCy - sunR),
                        size = Size(sunR * 2f, sunR * 2f),
                        style = Stroke(sw * 0.92f, cap = StrokeCap.Round),
                    )
                    listOf(-90.0, -45.0, 0.0).forEach { deg ->
                        val a = deg * PI / 180.0
                        drawLine(
                            color = color,
                            start = Offset(sunCx + cos(a).toFloat() * w * 0.21f, sunCy + sin(a).toFloat() * w * 0.21f),
                            end = Offset(sunCx + cos(a).toFloat() * w * 0.28f, sunCy + sin(a).toFloat() * w * 0.28f),
                            strokeWidth = sw * 0.85f,
                            cap = StrokeCap.Round,
                        )
                    }
                } else {
                    val mx = w * 0.72f
                    val my = h * 0.29f
                    val mr = w * 0.21f
                    val innerCx = mx + mr * 0.44f
                    val innerCy = my - mr * 0.32f
                    val innerR = mr * 0.84f
                    val miniMoon = Path().apply {
                        arcTo(
                            rect = Rect(mx - mr, my - mr, mx + mr, my + mr),
                            startAngleDegrees = 21.11f,
                            sweepAngleDegrees = 245.72f,
                            forceMoveTo = true,
                        )
                        arcTo(
                            rect = Rect(innerCx - innerR, innerCy - innerR, innerCx + innerR, innerCy + innerR),
                            startAngleDegrees = -126.13f,
                            sweepAngleDegrees = -179.80f,
                            forceMoveTo = false,
                        )
                        close()
                    }
                    drawPath(
                        miniMoon,
                        color = color,
                        style = Stroke(sw * 0.85f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
                drawCloudOutline(yShift = h * 0.16f, scale = 0.88f, xShift = -w * 0.06f)
            }

            WeatherCondition.CLOUDY -> {
                drawCloudOutline(yShift = h * 0.08f, scale = 1.02f)
            }

            WeatherCondition.FOG -> {
                drawCloudOutline(yShift = -h * 0.02f, scale = 0.96f)
                drawLine(color, Offset(w * 0.20f, h * 0.72f), Offset(w * 0.80f, h * 0.72f), sw * 0.92f, StrokeCap.Round)
                drawLine(color, Offset(w * 0.28f, h * 0.85f), Offset(w * 0.72f, h * 0.85f), sw * 0.92f, StrokeCap.Round)
            }

            WeatherCondition.SNOW -> {
                drawCloudOutline(yShift = -h * 0.02f, scale = 0.98f)
                val dotR = w * 0.055f
                drawCircle(color, radius = dotR, center = Offset(w * 0.30f, h * 0.76f))
                drawCircle(color, radius = dotR, center = Offset(w * 0.50f, h * 0.84f))
                drawCircle(color, radius = dotR, center = Offset(w * 0.70f, h * 0.76f))
            }

            WeatherCondition.SLEET -> {
                drawCloudOutline(yShift = -h * 0.02f, scale = 0.98f)
                drawLine(color, Offset(w * 0.32f, h * 0.72f), Offset(w * 0.27f, h * 0.86f), sw * 0.9f, StrokeCap.Round)
                drawCircle(color, radius = w * 0.055f, center = Offset(w * 0.50f, h * 0.80f))
                drawLine(color, Offset(w * 0.69f, h * 0.72f), Offset(w * 0.64f, h * 0.86f), sw * 0.9f, StrokeCap.Round)
            }

            WeatherCondition.THUNDERSTORM -> {
                drawCloudOutline(yShift = -h * 0.02f, scale = 0.98f)
                val bolt = Path().apply {
                    moveTo(w * 0.54f, h * 0.63f)
                    lineTo(w * 0.41f, h * 0.78f)
                    lineTo(w * 0.51f, h * 0.78f)
                    lineTo(w * 0.45f, h * 0.93f)
                    lineTo(w * 0.61f, h * 0.74f)
                    lineTo(w * 0.51f, h * 0.74f)
                    close()
                }
                drawPath(bolt, color = color)
            }

            WeatherCondition.DRIZZLE -> {
                drawCloudOutline(yShift = -h * 0.01f, scale = 0.98f)
                drawLine(color, Offset(w * 0.38f, h * 0.74f), Offset(w * 0.34f, h * 0.84f), sw * 0.9f, StrokeCap.Round)
                drawLine(color, Offset(w * 0.62f, h * 0.74f), Offset(w * 0.58f, h * 0.84f), sw * 0.9f, StrokeCap.Round)
            }

            WeatherCondition.RAIN,
            WeatherCondition.HEAVY_RAIN -> {
                drawCloudOutline(yShift = -h * 0.01f, scale = 0.98f)
                drawLine(color, Offset(w * 0.34f, h * 0.73f), Offset(w * 0.29f, h * 0.87f), sw * 0.95f, StrokeCap.Round)
                drawLine(color, Offset(w * 0.52f, h * 0.73f), Offset(w * 0.47f, h * 0.89f), sw * 0.95f, StrokeCap.Round)
                drawLine(color, Offset(w * 0.70f, h * 0.73f), Offset(w * 0.65f, h * 0.87f), sw * 0.95f, StrokeCap.Round)
            }
        }
    }
}

@Composable
fun TabRadarIcon(color: Color, size: Dp = 22.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w * 0.5f
        val cy = h * 0.5f
        val sw = w * 0.09f
        drawCircle(color = color, radius = w * 0.41f, center = Offset(cx, cy), style = Stroke(sw))
        drawCircle(color = color.copy(alpha = 0.65f), radius = w * 0.23f, center = Offset(cx, cy), style = Stroke(sw * 0.85f))
        drawCircle(color = color, radius = w * 0.07f, center = Offset(cx, cy))
        drawLine(color, Offset(cx, cy), Offset(cx + w * 0.29f, cy - h * 0.29f), sw, StrokeCap.Round)
    }
}

@Composable
fun TabForecastIcon(color: Color, size: Dp = 22.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.09f
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.14f, h * 0.22f),
            size = Size(w * 0.72f, h * 0.64f),
            cornerRadius = CornerRadius(w * 0.14f, w * 0.14f),
            style = Stroke(sw),
        )
        drawLine(color, Offset(w * 0.14f, h * 0.44f), Offset(w * 0.86f, h * 0.44f), sw)
        drawLine(color, Offset(w * 0.34f, h * 0.12f), Offset(w * 0.34f, h * 0.29f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.66f, h * 0.12f), Offset(w * 0.66f, h * 0.29f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.30f, h * 0.62f), Offset(w * 0.44f, h * 0.62f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.56f, h * 0.62f), Offset(w * 0.70f, h * 0.62f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.30f, h * 0.75f), Offset(w * 0.52f, h * 0.75f), sw, StrokeCap.Round)
    }
}

@Composable
fun TabPlacesIcon(color: Color, size: Dp = 22.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.095f
        val pin = Path().apply {
            moveTo(w * 0.5f, h * 0.88f)
            cubicTo(w * 0.22f, h * 0.62f, w * 0.18f, h * 0.34f, w * 0.28f, h * 0.21f)
            cubicTo(w * 0.38f, h * 0.09f, w * 0.62f, h * 0.09f, w * 0.72f, h * 0.21f)
            cubicTo(w * 0.82f, h * 0.34f, w * 0.78f, h * 0.62f, w * 0.5f, h * 0.88f)
            close()
        }
        drawPath(pin, color = color, style = Stroke(sw, join = StrokeJoin.Round))
        drawCircle(color = color, radius = w * 0.11f, center = Offset(w * 0.5f, h * 0.39f), style = Stroke(sw))
    }
}

@Composable
fun GpsIcon(color: Color, size: Dp = 18.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w * 0.5f
        val cy = h * 0.5f
        val sw = w * 0.10f
        drawCircle(color, radius = w * 0.27f, center = Offset(cx, cy), style = Stroke(sw))
        drawCircle(color, radius = w * 0.08f, center = Offset(cx, cy))
        drawLine(color, Offset(cx, h * 0.08f), Offset(cx, h * 0.22f), sw, StrokeCap.Round)
        drawLine(color, Offset(cx, h * 0.78f), Offset(cx, h * 0.92f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.08f, cy), Offset(w * 0.22f, cy), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.78f, cy), Offset(w * 0.92f, cy), sw, StrokeCap.Round)
    }
}

@Composable
fun RefreshIcon(color: Color, size: Dp = 18.dp) {
    Icon(
        painter = painterResource(id = R.drawable.ic_refresh),
        contentDescription = null,
        tint = color,
        modifier = Modifier.size(size + 3.dp),
    )
}

@Composable
fun SpeakerIcon(color: Color, active: Boolean, size: Dp = 18.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.10f
        val body = Path().apply {
            moveTo(w * 0.14f, h * 0.38f)
            lineTo(w * 0.32f, h * 0.38f)
            lineTo(w * 0.54f, h * 0.20f)
            lineTo(w * 0.54f, h * 0.80f)
            lineTo(w * 0.32f, h * 0.62f)
            lineTo(w * 0.14f, h * 0.62f)
            close()
        }
        drawPath(body, color = color, style = Stroke(sw, join = StrokeJoin.Round))
        if (active) {
            drawLine(color, Offset(w * 0.68f, h * 0.34f), Offset(w * 0.90f, h * 0.66f), sw, StrokeCap.Round)
            drawLine(color, Offset(w * 0.90f, h * 0.34f), Offset(w * 0.68f, h * 0.66f), sw, StrokeCap.Round)
        } else {
            drawArc(
                color = color,
                startAngle = -45f,
                sweepAngle = 90f,
                useCenter = false,
                topLeft = Offset(w * 0.48f, h * 0.30f),
                size = Size(w * 0.28f, h * 0.40f),
                style = Stroke(sw, cap = StrokeCap.Round),
            )
            drawArc(
                color = color,
                startAngle = -48f,
                sweepAngle = 96f,
                useCenter = false,
                topLeft = Offset(w * 0.54f, h * 0.18f),
                size = Size(w * 0.38f, h * 0.64f),
                style = Stroke(sw, cap = StrokeCap.Round),
            )
        }
    }
}

@Composable
fun ThemeModeIcon(isDark: Boolean, color: Color, size: Dp = 18.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w * 0.5f
        val cy = h * 0.5f
        val sw = w * 0.10f
        if (isDark) {
            // Sun icon (tap to switch to Day)
            drawCircle(color, radius = w * 0.21f, center = Offset(cx, cy), style = Stroke(sw))
            for (i in 0 until 8) {
                val a = i * PI / 4.0
                drawLine(
                    color = color,
                    start = Offset(cx + cos(a).toFloat() * w * 0.32f, cy + sin(a).toFloat() * w * 0.32f),
                    end = Offset(cx + cos(a).toFloat() * w * 0.44f, cy + sin(a).toFloat() * w * 0.44f),
                    strokeWidth = sw,
                    cap = StrokeCap.Round,
                )
            }
        } else {
            // Crescent moon (tap to switch to Night)
            val moon = Path().apply {
                moveTo(w * 0.66f, h * 0.18f)
                cubicTo(w * 0.38f, h * 0.22f, w * 0.36f, h * 0.66f, w * 0.72f, h * 0.72f)
                cubicTo(w * 0.52f, h * 0.90f, w * 0.16f, h * 0.76f, w * 0.18f, h * 0.46f)
                cubicTo(w * 0.20f, h * 0.20f, w * 0.46f, h * 0.10f, w * 0.66f, h * 0.18f)
                close()
            }
            drawPath(moon, color = color, style = Stroke(sw, join = StrokeJoin.Round))
        }
    }
}

@Composable
fun PlayPauseIcon(isPlaying: Boolean, color: Color, size: Dp = 20.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        if (isPlaying) {
            drawRoundRect(color, Offset(w * 0.24f, h * 0.18f), Size(w * 0.19f, h * 0.64f), CornerRadius(w * 0.06f))
            drawRoundRect(color, Offset(w * 0.57f, h * 0.18f), Size(w * 0.19f, h * 0.64f), CornerRadius(w * 0.06f))
        } else {
            val tri = Path().apply {
                moveTo(w * 0.28f, h * 0.18f)
                lineTo(w * 0.80f, h * 0.50f)
                lineTo(w * 0.28f, h * 0.82f)
                close()
            }
            drawPath(tri, color = color)
        }
    }
}

@Composable
fun WindGlyph(color: Color, size: Dp = 15.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.12f
        drawLine(color, Offset(w * 0.10f, h * 0.34f), Offset(w * 0.76f, h * 0.34f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.10f, h * 0.56f), Offset(w * 0.88f, h * 0.56f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.10f, h * 0.78f), Offset(w * 0.62f, h * 0.78f), sw, StrokeCap.Round)
    }
}

@Composable
fun EyeGlyph(color: Color, size: Dp = 15.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.11f
        val eye = Path().apply {
            moveTo(w * 0.10f, h * 0.50f)
            cubicTo(w * 0.30f, h * 0.20f, w * 0.70f, h * 0.20f, w * 0.90f, h * 0.50f)
            cubicTo(w * 0.70f, h * 0.80f, w * 0.30f, h * 0.80f, w * 0.10f, h * 0.50f)
            close()
        }
        drawPath(eye, color = color, style = Stroke(sw, join = StrokeJoin.Round))
        drawCircle(color, radius = w * 0.12f, center = Offset(w * 0.50f, h * 0.50f))
    }
}

@Composable
fun DropletGlyph(color: Color, size: Dp = 15.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.11f
        val drop = Path().apply {
            moveTo(w * 0.50f, h * 0.12f)
            cubicTo(w * 0.76f, h * 0.44f, w * 0.82f, h * 0.84f, w * 0.50f, h * 0.86f)
            cubicTo(w * 0.18f, h * 0.84f, w * 0.24f, h * 0.44f, w * 0.50f, h * 0.12f)
            close()
        }
        drawPath(drop, color = color, style = Stroke(sw, join = StrokeJoin.Round))
    }
}

@Composable
fun GaugeGlyph(color: Color, size: Dp = 15.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.11f
        drawArc(
            color = color,
            startAngle = 150f,
            sweepAngle = 240f,
            useCenter = false,
            topLeft = Offset(w * 0.12f, h * 0.16f),
            size = Size(w * 0.76f, h * 0.76f),
            style = Stroke(sw, cap = StrokeCap.Round),
        )
        drawLine(color, Offset(w * 0.50f, h * 0.56f), Offset(w * 0.70f, h * 0.36f), sw, StrokeCap.Round)
    }
}
