package com.nikarmo.autoweather.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nikarmo.autoweather.data.AppStrings
import com.nikarmo.autoweather.data.UnitSystem
import com.nikarmo.autoweather.data.WeatherCityData

private val Amber = Color(0xFFFCD34D)
private val Orange = Color(0xFFFDBA74)
private val Red = Color(0xFFFCA5A5)
private val Sky = Color(0xFF7DD3FC)
private val Rose = Color(0xFFFDA4AF)

private class Advisory(
    val title: String,
    val detail: String,
    val maxDetailLines: Int = 3,
    val icon: @Composable () -> Unit,
)

/** One panel with every driving hint. Mirrors src/components/DriverAdvisories.tsx in the web app. */
@Composable
fun DriverAdvisoriesPanel(city: WeatherCityData, units: UnitSystem, bearingDeg: Float?) {
    val rows = buildList {
        city.imgwWarnings.firstOrNull()?.let { w ->
            val extra = if (city.imgwWarnings.size > 1) " (+${city.imgwWarnings.size - 1})" else ""
            val until = if (w.validToShort.isNotEmpty()) "${AppStrings.tr("Until", "Do")} ${w.validToShort}" else ""
            val tint = when (w.level) {
                3 -> Red
                2 -> Orange
                else -> Amber
            }
            add(
                Advisory(
                    title = "IMGW ${w.level}° · ${w.event}$extra",
                    detail = listOf(until, w.description).filter { it.isNotEmpty() }.joinToString(" · "),
                    maxDetailLines = 5,
                ) { AlertGlyph(tint) }
            )
        }
        AppStrings.computeStormHailAdvice(city)?.let { storm ->
            add(Advisory(storm.headline, storm.detail) { AlertGlyph(if (storm.level >= 2) Red else Amber) })
        }
        add(
            Advisory(
                title = "${AppStrings.tr("Road", "Droga")}: ${AppStrings.roadCondition(city.roadCondition)}",
                detail = city.drivingAdvisory,
            ) { AlertGlyph(Amber) }
        )
        AppStrings.computeSunGlareAdvice(city, bearingDeg)?.let { glare ->
            add(
                Advisory(AppStrings.tr("Low sun", "Niskie słońce"), glare.detail) {
                    SunGlyph(if (glare.isActiveGlare) Orange else Amber)
                }
            )
        }
        val cabin = AppStrings.computeCabinAirAdvice(city)
        if (cabin.highPriority) {
            // The text reads "<problem> — <what to do>"
            add(
                Advisory(
                    title = cabin.detailText.substringBefore(" — "),
                    detail = cabin.detailText.substringAfter(" — ", "").replaceFirstChar { it.uppercase() },
                ) { if (cabin.isSmogRecirculate) WindGlyph(Orange, 16.dp) else DropletGlyph(Sky, 16.dp) }
            )
        }
        val biomet = AppStrings.computeDriverBiometAdvice(city, units)
        if (biomet.level >= 2) {
            add(Advisory("Biomet: ${biomet.statusLabel}", biomet.factorsText) { GaugeGlyph(Rose, 16.dp) })
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0x40020617))
            .padding(horizontal = 14.dp, vertical = 4.dp),
    ) {
        rows.forEachIndexed { idx, row ->
            if (idx > 0) HorizontalDivider(color = Color(0x1AFFFFFF))
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                Box(modifier = Modifier.padding(top = 1.dp)) { row.icon() }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = row.title,
                        fontSize = 14.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                    if (row.detail.isNotEmpty()) {
                        Text(
                            text = row.detail,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            color = Color(0xD9F0F9FF),
                            maxLines = row.maxDetailLines,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

/** City name just below the vehicle marker, which hides the basemap's own label. */
@Composable
fun RadarCityLabel(name: String, isDark: Boolean, modifier: Modifier = Modifier) {
    Text(
        text = name,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = if (isDark) Color.White else Color(0xFF0F172A),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        style = TextStyle(
            shadow = Shadow(if (isDark) Color.Black else Color.White, Offset.Zero, blurRadius = 10f),
        ),
        modifier = modifier
            .offset(y = 20.dp)
            .padding(horizontal = 16.dp),
    )
}

@Composable
private fun AlertGlyph(color: Color, size: Dp = 16.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.11f
        val triangle = Path().apply {
            moveTo(w * 0.50f, h * 0.12f)
            lineTo(w * 0.93f, h * 0.86f)
            lineTo(w * 0.07f, h * 0.86f)
            close()
        }
        drawPath(triangle, color, style = Stroke(sw, join = StrokeJoin.Round))
        drawLine(color, Offset(w * 0.50f, h * 0.40f), Offset(w * 0.50f, h * 0.58f), sw, StrokeCap.Round)
        drawCircle(color, radius = sw * 0.6f, center = Offset(w * 0.50f, h * 0.72f))
    }
}

@Composable
private fun SunGlyph(color: Color, size: Dp = 16.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val sw = w * 0.11f
        val c = Offset(w * 0.5f, w * 0.5f)
        drawCircle(color, radius = w * 0.2f, center = c, style = Stroke(sw))
        repeat(8) { i ->
            val a = Math.toRadians(i * 45.0)
            val dir = Offset(kotlin.math.cos(a).toFloat(), kotlin.math.sin(a).toFloat())
            drawLine(color, c + dir * (w * 0.36f), c + dir * (w * 0.45f), sw, StrokeCap.Round)
        }
    }
}
