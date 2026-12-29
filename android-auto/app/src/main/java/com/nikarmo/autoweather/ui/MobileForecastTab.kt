package com.nikarmo.autoweather.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nikarmo.autoweather.data.AppStrings
import com.nikarmo.autoweather.data.DailyForecastItem
import com.nikarmo.autoweather.data.MockWeatherRepository
import com.nikarmo.autoweather.data.UnitSystem
import com.nikarmo.autoweather.data.WeatherCityData
import com.nikarmo.autoweather.data.WeatherFormatters
import kotlin.math.max

private enum class DayDetailChartMode {
    RAIN,
    TEMP,
}

@Composable
fun MobileForecastTab(
    city: WeatherCityData,
    units: UnitSystem,
    palette: MobilePalette,
) {
    var selectedHourIdx by remember(city.id) { mutableIntStateOf(0) }
    var selectedDayIdx by remember(city.id) { mutableIntStateOf(0) }
    var expandedDayIdx by remember(city.id) { mutableIntStateOf(0) }
    var chartMode by remember { mutableStateOf(DayDetailChartMode.RAIN) }

    val safeHourIdx = selectedHourIdx.coerceIn(0, (city.hourly.size - 1).coerceAtLeast(0))
    val activeHour = city.hourly.getOrNull(safeHourIdx)
    val maxHourlyRain = max(4.0, city.hourly.maxOfOrNull { it.rainMm } ?: 4.0)

    val safeDayIdx = selectedDayIdx.coerceIn(0, (city.daily.size - 1).coerceAtLeast(0))
    val selectedDay = city.daily.getOrNull(safeDayIdx)

    val weekLow = city.daily.minOfOrNull { it.lowC } ?: 0
    val weekHigh = city.daily.maxOfOrNull { it.highC } ?: 20
    val weekSpan = max(1, weekHigh - weekLow)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // 1. Hourly Rain & Temperature Timeline
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(palette.cardBg)
                .border(1.dp, palette.cardBorder, RoundedCornerShape(26.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = AppStrings.tr("Hourly Rain & Temperature", "Opady i temperatura godzinowo"),
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                )
                Text(
                    text = "${city.name} · ${AppStrings.tr("Tap any hour for wind & rain totals", "Dotknij godzinę, aby sprawdzić wiatr i opady")}",
                    fontSize = 12.sp,
                    color = palette.textSecondary,
                )
            }

            if (activeHour != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.slotBg)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${AppStrings.localizeHourLabel(activeHour.time)} · ${WeatherFormatters.formatTempShort(activeHour.tempC, units)}",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.accentSky,
                    )
                    Text(
                        text = "${AppStrings.tr("Rain", "Deszcz")} ${activeHour.rainChance}% (${WeatherFormatters.formatRainTotal(activeHour.rainMm, units)}) · ${WeatherFormatters.formatSpeed(activeHour.windKmh, units)}",
                        fontSize = 12.sp,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                city.hourly.forEachIndexed { idx, hour ->
                    val isSelected = idx == safeHourIdx
                    val barFrac = if (hour.rainMm <= 0.02) {
                        0.08f
                    } else {
                        ((hour.rainMm / maxHourlyRain).toFloat()).coerceIn(0.18f, 1f)
                    }
                    val barColor = when {
                        hour.rainMm >= 5.0 -> Color(0xFFFBBF24)
                        hour.rainMm >= 1.5 -> Color(0xFF3B82F6)
                        hour.rainMm > 0.02 -> Color(0xFF38BDF8)
                        else -> palette.dryBar
                    }

                    Column(
                        modifier = Modifier
                            .width(78.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (isSelected) palette.slotSelectedBg else palette.slotBg)
                            .then(
                                if (isSelected) {
                                    Modifier.border(1.5.dp, palette.accentSky, RoundedCornerShape(18.dp))
                                } else {
                                    Modifier
                                }
                            )
                            .clickable { selectedHourIdx = idx }
                            .padding(vertical = 11.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = AppStrings.localizeHourLabel(hour.time),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = palette.textSecondary,
                            maxLines = 1,
                        )
                        WeatherGlyphIcon(
                            condition = hour.condition,
                            size = 32.dp,
                            onLightSurface = !palette.isDark,
                        )
                        Text(
                            text = WeatherFormatters.formatTempShort(hour.tempC, units),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                        )
                        Box(
                            modifier = Modifier
                                .width(18.dp)
                                .height(42.dp),
                            contentAlignment = Alignment.BottomCenter,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight(barFrac)
                                    .clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp, bottomStart = 2.dp, bottomEnd = 2.dp))
                                    .background(barColor),
                            )
                        }
                        Text(
                            text = "${hour.rainChance}%",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.accentSky,
                        )
                        Text(
                            text = WeatherFormatters.formatRainTotal(hour.rainMm, units),
                            fontSize = 10.sp,
                            color = palette.textMuted,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // 2. Interactive 24h Day Rain / Day Temperature Detail Card (Matches AA Day Views!)
        if (selectedDay != null) {
            DayDetailChartCard(
                days = city.daily,
                selectedDayIdx = safeDayIdx,
                selectedDay = selectedDay,
                chartMode = chartMode,
                units = units,
                palette = palette,
                onSelectDay = { idx ->
                    selectedDayIdx = idx
                    expandedDayIdx = idx
                },
                onSelectChartMode = { chartMode = it },
            )
        }

        // 2b. Driver Care Insights: Car Wash Window & Morning Windshield Frost
        val carWash = remember(city.daily) { AppStrings.computeCarWashWindow(city.daily) }
        val morningFrost = remember(city, units) { AppStrings.computeMorningFrostAdvice(city, units) }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            DriverInsightMiniCard(
                modifier = Modifier.weight(1f),
                eyebrow = AppStrings.tr("Car Wash Window", "Okno na myjnię"),
                headline = carWash.headline,
                detail = carWash.detail,
                accentColor = when (carWash.qualityLevel) {
                    2 -> Color(0xFF10B981)
                    1 -> palette.accentSky
                    else -> Color(0xFFF59E0B)
                },
                palette = palette,
            )
            DriverInsightMiniCard(
                modifier = Modifier.weight(1f),
                eyebrow = AppStrings.tr("Morning Frost", "Poranny szron"),
                headline = morningFrost.headline,
                detail = morningFrost.detail,
                accentColor = if (morningFrost.highRisk) Color(0xFFF59E0B) else palette.accentSky,
                palette = palette,
            )
        }

        // 2c. Seasonal Tire & Washer Fluid Assistant (7°C threshold + 0°C freeze watch)
        val tireAdvice = remember(city, units) { AppStrings.computeSeasonalTireAdvice(city, units) }
        val tireAccent = when (tireAdvice.mode) {
            2 -> Color(0xFF38BDF8)
            1 -> Color(0xFFF59E0B)
            else -> Color(0xFF10B981)
        }
        DriverInsightMiniCard(
            modifier = Modifier.fillMaxWidth(),
            eyebrow = AppStrings.tr("Tires & Washer Fluid", "Opony i płyn do spryskiwaczy"),
            headline = tireAdvice.headline,
            detail = "${tireAdvice.detail} · ${tireAdvice.washerFluidNote}",
            accentColor = tireAccent,
            palette = palette,
        )

        // 3. 7-Day Forecast Expandable List
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(palette.cardBg)
                .border(1.dp, palette.cardBorder, RoundedCornerShape(26.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(
                    text = AppStrings.tr("7-Day Rain Outlook", "Prognoza opadów na 7 dni"),
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                )
                Text(
                    text = "${WeatherFormatters.formatTempShort(weekLow, units)} – ${WeatherFormatters.formatTempShort(weekHigh, units)}",
                    fontSize = 12.sp,
                    color = palette.textSecondary,
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            city.daily.forEachIndexed { idx, day ->
                val isExpanded = expandedDayIdx == idx
                val leftFrac = ((day.lowC - weekLow).toFloat() / weekSpan.toFloat()).coerceIn(0f, 0.88f)
                val widthFrac = ((day.highC - day.lowC).toFloat() / weekSpan.toFloat()).coerceIn(0.12f, 1f - leftFrac)

                if (idx > 0) {
                    HorizontalDivider(color = palette.divider)
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            expandedDayIdx = if (isExpanded) -1 else idx
                            selectedDayIdx = idx
                        }
                        .padding(vertical = 10.dp, horizontal = 6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(modifier = Modifier.weight(1.35f)) {
                            Text(
                                text = AppStrings.localizeDayName(day.day),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textPrimary,
                            )
                            Text(
                                text = "${day.date} · ${AppStrings.conditionLabel(day.condition, day.conditionLabel)}",
                                fontSize = 11.sp,
                                color = palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Row(
                            modifier = Modifier.weight(0.95f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            WeatherGlyphIcon(
                                condition = day.condition,
                                size = 28.dp,
                                onLightSurface = !palette.isDark,
                            )
                            Column {
                                Text(
                                    text = "${day.rainChance}%",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.accentSky,
                                )
                                Text(
                                    text = WeatherFormatters.formatRainTotal(day.rainTotalMm, units),
                                    fontSize = 10.sp,
                                    color = palette.textMuted,
                                    maxLines = 1,
                                )
                            }
                        }

                        // Classic One UI Temperature Range Bar
                        Row(
                            modifier = Modifier.weight(1.25f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = WeatherFormatters.formatTempShort(day.lowC, units),
                                fontSize = 13.sp,
                                color = palette.textSecondary,
                                textAlign = TextAlign.End,
                                modifier = Modifier.width(28.dp),
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(7.dp)
                                    .clip(CircleShape)
                                    .background(palette.trackBg),
                            ) {
                                Row(modifier = Modifier.fillMaxSize()) {
                                    if (leftFrac > 0.005f) {
                                        Spacer(modifier = Modifier.weight(leftFrac))
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(widthFrac)
                                            .fillMaxHeight()
                                            .clip(CircleShape)
                                            .background(
                                                Brush.horizontalGradient(
                                                    listOf(Color(0xFF38BDF8), Color(0xFF3B82F6), Color(0xFFFBBF24))
                                                )
                                            ),
                                    )
                                    val rightFrac = (1f - leftFrac - widthFrac).coerceAtLeast(0f)
                                    if (rightFrac > 0.005f) {
                                        Spacer(modifier = Modifier.weight(rightFrac))
                                    }
                                }
                            }
                            Text(
                                text = WeatherFormatters.formatTempShort(day.highC, units),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textPrimary,
                                modifier = Modifier.width(28.dp),
                            )
                        }
                    }

                    if (isExpanded) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.slotBg)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${AppStrings.tr("Rain window", "Okno opadów")}: ${AppStrings.localizeRainWindow(day.rainWindow)}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.textPrimary,
                                )
                                Text(
                                    text = "${AppStrings.tr("Peak wind", "Maks. wiatr")} ${WeatherFormatters.formatSpeed(day.windKmh, units)} · " +
                                        "${AppStrings.tr("Total", "Suma")} ${WeatherFormatters.formatRainTotal(day.rainTotalMm, units)}",
                                    fontSize = 11.sp,
                                    color = palette.textSecondary,
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
    }
}

@Composable
private fun DayDetailChartCard(
    days: List<DailyForecastItem>,
    selectedDayIdx: Int,
    selectedDay: DailyForecastItem,
    chartMode: DayDetailChartMode,
    units: UnitSystem,
    palette: MobilePalette,
    onSelectDay: (Int) -> Unit,
    onSelectChartMode: (DayDetailChartMode) -> Unit,
) {
    val rainSlots = remember(selectedDay) { MockWeatherRepository.buildDayRainTimeline(selectedDay) }
    val tempSlots = remember(selectedDay) { MockWeatherRepository.buildDayTempTimeline(selectedDay) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(palette.cardBg)
            .border(1.dp, palette.cardBorder, RoundedCornerShape(26.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header + Rain / Temp Mode Toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${AppStrings.localizeDayName(selectedDay.day)} · ${selectedDay.date}",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                )
                Text(
                    text = if (chartMode == DayDetailChartMode.RAIN) {
                        "${AppStrings.tr("24h Rain Timeline", "Opady 24h")} · ${AppStrings.localizeRainWindow(selectedDay.rainWindow)}"
                    } else {
                        "${AppStrings.tr("24h Temperature & Feels Like", "Temperatura i odczuwalna 24h")}"
                    },
                    fontSize = 12.sp,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.slotBg)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                ChartTogglePill(
                    label = AppStrings.tr("Rain", "Deszcz"),
                    active = chartMode == DayDetailChartMode.RAIN,
                    palette = palette,
                    onClick = { onSelectChartMode(DayDetailChartMode.RAIN) },
                )
                ChartTogglePill(
                    label = AppStrings.tr("Temp", "Temp."),
                    active = chartMode == DayDetailChartMode.TEMP,
                    palette = palette,
                    onClick = { onSelectChartMode(DayDetailChartMode.TEMP) },
                )
            }
        }

        // 7-Day Quick Selector Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            days.forEachIndexed { idx, d ->
                val active = idx == selectedDayIdx
                Column(
                    modifier = Modifier
                        .width(58.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (active) palette.accentBlue else palette.slotBg)
                        .clickable { onSelectDay(idx) }
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = AppStrings.localizeDayName(d.day),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (active) Color.White else palette.textPrimary,
                        maxLines = 1,
                    )
                    Text(
                        text = if (chartMode == DayDetailChartMode.RAIN) {
                            "${d.rainChance}%"
                        } else {
                            WeatherFormatters.formatTempShort(d.highC, units)
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (active) Color(0xFFDBEAFE) else palette.accentSky,
                        maxLines = 1,
                    )
                }
            }
        }

        if (chartMode == DayDetailChartMode.RAIN) {
            val peakSlot = rainSlots.maxByOrNull { it.mmPerHour }
            val peakRate = peakSlot?.mmPerHour ?: 0.0
            val maxScale = if (peakRate >= 0.15) max(2.5, peakRate * 1.25) else 6.0

            // 9x 3-Hour Rain Bars (00:00 to 00:00)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(136.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                rainSlots.forEach { slot ->
                    val frac = if (slot.mmPerHour < 0.08) {
                        0.09f
                    } else {
                        ((slot.mmPerHour / maxScale).toFloat()).coerceIn(0.20f, 1f)
                    }
                    val color = when {
                        slot.mmPerHour >= 6.5 -> Color(0xFFFBBF24)
                        slot.mmPerHour >= 2.2 -> Color(0xFF3B82F6)
                        slot.mmPerHour >= 0.15 -> Color(0xFF38BDF8)
                        else -> palette.dryBar
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        Text(
                            text = if (slot.mmPerHour >= 0.1) String.format("%.1f", slot.mmPerHour) else "",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                            maxLines = 1,
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.BottomCenter,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight(frac)
                                    .clip(RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp, bottomStart = 3.dp, bottomEnd = 3.dp))
                                    .background(color),
                            )
                        }
                        Spacer(modifier = Modifier.height(5.dp))
                        Text(
                            text = slot.hourLabel.take(2),
                            fontSize = 10.sp,
                            color = palette.textSecondary,
                            maxLines = 1,
                        )
                        Text(
                            text = "${slot.rainChance}%",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (slot.rainChance >= 50) palette.accentSky else palette.textMuted,
                            maxLines = 1,
                        )
                    }
                }
            }

            // Summary Metrics Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MiniStatBox(
                    modifier = Modifier.weight(1f),
                    label = AppStrings.tr("Expected rain", "Ile spadnie"),
                    value = WeatherFormatters.formatRainTotal(selectedDay.rainTotalMm, units),
                    palette = palette,
                    highlight = true,
                )
                MiniStatBox(
                    modifier = Modifier.weight(1f),
                    label = AppStrings.tr("Peak Rate", "Maks. natęż."),
                    value = WeatherFormatters.formatRainRate(peakRate, units),
                    palette = palette,
                    highlight = false,
                )
                MiniStatBox(
                    modifier = Modifier.weight(1f),
                    label = AppStrings.tr("Chance", "Szansa"),
                    value = "${selectedDay.rainChance}%",
                    palette = palette,
                    highlight = false,
                )
            }
        } else {
            val minT = tempSlots.minOfOrNull { minOf(it.tempC, it.feelsLikeC) } ?: selectedDay.lowC
            val maxT = tempSlots.maxOfOrNull { maxOf(it.tempC, it.feelsLikeC) } ?: selectedDay.highC
            val tSpan = max(4, maxT - minT)

            // Smooth 24h Temperature & Feels-Like Curve
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(116.dp)
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                ) {
                    if (tempSlots.size >= 2) {
                        val w = size.width
                        val h = size.height
                        val stepX = w / (tempSlots.size - 1).toFloat()

                        fun yFor(temp: Int): Float {
                            val norm = ((temp - minT).toFloat() / tSpan.toFloat()).coerceIn(0f, 1f)
                            return h - (norm * (h * 0.78f) + h * 0.11f)
                        }

                        // Reference horizontal guide lines
                        val guideColor = palette.divider
                        drawLine(guideColor, Offset(0f, h * 0.15f), Offset(w, h * 0.15f), 1.5f)
                        drawLine(guideColor, Offset(0f, h * 0.52f), Offset(w, h * 0.52f), 1.5f)
                        drawLine(guideColor, Offset(0f, h * 0.89f), Offset(w, h * 0.89f), 1.5f)

                        // Feels-like dashed curve
                        val feelsPath = Path()
                        tempSlots.forEachIndexed { i, slot ->
                            val pt = Offset(i * stepX, yFor(slot.feelsLikeC))
                            if (i == 0) feelsPath.moveTo(pt.x, pt.y) else feelsPath.lineTo(pt.x, pt.y)
                        }
                        drawPath(
                            path = feelsPath,
                            color = palette.accentSky.copy(alpha = 0.75f),
                            style = Stroke(
                                width = 3.5f,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f),
                            ),
                        )

                        // Main temperature line + soft area fill
                        val linePath = Path()
                        val areaPath = Path()
                        tempSlots.forEachIndexed { i, slot ->
                            val x = i * stepX
                            val y = yFor(slot.tempC)
                            if (i == 0) {
                                linePath.moveTo(x, y)
                                areaPath.moveTo(x, h)
                                areaPath.lineTo(x, y)
                            } else {
                                linePath.lineTo(x, y)
                                areaPath.lineTo(x, y)
                            }
                        }
                        areaPath.lineTo(w, h)
                        areaPath.close()

                        drawPath(
                            path = areaPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(Color(0x4DFBBF24), Color(0x00FBBF24)),
                            ),
                        )
                        drawPath(
                            path = linePath,
                            color = Color(0xFFFBBF24),
                            style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )

                        tempSlots.forEachIndexed { i, slot ->
                            val pt = Offset(i * stepX, yFor(slot.tempC))
                            drawCircle(color = palette.cardBg, radius = 6.5f, center = pt)
                            drawCircle(color = Color(0xFFFBBF24), radius = 4.5f, center = pt)
                        }
                    }
                }

                // Temperature + Hour Labels Row (00:00 to 00:00)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    tempSlots.forEach { slot ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = WeatherFormatters.formatTempShort(slot.tempC, units),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textPrimary,
                                maxLines = 1,
                            )
                            Text(
                                text = slot.hourLabel.take(2),
                                fontSize = 9.5.sp,
                                color = palette.textMuted,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            // High / Low / Feels-Like Summary
            val feelsAvg = tempSlots.map { it.feelsLikeC }.average().toInt()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MiniStatBox(
                    modifier = Modifier.weight(1f),
                    label = AppStrings.tr("High", "Maks."),
                    value = WeatherFormatters.formatTempShort(selectedDay.highC, units),
                    palette = palette,
                    highlight = true,
                )
                MiniStatBox(
                    modifier = Modifier.weight(1f),
                    label = AppStrings.tr("Low", "Min."),
                    value = WeatherFormatters.formatTempShort(selectedDay.lowC, units),
                    palette = palette,
                    highlight = false,
                )
                MiniStatBox(
                    modifier = Modifier.weight(1f),
                    label = AppStrings.tr("Feels Avg", "Odczuw."),
                    value = WeatherFormatters.formatTempShort(feelsAvg, units),
                    palette = palette,
                    highlight = false,
                )
            }
        }
    }
}

@Composable
private fun ChartTogglePill(
    label: String,
    active: Boolean,
    palette: MobilePalette,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (active) palette.accentBlue else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (active) Color.White else palette.textSecondary,
        )
    }
}

@Composable
private fun MiniStatBox(
    modifier: Modifier,
    label: String,
    value: String,
    palette: MobilePalette,
    highlight: Boolean,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (highlight) palette.accentBlue else palette.slotBg)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            color = if (highlight) Color(0xFFDBEAFE) else palette.textSecondary,
            maxLines = 1,
        )
        Text(
            text = value,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (highlight) Color.White else palette.textPrimary,
            maxLines = 1,
        )
    }
}

@Composable
private fun DriverInsightMiniCard(
    modifier: Modifier,
    eyebrow: String,
    headline: String,
    detail: String,
    accentColor: Color,
    palette: MobilePalette,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(palette.cardBg)
            .border(1.dp, palette.cardBorder, RoundedCornerShape(22.dp))
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(8.dp)
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(accentColor),
            )
            Text(
                text = eyebrow,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = headline,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = detail,
            fontSize = 11.sp,
            color = palette.textSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
