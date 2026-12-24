package com.nikarmo.autoweather.data

/** Weather older than this is still shown (with its age) but must not trigger in-drive alerts. */
private const val MAX_ALERT_DATA_AGE_MS = 60L * 60_000L

/**
 * True once a city holds weather from a real provider. Built-in and newly added places start out
 * with placeholder numbers, which must never be shown or spoken as a forecast.
 */
val WeatherCityData.hasLiveData: Boolean
    get() = lastUpdatedMs > 0L

fun WeatherCityData.isFreshForAlerts(nowMs: Long): Boolean =
    hasLiveData && nowMs - lastUpdatedMs <= MAX_ALERT_DATA_AGE_MS

/** Drops everything measured at another place, for use as a template for a new one. */
fun WeatherCityData.withoutWeather(): WeatherCityData = copy(
    condition = WeatherCondition.CLOUDY,
    rainRateMmH = 0.0,
    roadCondition = "Dry",
    drivingAdvisory = "",
    windKmh = 0,
    windGustKmh = 0,
    pressureTrend = "Steady",
    pressureDelta3h = 0.0,
    imgwWarnings = emptyList(),
    airQuality = null,
    sunriseTime = "",
    sunsetTime = "",
    daylightMinutesLeft = null,
    daylightProgress = null,
    capeJkg = 0,
    lastUpdatedMs = 0L,
)

/** Remembers which warnings were already notified, forgetting the oldest first. */
object NotifiedWarnings {
    const val MAX_REMEMBERED = 100

    fun decode(raw: String?): List<String> =
        raw.orEmpty().split('\n').filter { it.isNotEmpty() }

    fun encode(keys: List<String>): String = keys.joinToString("\n")

    fun key(cityId: String, warningId: String): String = "$cityId:$warningId".replace('\n', ' ')

    fun add(seen: List<String>, key: String): List<String> =
        (seen - key + key).takeLast(MAX_REMEMBERED)
}
