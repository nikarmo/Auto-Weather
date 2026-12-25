package com.nikarmo.autoweather.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nikarmo.autoweather.data.AppStrings
import com.nikarmo.autoweather.data.MockWeatherRepository
import com.nikarmo.autoweather.data.PlaceSearchResult
import com.nikarmo.autoweather.data.UnitSystem
import com.nikarmo.autoweather.data.WeatherCityData
import com.nikarmo.autoweather.data.WeatherCondition
import com.nikarmo.autoweather.data.WeatherFormatters
import com.nikarmo.autoweather.data.hasLiveData
import com.nikarmo.autoweather.data.WeatherProvider
import java.util.Locale

@Composable
fun MobilePlacesTab(
    activeCity: WeatherCityData,
    cities: List<WeatherCityData>,
    units: UnitSystem,
    provider: WeatherProvider,
    isLocating: Boolean,
    forceGpsOnStart: Boolean,
    gpsRefreshIntervalMin: Int,
    customOwmApiKey: String,
    customGoogleWeatherApiKey: String,
    customGeminiApiKey: String,
    dynamicAppIconEnabled: Boolean,
    backgroundAlertsEnabled: Boolean,
    inDriveVoiceAlertsEnabled: Boolean,
    voiceAlertRainStormEnabled: Boolean,
    voiceAlertRoadWindEnabled: Boolean,
    voiceAlertBiometSmogEnabled: Boolean,
    dynamicCieloColorsEnabled: Boolean,
    widgetOpacityPercent: Int,
    morningFrostAlertEnabled: Boolean,
    morningFrostAlertHour: Int,
    autoHighwayHudEnabled: Boolean,
    autoHighwaySpeedKmh: Int,
    autoHighwayNightEnabled: Boolean,
    statusMessage: String?,
    placeFeedback: String?,
    palette: MobilePalette,
    onTriggerGps: () -> Unit,
    onToggleForceGpsOnStart: (Boolean) -> Unit,
    onSelectGpsIntervalMin: (Int) -> Unit,
    onToggleDynamicAppIcon: (Boolean) -> Unit,
    onToggleBackgroundAlerts: (Boolean) -> Unit,
    onToggleInDriveVoiceAlerts: (Boolean) -> Unit,
    onToggleVoiceAlertRainStorm: (Boolean) -> Unit,
    onToggleVoiceAlertRoadWind: (Boolean) -> Unit,
    onToggleVoiceAlertBiometSmog: (Boolean) -> Unit,
    onTestVoiceAlert: () -> Unit,
    onToggleDynamicCieloColors: (Boolean) -> Unit,
    onSelectWidgetOpacityPercent: (Int) -> Unit,
    onToggleMorningFrostAlert: (Boolean) -> Unit,
    onSelectMorningFrostHour: (Int) -> Unit,
    onToggleAutoHighwayHud: (Boolean) -> Unit,
    onSelectAutoHighwaySpeedKmh: (Int) -> Unit,
    onToggleAutoHighwayNight: (Boolean) -> Unit,
    onSaveOwmApiKey: (String) -> Unit,
    onSaveGoogleWeatherApiKey: (String) -> Unit,
    onSaveGeminiApiKey: (String) -> Unit,
    onSelectCity: (String) -> Unit,
    onClearFeedback: () -> Unit,
    onSetFeedback: (String?) -> Unit,
) {
    var searchQuery by remember { mutableStateOf("") }
    var isSearchingPlaces by remember { mutableStateOf(false) }
    var searchResults by remember { mutableStateOf<List<PlaceSearchResult>>(emptyList()) }

    val currentGpsCity = cities.find { it.isCurrentLocation }

    fun runPlaceSearch() {
        val trimmed = searchQuery.trim()
        if (trimmed.length < 2 || isSearchingPlaces) return
        isSearchingPlaces = true
        onClearFeedback()
        MockWeatherRepository.searchPlacesAsync(trimmed) { results ->
            isSearchingPlaces = false
            searchResults = results
            if (results.isEmpty()) {
                onSetFeedback(
                    AppStrings.tr(
                        "No cities or places found for \"$trimmed\".",
                        "Nie znaleziono miast ani miejsc dla „$trimmed”.",
                    )
                )
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // 1. Current Location (GPS) Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(Color(0xFF1B3A63), Color(0xFF122644))
                    )
                )
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (currentGpsCity != null) {
                            "GPS · ${currentGpsCity.name}"
                        } else {
                            AppStrings.tr("Current Location (GPS)", "Bieżąca lokalizacja (GPS)")
                        },
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                    Text(
                        text = if (currentGpsCity != null) {
                            "${AppStrings.cleanRegionName(currentGpsCity.region)} · ${AppStrings.localizeRainHeadline(currentGpsCity.rainSummaryHeadline)}"
                        } else {
                            AppStrings.tr(
                                "Check weather here & sync GPS row to Android Auto",
                                "Sprawdź pogodę tutaj i zsynchronizuj GPS z Android Auto",
                            )
                        },
                        fontSize = 12.sp,
                        color = Color(0xFFBAE6FD),
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Button(
                    onClick = onTriggerGps,
                    enabled = !isLocating,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color(0xFF0F2442),
                    ),
                ) {
                    Text(
                        text = when {
                            isLocating -> AppStrings.tr("Locating…", "Szukam…")
                            currentGpsCity != null -> AppStrings.tr("Refresh GPS", "Odśwież GPS")
                            else -> AppStrings.tr("Use GPS", "Użyj GPS")
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        // 2. Search & Save Cities or Places
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(palette.cardBg)
                .border(1.dp, palette.cardBorder, RoundedCornerShape(26.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = AppStrings.tr("Search & Save City or Place", "Wyszukaj i zapisz miasto lub miejsce"),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.textPrimary,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = {
                        searchQuery = it
                        if (it.isBlank()) {
                            searchResults = emptyList()
                            onClearFeedback()
                        }
                    },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    placeholder = {
                        Text(
                            AppStrings.tr("City, town, airport, or place…", "Miasto, miejscowość, lotnisko lub miejsce…"),
                            fontSize = 13.sp,
                            color = palette.textMuted,
                        )
                    },
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { runPlaceSearch() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary,
                        focusedBorderColor = palette.accentSky,
                        unfocusedBorderColor = palette.cardBorder,
                        focusedContainerColor = palette.slotBg,
                        unfocusedContainerColor = palette.slotBg,
                    ),
                )
                Button(
                    onClick = { runPlaceSearch() },
                    enabled = searchQuery.trim().length >= 2 && !isSearchingPlaces,
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accentBlue),
                ) {
                    Text(
                        text = if (isSearchingPlaces) "…" else AppStrings.tr("Search", "Szukaj"),
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                    )
                }
            }

            if (placeFeedback != null) {
                Text(
                    text = placeFeedback,
                    fontSize = 12.sp,
                    color = palette.accentSky,
                )
            }

            if (searchResults.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    searchResults.forEach { place ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(palette.slotBg)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${place.name} · ${AppStrings.placeType(place.placeType)}",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.textPrimary,
                                )
                                val sub = listOf(place.region, place.country)
                                    .filter { it.isNotBlank() }
                                    .distinct()
                                    .joinToString(", ")
                                Text(
                                    text = String.format(
                                        Locale.US,
                                        "%s (%.2f°, %.2f°)",
                                        sub.ifBlank { AppStrings.tr("Coordinates", "Współrzędne") },
                                        place.lat,
                                        place.lng,
                                    ),
                                    fontSize = 11.sp,
                                    color = palette.textSecondary,
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    MockWeatherRepository.addAndSavePlace(place, selectImmediately = true)
                                    onSetFeedback(
                                        AppStrings.tr(
                                            "Saved \"${place.name}\" & synced to Android Auto.",
                                            "Zapisano „${place.name}” i zsynchronizowano z Android Auto.",
                                        )
                                    )
                                    searchResults = emptyList()
                                    searchQuery = ""
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accentBlue),
                            ) {
                                Text(
                                    AppStrings.tr("Save", "Zapisz"),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Saved Cities & Places List (Synced Directly with Android Auto)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(palette.cardBg)
                .border(1.dp, palette.cardBorder, RoundedCornerShape(26.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = AppStrings.tr("Saved Cities & Places", "Zapisane miasta i miejsca"),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                )
                Text(
                    text = AppStrings.tr("Top 5 sync to AA", "Pierwsze 5 w AA"),
                    fontSize = 12.sp,
                    color = palette.accentSky,
                    fontWeight = FontWeight.Medium,
                )
            }

            cities.forEachIndexed { idx, city ->
                val isSelected = city.id == activeCity.id
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (isSelected) palette.accentBlue else palette.slotBg)
                        .clickable { onSelectCity(city.id) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    WeatherGlyphIcon(
                        condition = if (city.hasLiveData) city.condition else WeatherCondition.CLOUDY,
                        size = 32.dp,
                        onLightSurface = !isSelected && !palette.isDark,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${if (city.isCurrentLocation) "GPS · " else ""}${city.name}${if (idx < 5) " · AA #${idx + 1}" else ""}",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isSelected) Color.White else palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (city.hasLiveData) {
                                AppStrings.localizeRainHeadline(city.rainSummaryHeadline)
                            } else {
                                AppStrings.tr("No forecast yet", "Brak prognozy")
                            },
                            fontSize = 12.sp,
                            color = if (isSelected) Color(0xFFDBEAFE) else palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (city.hasLiveData) WeatherFormatters.formatTempShort(city.tempC, units) else "—",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isSelected) Color.White else palette.textPrimary,
                    )
                    if (!city.isCurrentLocation && idx > (if (currentGpsCity != null) 1 else 0)) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) Color.White.copy(alpha = 0.18f) else palette.cardBg)
                                .clickable { MockWeatherRepository.movePlaceToTop(city.id) }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        ) {
                            Text(
                                AppStrings.tr("Top", "Góra"),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isSelected) Color.White else palette.textPrimary,
                            )
                        }
                    }
                    if (cities.size > 1) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) Color.White.copy(alpha = 0.16f) else palette.cardBg)
                                .clickable { MockWeatherRepository.removePlace(city.id) }
                                .padding(horizontal = 9.dp, vertical = 6.dp),
                        ) {
                            Text(
                                "×",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) Color.White else palette.textPrimary,
                            )
                        }
                    }
                }
            }
        }

        // 4. Weather Data Source & Preferences (Synced with Android Auto)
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
                    text = AppStrings.tr("Weather Data Source", "Źródło danych pogodowych"),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = activeCity.dataSourceLabel,
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    color = palette.accentSky,
                    textAlign = TextAlign.End,
                )
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MockWeatherRepository.SELECTABLE_PROVIDERS.forEach { option ->
                        val selected = option == provider
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (selected) palette.accentBlue else palette.slotBg)
                                .clickable { MockWeatherRepository.setProvider(option) }
                                .padding(vertical = 12.dp, horizontal = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = option.shortLabel,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) Color.White else palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                Text(
                    text = AppStrings.tr(
                        "IMGW-PIB meteorological warnings are always enabled automatically in Poland.",
                        "Ostrzeżenia meteorologiczne IMGW-PIB są zawsze włączone automatycznie w Polsce.",
                    ),
                    fontSize = 11.sp,
                    color = palette.textSecondary,
                )
            }

            // OpenWeatherMap API Key (saved locally & shared with Android Auto)
            ApiKeyConfigCard(
                title = AppStrings.tr("OpenWeatherMap API Key", "Klucz API OpenWeatherMap"),
                placeholder = AppStrings.tr(
                    "Paste OpenWeatherMap API key…",
                    "Wklej klucz API OpenWeatherMap…",
                ),
                savedKey = customOwmApiKey,
                hasBuiltInKey = MockWeatherRepository.hasBuildConfigOpenWeatherKey(),
                palette = palette,
                onSaveKey = onSaveOwmApiKey,
            )

            // Google Maps Weather API Key (saved locally & shared with Android Auto)
            ApiKeyConfigCard(
                title = AppStrings.tr("Google Maps Weather API Key", "Klucz API Google Maps Weather"),
                placeholder = AppStrings.tr(
                    "Paste Google Maps Weather API key…",
                    "Wklej klucz API Google Maps Weather…",
                ),
                savedKey = customGoogleWeatherApiKey,
                hasBuiltInKey = MockWeatherRepository.hasBuildConfigGoogleWeatherKey(),
                palette = palette,
                onSaveKey = onSaveGoogleWeatherApiKey,
            )

            // Gemini API Key for Phone + Android Auto spoken forecast & rain briefings
            ApiKeyConfigCard(
                title = AppStrings.tr("Gemini API Key (Voice Briefing)", "Klucz API Gemini (Komunikat głosowy)"),
                placeholder = AppStrings.tr(
                    "Paste Gemini API key (optional — falls back to device TTS)…",
                    "Wklej klucz API Gemini (opcjonalnie — bez klucza działa TTS)…",
                ),
                savedKey = customGeminiApiKey,
                hasBuiltInKey = MockWeatherRepository.hasBuildConfigGeminiKey(),
                palette = palette,
                onSaveKey = onSaveGeminiApiKey,
            )

            // Units + Theme quick controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.slotBg)
                        .clickable { MockWeatherRepository.toggleUnits() }
                        .padding(vertical = 11.dp, horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (units == UnitSystem.METRIC) {
                            AppStrings.tr("Units: Metric (°C, km/h)", "Jednostki: °C, km/h")
                        } else {
                            AppStrings.tr("Units: Imperial (°F, mph)", "Jednostki: °F, mph")
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                        maxLines = 1,
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.slotBg)
                        .clickable { MockWeatherRepository.toggleTheme() }
                        .padding(vertical = 11.dp, horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (palette.isDark) {
                            AppStrings.tr("Theme: Night", "Motyw: Nocny")
                        } else {
                            AppStrings.tr("Theme: Day", "Motyw: Dzienny")
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                        maxLines = 1,
                    )
                }
            }

            HorizontalDivider(color = palette.divider)

            // Force GPS refresh on app start (Phone + Android Auto)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.slotBg)
                    .clickable { onToggleForceGpsOnStart(!forceGpsOnStart) }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = AppStrings.tr("Force GPS on App Start", "Wymuś GPS przy starcie"),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = AppStrings.tr(
                            "Refresh current location when opening phone or Android Auto",
                            "Odświeżaj lokalizację przy uruchomieniu na telefonie i w Android Auto",
                        ),
                        fontSize = 11.sp,
                        color = palette.textSecondary,
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Switch(
                    checked = forceGpsOnStart,
                    onCheckedChange = onToggleForceGpsOnStart,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = palette.accentBlue,
                        uncheckedThumbColor = palette.textSecondary,
                        uncheckedTrackColor = palette.cardBg,
                    ),
                )
            }

            // Periodic GPS auto-refresh interval
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = AppStrings.tr("Auto-Refresh Location", "Auto-odświeżanie lokalizacji"),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = if (gpsRefreshIntervalMin <= 0) {
                            AppStrings.tr("Off", "Wył.")
                        } else {
                            AppStrings.tr("Every $gpsRefreshIntervalMin min", "Co $gpsRefreshIntervalMin min")
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.accentSky,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    MockWeatherRepository.GPS_REFRESH_INTERVAL_OPTIONS.forEach { minutes ->
                        val selected = minutes == gpsRefreshIntervalMin
                        val label = if (minutes == 0) {
                            AppStrings.tr("Off", "Wył.")
                        } else {
                            "${minutes}m"
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) palette.accentBlue else palette.slotBg)
                                .clickable { onSelectGpsIntervalMin(minutes) }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) Color.White else palette.textPrimary,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = palette.divider)

            // Dynamic Weather App Icon Toggle with Live Preview
            val previewCondition = if (dynamicAppIconEnabled) {
                activeCity.condition
            } else {
                WeatherCondition.PARTLY_CLOUDY
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.slotBg)
                    .clickable { onToggleDynamicAppIcon(!dynamicAppIconEnabled) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val previewIsDay = if (dynamicAppIconEnabled) activeCity.isDay else true
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Brush.linearGradient(heroGradientForCondition(previewCondition, previewIsDay))),
                        contentAlignment = Alignment.Center,
                    ) {
                        WeatherGlyphIcon(
                            condition = previewCondition,
                            size = 28.dp,
                            onLightSurface = false,
                            isDay = previewIsDay,
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = AppStrings.tr("Dynamic Weather App Icon", "Dynamiczna ikona pogody"),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = AppStrings.tr(
                                "Matches phone icon to live weather on refresh (updates on exit; Android Auto keeps fixed icon)",
                                "Dopasowuje ikonę aplikacji do bieżącej pogody po odświeżeniu (zmienia się po wyjściu; Android Auto ma stałą ikonę)",
                            ),
                            fontSize = 11.sp,
                            color = palette.textSecondary,
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Switch(
                    checked = dynamicAppIconEnabled,
                    onCheckedChange = onToggleDynamicAppIcon,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = palette.accentBlue,
                        uncheckedThumbColor = palette.textSecondary,
                        uncheckedTrackColor = palette.cardBg,
                    ),
                )
            }

            // Background IMGW & Incoming Rain Alerts (WorkManager every 30 min)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.slotBg)
                    .clickable { onToggleBackgroundAlerts(!backgroundAlertsEnabled) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = AppStrings.tr(
                            "Background Alerts (IMGW & Rain)",
                            "Alerty w tle (IMGW i deszcz)",
                        ),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = AppStrings.tr(
                            "Notify on new IMGW warnings and incoming rain within 15–20 min (checks every 30 min)",
                            "Powiadamiaj o nowych ostrzeżeniach IMGW i nadchodzących opadach za 15–20 min (sprawdzane co 30 min)",
                        ),
                        fontSize = 11.sp,
                        color = palette.textSecondary,
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Switch(
                    checked = backgroundAlertsEnabled,
                    onCheckedChange = onToggleBackgroundAlerts,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = palette.accentBlue,
                        uncheckedThumbColor = palette.textSecondary,
                        uncheckedTrackColor = palette.cardBg,
                    ),
                )
            }

            // Spoken In-Drive Safety Alerts (Android Auto TTS) with category filters & live test
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.slotBg)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleInDriveVoiceAlerts(!inDriveVoiceAlertsEnabled) },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = AppStrings.tr(
                                "Spoken In-Drive Alerts (TTS)",
                                "Alerty głosowe TTS (Android Auto)",
                            ),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = AppStrings.tr(
                                "Read a short 1-sentence alert on major changes: storms/hail, black ice, rain in 15 min, wind or fatigue biomet",
                                "Czytaj krótki komunikat przy istotnej zmianie: burze/grad, gołoledź, deszcz za 15 min, wiatr lub niekorzystny biomet",
                            ),
                            fontSize = 11.sp,
                            color = palette.textSecondary,
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Switch(
                        checked = inDriveVoiceAlertsEnabled,
                        onCheckedChange = onToggleInDriveVoiceAlerts,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = palette.accentBlue,
                            uncheckedThumbColor = palette.textSecondary,
                            uncheckedTrackColor = palette.cardBg,
                        ),
                    )
                }

                if (inDriveVoiceAlertsEnabled) {
                    HorizontalDivider(color = palette.divider)
                    Text(
                        text = AppStrings.tr("Alert categories", "Kategorie komunikatów"),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textSecondary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val categories = listOf(
                            Triple(
                                AppStrings.tr("Rain / Storm", "Opady / Burza"),
                                voiceAlertRainStormEnabled,
                                onToggleVoiceAlertRainStorm,
                            ),
                            Triple(
                                AppStrings.tr("Ice / Wind", "Lód / Wiatr"),
                                voiceAlertRoadWindEnabled,
                                onToggleVoiceAlertRoadWind,
                            ),
                            Triple(
                                AppStrings.tr("Biomet / Smog", "Biomet / Smog"),
                                voiceAlertBiometSmogEnabled,
                                onToggleVoiceAlertBiometSmog,
                            ),
                        )
                        categories.forEach { (label, enabled, onToggle) ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (enabled) palette.accentBlue else palette.cardBg)
                                    .clickable { onToggle(!enabled) }
                                    .padding(horizontal = 6.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    fontWeight = if (enabled) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (enabled) Color.White else palette.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.cardBg)
                            .clickable { onTestVoiceAlert() }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = AppStrings.tr(
                                "Test voice alert (TTS)",
                                "Przetestuj lektora TTS",
                            ),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.accentSky,
                        )
                        Text(
                            text = AppStrings.tr("Play ▶", "Odtwórz ▶"),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.accentBlue,
                        )
                    }
                }
            }

            // Auto Highway / Night HUD (Android Auto) with configurable GPS speed threshold
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.slotBg)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleAutoHighwayHud(!autoHighwayHudEnabled) },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = AppStrings.tr(
                                "Auto Highway HUD (Android Auto)",
                                "Auto-tryb Autostrada (Android Auto)",
                            ),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = AppStrings.tr(
                                "Automatically switch to dimmed minimalist HUD above your speed threshold (returns smoothly below -20 km/h)",
                                "Automatycznie włączaj przyciemniony widok autostradowy powyżej ustawionego progu prędkości (powrót poniżej -20 km/h)",
                            ),
                            fontSize = 11.sp,
                            color = palette.textSecondary,
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Switch(
                        checked = autoHighwayHudEnabled,
                        onCheckedChange = onToggleAutoHighwayHud,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = palette.accentBlue,
                            uncheckedThumbColor = palette.textSecondary,
                            uncheckedTrackColor = palette.cardBg,
                        ),
                    )
                }

                if (autoHighwayHudEnabled) {
                    HorizontalDivider(color = palette.divider)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = AppStrings.tr("Speed threshold", "Próg prędkości GPS"),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = palette.textSecondary,
                        )
                        Text(
                            text = "≥ ${WeatherFormatters.formatSpeed(autoHighwaySpeedKmh, units)}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.accentSky,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        MockWeatherRepository.AUTO_HIGHWAY_SPEED_OPTIONS.forEach { spdKmh ->
                            val selected = spdKmh == autoHighwaySpeedKmh
                            val chipLabel = if (units == UnitSystem.IMPERIAL) {
                                "${Math.round(spdKmh * 0.621371)}"
                            } else {
                                "$spdKmh"
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) palette.accentBlue else palette.cardBg)
                                    .clickable { onSelectAutoHighwaySpeedKmh(spdKmh) }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = chipLabel,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) Color.White else palette.textSecondary,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggleAutoHighwayNight(!autoHighwayNightEnabled) },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = AppStrings.tr(
                                "Also activate automatically at night",
                                "Włączaj też automatycznie po zmroku",
                            ),
                            fontSize = 12.sp,
                            color = palette.textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = autoHighwayNightEnabled,
                            onCheckedChange = onToggleAutoHighwayNight,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = palette.accentBlue,
                                uncheckedThumbColor = palette.textSecondary,
                                uncheckedTrackColor = palette.cardBg,
                            ),
                        )
                    }
                }
            }

            CarWindowSetting(palette)

            // Android Auto Cielo Dynamic Wallpaper Colors (Material 3 / Android 12+)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.slotBg)
                    .clickable { onToggleDynamicCieloColors(!dynamicCieloColorsEnabled) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = AppStrings.tr(
                            "Cielo Dynamic Colors (Android Auto)",
                            "Dynamiczne kolory Cielo (Android Auto)",
                        ),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = AppStrings.tr(
                            "Sync Android Auto surfaces & radar HUD with your phone's Material 3 wallpaper palette in Light & Dark modes",
                            "Dopasuj karty i radar w Android Auto do palety tapety Material 3 w trybie jasnym i ciemnym",
                        ),
                        fontSize = 11.sp,
                        color = palette.textSecondary,
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Switch(
                    checked = dynamicCieloColorsEnabled,
                    onCheckedChange = onToggleDynamicCieloColors,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = palette.accentBlue,
                        uncheckedThumbColor = palette.textSecondary,
                        uncheckedTrackColor = palette.cardBg,
                    ),
                )
            }

            // Home Screen Widget Background Opacity (syncs across all 4 widgets)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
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
                        text = AppStrings.tr("Home Widget Opacity", "Przezroczystość widżetów"),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = "${widgetOpacityPercent}%",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.accentSky,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    MockWeatherRepository.WIDGET_OPACITY_OPTIONS.forEach { pct ->
                        val selected = pct == widgetOpacityPercent
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) palette.accentBlue else palette.cardBg)
                                .clickable { onSelectWidgetOpacityPercent(pct) }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "${pct}%",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) Color.White else palette.textPrimary,
                            )
                        }
                    }
                }
            }

            // Morning Frost & Black-Ice Commute Alert + Hour selector
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.slotBg)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleMorningFrostAlert(!morningFrostAlertEnabled) },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = AppStrings.tr(
                                "Morning Frost & Black-Ice Alert",
                                "Poranny alert: szron i gołoledź",
                            ),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = AppStrings.tr(
                                "Early-morning defrost & icy road heads-up when temperatures drop near 0°C",
                                "Poranne ostrzeżenie o oszronionych szybach i śliskich drogach blisko 0°C",
                            ),
                            fontSize = 11.sp,
                            color = palette.textSecondary,
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Switch(
                        checked = morningFrostAlertEnabled,
                        onCheckedChange = onToggleMorningFrostAlert,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = palette.accentBlue,
                            uncheckedThumbColor = palette.textSecondary,
                            uncheckedTrackColor = palette.cardBg,
                        ),
                    )
                }
                if (morningFrostAlertEnabled) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        MockWeatherRepository.MORNING_FROST_HOUR_OPTIONS.forEach { hr ->
                            val selected = hr == morningFrostAlertHour
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) palette.accentBlue else palette.cardBg)
                                    .clickable { onSelectMorningFrostHour(hr) }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = String.format(Locale.US, "%02d:00", hr),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) Color.White else palette.textPrimary,
                                )
                            }
                        }
                    }
                }
            }

            if (statusMessage != null) {
                Text(
                    text = statusMessage,
                    fontSize = 12.sp,
                    color = palette.accentAmber,
                )
            }
        }

        AppUpdateSettings(palette)

        Spacer(modifier = Modifier.height(6.dp))
    }
}

@Composable
private fun ApiKeyConfigCard(
    title: String,
    placeholder: String,
    savedKey: String,
    hasBuiltInKey: Boolean,
    palette: MobilePalette,
    onSaveKey: (String) -> Unit,
) {
    var keyDraft by remember { mutableStateOf(savedKey) }
    var showKey by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(savedKey) {
        if (keyDraft != savedKey) {
            keyDraft = savedKey
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.slotBg)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.textPrimary,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = when {
                    savedKey.isNotBlank() -> AppStrings.tr("Custom key saved", "Własny zapisany")
                    hasBuiltInKey -> AppStrings.tr("Built-in key", "Wbudowany")
                    else -> AppStrings.tr("Not set", "Brak")
                },
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = if (savedKey.isNotBlank() || hasBuiltInKey) {
                    palette.accentSky
                } else {
                    palette.textMuted
                },
            )
        }

        OutlinedTextField(
            value = keyDraft,
            onValueChange = {
                keyDraft = it
                feedback = null
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
            placeholder = {
                Text(
                    placeholder,
                    fontSize = 12.sp,
                    color = palette.textMuted,
                )
            },
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(
                onDone = {
                    onSaveKey(keyDraft)
                    feedback = if (keyDraft.trim().isNotEmpty()) {
                        AppStrings.tr(
                            "API key saved & synced to Android Auto.",
                            "Klucz API zapisany i zsynchronizowany z Android Auto.",
                        )
                    } else {
                        AppStrings.tr("Custom API key cleared.", "Usunięto własny klucz API.")
                    }
                }
            ),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = palette.textPrimary,
                unfocusedTextColor = palette.textPrimary,
                focusedBorderColor = palette.accentSky,
                unfocusedBorderColor = palette.cardBorder,
                focusedContainerColor = palette.cardBg,
                unfocusedContainerColor = palette.cardBg,
            ),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = {
                    onSaveKey(keyDraft)
                    feedback = if (keyDraft.trim().isNotEmpty()) {
                        AppStrings.tr(
                            "API key saved & synced to Android Auto.",
                            "Klucz API zapisany i zsynchronizowany z Android Auto.",
                        )
                    } else {
                        AppStrings.tr("Custom API key cleared.", "Usunięto własny klucz API.")
                    }
                },
                enabled = keyDraft.trim() != savedKey.trim(),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                colors = ButtonDefaults.buttonColors(containerColor = palette.accentBlue),
            ) {
                Text(
                    text = AppStrings.tr("Save Key", "Zapisz klucz"),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.cardBg)
                    .border(1.dp, palette.cardBorder, RoundedCornerShape(12.dp))
                    .clickable { showKey = !showKey }
                    .padding(horizontal = 12.dp, vertical = 9.dp),
            ) {
                Text(
                    text = if (showKey) AppStrings.tr("Hide", "Ukryj") else AppStrings.tr("Show", "Pokaż"),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = palette.textPrimary,
                )
            }

            if (savedKey.isNotBlank() || keyDraft.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.cardBg)
                        .border(1.dp, palette.cardBorder, RoundedCornerShape(12.dp))
                        .clickable {
                            keyDraft = ""
                            onSaveKey("")
                            feedback = AppStrings.tr("Custom API key cleared.", "Usunięto własny klucz API.")
                        }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                ) {
                    Text(
                        text = AppStrings.tr("Clear", "Wyczyść"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textSecondary,
                    )
                }
            }
        }

        Text(
            text = feedback ?: AppStrings.tr(
                "Stored locally on your phone & shared with Android Auto.",
                "Zapisywany lokalnie na telefonie i współdzielony z Android Auto.",
            ),
            fontSize = 11.sp,
            color = if (feedback != null) palette.accentSky else palette.textSecondary,
        )
    }
}
