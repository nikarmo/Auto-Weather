package com.nikarmo.autoweather.data

import kotlin.math.roundToInt

enum class WeatherCondition {
    CLEAR,
    PARTLY_CLOUDY,
    CLOUDY,
    DRIZZLE,
    RAIN,
    HEAVY_RAIN,
    SLEET,
    SNOW,
    THUNDERSTORM,
    FOG,
}

enum class UnitSystem {
    METRIC,
    IMPERIAL,
}

enum class WeatherProvider(
    val shortLabel: String,
    val displayName: String,
    val radarLabel: String,
) {
    OPEN_METEO(
        shortLabel = "Open-Meteo",
        displayName = "Open-Meteo + RainViewer",
        radarLabel = "RainViewer",
    ),
    IMGW(
        shortLabel = "IMGW-PIB",
        displayName = "IMGW-PIB (RainGRS)",
        radarLabel = "IMGW RainGRS",
    ),
    OPEN_WEATHER_MAP(
        shortLabel = "OpenWeather",
        displayName = "OpenWeatherMap",
        radarLabel = "OpenWeather",
    ),
    GOOGLE_WEATHER(
        shortLabel = "Google",
        displayName = "Google Maps Weather",
        radarLabel = "RainViewer",
    ),
}

enum class CarCanvasMode {
    ONE_UI_DASHBOARD,
    DAY_RAIN,
    DAY_TEMP,
    RAIN_OUTLOOK,
    RAIN_RADAR,
    ROUTE_WEATHER,
}

data class DayRainSlot(
    val hourLabel: String,
    val mmPerHour: Double,
    val rainChance: Int,
)

data class DayTempSlot(
    val hourLabel: String,
    val tempC: Int,
    val feelsLikeC: Int,
)

data class RainMinutePoint(
    val minuteOffset: Int,
    val label: String,
    val mmPerHour: Double,
    val probability: Int,
    val intensityLabel: String,
    val wiperSpeed: String,
)

data class HourlyForecastItem(
    val time: String,
    val tempC: Int,
    val condition: WeatherCondition,
    val rainChance: Int,
    val rainMm: Double,
    val windKmh: Int = 14,
)

data class DailyForecastItem(
    val day: String,
    val date: String,
    val condition: WeatherCondition,
    val conditionLabel: String,
    val lowC: Int,
    val highC: Int,
    val rainChance: Int,
    val rainTotalMm: Double,
    val rainWindow: String,
    val dayRainSlots: List<DayRainSlot>? = null,
    val dayTempSlots: List<DayTempSlot>? = null,
    val windKmh: Int = 18,
)

data class PlaceSearchResult(
    val name: String,
    val region: String,
    val country: String,
    val lat: Double,
    val lng: Double,
    val placeType: String = "City",
)

data class ImgwWarning(
    val id: String,
    val event: String,
    val level: Int,
    val probability: Int,
    val validFrom: String,
    val validTo: String,
    val validFromShort: String,
    val validToShort: String,
    val description: String,
    val comment: String = "",
    val office: String = "",
)

data class AirQualityInfo(
    val level: Int,
    val labelPl: String,
    val labelEn: String,
    val eaqi: Int? = null,
    val pm25: Double? = null,
    val pm10: Double? = null,
    val source: String = "Open-Meteo",
    val stationName: String = "",
)

data class InDriveSafetyAlert(
    val id: String,
    val severity: Int,
    val title: String,
    val detail: String,
    val spokenText: String,
    val createdAtMs: Long = System.currentTimeMillis(),
)

data class RouteWeatherPoint(
    val role: String,
    val label: String,
    val lat: Double,
    val lng: Double,
    val etaMinutes: Int,
    val tempC: Int,
    val condition: WeatherCondition,
    val conditionLabel: String,
    val rainRateMmH: Double,
    val rainChance: Int,
    val roadCondition: String,
    val windGustKmh: Int,
    val imgwLevel: Int = 0,
)

data class RouteWeatherReport(
    val originId: String,
    val originName: String,
    val destinationId: String,
    val destinationName: String,
    val distanceKm: Double,
    val etaMinutes: Int,
    val waypoints: List<RouteWeatherPoint>,
    val worstRoad: String,
    val summaryEn: String,
    val summaryPl: String,
    val fetchedAtMs: Long = System.currentTimeMillis(),
)

data class WeatherCityData(
    val id: String,
    val name: String,
    val region: String,
    val routeCorridor: String,
    val lat: Double,
    val lng: Double,
    val tempC: Int,
    val feelsLikeC: Int,
    val highC: Int,
    val lowC: Int,
    val condition: WeatherCondition,
    val conditionLabel: String,
    val rainRateMmH: Double,
    val rainSummaryHeadline: String,
    val rainSummarySubtext: String,
    val roadCondition: String,
    val wiperRecommendation: String,
    val drivingAdvisory: String,
    val visibilityKm: Double,
    val windKmh: Int,
    val windGustKmh: Int,
    val windDirection: String,
    val humidity: Int,
    val dewPointC: Int,
    val nowcast60m: List<RainMinutePoint>,
    val hourly: List<HourlyForecastItem>,
    val daily: List<DailyForecastItem>,
    val dataSourceLabel: String = "Cached",
    val isCurrentLocation: Boolean = false,
    val pressureHpa: Int = 1013,
    val pressureTrend: String = "Steady",
    val imgwWarnings: List<ImgwWarning> = emptyList(),
    val airQuality: AirQualityInfo? = null,
    val isDay: Boolean = true,
    val sunriseTime: String = "",
    val sunsetTime: String = "",
    val daylightMinutesLeft: Int? = null,
    val daylightProgress: Float? = null,
    val lastUpdatedMs: Long = 0L,
)

object WeatherFormatters {
    fun formatTemp(tempC: Int, units: UnitSystem): String {
        val value = if (units == UnitSystem.IMPERIAL) ((tempC * 9.0 / 5.0) + 32.0).roundToInt() else tempC
        val suffix = if (units == UnitSystem.IMPERIAL) "°F" else "°C"
        return "$value$suffix"
    }

    fun formatTempShort(tempC: Int, units: UnitSystem): String {
        val value = if (units == UnitSystem.IMPERIAL) ((tempC * 9.0 / 5.0) + 32.0).roundToInt() else tempC
        return "$value°"
    }

    fun formatRainRate(mmPerHour: Double, units: UnitSystem): String {
        return if (units == UnitSystem.IMPERIAL) {
            String.format("%.2f in/h", mmPerHour / 25.4)
        } else {
            String.format("%.1f mm/h", mmPerHour)
        }
    }

    fun formatRainTotal(mm: Double, units: UnitSystem): String {
        return if (units == UnitSystem.IMPERIAL) {
            String.format("%.2f in", mm / 25.4)
        } else {
            String.format("%.1f mm", mm)
        }
    }

    fun formatSpeed(kmh: Int, units: UnitSystem): String {
        return if (units == UnitSystem.IMPERIAL) {
            "${(kmh * 0.621371).roundToInt()} mph"
        } else {
            "$kmh km/h"
        }
    }

    fun formatDistance(km: Double, units: UnitSystem): String {
        return if (units == UnitSystem.IMPERIAL) {
            String.format("%.1f mi", km * 0.621371)
        } else {
            String.format("%.1f km", km)
        }
    }
}
