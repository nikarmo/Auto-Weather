package com.nikarmo.autoweather

import android.Manifest
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nikarmo.autoweather.data.AppStrings
import com.nikarmo.autoweather.data.MockWeatherRepository
import com.nikarmo.autoweather.data.UnitSystem
import com.nikarmo.autoweather.data.WeatherFormatters
import com.nikarmo.autoweather.ui.GpsIcon
import com.nikarmo.autoweather.ui.MobileForecastTab
import com.nikarmo.autoweather.ui.MobileNowTab
import com.nikarmo.autoweather.ui.MobilePalette
import com.nikarmo.autoweather.ui.MobilePlacesTab
import com.nikarmo.autoweather.ui.MobileRadarTab
import com.nikarmo.autoweather.ui.MobileTab
import com.nikarmo.autoweather.ui.RefreshIcon
import com.nikarmo.autoweather.ui.SpeakerIcon
import com.nikarmo.autoweather.ui.TabForecastIcon
import com.nikarmo.autoweather.ui.TabNowIcon
import com.nikarmo.autoweather.ui.TabPlacesIcon
import com.nikarmo.autoweather.ui.TabRadarIcon
import com.nikarmo.autoweather.ui.ThemeModeIcon
import com.nikarmo.autoweather.ui.resolveMobilePalette

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MockWeatherRepository.init(this)
        MockWeatherRepository.triggerStartupGpsRefreshIfEnabled(this)
        setContent {
            val isDark by MockWeatherRepository.isDarkTheme.collectAsState()
            val palette = resolveMobilePalette(isDark)
            val scheme = if (isDark) {
                darkColorScheme(
                    primary = palette.accentBlue,
                    secondary = palette.accentSky,
                    background = palette.bg,
                    surface = palette.cardBg,
                    onBackground = palette.textPrimary,
                    onSurface = palette.textPrimary,
                )
            } else {
                lightColorScheme(
                    primary = palette.accentBlue,
                    secondary = palette.accentSky,
                    background = palette.bg,
                    surface = palette.cardBg,
                    onBackground = palette.textPrimary,
                    onSurface = palette.textPrimary,
                )
            }
            MaterialTheme(colorScheme = scheme) {
                Surface(modifier = Modifier.fillMaxSize(), color = palette.bg) {
                    OneUiMobileApp(palette = palette)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        MockWeatherRepository.setPhoneActivityForeground(true, this)
        MockWeatherRepository.registerAutoRefreshClient(this)
    }

    override fun onStop() {
        MockWeatherRepository.unregisterAutoRefreshClient()
        MockWeatherRepository.setPhoneActivityForeground(false, this)
        super.onStop()
    }
}

@Composable
private fun OneUiMobileApp(palette: MobilePalette) {
    val context = LocalContext.current
    val activeCity by MockWeatherRepository.selectedCity.collectAsState()
    val cities by MockWeatherRepository.citiesFlow.collectAsState()
    val units by MockWeatherRepository.units.collectAsState()
    val provider by MockWeatherRepository.provider.collectAsState()
    val isRefreshing by MockWeatherRepository.isRefreshing.collectAsState()
    val isLocating by MockWeatherRepository.isLocating.collectAsState()
    val statusMessage by MockWeatherRepository.statusMessage.collectAsState()
    val radarBundle by MockWeatherRepository.radarBundle.collectAsState()
    val forceGpsOnStart by MockWeatherRepository.forceGpsOnStart.collectAsState()
    val gpsRefreshIntervalMin by MockWeatherRepository.gpsRefreshIntervalMin.collectAsState()
    val customOwmApiKey by MockWeatherRepository.customOpenWeatherApiKey.collectAsState()
    val customGoogleWeatherApiKey by MockWeatherRepository.customGoogleWeatherApiKey.collectAsState()
    val dynamicAppIconEnabled by MockWeatherRepository.dynamicAppIconEnabled.collectAsState()

    var activeTab by remember { mutableStateOf(MobileTab.NOW) }
    var placeFeedback by remember { mutableStateOf<String?>(null) }
    var isSpeaking by remember { mutableStateOf(false) }
    var voiceBannerText by remember { mutableStateOf<String?>(null) }

    // Native Android Text-to-Speech for spoken weather & rain briefing
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var ttsReady by remember { mutableStateOf(false) }
    val ttsHolder = remember { arrayOfNulls<TextToSpeech>(1) }
    DisposableEffect(context) {
        val engine = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsHolder[0]?.language = AppStrings.locale()
                mainHandler.post { ttsReady = true }
            }
        }
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                mainHandler.post {
                    isSpeaking = false
                    voiceBannerText = null
                }
            }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                mainHandler.post {
                    isSpeaking = false
                    voiceBannerText = null
                }
            }
        })
        ttsHolder[0] = engine
        onDispose {
            engine.stop()
            engine.shutdown()
            ttsHolder[0] = null
        }
    }

    fun stopVoice() {
        ttsHolder[0]?.stop()
        isSpeaking = false
        voiceBannerText = null
    }

    fun toggleVoiceBriefing() {
        if (isSpeaking) {
            stopVoice()
            return
        }
        val condLabel = AppStrings.conditionLabel(activeCity.condition, activeCity.conditionLabel)
        val headline = AppStrings.localizeRainHeadline(activeCity.rainSummaryHeadline)
        val roadLabel = AppStrings.roadCondition(activeCity.roadCondition)
        val tempText = WeatherFormatters.formatTemp(activeCity.tempC, units)
        val summary = AppStrings.tr(
            "${activeCity.name} weather. $tempText and $condLabel. $headline. Road surface is $roadLabel.",
            "Pogoda: ${activeCity.name}. $tempText, $condLabel. $headline. Nawierzchnia: $roadLabel.",
        )
        voiceBannerText = summary
        isSpeaking = true
        val engine = ttsHolder[0]
        if (engine != null && ttsReady) {
            engine.language = AppStrings.locale()
            engine.speak(summary, TextToSpeech.QUEUE_FLUSH, null, "weather_briefing")
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            placeFeedback = null
            MockWeatherRepository.refreshCurrentLocation(context, forceFresh = true) { _, msg ->
                placeFeedback = msg
            }
        } else {
            placeFeedback = AppStrings.tr(
                "Location permission denied. You can still search & save any city or place.",
                "Odmówiono dostępu do lokalizacji. Nadal możesz wyszukać i zapisać dowolne miasto lub miejsce.",
            )
        }
    }

    fun triggerCurrentLocationCheck() {
        if (MockWeatherRepository.hasLocationPermission(context)) {
            placeFeedback = null
            MockWeatherRepository.refreshCurrentLocation(context, forceFresh = true) { _, msg ->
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

    val tabSubtitle = when (activeTab) {
        MobileTab.NOW -> activeCity.name
        MobileTab.RADAR -> "${AppStrings.tr("Rain Radar", "Radar opadów")} · ${activeCity.name}"
        MobileTab.FORECAST -> "${AppStrings.tr("Hourly & 7-Day", "Godzinowa i 7 dni")} · ${activeCity.name}"
        MobileTab.PLACES -> AppStrings.tr("Saved Places & Settings", "Miejsca i ustawienia")
    }

    Scaffold(
        containerColor = palette.bg,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.headerBg)
                    .statusBarsPadding(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Auto Weather",
                            fontSize = 19.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                            maxLines = 1,
                        )
                        Text(
                            text = tabSubtitle,
                            fontSize = 12.sp,
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        HeaderIconButton(
                            active = activeCity.isCurrentLocation,
                            activeBg = palette.accentBlue,
                            palette = palette,
                            onClick = { triggerCurrentLocationCheck() },
                        ) {
                            GpsIcon(
                                color = if (activeCity.isCurrentLocation) Color.White else palette.textPrimary,
                                size = 18.dp,
                            )
                        }

                        HeaderIconButton(
                            active = isRefreshing,
                            activeBg = palette.slotSelectedBg,
                            palette = palette,
                            onClick = {
                                MockWeatherRepository.refreshActiveCity()
                                MockWeatherRepository.refreshRadarIfNeeded(isDark = palette.isDark, force = true)
                            },
                        ) {
                            RefreshIcon(
                                color = if (isRefreshing) palette.accentSky else palette.textPrimary,
                                size = 18.dp,
                            )
                        }

                        HeaderIconButton(
                            active = isSpeaking,
                            activeBg = Color(0xFFF59E0B),
                            palette = palette,
                            onClick = { toggleVoiceBriefing() },
                        ) {
                            SpeakerIcon(
                                color = if (isSpeaking) Color.White else palette.textPrimary,
                                active = isSpeaking,
                                size = 18.dp,
                            )
                        }

                        HeaderIconButton(
                            active = false,
                            activeBg = palette.accentBlue,
                            palette = palette,
                            onClick = { MockWeatherRepository.toggleUnits() },
                        ) {
                            Text(
                                text = if (units == UnitSystem.METRIC) "°C" else "°F",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textPrimary,
                            )
                        }

                        HeaderIconButton(
                            active = false,
                            activeBg = palette.accentBlue,
                            palette = palette,
                            onClick = { MockWeatherRepository.toggleTheme() },
                        ) {
                            ThemeModeIcon(
                                isDark = palette.isDark,
                                color = palette.textPrimary,
                                size = 18.dp,
                            )
                        }
                    }
                }

                if (voiceBannerText != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(palette.accentBlue)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = voiceBannerText ?: "",
                            fontSize = 12.sp,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White.copy(alpha = 0.22f))
                                .clickable { stopVoice() }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = AppStrings.tr("Stop", "Stop"),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                            )
                        }
                    }
                }

                HorizontalDivider(color = palette.divider)
            }
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.bottomBarBg)
                    .navigationBarsPadding(),
            ) {
                HorizontalDivider(color = palette.divider)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    BottomTabItem(
                        modifier = Modifier.weight(1f),
                        label = AppStrings.tr("Now", "Teraz"),
                        selected = activeTab == MobileTab.NOW,
                        palette = palette,
                        onClick = { activeTab = MobileTab.NOW },
                        icon = { color -> TabNowIcon(color = color, size = 22.dp) },
                    )
                    BottomTabItem(
                        modifier = Modifier.weight(1f),
                        label = AppStrings.tr("Radar", "Radar"),
                        selected = activeTab == MobileTab.RADAR,
                        palette = palette,
                        onClick = { activeTab = MobileTab.RADAR },
                        icon = { color -> TabRadarIcon(color = color, size = 22.dp) },
                    )
                    BottomTabItem(
                        modifier = Modifier.weight(1f),
                        label = AppStrings.tr("Forecast", "Prognoza"),
                        selected = activeTab == MobileTab.FORECAST,
                        palette = palette,
                        onClick = { activeTab = MobileTab.FORECAST },
                        icon = { color -> TabForecastIcon(color = color, size = 22.dp) },
                    )
                    BottomTabItem(
                        modifier = Modifier.weight(1f),
                        label = AppStrings.tr("Places", "Miejsca"),
                        selected = activeTab == MobileTab.PLACES,
                        palette = palette,
                        onClick = { activeTab = MobileTab.PLACES },
                        icon = { color -> TabPlacesIcon(color = color, size = 22.dp) },
                    )
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when (activeTab) {
                MobileTab.NOW -> MobileNowTab(
                    city = activeCity,
                    units = units,
                    provider = provider,
                    palette = palette,
                    radarBundle = radarBundle,
                    onOpenTab = { target -> activeTab = target },
                )
                MobileTab.RADAR -> MobileRadarTab(
                    city = activeCity,
                    units = units,
                    provider = provider,
                    palette = palette,
                    radarBundle = radarBundle,
                )
                MobileTab.FORECAST -> MobileForecastTab(
                    city = activeCity,
                    units = units,
                    palette = palette,
                )
                MobileTab.PLACES -> MobilePlacesTab(
                    activeCity = activeCity,
                    cities = cities,
                    units = units,
                    provider = provider,
                    isLocating = isLocating,
                    forceGpsOnStart = forceGpsOnStart,
                    gpsRefreshIntervalMin = gpsRefreshIntervalMin,
                    customOwmApiKey = customOwmApiKey,
                    customGoogleWeatherApiKey = customGoogleWeatherApiKey,
                    dynamicAppIconEnabled = dynamicAppIconEnabled,
                    statusMessage = statusMessage,
                    placeFeedback = placeFeedback,
                    palette = palette,
                    onTriggerGps = { triggerCurrentLocationCheck() },
                    onToggleForceGpsOnStart = { MockWeatherRepository.setForceGpsOnStart(it) },
                    onSelectGpsIntervalMin = { MockWeatherRepository.setGpsRefreshIntervalMin(it) },
                    onToggleDynamicAppIcon = { MockWeatherRepository.setDynamicAppIconEnabled(it) },
                    onSaveOwmApiKey = { MockWeatherRepository.setOpenWeatherApiKey(it) },
                    onSaveGoogleWeatherApiKey = { MockWeatherRepository.setGoogleWeatherApiKey(it) },
                    onSelectCity = { cityId ->
                        stopVoice()
                        MockWeatherRepository.selectCity(cityId)
                        activeTab = MobileTab.NOW
                    },
                    onClearFeedback = { placeFeedback = null },
                    onSetFeedback = { placeFeedback = it },
                )
            }
        }
    }
}

@Composable
private fun HeaderIconButton(
    active: Boolean,
    activeBg: Color,
    palette: MobilePalette,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (active) activeBg else palette.slotBg)
            .border(1.dp, palette.cardBorder, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun BottomTabItem(
    modifier: Modifier,
    label: String,
    selected: Boolean,
    palette: MobilePalette,
    onClick: () -> Unit,
    icon: @Composable (Color) -> Unit,
) {
    val contentColor = if (selected) palette.activeTabContent else palette.inactiveTabContent
    Column(
        modifier = modifier
            .height(54.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) palette.activeTabBg else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        icon(contentColor)
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = contentColor,
            maxLines = 1,
        )
    }
}
