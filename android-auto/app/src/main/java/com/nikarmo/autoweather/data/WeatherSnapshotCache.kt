package com.nikarmo.autoweather.data

import android.content.Context
import kotlin.math.abs
import org.json.JSONArray
import org.json.JSONObject

/**
 * Offline-first weather snapshot cache persisted in SharedPreferences.
 * Allows the phone app, home screen widgets, and Android Auto to launch instantaneously
 * with the last real fetched weather, 60-min nowcast, 7-day forecast, and IMGW warnings
 * even in underground garages or cellular dead zones.
 */
object WeatherSnapshotCache {
    private const val PREFS_NAME = "oneui_auto_weather_snapshots_v1"
    private const val KEY_SNAPSHOTS_MAP = "city_snapshots_json"
    private const val MAX_CACHED_CITIES = 10
    private const val MAX_SNAPSHOT_AGE_MS = 24L * 60L * 60L * 1000L

    fun saveCitySnapshot(context: Context, city: WeatherCityData) {
        if (city.lastUpdatedMs <= 0L) return
        runCatching {
            val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val root = runCatching {
                JSONObject(sp.getString(KEY_SNAPSHOTS_MAP, "{}") ?: "{}")
            }.getOrDefault(JSONObject())

            root.put(city.id, encodeCity(city))

            // Keep cache compact (evict oldest entries beyond MAX_CACHED_CITIES)
            if (root.length() > MAX_CACHED_CITIES) {
                val keysWithTime = mutableListOf<Pair<String, Long>>()
                val iter = root.keys()
                while (iter.hasNext()) {
                    val k = iter.next()
                    val ts = root.optJSONObject(k)?.optLong("lastUpdatedMs", 0L) ?: 0L
                    keysWithTime.add(k to ts)
                }
                keysWithTime.sortBy { it.second }
                val toRemove = keysWithTime.size - MAX_CACHED_CITIES
                for (i in 0 until toRemove) {
                    root.remove(keysWithTime[i].first)
                }
            }

            sp.edit().putString(KEY_SNAPSHOTS_MAP, root.toString()).apply()
        }
    }

    fun restoreCachedCities(
        context: Context,
        baseList: List<WeatherCityData>,
    ): List<WeatherCityData> {
        return runCatching {
            val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val raw = sp.getString(KEY_SNAPSHOTS_MAP, null) ?: return baseList
            val root = JSONObject(raw)
            val nowMs = System.currentTimeMillis()
            baseList.map { base ->
                val obj = root.optJSONObject(base.id)
                if (obj != null) {
                    val decoded = decodeCity(obj, base)
                    val ageOk = decoded != null && decoded.lastUpdatedMs > 0L && (nowMs - decoded.lastUpdatedMs) <= MAX_SNAPSHOT_AGE_MS
                    val coordOk = decoded != null && abs(decoded.lat - base.lat) < 0.05 && abs(decoded.lng - base.lng) < 0.06
                    if (ageOk && coordOk && decoded != null) decoded else base
                } else {
                    base
                }
            }
        }.getOrDefault(baseList)
    }

    private fun encodeCity(city: WeatherCityData): JSONObject {
        val obj = JSONObject()
        obj.put("id", city.id)
        obj.put("name", city.name)
        obj.put("region", city.region)
        obj.put("routeCorridor", city.routeCorridor)
        obj.put("lat", city.lat)
        obj.put("lng", city.lng)
        obj.put("tempC", city.tempC)
        obj.put("feelsLikeC", city.feelsLikeC)
        obj.put("highC", city.highC)
        obj.put("lowC", city.lowC)
        obj.put("condition", city.condition.name)
        obj.put("conditionLabel", city.conditionLabel)
        obj.put("rainRateMmH", city.rainRateMmH)
        obj.put("rainSummaryHeadline", city.rainSummaryHeadline)
        obj.put("rainSummarySubtext", city.rainSummarySubtext)
        obj.put("roadCondition", city.roadCondition)
        obj.put("wiperRecommendation", city.wiperRecommendation)
        obj.put("drivingAdvisory", city.drivingAdvisory)
        obj.put("visibilityKm", city.visibilityKm)
        obj.put("windKmh", city.windKmh)
        obj.put("windGustKmh", city.windGustKmh)
        obj.put("windDirection", city.windDirection)
        obj.put("humidity", city.humidity)
        obj.put("dewPointC", city.dewPointC)
        obj.put("dataSourceLabel", city.dataSourceLabel)
        obj.put("isCurrentLocation", city.isCurrentLocation)
        obj.put("pressureHpa", city.pressureHpa)
        obj.put("pressureTrend", city.pressureTrend)
        obj.put("isDay", city.isDay)
        obj.put("sunriseTime", city.sunriseTime)
        obj.put("sunsetTime", city.sunsetTime)
        if (city.daylightMinutesLeft != null) obj.put("daylightMinutesLeft", city.daylightMinutesLeft)
        if (city.daylightProgress != null) obj.put("daylightProgress", city.daylightProgress.toDouble())
        obj.put("capeJkg", city.capeJkg)
        obj.put("lastUpdatedMs", city.lastUpdatedMs)

        val nowcastArr = JSONArray()
        for (pt in city.nowcast60m) {
            nowcastArr.put(
                JSONObject().apply {
                    put("minuteOffset", pt.minuteOffset)
                    put("label", pt.label)
                    put("mmPerHour", pt.mmPerHour)
                    put("probability", pt.probability)
                    put("intensityLabel", pt.intensityLabel)
                    put("wiperSpeed", pt.wiperSpeed)
                }
            )
        }
        obj.put("nowcast60m", nowcastArr)

        val hourlyArr = JSONArray()
        for (hr in city.hourly.take(12)) {
            hourlyArr.put(
                JSONObject().apply {
                    put("time", hr.time)
                    put("tempC", hr.tempC)
                    put("condition", hr.condition.name)
                    put("rainChance", hr.rainChance)
                    put("rainMm", hr.rainMm)
                    put("windKmh", hr.windKmh)
                    hr.gustKmh?.let { put("gustKmh", it) }
                    hr.visibilityKm?.let { put("visibilityKm", it) }
                    hr.roadWet?.let { put("roadWet", it) }
                }
            )
        }
        obj.put("hourly", hourlyArr)

        val dailyArr = JSONArray()
        for (d in city.daily.take(7)) {
            val dObj = JSONObject().apply {
                put("day", d.day)
                put("date", d.date)
                put("condition", d.condition.name)
                put("conditionLabel", d.conditionLabel)
                put("lowC", d.lowC)
                put("highC", d.highC)
                put("rainChance", d.rainChance)
                put("rainTotalMm", d.rainTotalMm)
                put("rainWindow", d.rainWindow)
                put("windKmh", d.windKmh)
            }
            val rSlots = d.dayRainSlots
            if (rSlots != null && rSlots.isNotEmpty()) {
                val rArr = JSONArray()
                for (s in rSlots) {
                    rArr.put(
                        JSONObject().apply {
                            put("h", s.hourLabel)
                            put("m", s.mmPerHour)
                            put("p", s.rainChance)
                        }
                    )
                }
                dObj.put("dayRainSlots", rArr)
            }
            val tSlots = d.dayTempSlots
            if (tSlots != null && tSlots.isNotEmpty()) {
                val tArr = JSONArray()
                for (s in tSlots) {
                    tArr.put(
                        JSONObject().apply {
                            put("h", s.hourLabel)
                            put("t", s.tempC)
                            put("f", s.feelsLikeC)
                        }
                    )
                }
                dObj.put("dayTempSlots", tArr)
            }
            dailyArr.put(dObj)
        }
        obj.put("daily", dailyArr)

        val warnArr = JSONArray()
        for (w in city.imgwWarnings) {
            warnArr.put(
                JSONObject().apply {
                    put("id", w.id)
                    put("event", w.event)
                    put("level", w.level)
                    put("probability", w.probability)
                    put("validFrom", w.validFrom)
                    put("validTo", w.validTo)
                    put("validFromShort", w.validFromShort)
                    put("validToShort", w.validToShort)
                    put("description", w.description)
                    put("comment", w.comment)
                    put("office", w.office)
                }
            )
        }
        obj.put("imgwWarnings", warnArr)

        val aq = city.airQuality
        if (aq != null) {
            obj.put(
                "airQuality",
                JSONObject().apply {
                    put("level", aq.level)
                    put("labelPl", aq.labelPl)
                    put("labelEn", aq.labelEn)
                    if (aq.eaqi != null) put("eaqi", aq.eaqi)
                    if (aq.pm25 != null) put("pm25", aq.pm25)
                    if (aq.pm10 != null) put("pm10", aq.pm10)
                    put("source", aq.source)
                    put("stationName", aq.stationName)
                    if (aq.pollenLevel != null) put("pollenLevel", aq.pollenLevel)
                    if (aq.pollenLabelPl.isNotEmpty()) put("pollenLabelPl", aq.pollenLabelPl)
                    if (aq.pollenLabelEn.isNotEmpty()) put("pollenLabelEn", aq.pollenLabelEn)
                    if (aq.dominantPollenPl.isNotEmpty()) put("dominantPollenPl", aq.dominantPollenPl)
                    if (aq.dominantPollenEn.isNotEmpty()) put("dominantPollenEn", aq.dominantPollenEn)
                    if (aq.dominantPollenGrains != null) put("dominantPollenGrains", aq.dominantPollenGrains)
                }
            )
        }

        return obj
    }

    private fun decodeCity(obj: JSONObject, fallback: WeatherCityData): WeatherCityData? {
        return runCatching {
            val cond = runCatching {
                WeatherCondition.valueOf(obj.optString("condition", fallback.condition.name))
            }.getOrDefault(fallback.condition)

            val nowcastArr = obj.optJSONArray("nowcast60m")
            val nowcast = mutableListOf<RainMinutePoint>()
            if (nowcastArr != null) {
                for (i in 0 until nowcastArr.length()) {
                    val p = nowcastArr.optJSONObject(i) ?: continue
                    nowcast.add(
                        RainMinutePoint(
                            minuteOffset = p.optInt("minuteOffset", i * 5),
                            label = p.optString("label", if (i == 0) "Now" else "+${i * 5}m"),
                            mmPerHour = p.optDouble("mmPerHour", 0.0),
                            probability = p.optInt("probability", 0),
                            intensityLabel = p.optString("intensityLabel", "Dry"),
                            wiperSpeed = p.optString("wiperSpeed", "Off"),
                        )
                    )
                }
            }

            val hourlyArr = obj.optJSONArray("hourly")
            val hourly = mutableListOf<HourlyForecastItem>()
            if (hourlyArr != null) {
                for (i in 0 until hourlyArr.length()) {
                    val h = hourlyArr.optJSONObject(i) ?: continue
                    val hc = runCatching {
                        WeatherCondition.valueOf(h.optString("condition", "CLOUDY"))
                    }.getOrDefault(WeatherCondition.CLOUDY)
                    hourly.add(
                        HourlyForecastItem(
                            time = h.optString("time", ""),
                            tempC = h.optInt("tempC", fallback.tempC),
                            condition = hc,
                            rainChance = h.optInt("rainChance", 0),
                            rainMm = h.optDouble("rainMm", 0.0),
                            windKmh = h.optInt("windKmh", 14),
                            gustKmh = if (h.has("gustKmh")) h.optInt("gustKmh") else null,
                            visibilityKm = if (h.has("visibilityKm")) h.optDouble("visibilityKm") else null,
                            roadWet = if (h.has("roadWet")) h.optBoolean("roadWet") else null,
                        )
                    )
                }
            }

            val dailyArr = obj.optJSONArray("daily")
            val daily = mutableListOf<DailyForecastItem>()
            if (dailyArr != null) {
                for (i in 0 until dailyArr.length()) {
                    val d = dailyArr.optJSONObject(i) ?: continue
                    val dc = runCatching {
                        WeatherCondition.valueOf(d.optString("condition", "CLOUDY"))
                    }.getOrDefault(WeatherCondition.CLOUDY)
                    val rArr = d.optJSONArray("dayRainSlots")
                    val rSlots = if (rArr != null && rArr.length() > 0) {
                        val list = mutableListOf<DayRainSlot>()
                        for (j in 0 until rArr.length()) {
                            val s = rArr.optJSONObject(j) ?: continue
                            list.add(DayRainSlot(s.optString("h", "00:00"), s.optDouble("m", 0.0), s.optInt("p", 0)))
                        }
                        list
                    } else {
                        null
                    }
                    val tArr = d.optJSONArray("dayTempSlots")
                    val tSlots = if (tArr != null && tArr.length() > 0) {
                        val list = mutableListOf<DayTempSlot>()
                        for (j in 0 until tArr.length()) {
                            val s = tArr.optJSONObject(j) ?: continue
                            list.add(DayTempSlot(s.optString("h", "00:00"), s.optInt("t", 10), s.optInt("f", 10)))
                        }
                        list
                    } else {
                        null
                    }
                    daily.add(
                        DailyForecastItem(
                            day = d.optString("day", "Day"),
                            date = d.optString("date", ""),
                            condition = dc,
                            conditionLabel = d.optString("conditionLabel", "Cloudy"),
                            lowC = d.optInt("lowC", 5),
                            highC = d.optInt("highC", 12),
                            rainChance = d.optInt("rainChance", 0),
                            rainTotalMm = d.optDouble("rainTotalMm", 0.0),
                            rainWindow = d.optString("rainWindow", "Dry all day"),
                            dayRainSlots = rSlots,
                            dayTempSlots = tSlots,
                            windKmh = d.optInt("windKmh", 18),
                        )
                    )
                }
            }

            val warnArr = obj.optJSONArray("imgwWarnings")
            val warnings = mutableListOf<ImgwWarning>()
            if (warnArr != null) {
                for (i in 0 until warnArr.length()) {
                    val w = warnArr.optJSONObject(i) ?: continue
                    warnings.add(
                        ImgwWarning(
                            id = w.optString("id", ""),
                            event = w.optString("event", ""),
                            level = w.optInt("level", 1),
                            probability = w.optInt("probability", 80),
                            validFrom = w.optString("validFrom", ""),
                            validTo = w.optString("validTo", ""),
                            validFromShort = w.optString("validFromShort", ""),
                            validToShort = w.optString("validToShort", ""),
                            description = w.optString("description", ""),
                            comment = w.optString("comment", ""),
                            office = w.optString("office", ""),
                        )
                    )
                }
            }

            val aqObj = obj.optJSONObject("airQuality")
            val aq = if (aqObj != null) {
                AirQualityInfo(
                    level = aqObj.optInt("level", 1),
                    labelPl = aqObj.optString("labelPl", "Dobry"),
                    labelEn = aqObj.optString("labelEn", "Good"),
                    eaqi = if (aqObj.has("eaqi")) aqObj.optInt("eaqi") else null,
                    pm25 = if (aqObj.has("pm25")) aqObj.optDouble("pm25") else null,
                    pm10 = if (aqObj.has("pm10")) aqObj.optDouble("pm10") else null,
                    source = aqObj.optString("source", "Open-Meteo"),
                    stationName = aqObj.optString("stationName", ""),
                    pollenLevel = if (aqObj.has("pollenLevel")) aqObj.optInt("pollenLevel") else null,
                    pollenLabelPl = aqObj.optString("pollenLabelPl", ""),
                    pollenLabelEn = aqObj.optString("pollenLabelEn", ""),
                    dominantPollenPl = aqObj.optString("dominantPollenPl", ""),
                    dominantPollenEn = aqObj.optString("dominantPollenEn", ""),
                    dominantPollenGrains = if (aqObj.has("dominantPollenGrains")) aqObj.optInt("dominantPollenGrains") else null,
                )
            } else {
                null
            }

            val dlMin = if (obj.has("daylightMinutesLeft")) obj.optInt("daylightMinutesLeft") else null
            val dlProg = if (obj.has("daylightProgress")) obj.optDouble("daylightProgress").toFloat() else null

            fallback.copy(
                name = obj.optString("name", fallback.name),
                region = obj.optString("region", fallback.region),
                routeCorridor = obj.optString("routeCorridor", fallback.routeCorridor),
                lat = obj.optDouble("lat", fallback.lat),
                lng = obj.optDouble("lng", fallback.lng),
                tempC = obj.optInt("tempC", fallback.tempC),
                feelsLikeC = obj.optInt("feelsLikeC", fallback.feelsLikeC),
                highC = obj.optInt("highC", fallback.highC),
                lowC = obj.optInt("lowC", fallback.lowC),
                condition = cond,
                conditionLabel = obj.optString("conditionLabel", fallback.conditionLabel),
                rainRateMmH = obj.optDouble("rainRateMmH", fallback.rainRateMmH),
                rainSummaryHeadline = obj.optString("rainSummaryHeadline", fallback.rainSummaryHeadline),
                rainSummarySubtext = obj.optString("rainSummarySubtext", fallback.rainSummarySubtext),
                roadCondition = obj.optString("roadCondition", fallback.roadCondition),
                wiperRecommendation = obj.optString("wiperRecommendation", fallback.wiperRecommendation),
                drivingAdvisory = obj.optString("drivingAdvisory", fallback.drivingAdvisory),
                visibilityKm = obj.optDouble("visibilityKm", fallback.visibilityKm),
                windKmh = obj.optInt("windKmh", fallback.windKmh),
                windGustKmh = obj.optInt("windGustKmh", fallback.windGustKmh),
                windDirection = obj.optString("windDirection", fallback.windDirection),
                humidity = obj.optInt("humidity", fallback.humidity),
                dewPointC = obj.optInt("dewPointC", fallback.dewPointC),
                nowcast60m = if (nowcast.isNotEmpty()) nowcast else fallback.nowcast60m,
                hourly = if (hourly.isNotEmpty()) hourly else fallback.hourly,
                daily = if (daily.isNotEmpty()) daily else fallback.daily,
                dataSourceLabel = obj.optString("dataSourceLabel", fallback.dataSourceLabel),
                isCurrentLocation = obj.optBoolean("isCurrentLocation", fallback.isCurrentLocation),
                pressureHpa = obj.optInt("pressureHpa", fallback.pressureHpa),
                pressureTrend = obj.optString("pressureTrend", fallback.pressureTrend),
                imgwWarnings = warnings,
                airQuality = aq,
                isDay = obj.optBoolean("isDay", fallback.isDay),
                sunriseTime = obj.optString("sunriseTime", fallback.sunriseTime),
                sunsetTime = obj.optString("sunsetTime", fallback.sunsetTime),
                daylightMinutesLeft = dlMin,
                daylightProgress = dlProg,
                capeJkg = obj.optInt("capeJkg", fallback.capeJkg),
                lastUpdatedMs = obj.optLong("lastUpdatedMs", 0L),
            )
        }.getOrNull()
    }
}
