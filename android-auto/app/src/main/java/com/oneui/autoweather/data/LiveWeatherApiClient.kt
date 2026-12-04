package com.oneui.autoweather.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.tan
import org.json.JSONArray
import org.json.JSONObject

data class LiveRadarBitmapBundle(
    val bitmap: Bitmap,
    val provider: WeatherProvider,
    val isDark: Boolean,
    val frameLabel: String,
    val cityId: String,
)

/**
 * Pure-Android live weather & Doppler radar API client supporting two switchable backends:
 * 1. Open-Meteo (v1 forecast + 15-min precipitation + 7-day hourly) + RainViewer live radar tiles
 * 2. OpenWeatherMap (One Call 3.0 with seamless fallback to free 2.5 Current + 5-day/3h + precipitation_new tiles)
 */
object LiveWeatherApiClient {

    private const val CONNECT_TIMEOUT_MS = 8000
    private const val READ_TIMEOUT_MS = 10000
    private val SAFE_RV_PATH = Regex("^/v2/radar/[a-zA-Z0-9/_-]+$")

    private val COMPASS_DIRS = listOf(
        "N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE",
        "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW",
    )

    fun fetchCityWeather(
        baseCity: WeatherCityData,
        provider: WeatherProvider,
        owmApiKey: String,
    ): WeatherCityData {
        return when (provider) {
            WeatherProvider.OPEN_METEO -> fetchOpenMeteo(baseCity)
            WeatherProvider.OPEN_WEATHER_MAP -> {
                if (owmApiKey.isBlank()) {
                    throw IllegalStateException("OPENWEATHER_API_KEY is not configured in this APK build.")
                }
                fetchOpenWeatherMap(baseCity, owmApiKey.trim())
            }
        }
    }

    /**
     * Downloads a 3x3 Web Mercator tile composite (768x768) centered on the city:
     * CartoDB Day/Night basemap + RainViewer (or OpenWeatherMap) live precipitation overlay.
     */
    fun fetchRadarComposite(
        city: WeatherCityData,
        provider: WeatherProvider,
        isDark: Boolean,
        owmApiKey: String,
    ): LiveRadarBitmapBundle? {
        val zoom = 7
        val tileSize = 256
        val maxTile = (1 shl zoom) - 1
        val (centerTx, centerTy) = latLngToTile(city.lat, city.lng, zoom)
        val baseTx = floor(centerTx).toInt()
        val baseTy = floor(centerTy).toInt()

        var rvFrameUrlPrefix: String? = null
        var frameLabel = "Live"

        if (provider == WeatherProvider.OPEN_METEO) {
            val manifest = runCatching { fetchRainViewerLatestFrame() }.getOrNull()
            if (manifest != null) {
                rvFrameUrlPrefix = manifest.first
                frameLabel = manifest.second
            }
        } else if (owmApiKey.isNotBlank()) {
            frameLabel = "Live OWM"
        }

        val composite = Bitmap.createBitmap(tileSize * 3, tileSize * 3, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(composite)
        val overlayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            alpha = if (isDark) 190 else 175
        }
        val style = if (isDark) "dark_all" else "light_all"
        var drewAny = false

        for (dx in -1..1) {
            for (dy in -1..1) {
                val tx = ((baseTx + dx) % (maxTile + 1) + (maxTile + 1)) % (maxTile + 1)
                val ty = baseTy + dy
                if (ty < 0 || ty > maxTile) continue

                val drawX = ((dx + 1) * tileSize).toFloat()
                val drawY = ((dy + 1) * tileSize).toFloat()
                val sub = listOf("a", "b", "c", "d")[kotlin.math.abs(tx + ty) % 4]

                val baseTile = downloadBitmap("https://$sub.basemaps.cartocdn.com/$style/$zoom/$tx/$ty.png")
                if (baseTile != null) {
                    canvas.drawBitmap(baseTile, drawX, drawY, null)
                    baseTile.recycle()
                    drewAny = true
                }

                val radarUrl = when {
                    provider == WeatherProvider.OPEN_METEO && rvFrameUrlPrefix != null ->
                        "$rvFrameUrlPrefix/256/$zoom/$tx/$ty/2/1_1.png"
                    provider == WeatherProvider.OPEN_WEATHER_MAP && owmApiKey.isNotBlank() ->
                        "https://tile.openweathermap.org/map/precipitation_new/$zoom/$tx/$ty.png?appid=${
                            URLEncoder.encode(owmApiKey.trim(), "UTF-8")
                        }"
                    else -> null
                }

                if (radarUrl != null) {
                    val radarTile = downloadBitmap(radarUrl)
                    if (radarTile != null) {
                        canvas.drawBitmap(radarTile, drawX, drawY, overlayPaint)
                        radarTile.recycle()
                        drewAny = true
                    }
                }
            }
        }

        if (!drewAny) {
            composite.recycle()
            return null
        }

        return LiveRadarBitmapBundle(
            bitmap = composite,
            provider = provider,
            isDark = isDark,
            frameLabel = frameLabel,
            cityId = city.id,
        )
    }

    private fun fetchRainViewerLatestFrame(): Pair<String, String>? {
        val resp = httpGetText("https://api.rainviewer.com/public/weather-maps.json")
        if (resp.first !in 200..299) return null
        val root = JSONObject(resp.second)
        val host = root.optString("host", "")
        if (host != "https://tilecache.rainviewer.com") return null

        val radar = root.optJSONObject("radar") ?: return null
        val nowcast = radar.optJSONArray("nowcast")
        val past = radar.optJSONArray("past")

        val chosen = when {
            past != null && past.length() > 0 -> past.getJSONObject(past.length() - 1)
            nowcast != null && nowcast.length() > 0 -> nowcast.getJSONObject(0)
            else -> null
        } ?: return null

        val path = chosen.optString("path", "")
        if (!SAFE_RV_PATH.matches(path)) return null
        val epochSec = chosen.optLong("time", 0L)
        val fmt = SimpleDateFormat("HH:mm", Locale.US)
        val label = if (epochSec > 0L) fmt.format(Date(epochSec * 1000L)) else "Live"
        return "$host$path" to label
    }

    // -------------------------------------------------------------------------
    // Open-Meteo Implementation (Free, No API Key, Full 7-Day Hourly)
    // -------------------------------------------------------------------------
    private fun fetchOpenMeteo(baseCity: WeatherCityData): WeatherCityData {
        val url = buildString {
            append("https://api.open-meteo.com/v1/forecast")
            append("?latitude=").append(String.format(Locale.US, "%.4f", baseCity.lat))
            append("&longitude=").append(String.format(Locale.US, "%.4f", baseCity.lng))
            append("&timezone=auto&forecast_days=7")
            append("&current=temperature_2m,apparent_temperature,relative_humidity_2m,dew_point_2m,precipitation,weather_code,wind_speed_10m,wind_direction_10m,wind_gusts_10m,visibility")
            append("&minutely_15=precipitation,weather_code&forecast_minutely_15=8")
            append("&hourly=temperature_2m,apparent_temperature,precipitation_probability,precipitation,weather_code")
            append("&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_sum,precipitation_probability_max")
        }

        val (status, body) = httpGetText(url)
        if (status !in 200..299) {
            throw IllegalStateException("Open-Meteo returned HTTP $status")
        }

        val root = JSONObject(body)
        val cur = root.optJSONObject("current") ?: JSONObject()
        val min15 = root.optJSONObject("minutely_15") ?: JSONObject()
        val hr = root.optJSONObject("hourly") ?: JSONObject()
        val dy = root.optJSONObject("daily") ?: JSONObject()

        val tempC = cur.optDouble("temperature_2m", baseCity.tempC.toDouble()).roundToInt()
        val feelsLikeC = cur.optDouble("apparent_temperature", tempC.toDouble()).roundToInt()
        val humidity = cur.optDouble("relative_humidity_2m", baseCity.humidity.toDouble()).roundToInt()
        val dewPointC = cur.optDouble("dew_point_2m", computeDewPointC(tempC, humidity).toDouble()).roundToInt()
        val windKmh = cur.optDouble("wind_speed_10m", baseCity.windKmh.toDouble()).roundToInt()
        val windGustKmh = cur.optDouble("wind_gusts_10m", max(windKmh + 8.0, windKmh * 1.35)).roundToInt()
        val windDeg = cur.optDouble("wind_direction_10m", 225.0)
        val visibilityKm = (cur.optDouble("visibility", 10000.0) / 1000.0).coerceIn(0.2, 30.0)
        val (condition, condLabel) = mapWmoCode(cur.optInt("weather_code", 3))

        // Interpolate 15-min precipitation into 12x 5-minute points (Now .. +55m)
        val p15Arr = min15.optJSONArray("precipitation")
        val p15Rates = mutableListOf<Double>()
        if (p15Arr != null) {
            for (i in 0 until p15Arr.length()) {
                p15Rates.add(max(0.0, p15Arr.optDouble(i, 0.0) * 4.0))
            }
        }
        val curPrecip = max(0.0, cur.optDouble("precipitation", 0.0))
        val hrProbs = hr.optJSONArray("precipitation_probability")
        val baseProb = hrProbs?.optInt(0, 15) ?: 15

        val nowcast60m = (0 until 12).map { i ->
            val minOff = i * 5
            val fIdx = minOff / 15.0
            val i0 = floor(fIdx).toInt()
            val i1 = min(max(p15Rates.size - 1, 0), i0 + 1)
            val frac = fIdx - i0
            val v0 = p15Rates.getOrElse(i0) { curPrecip }
            val v1 = p15Rates.getOrElse(i1) { v0 }
            val rate = max(0.0, v0 + (v1 - v0) * frac)
            val prob = if (rate >= 0.1) min(98, (45 + rate * 10).roundToInt()) else min(25, baseProb / 2)
            buildRainMinutePoint(minOff, rate, prob)
        }

        val currentRain = max(curPrecip, nowcast60m.firstOrNull()?.mmPerHour ?: 0.0)
        val peak60m = nowcast60m.maxOfOrNull { it.mmPerHour } ?: 0.0

        val curTimePrefix = cur.optString("time", "").take(13)
        val hrTimes = hr.optJSONArray("time") ?: JSONArray()
        val hrTemps = hr.optJSONArray("temperature_2m") ?: JSONArray()
        val hrFeels = hr.optJSONArray("apparent_temperature") ?: JSONArray()
        val hrPrecip = hr.optJSONArray("precipitation") ?: JSONArray()
        val hrProb = hr.optJSONArray("precipitation_probability") ?: JSONArray()
        val hrCodes = hr.optJSONArray("weather_code") ?: JSONArray()

        var startHrIdx = 0
        for (i in 0 until hrTimes.length()) {
            if (hrTimes.optString(i, "").take(13) >= curTimePrefix) {
                startHrIdx = i
                break
            }
        }

        val hourly = mutableListOf<HourlyForecastItem>()
        for (i in 0 until 5) {
            val idx = startHrIdx + i
            if (idx >= hrTimes.length()) break
            val tStr = hrTimes.optString(idx, "")
            val lbl = if (i == 0) "Now" else tStr.drop(11).take(5).ifEmpty { "+${i}h" }
            val (hc, _) = mapWmoCode(hrCodes.optInt(idx, 3))
            hourly.add(
                HourlyForecastItem(
                    time = lbl,
                    tempC = hrTemps.optDouble(idx, tempC.toDouble()).roundToInt(),
                    condition = hc,
                    rainChance = hrProb.optInt(idx, 0),
                    rainMm = max(0.0, hrPrecip.optDouble(idx, 0.0)),
                )
            )
        }

        // Group 168 hourly points by YYYY-MM-DD for genuine 7-day Day Rain & Day Temp timelines
        val hourlyByDate = mutableMapOf<String, MutableList<Int>>()
        for (i in 0 until hrTimes.length()) {
            val key = hrTimes.optString(i, "").take(10)
            if (key.length == 10) {
                hourlyByDate.getOrPut(key) { mutableListOf() }.add(i)
            }
        }

        val dyTimes = dy.optJSONArray("time") ?: JSONArray()
        val dyCodes = dy.optJSONArray("weather_code") ?: JSONArray()
        val dyMax = dy.optJSONArray("temperature_2m_max") ?: JSONArray()
        val dyMin = dy.optJSONArray("temperature_2m_min") ?: JSONArray()
        val dyRain = dy.optJSONArray("precipitation_sum") ?: JSONArray()
        val dyProb = dy.optJSONArray("precipitation_probability_max") ?: JSONArray()

        val targetHours = listOf(0, 3, 6, 9, 12, 15, 18, 21)
        val daily = mutableListOf<DailyForecastItem>()
        val dayCount = min(7, dyTimes.length())
        for (idx in 0 until dayCount) {
            val dKey = dyTimes.optString(idx, "")
            val (dayName, dateStr) = formatDayShort(dKey, idx)
            val (dc, dLabel) = mapWmoCode(dyCodes.optInt(idx, 3))
            val lowC = dyMin.optDouble(idx, (tempC - 3).toDouble()).roundToInt()
            val highC = dyMax.optDouble(idx, (tempC + 3).toDouble()).roundToInt()
            val rainTotal = max(0.0, dyRain.optDouble(idx, 0.0))
            val rainChance = dyProb.optInt(idx, 0)

            val hrIndices = hourlyByDate[dKey].orEmpty()
            var rainSlots: List<DayRainSlot>? = null
            var tempSlots: List<DayTempSlot>? = null
            if (hrIndices.size >= 8) {
                val rList = mutableListOf<DayRainSlot>()
                val tList = mutableListOf<DayTempSlot>()
                for (th in targetHours) {
                    val bucket = hrIndices.filter { hi ->
                        val hNum = hrTimes.optString(hi, "").drop(11).take(2).toIntOrNull() ?: -1
                        hNum in th until (th + 3)
                    }
                    val lbl = String.format(Locale.US, "%02d:00", th)
                    if (bucket.isNotEmpty()) {
                        val maxMm = bucket.maxOf { hrPrecip.optDouble(it, 0.0) }
                        val avgMm = bucket.sumOf { hrPrecip.optDouble(it, 0.0) } / bucket.size
                        val maxP = bucket.maxOf { hrProb.optInt(it, 0) }
                        val mid = bucket[bucket.size / 2]
                        rList.add(DayRainSlot(lbl, max(avgMm, maxMm * 0.75), maxP))
                        val tVal = hrTemps.optDouble(mid, tempC.toDouble()).roundToInt()
                        val fVal = hrFeels.optDouble(mid, tVal.toDouble()).roundToInt()
                        tList.add(DayTempSlot(lbl, tVal, fVal))
                    }
                }
                if (rList.size == 8) rainSlots = rList
                if (tList.size == 8) tempSlots = tList
            }

            val rainWindow = rainSlots?.let { computeRainWindow(it) }
                ?: if (rainTotal >= 0.2) "Showers likely" else "Dry all day"

            daily.add(
                DailyForecastItem(
                    day = dayName,
                    date = dateStr,
                    condition = dc,
                    conditionLabel = dLabel,
                    lowC = lowC,
                    highC = highC,
                    rainChance = rainChance,
                    rainTotalMm = rainTotal,
                    rainWindow = rainWindow,
                    dayRainSlots = rainSlots,
                    dayTempSlots = tempSlots,
                )
            )
        }

        val road = deriveRoadCondition(currentRain, peak60m)
        val (headline, subtext) = deriveRainHeadline(nowcast60m, baseCity.name)

        return baseCity.copy(
            tempC = tempC,
            feelsLikeC = feelsLikeC,
            highC = daily.firstOrNull()?.highC ?: (tempC + 2),
            lowC = daily.firstOrNull()?.lowC ?: (tempC - 2),
            condition = condition,
            conditionLabel = condLabel,
            rainRateMmH = currentRain,
            rainSummaryHeadline = headline,
            rainSummarySubtext = subtext,
            roadCondition = road,
            wiperRecommendation = deriveWiper(max(currentRain, peak60m * 0.65)),
            drivingAdvisory = deriveDrivingAdvisory(road, visibilityKm, windGustKmh, tempC),
            visibilityKm = visibilityKm,
            windKmh = windKmh,
            windGustKmh = windGustKmh,
            windDirection = degToCompass(windDeg),
            humidity = humidity,
            dewPointC = dewPointC,
            nowcast60m = nowcast60m,
            hourly = if (hourly.isNotEmpty()) hourly else baseCity.hourly,
            daily = if (daily.isNotEmpty()) daily else baseCity.daily,
            dataSourceLabel = "Open-Meteo + RainViewer",
        )
    }

    // -------------------------------------------------------------------------
    // OpenWeatherMap Implementation (One Call 3.0 -> Seamless 2.5 Fallback)
    // -------------------------------------------------------------------------
    private fun fetchOpenWeatherMap(baseCity: WeatherCityData, apiKey: String): WeatherCityData {
        val encKey = URLEncoder.encode(apiKey, "UTF-8")
        val latStr = String.format(Locale.US, "%.4f", baseCity.lat)
        val lngStr = String.format(Locale.US, "%.4f", baseCity.lng)

        // 1. Try One Call 3.0 first
        val oneCallUrl =
            "https://api.openweathermap.org/data/3.0/onecall?lat=$latStr&lon=$lngStr&units=metric&appid=$encKey"
        val oneCallResp = httpGetText(oneCallUrl)
        if (oneCallResp.first in 200..299) {
            return parseOwmOneCall(JSONObject(oneCallResp.second), baseCity)
        }

        // 2. Fall back to Free OpenWeatherMap 2.5 (Current + 5-day/3h)
        val curUrl =
            "https://api.openweathermap.org/data/2.5/weather?lat=$latStr&lon=$lngStr&units=metric&appid=$encKey"
        val fcUrl =
            "https://api.openweathermap.org/data/2.5/forecast?lat=$latStr&lon=$lngStr&units=metric&appid=$encKey"
        val curResp = httpGetText(curUrl)
        val fcResp = httpGetText(fcUrl)

        if (curResp.first == 401 || fcResp.first == 401) {
            throw IllegalStateException("OpenWeatherMap API key was rejected.")
        }
        if (curResp.first !in 200..299 || fcResp.first !in 200..299) {
            throw IllegalStateException("OpenWeatherMap service unavailable (HTTP ${curResp.first}).")
        }

        return parseOwm25(JSONObject(curResp.second), JSONObject(fcResp.second), baseCity)
    }

    private fun parseOwmOneCall(root: JSONObject, baseCity: WeatherCityData): WeatherCityData {
        val cur = root.optJSONObject("current") ?: JSONObject()
        val tzOffset = root.optLong("timezone_offset", 0L)
        val w0 = cur.optJSONArray("weather")?.optJSONObject(0)
        val (condition, condLabel) = mapOwmCode(w0?.optInt("id", 803) ?: 803, w0?.optString("description"))

        val tempC = cur.optDouble("temp", baseCity.tempC.toDouble()).roundToInt()
        val feelsLikeC = cur.optDouble("feels_like", tempC.toDouble()).roundToInt()
        val humidity = cur.optInt("humidity", baseCity.humidity)
        val dewPointC = cur.optDouble("dew_point", computeDewPointC(tempC, humidity).toDouble()).roundToInt()
        val windMs = cur.optDouble("wind_speed", 3.0)
        val windKmh = (windMs * 3.6).roundToInt()
        val windGustKmh = (cur.optDouble("wind_gust", windMs * 1.35) * 3.6).roundToInt()
        val windDeg = cur.optDouble("wind_deg", 225.0)
        val visibilityKm = (cur.optDouble("visibility", 10000.0) / 1000.0).coerceIn(0.2, 30.0)
        val curRain1h = cur.optJSONObject("rain")?.optDouble("1h", 0.0) ?: 0.0

        val minutely = root.optJSONArray("minutely") ?: JSONArray()
        val nowcast60m = (0 until 12).map { i ->
            val minOff = i * 5
            var rate = curRain1h
            if (minutely.length() > 0) {
                val start = min(minutely.length() - 1, minOff)
                val end = min(minutely.length(), start + 5)
                var sum = 0.0
                var count = 0
                for (m in start until max(start + 1, end)) {
                    sum += minutely.optJSONObject(m)?.optDouble("precipitation", 0.0) ?: 0.0
                    count++
                }
                rate = if (count > 0) sum / count else curRain1h
            }
            val prob = if (rate >= 0.1) min(99, (50 + rate * 10).roundToInt()) else 10
            buildRainMinutePoint(minOff, rate, prob)
        }
        val peak60m = nowcast60m.maxOfOrNull { it.mmPerHour } ?: 0.0

        val hrArr = root.optJSONArray("hourly") ?: JSONArray()
        val hhFmt = SimpleDateFormat("HH:00", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }

        val hourly = mutableListOf<HourlyForecastItem>()
        for (i in 0 until min(5, hrArr.length())) {
            val h = hrArr.getJSONObject(i)
            val dtMs = (h.optLong("dt", 0L) + tzOffset) * 1000L
            val hw = h.optJSONArray("weather")?.optJSONObject(0)
            val (hc, _) = mapOwmCode(hw?.optInt("id", 803) ?: 803, null)
            hourly.add(
                HourlyForecastItem(
                    time = if (i == 0) "Now" else hhFmt.format(Date(dtMs)),
                    tempC = h.optDouble("temp", tempC.toDouble()).roundToInt(),
                    condition = hc,
                    rainChance = (h.optDouble("pop", 0.0) * 100).roundToInt(),
                    rainMm = h.optJSONObject("rain")?.optDouble("1h", 0.0) ?: 0.0,
                )
            )
        }

        val dyArr = root.optJSONArray("daily") ?: JSONArray()
        val daily = mutableListOf<DailyForecastItem>()
        for (i in 0 until min(7, dyArr.length())) {
            val d = dyArr.getJSONObject(i)
            val dKey = dateFmt.format(Date((d.optLong("dt", 0L) + tzOffset) * 1000L))
            val (dayName, dateStr) = formatDayShort(dKey, i)
            val dw = d.optJSONArray("weather")?.optJSONObject(0)
            val (dc, dLabel) = mapOwmCode(dw?.optInt("id", 803) ?: 803, dw?.optString("description"))
            val tObj = d.optJSONObject("temp") ?: JSONObject()
            val rainTotal = max(0.0, d.optDouble("rain", 0.0))
            val rainChance = (d.optDouble("pop", 0.0) * 100).roundToInt()
            daily.add(
                DailyForecastItem(
                    day = dayName,
                    date = dateStr,
                    condition = dc,
                    conditionLabel = dLabel,
                    lowC = tObj.optDouble("min", (tempC - 3).toDouble()).roundToInt(),
                    highC = tObj.optDouble("max", (tempC + 3).toDouble()).roundToInt(),
                    rainChance = rainChance,
                    rainTotalMm = rainTotal,
                    rainWindow = if (rainTotal >= 0.2) "Showers likely" else "Dry all day",
                )
            )
        }

        val road = deriveRoadCondition(curRain1h, peak60m)
        val (headline, subtext) = deriveRainHeadline(nowcast60m, baseCity.name)

        return baseCity.copy(
            tempC = tempC,
            feelsLikeC = feelsLikeC,
            highC = daily.firstOrNull()?.highC ?: (tempC + 2),
            lowC = daily.firstOrNull()?.lowC ?: (tempC - 2),
            condition = condition,
            conditionLabel = condLabel,
            rainRateMmH = max(curRain1h, nowcast60m.firstOrNull()?.mmPerHour ?: 0.0),
            rainSummaryHeadline = headline,
            rainSummarySubtext = subtext,
            roadCondition = road,
            wiperRecommendation = deriveWiper(max(curRain1h, peak60m * 0.65)),
            drivingAdvisory = deriveDrivingAdvisory(road, visibilityKm, windGustKmh, tempC),
            visibilityKm = visibilityKm,
            windKmh = windKmh,
            windGustKmh = windGustKmh,
            windDirection = degToCompass(windDeg),
            humidity = humidity,
            dewPointC = dewPointC,
            nowcast60m = nowcast60m,
            hourly = if (hourly.isNotEmpty()) hourly else baseCity.hourly,
            daily = if (daily.isNotEmpty()) daily else baseCity.daily,
            dataSourceLabel = "OpenWeatherMap 3.0",
        )
    }

    private fun parseOwm25(cur: JSONObject, fc: JSONObject, baseCity: WeatherCityData): WeatherCityData {
        val main = cur.optJSONObject("main") ?: JSONObject()
        val wind = cur.optJSONObject("wind") ?: JSONObject()
        val w0 = cur.optJSONArray("weather")?.optJSONObject(0)
        val (condition, condLabel) = mapOwmCode(w0?.optInt("id", 803) ?: 803, w0?.optString("description"))

        val tempC = main.optDouble("temp", baseCity.tempC.toDouble()).roundToInt()
        val feelsLikeC = main.optDouble("feels_like", tempC.toDouble()).roundToInt()
        val humidity = main.optInt("humidity", baseCity.humidity)
        val dewPointC = computeDewPointC(tempC, humidity)
        val windMs = wind.optDouble("speed", 3.0)
        val windKmh = (windMs * 3.6).roundToInt()
        val windGustKmh = (wind.optDouble("gust", windMs * 1.35) * 3.6).roundToInt()
        val windDeg = wind.optDouble("deg", 225.0)
        val visibilityKm = (cur.optDouble("visibility", 10000.0) / 1000.0).coerceIn(0.2, 30.0)
        val curRain1h = cur.optJSONObject("rain")?.optDouble("1h", 0.0) ?: 0.0
        val tzOffset = cur.optLong("timezone", 0L)

        val list = fc.optJSONArray("list") ?: JSONArray()
        val firstFcRain = (list.optJSONObject(0)?.optJSONObject("rain")?.optDouble("3h", 0.0) ?: 0.0) / 3.0
        val firstPop = ((list.optJSONObject(0)?.optDouble("pop", 0.0) ?: 0.0) * 60).roundToInt()

        val nowcast60m = (0 until 12).map { i ->
            val t = i / 11.0
            val rate = max(0.0, curRain1h * (1.0 - t * 0.6) + firstFcRain * (t * 0.6))
            val prob = if (rate >= 0.1) min(95, (45 + rate * 10).roundToInt()) else firstPop
            buildRainMinutePoint(i * 5, rate, prob)
        }
        val peak60m = nowcast60m.maxOfOrNull { it.mmPerHour } ?: 0.0

        val hhFmt = SimpleDateFormat("HH:00", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }

        val hourly = mutableListOf<HourlyForecastItem>()
        val byDate = LinkedHashMap<String, MutableList<JSONObject>>()
        for (i in 0 until list.length()) {
            val item = list.getJSONObject(i)
            val dtMs = (item.optLong("dt", 0L) + tzOffset) * 1000L
            val dKey = dateFmt.format(Date(dtMs))
            byDate.getOrPut(dKey) { mutableListOf() }.add(item)

            if (i < 5) {
                val m = item.optJSONObject("main") ?: JSONObject()
                val iw = item.optJSONArray("weather")?.optJSONObject(0)
                val (hc, _) = mapOwmCode(iw?.optInt("id", 803) ?: 803, null)
                val r3h = item.optJSONObject("rain")?.optDouble("3h", 0.0) ?: 0.0
                hourly.add(
                    HourlyForecastItem(
                        time = if (i == 0) "Now" else hhFmt.format(Date(dtMs)),
                        tempC = m.optDouble("temp", tempC.toDouble()).roundToInt(),
                        condition = hc,
                        rainChance = (item.optDouble("pop", 0.0) * 100).roundToInt(),
                        rainMm = r3h / 3.0,
                    )
                )
            }
        }

        val daily = byDate.entries.take(7).mapIndexed { idx, (dKey, entries) ->
            val (dayName, dateStr) = formatDayShort(dKey, idx)
            val temps = entries.map { it.optJSONObject("main")?.optDouble("temp", tempC.toDouble()) ?: tempC.toDouble() }
            val lowC = (temps.minOrNull() ?: (tempC - 3.0)).roundToInt()
            val highC = (temps.maxOrNull() ?: (tempC + 3.0)).roundToInt()
            val rainTotal = entries.sumOf { it.optJSONObject("rain")?.optDouble("3h", 0.0) ?: 0.0 }
            val rainChance = ((entries.maxOfOrNull { it.optDouble("pop", 0.0) } ?: 0.0) * 100).roundToInt()
            val mid = entries[entries.size / 2]
            val dw = mid.optJSONArray("weather")?.optJSONObject(0)
            val (dc, dLabel) = mapOwmCode(dw?.optInt("id", 803) ?: 803, dw?.optString("description"))

            val rSlots = if (entries.size >= 6) {
                entries.take(8).map { e ->
                    val lbl = hhFmt.format(Date((e.optLong("dt", 0L) + tzOffset) * 1000L))
                    val r3h = e.optJSONObject("rain")?.optDouble("3h", 0.0) ?: 0.0
                    DayRainSlot(lbl, r3h / 3.0, (e.optDouble("pop", 0.0) * 100).roundToInt())
                }
            } else null

            val tSlots = if (entries.size >= 6) {
                entries.take(8).map { e ->
                    val lbl = hhFmt.format(Date((e.optLong("dt", 0L) + tzOffset) * 1000L))
                    val m = e.optJSONObject("main") ?: JSONObject()
                    val t = m.optDouble("temp", tempC.toDouble()).roundToInt()
                    val fl = m.optDouble("feels_like", t.toDouble()).roundToInt()
                    DayTempSlot(lbl, t, fl)
                }
            } else null

            DailyForecastItem(
                day = dayName,
                date = dateStr,
                condition = dc,
                conditionLabel = dLabel,
                lowC = lowC,
                highC = highC,
                rainChance = rainChance,
                rainTotalMm = rainTotal,
                rainWindow = rSlots?.let { computeRainWindow(it) } ?: if (rainTotal >= 0.2) "Showers likely" else "Dry all day",
                dayRainSlots = rSlots,
                dayTempSlots = tSlots,
            )
        }

        val road = deriveRoadCondition(curRain1h, peak60m)
        val (headline, subtext) = deriveRainHeadline(nowcast60m, baseCity.name)

        return baseCity.copy(
            tempC = tempC,
            feelsLikeC = feelsLikeC,
            highC = daily.firstOrNull()?.highC ?: main.optDouble("temp_max", (tempC + 2).toDouble()).roundToInt(),
            lowC = daily.firstOrNull()?.lowC ?: main.optDouble("temp_min", (tempC - 2).toDouble()).roundToInt(),
            condition = condition,
            conditionLabel = condLabel,
            rainRateMmH = max(curRain1h, nowcast60m.firstOrNull()?.mmPerHour ?: 0.0),
            rainSummaryHeadline = headline,
            rainSummarySubtext = subtext,
            roadCondition = road,
            wiperRecommendation = deriveWiper(max(curRain1h, peak60m * 0.65)),
            drivingAdvisory = deriveDrivingAdvisory(road, visibilityKm, windGustKmh, tempC),
            visibilityKm = visibilityKm,
            windKmh = windKmh,
            windGustKmh = windGustKmh,
            windDirection = degToCompass(windDeg),
            humidity = humidity,
            dewPointC = dewPointC,
            nowcast60m = nowcast60m,
            hourly = if (hourly.isNotEmpty()) hourly else baseCity.hourly,
            daily = if (daily.isNotEmpty()) daily else baseCity.daily,
            dataSourceLabel = "OpenWeatherMap 2.5",
        )
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------
    private fun httpGetText(urlString: String): Pair<Int, String> {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "OneUiAutoWeather/1.1")
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.use { BufferedReader(InputStreamReader(it)).readText() } ?: ""
            code to text
        } finally {
            conn.disconnect()
        }
    }

    private fun downloadBitmap(urlString: String): Bitmap? {
        return runCatching {
            val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5000
                readTimeout = 7000
                setRequestProperty("User-Agent", "OneUiAutoWeather/1.1")
            }
            try {
                if (conn.responseCode in 200..299) {
                    conn.inputStream.use { BitmapFactory.decodeStream(it) }
                } else {
                    null
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private fun latLngToTile(lat: Double, lng: Double, zoom: Int): Pair<Double, Double> {
        val n = 2.0.pow(zoom)
        val latRad = lat * PI / 180.0
        val tx = ((lng + 180.0) / 360.0) * n
        val ty = ((1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0) * n
        return tx to ty
    }

    private fun degToCompass(deg: Double): String {
        val norm = ((deg % 360.0) + 360.0) % 360.0
        return COMPASS_DIRS[(norm / 22.5).roundToInt() % 16]
    }

    private fun computeDewPointC(tempC: Int, humidity: Int): Int {
        val rh = humidity.coerceIn(5, 100) / 100.0
        val a = 17.27
        val b = 237.7
        val alpha = (a * tempC) / (b + tempC) + ln(rh)
        return ((b * alpha) / (a - alpha)).roundToInt()
    }

    private fun mapWmoCode(code: Int): Pair<WeatherCondition, String> = when {
        code == 0 -> WeatherCondition.CLEAR to "Clear Skies"
        code == 1 || code == 2 -> WeatherCondition.PARTLY_CLOUDY to "Partly Cloudy"
        code == 3 -> WeatherCondition.CLOUDY to "Overcast"
        code == 45 || code == 48 -> WeatherCondition.FOG to "Fog & Mist"
        code in 51..57 -> WeatherCondition.DRIZZLE to "Light Drizzle"
        code == 61 || code == 63 || code == 80 || code == 81 -> WeatherCondition.RAIN to "Steady Rain"
        code == 65 || code == 66 || code == 67 || code == 82 -> WeatherCondition.HEAVY_RAIN to "Heavy Rain"
        code in 71..77 || code == 85 || code == 86 -> WeatherCondition.DRIZZLE to "Wintry Mix"
        code >= 95 -> WeatherCondition.THUNDERSTORM to "Thunderstorm"
        else -> WeatherCondition.CLOUDY to "Cloudy"
    }

    private fun mapOwmCode(id: Int, desc: String?): Pair<WeatherCondition, String> {
        val label = desc?.split(" ")?.joinToString(" ") { w ->
            w.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
        }.orEmpty()
        return when {
            id in 200..299 -> WeatherCondition.THUNDERSTORM to label.ifEmpty { "Thunderstorm" }
            id in 300..399 -> WeatherCondition.DRIZZLE to label.ifEmpty { "Light Drizzle" }
            id == 500 || id == 501 || id == 520 || id == 521 -> WeatherCondition.RAIN to label.ifEmpty { "Rain Showers" }
            id in 502..599 -> WeatherCondition.HEAVY_RAIN to label.ifEmpty { "Heavy Rain" }
            id in 600..699 -> WeatherCondition.DRIZZLE to label.ifEmpty { "Snow / Mix" }
            id in 700..799 -> WeatherCondition.FOG to label.ifEmpty { "Fog & Haze" }
            id == 800 -> WeatherCondition.CLEAR to label.ifEmpty { "Clear Skies" }
            id == 801 || id == 802 -> WeatherCondition.PARTLY_CLOUDY to label.ifEmpty { "Partly Cloudy" }
            else -> WeatherCondition.CLOUDY to label.ifEmpty { "Overcast" }
        }
    }

    private fun buildRainMinutePoint(offset: Int, rate: Double, prob: Int): RainMinutePoint {
        val intensity = when {
            rate < 0.15 -> "Dry"
            rate < 2.2 -> "Light Rain"
            rate < 6.5 -> "Moderate Rain"
            else -> "Heavy Rain"
        }
        return RainMinutePoint(
            minuteOffset = offset,
            label = if (offset == 0) "Now" else "+$offset min",
            mmPerHour = rate,
            probability = prob,
            intensityLabel = intensity,
            wiperSpeed = deriveWiper(rate),
        )
    }

    private fun deriveWiper(rate: Double): String = when {
        rate < 0.15 -> "Off"
        rate < 2.2 -> "Intermittent"
        rate < 6.5 -> "Normal"
        else -> "High"
    }

    private fun deriveRoadCondition(curRate: Double, peak60m: Double): String {
        val eff = max(curRate, peak60m * 0.75)
        return when {
            eff >= 7.0 -> "Standing Water"
            eff >= 1.8 -> "Wet"
            eff >= 0.15 -> "Damp"
            else -> "Dry"
        }
    }

    private fun deriveRainHeadline(nowcast: List<RainMinutePoint>, cityName: String): Pair<String, String> {
        val cur = nowcast.firstOrNull()?.mmPerHour ?: 0.0
        val peakPt = nowcast.maxByOrNull { it.mmPerHour }
        val peak = peakPt?.mmPerHour ?: 0.0
        if (peak < 0.15) {
            return "No rain expected this hour" to "Dry pavement expected across $cityName for the next 60 minutes."
        }
        if (cur < 0.15) {
            val startMin = nowcast.firstOrNull { it.mmPerHour >= 0.15 }?.minuteOffset ?: 15
            return "Rain starting in $startMin min" to
                String.format(Locale.US, "Peaking around %.1f mm/h near +%dm.", peak, peakPt?.minuteOffset ?: 30)
        }
        val endPt = nowcast.drop(1).firstOrNull { it.mmPerHour < 0.15 }
        if (endPt != null) {
            val prefix = if (cur >= 2.2) "Rain" else "Light rain"
            return "$prefix ending in ${endPt.minuteOffset} min" to
                String.format(Locale.US, "Tapering from %.1f mm/h; drier roads after +%dm.", cur, endPt.minuteOffset)
        }
        return (if (peak >= 6.5) "Heavy rain for the next hour" else "Steady rain for the next hour") to
            String.format(Locale.US, "Continuous rainfall peaking around %.1f mm/h across %s.", peak, cityName)
    }

    private fun deriveDrivingAdvisory(road: String, visKm: Double, gustKmh: Int, tempC: Int): String = when {
        tempC <= 1 && road != "Dry" -> "Near-freezing wet roads; watch for black ice on bridges."
        road == "Standing Water" -> "Heavy spray and pooling risk; reduce expressway speed."
        visKm < 3.5 -> String.format(Locale.US, "Reduced visibility (%.1f km); use dipped headlights.", visKm)
        gustKmh >= 45 -> "Strong crosswind gusts up to $gustKmh km/h on bridges and open roads."
        road == "Wet" -> "Wet tarmac with moderate spray; allow extra braking distance."
        road == "Damp" -> "Slightly slick road markings; intermittent wipers recommended."
        else -> "Good driving visibility and dry road surface along main routes."
    }

    private fun computeRainWindow(slots: List<DayRainSlot>): String {
        val wet = slots.filter { it.mmPerHour >= 0.12 || it.rainChance >= 45 }
        return when {
            wet.isEmpty() -> "Dry all day"
            wet.size >= 6 -> "Most of day"
            wet.size == 1 -> "Around ${wet.first().hourLabel}"
            else -> "${wet.first().hourLabel} – ${wet.last().hourLabel}"
        }
    }

    private fun formatDayShort(isoDate: String, idx: Int): Pair<String, String> {
        val parsed = runCatching {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(isoDate)
        }.getOrNull() ?: Date(System.currentTimeMillis() + idx * 86_400_000L)
        val dayName = if (idx == 0) "Today" else SimpleDateFormat("EEE", Locale.US).format(parsed)
        val dateStr = SimpleDateFormat("MMM d", Locale.US).format(parsed)
        return dayName to dateStr
    }
}
