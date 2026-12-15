package com.nikarmo.autoweather.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nikarmo.autoweather.data.AirQualityInfo
import com.nikarmo.autoweather.data.AppStrings
import com.nikarmo.autoweather.data.ImgwWarning
import com.nikarmo.autoweather.data.LiveRadarBitmapBundle
import com.nikarmo.autoweather.data.MockWeatherRepository
import com.nikarmo.autoweather.data.RouteWeatherReport
import com.nikarmo.autoweather.data.UnitSystem
import com.nikarmo.autoweather.data.WeatherCityData
import com.nikarmo.autoweather.data.WeatherCondition
import com.nikarmo.autoweather.data.WeatherFormatters
import com.nikarmo.autoweather.data.WeatherProvider
import java.util.Locale
import kotlin.math.max

@Composable
fun MobileNowTab(
    city: WeatherCityData,
    cities: List<WeatherCityData>,
    units: UnitSystem,
    provider: WeatherProvider,
    palette: MobilePalette,
    radarBundle: LiveRadarBitmapBundle?,
    routeDestinationId: String?,
    routeWeather: RouteWeatherReport?,
    isLoadingRoute: Boolean,
    onSelectRouteDestination: (String?) -> Unit,
    onOpenTab: (MobileTab) -> Unit,
) {
    LaunchedEffect(city.id, (city.lat * 100.0).toInt(), (city.lng * 100.0).toInt(), provider, palette.isDark) {
        MockWeatherRepository.refreshRadarIfNeeded(isDark = palette.isDark)
    }

    var selectedBarIdx by remember(city.id) { mutableIntStateOf(0) }
    LaunchedEffect(city.id, city.nowcast60m) {
        var peakIdx = 0
        var peakVal = -1.0
        city.nowcast60m.forEachIndexed { idx, pt ->
            if (pt.mmPerHour > peakVal) {
                peakVal = pt.mmPerHour
                peakIdx = idx
            }
        }
        selectedBarIdx = if (peakVal > 0.2) peakIdx else 0
    }

    val safeBarIdx = selectedBarIdx.coerceIn(0, (city.nowcast60m.size - 1).coerceAtLeast(0))
    val selectedPoint = city.nowcast60m.getOrNull(safeBarIdx)
    val maxRate = max(8.0, city.nowcast60m.maxOfOrNull { it.mmPerHour } ?: 8.0)
    val peakRate = city.nowcast60m.maxOfOrNull { it.mmPerHour } ?: 0.0
    val isRainy = city.condition == WeatherCondition.DRIZZLE ||
        city.condition == WeatherCondition.RAIN ||
        city.condition == WeatherCondition.HEAVY_RAIN ||
        city.condition == WeatherCondition.THUNDERSTORM
    val isSleet = city.condition == WeatherCondition.SLEET
    val isSnowy = city.condition == WeatherCondition.SNOW
    val isFoggy = city.condition == WeatherCondition.FOG

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // 1. One UI Atmospheric Weather Hero Card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(Brush.linearGradient(heroGradientForCondition(city.condition, city.isDay))),
        ) {
            if (!city.isDay && (city.condition == WeatherCondition.CLEAR || city.condition == WeatherCondition.PARTLY_CLOUDY)) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    val stars = listOf(
                        Triple(0.14f, 0.16f, 2.2f),
                        Triple(0.32f, 0.12f, 1.8f),
                        Triple(0.56f, 0.19f, 2.4f),
                        Triple(0.76f, 0.13f, 2.0f),
                        Triple(0.88f, 0.28f, 2.2f),
                        Triple(0.22f, 0.42f, 1.6f),
                        Triple(0.68f, 0.44f, 1.9f),
                        Triple(0.91f, 0.56f, 1.7f),
                    )
                    stars.forEach { (sx, sy, sr) ->
                        drawCircle(
                            color = Color(0x88E0F2FE),
                            radius = sr,
                            center = Offset(size.width * sx, size.height * sy),
                        )
                    }
                }
            } else if (isRainy || isSleet) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    val positions = listOf(0.14f, 0.28f, 0.44f, 0.62f, 0.78f, 0.90f)
                    positions.forEachIndexed { idx, frac ->
                        val sx = size.width * frac
                        val sy = size.height * (0.08f + (idx % 3) * 0.22f)
                        drawLine(
                            color = Color(0x45BAE6FD),
                            start = Offset(sx, sy),
                            end = Offset(sx - 10f, sy + 42f),
                            strokeWidth = 2.2f,
                            cap = StrokeCap.Round,
                        )
                    }
                    if (isSleet) {
                        val flakes = listOf(
                            Triple(0.20f, 0.34f, 3.6f),
                            Triple(0.37f, 0.62f, 3.0f),
                            Triple(0.55f, 0.24f, 3.8f),
                            Triple(0.71f, 0.56f, 3.2f),
                            Triple(0.85f, 0.32f, 3.4f),
                        )
                        flakes.forEach { (fx, fy, fr) ->
                            drawCircle(
                                color = Color(0x70E0F2FE),
                                radius = fr,
                                center = Offset(size.width * fx, size.height * fy),
                            )
                        }
                    }
                }
            } else if (isSnowy) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    val flakes = listOf(
                        Triple(0.12f, 0.18f, 3.8f),
                        Triple(0.26f, 0.56f, 2.8f),
                        Triple(0.39f, 0.28f, 4.2f),
                        Triple(0.54f, 0.68f, 3.2f),
                        Triple(0.67f, 0.20f, 3.6f),
                        Triple(0.79f, 0.48f, 2.8f),
                        Triple(0.89f, 0.26f, 4.0f),
                        Triple(0.93f, 0.72f, 3.0f),
                    )
                    flakes.forEach { (fx, fy, fr) ->
                        drawCircle(
                            color = Color(0x70E0F2FE),
                            radius = fr,
                            center = Offset(size.width * fx, size.height * fy),
                        )
                    }
                }
            } else if (isFoggy) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    if (size.width <= 0f || size.height <= 0f) return@Canvas
                    val bands = listOf(
                        Triple(0.22f, 0.18f, 0.14f),
                        Triple(0.45f, 0.24f, 0.18f),
                        Triple(0.68f, 0.20f, 0.16f),
                        Triple(0.86f, 0.16f, 0.14f),
                    )
                    bands.forEachIndexed { idx, (yFrac, alpha, hFrac) ->
                        val bandH = size.height * hFrac
                        val topY = size.height * yFrac - bandH * 0.5f
                        val startX = if (idx % 2 == 0) 0f else size.width * 0.12f
                        val endX = if (idx % 2 == 0) size.width * 0.88f else size.width
                        drawRoundRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color(0xFFE2E8F0).copy(alpha = alpha),
                                    Color(0xFFF1F5F9).copy(alpha = alpha),
                                    Color.Transparent,
                                ),
                                startX = startX,
                                endX = endX,
                            ),
                            topLeft = Offset(startX, topY),
                            size = androidx.compose.ui.geometry.Size(endX - startX, bandH),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(bandH * 0.5f, bandH * 0.5f),
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                val cleanedRegion = AppStrings.cleanRegionName(city.region)
                val subtitleLeft = if (city.isCurrentLocation) {
                    String.format(Locale.US, "GPS · %.2f°, %.2f°", city.lat, city.lng)
                } else {
                    city.routeCorridor
                }
                val compactSource = city.dataSourceLabel.substringBefore(" +").trim()

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onOpenTab(MobileTab.PLACES) }
                        .padding(vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${city.name} ›",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (cleanedRegion.isNotEmpty()) {
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = cleanedRegion,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xE6FFFFFF),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = subtitleLeft,
                            fontSize = 12.sp,
                            color = Color(0xCCBAE6FD),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        val freshness = AppStrings.formatUpdatedAgo(city.lastUpdatedMs)
                        val sourceWithTime = when {
                            compactSource.isNotEmpty() && freshness.isNotEmpty() -> "$compactSource · $freshness"
                            compactSource.isNotEmpty() -> compactSource
                            else -> freshness
                        }
                        if (sourceWithTime.isNotEmpty()) {
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = sourceWithTime,
                                fontSize = 11.sp,
                                color = Color(0xB3BAE6FD),
                                maxLines = 1,
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = WeatherFormatters.formatTempShort(city.tempC, units),
                                fontSize = 68.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color.White,
                                lineHeight = 72.sp,
                            )
                            Text(
                                text = AppStrings.conditionLabel(city.condition, city.conditionLabel),
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        WeatherGlyphIcon(
                            condition = city.condition,
                            size = 82.dp,
                            onLightSurface = false,
                            isDay = city.isDay,
                        )
                    }

                    Text(
                        text = "${AppStrings.tr("Feels", "Odczuw.")} ${WeatherFormatters.formatTempShort(city.feelsLikeC, units)} · " +
                            "${AppStrings.tr("H", "Maks.")} ${WeatherFormatters.formatTempShort(city.highC, units)} / " +
                            "${AppStrings.tr("L", "Min.")} ${WeatherFormatters.formatTempShort(city.lowC, units)}",
                        fontSize = 13.sp,
                        color = Color(0xD9E0F2FE),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    val aq: AirQualityInfo? = city.airQuality
                    if (aq != null) {
                        val dotColor = when (aq.level.coerceIn(0, 5)) {
                            0, 1 -> Color(0xFF4ADE80)
                            2 -> Color(0xFFFACC15)
                            3 -> Color(0xFFFB923C)
                            4 -> Color(0xFFF87171)
                            else -> Color(0xFFC084FC)
                        }
                        val pm25Val = aq.pm25
                        val pmPart = if (pm25Val != null) "PM2.5 ${Math.round(pm25Val)} µg/m³" else null
                        val meta = when {
                            aq.source == "GIOŚ" && pmPart != null -> "GIOŚ · $pmPart"
                            aq.source == "GIOŚ" -> "GIOŚ"
                            aq.eaqi != null && pmPart != null -> "AQI ${aq.eaqi} · $pmPart"
                            aq.eaqi != null -> "AQI ${aq.eaqi}"
                            pmPart != null -> pmPart
                            else -> aq.source
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(dotColor),
                                )
                                Text(
                                    text = "${AppStrings.tr("Air", "Powietrze")}: ${AppStrings.tr(aq.labelEn, aq.labelPl)}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = meta,
                                fontSize = 11.sp,
                                color = Color(0xCCE0F2FE),
                                maxLines = 1,
                            )
                        }
                    }
                }

                HorizontalDivider(color = Color(0x28FFFFFF))

                val heroWindshield = AppStrings.windshieldRisk(city.tempC, city.dewPointC, city.humidity)
                val heroGlassLabel = if (heroWindshield != null) {
                    heroWindshield.first
                } else {
                    AppStrings.tr("Clear glass", "Szyby czyste")
                }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "${AppStrings.tr("Road", "Droga")} ${AppStrings.roadCondition(city.roadCondition)} · $heroGlassLabel",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFFCD34D),
                    )
                    Text(
                        text = city.drivingAdvisory,
                        fontSize = 13.sp,
                        color = Color(0xE6E2E8F0),
                        lineHeight = 18.sp,
                    )
                    val topWarning: ImgwWarning? = city.imgwWarnings.firstOrNull()
                    if (topWarning != null) {
                        val extraTag = if (city.imgwWarnings.size > 1) " (+${city.imgwWarnings.size - 1})" else ""
                        val untilTag = if (topWarning.validToShort.isNotEmpty()) {
                            " (${AppStrings.tr("to", "do")} ${topWarning.validToShort})"
                        } else {
                            ""
                        }
                        val warnTint = when (topWarning.level) {
                            3 -> Color(0xFFFCA5A5)
                            2 -> Color(0xFFFDBA74)
                            else -> Color(0xFFFDE68A)
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "IMGW ${topWarning.level}° · ${topWarning.event}$extraTag$untilTag",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = warnTint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (topWarning.description.isNotEmpty()) {
                            Text(
                                text = topWarning.description,
                                fontSize = 12.sp,
                                color = Color(0xCCE2E8F0),
                                lineHeight = 16.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        // 2. Interactive 60-Minute Rain Nowcast Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(palette.cardBg)
                .border(1.dp, palette.cardBorder, RoundedCornerShape(26.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${AppStrings.tr("60-Minute Rain Forecast", "60-minutowa prognoza opadów")} · ${AppStrings.tr("5-min", "co 5 min")}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textSecondary,
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = AppStrings.localizeRainHeadline(city.rainSummaryHeadline),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                        lineHeight = 25.sp,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = city.rainSummarySubtext,
                        fontSize = 13.sp,
                        color = palette.textSecondary,
                        lineHeight = 18.sp,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.slotBg)
                        .clickable { onOpenTab(MobileTab.RADAR) }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                ) {
                    Text(
                        text = AppStrings.tr("Radar ↗", "Radar ↗"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.accentSky,
                    )
                }
            }

            if (selectedPoint != null) {
                HorizontalDivider(color = palette.divider)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Text(
                            text = AppStrings.localizeHourLabel(selectedPoint.label),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.accentSky,
                        )
                        Text(
                            text = WeatherFormatters.formatRainRate(selectedPoint.mmPerHour, units),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = AppStrings.rainIntensity(selectedPoint.intensityLabel),
                            fontSize = 12.sp,
                            color = palette.textSecondary,
                        )
                    }
                    Text(
                        text = "${AppStrings.tr("Chance", "Szansa")} ${selectedPoint.probability}%",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textSecondary,
                    )
                }
                HorizontalDivider(color = palette.divider)
            }

            // Interactive 12-bar chart
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                city.nowcast60m.forEachIndexed { idx, pt ->
                    val isSelected = idx == safeBarIdx
                    val fraction = if (pt.mmPerHour < 0.08) {
                        0.09f
                    } else {
                        ((pt.mmPerHour / maxRate).toFloat()).coerceIn(0.18f, 1f)
                    }
                    val barColor = when {
                        pt.mmPerHour >= 6.5 -> Color(0xFFFBBF24)
                        pt.mmPerHour >= 2.2 -> Color(0xFF3B82F6)
                        pt.mmPerHour >= 0.15 -> Color(0xFF38BDF8)
                        else -> palette.dryBar
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { selectedBarIdx = idx },
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(fraction)
                                .clip(RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp, bottomStart = 3.dp, bottomEnd = 3.dp))
                                .background(barColor)
                                .then(
                                    if (isSelected) {
                                        Modifier.border(
                                            width = 2.dp,
                                            color = if (palette.isDark) Color.White else palette.accentBlue,
                                            shape = RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp, bottomStart = 3.dp, bottomEnd = 3.dp),
                                        )
                                    } else {
                                        Modifier
                                    }
                                ),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(AppStrings.nowLabel(), fontSize = 11.sp, color = palette.textMuted)
                Text("+15m", fontSize = 11.sp, color = palette.textMuted)
                Text("+30m", fontSize = 11.sp, color = palette.textMuted)
                Text("+45m", fontSize = 11.sp, color = palette.textMuted)
                Text("+60m", fontSize = 11.sp, color = palette.textMuted)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    LegendDot(Color(0xFF38BDF8), AppStrings.tr("Light", "Lekki"), palette)
                    LegendDot(Color(0xFF3B82F6), AppStrings.tr("Moderate", "Umiark."), palette)
                    LegendDot(Color(0xFFFBBF24), AppStrings.tr("Heavy", "Silny"), palette)
                }
                Text(
                    text = "${AppStrings.tr("Peak", "Maks.")} ${WeatherFormatters.formatRainRate(peakRate, units)}",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = palette.textSecondary,
                )
            }
        }

        // 2b. Route / Trip Weather Card (Origin -> Midpoint -> Destination)
        val destCandidates = cities.filter { it.id != city.id }
        if (destCandidates.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(palette.cardBg)
                    .border(1.dp, palette.cardBorder, RoundedCornerShape(26.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = AppStrings.tr("Trip Weather", "Pogoda na trasie"),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                        )
                        val subTxt = if (routeWeather != null) {
                            val distTxt = WeatherFormatters.formatDistance(routeWeather.distanceKm.toDouble(), units)
                            val etaTxt = if (routeWeather.estimatedDriveMin >= 60) {
                                "${routeWeather.estimatedDriveMin / 60}h ${routeWeather.estimatedDriveMin % 60}m"
                            } else {
                                "${routeWeather.estimatedDriveMin}m"
                            }
                            "${routeWeather.originName} → ${routeWeather.destinationName} · $distTxt (~$etaTxt)"
                        } else {
                            AppStrings.tr(
                                "Pick a saved destination to check weather along your drive",
                                "Wybierz zapisany cel, aby sprawdzić pogodę na trasie",
                            )
                        }
                        Text(
                            text = subTxt,
                            fontSize = 12.sp,
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (routeDestinationId != null) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.slotBg)
                                .clickable { onSelectRouteDestination(null) }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = AppStrings.tr("Clear", "Wyczyść"),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textSecondary,
                            )
                        }
                    }
                }

                // Destination selector chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    destCandidates.take(8).forEach { dest ->
                        val active = dest.id == routeDestinationId
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) palette.accentBlue else palette.slotBg)
                                .clickable {
                                    onSelectRouteDestination(if (active) null else dest.id)
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = "→ ${dest.name}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (active) Color.White else palette.textPrimary,
                            )
                        }
                    }
                }

                if (isLoadingRoute && routeWeather == null) {
                    Text(
                        text = AppStrings.tr(
                            "Fetching Start → Midpoint → Destination forecast…",
                            "Pobieranie prognozy Start → Połowa → Cel…",
                        ),
                        fontSize = 12.sp,
                        color = palette.accentSky,
                        fontWeight = FontWeight.Medium,
                    )
                } else if (routeWeather != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        routeWeather.points.take(3).forEachIndexed { idx, pt ->
                            val roleColor = when (idx) {
                                0 -> palette.accentSky
                                1 -> palette.accentAmber
                                else -> Color(0xFF34D399)
                            }
                            val roadColor = when {
                                pt.imgwLevel >= 2 || pt.roadCondition == "Icy" || pt.roadCondition == "Standing Water" -> Color(0xFFF87171)
                                pt.imgwLevel == 1 || pt.roadCondition == "Slushy" || pt.rainMmH >= 2.0 -> palette.accentAmber
                                pt.rainMmH >= 0.15 -> palette.accentSky
                                else -> Color(0xFF34D399)
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(palette.slotBg)
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = if (pt.etaMinutes == 0) {
                                        AppStrings.tr(pt.roleEn, pt.rolePl)
                                    } else {
                                        "${AppStrings.tr(pt.roleEn, pt.rolePl)} · ${pt.etaClock}"
                                    },
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = roleColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = pt.name,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    WeatherGlyphIcon(
                                        condition = pt.condition,
                                        size = 24.dp,
                                        onLightSurface = !palette.isDark,
                                        isDay = city.isDay,
                                    )
                                    Text(
                                        text = WeatherFormatters.formatTempShort(pt.tempC, units),
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.textPrimary,
                                    )
                                }
                                Text(
                                    text = if (pt.imgwLevel > 0) {
                                        "IMGW ${pt.imgwLevel}° · ${AppStrings.roadCondition(pt.roadCondition)}"
                                    } else {
                                        "${AppStrings.roadCondition(pt.roadCondition)} · ${pt.rainChance}%"
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = roadColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    val summaryColor = when {
                        routeWeather.maxImgwLevel >= 2 || routeWeather.worstRoadCondition == "Icy" -> Color(0xFFF87171)
                        routeWeather.maxImgwLevel == 1 || routeWeather.worstRoadCondition == "Wet" -> palette.accentAmber
                        else -> palette.accentSky
                    }
                    Text(
                        text = AppStrings.tr(routeWeather.summaryEn, routeWeather.summaryPl),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = summaryColor,
                        lineHeight = 17.sp,
                    )
                }
            }
        }

        // 3. Compact Live Rain Radar Preview Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(palette.cardBg)
                .border(1.dp, palette.cardBorder, RoundedCornerShape(26.dp))
                .clickable { onOpenTab(MobileTab.RADAR) },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${AppStrings.tr("Rain Radar", "Radar opadów")} · ${city.name}",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${provider.radarLabel} · ${WeatherFormatters.formatRainRate(city.rainRateMmH, units)}",
                        fontSize = 12.sp,
                        color = palette.textSecondary,
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.slotBg)
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = AppStrings.tr("Full Map", "Pełna mapa"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.accentSky,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .background(if (palette.isDark) Color(0xFF0C121D) else Color(0xFFE6EEF7)),
            ) {
                val bmp = if (radarBundle != null && radarBundle.cityId == city.id) {
                    radarBundle.bitmap
                } else {
                    null
                }
                if (bmp != null && !bmp.isRecycled) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = AppStrings.tr("Rain Radar", "Radar opadów"),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.5f
                    val ringColor = if (palette.isDark) Color(0x4094A3B8) else Color(0x45475569)
                    val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 12f), 0f)
                    drawCircle(ringColor, radius = minOf(size.width, size.height) * 0.24f, center = Offset(cx, cy), style = Stroke(2f, pathEffect = dash))
                    drawCircle(ringColor, radius = minOf(size.width, size.height) * 0.44f, center = Offset(cx, cy), style = Stroke(2f, pathEffect = dash))
                    // Vehicle GPS Disc
                    drawCircle(if (palette.isDark) Color(0xFF0B0E14) else Color.White, radius = 15f, center = Offset(cx, cy))
                    drawCircle(Color(0xFF3B82F6), radius = 15f, center = Offset(cx, cy), style = Stroke(3.5f))
                    val arrow = Path().apply {
                        moveTo(cx, cy - 8f)
                        lineTo(cx + 6f, cy + 6f)
                        lineTo(cx, cy + 3f)
                        lineTo(cx - 6f, cy + 6f)
                        close()
                    }
                    drawPath(arrow, color = Color(0xFF3B82F6))
                }
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (palette.isDark) Color(0xD90D131E) else Color(0xE6FFFFFF))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(AppStrings.tr("Light", "Lekki"), fontSize = 10.sp, color = palette.textSecondary)
                    Box(
                        modifier = Modifier
                            .width(72.dp)
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color(0xFF38BDF8), Color(0xFF2563EB), Color(0xFFFACC15), Color(0xFFF97316))
                                )
                            ),
                    )
                    Text(AppStrings.tr("Heavy", "Silny"), fontSize = 10.sp, color = palette.textSecondary)
                }
            }
        }

        // 4. Driving Conditions 2x2 Grid
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(palette.cardBg)
                .border(1.dp, palette.cardBorder, RoundedCornerShape(26.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = AppStrings.tr("Driving Conditions", "Warunki drogowe"),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                )
                Text(
                    text = "${AppStrings.tr("Rain", "Opady")} ${WeatherFormatters.formatRainRate(city.rainRateMmH, units)}",
                    fontSize = 12.sp,
                    color = palette.accentSky,
                    fontWeight = FontWeight.Medium,
                )
            }

            val crosswind = AppStrings.crosswindAlert(city.windGustKmh)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                DrivingMetricTile(
                    modifier = Modifier.weight(1f),
                    label = AppStrings.tr("Visibility", "Widoczność"),
                    value = WeatherFormatters.formatDistance(city.visibilityKm, units),
                    subtext = AppStrings.visibilityStatus(city.visibilityKm),
                    palette = palette,
                    accentColor = if (city.visibilityKm < 2.0) palette.accentAmber else null,
                    icon = { EyeGlyph(if (city.visibilityKm < 2.0) palette.accentAmber else palette.accentSky) },
                )
                DrivingMetricTile(
                    modifier = Modifier.weight(1f),
                    label = AppStrings.tr("Wind", "Wiatr"),
                    value = WeatherFormatters.formatSpeed(city.windKmh, units),
                    subtext = if (crosswind != null) {
                        "${crosswind.first} · ${WeatherFormatters.formatSpeed(city.windGustKmh, units)}"
                    } else {
                        "${AppStrings.windDir(city.windDirection)} · ${AppStrings.tr("Gusts", "Porywy")} ${WeatherFormatters.formatSpeed(city.windGustKmh, units)}"
                    },
                    palette = palette,
                    accentColor = if (crosswind != null) palette.accentAmber else null,
                    icon = { WindGlyph(if (crosswind != null) palette.accentAmber else palette.accentSky) },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                DrivingMetricTile(
                    modifier = Modifier.weight(1f),
                    label = AppStrings.tr("Humidity", "Wilgotność"),
                    value = "${city.humidity}%",
                    subtext = "${AppStrings.tr("Dew pt", "Punkt rosy")} ${WeatherFormatters.formatTempShort(city.dewPointC, units)}",
                    palette = palette,
                    icon = { DropletGlyph(palette.accentSky) },
                )
                DrivingMetricTile(
                    modifier = Modifier.weight(1f),
                    label = AppStrings.tr("Pressure", "Ciśnienie"),
                    value = "${city.pressureHpa} hPa",
                    subtext = AppStrings.pressureTrendLabel(city.pressureTrend),
                    palette = palette,
                    icon = { GaugeGlyph(palette.accentSky) },
                )
            }

            if (city.sunriseTime.isNotEmpty() && city.sunsetTime.isNotEmpty()) {
                val daylightMins = city.daylightMinutesLeft
                val daylightCountdown = if (daylightMins != null) {
                    AppStrings.formatDaylightCountdown(daylightMins, city.isDay)
                } else {
                    ""
                }
                val rawProgress = city.daylightProgress
                val progress = if (rawProgress != null && rawProgress.isFinite()) {
                    rawProgress.coerceIn(0f, 1f)
                } else {
                    null
                }
                val coldDuskWarning = city.isDay &&
                    city.daylightMinutesLeft != null &&
                    city.daylightMinutesLeft <= 60 &&
                    city.tempC <= 4

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(palette.slotBg)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (city.isDay) {
                                AppStrings.tr("Daylight", "Światło dzienne")
                            } else {
                                AppStrings.tr("Night until dawn", "Noc do świtu")
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = palette.textSecondary,
                        )
                        if (daylightCountdown.isNotEmpty()) {
                            Text(
                                text = daylightCountdown,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (city.isDay) palette.accentAmber else palette.accentSky,
                            )
                        }
                    }

                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(14.dp),
                    ) {
                        if (size.width <= 0f || size.height <= 0f) return@Canvas
                        val trackY = size.height * 0.5f
                        val trackH = 5.dp.toPx()
                        val trackColor = if (palette.isDark) Color(0x3394A3B8) else Color(0x261E293B)
                        drawRoundRect(
                            color = trackColor,
                            topLeft = Offset(0f, trackY - trackH * 0.5f),
                            size = Size(size.width, trackH),
                            cornerRadius = CornerRadius(trackH, trackH),
                        )
                        if (progress != null && size.width > 0f) {
                            val fillW = (size.width * progress).coerceIn(trackH.coerceAtMost(size.width), size.width)
                            val barColors = if (city.isDay) {
                                listOf(Color(0xFFF59E0B), Color(0xFFFBBF24), Color(0xFFF97316))
                            } else {
                                listOf(Color(0xFF6366F1), Color(0xFF38BDF8), Color(0xFFFDE68A))
                            }
                            drawRoundRect(
                                brush = Brush.horizontalGradient(barColors),
                                topLeft = Offset(0f, trackY - trackH * 0.5f),
                                size = Size(fillW, trackH),
                                cornerRadius = CornerRadius(trackH, trackH),
                            )
                            val dotPad = 6.dp.toPx().coerceAtMost(size.width * 0.5f)
                            val dotX = (size.width * progress).coerceIn(dotPad, (size.width - dotPad).coerceAtLeast(dotPad))
                            drawCircle(
                                color = if (city.isDay) Color(0x55FBBF24) else Color(0x5538BDF8),
                                radius = 7.dp.toPx(),
                                center = Offset(dotX, trackY),
                            )
                            drawCircle(
                                color = if (city.isDay) Color(0xFFFDE68A) else Color(0xFFE0F2FE),
                                radius = 4.2.dp.toPx(),
                                center = Offset(dotX, trackY),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (city.isDay) {
                                "${AppStrings.tr("Sunrise", "Wschód")} ${city.sunriseTime}"
                            } else {
                                "${AppStrings.tr("Sunset", "Zachód")} ${city.sunsetTime}"
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = if (city.isDay) {
                                "${AppStrings.tr("Sunset", "Zachód")} ${city.sunsetTime}"
                            } else {
                                "${AppStrings.tr("Sunrise", "Wschód")} ${city.sunriseTime}"
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = palette.textPrimary,
                        )
                    }

                    if (coldDuskWarning) {
                        Text(
                            text = AppStrings.tr(
                                "Fast road cooling expected after sunset — watch for slick spots.",
                                "Po zachodzie możliwy szybki spadek temp. nawierzchni — uwaga na śliskość.",
                            ),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = palette.accentAmber,
                        )
                    }
                }
            }
        }

        // 5. Next 6 Hours Strip Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(palette.cardBg)
                .border(1.dp, palette.cardBorder, RoundedCornerShape(26.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = AppStrings.tr("Next Hours", "Kolejne godziny"),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                )
                Text(
                    text = AppStrings.tr("7-Day Forecast ›", "Prognoza 7-dniowa ›"),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.accentSky,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onOpenTab(MobileTab.FORECAST) }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                city.hourly.take(8).forEach { slot ->
                    Column(
                        modifier = Modifier
                            .width(74.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(palette.slotBg)
                            .clickable { onOpenTab(MobileTab.FORECAST) }
                            .padding(vertical = 12.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = AppStrings.localizeHourLabel(slot.time),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = palette.textSecondary,
                            maxLines = 1,
                        )
                        WeatherGlyphIcon(
                            condition = slot.condition,
                            size = 32.dp,
                            onLightSurface = !palette.isDark,
                        )
                        Text(
                            text = WeatherFormatters.formatTempShort(slot.tempC, units),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = "${slot.rainChance}%",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.accentSky,
                        )
                        Text(
                            text = if (slot.rainMm > 0.05) WeatherFormatters.formatRainTotal(slot.rainMm, units) else "0.0",
                            fontSize = 10.sp,
                            color = palette.textMuted,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
    }
}

@Composable
private fun DrivingMetricTile(
    modifier: Modifier,
    label: String,
    value: String,
    subtext: String,
    palette: MobilePalette,
    accentColor: Color? = null,
    icon: @Composable () -> Unit,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(palette.slotBg)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            icon()
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = palette.textSecondary,
                maxLines = 1,
            )
        }
        Text(
            text = value,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            color = accentColor ?: palette.textPrimary,
            maxLines = 1,
        )
        Text(
            text = subtext,
            fontSize = 11.sp,
            fontWeight = if (accentColor != null) FontWeight.Medium else FontWeight.Normal,
            color = accentColor ?: palette.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun LegendDot(color: Color, label: String, palette: MobilePalette) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(color),
        )
        Text(text = label, fontSize = 11.sp, color = palette.textSecondary)
    }
}
