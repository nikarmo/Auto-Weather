package com.nikarmo.autoweather.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nikarmo.autoweather.data.AppStrings
import com.nikarmo.autoweather.data.DeparturePlanner
import com.nikarmo.autoweather.data.HazardKind
import com.nikarmo.autoweather.data.UnitSystem
import com.nikarmo.autoweather.data.WeatherCityData
import com.nikarmo.autoweather.data.WeatherFormatters

// Height as well as color shows the rating, so it does not depend on color vision
private val BarHeights = listOf(16.dp, 30.dp, 46.dp)

private fun levelColor(level: Int, isDark: Boolean): Color = when (level) {
    0 -> if (isDark) Color(0xFF22C55E) else Color(0xFF16A34A)
    1 -> if (isDark) Color(0xFFF59E0B) else Color(0xFFD97706)
    else -> if (isDark) Color(0xFFEF4444) else Color(0xFFDC2626)
}

private fun levelName(level: Int): String = when (level) {
    0 -> AppStrings.tr("Good conditions", "Dobre warunki")
    1 -> AppStrings.tr("Take care", "Uważaj")
    else -> AppStrings.tr("Better to wait", "Lepiej poczekaj")
}

/** When to leave: the coming hours rated for driving. Mirrors src/components/DepartureCard.tsx. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DepartureCard(city: WeatherCityData, units: UnitSystem, palette: MobilePalette) {
    val plan = remember(city, units) { DeparturePlanner.plan(city, units) } ?: return
    var selected by remember(city.id, city.hourly) { mutableIntStateOf(0) }
    val index = selected.coerceIn(0, plan.hours.lastIndex)
    val active = plan.hours[index]
    val nameOf = { i: Int -> if (i == 0) AppStrings.nowLabel() else plan.hours[i].time }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(palette.cardBg)
            .border(1.dp, palette.cardBorder, RoundedCornerShape(26.dp))
            .padding(18.dp),
    ) {
        Text(
            text = "${AppStrings.tr("Best time to leave", "Kiedy najlepiej wyjechać?")} · " +
                "${plan.hours.size} ${AppStrings.tr("hours", "godz.")}",
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = palette.textSecondary,
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = plan.headline,
            fontSize = 20.sp,
            lineHeight = 25.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary,
        )
        Spacer(modifier = Modifier.height(5.dp))
        Text(text = plan.reason, fontSize = 13.sp, lineHeight = 18.sp, color = palette.textSecondary)
        city.imgwWarnings.firstOrNull()?.let { warning ->
            Text(
                text = "${AppStrings.tr("Check the IMGW warning", "Sprawdź ostrzeżenie IMGW")}: ${warning.event}",
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
                color = palette.accentAmber,
                modifier = Modifier.padding(top = 3.dp),
            )
        }

        Row(modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
            plan.hours.forEachIndexed { i, hour ->
                val description = (listOf("${nameOf(i)}: ${levelName(hour.level)}") + hour.reasons).joinToString(", ")
                Column(
                    modifier = Modifier
                        .weight(1f)
                        // Not clipped: the hour labels are wider than one column
                        .background(if (i == index) palette.trackBg else Color.Transparent, RoundedCornerShape(10.dp))
                        .clickable(interactionSource = null, indication = null) { selected = i }
                        .clearAndSetSemantics {
                            contentDescription = description
                            this.selected = i == index
                            onClick { selected = i; true }
                        }
                        .padding(top = 6.dp, bottom = 5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(modifier = Modifier.height(17.dp)) {
                        hour.icon?.let { HazardGlyph(it, palette.textSecondary) }
                    }
                    Box(
                        modifier = Modifier.padding(top = 4.dp).height(46.dp).fillMaxWidth().padding(horizontal = 2.dp),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(BarHeights[hour.level])
                                .clip(RoundedCornerShape(6.dp))
                                .background(levelColor(hour.level, palette.isDark)),
                        )
                    }
                    Text(
                        text = if (i % 3 == 0) nameOf(i) else "",
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        color = palette.textMuted,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(top = 5.dp).wrapContentWidth(unbounded = true),
                    )
                }
            }
        }

        HorizontalDivider(color = palette.divider, modifier = Modifier.padding(top = 10.dp, bottom = 12.dp))
        Row(modifier = Modifier.heightIn(min = 52.dp)) {
            Box(
                modifier = Modifier
                    .padding(top = 5.dp)
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(levelColor(active.level, palette.isDark)),
            )
            Spacer(modifier = Modifier.width(11.dp))
            Column {
                Text(
                    text = "${nameOf(index)} · ${levelName(active.level)}",
                    fontSize = 14.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                )
                val reasons = active.reasons.joinToString(", ")
                    .ifEmpty { AppStrings.tr("no problems expected", "bez utrudnień") }
                    .replaceFirstChar { it.uppercase() }
                Text(
                    text = "$reasons · ${WeatherFormatters.formatTempShort(active.tempC, units)}",
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = palette.textSecondary,
                )
            }
        }
        FlowRow(
            modifier = Modifier.padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            for (level in 0..2) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(levelColor(level, palette.isDark)),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = levelName(level), fontSize = 11.sp, color = palette.textSecondary)
                }
            }
        }
    }
}

@Composable
private fun HazardGlyph(kind: HazardKind, color: Color) {
    if (kind == HazardKind.RAIN) return DropletGlyph(color, 17.dp)
    if (kind == HazardKind.WIND) return WindGlyph(color, 17.dp)
    Canvas(modifier = Modifier.size(17.dp)) {
        val u = size.width / 24f
        val stroke = Stroke(width = 2.2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
            drawLine(color, Offset(x1 * u, y1 * u), Offset(x2 * u, y2 * u), stroke.width, StrokeCap.Round)
        fun shape(vararg points: Float) = drawPath(
            Path().apply {
                moveTo(points[0] * u, points[1] * u)
                for (p in 2 until points.size step 2) lineTo(points[p] * u, points[p + 1] * u)
                close()
            },
            color,
            style = stroke,
        )
        when (kind) {
            HazardKind.STORM -> shape(13f, 2f, 5f, 14f, 11f, 14f, 10f, 22f, 18f, 10f, 12f, 10f)
            HazardKind.ICE -> {
                shape(12f, 3f, 22f, 20f, 2f, 20f)
                line(12f, 9f, 12f, 13.5f)
                line(12f, 16.8f, 12f, 17f)
            }
            HazardKind.SNOW -> {
                line(12f, 2f, 12f, 22f)
                line(3.5f, 7f, 20.5f, 17f)
                line(20.5f, 7f, 3.5f, 17f)
            }
            else -> {
                line(4f, 7f, 20f, 7f)
                line(4f, 12f, 16f, 12f)
                line(8f, 17f, 20f, 17f)
            }
        }
    }
}
