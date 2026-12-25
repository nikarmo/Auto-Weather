package com.nikarmo.autoweather.data

import android.content.Context
import android.content.SharedPreferences
import com.nikarmo.autoweather.BuildConfig
import com.nikarmo.autoweather.widget.AutoWeatherWidgetProvider
import java.util.Locale
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.floor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

/**
 * Shared weather repository for both the Android Auto Car App Service and Companion Activity.
 * Persists user-saved cities & places plus Current Location (GPS) in SharedPreferences so
 * any place saved on the phone is immediately available inside Android Auto.
 */
object MockWeatherRepository {
    private const val PREFS_NAME = "oneui_auto_weather_prefs"
    private const val KEY_PROVIDER = "weather_provider"
    private const val KEY_UNITS = "unit_system"
    private const val KEY_SELECTED_CITY_ID = "selected_city_id"
    private const val KEY_SAVED_PLACES = "saved_places_v1"
    private const val KEY_THEME_DARK = "mobile_theme_dark"
    private const val KEY_FORCE_GPS_ON_START = "force_gps_on_start"
    private const val KEY_GPS_REFRESH_INTERVAL_MIN = "gps_refresh_interval_min"
    private const val KEY_OPENWEATHER_API_KEY = "openweather_api_key"
    private const val KEY_GOOGLE_WEATHER_API_KEY = "google_weather_api_key"
    private const val KEY_GEMINI_API_KEY = "gemini_api_key"
    private const val KEY_DYNAMIC_APP_ICON = "dynamic_app_icon_enabled"
    private const val KEY_BACKGROUND_ALERTS = "background_alerts_enabled"
    private const val KEY_IN_DRIVE_VOICE_ALERTS = "in_drive_voice_alerts"
    private const val KEY_VOICE_ALERT_RAIN_STORM = "voice_alert_rain_storm"
    private const val KEY_VOICE_ALERT_ROAD_WIND = "voice_alert_road_wind"
    private const val KEY_VOICE_ALERT_BIOMET_SMOG = "voice_alert_biomet_smog"
    private const val KEY_CIELO_DYNAMIC_COLORS = "cielo_dynamic_colors_enabled"
    private const val KEY_WIDGET_OPACITY = "widget_opacity_percent"
    private const val KEY_MORNING_FROST_ALERT = "morning_frost_alert_enabled"
    private const val KEY_MORNING_FROST_HOUR = "morning_frost_alert_hour"
    private const val KEY_AUTO_HIGHWAY_HUD = "auto_highway_hud_enabled"
    private const val KEY_AUTO_HIGHWAY_SPEED_KMH = "auto_highway_speed_kmh"
    private const val KEY_AUTO_HIGHWAY_NIGHT = "auto_highway_night_enabled"
    const val CURRENT_LOCATION_ID = "current-location"
    val GPS_REFRESH_INTERVAL_OPTIONS = listOf(0, 5, 10, 15, 30)
    val WIDGET_OPACITY_OPTIONS = listOf(100, 85, 65, 45, 25)
    val MORNING_FROST_HOUR_OPTIONS = listOf(5, 6, 7, 8)
    val AUTO_HIGHWAY_SPEED_OPTIONS = listOf(70, 80, 90, 100, 110, 120)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var prefs: SharedPreferences? = null
    private var appContext: Context? = null
    private var lastRadarDarkMode: Boolean = true
    private val activeAutoRefreshClients = AtomicInteger(0)
    private var periodicGpsJob: Job? = null
    @Volatile
    private var activeCityRefreshJob: Job? = null
    private val activeCityFetchSeq = AtomicInteger(0)
    @Volatile
    private var lastAutoStartGpsMs: Long = 0L
    @Volatile
    private var lastDrivingMoveRefreshMs: Long = 0L
    @Volatile
    private var lastHeadingNotifyMs: Long = 0L
    @Volatile
    private var isPhoneActivityForeground: Boolean = false
    @Volatile
    private var isCarSessionActive: Boolean = false

    private val _cities = MutableStateFlow(
        listOf(
            WeatherCityData(
                id = "warsaw",
                name = "Warsaw",
                region = "Masovia",
                routeCorridor = "S8 Express · Vistula Crossing",
                lat = 52.2297,
                lng = 21.0122,
                tempC = 8,
                feelsLikeC = 6,
                highC = 10,
                lowC = 4,
                condition = WeatherCondition.RAIN,
                conditionLabel = "Passing Showers",
                rainRateMmH = 1.2,
                rainSummaryHeadline = "Fetching live rain forecast…",
                rainSummarySubtext = "Connecting to selected weather provider for Warsaw.",
                roadCondition = "Damp",
                wiperRecommendation = "Intermittent",
                drivingAdvisory = "Watch for light spray along S8 and Vistula bridges.",
                visibilityKm = 8.5,
                windKmh = 18,
                windGustKmh = 29,
                windDirection = "W",
                humidity = 82,
                dewPointC = 5,
                nowcast60m = buildNowcast(
                    rates = listOf(1.2, 1.4, 1.1, 0.8, 0.5, 0.2, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0),
                    probs = listOf(75, 70, 62, 50, 38, 24, 15, 12, 10, 10, 8, 8)
                ),
                hourly = listOf(
                    HourlyForecastItem("Now", 8, WeatherCondition.RAIN, 75, 1.2),
                    HourlyForecastItem("13:00", 9, WeatherCondition.DRIZZLE, 55, 0.5),
                    HourlyForecastItem("14:00", 10, WeatherCondition.CLOUDY, 30, 0.1),
                    HourlyForecastItem("15:00", 9, WeatherCondition.PARTLY_CLOUDY, 20, 0.0),
                    HourlyForecastItem("16:00", 8, WeatherCondition.PARTLY_CLOUDY, 15, 0.0),
                ),
                daily = listOf(
                    DailyForecastItem("Today", "Dec 4", WeatherCondition.RAIN, "Passing Showers", 4, 10, 75, 6.4, "11:00 – 14:00"),
                    DailyForecastItem("Sat", "Dec 5", WeatherCondition.CLOUDY, "Overcast", 3, 8, 30, 0.8, "Late evening"),
                    DailyForecastItem("Sun", "Dec 6", WeatherCondition.PARTLY_CLOUDY, "Partly Cloudy", 2, 7, 15, 0.0, "Dry all day"),
                    DailyForecastItem("Mon", "Dec 7", WeatherCondition.RAIN, "Steady Rain", 4, 9, 80, 12.2, "09:00 – 17:00"),
                    DailyForecastItem("Tue", "Dec 8", WeatherCondition.DRIZZLE, "Light Drizzle", 3, 7, 50, 2.6, "Morning"),
                    DailyForecastItem("Wed", "Dec 9", WeatherCondition.PARTLY_CLOUDY, "Cool & Clear", 1, 6, 15, 0.0, "Dry all day"),
                    DailyForecastItem("Thu", "Dec 10", WeatherCondition.CLEAR, "Clear Skies", 0, 6, 10, 0.0, "Dry all day"),
                ),
            ),
            WeatherCityData(
                id = "seattle",
                name = "Seattle",
                region = "Washington",
                routeCorridor = "I-5 North · Downtown Corridor",
                lat = 47.6062,
                lng = -122.3321,
                tempC = 11,
                feelsLikeC = 9,
                highC = 13,
                lowC = 7,
                condition = WeatherCondition.RAIN,
                conditionLabel = "Rain Approaching",
                rainRateMmH = 0.4,
                rainSummaryHeadline = "Rain starting in 15 min",
                rainSummarySubtext = "Moderate rainfall peaking at 6.8 mm/h along I-5 between +25m and +45m.",
                roadCondition = "Wet",
                wiperRecommendation = "Normal",
                drivingAdvisory = "Expect spray on expressway lanes; allow extra following distance.",
                visibilityKm = 6.4,
                windKmh = 24,
                windGustKmh = 36,
                windDirection = "SW",
                humidity = 86,
                dewPointC = 8,
                nowcast60m = buildNowcast(
                    rates = listOf(0.0, 0.2, 1.4, 3.2, 5.4, 6.8, 6.4, 5.1, 3.9, 2.8, 1.9, 1.2),
                    probs = listOf(15, 45, 72, 85, 92, 95, 94, 88, 82, 74, 66, 58)
                ),
                hourly = listOf(
                    HourlyForecastItem("Now", 11, WeatherCondition.DRIZZLE, 65, 0.8),
                    HourlyForecastItem("12:00", 11, WeatherCondition.RAIN, 95, 4.9),
                    HourlyForecastItem("13:00", 12, WeatherCondition.HEAVY_RAIN, 90, 6.2),
                    HourlyForecastItem("14:00", 12, WeatherCondition.RAIN, 80, 3.1),
                    HourlyForecastItem("15:00", 13, WeatherCondition.DRIZZLE, 55, 1.0),
                ),
                daily = listOf(
                    DailyForecastItem("Today", "Dec 4", WeatherCondition.RAIN, "Afternoon Rain", 7, 13, 95, 18.4, "11:30 – 15:30"),
                    DailyForecastItem("Sat", "Dec 5", WeatherCondition.HEAVY_RAIN, "Heavy Showers", 6, 11, 90, 24.2, "08:00 – 17:00"),
                    DailyForecastItem("Sun", "Dec 6", WeatherCondition.DRIZZLE, "Morning Drizzle", 5, 10, 55, 4.1, "06:00 – 10:30"),
                    DailyForecastItem("Mon", "Dec 7", WeatherCondition.PARTLY_CLOUDY, "Partly Cloudy", 4, 11, 15, 0.0, "Dry all day"),
                    DailyForecastItem("Tue", "Dec 8", WeatherCondition.CLOUDY, "Overcast", 6, 12, 30, 0.8, "Late evening"),
                    DailyForecastItem("Wed", "Dec 9", WeatherCondition.RAIN, "Steady Rain", 7, 11, 85, 15.6, "10:00 – 20:00"),
                    DailyForecastItem("Thu", "Dec 10", WeatherCondition.PARTLY_CLOUDY, "Clearing Skies", 5, 12, 20, 0.4, "Brief AM mist"),
                ),
            ),
            WeatherCityData(
                id = "london",
                name = "London",
                region = "Greater London",
                routeCorridor = "A40 Westway · Central Ring",
                lat = 51.5072,
                lng = -0.1276,
                tempC = 9,
                feelsLikeC = 7,
                highC = 11,
                lowC = 6,
                condition = WeatherCondition.DRIZZLE,
                conditionLabel = "Light Rain Clearing",
                rainRateMmH = 1.8,
                rainSummaryHeadline = "Light rain ending in 25 min",
                rainSummarySubtext = "Steady drizzle tapering off by +25m; dry roads expected afterward.",
                roadCondition = "Damp",
                wiperRecommendation = "Intermittent",
                drivingAdvisory = "Damp tarmac and headlight glare near Thames bridges.",
                visibilityKm = 7.8,
                windKmh = 19,
                windGustKmh = 28,
                windDirection = "W",
                humidity = 88,
                dewPointC = 7,
                nowcast60m = buildNowcast(
                    rates = listOf(1.8, 1.6, 1.3, 0.9, 0.5, 0.2, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0),
                    probs = listOf(85, 80, 72, 58, 40, 22, 12, 10, 8, 8, 5, 5)
                ),
                hourly = listOf(
                    HourlyForecastItem("Now", 9, WeatherCondition.DRIZZLE, 85, 1.4),
                    HourlyForecastItem("20:00", 9, WeatherCondition.CLOUDY, 25, 0.1),
                    HourlyForecastItem("21:00", 8, WeatherCondition.CLOUDY, 15, 0.0),
                    HourlyForecastItem("22:00", 8, WeatherCondition.PARTLY_CLOUDY, 10, 0.0),
                    HourlyForecastItem("23:00", 7, WeatherCondition.PARTLY_CLOUDY, 10, 0.0),
                ),
                daily = listOf(
                    DailyForecastItem("Today", "Dec 4", WeatherCondition.DRIZZLE, "Evening Drizzle", 6, 11, 85, 5.2, "Ending 19:45"),
                    DailyForecastItem("Sat", "Dec 5", WeatherCondition.CLOUDY, "Cloudy & Mild", 7, 12, 30, 0.9, "Brief AM mist"),
                    DailyForecastItem("Sun", "Dec 6", WeatherCondition.RAIN, "Passing Showers", 5, 10, 75, 8.6, "13:00 – 18:00"),
                    DailyForecastItem("Mon", "Dec 7", WeatherCondition.PARTLY_CLOUDY, "Bright Spells", 4, 9, 15, 0.0, "Dry all day"),
                    DailyForecastItem("Tue", "Dec 8", WeatherCondition.FOG, "Morning Mist", 3, 8, 20, 0.2, "Patchy fog AM"),
                    DailyForecastItem("Wed", "Dec 9", WeatherCondition.RAIN, "Rainy Afternoon", 6, 11, 80, 11.4, "12:00 – 19:00"),
                    DailyForecastItem("Thu", "Dec 10", WeatherCondition.PARTLY_CLOUDY, "Cool & Clear", 4, 9, 10, 0.0, "Dry all day"),
                ),
            ),
            WeatherCityData(
                id = "tokyo",
                name = "Tokyo",
                region = "Kanto",
                routeCorridor = "Shuto Expy Bayshore · Shibuya",
                lat = 35.6762,
                lng = 139.6503,
                tempC = 15,
                feelsLikeC = 14,
                highC = 18,
                lowC = 12,
                condition = WeatherCondition.THUNDERSTORM,
                conditionLabel = "Heavy Squall Ahead",
                rainRateMmH = 3.6,
                rainSummaryHeadline = "Heavy downpour in 30 min",
                rainSummarySubtext = "Intense rain core up to 11.4 mm/h crossing Tokyo Bay with 54 km/h gusts.",
                roadCondition = "Standing Water",
                wiperRecommendation = "High",
                drivingAdvisory = "Crosswind alert on Bayshore elevated bridges; reduce speed.",
                visibilityKm = 3.2,
                windKmh = 38,
                windGustKmh = 54,
                windDirection = "SSE",
                humidity = 91,
                dewPointC = 13,
                nowcast60m = buildNowcast(
                    rates = listOf(3.6, 4.2, 5.1, 6.8, 8.9, 10.6, 11.4, 10.8, 9.2, 7.1, 5.4, 3.8),
                    probs = listOf(90, 92, 95, 98, 99, 100, 100, 98, 95, 90, 84, 78)
                ),
                hourly = listOf(
                    HourlyForecastItem("Now", 15, WeatherCondition.RAIN, 95, 4.8),
                    HourlyForecastItem("05:00", 15, WeatherCondition.THUNDERSTORM, 100, 11.4),
                    HourlyForecastItem("06:00", 14, WeatherCondition.HEAVY_RAIN, 95, 8.2),
                    HourlyForecastItem("07:00", 15, WeatherCondition.RAIN, 80, 3.4),
                    HourlyForecastItem("08:00", 16, WeatherCondition.DRIZZLE, 55, 0.9),
                ),
                daily = listOf(
                    DailyForecastItem("Today", "Dec 4", WeatherCondition.THUNDERSTORM, "Early Storm, Sunny PM", 12, 18, 100, 31.5, "04:00 – 08:30"),
                    DailyForecastItem("Sat", "Dec 5", WeatherCondition.CLEAR, "Clear & Crisp", 9, 16, 5, 0.0, "Dry all day"),
                    DailyForecastItem("Sun", "Dec 6", WeatherCondition.CLEAR, "Sunny", 8, 15, 5, 0.0, "Dry all day"),
                    DailyForecastItem("Mon", "Dec 7", WeatherCondition.PARTLY_CLOUDY, "Mild Clouds", 10, 16, 20, 0.0, "Dry all day"),
                    DailyForecastItem("Tue", "Dec 8", WeatherCondition.RAIN, "Evening Rain", 11, 15, 75, 12.8, "16:00 – 23:00"),
                    DailyForecastItem("Wed", "Dec 9", WeatherCondition.PARTLY_CLOUDY, "Breezy & Bright", 9, 14, 15, 0.5, "Before sunrise"),
                    DailyForecastItem("Thu", "Dec 10", WeatherCondition.CLEAR, "Clear Skies", 7, 14, 5, 0.0, "Dry all day"),
                ),
            ),
            WeatherCityData(
                id = "bergen",
                name = "Bergen",
                region = "Vestland",
                routeCorridor = "E39 South · Fjord Approach",
                lat = 60.3913,
                lng = 5.3221,
                tempC = 6,
                feelsLikeC = 3,
                highC = 7,
                lowC = 4,
                condition = WeatherCondition.HEAVY_RAIN,
                conditionLabel = "Continuous Rain",
                rainRateMmH = 4.4,
                rainSummaryHeadline = "Steady rain for the next hour",
                rainSummarySubtext = "Unbroken coastal rain band bringing 4.0–5.2 mm/h across E39.",
                roadCondition = "Wet",
                wiperRecommendation = "Normal",
                drivingAdvisory = "Watch for surface runoff near tunnel exits and coastal viaducts.",
                visibilityKm = 4.5,
                windKmh = 29,
                windGustKmh = 42,
                windDirection = "WSW",
                humidity = 94,
                dewPointC = 5,
                nowcast60m = buildNowcast(
                    rates = listOf(4.4, 4.6, 4.9, 5.2, 4.8, 4.5, 4.3, 4.6, 5.0, 4.7, 4.2, 3.9),
                    probs = listOf(98, 98, 98, 99, 98, 96, 95, 96, 98, 96, 94, 92)
                ),
                hourly = listOf(
                    HourlyForecastItem("Now", 6, WeatherCondition.RAIN, 98, 4.5),
                    HourlyForecastItem("21:00", 6, WeatherCondition.HEAVY_RAIN, 95, 5.1),
                    HourlyForecastItem("22:00", 5, WeatherCondition.RAIN, 90, 3.8),
                    HourlyForecastItem("23:00", 5, WeatherCondition.RAIN, 85, 2.9),
                    HourlyForecastItem("00:00", 5, WeatherCondition.DRIZZLE, 70, 1.4),
                ),
                daily = listOf(
                    DailyForecastItem("Today", "Dec 4", WeatherCondition.HEAVY_RAIN, "Persistent Rain", 4, 7, 98, 34.8, "All evening"),
                    DailyForecastItem("Sat", "Dec 5", WeatherCondition.RAIN, "Coastal Showers", 4, 7, 85, 19.2, "07:00 – 16:00"),
                    DailyForecastItem("Sun", "Dec 6", WeatherCondition.RAIN, "Intermittent Rain", 3, 6, 80, 14.5, "10:00 – 21:00"),
                    DailyForecastItem("Mon", "Dec 7", WeatherCondition.DRIZZLE, "Light Showers", 2, 5, 60, 5.4, "Morning & dusk"),
                    DailyForecastItem("Tue", "Dec 8", WeatherCondition.CLOUDY, "Cold Overcast", 1, 5, 35, 1.2, "Isolated drizzle"),
                    DailyForecastItem("Wed", "Dec 9", WeatherCondition.PARTLY_CLOUDY, "Crisp & Clear", 0, 4, 15, 0.0, "Dry all day"),
                    DailyForecastItem("Thu", "Dec 10", WeatherCondition.RAIN, "Rain Returning", 3, 6, 85, 16.0, "13:00 – 23:00"),
                ),
            ),
            WeatherCityData(
                id = "san-francisco",
                name = "San Francisco",
                region = "California",
                routeCorridor = "US-101 · Golden Gate Approach",
                lat = 37.7749,
                lng = -122.4194,
                tempC = 16,
                feelsLikeC = 15,
                highC = 18,
                lowC = 10,
                condition = WeatherCondition.PARTLY_CLOUDY,
                conditionLabel = "Dry Now · PM Showers",
                rainRateMmH = 0.0,
                rainSummaryHeadline = "No rain expected this hour",
                rainSummarySubtext = "Dry pavement across the Bay Area; light coastal showers arrive at 18:00.",
                roadCondition = "Dry",
                wiperRecommendation = "Off",
                drivingAdvisory = "Clear driving visibility across US-101 and Bay Bridge.",
                visibilityKm = 16.0,
                windKmh = 18,
                windGustKmh = 26,
                windDirection = "WNW",
                humidity = 64,
                dewPointC = 9,
                nowcast60m = buildNowcast(
                    rates = listOf(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.1),
                    probs = listOf(5, 5, 5, 5, 5, 8, 8, 10, 10, 12, 12, 18)
                ),
                hourly = listOf(
                    HourlyForecastItem("Now", 16, WeatherCondition.PARTLY_CLOUDY, 5, 0.0),
                    HourlyForecastItem("12:00", 17, WeatherCondition.CLEAR, 5, 0.0),
                    HourlyForecastItem("13:00", 18, WeatherCondition.CLEAR, 5, 0.0),
                    HourlyForecastItem("14:00", 18, WeatherCondition.PARTLY_CLOUDY, 10, 0.0),
                    HourlyForecastItem("15:00", 17, WeatherCondition.PARTLY_CLOUDY, 15, 0.0),
                ),
                daily = listOf(
                    DailyForecastItem("Today", "Dec 4", WeatherCondition.PARTLY_CLOUDY, "Evening Showers", 10, 18, 75, 4.6, "18:00 – 20:30"),
                    DailyForecastItem("Sat", "Dec 5", WeatherCondition.CLEAR, "Sunny & Mild", 9, 17, 5, 0.0, "Dry all day"),
                    DailyForecastItem("Sun", "Dec 6", WeatherCondition.CLEAR, "Clear Skies", 10, 18, 5, 0.0, "Dry all day"),
                    DailyForecastItem("Mon", "Dec 7", WeatherCondition.FOG, "Coastal Fog AM", 9, 16, 15, 0.0, "Dry all day"),
                    DailyForecastItem("Tue", "Dec 8", WeatherCondition.PARTLY_CLOUDY, "Partly Cloudy", 10, 17, 20, 0.0, "Dry all day"),
                    DailyForecastItem("Wed", "Dec 9", WeatherCondition.DRIZZLE, "Light Showers", 11, 15, 60, 3.8, "14:00 – 19:00"),
                    DailyForecastItem("Thu", "Dec 10", WeatherCondition.CLEAR, "Mostly Sunny", 9, 16, 10, 0.0, "Dry all day"),
                ),
            ),
        )
    )

    val citiesFlow: StateFlow<List<WeatherCityData>> = _cities.asStateFlow()

    private val _selectedCity = MutableStateFlow(_cities.value.first())
    val selectedCity: StateFlow<WeatherCityData> = _selectedCity.asStateFlow()

    private val _units = MutableStateFlow(UnitSystem.METRIC)
    val units: StateFlow<UnitSystem> = _units.asStateFlow()

    private val _provider = MutableStateFlow(WeatherProvider.OPEN_METEO)
    val provider: StateFlow<WeatherProvider> = _provider.asStateFlow()

    private val _isDarkTheme = MutableStateFlow(true)
    val isDarkTheme: StateFlow<Boolean> = _isDarkTheme.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _isLocating = MutableStateFlow(false)
    val isLocating: StateFlow<Boolean> = _isLocating.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _radarBundle = MutableStateFlow<LiveRadarBitmapBundle?>(null)
    val radarBundle: StateFlow<LiveRadarBitmapBundle?> = _radarBundle.asStateFlow()

    private val _radarZoom = MutableStateFlow(7.0f)
    val radarZoom: StateFlow<Float> = _radarZoom.asStateFlow()

    private val _canvasMode = MutableStateFlow(CarCanvasMode.ONE_UI_DASHBOARD)
    val canvasMode: StateFlow<CarCanvasMode> = _canvasMode.asStateFlow()

    private val _selectedDayIndex = MutableStateFlow(0)
    val selectedDayIndex: StateFlow<Int> = _selectedDayIndex.asStateFlow()

    private val _forceGpsOnStart = MutableStateFlow(true)
    val forceGpsOnStart: StateFlow<Boolean> = _forceGpsOnStart.asStateFlow()

    private val _gpsRefreshIntervalMin = MutableStateFlow(10)
    val gpsRefreshIntervalMin: StateFlow<Int> = _gpsRefreshIntervalMin.asStateFlow()

    private val _customOpenWeatherApiKey = MutableStateFlow("")
    val customOpenWeatherApiKey: StateFlow<String> = _customOpenWeatherApiKey.asStateFlow()

    private val _customGoogleWeatherApiKey = MutableStateFlow("")
    val customGoogleWeatherApiKey: StateFlow<String> = _customGoogleWeatherApiKey.asStateFlow()

    private val _customGeminiApiKey = MutableStateFlow("")
    val customGeminiApiKey: StateFlow<String> = _customGeminiApiKey.asStateFlow()

    private val _dynamicAppIconEnabled = MutableStateFlow(true)
    val dynamicAppIconEnabled: StateFlow<Boolean> = _dynamicAppIconEnabled.asStateFlow()

    private val _backgroundAlertsEnabled = MutableStateFlow(false)
    val backgroundAlertsEnabled: StateFlow<Boolean> = _backgroundAlertsEnabled.asStateFlow()

    private val _inDriveVoiceAlertsEnabled = MutableStateFlow(true)
    val inDriveVoiceAlertsEnabled: StateFlow<Boolean> = _inDriveVoiceAlertsEnabled.asStateFlow()

    private val _voiceAlertRainStormEnabled = MutableStateFlow(true)
    val voiceAlertRainStormEnabled: StateFlow<Boolean> = _voiceAlertRainStormEnabled.asStateFlow()

    private val _voiceAlertRoadWindEnabled = MutableStateFlow(true)
    val voiceAlertRoadWindEnabled: StateFlow<Boolean> = _voiceAlertRoadWindEnabled.asStateFlow()

    private val _voiceAlertBiometSmogEnabled = MutableStateFlow(true)
    val voiceAlertBiometSmogEnabled: StateFlow<Boolean> = _voiceAlertBiometSmogEnabled.asStateFlow()

    private val _dynamicCieloColorsEnabled = MutableStateFlow(true)
    val dynamicCieloColorsEnabled: StateFlow<Boolean> = _dynamicCieloColorsEnabled.asStateFlow()

    private val _activeInDriveAlert = MutableStateFlow<InDriveSafetyAlert?>(null)
    val activeInDriveAlert: StateFlow<InDriveSafetyAlert?> = _activeInDriveAlert.asStateFlow()

    private val _vehicleBearingDeg = MutableStateFlow<Float?>(null)
    val vehicleBearingDeg: StateFlow<Float?> = _vehicleBearingDeg.asStateFlow()

    private val _vehicleSpeedKmh = MutableStateFlow<Float?>(null)
    val vehicleSpeedKmh: StateFlow<Float?> = _vehicleSpeedKmh.asStateFlow()

    private val _radarIsPlaying = MutableStateFlow(true)
    val radarIsPlaying: StateFlow<Boolean> = _radarIsPlaying.asStateFlow()

    private val _widgetOpacityPercent = MutableStateFlow(100)
    val widgetOpacityPercent: StateFlow<Int> = _widgetOpacityPercent.asStateFlow()

    private val _morningFrostAlertEnabled = MutableStateFlow(true)
    val morningFrostAlertEnabled: StateFlow<Boolean> = _morningFrostAlertEnabled.asStateFlow()

    private val _morningFrostAlertHour = MutableStateFlow(6)
    val morningFrostAlertHour: StateFlow<Int> = _morningFrostAlertHour.asStateFlow()

    private val _autoHighwayHudEnabled = MutableStateFlow(false)
    val autoHighwayHudEnabled: StateFlow<Boolean> = _autoHighwayHudEnabled.asStateFlow()

    private val _autoHighwaySpeedKmh = MutableStateFlow(90)
    val autoHighwaySpeedKmh: StateFlow<Int> = _autoHighwaySpeedKmh.asStateFlow()

    private val _autoHighwayNightEnabled = MutableStateFlow(true)
    val autoHighwayNightEnabled: StateFlow<Boolean> = _autoHighwayNightEnabled.asStateFlow()

    @Volatile
    private var autoSwitchedToHighwayHud: Boolean = false

    @Volatile
    private var manualHudOverrideUntilMs: Long = 0L

    @Volatile
    private var lowSpeedSinceMs: Long = 0L

    private val lastInDriveAlertByKey = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private const val IN_DRIVE_ALERT_COOLDOWN_MS = 25L * 60L * 1000L

    private val listeners = CopyOnWriteArraySet<() -> Unit>()
    private val carInteractionListeners = CopyOnWriteArraySet<(Boolean) -> Unit>()

    @Volatile
    var isMapActionStripVisible: Boolean = false

    @Volatile
    var lastMapStripHiddenMs: Long = 0L

    /** Pass [refresh] = false when the caller fetches right after, to avoid loading everything twice. */
    fun init(context: Context, refresh: Boolean = true) {
        val ctx = context.applicationContext
        appContext = ctx
        LiveWeatherApiClient.countyBordersSource = { ctx.assets.open(PolandCounties.ASSET_NAME) }
        if (prefs == null) {
            val sp = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs = sp

            val savedName = sp.getString(KEY_PROVIDER, WeatherProvider.OPEN_METEO.name)
            val restoredProvider = runCatching { WeatherProvider.valueOf(savedName ?: "") }
                .getOrDefault(WeatherProvider.OPEN_METEO)
            _provider.value = if (restoredProvider in SELECTABLE_PROVIDERS) {
                restoredProvider
            } else {
                WeatherProvider.OPEN_METEO
            }

            val savedUnits = sp.getString(KEY_UNITS, UnitSystem.METRIC.name)
            _units.value = runCatching { UnitSystem.valueOf(savedUnits ?: "") }
                .getOrDefault(UnitSystem.METRIC)

            _isDarkTheme.value = sp.getBoolean(KEY_THEME_DARK, true)
            _forceGpsOnStart.value = sp.getBoolean(KEY_FORCE_GPS_ON_START, true)
            val savedInterval = sp.getInt(KEY_GPS_REFRESH_INTERVAL_MIN, 10)
            _gpsRefreshIntervalMin.value = if (savedInterval in GPS_REFRESH_INTERVAL_OPTIONS) savedInterval else 10
            _customOpenWeatherApiKey.value = sp.getString(KEY_OPENWEATHER_API_KEY, "")?.trim().orEmpty()
            _customGoogleWeatherApiKey.value = sp.getString(KEY_GOOGLE_WEATHER_API_KEY, "")?.trim().orEmpty()
            _customGeminiApiKey.value = sp.getString(KEY_GEMINI_API_KEY, "")?.trim().orEmpty()
            _dynamicAppIconEnabled.value = sp.getBoolean(KEY_DYNAMIC_APP_ICON, true)
            _backgroundAlertsEnabled.value = sp.getBoolean(KEY_BACKGROUND_ALERTS, false)
            _inDriveVoiceAlertsEnabled.value = sp.getBoolean(KEY_IN_DRIVE_VOICE_ALERTS, true)
            _voiceAlertRainStormEnabled.value = sp.getBoolean(KEY_VOICE_ALERT_RAIN_STORM, true)
            _voiceAlertRoadWindEnabled.value = sp.getBoolean(KEY_VOICE_ALERT_ROAD_WIND, true)
            _voiceAlertBiometSmogEnabled.value = sp.getBoolean(KEY_VOICE_ALERT_BIOMET_SMOG, true)
            _dynamicCieloColorsEnabled.value = sp.getBoolean(KEY_CIELO_DYNAMIC_COLORS, true)

            val savedOpacity = sp.getInt(KEY_WIDGET_OPACITY, 100)
            _widgetOpacityPercent.value = if (savedOpacity in WIDGET_OPACITY_OPTIONS) savedOpacity else 100
            _morningFrostAlertEnabled.value = sp.getBoolean(KEY_MORNING_FROST_ALERT, true)
            val savedFrostHour = sp.getInt(KEY_MORNING_FROST_HOUR, 6)
            _morningFrostAlertHour.value = if (savedFrostHour in MORNING_FROST_HOUR_OPTIONS) savedFrostHour else 6
            _autoHighwayHudEnabled.value = sp.getBoolean(KEY_AUTO_HIGHWAY_HUD, false)
            val savedHighwaySpeed = sp.getInt(KEY_AUTO_HIGHWAY_SPEED_KMH, 90)
            _autoHighwaySpeedKmh.value = if (savedHighwaySpeed in AUTO_HIGHWAY_SPEED_OPTIONS) savedHighwaySpeed else 90
            _autoHighwayNightEnabled.value = sp.getBoolean(KEY_AUTO_HIGHWAY_NIGHT, true)

            restoreSavedPlaces(sp)
            // Instant startup: hydrate saved cities from the local weather snapshot cache
            _cities.value = WeatherSnapshotCache.restoreCachedCities(ctx, _cities.value)

            val savedSelectedId = sp.getString(KEY_SELECTED_CITY_ID, null)
            val matched = _cities.value.find { it.id == savedSelectedId } ?: _cities.value.first()
            _selectedCity.value = matched

            if (_backgroundAlertsEnabled.value || _morningFrostAlertEnabled.value) {
                WeatherAlertScheduler.sync(ctx, true)
            }
        }
        if (refresh) refreshActiveCity()
    }

    fun setDynamicAppIconEnabled(enabled: Boolean) {
        if (_dynamicAppIconEnabled.value != enabled) {
            _dynamicAppIconEnabled.value = enabled
            prefs?.edit()?.putBoolean(KEY_DYNAMIC_APP_ICON, enabled)?.apply()
            val cur = _selectedCity.value
            syncDynamicAppIcon(cur.condition, cur.isDay)
            notifyListeners()
        }
    }

    fun setBackgroundAlertsEnabled(enabled: Boolean, context: Context? = appContext) {
        val ctx = context?.applicationContext ?: appContext
        if (appContext == null && ctx != null) appContext = ctx
        if (_backgroundAlertsEnabled.value != enabled) {
            _backgroundAlertsEnabled.value = enabled
            prefs?.edit()?.putBoolean(KEY_BACKGROUND_ALERTS, enabled)?.apply()
            notifyListeners()
        }
        if (ctx != null) {
            WeatherAlertScheduler.sync(ctx, enabled || _morningFrostAlertEnabled.value)
        }
    }

    fun setWidgetOpacityPercent(percent: Int) {
        val safe = if (percent in WIDGET_OPACITY_OPTIONS) percent else 100
        if (_widgetOpacityPercent.value != safe) {
            _widgetOpacityPercent.value = safe
            prefs?.edit()?.putInt(KEY_WIDGET_OPACITY, safe)?.apply()
            syncHomeWidgets()
            notifyListeners()
        }
    }

    fun setMorningFrostAlertEnabled(enabled: Boolean, context: Context? = appContext) {
        val ctx = context?.applicationContext ?: appContext
        if (appContext == null && ctx != null) appContext = ctx
        if (_morningFrostAlertEnabled.value != enabled) {
            _morningFrostAlertEnabled.value = enabled
            prefs?.edit()?.putBoolean(KEY_MORNING_FROST_ALERT, enabled)?.apply()
            notifyListeners()
        }
        if (ctx != null) {
            WeatherAlertScheduler.sync(ctx, _backgroundAlertsEnabled.value || enabled)
        }
    }

    fun setMorningFrostAlertHour(hour: Int) {
        val safe = if (hour in MORNING_FROST_HOUR_OPTIONS) hour else 6
        if (_morningFrostAlertHour.value != safe) {
            _morningFrostAlertHour.value = safe
            prefs?.edit()?.putInt(KEY_MORNING_FROST_HOUR, safe)?.apply()
            notifyListeners()
        }
    }

    fun setAutoHighwayHudEnabled(enabled: Boolean) {
        if (_autoHighwayHudEnabled.value != enabled) {
            _autoHighwayHudEnabled.value = enabled
            prefs?.edit()?.putBoolean(KEY_AUTO_HIGHWAY_HUD, enabled)?.apply()
            if (!enabled) {
                autoSwitchedToHighwayHud = false
                lowSpeedSinceMs = 0L
            }
            notifyListeners()
        }
    }

    fun setAutoHighwaySpeedKmh(speedKmh: Int) {
        val safe = if (speedKmh in AUTO_HIGHWAY_SPEED_OPTIONS) speedKmh else 90
        if (_autoHighwaySpeedKmh.value != safe) {
            _autoHighwaySpeedKmh.value = safe
            prefs?.edit()?.putInt(KEY_AUTO_HIGHWAY_SPEED_KMH, safe)?.apply()
            notifyListeners()
        }
    }

    fun setAutoHighwayNightEnabled(enabled: Boolean) {
        if (_autoHighwayNightEnabled.value != enabled) {
            _autoHighwayNightEnabled.value = enabled
            prefs?.edit()?.putBoolean(KEY_AUTO_HIGHWAY_NIGHT, enabled)?.apply()
            notifyListeners()
        }
    }

    private fun evaluateAutoHighwayHud(speedKmh: Float?, nowMs: Long) {
        if (!_autoHighwayHudEnabled.value) return
        if (nowMs < manualHudOverrideUntilMs) return

        val threshold = _autoHighwaySpeedKmh.value.toFloat()
        val exitThreshold = (threshold - 20f).coerceAtLeast(35f)
        val isNightActive = _autoHighwayNightEnabled.value && !_selectedCity.value.isDay
        val curSpeed = speedKmh?.takeIf { it.isFinite() && it >= 0f } ?: 0f

        val shouldActivate = curSpeed >= threshold || (isNightActive && curSpeed >= 15f)
        val currentMode = _canvasMode.value

        if (shouldActivate) {
            lowSpeedSinceMs = 0L
            if (currentMode == CarCanvasMode.ONE_UI_DASHBOARD) {
                autoSwitchedToHighwayHud = true
                setCanvasModeInternal(CarCanvasMode.HIGHWAY_HUD, triggerRefresh = false, fromAuto = true)
            }
        } else if (autoSwitchedToHighwayHud && currentMode == CarCanvasMode.HIGHWAY_HUD) {
            val belowExit = curSpeed < exitThreshold && !isNightActive
            if (belowExit) {
                if (lowSpeedSinceMs == 0L) {
                    lowSpeedSinceMs = nowMs
                } else if (nowMs - lowSpeedSinceMs >= 15_000L) {
                    autoSwitchedToHighwayHud = false
                    lowSpeedSinceMs = 0L
                    setCanvasModeInternal(CarCanvasMode.ONE_UI_DASHBOARD, triggerRefresh = false, fromAuto = true)
                }
            } else {
                lowSpeedSinceMs = 0L
            }
        }
    }

    fun toggleRadarPlayback() {
        _radarIsPlaying.value = !_radarIsPlaying.value
        notifyListeners()
    }

    fun setRadarPlaying(playing: Boolean) {
        if (_radarIsPlaying.value != playing) {
            _radarIsPlaying.value = playing
            notifyListeners()
        }
    }

    fun getEffectiveRadarBearingDeg(): Float? {
        val live = _vehicleBearingDeg.value
        return if (live != null && live.isFinite()) live else null
    }

    fun setInDriveVoiceAlertsEnabled(enabled: Boolean) {
        if (_inDriveVoiceAlertsEnabled.value != enabled) {
            _inDriveVoiceAlertsEnabled.value = enabled
            prefs?.edit()?.putBoolean(KEY_IN_DRIVE_VOICE_ALERTS, enabled)?.apply()
            notifyListeners()
        }
    }

    fun setVoiceAlertRainStormEnabled(enabled: Boolean) {
        if (_voiceAlertRainStormEnabled.value != enabled) {
            _voiceAlertRainStormEnabled.value = enabled
            prefs?.edit()?.putBoolean(KEY_VOICE_ALERT_RAIN_STORM, enabled)?.apply()
            notifyListeners()
        }
    }

    fun setVoiceAlertRoadWindEnabled(enabled: Boolean) {
        if (_voiceAlertRoadWindEnabled.value != enabled) {
            _voiceAlertRoadWindEnabled.value = enabled
            prefs?.edit()?.putBoolean(KEY_VOICE_ALERT_ROAD_WIND, enabled)?.apply()
            notifyListeners()
        }
    }

    fun setVoiceAlertBiometSmogEnabled(enabled: Boolean) {
        if (_voiceAlertBiometSmogEnabled.value != enabled) {
            _voiceAlertBiometSmogEnabled.value = enabled
            prefs?.edit()?.putBoolean(KEY_VOICE_ALERT_BIOMET_SMOG, enabled)?.apply()
            notifyListeners()
        }
    }

    fun buildTestVoiceAlertText(city: WeatherCityData, units: UnitSystem): String {
        if (!city.hasLiveData) return AppStrings.noLiveForecast(city.name)
        val biomet = AppStrings.computeDriverBiometAdvice(city, units)
        val storm = AppStrings.computeStormHailAdvice(city)
        if (storm != null) return storm.spokenText
        if (biomet.level >= 2 && biomet.spokenText.isNotEmpty()) return biomet.spokenText
        val tempTxt = WeatherFormatters.formatTemp(city.tempC, units)
        val roadTxt = AppStrings.roadCondition(city.roadCondition)
        return AppStrings.tr(
            "Auto Weather voice alert test for ${city.name}. $tempTxt, $roadTxt road, ${biomet.statusLabel} biomet. Drive safely.",
            "Test alertów głosowych dla ${city.name}. Temperatura $tempTxt, nawierzchnia $roadTxt, biomet ${biomet.statusLabel.lowercase(Locale.getDefault())}. Szerokiej drogi.",
        )
    }

    fun setDynamicCieloColorsEnabled(enabled: Boolean) {
        if (_dynamicCieloColorsEnabled.value != enabled) {
            _dynamicCieloColorsEnabled.value = enabled
            prefs?.edit()?.putBoolean(KEY_CIELO_DYNAMIC_COLORS, enabled)?.apply()
            notifyListeners()
        }
    }

    fun postInDriveAlert(alert: InDriveSafetyAlert) {
        _activeInDriveAlert.value = alert
        notifyListeners()
    }

    fun clearInDriveAlert(alertId: String? = null) {
        val current = _activeInDriveAlert.value ?: return
        if (alertId == null || current.id == alertId) {
            _activeInDriveAlert.value = null
            notifyListeners()
        }
    }

    /**
     * Evaluates live conditions for safe, driver-critical in-drive alerts (IMGW warning, near-0°C
     * black-ice/slippery road, incoming rain in 5–20 min, dense fog, strong crosswinds >= 55 km/h,
     * storm/hail CAPE, severe smog, sun glare, or unfavorable driver biomet/fatigue).
     * Rate-limited per hazard key (25 min cooldown) and filtered by user voice alert categories.
     */
    fun evaluateInDriveSafetyAlert(city: WeatherCityData, units: UnitSystem): InDriveSafetyAlert? {
        val now = System.currentTimeMillis()
        if (!city.isFreshForAlerts(now)) return null
        val allowRainStorm = _voiceAlertRainStormEnabled.value
        val allowRoadWind = _voiceAlertRoadWindEnabled.value
        val allowBiometSmog = _voiceAlertBiometSmogEnabled.value

        fun canFire(key: String): Boolean {
            val prev = lastInDriveAlertByKey[key] ?: 0L
            return (now - prev) >= IN_DRIVE_ALERT_COOLDOWN_MS
        }

        fun markFired(key: String) {
            lastInDriveAlertByKey[key] = now
        }

        // 1. Active IMGW warning
        val topImgw = city.imgwWarnings.maxByOrNull { it.level }
        if (allowRainStorm && topImgw != null) {
            val key = "imgw:${city.id}:${topImgw.id.ifBlank { topImgw.event }}"
            if (canFire(key)) {
                markFired(key)
                val title = "IMGW ${topImgw.level}° · ${topImgw.event}"
                val detail = if (topImgw.validToShort.isNotBlank()) {
                    AppStrings.tr(
                        "${city.name} · valid until ${topImgw.validToShort}",
                        "${city.name} · ważne do ${topImgw.validToShort}",
                    )
                } else {
                    city.name
                }
                val spoken = AppStrings.tr(
                    "Weather warning level ${topImgw.level} for ${city.name}: ${topImgw.event}.",
                    "Uwaga, ostrzeżenie IMGW ${topImgw.level} stopnia dla ${city.name}: ${topImgw.event}.",
                )
                return InDriveSafetyAlert(key, topImgw.level.coerceIn(1, 3), title, detail, spoken, now)
            }
        }

        // 2. Freezing / black-ice risk
        val slickNearZero = city.tempC <= 1 && (
            city.roadCondition == "Icy" ||
                city.roadCondition == "Slushy" ||
                city.roadCondition == "Wet" ||
                city.roadCondition == "Damp" ||
                city.roadCondition == "Standing Water"
            )
        if (allowRoadWind && slickNearZero) {
            val key = "ice:${city.id}"
            if (canFire(key)) {
                markFired(key)
                val tempTxt = WeatherFormatters.formatTemp(city.tempC, units)
                val title = AppStrings.tr("Black Ice Risk · $tempTxt", "Ryzyko gołoledzi · $tempTxt")
                val detail = AppStrings.tr(
                    "${AppStrings.roadCondition(city.roadCondition)} road in ${city.name} — watch bridges & ramps",
                    "Nawierzchnia: ${AppStrings.roadCondition(city.roadCondition)} (${city.name}) — uwaga na mostach",
                )
                val spoken = AppStrings.tr(
                    "Caution, $tempTxt with ${AppStrings.roadCondition(city.roadCondition)} road in ${city.name}. Watch for black ice on bridges.",
                    "Uwaga, $tempTxt i nawierzchnia ${AppStrings.roadCondition(city.roadCondition)} w ${city.name}. Możliwa gołoledź na mostach.",
                )
                return InDriveSafetyAlert(key, 2, title, detail, spoken, now)
            }
        }

        // 3. Approaching rain in 5–20 min when currently dry/light
        if (allowRainStorm && city.rainRateMmH < 0.4) {
            val incomingSlot = city.nowcast60m.firstOrNull { slot ->
                slot.minuteOffset in 5..20 && (slot.mmPerHour >= 1.2 || slot.probability >= 70)
            }
            if (incomingSlot != null) {
                val key = "rain:${city.id}"
                if (canFire(key)) {
                    markFired(key)
                    val rateTxt = WeatherFormatters.formatRainRate(incomingSlot.mmPerHour, units)
                    val title = AppStrings.tr(
                        "Rain in ${incomingSlot.minuteOffset} min",
                        "Opady za ${incomingSlot.minuteOffset} min",
                    )
                    val detail = AppStrings.tr(
                        "${city.name} · up to $rateTxt approaching",
                        "${city.name} · nadciąga opad do $rateTxt",
                    )
                    val spoken = AppStrings.tr(
                        "Rain arriving in ${incomingSlot.minuteOffset} minutes near ${city.name}.",
                        "Uwaga, za ${incomingSlot.minuteOffset} minut spodziewane opady w okolicy ${city.name}.",
                    )
                    return InDriveSafetyAlert(key, 1, title, detail, spoken, now)
                }
            }
        }

        // 4. Dense fog / very low visibility (< 0.8 km)
        if (allowRoadWind && city.visibilityKm < 0.8) {
            val key = "fog:${city.id}"
            if (canFire(key)) {
                markFired(key)
                val visTxt = WeatherFormatters.formatDistance(city.visibilityKm, units)
                val title = AppStrings.tr("Dense Fog · $visTxt", "Gęsta mgła · $visTxt")
                val detail = AppStrings.tr(
                    "${city.name} · reduce speed and use fog lights",
                    "${city.name} · zwolnij i włącz światła przeciwmgłowe",
                )
                val spoken = AppStrings.tr(
                    "Caution, dense fog near ${city.name}, visibility $visTxt.",
                    "Uwaga, gęsta mgła w okolicy ${city.name}, widoczność $visTxt.",
                )
                return InDriveSafetyAlert(key, 2, title, detail, spoken, now)
            }
        }

        // 5. Strong crosswind gusts >= 55 km/h
        if (allowRoadWind && city.windGustKmh >= 55) {
            val key = "wind:${city.id}"
            if (canFire(key)) {
                markFired(key)
                val gustTxt = WeatherFormatters.formatSpeed(city.windGustKmh, units)
                val relWind = AppStrings.relativeWindInfo(city.windDirection, _vehicleBearingDeg.value)
                val sideHint = if (relWind != null && relWind.isRelativeToCar) " (${relWind.shortTag})" else ""
                val title = AppStrings.tr("Strong Crosswind · $gustTxt", "Silny wiatr boczny · $gustTxt")
                val detail = AppStrings.tr(
                    "${city.name}$sideHint · keep firm grip on bridges & open roads",
                    "${city.name}$sideHint · uwaga na mostach i otwartych odcinkach",
                )
                val spoken = AppStrings.tr(
                    "Caution, strong crosswind gusts up to $gustTxt near ${city.name}.",
                    "Uwaga, silne podmuchy wiatru bocznego do $gustTxt w okolicy ${city.name}.",
                )
                return InDriveSafetyAlert(key, 1, title, detail, spoken, now)
            }
        }

        // 1b. Severe storm & hail risk (CAPE / active storm / IMGW storm-hail)
        if (allowRainStorm) {
            val stormHail = AppStrings.computeStormHailAdvice(city)
            if (stormHail != null) {
                val key = "storm:${city.id}:${stormHail.level}"
                if (canFire(key)) {
                    markFired(key)
                    return InDriveSafetyAlert(
                        id = key,
                        severity = if (stormHail.level >= 2) 3 else 2,
                        title = stormHail.headline,
                        detail = "${city.name} · ${stormHail.detail}",
                        spokenText = stormHail.spokenText,
                        createdAtMs = now,
                    )
                }
            }
        }

        // 6. High smog / poor air quality (GIOŚ / AQI) -> recommend cabin recirculation
        val aq = city.airQuality
        val severeSmog = aq != null && (aq.level >= 3 || (aq.pm25 ?: 0.0) >= 50.0 || (aq.pm10 ?: 0.0) >= 80.0)
        if (allowBiometSmog && severeSmog && aq != null) {
            val key = "smog:${city.id}"
            if (canFire(key)) {
                markFired(key)
                val pmPart = aq.pm25?.let { "PM2.5 ${Math.round(it)} µg/m³" } ?: AppStrings.tr(aq.labelEn, aq.labelPl)
                val title = AppStrings.tr(
                    "Smog · Recirculate Air",
                    "Smog · Włącz obieg zamknięty",
                )
                val detail = AppStrings.tr(
                    "${city.name} · $pmPart — close outside cabin intake",
                    "${city.name} · $pmPart — zamknij dopływ powietrza z zewnątrz",
                )
                val spoken = AppStrings.tr(
                    "Poor air quality near ${city.name}. Switch cabin air to recirculation mode.",
                    "Uwaga, słaba jakość powietrza w okolicy ${city.name}. Włącz obieg zamknięty w kabinie.",
                )
                return InDriveSafetyAlert(key, 1, title, detail, spoken, now)
            }
        }

        // 7. Low sun glare directly ahead of vehicle GPS heading
        if (allowBiometSmog) {
            val sunGlare = AppStrings.computeSunGlareAdvice(city, _vehicleBearingDeg.value, now)
            if (sunGlare != null && sunGlare.isActiveGlare) {
                val key = "sunglare:${city.id}"
                if (canFire(key)) {
                    markFired(key)
                    return InDriveSafetyAlert(
                        id = key,
                        severity = 1,
                        title = sunGlare.shortTag,
                        detail = sunGlare.detail,
                        spokenText = sunGlare.spokenText,
                        createdAtMs = now,
                    )
                }
            }
        }

        // 8. Unfavorable Biomet / Driver Fatigue risk (sharp pressure drop, heat/mugginess)
        if (allowBiometSmog) {
            val biomet = AppStrings.computeDriverBiometAdvice(city, units)
            if (biomet.level >= 2 && biomet.spokenText.isNotEmpty()) {
                val key = "biomet:${city.id}"
                if (canFire(key)) {
                    markFired(key)
                    return InDriveSafetyAlert(
                        id = key,
                        severity = 1,
                        title = biomet.shortTag,
                        detail = "${city.name} · ${biomet.factorsText}",
                        spokenText = biomet.spokenText,
                        createdAtMs = now,
                    )
                }
            }
        }

        return null
    }

    private fun syncHomeWidgets() {
        val ctx = appContext ?: return
        AutoWeatherWidgetProvider.updateAllWidgets(ctx)
    }

    fun setPhoneActivityForeground(inForeground: Boolean, context: Context) {
        val ctx = context.applicationContext
        if (appContext == null) appContext = ctx
        isPhoneActivityForeground = inForeground
        if (!inForeground && !isCarSessionActive) {
            DynamicAppIconManager.applyPendingIfNeeded(ctx)
        }
    }

    fun setCarSessionActive(active: Boolean, context: Context) {
        val ctx = context.applicationContext
        if (appContext == null) appContext = ctx
        isCarSessionActive = active
        if (!active && !isPhoneActivityForeground) {
            DynamicAppIconManager.applyPendingIfNeeded(ctx)
        }
    }

    private fun syncDynamicAppIcon(condition: WeatherCondition, isDay: Boolean = true) {
        val ctx = appContext ?: return
        DynamicAppIconManager.syncForCondition(
            context = ctx,
            condition = condition,
            dynamicEnabled = _dynamicAppIconEnabled.value,
            applyImmediately = !isPhoneActivityForeground && !isCarSessionActive,
            isDay = isDay,
        )
    }

    fun startDrivingAutoGps(context: Context) {
        val ctx = context.applicationContext
        if (appContext == null) appContext = ctx
        LocationHelper.startDrivingLocationUpdates(
            context = ctx,
            minTimeMs = 30_000L,
            minDistanceM = 250f,
        ) { lat, lng, bearingDeg, speedKmh ->
            var headingChanged = false
            if (bearingDeg != null && bearingDeg.isFinite()) {
                val prev = _vehicleBearingDeg.value
                val diff = if (prev == null) 360f else abs(bearingDeg - prev)
                if (diff >= 8f) {
                    _vehicleBearingDeg.value = bearingDeg
                    headingChanged = true
                }
            }
            if (speedKmh != null && speedKmh.isFinite()) {
                _vehicleSpeedKmh.value = speedKmh
            }
            val now = System.currentTimeMillis()
            evaluateAutoHighwayHud(speedKmh, now)
            val mode = _canvasMode.value
            if (headingChanged &&
                (mode == CarCanvasMode.RAIN_RADAR ||
                    mode == CarCanvasMode.ONE_UI_DASHBOARD ||
                    mode == CarCanvasMode.HIGHWAY_HUD) &&
                (now - lastHeadingNotifyMs) >= 3_500L
            ) {
                lastHeadingNotifyMs = now
                notifyListeners()
            }
            handleDrivingLocationUpdate(ctx, lat, lng)
        }
    }

    fun stopDrivingAutoGps(context: Context) {
        LocationHelper.stopDrivingLocationUpdates(context.applicationContext)
    }

    private fun handleDrivingLocationUpdate(context: Context, lat: Double, lng: Double) {
        val active = _selectedCity.value
        if (!active.isCurrentLocation) return
        val now = System.currentTimeMillis()
        if (now - lastDrivingMoveRefreshMs < 60_000L) return
        val movedKm = haversineDistanceKm(active.lat, active.lng, lat, lng)
        if (movedKm < 3.0) return
        lastDrivingMoveRefreshMs = now
        refreshCurrentLocation(
            contextOverride = context,
            forceFresh = true,
            silent = true,
            knownCoords = lat to lng,
            selectAfterUpdate = true,
        )
    }

    private fun haversineDistanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val sinLat = kotlin.math.sin(dLat / 2.0)
        val sinLon = kotlin.math.sin(dLon / 2.0)
        val a = sinLat * sinLat +
            kotlin.math.cos(Math.toRadians(lat1)) * kotlin.math.cos(Math.toRadians(lat2)) * sinLon * sinLon
        return 2.0 * r * kotlin.math.atan2(kotlin.math.sqrt(a), kotlin.math.sqrt((1.0 - a).coerceAtLeast(0.0)))
    }

    fun setForceGpsOnStart(enabled: Boolean) {
        if (_forceGpsOnStart.value != enabled) {
            _forceGpsOnStart.value = enabled
            prefs?.edit()?.putBoolean(KEY_FORCE_GPS_ON_START, enabled)?.apply()
            notifyListeners()
        }
    }

    fun setGpsRefreshIntervalMin(minutes: Int) {
        val safeMinutes = if (minutes in GPS_REFRESH_INTERVAL_OPTIONS) minutes else 10
        if (_gpsRefreshIntervalMin.value != safeMinutes) {
            _gpsRefreshIntervalMin.value = safeMinutes
            prefs?.edit()?.putInt(KEY_GPS_REFRESH_INTERVAL_MIN, safeMinutes)?.apply()
            restartPeriodicGpsLoopIfActive()
            notifyListeners()
        }
    }

    /**
     * Triggers a forced fresh GPS refresh on app / Android Auto session start when enabled in Settings.
     * Debounced briefly so simultaneous phone + AA launches don't duplicate GPS requests.
     */
    fun triggerStartupGpsRefreshIfEnabled(context: Context, minGapMs: Long = 15_000L) {
        val ctx = context.applicationContext
        if (appContext == null) appContext = ctx
        if (!_forceGpsOnStart.value) return
        if (!LocationHelper.hasLocationPermission(ctx)) return
        val now = System.currentTimeMillis()
        if (now - lastAutoStartGpsMs < minGapMs) return
        lastAutoStartGpsMs = now
        lastCarViewSwitchRefreshMs = now
        refreshCurrentLocation(
            contextOverride = ctx,
            forceFresh = true,
            silent = true,
        )
    }

    /**
     * Keeps periodic GPS auto-refresh active while either the phone UI or Android Auto session is started.
     */
    fun registerAutoRefreshClient(context: Context) {
        val ctx = context.applicationContext
        if (appContext == null) appContext = ctx
        activeAutoRefreshClients.incrementAndGet()
        restartPeriodicGpsLoopIfActive()
    }

    fun unregisterAutoRefreshClient() {
        val remaining = activeAutoRefreshClients.decrementAndGet()
        if (remaining <= 0) {
            activeAutoRefreshClients.set(0)
            periodicGpsJob?.cancel()
            periodicGpsJob = null
        }
    }

    private fun restartPeriodicGpsLoopIfActive() {
        periodicGpsJob?.cancel()
        periodicGpsJob = null
        val intervalMin = _gpsRefreshIntervalMin.value
        if (activeAutoRefreshClients.get() <= 0 || intervalMin <= 0) return
        val intervalMs = intervalMin * 60_000L
        periodicGpsJob = scope.launch {
            while (isActive && activeAutoRefreshClients.get() > 0 && _gpsRefreshIntervalMin.value > 0) {
                delay(intervalMs)
                if (!isActive || activeAutoRefreshClients.get() <= 0) break
                val ctx = appContext ?: continue
                if (LocationHelper.hasLocationPermission(ctx)) {
                    refreshCurrentLocation(
                        contextOverride = ctx,
                        forceFresh = true,
                        silent = true,
                        selectAfterUpdate = _selectedCity.value.isCurrentLocation,
                    )
                }
            }
        }
    }

    fun getEffectiveOpenWeatherApiKey(): String {
        val custom = _customOpenWeatherApiKey.value.trim()
        return if (custom.isNotEmpty()) custom else BuildConfig.OPENWEATHER_API_KEY.trim()
    }

    fun hasBuildConfigOpenWeatherKey(): Boolean = BuildConfig.OPENWEATHER_API_KEY.isNotBlank()

    fun isOpenWeatherKeyConfigured(): Boolean = getEffectiveOpenWeatherApiKey().isNotBlank()

    fun setOpenWeatherApiKey(rawKey: String) {
        val cleaned = rawKey.trim()
        _customOpenWeatherApiKey.value = cleaned
        prefs?.edit()?.putString(KEY_OPENWEATHER_API_KEY, cleaned)?.apply()
        _statusMessage.value = null
        notifyListeners()
        if (_provider.value == WeatherProvider.OPEN_WEATHER_MAP) {
            refreshActiveCity()
            refreshRadarIfNeeded(lastRadarDarkMode, force = true)
        }
    }

    fun getEffectiveGoogleWeatherApiKey(): String {
        val custom = _customGoogleWeatherApiKey.value.trim()
        return if (custom.isNotEmpty()) custom else BuildConfig.GOOGLE_MAPS_API_KEY.trim()
    }

    fun hasBuildConfigGoogleWeatherKey(): Boolean = BuildConfig.GOOGLE_MAPS_API_KEY.isNotBlank()

    fun isGoogleWeatherKeyConfigured(): Boolean = getEffectiveGoogleWeatherApiKey().isNotBlank()

    fun setGoogleWeatherApiKey(rawKey: String) {
        val cleaned = rawKey.trim()
        _customGoogleWeatherApiKey.value = cleaned
        prefs?.edit()?.putString(KEY_GOOGLE_WEATHER_API_KEY, cleaned)?.apply()
        _statusMessage.value = null
        notifyListeners()
        if (_provider.value == WeatherProvider.GOOGLE_WEATHER) {
            refreshActiveCity()
            refreshRadarIfNeeded(lastRadarDarkMode, force = true)
        }
    }

    fun getEffectiveGeminiApiKey(): String {
        val custom = _customGeminiApiKey.value.trim()
        return if (custom.isNotEmpty()) custom else BuildConfig.GEMINI_API_KEY.trim()
    }

    fun hasBuildConfigGeminiKey(): Boolean = BuildConfig.GEMINI_API_KEY.isNotBlank()

    fun setGeminiApiKey(rawKey: String) {
        val cleaned = rawKey.trim()
        _customGeminiApiKey.value = cleaned
        prefs?.edit()?.putString(KEY_GEMINI_API_KEY, cleaned)?.apply()
        notifyListeners()
    }

    fun hasLocationPermission(context: Context? = appContext): Boolean {
        val ctx = context ?: return false
        return LocationHelper.hasLocationPermission(ctx)
    }

    fun addChangeListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun removeChangeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    fun addCarInteractionListener(listener: (fromHostWake: Boolean) -> Unit) {
        carInteractionListeners.add(listener)
    }

    fun removeCarInteractionListener(listener: (fromHostWake: Boolean) -> Unit) {
        carInteractionListeners.remove(listener)
    }

    fun notifyCarUserInteraction(fromHostWake: Boolean = false) {
        carInteractionListeners.forEach { listener ->
            try {
                listener.invoke(fromHostWake)
            } catch (_: Throwable) {
                // Keep interaction listeners isolated
            }
        }
    }

    private fun notifyListeners() {
        listeners.forEach { listener ->
            try {
                listener.invoke()
            } catch (_: Throwable) {
                // Keep remaining listeners isolated from transient UI/surface errors
            }
        }
    }

    fun getCities(): List<WeatherCityData> = _cities.value

    private fun clearRadarIfMismatched(city: WeatherCityData) {
        val cur = _radarBundle.value ?: return
        val sameCity = cur.cityId == city.id &&
            abs(cur.lat - city.lat) < 0.015 &&
            abs(cur.lng - city.lng) < 0.02
        if (!sameCity) {
            _radarBundle.value = null
        }
    }

    fun selectCity(cityId: String) {
        _cities.value.find { it.id == cityId }?.let {
            _selectedCity.value = it
            prefs?.edit()?.putString(KEY_SELECTED_CITY_ID, it.id)?.apply()
            if (_selectedDayIndex.value >= it.daily.size) {
                _selectedDayIndex.value = 0
            }
            clearRadarIfMismatched(it)
            syncDynamicAppIcon(it.condition, it.isDay)
            syncHomeWidgets()
            notifyListeners()
            refreshActiveCity()
            refreshRadarIfNeeded(lastRadarDarkMode, force = true)
        }
    }

    /**
     * Cycles to the next saved location (used by tapping the Hero tile in Android Auto).
     */
    fun cycleSavedCity(delta: Int = 1): WeatherCityData? {
        val list = _cities.value
        if (list.size <= 1) return null
        val curIdx = list.indexOfFirst { it.id == _selectedCity.value.id }.coerceAtLeast(0)
        val nextIdx = ((curIdx + delta) % list.size + list.size) % list.size
        val nextCity = list[nextIdx]
        selectCity(nextCity.id)
        return nextCity
    }

    fun searchPlacesAsync(query: String, onResults: (List<PlaceSearchResult>) -> Unit) {
        val activeProvider = _provider.value
        scope.launch {
            val results = runCatching {
                LiveWeatherApiClient.searchPlaces(
                    query = query,
                    provider = activeProvider,
                    owmApiKey = getEffectiveOpenWeatherApiKey(),
                )
            }.getOrDefault(emptyList())
            onResults(results)
        }
    }

    fun addAndSavePlace(place: PlaceSearchResult, selectImmediately: Boolean = true): WeatherCityData {
        val existing = _cities.value.find {
            !it.isCurrentLocation &&
                it.name.equals(place.name, ignoreCase = true) &&
                kotlin.math.abs(it.lat - place.lat) < 0.08 &&
                kotlin.math.abs(it.lng - place.lng) < 0.08
        }
        if (existing != null) {
            if (selectImmediately) {
                selectCity(existing.id)
            }
            return existing
        }

        val slug = place.name.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .ifEmpty { "place" }
        val uniqueId = "$slug-${System.currentTimeMillis() % 100000}"
        val regionText = listOf(place.region, place.country)
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(", ")
            .ifBlank { AppStrings.tr("Saved Place", "Zapisane miejsce") }
        val newCity = buildPlaceholderCity(
            id = uniqueId,
            name = place.name,
            region = regionText,
            routeCorridor = String.format(
                Locale.US,
                "%s · %.2f°, %.2f°",
                AppStrings.tr("Saved Place", "Zapisane miejsce"),
                place.lat,
                place.lng,
            ),
            lat = place.lat,
            lng = place.lng,
            isCurrentLocation = false,
        )

        val currentGps = _cities.value.find { it.isCurrentLocation }
        val rest = _cities.value.filterNot { it.isCurrentLocation }
        val updated = if (currentGps != null) {
            listOf(currentGps, newCity) + rest
        } else {
            listOf(newCity) + rest
        }
        _cities.value = updated
        persistSavedPlaces(updated)

        if (selectImmediately) {
            _selectedCity.value = newCity
            prefs?.edit()?.putString(KEY_SELECTED_CITY_ID, newCity.id)?.apply()
            notifyListeners()
            refreshActiveCity()
            refreshRadarIfNeeded(lastRadarDarkMode, force = true)
        } else {
            notifyListeners()
            refreshCityById(newCity.id)
        }
        return newCity
    }

    fun removePlace(cityId: String) {
        val current = _cities.value
        if (current.size <= 1) return
        val next = current.filterNot { it.id == cityId }
        if (next.isEmpty()) return
        _cities.value = next
        persistSavedPlaces(next)
        if (_selectedCity.value.id == cityId) {
            _selectedCity.value = next.first()
            prefs?.edit()?.putString(KEY_SELECTED_CITY_ID, next.first().id)?.apply()
            refreshActiveCity()
            refreshRadarIfNeeded(lastRadarDarkMode, force = true)
        }
        notifyListeners()
    }

    fun movePlaceToTop(cityId: String) {
        val target = _cities.value.find { it.id == cityId } ?: return
        if (target.isCurrentLocation) return
        val currentGps = _cities.value.find { it.isCurrentLocation }
        val others = _cities.value.filterNot { it.id == cityId || it.isCurrentLocation }
        val next = if (currentGps != null) {
            listOf(currentGps, target) + others
        } else {
            listOf(target) + others
        }
        _cities.value = next
        persistSavedPlaces(next)
        notifyListeners()
    }

    fun refreshCurrentLocation(
        contextOverride: Context? = null,
        forceFresh: Boolean = false,
        silent: Boolean = false,
        knownCoords: Pair<Double, Double>? = null,
        selectAfterUpdate: Boolean = true,
        onComplete: ((Boolean, String) -> Unit)? = null,
    ) {
        val ctx = contextOverride?.applicationContext ?: appContext
        if (ctx == null) {
            onComplete?.invoke(false, AppStrings.tr("App context unavailable.", "Brak dostępu do aplikacji."))
            return
        }
        if (appContext == null) {
            appContext = ctx
        }
        if (knownCoords == null && !LocationHelper.hasLocationPermission(ctx)) {
            val msg = AppStrings.tr(
                "Grant location permission in Auto Weather on your phone.",
                "Nadaj uprawnienia lokalizacji w aplikacji Auto Weather na telefonie.",
            )
            if (!silent) {
                _statusMessage.value = msg
                notifyListeners()
            }
            onComplete?.invoke(false, msg)
            return
        }
        if (_isLocating.value) return

        val activeProvider = _provider.value
        scope.launch {
            _isLocating.value = true
            lastCarViewSwitchRefreshMs = System.currentTimeMillis()
            if (!silent) {
                _statusMessage.value = null
            }
            notifyListeners()
            var finalSuccess = false
            var finalMessage = ""
            try {
                val fetchResult = if (knownCoords != null) {
                    LocationFetchResult.Success(knownCoords.first, knownCoords.second)
                } else {
                    LocationHelper.fetchCurrentLocation(ctx, forceFresh = forceFresh)
                }
                when (fetchResult) {
                    is LocationFetchResult.PermissionMissing -> {
                        finalMessage = AppStrings.tr(
                            "Grant location permission in Auto Weather on your phone.",
                            "Nadaj uprawnienia lokalizacji w aplikacji Auto Weather na telefonie.",
                        )
                        if (!silent) _statusMessage.value = finalMessage
                    }
                    is LocationFetchResult.LocationDisabled -> {
                        finalMessage = AppStrings.tr(
                            "Location is turned off on your phone. Enable GPS in Settings.",
                            "Lokalizacja na telefonie jest wyłączona. Włącz GPS w Ustawieniach.",
                        )
                        if (!silent) _statusMessage.value = finalMessage
                    }
                    is LocationFetchResult.NoFixAvailable -> {
                        finalMessage = AppStrings.tr(
                            "No GPS fix yet. Check signal or set a mock location in the emulator.",
                            "Brak sygnału GPS. Sprawdź zasięg lub ustaw lokalizację w emulatorze.",
                        )
                        if (!silent) _statusMessage.value = finalMessage
                    }
                    is LocationFetchResult.Success -> {
                        val lat = fetchResult.lat
                        val lng = fetchResult.lng
                        val resolved = runCatching {
                            LiveWeatherApiClient.reverseGeocode(
                                lat = lat,
                                lng = lng,
                                provider = activeProvider,
                                owmApiKey = getEffectiveOpenWeatherApiKey(),
                            )
                        }.getOrElse {
                            PlaceSearchResult(
                                name = AppStrings.tr("Current Location", "Bieżąca lokalizacja"),
                                region = String.format(Locale.US, "%.2f°, %.2f°", lat, lng),
                                country = "",
                                lat = lat,
                                lng = lng,
                                placeType = AppStrings.tr("Current Location", "Bieżąca lokalizacja"),
                            )
                        }
                        val regionText = AppStrings.cleanRegionName(
                            resolved.region.ifBlank { AppStrings.tr("GPS Location", "Lokalizacja GPS") }
                        )
                        val prevGps = _cities.value.find { it.id == CURRENT_LOCATION_ID || it.isCurrentLocation }
                        val movedFar = prevGps == null || haversineDistanceKm(prevGps.lat, prevGps.lng, lat, lng) >= 3.0
                        val baseGps = if (!movedFar && prevGps != null) {
                            prevGps.copy(
                                id = CURRENT_LOCATION_ID,
                                name = resolved.name,
                                region = regionText,
                                routeCorridor = String.format(Locale.US, "GPS · %.2f°, %.2f°", lat, lng),
                                lat = lat,
                                lng = lng,
                                isCurrentLocation = true,
                            )
                        } else {
                            buildPlaceholderCity(
                                id = CURRENT_LOCATION_ID,
                                name = resolved.name,
                                region = regionText,
                                routeCorridor = String.format(
                                    Locale.US,
                                    "GPS · %.2f°, %.2f°",
                                    lat,
                                    lng,
                                ),
                                lat = lat,
                                lng = lng,
                                isCurrentLocation = true,
                            )
                        }

                        val others = _cities.value.filterNot { it.id == CURRENT_LOCATION_ID || it.isCurrentLocation }
                        val withGps = listOf(baseGps) + others
                        _cities.value = withGps
                        persistSavedPlaces(withGps)

                        val shouldSelect = selectAfterUpdate || _selectedCity.value.isCurrentLocation
                        if (shouldSelect) {
                            _selectedCity.value = baseGps
                            prefs?.edit()?.putString(KEY_SELECTED_CITY_ID, CURRENT_LOCATION_ID)?.apply()
                            clearRadarIfMismatched(baseGps)
                            refreshActiveCity()
                            refreshRadarIfNeeded(lastRadarDarkMode, force = true)
                        } else {
                            refreshCityById(CURRENT_LOCATION_ID)
                        }
                        finalSuccess = true
                        finalMessage = AppStrings.tr(
                            "Current location: ${resolved.name}",
                            "Bieżąca lokalizacja: ${resolved.name}",
                        )
                    }
                }
            } catch (e: Throwable) {
                finalMessage = e.message ?: AppStrings.tr(
                    "Unable to check current GPS location.",
                    "Nie udało się sprawdzić bieżącej lokalizacji GPS.",
                )
                if (!silent) _statusMessage.value = finalMessage
            } finally {
                _isLocating.value = false
                notifyListeners()
                onComplete?.invoke(finalSuccess, finalMessage)
            }
        }
    }

    private fun refreshCityById(cityId: String) {
        val target = _cities.value.find { it.id == cityId } ?: return
        val activeProvider = _provider.value
        scope.launch {
            runCatching {
                val updated = LiveWeatherApiClient.fetchCityWeather(
                    baseCity = target,
                    provider = activeProvider,
                    owmApiKey = getEffectiveOpenWeatherApiKey(),
                    googleWeatherApiKey = getEffectiveGoogleWeatherApiKey(),
                )
                _cities.value = _cities.value.map { existing ->
                    val sameCoord = abs(existing.lat - updated.lat) < 0.02 && abs(existing.lng - updated.lng) < 0.025
                    if (existing.id == updated.id && sameCoord) updated else existing
                }
                val ctx = appContext
                if (ctx != null) {
                    WeatherSnapshotCache.saveCitySnapshot(ctx, updated)
                }
                val currentSel = _selectedCity.value
                val sameSelected = currentSel.id == updated.id &&
                    abs(currentSel.lat - updated.lat) < 0.02 &&
                    abs(currentSel.lng - updated.lng) < 0.025
                if (sameSelected) {
                    _selectedCity.value = updated
                    syncDynamicAppIcon(updated.condition, updated.isDay)
                    syncHomeWidgets()
                }
                notifyListeners()
            }
        }
    }

    private fun persistSavedPlaces(list: List<WeatherCityData>) {
        val sp = prefs ?: return
        runCatching {
            val arr = JSONArray()
            list.forEach { city ->
                arr.put(
                    JSONObject().apply {
                        put("id", city.id)
                        put("name", city.name)
                        put("region", city.region)
                        put("routeCorridor", city.routeCorridor)
                        put("lat", city.lat)
                        put("lng", city.lng)
                        put("isCurrentLocation", city.isCurrentLocation)
                    }
                )
            }
            sp.edit().putString(KEY_SAVED_PLACES, arr.toString()).apply()
        }
    }

    private fun restoreSavedPlaces(sp: SharedPreferences) {
        val raw = sp.getString(KEY_SAVED_PLACES, null) ?: return
        runCatching {
            val arr = JSONArray(raw)
            if (arr.length() == 0) return
            val defaultById = _cities.value.associateBy { it.id }
            val restored = mutableListOf<WeatherCityData>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "").trim()
                val name = obj.optString("name", "").trim()
                if (id.isEmpty() || name.isEmpty()) continue
                val region = obj.optString("region", "Saved Place")
                val corridor = obj.optString("routeCorridor", "Saved Place")
                val lat = obj.optDouble("lat", Double.NaN)
                val lng = obj.optDouble("lng", Double.NaN)
                val isGps = obj.optBoolean("isCurrentLocation", id == CURRENT_LOCATION_ID)
                if (!lat.isFinite() || !lng.isFinite()) continue

                val seed = defaultById[id]
                restored.add(
                    seed?.copy(
                        name = name,
                        region = region,
                        routeCorridor = corridor,
                        lat = lat,
                        lng = lng,
                        isCurrentLocation = isGps,
                    ) ?: buildPlaceholderCity(
                        id = id,
                        name = name,
                        region = region,
                        routeCorridor = corridor,
                        lat = lat,
                        lng = lng,
                        isCurrentLocation = isGps,
                    )
                )
            }
            if (restored.isNotEmpty()) {
                _cities.value = restored
            }
        }
    }

    private fun buildPlaceholderCity(
        id: String,
        name: String,
        region: String,
        routeCorridor: String,
        lat: Double,
        lng: Double,
        isCurrentLocation: Boolean,
    ): WeatherCityData {
        val template = _cities.value.first().withoutWeather()
        return template.copy(
            id = id,
            name = name,
            region = region,
            routeCorridor = routeCorridor,
            lat = lat,
            lng = lng,
            conditionLabel = AppStrings.tr("Loading…", "Ładowanie…"),
            rainSummaryHeadline = AppStrings.tr("Fetching live weather…", "Pobieranie prognozy na żywo…"),
            rainSummarySubtext = AppStrings.tr("Loading forecast for $name.", "Ładowanie prognozy dla: $name."),
            nowcast60m = buildNowcast(
                rates = List(12) { 0.0 },
                probs = List(12) { 0 },
            ),
            daily = template.daily.map { d ->
                d.copy(
                    rainChance = 0,
                    rainTotalMm = 0.0,
                    rainWindow = AppStrings.tr("Loading…", "Ładowanie…"),
                    dayRainSlots = null,
                    dayTempSlots = null,
                )
            },
            dataSourceLabel = AppStrings.tr("Loading", "Ładowanie"),
            isCurrentLocation = isCurrentLocation,
        )
    }

    val SELECTABLE_PROVIDERS: List<WeatherProvider> = listOf(
        WeatherProvider.OPEN_METEO,
        WeatherProvider.OPEN_WEATHER_MAP,
        WeatherProvider.GOOGLE_WEATHER,
    )

    fun setProvider(newProvider: WeatherProvider) {
        val target = if (newProvider in SELECTABLE_PROVIDERS) newProvider else WeatherProvider.OPEN_METEO
        if (_provider.value != target) {
            _provider.value = target
            prefs?.edit()?.putString(KEY_PROVIDER, target.name)?.apply()
            _statusMessage.value = null
            notifyListeners()
        }
        refreshActiveCity()
        refreshRadarIfNeeded(lastRadarDarkMode, force = true)
    }

    fun toggleProvider() {
        val entries = SELECTABLE_PROVIDERS
        val idx = entries.indexOf(_provider.value)
        val nextIdx = if (idx < 0) 0 else (idx + 1) % entries.size
        setProvider(entries[nextIdx])
    }

    fun refreshActiveCity() {
        val targetCity = _selectedCity.value
        val activeProvider = _provider.value
        val seq = activeCityFetchSeq.incrementAndGet()
        lastCarViewSwitchRefreshMs = System.currentTimeMillis()
        activeCityRefreshJob?.cancel()
        activeCityRefreshJob = scope.launch {
            _isRefreshing.value = true
            _statusMessage.value = null
            if (!targetCity.hasLiveData) notifyListeners()
            try {
                val updated = LiveWeatherApiClient.fetchCityWeather(
                    baseCity = targetCity,
                    provider = activeProvider,
                    owmApiKey = getEffectiveOpenWeatherApiKey(),
                    googleWeatherApiKey = getEffectiveGoogleWeatherApiKey(),
                )
                if (seq != activeCityFetchSeq.get()) return@launch
                val updatedList = _cities.value.map { existing ->
                    val sameCoord = abs(existing.lat - updated.lat) < 0.02 && abs(existing.lng - updated.lng) < 0.025
                    if (existing.id == updated.id && sameCoord) updated else existing
                }
                _cities.value = updatedList
                val ctx = appContext
                if (ctx != null) {
                    WeatherSnapshotCache.saveCitySnapshot(ctx, updated)
                }
                val currentSel = _selectedCity.value
                val sameSelected = currentSel.id == updated.id &&
                    abs(currentSel.lat - updated.lat) < 0.02 &&
                    abs(currentSel.lng - updated.lng) < 0.025
                if (sameSelected) {
                    _selectedCity.value = updated
                    syncDynamicAppIcon(updated.condition, updated.isDay)
                    syncHomeWidgets()
                }
                notifyListeners()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (seq != activeCityFetchSeq.get()) return@launch
                _statusMessage.value = e.message ?: AppStrings.tr(
                    "Unable to fetch live weather from ${activeProvider.shortLabel}.",
                    "Nie udało się pobrać pogody z ${activeProvider.shortLabel}.",
                )
                notifyListeners()
            } finally {
                if (seq == activeCityFetchSeq.get()) {
                    _isRefreshing.value = false
                    notifyListeners()
                }
            }
        }
    }

    /**
     * Synchronous suspend fetch for the active city used by the Home Screen Widget
     * and the background WorkManager IMGW/rain alert worker.
     */
    suspend fun refreshActiveCitySync(context: Context): WeatherCityData? {
        val ctx = context.applicationContext
        if (appContext == null) appContext = ctx
        val targetCity = _selectedCity.value
        val activeProvider = _provider.value
        return try {
            val updated = LiveWeatherApiClient.fetchCityWeather(
                baseCity = targetCity,
                provider = activeProvider,
                owmApiKey = getEffectiveOpenWeatherApiKey(),
                googleWeatherApiKey = getEffectiveGoogleWeatherApiKey(),
            )
            _cities.value = _cities.value.map { existing ->
                val sameCoord = abs(existing.lat - updated.lat) < 0.02 && abs(existing.lng - updated.lng) < 0.025
                if (existing.id == updated.id && sameCoord) updated else existing
            }
            WeatherSnapshotCache.saveCitySnapshot(ctx, updated)
            val currentSel = _selectedCity.value
            val sameSelected = currentSel.id == updated.id &&
                abs(currentSel.lat - updated.lat) < 0.02 &&
                abs(currentSel.lng - updated.lng) < 0.025
            if (sameSelected) {
                _selectedCity.value = updated
                syncDynamicAppIcon(updated.condition, updated.isDay)
                syncHomeWidgets()
            }
            notifyListeners()
            updated
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Refreshes live GPS coordinates (when location permission is granted), reverse-geocodes
     * the current town name, and fetches live weather right before speaking a voice briefing
     * or TTS alert so the spoken message always reflects the driver's actual current location.
     * Bounded by tight timeouts so voice playback never hangs offline or indoors.
     */
    suspend fun refreshLocationAndWeatherForVoiceSync(context: Context): WeatherCityData {
        val ctx = context.applicationContext
        if (appContext == null) appContext = ctx

        if (LocationHelper.hasLocationPermission(ctx)) {
            val activeProvider = _provider.value
            val fetchResult = runCatching {
                withTimeoutOrNull(4_500L) {
                    LocationHelper.fetchCurrentLocation(ctx, forceFresh = true)
                }
            }.getOrNull()

            if (fetchResult is LocationFetchResult.Success) {
                val lat = fetchResult.lat
                val lng = fetchResult.lng
                val prevGps = _cities.value.find { it.id == CURRENT_LOCATION_ID || it.isCurrentLocation }
                val resolved = runCatching {
                    withTimeoutOrNull(2_800L) {
                        LiveWeatherApiClient.reverseGeocode(
                            lat = lat,
                            lng = lng,
                            provider = activeProvider,
                            owmApiKey = getEffectiveOpenWeatherApiKey(),
                        )
                    }
                }.getOrNull() ?: PlaceSearchResult(
                    name = prevGps?.name?.takeIf {
                        it.isNotBlank() &&
                            it != "Current Location" &&
                            it != "Bieżąca lokalizacja"
                    } ?: AppStrings.tr("Current Location", "Bieżąca lokalizacja"),
                    region = prevGps?.region?.takeIf { it.isNotBlank() }
                        ?: String.format(Locale.US, "%.2f°, %.2f°", lat, lng),
                    country = "",
                    lat = lat,
                    lng = lng,
                    placeType = AppStrings.tr("Current Location", "Bieżąca lokalizacja"),
                )

                val regionText = AppStrings.cleanRegionName(
                    resolved.region.ifBlank { AppStrings.tr("GPS Location", "Lokalizacja GPS") }
                )
                val movedFar = prevGps == null || haversineDistanceKm(prevGps.lat, prevGps.lng, lat, lng) >= 3.0
                val baseGps = if (!movedFar && prevGps != null) {
                    prevGps.copy(
                        id = CURRENT_LOCATION_ID,
                        name = resolved.name,
                        region = regionText,
                        routeCorridor = String.format(Locale.US, "GPS · %.2f°, %.2f°", lat, lng),
                        lat = lat,
                        lng = lng,
                        isCurrentLocation = true,
                    )
                } else {
                    buildPlaceholderCity(
                        id = CURRENT_LOCATION_ID,
                        name = resolved.name,
                        region = regionText,
                        routeCorridor = String.format(Locale.US, "GPS · %.2f°, %.2f°", lat, lng),
                        lat = lat,
                        lng = lng,
                        isCurrentLocation = true,
                    )
                }

                val fetched = runCatching {
                    withTimeoutOrNull(4_500L) {
                        LiveWeatherApiClient.fetchCityWeather(
                            baseCity = baseGps,
                            provider = activeProvider,
                            owmApiKey = getEffectiveOpenWeatherApiKey(),
                            googleWeatherApiKey = getEffectiveGoogleWeatherApiKey(),
                        )
                    }
                }.getOrNull() ?: baseGps

                val others = _cities.value.filterNot { it.id == CURRENT_LOCATION_ID || it.isCurrentLocation }
                val updatedList = listOf(fetched) + others
                _cities.value = updatedList
                persistSavedPlaces(updatedList)
                WeatherSnapshotCache.saveCitySnapshot(ctx, fetched)
                _selectedCity.value = fetched
                prefs?.edit()?.putString(KEY_SELECTED_CITY_ID, CURRENT_LOCATION_ID)?.apply()
                clearRadarIfMismatched(fetched)
                if (fetched.hasLiveData) syncDynamicAppIcon(fetched.condition, fetched.isDay)
                syncHomeWidgets()
                notifyListeners()
                return fetched
            }
        }

        val refreshed = runCatching {
            withTimeoutOrNull(3_500L) { refreshActiveCitySync(ctx) }
        }.getOrNull()
        return refreshed ?: _selectedCity.value
    }

    @Volatile
    private var isRadarFetching: Boolean = false
    @Volatile
    private var lastRadarAttemptKey: String = ""
    @Volatile
    private var lastRadarAttemptMs: Long = 0L
    @Volatile
    private var pendingRadarRefresh: Boolean = false

    fun targetRadarTileZoom(zoom: Float = _radarZoom.value): Int {
        return floor(zoom + 0.25f).toInt().coerceIn(5, 7)
    }

    fun setRadarZoom(nextZoom: Float) {
        val clamped = nextZoom.coerceIn(5.0f, 8.5f)
        if (abs(_radarZoom.value - clamped) < 0.005f) return
        _radarZoom.value = clamped
        notifyListeners()
        val desiredTileZoom = targetRadarTileZoom(clamped)
        val current = _radarBundle.value
        if (current == null || current.tileZoom != desiredTileZoom) {
            refreshRadarIfNeeded(lastRadarDarkMode, force = true)
        }
    }

    fun adjustRadarZoom(delta: Float) {
        setRadarZoom(_radarZoom.value + delta)
    }

    fun refreshRadarIfNeeded(isDark: Boolean, force: Boolean = false) {
        lastRadarDarkMode = isDark
        val city = _selectedCity.value
        val activeProvider = _provider.value
        val desiredTileZoom = targetRadarTileZoom(_radarZoom.value)
        val coordKey = String.format(Locale.US, "%.2f,%.2f", city.lat, city.lng)
        val key = "${city.id}:$coordKey:${activeProvider.name}:$isDark:z$desiredTileZoom"
        val current = _radarBundle.value
        val sameCoords = current != null &&
            abs(current.lat - city.lat) < 0.015 &&
            abs(current.lng - city.lng) < 0.02
        if (!force &&
            current != null &&
            current.cityId == city.id &&
            sameCoords &&
            current.provider == activeProvider &&
            current.isDark == isDark &&
            current.tileZoom == desiredTileZoom
        ) {
            return
        }
        val now = System.currentTimeMillis()
        if (isRadarFetching) {
            if (force || lastRadarAttemptKey != key) {
                pendingRadarRefresh = true
            }
            return
        }
        if (!force && lastRadarAttemptKey == key && (now - lastRadarAttemptMs) < 30_000L) {
            return
        }
        isRadarFetching = true
        pendingRadarRefresh = false
        lastRadarAttemptKey = key
        lastRadarAttemptMs = now
        scope.launch {
            try {
                val bundle = try {
                    LiveWeatherApiClient.fetchRadarComposite(
                        city = city,
                        provider = activeProvider,
                        isDark = isDark,
                        owmApiKey = getEffectiveOpenWeatherApiKey(),
                        tileZoom = desiredTileZoom,
                    )
                } catch (_: Throwable) {
                    null
                }
                if (bundle != null) {
                    val activeNow = _selectedCity.value
                    val matchesActive = activeNow.id == bundle.cityId &&
                        abs(activeNow.lat - bundle.lat) < 0.02 &&
                        abs(activeNow.lng - bundle.lng) < 0.025 &&
                        _provider.value == bundle.provider
                    if (matchesActive) {
                        _radarBundle.value = bundle
                        notifyListeners()
                    } else {
                        pendingRadarRefresh = true
                    }
                }
            } finally {
                isRadarFetching = false
                if (pendingRadarRefresh) {
                    pendingRadarRefresh = false
                    refreshRadarIfNeeded(lastRadarDarkMode, force = false)
                }
            }
        }
    }

    fun toggleUnits() {
        val next = if (_units.value == UnitSystem.METRIC) UnitSystem.IMPERIAL else UnitSystem.METRIC
        _units.value = next
        prefs?.edit()?.putString(KEY_UNITS, next.name)?.apply()
        syncHomeWidgets()
        notifyListeners()
    }

    fun toggleTheme() {
        val next = !_isDarkTheme.value
        _isDarkTheme.value = next
        prefs?.edit()?.putBoolean(KEY_THEME_DARK, next)?.apply()
        refreshRadarIfNeeded(isDark = next, force = true)
    }

    @Volatile
    private var lastCarViewSwitchRefreshMs: Long = 0L

    private fun triggerCarViewSwitchRefreshIfDue() {
        if (!isCarSessionActive) return
        if (_isLocating.value || _isRefreshing.value) return
        val now = System.currentTimeMillis()
        if (now - lastCarViewSwitchRefreshMs < 45_000L) return
        lastCarViewSwitchRefreshMs = now

        val sel = _selectedCity.value
        val ctx = appContext
        if (sel.isCurrentLocation && ctx != null && LocationHelper.hasLocationPermission(ctx)) {
            refreshCurrentLocation(
                contextOverride = ctx,
                forceFresh = true,
                silent = true,
                selectAfterUpdate = true,
            )
        } else {
            refreshActiveCity()
        }
    }

    /** The only view allowed in the current car session, or null when all are. */
    @Volatile
    var lockedCanvasMode: CarCanvasMode? = null

    fun setCanvasMode(mode: CarCanvasMode, triggerRefresh: Boolean = true) {
        setCanvasModeInternal(mode, triggerRefresh = triggerRefresh, fromAuto = false)
    }

    private fun setCanvasModeInternal(
        mode: CarCanvasMode,
        triggerRefresh: Boolean,
        fromAuto: Boolean,
    ) {
        if (mode != (lockedCanvasMode ?: mode)) return
        val prev = _canvasMode.value
        val changed = prev != mode
        if (!fromAuto && changed) {
            if (prev == CarCanvasMode.HIGHWAY_HUD && mode != CarCanvasMode.HIGHWAY_HUD) {
                autoSwitchedToHighwayHud = false
                manualHudOverrideUntilMs = System.currentTimeMillis() + 5L * 60L * 1000L
            } else if (mode == CarCanvasMode.HIGHWAY_HUD) {
                autoSwitchedToHighwayHud = false
                manualHudOverrideUntilMs = 0L
            }
        }
        if (changed) {
            _canvasMode.value = mode
            notifyListeners()
        }
        if (mode == CarCanvasMode.RAIN_RADAR) {
            refreshRadarIfNeeded(lastRadarDarkMode)
        }
        if (changed && triggerRefresh) {
            triggerCarViewSwitchRefreshIfDue()
        }
    }

    fun cycleCanvasMode(delta: Int) {
        val modes = CarCanvasMode.entries
        val currentIdx = modes.indexOf(_canvasMode.value).coerceAtLeast(0)
        val nextIdx = ((currentIdx + delta) % modes.size + modes.size) % modes.size
        setCanvasMode(modes[nextIdx])
    }

    fun selectDay(index: Int) {
        val count = _selectedCity.value.daily.size.coerceAtLeast(1)
        val safeIdx = index.coerceIn(0, count - 1)
        if (_selectedDayIndex.value != safeIdx) {
            _selectedDayIndex.value = safeIdx
            notifyListeners()
        }
    }

    fun toggleRadarOrDashboard() {
        setCanvasMode(
            if (_canvasMode.value == CarCanvasMode.ONE_UI_DASHBOARD) {
                CarCanvasMode.RAIN_RADAR
            } else {
                CarCanvasMode.ONE_UI_DASHBOARD
            }
        )
    }

    fun toggleDayRain() {
        setCanvasMode(
            if (_canvasMode.value == CarCanvasMode.DAY_RAIN) {
                CarCanvasMode.ONE_UI_DASHBOARD
            } else {
                CarCanvasMode.DAY_RAIN
            }
        )
    }

    fun toggleRainOutlook() {
        setCanvasMode(
            if (_canvasMode.value == CarCanvasMode.RAIN_OUTLOOK) {
                CarCanvasMode.ONE_UI_DASHBOARD
            } else {
                CarCanvasMode.RAIN_OUTLOOK
            }
        )
    }

    fun toggleDayTemp() {
        setCanvasMode(
            if (_canvasMode.value == CarCanvasMode.DAY_TEMP) {
                CarCanvasMode.ONE_UI_DASHBOARD
            } else {
                CarCanvasMode.DAY_TEMP
            }
        )
    }

    fun previousDay() {
        val count = _selectedCity.value.daily.size.coerceAtLeast(1)
        _selectedDayIndex.value = (_selectedDayIndex.value - 1 + count) % count
        notifyListeners()
    }

    fun nextDay() {
        val count = _selectedCity.value.daily.size.coerceAtLeast(1)
        _selectedDayIndex.value = (_selectedDayIndex.value + 1) % count
        notifyListeners()
    }

    /**
     * Returns live 3-hour rain slots spanning 00:00 to 00:00 (9 points) when available from
     * Open-Meteo / OpenWeatherMap / Google Weather, falling back cleanly to a diurnal curve otherwise.
     */
    fun buildDayRainTimeline(day: DailyForecastItem): List<DayRainSlot> {
        val realSlots = day.dayRainSlots
        if (realSlots != null && realSlots.size >= 6) {
            if (realSlots.size == 8 && realSlots.last().hourLabel != "00:00") {
                val tail = realSlots.last()
                return realSlots + DayRainSlot("00:00", tail.mmPerHour, tail.rainChance)
            }
            return realSlots
        }

        val hours = listOf(0, 3, 6, 9, 12, 15, 18, 21, 24)
        val labels = listOf("00:00", "03:00", "06:00", "09:00", "12:00", "15:00", "18:00", "21:00", "00:00")

        if (day.rainTotalMm < 0.05 && day.rainChance <= 20) {
            return labels.map { lbl ->
                DayRainSlot(lbl, 0.0, (day.rainChance * 0.6).toInt().coerceAtLeast(0))
            }
        }

        val w = day.rainWindow.lowercase()
        val (peakHour, spread) = when {
            w.contains("04:00") || w.contains("before sunrise") -> 6.0 to 3.2
            w.contains("06:00") || w.contains("morning") || w.contains("am") -> 8.5 to 3.8
            w.contains("08:00") || w.contains("07:00") -> 12.0 to 5.2
            w.contains("10:00") || w.contains("11:30") -> 14.0 to 4.5
            w.contains("12:00") || w.contains("13:00") -> 15.5 to 4.2
            w.contains("14:00") || w.contains("16:00") || w.contains("18:00") || w.contains("evening") || w.contains("late") -> 19.0 to 3.8
            w.contains("all evening") || w.contains("ending") -> 18.0 to 5.0
            else -> 13.5 to 4.8
        }

        val rawWeights = hours.map { hr ->
            val diff = (hr - peakHour) / spread
            kotlin.math.exp(-0.5 * diff * diff)
        }
        val weightSum = rawWeights.sum().coerceAtLeast(0.01)

        return hours.indices.map { i ->
            val share = rawWeights[i] / weightSum
            val rate = if (day.rainTotalMm <= 0.05) {
                0.0
            } else {
                ((day.rainTotalMm * share) / 1.9).coerceAtLeast(0.0)
            }
            val norm = (rawWeights[i] / (rawWeights.maxOrNull() ?: 1.0)).coerceIn(0.0, 1.0)
            val chance = (day.rainChance * (0.18 + 0.82 * norm)).toInt().coerceIn(5, 100)
            DayRainSlot(
                hourLabel = labels[i],
                mmPerHour = if (rate < 0.08) 0.0 else rate,
                rainChance = if (day.rainTotalMm <= 0.05) (day.rainChance * norm).toInt().coerceIn(0, 100) else chance,
            )
        }
    }

    /**
     * Returns live 3-hour temperature & feels-like slots spanning 00:00 to 00:00 (9 points)
     * when available, falling back cleanly to a smooth diurnal curve otherwise.
     */
    fun buildDayTempTimeline(day: DailyForecastItem): List<DayTempSlot> {
        val realSlots = day.dayTempSlots
        if (realSlots != null && realSlots.size >= 6) {
            if (realSlots.size == 8 && realSlots.last().hourLabel != "00:00") {
                val tail = realSlots.last()
                return realSlots + DayTempSlot("00:00", tail.tempC, tail.feelsLikeC)
            }
            return realSlots
        }

        val labels = listOf("00:00", "03:00", "06:00", "09:00", "12:00", "15:00", "18:00", "21:00", "00:00")
        val weights = listOf(0.22, 0.08, 0.0, 0.36, 0.78, 1.0, 0.72, 0.40, 0.24)
        val span = (day.highC - day.lowC).toDouble()
        val chillOffset = when {
            day.rainChance >= 70 -> -2
            day.condition == WeatherCondition.CLOUDY || day.condition == WeatherCondition.FOG || day.rainChance >= 35 -> -1
            else -> 0
        }

        return labels.indices.map { i ->
            val temp = kotlin.math.round(day.lowC + span * weights[i]).toInt()
            val nightExtra = if (i <= 2 || i >= 7) -1 else 0
            val feels = temp + chillOffset + if (temp <= 12) nightExtra else 0
            DayTempSlot(
                hourLabel = labels[i],
                tempC = temp,
                feelsLikeC = feels,
            )
        }
    }

    private fun buildNowcast(rates: List<Double>, probs: List<Int>): List<RainMinutePoint> {
        return rates.mapIndexed { idx, rate ->
            val offset = idx * 5
            val intensity = when {
                rate < 0.15 -> "Dry"
                rate < 2.2 -> "Light Rain"
                rate < 6.5 -> "Moderate Rain"
                else -> "Heavy Rain"
            }
            val wipers = when {
                rate < 0.15 -> "Off"
                rate < 2.2 -> "Intermittent"
                rate < 6.5 -> "Normal"
                else -> "High"
            }
            RainMinutePoint(
                minuteOffset = offset,
                label = if (offset == 0) "Now" else "+${offset} min",
                mmPerHour = rate,
                probability = probs.getOrElse(idx) { 0 },
                intensityLabel = intensity,
                wiperSpeed = wipers,
            )
        }
    }
}
