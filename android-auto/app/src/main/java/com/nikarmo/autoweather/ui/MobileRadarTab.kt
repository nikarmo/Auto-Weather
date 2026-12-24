package com.nikarmo.autoweather.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nikarmo.autoweather.data.AppStrings
import com.nikarmo.autoweather.data.LiveRadarBitmapBundle
import com.nikarmo.autoweather.data.LiveWeatherApiClient
import com.nikarmo.autoweather.data.MockWeatherRepository
import com.nikarmo.autoweather.data.UnitSystem
import com.nikarmo.autoweather.data.WeatherCityData
import com.nikarmo.autoweather.data.WeatherFormatters
import com.nikarmo.autoweather.data.WeatherProvider
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun MobileRadarTab(
    city: WeatherCityData,
    units: UnitSystem,
    provider: WeatherProvider,
    palette: MobilePalette,
    radarBundle: LiveRadarBitmapBundle?,
) {
    var offsetMinutes by remember(city.id) { mutableFloatStateOf(-30f) }
    var isPlaying by remember { mutableStateOf(true) }
    val mapZoom by MockWeatherRepository.radarZoom.collectAsState()
    val vehicleBearingDeg by MockWeatherRepository.vehicleBearingDeg.collectAsState()
    var panOffset by remember(city.id) { mutableStateOf(Offset.Zero) }
    var showWind by remember { mutableStateOf(true) }
    var showRings by remember { mutableStateOf(true) }
    var showHeadingCone by remember { mutableStateOf(true) }
    var showImgwGrsMap by remember(provider) { mutableStateOf(false) }
    var imgwGrsBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var imgwGrsLabel by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(city.id, (city.lat * 100.0).toInt(), (city.lng * 100.0).toInt(), provider, palette.isDark) {
        MockWeatherRepository.refreshRadarIfNeeded(isDark = palette.isDark)
    }

    LaunchedEffect(provider, showImgwGrsMap) {
        if (provider == WeatherProvider.IMGW && showImgwGrsMap) {
            val fetched = withContext(Dispatchers.IO) {
                runCatching { LiveWeatherApiClient.fetchLatestImgwRainGrsBitmap() }.getOrNull()
            }
            if (fetched != null) {
                imgwGrsBitmap = fetched.first
                imgwGrsLabel = fetched.second
            }
        }
    }

    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            delay(85L)
            val next = offsetMinutes + 1.4f
            offsetMinutes = if (next > 90f) -30f else next
        }
    }

    val roundedOffset = offsetMinutes.roundToInt()
    val offsetLabel = when {
        roundedOffset == 0 -> AppStrings.nowLabel()
        roundedOffset > 0 -> "+$roundedOffset min"
        else -> "$roundedOffset min"
    }

    // Approximate rain rate at vehicle for the chosen timeline offset using 60-min nowcast
    val rateAtOffset = remember(city.nowcast60m, roundedOffset) {
        if (city.nowcast60m.isEmpty()) {
            city.rainRateMmH
        } else {
            val clampedMin = roundedOffset.coerceIn(0, 55)
            val idx = (clampedMin / 5).coerceIn(0, (city.nowcast60m.size - 1).coerceAtLeast(0))
            city.nowcast60m[idx].mmPerHour
        }
    }

    val liveBundle = if (radarBundle != null && radarBundle.cityId == city.id && !radarBundle.bitmap.isRecycled) {
        radarBundle
    } else {
        null
    }
    val validFrames = if (liveBundle != null) {
        liveBundle.frames.filter { !it.bitmap.isRecycled && it.bitmap.width > 0 && it.bitmap.height > 0 }
    } else {
        emptyList()
    }
    val activeFrameIndex = if (validFrames.size > 1) {
        val progress = ((offsetMinutes + 30f) / 120f).coerceIn(0f, 1f)
        (progress * (validFrames.size - 1)).roundToInt().coerceIn(0, validFrames.lastIndex)
    } else {
        0
    }
    val activeFrame = if (validFrames.isNotEmpty()) validFrames[activeFrameIndex] else null
    val visualScale = if (liveBundle != null) {
        2.0.pow((mapZoom - liveBundle.tileZoom).toDouble()).toFloat().coerceIn(0.60f, 3.2f)
    } else {
        2.0.pow((mapZoom - 7.0f).toDouble()).toFloat().coerceIn(0.60f, 3.2f)
    }
    val activeFrameSubtitle = if (activeFrame != null) {
        val phaseTag = if (activeFrame.isNowcast) {
            AppStrings.tr("Forecast", "Prognoza")
        } else {
            AppStrings.tr("Live", "Na żywo")
        }
        "${activeFrame.label} · $phaseTag"
    } else {
        offsetLabel
    }
    val windDeg = compassToDegrees(city.windDirection)
    val effectiveBearing = remember(vehicleBearingDeg, city.id) {
        MockWeatherRepository.getEffectiveRadarBearingDeg()
    }
    val incomingRainSlot = remember(city.nowcast60m) {
        city.nowcast60m.firstOrNull { it.minuteOffset > 0 && it.mmPerHour >= 0.4 }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(28.dp))
                .background(palette.cardBg)
                .border(1.dp, palette.cardBorder, RoundedCornerShape(28.dp)),
        ) {
            // Top Radar Header, with the layer toggles below so they do not squeeze the city name
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
            ) {
                Column {
                    Text(
                        text = "${AppStrings.tr("Rain Radar", "Radar opadów")} · ${city.name}",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "$activeFrameSubtitle · ${provider.radarLabel} · ${WeatherFormatters.formatRainRate(rateAtOffset, units)}",
                        fontSize = 12.sp,
                        color = if (activeFrame != null && activeFrame.isNowcast) palette.accentAmber else palette.accentSky,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (provider == WeatherProvider.IMGW) {
                        RadarToggleChip(
                            label = "RainGRS",
                            active = showImgwGrsMap,
                            palette = palette,
                            onClick = { showImgwGrsMap = !showImgwGrsMap },
                        )
                    }
                    RadarToggleChip(
                        label = AppStrings.tr("Heading", "Kurs"),
                        active = showHeadingCone,
                        palette = palette,
                        onClick = { showHeadingCone = !showHeadingCone },
                    )
                    RadarToggleChip(
                        label = AppStrings.tr("Wind", "Wiatr"),
                        active = showWind,
                        palette = palette,
                        onClick = { showWind = !showWind },
                    )
                    RadarToggleChip(
                        label = AppStrings.tr("Rings", "Okręgi"),
                        active = showRings,
                        palette = palette,
                        onClick = { showRings = !showRings },
                    )
                }
            }

            HorizontalDivider(color = palette.divider)

            // Main Live Radar Map Viewport (supports pinch-to-zoom & drag-to-pan)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clipToBounds()
                    .background(if (palette.isDark) Color(0xFF0C121D) else Color(0xFFE6EEF7))
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, gestureZoom, _ ->
                            if (gestureZoom != 1f && gestureZoom > 0.01f) {
                                val deltaZoom = (ln(gestureZoom.toDouble()) / ln(2.0)).toFloat()
                                MockWeatherRepository.adjustRadarZoom(deltaZoom)
                            }
                            if (pan != Offset.Zero) {
                                val maxPan = 220f
                                panOffset = Offset(
                                    x = (panOffset.x + pan.x).coerceIn(-maxPan, maxPan),
                                    y = (panOffset.y + pan.y).coerceIn(-maxPan, maxPan),
                                )
                            }
                        }
                    },
            ) {
                val currentGrsBmp = imgwGrsBitmap
                val activeGrsBmp = if (
                    currentGrsBmp != null &&
                    provider == WeatherProvider.IMGW &&
                    showImgwGrsMap &&
                    !currentGrsBmp.isRecycled
                ) {
                    currentGrsBmp
                } else {
                    null
                }
                if (activeGrsBmp != null) {
                    Image(
                        bitmap = activeGrsBmp.asImageBitmap(),
                        contentDescription = imgwGrsLabel ?: "IMGW RainGRS 10m",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = visualScale.coerceAtLeast(1.0f),
                                scaleY = visualScale.coerceAtLeast(1.0f),
                                translationX = panOffset.x,
                                translationY = panOffset.y,
                            ),
                    )
                } else if (liveBundle != null) {
                    val displayBmp = if (activeFrame != null) activeFrame.bitmap else liveBundle.bitmap
                    Image(
                        bitmap = displayBmp.asImageBitmap(),
                        contentDescription = AppStrings.tr("Live Rain Radar", "Radar opadów na żywo"),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = visualScale,
                                scaleY = visualScale,
                                translationX = panOffset.x,
                                translationY = panOffset.y,
                            ),
                    )
                }

                if (activeGrsBmp == null) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cx = size.width * 0.5f + panOffset.x
                        val cy = size.height * 0.5f + panOffset.y
                        val baseScale = (minOf(size.width, size.height) * 0.5f) * visualScale

                    // Fallback grid + drifting Doppler cells when tiles are loading/offline
                    if (liveBundle == null) {
                        val gridColor = if (palette.isDark) Color(0x1694A3B8) else Color(0x14334155)
                        val step = (baseScale * 0.35f).coerceAtLeast(48f)
                        var x = cx % step
                        while (x < size.width) {
                            drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), 1f)
                            x += step
                        }
                        var y = cy % step
                        while (y < size.height) {
                            drawLine(gridColor, Offset(0f, y), Offset(size.width, y), 1f)
                            y += step
                        }

                        // Subtle synthetic rain cell drift when offline
                        val drift = (offsetMinutes / 60f)
                        val cellCenter = Offset(cx + (-0.28f + drift * 0.36f) * baseScale, cy + (-0.18f + drift * 0.16f) * baseScale)
                        val radius = baseScale * 0.55f
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0xA82563EB), Color(0x6638BDF8), Color(0x0038BDF8)),
                                center = cellCenter,
                                radius = radius,
                            ),
                            radius = radius,
                            center = cellCenter,
                        )
                    }

                    // Animated subtle sweep line for active rain progression visual feedback
                    val sweepNorm = ((offsetMinutes + 30f) / 120f).coerceIn(0f, 1f)
                    val sweepY = size.height * sweepNorm
                    drawLine(
                        color = if (palette.isDark) Color(0x2838BDF8) else Color(0x282563EB),
                        start = Offset(0f, sweepY),
                        end = Offset(size.width, sweepY),
                        strokeWidth = 2f,
                    )

                    // Concentric Range Rings
                    if (showRings) {
                        val ringColor = if (palette.isDark) Color(0x4594A3B8) else Color(0x4A475569)
                        val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 12f), 0f)
                        drawCircle(ringColor, radius = 0.38f * baseScale, center = Offset(cx, cy), style = Stroke(2f, pathEffect = dash))
                        drawCircle(ringColor, radius = 0.76f * baseScale, center = Offset(cx, cy), style = Stroke(2f, pathEffect = dash))
                    }

                    // Wind Direction Vectors
                    if (showWind) {
                        val windRad = ((windDeg - 90.0) * PI / 180.0)
                        val dx = cos(windRad).toFloat() * 24f
                        val dy = sin(windRad).toFloat() * 24f
                        val arrowColor = if (palette.isDark) Color(0x52E2E8F0) else Color(0x521E293B)
                        val offsets = listOf(-0.60f, -0.22f, 0.22f, 0.60f)
                        offsets.forEach { gx ->
                            offsets.forEach { gy ->
                                if (hypot(gx.toDouble(), gy.toDouble()) >= 0.28) {
                                    val ax = cx + gx * baseScale
                                    val ay = cy + gy * baseScale
                                    val sx = ax - dx * 0.5f
                                    val sy = ay - dy * 0.5f
                                    val tx = ax + dx * 0.5f
                                    val ty = ay + dy * 0.5f
                                    drawLine(arrowColor, Offset(sx, sy), Offset(tx, ty), 2.5f, StrokeCap.Round)
                                    val angle = atan2(dy.toDouble(), dx.toDouble())
                                    drawLine(
                                        arrowColor,
                                        Offset(tx, ty),
                                        Offset(tx - cos(angle - 0.55).toFloat() * 8f, ty - sin(angle - 0.55).toFloat() * 8f),
                                        2.5f,
                                        StrokeCap.Round,
                                    )
                                    drawLine(
                                        arrowColor,
                                        Offset(tx, ty),
                                        Offset(tx - cos(angle + 0.55).toFloat() * 8f, ty - sin(angle + 0.55).toFloat() * 8f),
                                        2.5f,
                                        StrokeCap.Round,
                                    )
                                }
                            }
                        }
                    }

                    // Vehicle Heading Cone + Rotated GPS Chevron Disc
                    val headingDeg = effectiveBearing ?: 0f
                    if (showHeadingCone && effectiveBearing != null) {
                        val coneR = (baseScale * 0.78f).coerceIn(72f, 220f)
                        drawArc(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0x5A38BDF8), Color(0x282563EB), Color(0x002563EB)),
                                center = Offset(cx, cy),
                                radius = coneR,
                            ),
                            startAngle = headingDeg - 90f - 24f,
                            sweepAngle = 48f,
                            useCenter = true,
                            topLeft = Offset(cx - coneR, cy - coneR),
                            size = androidx.compose.ui.geometry.Size(coneR * 2f, coneR * 2f),
                        )
                    } else {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0x4D3B82F6), Color(0x003B82F6)),
                                center = Offset(cx, cy),
                                radius = 56f,
                            ),
                            radius = 56f,
                            center = Offset(cx, cy),
                        )
                    }
                    drawCircle(if (palette.isDark) Color(0xFF0B0E14) else Color.White, radius = 17f, center = Offset(cx, cy))
                    drawCircle(Color(0xFF3B82F6), radius = 17f, center = Offset(cx, cy), style = Stroke(4f))
                    rotate(degrees = if (showHeadingCone) headingDeg else 0f, pivot = Offset(cx, cy)) {
                        val navArrow = Path().apply {
                            moveTo(cx, cy - 9f)
                            lineTo(cx + 7f, cy + 7f)
                            lineTo(cx, cy + 3.5f)
                            lineTo(cx - 7f, cy + 7f)
                            close()
                        }
                        drawPath(navArrow, color = Color(0xFF3B82F6))
                    }
                    }
                }

                if (activeGrsBmp == null) {
                    RadarCityLabel(
                        name = city.name,
                        isDark = palette.isDark,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .offset { IntOffset(panOffset.x.roundToInt(), panOffset.y.roundToInt()) },
                    )
                }

                // Floating Right-Side Zoom & Recenter Controls
                Column(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    RadarMapFab(label = "+", palette = palette) {
                        MockWeatherRepository.adjustRadarZoom(+0.5f)
                    }
                    RadarMapFab(label = "−", palette = palette) {
                        MockWeatherRepository.adjustRadarZoom(-0.5f)
                    }
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (palette.isDark) Color(0xE0151A23) else Color(0xEBFFFFFF))
                            .border(1.dp, palette.cardBorder, RoundedCornerShape(14.dp))
                            .clickable {
                                panOffset = Offset.Zero
                                MockWeatherRepository.setRadarZoom(7.0f)
                                MockWeatherRepository.refreshRadarIfNeeded(isDark = palette.isDark, force = true)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        GpsIcon(color = palette.accentSky, size = 20.dp)
                    }
                }

                // Top-Left Range & Wind Telemetry Overlay
                Column(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(14.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (palette.isDark) Color(0xD9151A23) else Color(0xEBFFFFFF))
                        .border(1.dp, palette.cardBorder, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    val rangeKm = ((40075.0 * cos(city.lat * PI / 180.0) / 2.0.pow(mapZoom.toDouble())) * 0.76)
                        .coerceIn(15.0, 700.0)
                    Text(
                        text = "${AppStrings.tr("Range", "Zasięg")}: ${WeatherFormatters.formatDistance(rangeKm, units)}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = "${AppStrings.tr("Wind", "Wiatr")} ${AppStrings.windDir(city.windDirection)} · ${WeatherFormatters.formatSpeed(city.windKmh, units)}",
                        fontSize = 11.sp,
                        color = palette.textSecondary,
                    )
                    if (effectiveBearing != null) {
                        val compass = AppStrings.bearingToCompass(effectiveBearing)
                        val aheadTxt = when {
                            city.rainRateMmH >= 0.3 -> AppStrings.tr("Rain on route", "Opady na kursie")
                            incomingRainSlot != null -> AppStrings.tr("Rain ~${incomingRainSlot.minuteOffset} min", "Deszcz ~${incomingRainSlot.minuteOffset} min")
                            else -> AppStrings.tr("Clear ahead", "Czysto przed Tobą")
                        }
                        Text(
                            text = "${AppStrings.tr("Heading", "Kurs")} $compass · $aheadTxt",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (city.rainRateMmH >= 0.3 || incomingRainSlot != null) palette.accentAmber else Color(0xFF34D399),
                        )
                    } else if (incomingRainSlot != null) {
                        Text(
                            text = AppStrings.tr("Rain arriving ~${incomingRainSlot.minuteOffset} min", "Deszcz za ~${incomingRainSlot.minuteOffset} min"),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.accentAmber,
                        )
                    }
                    if (activeFrame != null) {
                        Text(
                            text = "${AppStrings.tr("Frame", "Klatka")}: $activeFrameSubtitle",
                            fontSize = 10.sp,
                            color = if (activeFrame.isNowcast) palette.accentAmber else palette.accentSky,
                        )
                    } else if (liveBundle != null) {
                        Text(
                            text = "${AppStrings.tr("Frame", "Klatka")}: ${liveBundle.frameLabel}",
                            fontSize = 10.sp,
                            color = palette.accentSky,
                        )
                    }
                }

                // Bottom-Left Rain Intensity Legend
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(14.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (palette.isDark) Color(0xDB0D131E) else Color(0xEBFFFFFF))
                        .border(1.dp, palette.cardBorder, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(AppStrings.tr("Light", "Lekki"), fontSize = 11.sp, fontWeight = FontWeight.Medium, color = palette.textSecondary)
                    Box(
                        modifier = Modifier
                            .width(86.dp)
                            .height(7.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color(0xFF38BDF8), Color(0xFF2563EB), Color(0xFFFACC15), Color(0xFFF97316))
                                )
                            ),
                    )
                    Text(AppStrings.tr("Heavy", "Silny"), fontSize = 11.sp, fontWeight = FontWeight.Medium, color = palette.textSecondary)
                }

                // Bottom-Right Live Loop Frame Dots
                if (validFrames.size > 1 && activeGrsBmp == null) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(14.dp)
                            .clip(CircleShape)
                            .background(if (palette.isDark) Color(0xDB0D131E) else Color(0xEBFFFFFF))
                            .border(1.dp, palette.cardBorder, CircleShape)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        validFrames.forEachIndexed { idx, frame ->
                            val isCurrent = idx == activeFrameIndex
                            Box(
                                modifier = Modifier
                                    .width(if (isCurrent) 14.dp else 6.dp)
                                    .height(6.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            isCurrent && frame.isNowcast -> palette.accentAmber
                                            isCurrent -> palette.accentSky
                                            frame.isNowcast -> Color(0x66F59E0B)
                                            else -> Color(0x6694A3B8)
                                        }
                                    ),
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = palette.divider)

            // Bottom Timeline Playback & Quick Marks Bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val stepDelta = if (validFrames.size > 1) 120f / (validFrames.size - 1).toFloat() else 10f
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.slotBg)
                            .clickable {
                                isPlaying = false
                                offsetMinutes = (offsetMinutes - stepDelta).coerceAtLeast(-30f)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "◀",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.accentBlue)
                            .clickable { isPlaying = !isPlaying },
                        contentAlignment = Alignment.Center,
                    ) {
                        PlayPauseIcon(isPlaying = isPlaying, color = Color.White, size = 18.dp)
                    }
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.slotBg)
                            .clickable {
                                isPlaying = false
                                offsetMinutes = (offsetMinutes + stepDelta).coerceAtMost(90f)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "▶",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Slider(
                            value = offsetMinutes,
                            onValueChange = {
                                isPlaying = false
                                offsetMinutes = it
                            },
                            valueRange = -30f..90f,
                            colors = SliderDefaults.colors(
                                thumbColor = palette.accentSky,
                                activeTrackColor = palette.accentBlue,
                                inactiveTrackColor = palette.trackBg,
                            ),
                            modifier = Modifier.height(28.dp),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("-30m", fontSize = 10.sp, color = palette.textMuted)
                            Text(AppStrings.nowLabel(), fontSize = 10.sp, color = palette.textMuted)
                            Text("+30m", fontSize = 10.sp, color = palette.textMuted)
                            Text("+60m", fontSize = 10.sp, color = palette.textMuted)
                            Text("+90m", fontSize = 10.sp, color = palette.textMuted)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(0, 30, 60).forEach { mark ->
                        val active = kotlin.math.abs(roundedOffset - mark) <= 4
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) palette.accentBlue else palette.slotBg)
                                .clickable {
                                    isPlaying = false
                                    offsetMinutes = mark.toFloat()
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (mark == 0) AppStrings.nowLabel() else "+${mark}m",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (active) Color.White else palette.textPrimary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RadarToggleChip(
    label: String,
    active: Boolean,
    palette: MobilePalette,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (active) palette.accentBlue else palette.slotBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 7.dp),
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
private fun RadarMapFab(
    label: String,
    palette: MobilePalette,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (palette.isDark) Color(0xE0151A23) else Color(0xEBFFFFFF))
            .border(1.dp, palette.cardBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary,
        )
    }
}

private fun compassToDegrees(dir: String): Double = when (dir.uppercase()) {
    "N" -> 0.0
    "NNE" -> 22.5
    "NE" -> 45.0
    "ENE" -> 67.5
    "E" -> 90.0
    "ESE" -> 112.5
    "SE" -> 135.0
    "SSE" -> 157.5
    "S" -> 180.0
    "SSW" -> 202.5
    "SW" -> 225.0
    "WSW" -> 247.5
    "W" -> 270.0
    "WNW" -> 292.5
    "NW" -> 315.0
    "NNW" -> 337.5
    else -> 225.0
}
