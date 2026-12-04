package com.oneui.autoweather

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneui.autoweather.data.AppStrings
import com.oneui.autoweather.data.MockWeatherRepository
import com.oneui.autoweather.data.PlaceSearchResult
import com.oneui.autoweather.data.UnitSystem
import com.oneui.autoweather.data.WeatherFormatters
import com.oneui.autoweather.data.WeatherProvider
import java.util.Locale
import kotlin.math.max

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MockWeatherRepository.init(this)
        setContent {
            val scheme = darkColorScheme(
                primary = Color(0xFF2563EB),
                secondary = Color(0xFF38BDF8),
                background = Color(0xFF090C11),
                surface = Color(0xFF151A23),
                onBackground = Color(0xFFF4F7FB),
                onSurface = Color(0xFFF4F7FB),
            )
            MaterialTheme(colorScheme = scheme) {
                Surface(modifier = Modifier.fillMaxSize(), color = scheme.background) {
                    OneUiCompanionScreen()
                }
            }
        }
    }
}

@Composable
private fun OneUiCompanionScreen() {
    val context = LocalContext.current
    val activeCity by MockWeatherRepository.selectedCity.collectAsState()
    val cities by MockWeatherRepository.citiesFlow.collectAsState()
    val units by MockWeatherRepository.units.collectAsState()
    val provider by MockWeatherRepository.provider.collectAsState()
    val isRefreshing by MockWeatherRepository.isRefreshing.collectAsState()
    val isLocating by MockWeatherRepository.isLocating.collectAsState()
    val statusMessage by MockWeatherRepository.statusMessage.collectAsState()
    val maxRate = max(8.0, activeCity.nowcast60m.maxOfOrNull { it.mmPerHour } ?: 8.0)

    var searchQuery by remember { mutableStateOf("") }
    var isSearchingPlaces by remember { mutableStateOf(false) }
    var searchResults by remember { mutableStateOf<List<PlaceSearchResult>>(emptyList()) }
    var placeFeedback by remember { mutableStateOf<String?>(null) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            placeFeedback = null
            MockWeatherRepository.refreshCurrentLocation(context) { _, msg ->
                placeFeedback = msg
            }
        } else {
            placeFeedback = AppStrings.tr(
                "Location permission denied. You can still search & save any city or place below.",
                "Odmówiono dostępu do lokalizacji. Nadal możesz wyszukać i zapisać dowolne miasto lub miejsce poniżej.",
            )
        }
    }

    fun triggerCurrentLocationCheck() {
        if (MockWeatherRepository.hasLocationPermission(context)) {
            placeFeedback = null
            MockWeatherRepository.refreshCurrentLocation(context) { _, msg ->
                placeFeedback = msg
            }
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                )
            )
        }
    }

    fun runPlaceSearch() {
        val trimmed = searchQuery.trim()
        if (trimmed.length < 2 || isSearchingPlaces) return
        isSearchingPlaces = true
        placeFeedback = null
        MockWeatherRepository.searchPlacesAsync(trimmed) { results ->
            isSearchingPlaces = false
            searchResults = results
            if (results.isEmpty()) {
                placeFeedback = AppStrings.tr(
                    "No cities or places found for \"$trimmed\".",
                    "Nie znaleziono miast ani miejsc dla „$trimmed”.",
                )
            }
        }
    }

    val currentGpsCity = cities.find { it.isCurrentLocation }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // Header Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = AppStrings.tr("Auto Weather", "Pogoda Auto"),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
                Text(
                    text = AppStrings.tr(
                        "Saved places sync straight to Android Auto",
                        "Zapisane miejsca synchronizują się z Android Auto",
                    ),
                    fontSize = 13.sp,
                    color = Color(0xFF94A3B8),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { MockWeatherRepository.refreshActiveCity() },
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D2432)),
                ) {
                    Text(
                        text = if (isRefreshing) "..." else AppStrings.tr("Sync", "Odśwież"),
                        color = Color(0xFF38BDF8),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Button(
                    onClick = { MockWeatherRepository.toggleUnits() },
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D2432)),
                ) {
                    Text(
                        text = if (units == UnitSystem.METRIC) "°C" else "°F",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        // Current Location (GPS) Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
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
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                    Text(
                        text = if (currentGpsCity != null) {
                            "${currentGpsCity.region} · ${AppStrings.localizeRainHeadline(currentGpsCity.rainSummaryHeadline)}"
                        } else {
                            AppStrings.tr(
                                "Check weather here & enable GPS row inside Android Auto",
                                "Sprawdź pogodę tutaj i włącz wiersz GPS w Android Auto",
                            )
                        },
                        fontSize = 12.sp,
                        color = Color(0xFFBAE6FD),
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Button(
                    onClick = { triggerCurrentLocationCheck() },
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

        // Search & Save Cities or Places for Android Auto
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF151A23))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = AppStrings.tr("Add City or Place for Android Auto", "Dodaj miasto lub miejsce dla Android Auto"),
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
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
                            placeFeedback = null
                        }
                    },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    placeholder = {
                        Text(
                            AppStrings.tr("City, town, airport, or place…", "Miasto, miejscowość, lotnisko lub miejsce…"),
                            fontSize = 13.sp,
                            color = Color(0xFF64748B),
                        )
                    },
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { runPlaceSearch() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = Color(0xFF38BDF8),
                        unfocusedBorderColor = Color(0xFF2A3446),
                        focusedContainerColor = Color(0xFF0E131B),
                        unfocusedContainerColor = Color(0xFF0E131B),
                    ),
                )
                Button(
                    onClick = { runPlaceSearch() },
                    enabled = searchQuery.trim().length >= 2 && !isSearchingPlaces,
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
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
                    text = placeFeedback ?: "",
                    fontSize = 12.sp,
                    color = Color(0xFF38BDF8),
                )
            }

            if (searchResults.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    searchResults.forEach { place ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(0xFF1D2432))
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${place.name} · ${AppStrings.placeType(place.placeType)}",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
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
                                        place.lng
                                    ),
                                    fontSize = 11.sp,
                                    color = Color(0xFF94A3B8),
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    MockWeatherRepository.addAndSavePlace(place, selectImmediately = true)
                                    placeFeedback = AppStrings.tr(
                                        "Saved \"${place.name}\" for Android Auto.",
                                        "Zapisano „${place.name}” dla Android Auto.",
                                    )
                                    searchResults = emptyList()
                                    searchQuery = ""
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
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

        // Switchable Weather API Provider Card (Syncs directly with Android Auto)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF151A23))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = AppStrings.tr("Weather Data Source", "Źródło danych pogodowych"),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
                Text(
                    text = activeCity.dataSourceLabel,
                    fontSize = 12.sp,
                    color = Color(0xFF38BDF8),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                WeatherProvider.entries.forEach { option ->
                    val selected = option == provider
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (selected) Color(0xFF2563EB) else Color(0xFF1D2432))
                            .clickable { MockWeatherRepository.setProvider(option) }
                            .padding(vertical = 12.dp, horizontal = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = option.displayName,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) Color.White else Color(0xFFCBD5E1),
                        )
                    }
                }
            }

            if (statusMessage != null) {
                Text(
                    text = statusMessage ?: "",
                    fontSize = 12.sp,
                    color = Color(0xFFFBBF24),
                )
            }
        }

        // One UI Squircle Weather Hero Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF1B3A63), Color(0xFF152946), Color(0xFF0E1726))
                    )
                )
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "${if (activeCity.isCurrentLocation) "GPS · " else ""}${activeCity.name} · ${activeCity.region}",
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
            Text(
                text = activeCity.routeCorridor,
                fontSize = 13.sp,
                color = Color(0xFFBAE6FD),
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = WeatherFormatters.formatTempShort(activeCity.tempC, units),
                fontSize = 64.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White,
            )
            Text(
                text = "${AppStrings.conditionLabel(activeCity.condition, activeCity.conditionLabel)} · ${AppStrings.tr("Feels", "Odczuw.")} ${
                    WeatherFormatters.formatTempShort(activeCity.feelsLikeC, units)
                }",
                fontSize = 15.sp,
                color = Color(0xFFE2E8F0),
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "${AppStrings.tr("Road", "Droga")} ${AppStrings.roadCondition(activeCity.roadCondition)} · ${AppStrings.tr("Wipers", "Wycieraczki")} ${AppStrings.wiperSpeed(activeCity.wiperRecommendation)}",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFFFBBF24),
            )
            Text(
                text = activeCity.drivingAdvisory,
                fontSize = 13.sp,
                color = Color(0xFFCBD5E1),
            )
        }

        // One UI 60-Minute Rain Nowcast Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(Color(0xFF151A23))
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = AppStrings.localizeRainHeadline(activeCity.rainSummaryHeadline),
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
            Text(
                text = activeCity.rainSummarySubtext,
                fontSize = 13.sp,
                color = Color(0xFF94A3B8),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                activeCity.nowcast60m.forEach { pt ->
                    val fraction = if (pt.mmPerHour < 0.1) 0.1f else ((pt.mmPerHour / maxRate).toFloat()).coerceIn(0.18f, 1f)
                    val barColor = when {
                        pt.mmPerHour >= 6.5 -> Color(0xFFFBBF24)
                        pt.mmPerHour >= 2.2 -> Color(0xFF3B82F6)
                        pt.mmPerHour >= 0.15 -> Color(0xFF38BDF8)
                        else -> Color(0xFF334155)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height((88 * fraction).dp)
                            .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 3.dp, bottomEnd = 3.dp))
                            .background(barColor)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(AppStrings.nowLabel(), fontSize = 11.sp, color = Color(0xFF94A3B8))
                Text("+15m", fontSize = 11.sp, color = Color(0xFF94A3B8))
                Text("+30m", fontSize = 11.sp, color = Color(0xFF94A3B8))
                Text("+45m", fontSize = 11.sp, color = Color(0xFF94A3B8))
                Text("+60m", fontSize = 11.sp, color = Color(0xFF94A3B8))
            }
        }

        // Saved Cities & Places List (Synced Directly with Android Auto Session)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(Color(0xFF151A23))
                .padding(20.dp),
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
                    color = Color.White,
                )
                Text(
                    text = AppStrings.tr("Top 5 show in AA", "Pierwsze 5 w AA"),
                    fontSize = 12.sp,
                    color = Color(0xFF38BDF8),
                )
            }
            cities.forEachIndexed { idx, city ->
                val isSelected = city.id == activeCity.id
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (isSelected) Color(0xFF2563EB) else Color(0xFF1D2432))
                        .clickable { MockWeatherRepository.selectCity(city.id) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${if (city.isCurrentLocation) "GPS · " else ""}${city.name}${if (idx < 5) " · AA #${idx + 1}" else ""}",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                        Text(
                            text = AppStrings.localizeRainHeadline(city.rainSummaryHeadline),
                            fontSize = 12.sp,
                            color = if (isSelected) Color(0xFFDBEAFE) else Color(0xFF94A3B8),
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = WeatherFormatters.formatTempShort(city.tempC, units),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                    if (!city.isCurrentLocation && idx > (if (currentGpsCity != null) 1 else 0)) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White.copy(alpha = 0.14f))
                                .clickable { MockWeatherRepository.movePlaceToTop(city.id) }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        ) {
                            Text(
                                AppStrings.tr("Top", "Góra"),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                            )
                        }
                    }
                    if (cities.size > 1) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White.copy(alpha = 0.12f))
                                .clickable { MockWeatherRepository.removePlace(city.id) }
                                .padding(horizontal = 9.dp, vertical = 6.dp),
                        ) {
                            Text("×", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            }
        }
    }
}
