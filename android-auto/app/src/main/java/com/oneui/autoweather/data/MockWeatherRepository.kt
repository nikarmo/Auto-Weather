package com.oneui.autoweather.data

import java.util.concurrent.CopyOnWriteArraySet
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Clean mock weather repository matching the web app.
 * Replace the data provider methods here when connecting your live weather API.
 */
object MockWeatherRepository {
    private val _cities = listOf(
        WeatherCityData(
            id = "seattle",
            name = "Seattle",
            region = "Washington",
            routeCorridor = "I-5 North · Downtown Corridor",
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
                DailyForecastItem("Today", "Dec 3", WeatherCondition.RAIN, "Afternoon Rain", 7, 13, 95, 18.4, "11:30 – 15:30"),
                DailyForecastItem("Fri", "Dec 4", WeatherCondition.HEAVY_RAIN, "Heavy Showers", 6, 11, 90, 24.2, "08:00 – 17:00"),
                DailyForecastItem("Sat", "Dec 5", WeatherCondition.DRIZZLE, "Morning Drizzle", 5, 10, 55, 4.1, "06:00 – 10:30"),
                DailyForecastItem("Sun", "Dec 6", WeatherCondition.PARTLY_CLOUDY, "Partly Cloudy", 4, 11, 15, 0.0, "Dry all day"),
                DailyForecastItem("Mon", "Dec 7", WeatherCondition.CLOUDY, "Overcast", 6, 12, 30, 0.8, "Late evening"),
                DailyForecastItem("Tue", "Dec 8", WeatherCondition.RAIN, "Steady Rain", 7, 11, 85, 15.6, "10:00 – 20:00"),
                DailyForecastItem("Wed", "Dec 9", WeatherCondition.PARTLY_CLOUDY, "Clearing Skies", 5, 12, 20, 0.4, "Brief AM mist"),
            ),
        ),
        WeatherCityData(
            id = "london",
            name = "London",
            region = "Greater London",
            routeCorridor = "A40 Westway · Central Ring",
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
                DailyForecastItem("Today", "Dec 3", WeatherCondition.DRIZZLE, "Evening Drizzle", 6, 11, 85, 5.2, "Ending 19:45"),
                DailyForecastItem("Fri", "Dec 4", WeatherCondition.CLOUDY, "Cloudy & Mild", 7, 12, 30, 0.9, "Brief AM mist"),
                DailyForecastItem("Sat", "Dec 5", WeatherCondition.RAIN, "Passing Showers", 5, 10, 75, 8.6, "13:00 – 18:00"),
                DailyForecastItem("Sun", "Dec 6", WeatherCondition.PARTLY_CLOUDY, "Bright Spells", 4, 9, 15, 0.0, "Dry all day"),
                DailyForecastItem("Mon", "Dec 7", WeatherCondition.FOG, "Morning Mist", 3, 8, 20, 0.2, "Patchy fog AM"),
                DailyForecastItem("Tue", "Dec 8", WeatherCondition.RAIN, "Rainy Afternoon", 6, 11, 80, 11.4, "12:00 – 19:00"),
                DailyForecastItem("Wed", "Dec 9", WeatherCondition.PARTLY_CLOUDY, "Cool & Clear", 4, 9, 10, 0.0, "Dry all day"),
            ),
        ),
        WeatherCityData(
            id = "tokyo",
            name = "Tokyo",
            region = "Kanto",
            routeCorridor = "Shuto Expy Bayshore · Shibuya",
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
                DailyForecastItem("Today", "Dec 3", WeatherCondition.THUNDERSTORM, "Early Storm, Sunny PM", 12, 18, 100, 31.5, "04:00 – 08:30"),
                DailyForecastItem("Fri", "Dec 4", WeatherCondition.CLEAR, "Clear & Crisp", 9, 16, 5, 0.0, "Dry all day"),
                DailyForecastItem("Sat", "Dec 5", WeatherCondition.CLEAR, "Sunny", 8, 15, 5, 0.0, "Dry all day"),
                DailyForecastItem("Sun", "Dec 6", WeatherCondition.PARTLY_CLOUDY, "Mild Clouds", 10, 16, 20, 0.0, "Dry all day"),
                DailyForecastItem("Mon", "Dec 7", WeatherCondition.RAIN, "Evening Rain", 11, 15, 75, 12.8, "16:00 – 23:00"),
                DailyForecastItem("Tue", "Dec 8", WeatherCondition.PARTLY_CLOUDY, "Breezy & Bright", 9, 14, 15, 0.5, "Before sunrise"),
                DailyForecastItem("Wed", "Dec 9", WeatherCondition.CLEAR, "Clear Skies", 7, 14, 5, 0.0, "Dry all day"),
            ),
        ),
        WeatherCityData(
            id = "bergen",
            name = "Bergen",
            region = "Vestland",
            routeCorridor = "E39 South · Fjord Approach",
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
                DailyForecastItem("Today", "Dec 3", WeatherCondition.HEAVY_RAIN, "Persistent Rain", 4, 7, 98, 34.8, "All evening"),
                DailyForecastItem("Fri", "Dec 4", WeatherCondition.RAIN, "Coastal Showers", 4, 7, 85, 19.2, "07:00 – 16:00"),
                DailyForecastItem("Sat", "Dec 5", WeatherCondition.RAIN, "Intermittent Rain", 3, 6, 80, 14.5, "10:00 – 21:00"),
                DailyForecastItem("Sun", "Dec 6", WeatherCondition.DRIZZLE, "Light Showers", 2, 5, 60, 5.4, "Morning & dusk"),
                DailyForecastItem("Mon", "Dec 7", WeatherCondition.CLOUDY, "Cold Overcast", 1, 5, 35, 1.2, "Isolated drizzle"),
                DailyForecastItem("Tue", "Dec 8", WeatherCondition.PARTLY_CLOUDY, "Crisp & Clear", 0, 4, 15, 0.0, "Dry all day"),
                DailyForecastItem("Wed", "Dec 9", WeatherCondition.RAIN, "Rain Returning", 3, 6, 85, 16.0, "13:00 – 23:00"),
            ),
        ),
        WeatherCityData(
            id = "san-francisco",
            name = "San Francisco",
            region = "California",
            routeCorridor = "US-101 · Golden Gate Approach",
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
                DailyForecastItem("Today", "Dec 3", WeatherCondition.PARTLY_CLOUDY, "Evening Showers", 10, 18, 75, 4.6, "18:00 – 20:30"),
                DailyForecastItem("Fri", "Dec 4", WeatherCondition.CLEAR, "Sunny & Mild", 9, 17, 5, 0.0, "Dry all day"),
                DailyForecastItem("Sat", "Dec 5", WeatherCondition.CLEAR, "Clear Skies", 10, 18, 5, 0.0, "Dry all day"),
                DailyForecastItem("Sun", "Dec 6", WeatherCondition.FOG, "Coastal Fog AM", 9, 16, 15, 0.0, "Dry all day"),
                DailyForecastItem("Mon", "Dec 7", WeatherCondition.PARTLY_CLOUDY, "Partly Cloudy", 10, 17, 20, 0.0, "Dry all day"),
                DailyForecastItem("Tue", "Dec 8", WeatherCondition.DRIZZLE, "Light Showers", 11, 15, 60, 3.8, "14:00 – 19:00"),
                DailyForecastItem("Wed", "Dec 9", WeatherCondition.CLEAR, "Mostly Sunny", 9, 16, 10, 0.0, "Dry all day"),
            ),
        ),
    )

    private val _selectedCity = MutableStateFlow(_cities.first())
    val selectedCity: StateFlow<WeatherCityData> = _selectedCity.asStateFlow()

    private val _units = MutableStateFlow(UnitSystem.METRIC)
    val units: StateFlow<UnitSystem> = _units.asStateFlow()

    private val _canvasMode = MutableStateFlow(CarCanvasMode.ONE_UI_DASHBOARD)
    val canvasMode: StateFlow<CarCanvasMode> = _canvasMode.asStateFlow()

    private val _selectedDayIndex = MutableStateFlow(0)
    val selectedDayIndex: StateFlow<Int> = _selectedDayIndex.asStateFlow()

    private val listeners = CopyOnWriteArraySet<() -> Unit>()

    fun addChangeListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun removeChangeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    private fun notifyListeners() {
        listeners.forEach { it.invoke() }
    }

    fun getCities(): List<WeatherCityData> = _cities

    fun selectCity(cityId: String) {
        _cities.find { it.id == cityId }?.let {
            _selectedCity.value = it
            if (_selectedDayIndex.value >= it.daily.size) {
                _selectedDayIndex.value = 0
            }
            notifyListeners()
        }
    }

    fun toggleUnits() {
        _units.value = if (_units.value == UnitSystem.METRIC) UnitSystem.IMPERIAL else UnitSystem.METRIC
        notifyListeners()
    }

    fun setCanvasMode(mode: CarCanvasMode) {
        if (_canvasMode.value != mode) {
            _canvasMode.value = mode
            notifyListeners()
        }
    }

    fun toggleRadarOrDashboard() {
        _canvasMode.value =
            if (_canvasMode.value == CarCanvasMode.ONE_UI_DASHBOARD) {
                CarCanvasMode.RAIN_RADAR
            } else {
                CarCanvasMode.ONE_UI_DASHBOARD
            }
        notifyListeners()
    }

    fun toggleDayRain() {
        _canvasMode.value =
            if (_canvasMode.value == CarCanvasMode.DAY_RAIN) {
                CarCanvasMode.ONE_UI_DASHBOARD
            } else {
                CarCanvasMode.DAY_RAIN
            }
        notifyListeners()
    }

    fun toggleRainOutlook() {
        _canvasMode.value =
            if (_canvasMode.value == CarCanvasMode.RAIN_OUTLOOK) {
                CarCanvasMode.ONE_UI_DASHBOARD
            } else {
                CarCanvasMode.RAIN_OUTLOOK
            }
        notifyListeners()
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
     * Generates a realistic 8-slot (3-hour interval) rain timeline for any chosen day
     * aligned with its expected rainWindow, total accumulation, and probability.
     */
    fun buildDayRainTimeline(day: DailyForecastItem): List<DayRainSlot> {
        val hours = listOf(0, 3, 6, 9, 12, 15, 18, 21)
        val labels = listOf("00:00", "03:00", "06:00", "09:00", "12:00", "15:00", "18:00", "21:00")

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
            // Each slot represents a 3-hour bucket, so hourly rate ~ (total * share) / 2.1 for peak readability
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

    fun toggleDayTemp() {
        _canvasMode.value =
            if (_canvasMode.value == CarCanvasMode.DAY_TEMP) {
                CarCanvasMode.ONE_UI_DASHBOARD
            } else {
                CarCanvasMode.DAY_TEMP
            }
        notifyListeners()
    }

    /**
     * Generates a realistic 8-slot (3-hour interval) diurnal temperature & feels-like curve
     * for any chosen day hitting its overnight low at 06:00 and afternoon peak at 15:00.
     */
    fun buildDayTempTimeline(day: DailyForecastItem): List<DayTempSlot> {
        val labels = listOf("00:00", "03:00", "06:00", "09:00", "12:00", "15:00", "18:00", "21:00")
        val weights = listOf(0.22, 0.08, 0.0, 0.36, 0.78, 1.0, 0.72, 0.40)
        val span = (day.highC - day.lowC).toDouble()
        val chillOffset = when {
            day.rainChance >= 70 -> -2
            day.condition == WeatherCondition.CLOUDY || day.condition == WeatherCondition.FOG || day.rainChance >= 35 -> -1
            else -> 0
        }

        return labels.indices.map { i ->
            val temp = kotlin.math.round(day.lowC + span * weights[i]).toInt()
            val nightExtra = if (i <= 2 || i == 7) -1 else 0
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
