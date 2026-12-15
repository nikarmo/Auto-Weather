package com.nikarmo.autoweather.data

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
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import org.json.JSONArray
import org.json.JSONObject

data class LiveRadarFrame(
    val bitmap: Bitmap,
    val label: String,
    val isNowcast: Boolean = false,
)

data class LiveRadarBitmapBundle(
    val bitmap: Bitmap,
    val provider: WeatherProvider,
    val isDark: Boolean,
    val frameLabel: String,
    val cityId: String,
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    val tileZoom: Int = 7,
    val frames: List<LiveRadarFrame> = emptyList(),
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
    private val SAFE_IMGW_INCA_LAYER = Regex("^inca-prec-0-sfc-\\d{8}T\\d{6}Z$")
    private val IMGW_TMS_INCA_REGEX = Regex("""title="(inca-prec-0-sfc-\d{8}T\d{6}Z)"""")

    private data class ImgwStationObservation(
        val name: String,
        val lat: Double,
        val lng: Double,
        val tempC: Double?,
        val rain10MinMm: Double?,
        val windMs: Double?,
        val gustMs: Double?,
        val windDirDeg: Int?,
        val humidity: Int?,
    )

    private data class RawImgwWarningRecord(
        val id: String,
        val event: String,
        val level: Int,
        val probability: Int,
        val validFrom: String,
        val validTo: String,
        val validFromShort: String,
        val validToShort: String,
        val validFromMs: Long,
        val validToMs: Long,
        val description: String,
        val comment: String,
        val office: String,
        val teryt: Set<String>,
    )

    private data class PolandTerytAnchor(
        val lat: Double,
        val lng: Double,
        val teryt4: String,
        val voiv2: String,
        val aliases: List<String>,
    )

    private val POLAND_TERYT_ANCHORS = listOf(
        PolandTerytAnchor(52.2297, 21.0122, "1465", "14", listOf("warszawa", "warsaw")),
        PolandTerytAnchor(50.0647, 19.9450, "1261", "12", listOf("krakow", "cracow")),
        PolandTerytAnchor(51.1079, 17.0385, "0264", "02", listOf("wroclaw")),
        PolandTerytAnchor(51.7592, 19.4560, "1061", "10", listOf("lodz")),
        PolandTerytAnchor(52.4064, 16.9252, "3064", "30", listOf("poznan")),
        PolandTerytAnchor(54.3520, 18.6466, "2261", "22", listOf("gdansk")),
        PolandTerytAnchor(54.5189, 18.5305, "2262", "22", listOf("gdynia")),
        PolandTerytAnchor(54.4416, 18.5601, "2264", "22", listOf("sopot")),
        PolandTerytAnchor(53.4285, 14.5528, "3262", "32", listOf("szczecin")),
        PolandTerytAnchor(53.1235, 18.0084, "0461", "04", listOf("bydgoszcz")),
        PolandTerytAnchor(53.0138, 18.5984, "0463", "04", listOf("torun")),
        PolandTerytAnchor(51.2465, 22.5684, "0663", "06", listOf("lublin")),
        PolandTerytAnchor(53.1325, 23.1688, "2061", "20", listOf("bialystok")),
        PolandTerytAnchor(50.2649, 19.0238, "2469", "24", listOf("katowice")),
        PolandTerytAnchor(50.2945, 18.6714, "2466", "24", listOf("gliwice")),
        PolandTerytAnchor(50.3249, 18.7857, "2478", "24", listOf("zabrze")),
        PolandTerytAnchor(50.3484, 18.9157, "2462", "24", listOf("bytom")),
        PolandTerytAnchor(50.2863, 19.1041, "2475", "24", listOf("sosnowiec")),
        PolandTerytAnchor(50.8118, 19.1203, "2464", "24", listOf("czestochowa")),
        PolandTerytAnchor(49.8224, 19.0444, "2461", "24", listOf("bielsko-biala", "bielsko biala")),
        PolandTerytAnchor(50.0971, 18.5463, "2473", "24", listOf("rybnik")),
        PolandTerytAnchor(50.1372, 18.9664, "2477", "24", listOf("tychy")),
        PolandTerytAnchor(50.0412, 21.9991, "1863", "18", listOf("rzeszow")),
        PolandTerytAnchor(50.8661, 20.6286, "2661", "26", listOf("kielce")),
        PolandTerytAnchor(53.7784, 20.4801, "2862", "28", listOf("olsztyn")),
        PolandTerytAnchor(50.6751, 17.9213, "1661", "16", listOf("opole")),
        PolandTerytAnchor(52.7325, 15.2369, "0861", "08", listOf("gorzow wielkopolski", "gorzow")),
        PolandTerytAnchor(51.9356, 15.5062, "0862", "08", listOf("zielona gora")),
        PolandTerytAnchor(51.4027, 21.1471, "1463", "14", listOf("radom")),
        PolandTerytAnchor(52.5463, 19.7065, "1462", "14", listOf("plock")),
        PolandTerytAnchor(52.1676, 22.2902, "1464", "14", listOf("siedlce")),
        PolandTerytAnchor(53.0844, 21.5754, "1461", "14", listOf("ostroleka")),
        PolandTerytAnchor(49.2992, 19.9496, "1217", "12", listOf("zakopane")),
        PolandTerytAnchor(50.0121, 20.9858, "1263", "12", listOf("tarnow")),
        PolandTerytAnchor(49.6250, 20.6970, "1262", "12", listOf("nowy sacz")),
        PolandTerytAnchor(54.1943, 16.1715, "3261", "32", listOf("koszalin")),
        PolandTerytAnchor(53.9105, 14.2471, "3263", "32", listOf("swinoujscie")),
        PolandTerytAnchor(54.4641, 17.0285, "2263", "22", listOf("slupsk")),
        PolandTerytAnchor(54.1561, 19.4045, "2861", "28", listOf("elblag")),
        PolandTerytAnchor(51.7673, 18.0853, "3061", "30", listOf("kalisz")),
        PolandTerytAnchor(52.2230, 18.2511, "3062", "30", listOf("konin")),
        PolandTerytAnchor(51.8403, 16.5749, "3063", "30", listOf("leszno")),
        PolandTerytAnchor(51.2070, 16.1553, "0262", "02", listOf("legnica")),
        PolandTerytAnchor(50.9044, 15.7194, "0261", "02", listOf("jelenia gora")),
        PolandTerytAnchor(50.7714, 16.2843, "0265", "02", listOf("walbrzych")),
        PolandTerytAnchor(52.6483, 19.0677, "0464", "04", listOf("wloclawek")),
        PolandTerytAnchor(53.4837, 18.7536, "0462", "04", listOf("grudziadz")),
        PolandTerytAnchor(50.7231, 23.2520, "0664", "06", listOf("zamosc")),
        PolandTerytAnchor(51.1431, 23.4712, "0662", "06", listOf("chelm")),
        PolandTerytAnchor(52.0324, 23.1165, "0661", "06", listOf("biala podlaska")),
        PolandTerytAnchor(49.7839, 22.7678, "1862", "18", listOf("przemysl")),
        PolandTerytAnchor(49.6887, 21.7706, "1861", "18", listOf("krosno")),
        PolandTerytAnchor(50.5730, 21.6794, "1864", "18", listOf("tarnobrzeg")),
        PolandTerytAnchor(53.1781, 22.0590, "2062", "20", listOf("lomza")),
        PolandTerytAnchor(54.1115, 22.9308, "2063", "20", listOf("suwalki")),
        PolandTerytAnchor(51.4052, 19.7030, "1062", "10", listOf("piotrkow trybunalski", "piotrkow")),
        PolandTerytAnchor(51.9548, 20.1584, "1063", "10", listOf("skierniewice")),
    )

    private val VOIVODESHIP_PREFIXES = listOf(
        "02" to listOf("dolnoslask", "lower silesia"),
        "04" to listOf("kujawsko", "kuyavian"),
        "06" to listOf("lubelsk", "lublin"),
        "08" to listOf("lubusk", "lubusz"),
        "10" to listOf("lodzk", "lodz"),
        "12" to listOf("malopolsk", "lesser poland"),
        "14" to listOf("mazowieck", "masovia", "mazovia"),
        "16" to listOf("opolsk", "opole"),
        "18" to listOf("podkarpack", "subcarpathian"),
        "20" to listOf("podlask", "podlaskie"),
        "22" to listOf("pomorsk", "pomeranian"),
        "24" to listOf("slask", "silesia"),
        "26" to listOf("swietokrzysk", "holy cross"),
        "28" to listOf("warminsko", "warmian"),
        "30" to listOf("wielkopolsk", "greater poland"),
        "32" to listOf("zachodniopomorsk", "west pomeranian"),
    )

    @Volatile
    private var cachedImgwStations: List<ImgwStationObservation> = emptyList()
    @Volatile
    private var cachedImgwStationsAtMs: Long = 0L
    @Volatile
    private var cachedImgwWarnings: List<RawImgwWarningRecord> = emptyList()
    @Volatile
    private var cachedImgwWarningsAtMs: Long = 0L
    private data class RadarFrameSpec(
        val key: String,
        val label: String,
        val isNowcast: Boolean,
    )

    @Volatile
    private var cachedImgwIncaFrames: List<RadarFrameSpec> = emptyList()
    @Volatile
    private var cachedImgwIncaAtMs: Long = 0L

    private data class GiosStationRecord(
        val id: Int,
        val name: String,
        val lat: Double,
        val lng: Double,
    )

    @Volatile
    private var cachedGiosStations: List<GiosStationRecord> = emptyList()
    @Volatile
    private var cachedGiosStationsAtMs: Long = 0L

    private val COMPASS_DIRS = listOf(
        "N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE",
        "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW",
    )

    private const val GOOGLE_MAPS_SOLUTION_ID = "gmp_mcp_codeassist_v1_aistudio"

    fun fetchCityWeather(
        baseCity: WeatherCityData,
        provider: WeatherProvider,
        owmApiKey: String,
        googleWeatherApiKey: String = "",
    ): WeatherCityData {
        val fetched = when (provider) {
            WeatherProvider.OPEN_METEO -> fetchOpenMeteo(baseCity)
            WeatherProvider.IMGW -> fetchImgwPib(baseCity)
            WeatherProvider.OPEN_WEATHER_MAP -> {
                if (owmApiKey.isBlank()) {
                    throw IllegalStateException(
                        AppStrings.tr(
                            "OpenWeatherMap API key is not set. Add it in Places → Settings.",
                            "Brak klucza API OpenWeatherMap. Dodaj go w zakładce Miejsca.",
                        )
                    )
                }
                fetchOpenWeatherMap(baseCity, owmApiKey.trim())
            }
            WeatherProvider.GOOGLE_WEATHER -> {
                if (googleWeatherApiKey.isBlank()) {
                    throw IllegalStateException(
                        AppStrings.tr(
                            "Google Maps Weather API key is not set. Add it in Places → Settings.",
                            "Brak klucza API Google Maps Weather. Dodaj go w zakładce Miejsca.",
                        )
                    )
                }
                fetchGoogleWeather(baseCity, googleWeatherApiKey.trim())
            }
        }
        val warnings = runCatching {
            fetchImgwWarningsForLocation(fetched.lat, fetched.lng, fetched.name, fetched.region)
        }.getOrDefault(emptyList())
        val airQuality = runCatching {
            fetchAirQualityForLocation(fetched.lat, fetched.lng)
        }.getOrNull()
        val hasIcingWarning = warnings.any { w ->
            val folded = foldPolishAscii("${w.event} ${w.description}")
            folded.contains("oblodzen") || folded.contains("gololed") || folded.contains("marznac")
        }
        var adjustedRoad = fetched.roadCondition
        var adjustedAdvisory = fetched.drivingAdvisory
        if (hasIcingWarning && fetched.tempC <= 3) {
            if (fetched.tempC <= 0 && (adjustedRoad == "Dry" || adjustedRoad == "Damp" || adjustedRoad == "Wet")) {
                adjustedRoad = "Icy"
                adjustedAdvisory = AppStrings.tr(
                    "Icing risk on damp roads (IMGW warning); watch for black ice on bridges and slow down.",
                    "Ryzyko oblodzenia nawierzchni (ostrzeżenie IMGW); uwaga na gołoledź na mostach, zwolnij.",
                )
            } else if (adjustedRoad == "Dry") {
                adjustedRoad = "Damp"
                adjustedAdvisory = AppStrings.tr(
                    "Possible freezing of damp road surfaces (IMGW); watch for slick bridges and overpasses.",
                    "Możliwe zamarzanie wilgotnej nawierzchni (IMGW); uwaga na śliskość i mosty.",
                )
            } else if (adjustedRoad == "Damp" || adjustedRoad == "Wet") {
                adjustedAdvisory = AppStrings.tr(
                    "Wet road near freezing with active IMGW icing warning; watch for slick bridges.",
                    "Wilgotna nawierzchnia blisko 0°C przy ostrzeżeniu IMGW o oblodzeniu; zwolnij na mostach.",
                )
            }
        }
        return fetched.copy(
            region = AppStrings.cleanRegionName(fetched.region),
            roadCondition = adjustedRoad,
            drivingAdvisory = adjustedAdvisory,
            imgwWarnings = warnings,
            airQuality = airQuality,
            lastUpdatedMs = System.currentTimeMillis(),
        )
    }

    /**
     * Downloads a 3x3 Web Mercator tile composite (768x768) centered on the city:
     * Esri Day/Night basemap + multi-frame RainViewer / IMGW INCA (or single-frame OWM) precipitation loop.
     */
    fun fetchRadarComposite(
        city: WeatherCityData,
        provider: WeatherProvider,
        isDark: Boolean,
        owmApiKey: String,
        tileZoom: Int = 7,
    ): LiveRadarBitmapBundle? {
        val zoom = tileZoom.coerceIn(5, 7)
        val tileSize = 256
        val compositeSize = tileSize * 2
        val halfSize = compositeSize * 0.5f
        val maxTile = (1 shl zoom) - 1
        val (centerTx, centerTy) = latLngToTile(city.lat, city.lng, zoom)
        val baseTx = floor(centerTx).toInt()
        val baseTy = floor(centerTy).toInt()
        val fracX = centerTx - baseTx
        val fracY = centerTy - baseTy

        val frameSpecs: List<RadarFrameSpec> = when {
            provider == WeatherProvider.OPEN_METEO || provider == WeatherProvider.GOOGLE_WEATHER -> {
                runCatching { fetchRainViewerFrames() }.getOrDefault(emptyList())
            }
            provider == WeatherProvider.IMGW -> {
                runCatching { fetchImgwIncaFrames() }.getOrDefault(emptyList())
            }
            provider == WeatherProvider.OPEN_WEATHER_MAP && owmApiKey.isNotBlank() -> {
                listOf(RadarFrameSpec("owm", AppStrings.tr("Live OWM", "OWM na żywo"), false))
            }
            else -> emptyList()
        }

        val baseComposite = try {
            Bitmap.createBitmap(compositeSize, compositeSize, Bitmap.Config.RGB_565)
        } catch (_: Throwable) {
            return null
        }
        val baseCanvas = Canvas(baseComposite)
        baseCanvas.drawColor(if (isDark) 0xFF0C121D.toInt() else 0xFFE6EEF7.toInt())
        val overlayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            alpha = if (isDark) 190 else 175
        }
        val baseLayer = if (isDark) "World_Dark_Gray_Base" else "World_Light_Gray_Base"
        val refLayer = if (isDark) "World_Dark_Gray_Reference" else "World_Light_Gray_Reference"
        var drewBase = false

        val tileCoords = ArrayList<Triple<Int, Int, Pair<Float, Float>>>(9)
        for (dx in -1..1) {
            for (dy in -1..1) {
                val tx = ((baseTx + dx) % (maxTile + 1) + (maxTile + 1)) % (maxTile + 1)
                val ty = baseTy + dy
                if (ty < 0 || ty > maxTile) continue
                val drawX = (halfSize + (dx - fracX) * tileSize).toFloat()
                val drawY = (halfSize + (dy - fracY) * tileSize).toFloat()
                tileCoords.add(Triple(tx, ty, drawX to drawY))

                val baseTile = downloadBitmap(
                    "https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/$baseLayer/MapServer/tile/$zoom/$ty/$tx"
                )
                if (baseTile != null) {
                    baseCanvas.drawBitmap(baseTile, drawX, drawY, null)
                    baseTile.recycle()
                    drewBase = true
                }

                val refTile = downloadBitmap(
                    "https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/$refLayer/MapServer/tile/$zoom/$ty/$tx"
                )
                if (refTile != null) {
                    baseCanvas.drawBitmap(refTile, drawX, drawY, null)
                    refTile.recycle()
                }
            }
        }

        if (frameSpecs.isEmpty()) {
            if (!drewBase) {
                baseComposite.recycle()
                return null
            }
            val fallbackLabel = if (provider == WeatherProvider.IMGW) {
                "IMGW RainGRS"
            } else {
                AppStrings.tr("Live", "Na żywo")
            }
            return LiveRadarBitmapBundle(
                bitmap = baseComposite,
                provider = provider,
                isDark = isDark,
                frameLabel = fallbackLabel,
                cityId = city.id,
                lat = city.lat,
                lng = city.lng,
                tileZoom = zoom,
                frames = listOf(LiveRadarFrame(baseComposite, fallbackLabel, isNowcast = false)),
            )
        }

        val encodedOwmKey = if (provider == WeatherProvider.OPEN_WEATHER_MAP && owmApiKey.isNotBlank()) {
            URLEncoder.encode(owmApiKey.trim(), "UTF-8")
        } else {
            ""
        }

        val builtFrames = mutableListOf<LiveRadarFrame>()
        var drewAnyRadar = false

        for (spec in frameSpecs) {
            val frameBmp = try {
                baseComposite.copy(Bitmap.Config.RGB_565, true)
            } catch (_: Throwable) {
                null
            } ?: continue
            val frameCanvas = Canvas(frameBmp)

            for ((tx, ty, pos) in tileCoords) {
                val (drawX, drawY) = pos
                val radarUrl = when {
                    provider == WeatherProvider.OPEN_METEO || provider == WeatherProvider.GOOGLE_WEATHER ->
                        "${spec.key}/256/$zoom/$tx/$ty/2/1_1.png"
                    provider == WeatherProvider.IMGW ->
                        "https://tilesources-a.imgw.pl/tiles/${spec.key}/$zoom/$tx/$ty.png"
                    provider == WeatherProvider.OPEN_WEATHER_MAP && encodedOwmKey.isNotEmpty() ->
                        "https://tile.openweathermap.org/map/precipitation_new/$zoom/$tx/$ty.png?appid=$encodedOwmKey"
                    else -> null
                }
                if (radarUrl != null) {
                    val radarTile = downloadBitmap(radarUrl)
                    if (radarTile != null) {
                        frameCanvas.drawBitmap(radarTile, drawX, drawY, overlayPaint)
                        radarTile.recycle()
                        drewAnyRadar = true
                    }
                }
            }
            builtFrames.add(LiveRadarFrame(frameBmp, spec.label, spec.isNowcast))
        }

        baseComposite.recycle()

        if ((!drewBase && !drewAnyRadar) || builtFrames.isEmpty()) {
            builtFrames.forEach { it.bitmap.recycle() }
            return null
        }

        val primaryFrame = builtFrames.lastOrNull { !it.isNowcast } ?: builtFrames.first()
        return LiveRadarBitmapBundle(
            bitmap = primaryFrame.bitmap,
            provider = provider,
            isDark = isDark,
            frameLabel = primaryFrame.label,
            cityId = city.id,
            lat = city.lat,
            lng = city.lng,
            tileZoom = zoom,
            frames = builtFrames,
        )
    }

    private fun fetchRainViewerFrames(): List<RadarFrameSpec> {
        val resp = httpGetText("https://api.rainviewer.com/public/weather-maps.json")
        if (resp.first !in 200..299) return emptyList()
        val root = JSONObject(resp.second)
        val host = root.optString("host", "")
        if (host != "https://tilecache.rainviewer.com") return emptyList()

        val radar = root.optJSONObject("radar") ?: return emptyList()
        val past = radar.optJSONArray("past")
        val nowcast = radar.optJSONArray("nowcast")
        val fmt = SimpleDateFormat("HH:mm", Locale.US)

        fun parseArray(arr: JSONArray?, isNowcast: Boolean): List<RadarFrameSpec> {
            if (arr == null || arr.length() == 0) return emptyList()
            val list = mutableListOf<RadarFrameSpec>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val path = obj.optString("path", "")
                if (!SAFE_RV_PATH.matches(path)) continue
                val epochSec = obj.optLong("time", 0L)
                val label = if (epochSec > 0L) fmt.format(Date(epochSec * 1000L)) else AppStrings.tr("Live", "Na żywo")
                list.add(RadarFrameSpec("$host$path", label, isNowcast))
            }
            return list
        }

        val pastList = parseArray(past, isNowcast = false)
        val nowcastList = parseArray(nowcast, isNowcast = true)

        return when {
            pastList.isNotEmpty() && nowcastList.isNotEmpty() -> {
                pastList.takeLast(2) + nowcastList.take(2)
            }
            pastList.isNotEmpty() -> pastList.takeLast(4)
            else -> nowcastList.take(4)
        }
    }

    /**
     * Fetches up to 4 IMGW-PIB INCA precipitation tile layers around the current UTC time
     * (up to 2 past/live + 2 short-term nowcast frames) from https://tilesources-a.imgw.pl/vector/tms.xml.
     */
    private fun fetchImgwIncaFrames(): List<RadarFrameSpec> {
        val nowMs = System.currentTimeMillis()
        val cached = cachedImgwIncaFrames
        if (cached.isNotEmpty() && (nowMs - cachedImgwIncaAtMs) < 180_000L) {
            return cached
        }
        val resp = httpGetText("https://tilesources-a.imgw.pl/vector/tms.xml")
        if (resp.first !in 200..299) return cached
        val matches = IMGW_TMS_INCA_REGEX.findAll(resp.second).map { it.groupValues[1] }.toList()
        if (matches.isEmpty()) return cached

        val utcFmt = SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val localFmt = SimpleDateFormat("HH:mm", Locale.US)

        val parsed = matches.mapNotNull { layer ->
            if (!SAFE_IMGW_INCA_LAYER.matches(layer)) return@mapNotNull null
            val tsStr = layer.removePrefix("inca-prec-0-sfc-")
            val ms = runCatching { utcFmt.parse(tsStr)?.time }.getOrNull() ?: return@mapNotNull null
            layer to ms
        }.distinctBy { it.first }.sortedBy { it.second }

        if (parsed.isEmpty()) return cached

        val pastOrNow = parsed.filter { it.second <= nowMs + 300_000L }
        val future = parsed.filter { it.second > nowMs + 300_000L }

        val selectedPairs = when {
            pastOrNow.isNotEmpty() && future.isNotEmpty() -> {
                pastOrNow.takeLast(2).map { it to false } + future.take(2).map { it to true }
            }
            pastOrNow.isNotEmpty() -> pastOrNow.takeLast(4).map { it to false }
            else -> future.take(4).map { it to true }
        }

        val result = selectedPairs.map { (pair, isNowcast) ->
            val (layer, ms) = pair
            RadarFrameSpec(
                key = layer,
                label = "IMGW ${localFmt.format(Date(ms))}",
                isNowcast = isNowcast,
            )
        }
        cachedImgwIncaFrames = result
        cachedImgwIncaAtMs = nowMs
        return result
    }

    /**
     * Downloads the latest official IMGW-PIB RainGRS 10-min precipitation radar frame
     * from https://modele.imgw.pl/wp-content/uploads/production/GRS/RAIN_GRS_GRS_10_YYYY-MM-DD_HH_MM_00.jpg.
     */
    fun fetchLatestImgwRainGrsBitmap(): Pair<Bitmap, String>? {
        val nowMs = System.currentTimeMillis()
        val flooredMs = (nowMs / 600_000L) * 600_000L
        val utcFmt = SimpleDateFormat("yyyy-MM-dd_HH_mm", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val localFmt = SimpleDateFormat("HH:mm", Locale.US)

        for (step in 0 until 10) {
            val frameMs = flooredMs - step * 600_000L
            val stamp = utcFmt.format(Date(frameMs))
            val url = "https://modele.imgw.pl/wp-content/uploads/production/GRS/RAIN_GRS_GRS_10_${stamp}_00.jpg"
            val bmp = downloadBitmap(url)
            if (bmp != null) {
                return bmp to "RainGRS ${localFmt.format(Date(frameMs))}"
            }
        }
        return null
    }

    private fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2.0).pow(2.0) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2.0).pow(2.0)
        return 2.0 * r * atan2(sqrt(a), sqrt(max(0.0, 1.0 - a)))
    }

    private fun fetchImgwStationsCached(): List<ImgwStationObservation> {
        val nowMs = System.currentTimeMillis()
        if (cachedImgwStations.isNotEmpty() && (nowMs - cachedImgwStationsAtMs) < 300_000L) {
            return cachedImgwStations
        }
        val resp = httpGetText("https://danepubliczne.imgw.pl/api/data/meteo")
        if (resp.first !in 200..299) return cachedImgwStations
        val arr = runCatching { JSONArray(resp.second) }.getOrNull() ?: return cachedImgwStations
        val parsed = ArrayList<ImgwStationObservation>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val lat = obj.optString("lat", "").toDoubleOrNull() ?: continue
            val lng = obj.optString("lon", "").toDoubleOrNull() ?: continue
            val rawName = obj.optString("nazwa_stacji", "").trim()
            if (rawName.isEmpty()) continue
            val prettyName = rawName.lowercase(Locale("pl", "PL"))
                .split(" ", "-")
                .joinToString(" ") { part ->
                    part.replaceFirstChar { ch -> ch.titlecase(Locale("pl", "PL")) }
                }
            parsed.add(
                ImgwStationObservation(
                    name = prettyName,
                    lat = lat,
                    lng = lng,
                    tempC = obj.optString("temperatura_powietrza", "").toDoubleOrNull(),
                    rain10MinMm = obj.optString("opad_10min", "").toDoubleOrNull(),
                    windMs = obj.optString("wiatr_srednia_predkosc", "").toDoubleOrNull(),
                    gustMs = obj.optString("wiatr_poryw_10min", "").toDoubleOrNull()
                        ?: obj.optString("wiatr_predkosc_maksymalna", "").toDoubleOrNull(),
                    windDirDeg = obj.optString("wiatr_kierunek", "").toDoubleOrNull()?.roundToInt(),
                    humidity = obj.optString("wilgotnosc_wzgledna", "").toDoubleOrNull()?.roundToInt(),
                )
            )
        }
        if (parsed.isNotEmpty()) {
            cachedImgwStations = parsed
            cachedImgwStationsAtMs = nowMs
        }
        return cachedImgwStations
    }

    private fun isInsidePoland(lat: Double, lng: Double): Boolean =
        lat in 48.9..55.0 && lng in 14.0..24.3

    private fun foldPolishAscii(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw.lowercase(Locale("pl", "PL")).trim()) {
            sb.append(
                when (ch) {
                    'ą' -> 'a'
                    'ć' -> 'c'
                    'ę' -> 'e'
                    'ł' -> 'l'
                    'ń' -> 'n'
                    'ó' -> 'o'
                    'ś' -> 's'
                    'ź', 'ż' -> 'z'
                    else -> ch
                }
            )
        }
        return sb.toString()
    }

    private fun parseImgwWarningTimeMs(raw: String): Long {
        val clean = raw.trim()
        if (clean.length < 16) return 0L
        return runCatching {
            val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("Europe/Warsaw")
            }
            fmt.parse(if (clean.length == 16) "$clean:00" else clean.take(19))?.time ?: 0L
        }.getOrDefault(0L)
    }

    private fun formatImgwShortTime(raw: String): String {
        val clean = raw.trim()
        // "2026-12-07 15:00:00" -> "07.12 15:00"
        if (clean.length >= 16 && clean[4] == '-' && clean[7] == '-') {
            val mm = clean.substring(5, 7)
            val dd = clean.substring(8, 10)
            val hhmm = clean.substring(11, 16)
            return "$dd.$mm $hhmm"
        }
        return clean.take(16)
    }

    private fun fetchImgwWarningsCached(): List<RawImgwWarningRecord> {
        val nowMs = System.currentTimeMillis()
        if (cachedImgwWarnings.isNotEmpty() && (nowMs - cachedImgwWarningsAtMs) < 300_000L) {
            return cachedImgwWarnings
        }
        val resp = httpGetText("https://danepubliczne.imgw.pl/api/data/warningsmeteo")
        if (resp.first !in 200..299) return cachedImgwWarnings
        val arr = runCatching { JSONArray(resp.second) }.getOrNull() ?: return cachedImgwWarnings
        val parsed = ArrayList<RawImgwWarningRecord>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val event = obj.optString("nazwa_zdarzenia", "").trim().take(80)
            if (event.isEmpty()) continue
            val level = (obj.optString("stopien", "1").toIntOrNull() ?: 1).coerceIn(1, 3)
            val prob = (obj.optString("prawdopodobienstwo", "0").toIntOrNull() ?: 0).coerceIn(0, 100)
            val validFrom = obj.optString("obowiazuje_od", "").trim().take(32)
            val validTo = obj.optString("obowiazuje_do", "").trim().take(32)
            val terytArr = obj.optJSONArray("teryt") ?: continue
            val terytSet = HashSet<String>(terytArr.length())
            for (j in 0 until terytArr.length()) {
                val code = terytArr.optString(j, "").trim()
                if (code.length == 4 && code.all { it.isDigit() }) {
                    terytSet.add(code)
                }
            }
            if (terytSet.isEmpty()) continue
            parsed.add(
                RawImgwWarningRecord(
                    id = obj.optString("id", "").trim().ifEmpty { "$event-$validFrom" },
                    event = event,
                    level = level,
                    probability = prob,
                    validFrom = validFrom,
                    validTo = validTo,
                    validFromShort = formatImgwShortTime(validFrom),
                    validToShort = formatImgwShortTime(validTo),
                    validFromMs = parseImgwWarningTimeMs(validFrom),
                    validToMs = parseImgwWarningTimeMs(validTo),
                    description = obj.optString("tresc", "").trim().take(320),
                    comment = obj.optString("komentarz", "").trim().take(180),
                    office = obj.optString("biuro", "").trim().take(120),
                    teryt = terytSet,
                )
            )
        }
        cachedImgwWarnings = parsed
        cachedImgwWarningsAtMs = nowMs
        return cachedImgwWarnings
    }

    private fun fetchImgwWarningsForLocation(
        lat: Double,
        lng: Double,
        cityName: String,
        regionName: String,
    ): List<ImgwWarning> {
        if (!isInsidePoland(lat, lng)) return emptyList()
        val all = fetchImgwWarningsCached()
        if (all.isEmpty()) return emptyList()

        val nowMs = System.currentTimeMillis()
        val active = all.filter { it.validToMs == 0L || it.validToMs > nowMs - 600_000L }
        if (active.isEmpty()) return emptyList()

        val normCity = foldPolishAscii(cityName)
        val normRegion = foldPolishAscii(regionName)

        var exactTeryt4: String? = null
        var voiv2: String? = null

        if (normCity.isNotEmpty()) {
            val byName = POLAND_TERYT_ANCHORS.firstOrNull { anchor ->
                anchor.aliases.any { alias -> normCity == alias || normCity.contains(alias) }
            }
            if (byName != null) {
                exactTeryt4 = byName.teryt4
                voiv2 = byName.voiv2
            }
        }

        if (voiv2 == null && normRegion.isNotEmpty()) {
            voiv2 = VOIVODESHIP_PREFIXES.firstOrNull { (_, keywords) ->
                keywords.any { kw -> normRegion.contains(kw) }
            }?.first
        }

        var nearestAnchor = POLAND_TERYT_ANCHORS.first()
        var bestDistKm = Double.MAX_VALUE
        for (anchor in POLAND_TERYT_ANCHORS) {
            val d = haversineKm(lat, lng, anchor.lat, anchor.lng)
            if (d < bestDistKm) {
                bestDistKm = d
                nearestAnchor = anchor
            }
        }
        if (exactTeryt4 == null && bestDistKm <= 26.0) {
            exactTeryt4 = nearestAnchor.teryt4
        }
        val resolvedVoiv2 = voiv2 ?: nearestAnchor.voiv2

        val matched = active.filter { w ->
            if (exactTeryt4 != null) {
                exactTeryt4 in w.teryt
            } else {
                w.teryt.any { code -> code.startsWith(resolvedVoiv2) }
            }
        }.sortedWith(
            compareByDescending<RawImgwWarningRecord> { it.level }
                .thenByDescending { if (it.validFromMs <= nowMs) 1 else 0 }
                .thenByDescending { it.probability }
        )

        val deduped = ArrayList<ImgwWarning>(4)
        val seen = HashSet<String>()
        for (w in matched) {
            val key = "${w.event.lowercase(Locale("pl", "PL"))}|${w.level}"
            if (!seen.add(key)) continue
            deduped.add(
                ImgwWarning(
                    id = w.id,
                    event = w.event,
                    level = w.level,
                    probability = w.probability,
                    validFrom = w.validFrom,
                    validTo = w.validTo,
                    validFromShort = w.validFromShort,
                    validToShort = w.validToShort,
                    description = w.description,
                    comment = w.comment,
                    office = w.office,
                )
            )
            if (deduped.size >= 4) break
        }
        return deduped
    }

    private fun airQualityLabelsForLevel(level: Int): Pair<String, String> = when (level.coerceIn(0, 5)) {
        0 -> "Bardzo dobry" to "Very Good"
        1 -> "Dobry" to "Good"
        2 -> "Umiarkowany" to "Moderate"
        3 -> "Dostateczny" to "Fair"
        4 -> "Zły" to "Poor"
        else -> "Bardzo zły" to "Very Poor"
    }

    private fun mapEaqiToLevel(eaqi: Int): Int = when {
        eaqi <= 20 -> 0
        eaqi <= 40 -> 1
        eaqi <= 60 -> 2
        eaqi <= 80 -> 3
        eaqi <= 100 -> 4
        else -> 5
    }

    private val GIOS_HEADERS = mapOf("Accept" to "application/ld+json, application/json, */*")

    private fun fetchGiosStationsCached(): List<GiosStationRecord> {
        val nowMs = System.currentTimeMillis()
        if (cachedGiosStations.isNotEmpty() && (nowMs - cachedGiosStationsAtMs) < 21_600_000L) {
            return cachedGiosStations
        }
        val resp = httpGetText(
            "https://api.gios.gov.pl/pjp-api/v1/rest/station/findAll?size=500&page=0",
            extraHeaders = GIOS_HEADERS,
        )
        if (resp.first !in 200..299) return cachedGiosStations
        val root = runCatching { JSONObject(resp.second) }.getOrNull() ?: return cachedGiosStations
        val arr = root.optJSONArray("Lista stacji pomiarowych") ?: return cachedGiosStations
        val parsed = ArrayList<GiosStationRecord>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optInt("Identyfikator stacji", -1)
            val lat = obj.optString("WGS84 φ N", "").toDoubleOrNull()
            val lng = obj.optString("WGS84 λ E", "").toDoubleOrNull()
            val name = obj.optString("Nazwa stacji", "").trim().take(80)
            if (id <= 0 || lat == null || lng == null) continue
            parsed.add(GiosStationRecord(id = id, name = name, lat = lat, lng = lng))
        }
        if (parsed.isNotEmpty()) {
            cachedGiosStations = parsed
            cachedGiosStationsAtMs = nowMs
        }
        return cachedGiosStations
    }

    private fun fetchAirQualityForLocation(lat: Double, lng: Double): AirQualityInfo? {
        var eaqi: Int? = null
        var pm25: Double? = null
        var pm10: Double? = null

        val omUrl = String.format(
            Locale.US,
            "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=%.4f&longitude=%.4f&current=european_aqi,pm2_5,pm10",
            lat,
            lng,
        )
        runCatching {
            val resp = httpGetText(omUrl)
            if (resp.first in 200..299) {
                val cur = JSONObject(resp.second).optJSONObject("current")
                if (cur != null) {
                    val rawEaqi = cur.optDouble("european_aqi", Double.NaN)
                    val rawPm25 = cur.optDouble("pm2_5", Double.NaN)
                    val rawPm10 = cur.optDouble("pm10", Double.NaN)
                    if (!rawEaqi.isNaN() && rawEaqi >= 0.0) eaqi = rawEaqi.roundToInt()
                    if (!rawPm25.isNaN() && rawPm25 >= 0.0) pm25 = (rawPm25 * 10.0).roundToInt() / 10.0
                    if (!rawPm10.isNaN() && rawPm10 >= 0.0) pm10 = (rawPm10 * 10.0).roundToInt() / 10.0
                }
            }
        }

        if (isInsidePoland(lat, lng)) {
            val giosMatch = runCatching {
                val stations = fetchGiosStationsCached()
                val candidates = stations
                    .map { st -> st to haversineKm(lat, lng, st.lat, st.lng) }
                    .filter { it.second < 45.0 }
                    .sortedBy { it.second }
                    .take(3)
                for ((st, _) in candidates) {
                    val idxResp = httpGetText(
                        "https://api.gios.gov.pl/pjp-api/v1/rest/aqindex/getIndex/${st.id}",
                        extraHeaders = GIOS_HEADERS,
                    )
                    if (idxResp.first !in 200..299) continue
                    val aqIndex = JSONObject(idxResp.second).optJSONObject("AqIndex") ?: continue
                    if (aqIndex.isNull("Wartość indeksu")) continue
                    val rawLevel = aqIndex.optInt("Wartość indeksu", -1)
                    if (rawLevel in 0..5) {
                        return@runCatching Pair(rawLevel, st.name)
                    }
                }
                null
            }.getOrNull()

            if (giosMatch != null) {
                val (labelPl, labelEn) = airQualityLabelsForLevel(giosMatch.first)
                return AirQualityInfo(
                    level = giosMatch.first,
                    labelPl = labelPl,
                    labelEn = labelEn,
                    eaqi = eaqi,
                    pm25 = pm25,
                    pm10 = pm10,
                    source = "GIOŚ",
                    stationName = giosMatch.second,
                )
            }
        }

        val fallbackEaqi = eaqi ?: return null
        val level = mapEaqiToLevel(fallbackEaqi)
        val (labelPl, labelEn) = airQualityLabelsForLevel(level)
        return AirQualityInfo(
            level = level,
            labelPl = labelPl,
            labelEn = labelEn,
            eaqi = fallbackEaqi,
            pm25 = pm25,
            pm10 = pm10,
            source = "Open-Meteo",
        )
    }

    /**
     * IMGW-PIB (Poland) live 10-minute telemetry + RainGRS/INCA precipitation radar provider.
     * Blends the nearest live IMGW-PIB telemetry station (within 85 km) with 7-day forecast curves.
     */
    private fun fetchImgwPib(baseCity: WeatherCityData): WeatherCityData {
        val baseForecast = fetchOpenMeteo(baseCity)
        val stations = runCatching { fetchImgwStationsCached() }.getOrDefault(emptyList())

        var nearest: ImgwStationObservation? = null
        var bestDistKm = 85.0
        for (st in stations) {
            val hasData = st.tempC != null || st.rain10MinMm != null
            if (!hasData) continue
            val dist = haversineKm(baseCity.lat, baseCity.lng, st.lat, st.lng)
            if (dist < bestDistKm) {
                bestDistKm = dist
                nearest = st
            }
        }

        if (nearest == null) {
            return baseForecast.copy(
                dataSourceLabel = AppStrings.tr("IMGW-PIB (RainGRS)", "IMGW-PIB (RainGRS)"),
            )
        }

        val liveTemp = nearest.tempC?.roundToInt() ?: baseForecast.tempC
        val liveRainMmH = nearest.rain10MinMm?.let { (it * 6.0).coerceAtLeast(0.0) } ?: baseForecast.rainRateMmH
        val liveWindKmh = nearest.windMs?.let { (it * 3.6).roundToInt() } ?: baseForecast.windKmh
        val liveGustKmh = nearest.gustMs?.let { (it * 3.6).roundToInt() }?.coerceAtLeast(liveWindKmh) ?: baseForecast.windGustKmh
        val liveWindDir = nearest.windDirDeg?.let { degToCompass(it.toDouble()) } ?: baseForecast.windDirection
        val liveHumidity = nearest.humidity?.coerceIn(1, 100) ?: baseForecast.humidity

        val isSnowy = liveTemp <= -1 || (liveTemp <= 0 && baseForecast.condition == WeatherCondition.SNOW)
        val isSleety = liveRainMmH >= 0.2 && (
            baseForecast.condition == WeatherCondition.SLEET ||
                (liveTemp in 0..2 && baseForecast.condition == WeatherCondition.SNOW) ||
                (liveTemp in 0..1 && !isSnowy)
            )
        val updatedCondition = when {
            isSleety -> WeatherCondition.SLEET
            liveRainMmH >= 0.2 && isSnowy -> WeatherCondition.SNOW
            liveRainMmH >= 6.0 -> WeatherCondition.HEAVY_RAIN
            liveRainMmH >= 1.2 -> WeatherCondition.RAIN
            liveRainMmH >= 0.2 -> WeatherCondition.DRIZZLE
            else -> baseForecast.condition
        }
        val peak60mBase = baseForecast.nowcast60m.maxOfOrNull { it.mmPerHour } ?: 0.0
        val derivedRoad = deriveRoadCondition(liveRainMmH, peak60mBase, liveTemp, updatedCondition, humidity = liveHumidity)
        val updatedRoad = if (derivedRoad == "Dry" && baseForecast.roadCondition != "Dry") {
            if (liveTemp <= 0) "Icy" else baseForecast.roadCondition
        } else {
            derivedRoad
        }
        val updatedWipers = deriveWiper(max(liveRainMmH, peak60mBase * 0.65), updatedCondition)

        val updatedNowcast = if (baseForecast.nowcast60m.isNotEmpty() && nearest.rain10MinMm != null) {
            baseForecast.nowcast60m.mapIndexed { idx, pt ->
                if (idx == 0) {
                    pt.copy(
                        mmPerHour = (liveRainMmH * 10.0).roundToInt() / 10.0,
                        probability = if (liveRainMmH >= 0.2) max(pt.probability, 85) else pt.probability,
                    )
                } else {
                    pt
                }
            }
        } else {
            baseForecast.nowcast60m
        }

        val (updatedHeadline, updatedSubtext) = deriveRainHeadline(
            updatedNowcast,
            baseForecast.name,
            updatedCondition,
            baseForecast.visibilityKm,
        )
        val updatedAdvisory = deriveDrivingAdvisory(
            updatedRoad,
            baseForecast.visibilityKm,
            liveGustKmh,
            liveTemp,
            updatedCondition,
        )

        return baseForecast.copy(
            tempC = liveTemp,
            highC = max(baseForecast.highC, liveTemp),
            lowC = min(baseForecast.lowC, liveTemp),
            condition = updatedCondition,
            conditionLabel = if (updatedCondition == baseForecast.condition) {
                baseForecast.conditionLabel
            } else {
                AppStrings.conditionLabel(updatedCondition)
            },
            rainRateMmH = (liveRainMmH * 10.0).roundToInt() / 10.0,
            rainSummaryHeadline = updatedHeadline,
            rainSummarySubtext = updatedSubtext,
            roadCondition = updatedRoad,
            wiperRecommendation = updatedWipers,
            drivingAdvisory = updatedAdvisory,
            windKmh = liveWindKmh,
            windGustKmh = liveGustKmh,
            windDirection = liveWindDir,
            humidity = liveHumidity,
            nowcast60m = updatedNowcast,
            dataSourceLabel = "IMGW-PIB · ${nearest.name}",
        )
    }

    // -------------------------------------------------------------------------
    // Open-Meteo Implementation (Free, No API Key, Full 7-Day Hourly)
    // -------------------------------------------------------------------------
    private fun fetchOpenMeteo(baseCity: WeatherCityData): WeatherCityData {
        val url = buildString {
            append("https://api.open-meteo.com/v1/forecast")
            append("?latitude=").append(String.format(Locale.US, "%.4f", baseCity.lat))
            append("&longitude=").append(String.format(Locale.US, "%.4f", baseCity.lng))
            append("&timezone=auto&forecast_days=7&past_hours=12")
            append("&current=temperature_2m,apparent_temperature,relative_humidity_2m,dew_point_2m,pressure_msl,precipitation,weather_code,wind_speed_10m,wind_direction_10m,wind_gusts_10m,visibility,is_day")
            append("&minutely_15=precipitation,weather_code&forecast_minutely_15=8")
            append("&hourly=temperature_2m,apparent_temperature,relative_humidity_2m,dew_point_2m,pressure_msl,precipitation_probability,precipitation,weather_code,wind_speed_10m,is_day")
            append("&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_sum,precipitation_probability_max,wind_speed_10m_max,sunrise,sunset")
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
        val pressureHpa = cur.optDouble("pressure_msl", baseCity.pressureHpa.toDouble()).roundToInt()
        val windKmh = cur.optDouble("wind_speed_10m", baseCity.windKmh.toDouble()).roundToInt()
        val windGustKmh = cur.optDouble("wind_gusts_10m", max(windKmh + 8.0, windKmh * 1.35)).roundToInt()
        val windDeg = cur.optDouble("wind_direction_10m", 225.0)
        val visibilityKm = (cur.optDouble("visibility", 10000.0) / 1000.0).coerceIn(0.2, 30.0)
        val isDay = cur.optInt("is_day", 1) == 1
        val (condition, condLabel) = mapWmoCode(cur.optInt("weather_code", 3))

        // Interpolate 15-min precipitation into 12x 5-minute points (Now .. +55m)
        val p15Arr = min15.optJSONArray("precipitation")
        val p15Rates = mutableListOf<Double>()
        if (p15Arr != null) {
            for (i in 0 until p15Arr.length()) {
                p15Rates.add(max(0.0, p15Arr.optDouble(i, 0.0) * 4.0))
            }
        }
        val intervalSec = cur.optDouble("interval", 900.0).coerceIn(60.0, 3600.0)
        val curPrecip = max(0.0, cur.optDouble("precipitation", 0.0)) * (3600.0 / intervalSec)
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
            val prob = if (rate >= 0.08) min(98, (45 + rate * 10).roundToInt()) else min(25, baseProb / 2)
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
        val hrWind = hr.optJSONArray("wind_speed_10m") ?: JSONArray()
        val hrHumidity = hr.optJSONArray("relative_humidity_2m") ?: JSONArray()
        val hrDewPoint = hr.optJSONArray("dew_point_2m") ?: JSONArray()
        val hrPressure = hr.optJSONArray("pressure_msl") ?: JSONArray()
        val hrIsDay = hr.optJSONArray("is_day") ?: JSONArray()

        var startHrIdx = 0
        for (i in 0 until hrTimes.length()) {
            if (hrTimes.optString(i, "").take(13) >= curTimePrefix) {
                startHrIdx = i
                break
            }
        }

        val hourly = mutableListOf<HourlyForecastItem>()
        for (i in 0 until 12) {
            val idx = startHrIdx + i
            if (idx >= hrTimes.length()) break
            val tStr = hrTimes.optString(idx, "")
            val lbl = if (i == 0) AppStrings.nowLabel() else tStr.drop(11).take(5).ifEmpty { "+${i}h" }
            val (hc, _) = mapWmoCode(hrCodes.optInt(idx, 3))
            hourly.add(
                HourlyForecastItem(
                    time = lbl,
                    tempC = hrTemps.optDouble(idx, tempC.toDouble()).roundToInt(),
                    condition = hc,
                    rainChance = hrProb.optInt(idx, 0),
                    rainMm = max(0.0, hrPrecip.optDouble(idx, 0.0)),
                    windKmh = hrWind.optDouble(idx, windKmh.toDouble()).roundToInt(),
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
        val dyWind = dy.optJSONArray("wind_speed_10m_max") ?: JSONArray()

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
            val nextDayKey = dyTimes.optString(idx + 1, "")
            val nextDayIndices = if (nextDayKey.isNotEmpty()) hourlyByDate[nextDayKey].orEmpty() else emptyList()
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
                if (rList.size == 8 && tList.size == 8) {
                    // Closing midnight (00:00) slot from next day's 00:00 hour (or 23:00 fallback on day 7)
                    val nextMidnightIdx = nextDayIndices.firstOrNull { hi ->
                        (hrTimes.optString(hi, "").drop(11).take(2).toIntOrNull() ?: -1) == 0
                    } ?: hrIndices.lastOrNull()
                    if (nextMidnightIdx != null) {
                        val mm00 = max(0.0, hrPrecip.optDouble(nextMidnightIdx, rList.last().mmPerHour))
                        val p00 = hrProb.optInt(nextMidnightIdx, rList.last().rainChance)
                        val t00 = hrTemps.optDouble(nextMidnightIdx, tList.last().tempC.toDouble()).roundToInt()
                        val f00 = hrFeels.optDouble(nextMidnightIdx, t00.toDouble()).roundToInt()
                        rList.add(DayRainSlot("00:00", mm00, p00))
                        tList.add(DayTempSlot("00:00", t00, f00))
                    } else {
                        rList.add(rList.last().copy(hourLabel = "00:00"))
                        tList.add(tList.last().copy(hourLabel = "00:00"))
                    }
                    rainSlots = rList
                    tempSlots = tList
                }
            }

            val rainWindow = if (rainSlots != null) computeRainWindow(rainSlots)
                else if (rainTotal >= 0.2) AppStrings.tr("Showers likely", "Możliwe opady") else AppStrings.tr("Dry all day", "Sucho cały dzień")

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
                    windKmh = dyWind.optDouble(idx, windKmh.toDouble()).roundToInt(),
                )
            )
        }

        var surfaceFilmMm = 0.0
        val pastStart = (startHrIdx - 12).coerceAtLeast(0)
        for (pIdx in pastStart until startHrIdx) {
            if (pIdx >= hrPrecip.length()) break
            val precipMm = max(0.0, hrPrecip.optDouble(pIdx, 0.0))
            val hTemp = hrTemps.optDouble(pIdx, tempC.toDouble())
            val hRh = hrHumidity.optDouble(pIdx, humidity.toDouble())
            val hDew = hrDewPoint.optDouble(pIdx, computeDewPointC(hTemp.roundToInt(), hRh.roundToInt()).toDouble())
            val hWind = hrWind.optDouble(pIdx, windKmh.toDouble())
            val hIsDay = hrIsDay.optInt(pIdx, if (isDay) 1 else 0) == 1
            val hCode = hrCodes.optInt(pIdx, 3)

            if (precipMm > 0.0) {
                surfaceFilmMm = min(2.5, surfaceFilmMm + precipMm)
            }
            val evapMm = computeHourlyEvapMm(hTemp, hRh, hDew, hWind, hIsDay, hCode)
            surfaceFilmMm = max(0.0, surfaceFilmMm - evapMm)
        }

        val road = deriveRoadCondition(
            curRate = currentRain,
            peak60m = peak60m,
            tempC = tempC,
            condition = condition,
            surfaceFilmMm = surfaceFilmMm,
            humidity = humidity,
            dewPointC = dewPointC,
            isDay = isDay,
        )
        val (headline, subtext) = deriveRainHeadline(nowcast60m, baseCity.name, condition, visibilityKm)

        // Barometric tendency over the last 3 hours
        val prevPressureIdx = (startHrIdx - 3).coerceAtLeast(0)
        val prevPressure = if (prevPressureIdx < hrPressure.length()) {
            hrPressure.optDouble(prevPressureIdx, pressureHpa.toDouble())
        } else {
            pressureHpa.toDouble()
        }
        val pressureTrend = derivePressureTrend(pressureHpa.toDouble(), prevPressure)

        // Today's sunrise / sunset & daylight progress
        val sunriseStr = dy.optJSONArray("sunrise")?.optString(0, "")?.drop(11)?.take(5).orEmpty()
        val sunsetStr = dy.optJSONArray("sunset")?.optString(0, "")?.drop(11)?.take(5).orEmpty()
        val curHhMm = cur.optString("time", "").drop(11).take(5)
        val (daylightLeft, daylightProg) = computeDaylightStats(curHhMm, sunriseStr, sunsetStr, isDay)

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
            wiperRecommendation = deriveWiper(max(currentRain, peak60m * 0.65), condition),
            drivingAdvisory = deriveDrivingAdvisory(road, visibilityKm, windGustKmh, tempC, condition),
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
            pressureHpa = pressureHpa,
            pressureTrend = pressureTrend,
            isDay = isDay,
            sunriseTime = sunriseStr,
            sunsetTime = sunsetStr,
            daylightMinutesLeft = daylightLeft,
            daylightProgress = daylightProg,
        )
    }

    // -------------------------------------------------------------------------
    // OpenWeatherMap Implementation (One Call 3.0 -> Seamless 2.5 Fallback)
    // -------------------------------------------------------------------------
    private fun fetchOpenWeatherMap(baseCity: WeatherCityData, apiKey: String): WeatherCityData {
        val encKey = URLEncoder.encode(apiKey, "UTF-8")
        val latStr = String.format(Locale.US, "%.4f", baseCity.lat)
        val lngStr = String.format(Locale.US, "%.4f", baseCity.lng)

        val lang = AppStrings.apiLangCode()

        // 1. Try One Call 3.0 first
        val oneCallUrl =
            "https://api.openweathermap.org/data/3.0/onecall?lat=$latStr&lon=$lngStr&units=metric&lang=$lang&appid=$encKey"
        val oneCallResp = httpGetText(oneCallUrl)
        if (oneCallResp.first in 200..299) {
            return parseOwmOneCall(JSONObject(oneCallResp.second), baseCity)
        }

        // 2. Fall back to Free OpenWeatherMap 2.5 (Current + 5-day/3h)
        val curUrl =
            "https://api.openweathermap.org/data/2.5/weather?lat=$latStr&lon=$lngStr&units=metric&lang=$lang&appid=$encKey"
        val fcUrl =
            "https://api.openweathermap.org/data/2.5/forecast?lat=$latStr&lon=$lngStr&units=metric&lang=$lang&appid=$encKey"
        val curResp = httpGetText(curUrl)
        val fcResp = httpGetText(fcUrl)

        if (curResp.first == 401 || fcResp.first == 401) {
            throw IllegalStateException(
                AppStrings.tr("OpenWeatherMap API key was rejected.", "Klucz API OpenWeatherMap został odrzucony.")
            )
        }
        if (curResp.first !in 200..299 || fcResp.first !in 200..299) {
            throw IllegalStateException(
                AppStrings.tr(
                    "OpenWeatherMap service unavailable (HTTP ${curResp.first}).",
                    "Usługa OpenWeatherMap niedostępna (HTTP ${curResp.first}).",
                )
            )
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
        val pressureHpa = cur.optInt("pressure", baseCity.pressureHpa)
        val dewPointC = cur.optDouble("dew_point", computeDewPointC(tempC, humidity).toDouble()).roundToInt()
        val windMs = cur.optDouble("wind_speed", 3.0)
        val windKmh = (windMs * 3.6).roundToInt()
        val windGustKmh = (cur.optDouble("wind_gust", windMs * 1.35) * 3.6).roundToInt()
        val windDeg = cur.optDouble("wind_deg", 225.0)
        val visibilityKm = (cur.optDouble("visibility", 10000.0) / 1000.0).coerceIn(0.2, 30.0)
        val curRain1h = (cur.optJSONObject("rain")?.optDouble("1h", 0.0) ?: 0.0) +
            (cur.optJSONObject("snow")?.optDouble("1h", 0.0) ?: 0.0)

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
        for (i in 0 until min(12, hrArr.length())) {
            val h = hrArr.getJSONObject(i)
            val dtMs = (h.optLong("dt", 0L) + tzOffset) * 1000L
            val hw = h.optJSONArray("weather")?.optJSONObject(0)
            val (hc, _) = mapOwmCode(hw?.optInt("id", 803) ?: 803, null)
            hourly.add(
                HourlyForecastItem(
                    time = if (i == 0) AppStrings.nowLabel() else hhFmt.format(Date(dtMs)),
                    tempC = h.optDouble("temp", tempC.toDouble()).roundToInt(),
                    condition = hc,
                    rainChance = (h.optDouble("pop", 0.0) * 100).roundToInt(),
                    rainMm = (h.optJSONObject("rain")?.optDouble("1h", 0.0) ?: 0.0) +
                        (h.optJSONObject("snow")?.optDouble("1h", 0.0) ?: 0.0),
                    windKmh = (h.optDouble("wind_speed", windMs) * 3.6).roundToInt(),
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
            val rainTotal = max(0.0, d.optDouble("rain", 0.0) + d.optDouble("snow", 0.0))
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
                    rainWindow = if (rainTotal >= 0.2) AppStrings.tr("Showers likely", "Możliwe opady") else AppStrings.tr("Dry all day", "Sucho cały dzień"),
                    windKmh = (d.optDouble("wind_speed", windMs) * 3.6).roundToInt(),
                )
            )
        }

        val road = deriveRoadCondition(curRain1h, peak60m, tempC, condition)
        val (headline, subtext) = deriveRainHeadline(nowcast60m, baseCity.name, condition, visibilityKm)

        val dtSec = cur.optLong("dt", 0L)
        val srSec = cur.optLong("sunrise", 0L)
        val ssSec = cur.optLong("sunset", 0L)
        val isDay = if (dtSec > 0L && srSec > 0L && ssSec > srSec) dtSec in srSec until ssSec else true
        val hhmmUtcFmt = SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val sunriseStr = if (srSec > 0L) hhmmUtcFmt.format(Date((srSec + tzOffset) * 1000L)) else ""
        val sunsetStr = if (ssSec > 0L) hhmmUtcFmt.format(Date((ssSec + tzOffset) * 1000L)) else ""
        val curHhMm = if (dtSec > 0L) hhmmUtcFmt.format(Date((dtSec + tzOffset) * 1000L)) else ""
        val (daylightLeft, daylightProg) = computeDaylightStats(curHhMm, sunriseStr, sunsetStr, isDay)
        val next3hPressure = hrArr.optJSONObject(min(3, max(0, hrArr.length() - 1)))?.optDouble("pressure", pressureHpa.toDouble())
            ?: pressureHpa.toDouble()
        val pressureTrend = derivePressureTrend(next3hPressure, pressureHpa.toDouble())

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
            wiperRecommendation = deriveWiper(max(curRain1h, peak60m * 0.65), condition),
            drivingAdvisory = deriveDrivingAdvisory(road, visibilityKm, windGustKmh, tempC, condition),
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
            pressureHpa = pressureHpa,
            pressureTrend = pressureTrend,
            isDay = isDay,
            sunriseTime = sunriseStr,
            sunsetTime = sunsetStr,
            daylightMinutesLeft = daylightLeft,
            daylightProgress = daylightProg,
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
        val pressureHpa = main.optInt("pressure", baseCity.pressureHpa)
        val dewPointC = computeDewPointC(tempC, humidity)
        val windMs = wind.optDouble("speed", 3.0)
        val windKmh = (windMs * 3.6).roundToInt()
        val windGustKmh = (wind.optDouble("gust", windMs * 1.35) * 3.6).roundToInt()
        val windDeg = wind.optDouble("deg", 225.0)
        val visibilityKm = (cur.optDouble("visibility", 10000.0) / 1000.0).coerceIn(0.2, 30.0)
        val curRain1h = (cur.optJSONObject("rain")?.optDouble("1h", 0.0) ?: 0.0) +
            (cur.optJSONObject("snow")?.optDouble("1h", 0.0) ?: 0.0)
        val tzOffset = cur.optLong("timezone", 0L)

        val list = fc.optJSONArray("list") ?: JSONArray()
        val firstFcRain = ((list.optJSONObject(0)?.optJSONObject("rain")?.optDouble("3h", 0.0) ?: 0.0) +
            (list.optJSONObject(0)?.optJSONObject("snow")?.optDouble("3h", 0.0) ?: 0.0)) / 3.0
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

            if (i < 12) {
                val m = item.optJSONObject("main") ?: JSONObject()
                val iw = item.optJSONArray("weather")?.optJSONObject(0)
                val (hc, _) = mapOwmCode(iw?.optInt("id", 803) ?: 803, null)
                val r3h = (item.optJSONObject("rain")?.optDouble("3h", 0.0) ?: 0.0) +
                    (item.optJSONObject("snow")?.optDouble("3h", 0.0) ?: 0.0)
                val wMs = item.optJSONObject("wind")?.optDouble("speed", windMs) ?: windMs
                hourly.add(
                    HourlyForecastItem(
                        time = if (i == 0) AppStrings.nowLabel() else hhFmt.format(Date(dtMs)),
                        tempC = m.optDouble("temp", tempC.toDouble()).roundToInt(),
                        condition = hc,
                        rainChance = (item.optDouble("pop", 0.0) * 100).roundToInt(),
                        rainMm = r3h / 3.0,
                        windKmh = (wMs * 3.6).roundToInt(),
                    )
                )
            }
        }

        val dayEntriesList = byDate.entries.take(7).toList()
        val daily = dayEntriesList.mapIndexed { idx, (dKey, entries) ->
            val (dayName, dateStr) = formatDayShort(dKey, idx)
            val temps = entries.map { it.optJSONObject("main")?.optDouble("temp", tempC.toDouble()) ?: tempC.toDouble() }
            val lowC = (temps.minOrNull() ?: (tempC - 3.0)).roundToInt()
            val highC = (temps.maxOrNull() ?: (tempC + 3.0)).roundToInt()
            val rainTotal = entries.sumOf {
                (it.optJSONObject("rain")?.optDouble("3h", 0.0) ?: 0.0) +
                    (it.optJSONObject("snow")?.optDouble("3h", 0.0) ?: 0.0)
            }
            val rainChance = ((entries.maxOfOrNull { it.optDouble("pop", 0.0) } ?: 0.0) * 100).roundToInt()
            val peakWind = ((entries.maxOfOrNull { it.optJSONObject("wind")?.optDouble("speed", windMs) ?: windMs } ?: windMs) * 3.6).roundToInt()
            val mid = entries[entries.size / 2]
            val dw = mid.optJSONArray("weather")?.optJSONObject(0)
            val (dc, dLabel) = mapOwmCode(dw?.optInt("id", 803) ?: 803, dw?.optString("description"))
            val nextDayFirst = dayEntriesList.getOrNull(idx + 1)?.value?.firstOrNull()

            val rSlots = if (entries.size >= 8) {
                val list = entries.take(8).map { e ->
                    val lbl = hhFmt.format(Date((e.optLong("dt", 0L) + tzOffset) * 1000L))
                    val r3h = (e.optJSONObject("rain")?.optDouble("3h", 0.0) ?: 0.0) +
                        (e.optJSONObject("snow")?.optDouble("3h", 0.0) ?: 0.0)
                    DayRainSlot(lbl, r3h / 3.0, (e.optDouble("pop", 0.0) * 100).roundToInt())
                }.toMutableList()
                if (nextDayFirst != null) {
                    val r3h = (nextDayFirst.optJSONObject("rain")?.optDouble("3h", 0.0) ?: 0.0) +
                        (nextDayFirst.optJSONObject("snow")?.optDouble("3h", 0.0) ?: 0.0)
                    list.add(DayRainSlot("00:00", r3h / 3.0, (nextDayFirst.optDouble("pop", 0.0) * 100).roundToInt()))
                } else {
                    list.add(list.last().copy(hourLabel = "00:00"))
                }
                list
            } else null

            val tSlots = if (entries.size >= 8) {
                val list = entries.take(8).map { e ->
                    val lbl = hhFmt.format(Date((e.optLong("dt", 0L) + tzOffset) * 1000L))
                    val m = e.optJSONObject("main") ?: JSONObject()
                    val t = m.optDouble("temp", tempC.toDouble()).roundToInt()
                    val fl = m.optDouble("feels_like", t.toDouble()).roundToInt()
                    DayTempSlot(lbl, t, fl)
                }.toMutableList()
                if (nextDayFirst != null) {
                    val m = nextDayFirst.optJSONObject("main") ?: JSONObject()
                    val t = m.optDouble("temp", tempC.toDouble()).roundToInt()
                    val fl = m.optDouble("feels_like", t.toDouble()).roundToInt()
                    list.add(DayTempSlot("00:00", t, fl))
                } else {
                    list.add(list.last().copy(hourLabel = "00:00"))
                }
                list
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
                rainWindow = if (rSlots != null) computeRainWindow(rSlots)
                    else if (rainTotal >= 0.2) AppStrings.tr("Showers likely", "Możliwe opady") else AppStrings.tr("Dry all day", "Sucho cały dzień"),
                dayRainSlots = rSlots,
                dayTempSlots = tSlots,
                windKmh = peakWind,
            )
        }

        val road = deriveRoadCondition(curRain1h, peak60m, tempC, condition)
        val (headline, subtext) = deriveRainHeadline(nowcast60m, baseCity.name, condition, visibilityKm)

        val dtSec = cur.optLong("dt", 0L)
        val sys = cur.optJSONObject("sys")
        val srSec = sys?.optLong("sunrise", 0L) ?: 0L
        val ssSec = sys?.optLong("sunset", 0L) ?: 0L
        val isDay = if (dtSec > 0L && srSec > 0L && ssSec > srSec) dtSec in srSec until ssSec else true
        val hhmmUtcFmt = SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val sunriseStr = if (srSec > 0L) hhmmUtcFmt.format(Date((srSec + tzOffset) * 1000L)) else ""
        val sunsetStr = if (ssSec > 0L) hhmmUtcFmt.format(Date((ssSec + tzOffset) * 1000L)) else ""
        val curHhMm = if (dtSec > 0L) hhmmUtcFmt.format(Date((dtSec + tzOffset) * 1000L)) else ""
        val (daylightLeft, daylightProg) = computeDaylightStats(curHhMm, sunriseStr, sunsetStr, isDay)
        val fcPressure = list.optJSONObject(1)?.optJSONObject("main")?.optDouble("pressure", pressureHpa.toDouble())
            ?: pressureHpa.toDouble()
        val pressureTrend = derivePressureTrend(fcPressure, pressureHpa.toDouble())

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
            wiperRecommendation = deriveWiper(max(curRain1h, peak60m * 0.65), condition),
            drivingAdvisory = deriveDrivingAdvisory(road, visibilityKm, windGustKmh, tempC, condition),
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
            pressureHpa = pressureHpa,
            pressureTrend = pressureTrend,
            isDay = isDay,
            sunriseTime = sunriseStr,
            sunsetTime = sunsetStr,
            daylightMinutesLeft = daylightLeft,
            daylightProgress = daylightProg,
        )
    }

    // -------------------------------------------------------------------------
    // Cities & Places Search + Reverse Geocoding (Open-Meteo / OWM + Nominatim)
    // -------------------------------------------------------------------------
    fun searchPlaces(
        query: String,
        provider: WeatherProvider,
        owmApiKey: String,
    ): List<PlaceSearchResult> {
        val clean = query.trim()
        if (clean.length < 2) return emptyList()
        val encQuery = URLEncoder.encode(clean, "UTF-8")

        val collected = mutableListOf<PlaceSearchResult>()
        fun pushUnique(item: PlaceSearchResult) {
            if (!item.lat.isFinite() || !item.lng.isFinite()) return
            val name = item.name.trim()
            if (name.isEmpty()) return
            val dup = collected.any { existing ->
                existing.name.equals(name, ignoreCase = true) &&
                    kotlin.math.abs(existing.lat - item.lat) < 0.06 &&
                    kotlin.math.abs(existing.lng - item.lng) < 0.06
            }
            if (!dup) {
                collected.add(
                    item.copy(
                        name = name.take(60),
                        region = AppStrings.cleanRegionName(item.region).take(60),
                        country = item.country.trim().take(50),
                    )
                )
            }
        }

        if (provider == WeatherProvider.OPEN_WEATHER_MAP && owmApiKey.isNotBlank()) {
            runCatching {
                val encKey = URLEncoder.encode(owmApiKey.trim(), "UTF-8")
                val (code, body) = httpGetText(
                    "https://api.openweathermap.org/geo/1.0/direct?q=$encQuery&limit=6&appid=$encKey"
                )
                if (code in 200..299) {
                    val arr = JSONArray(body)
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val lat = obj.optDouble("lat", Double.NaN)
                        val lng = obj.optDouble("lon", Double.NaN)
                        pushUnique(
                            PlaceSearchResult(
                                name = obj.optString("name", clean),
                                region = obj.optString("state", obj.optString("country", "")),
                                country = obj.optString("country", ""),
                                lat = lat,
                                lng = lng,
                                placeType = "City",
                            )
                        )
                    }
                }
            }
        }

        if (collected.size < 4) {
            runCatching {
                val (code, body) = httpGetText(
                    "https://geocoding-api.open-meteo.com/v1/search?name=$encQuery&count=6&language=${AppStrings.apiLangCode()}&format=json"
                )
                if (code in 200..299) {
                    val arr = JSONObject(body).optJSONArray("results") ?: JSONArray()
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        pushUnique(
                            PlaceSearchResult(
                                name = obj.optString("name", clean),
                                region = obj.optString("admin1", obj.optString("country", "")),
                                country = obj.optString("country", ""),
                                lat = obj.optDouble("latitude", Double.NaN),
                                lng = obj.optDouble("longitude", Double.NaN),
                                placeType = AppStrings.placeType("City"),
                            )
                        )
                    }
                }
            }
        }

        // Supplement with Nominatim for landmarks, towns, districts, airports, and places
        if (collected.size < 3) {
            runCatching {
                val (code, body) = httpGetText(
                    "https://nominatim.openstreetmap.org/search?q=$encQuery&format=jsonv2&addressdetails=1&limit=5"
                )
                if (code in 200..299) {
                    val arr = JSONArray(body)
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val addr = obj.optJSONObject("address") ?: JSONObject()
                        val displayFirst = obj.optString("name", "").ifBlank {
                            obj.optString("display_name", clean).substringBefore(",").trim()
                        }
                        val locality = listOf("city", "town", "village", "municipality", "state", "county")
                            .firstNotNullOfOrNull { key -> addr.optString(key, "").takeIf { it.isNotBlank() } }
                            .orEmpty()
                        val country = addr.optString("country", "")
                        val region = if (locality.isNotBlank() && !locality.equals(displayFirst, ignoreCase = true)) {
                            locality
                        } else {
                            addr.optString("state", addr.optString("county", country))
                                .ifBlank { AppStrings.tr("Saved Place", "Zapisane miejsce") }
                        }
                        val rawType = obj.optString("type", obj.optString("category", "Place"))
                            .replace("_", " ")
                            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
                            .take(24)
                        pushUnique(
                            PlaceSearchResult(
                                name = displayFirst.ifBlank { clean },
                                region = region,
                                country = country,
                                lat = obj.optString("lat", "").toDoubleOrNull() ?: Double.NaN,
                                lng = obj.optString("lon", "").toDoubleOrNull() ?: Double.NaN,
                                placeType = AppStrings.placeType(rawType),
                            )
                        )
                    }
                }
            }
        }

        return collected.take(6)
    }

    fun reverseGeocode(
        lat: Double,
        lng: Double,
        provider: WeatherProvider,
        owmApiKey: String,
    ): PlaceSearchResult {
        val latStr = String.format(Locale.US, "%.5f", lat)
        val lngStr = String.format(Locale.US, "%.5f", lng)

        val fallbackLocName = AppStrings.tr("Current Location", "Bieżąca lokalizacja")
        val fallbackGpsRegion = AppStrings.tr("GPS Location", "Lokalizacja GPS")

        if (provider == WeatherProvider.OPEN_WEATHER_MAP && owmApiKey.isNotBlank()) {
            val owmResult = runCatching {
                val encKey = URLEncoder.encode(owmApiKey.trim(), "UTF-8")
                val (code, body) = httpGetText(
                    "https://api.openweathermap.org/geo/1.0/reverse?lat=$latStr&lon=$lngStr&limit=1&appid=$encKey"
                )
                if (code in 200..299) {
                    val first = JSONArray(body).optJSONObject(0)
                    if (first != null) {
                        PlaceSearchResult(
                            name = first.optString("name", fallbackLocName).take(60),
                            region = first.optString("state", first.optString("country", fallbackGpsRegion)).take(60),
                            country = first.optString("country", "").take(50),
                            lat = lat,
                            lng = lng,
                            placeType = fallbackLocName,
                        )
                    } else null
                } else null
            }.getOrNull()
            if (owmResult != null) return owmResult
        }

        val nomResult = runCatching {
            val (code, body) = httpGetText(
                "https://nominatim.openstreetmap.org/reverse?lat=$latStr&lon=$lngStr&format=jsonv2&zoom=14&addressdetails=1"
            )
            if (code in 200..299) {
                val obj = JSONObject(body)
                val addr = obj.optJSONObject("address") ?: JSONObject()
                val cityLike = listOf(
                    "city", "town", "village", "municipality", "suburb", "neighbourhood", "county"
                ).firstNotNullOfOrNull { key -> addr.optString(key, "").takeIf { it.isNotBlank() } }
                    ?: obj.optString("name", "").takeIf { it.isNotBlank() }
                    ?: fallbackLocName
                val region = listOf("state", "region", "county", "country")
                    .firstNotNullOfOrNull { key -> addr.optString(key, "").takeIf { it.isNotBlank() } }
                    ?: fallbackGpsRegion
                PlaceSearchResult(
                    name = cityLike.take(60),
                    region = AppStrings.cleanRegionName(region).take(60),
                    country = addr.optString("country", "").take(50),
                    lat = lat,
                    lng = lng,
                    placeType = fallbackLocName,
                )
            } else null
        }.getOrNull()

        return nomResult ?: PlaceSearchResult(
            name = fallbackLocName,
            region = String.format(Locale.US, "%.2f°, %.2f°", lat, lng),
            country = "",
            lat = lat,
            lng = lng,
            placeType = fallbackLocName,
        )
    }

    // -------------------------------------------------------------------------
    // Google Maps Platform Weather API (currentConditions + 24h hourly + 7d daily)
    // -------------------------------------------------------------------------
    private fun fetchGoogleWeather(baseCity: WeatherCityData, apiKey: String): WeatherCityData {
        val latStr = String.format(Locale.US, "%.4f", baseCity.lat)
        val lngStr = String.format(Locale.US, "%.4f", baseCity.lng)
        val encKey = URLEncoder.encode(apiKey, "UTF-8")
        val lang = AppStrings.apiLangCode()
        val headers = mapOf("X-Goog-Maps-Solution-ID" to GOOGLE_MAPS_SOLUTION_ID)

        val (curCode, curBody) = httpGetText(
            "https://weather.googleapis.com/v1/currentConditions:lookup?key=$encKey&location.latitude=$latStr&location.longitude=$lngStr&unitsSystem=METRIC&languageCode=$lang",
            extraHeaders = headers,
        )
        if (curCode == 401 || curCode == 403) {
            throw IllegalStateException(
                AppStrings.tr(
                    "Google Maps Weather rejected the API key. Check Weather API enablement & restrictions.",
                    "Google Maps Weather odrzucił klucz API. Sprawdź włączenie Weather API i ograniczenia klucza.",
                )
            )
        }
        if (curCode == 429) {
            throw IllegalStateException(
                AppStrings.tr(
                    "Unable to load Google Maps Weather data. Please check your network or API quota.",
                    "Nie udało się pobrać danych Google Maps Weather. Sprawdź sieć lub limit API.",
                )
            )
        }
        if (curCode !in 200..299) {
            throw IllegalStateException("Google Maps Weather error ($curCode)")
        }

        val (hrCode, hrBody) = httpGetText(
            "https://weather.googleapis.com/v1/forecast/hours:lookup?key=$encKey&location.latitude=$latStr&location.longitude=$lngStr&unitsSystem=METRIC&hours=24&pageSize=24&languageCode=$lang",
            extraHeaders = headers,
        )
        val (dyCode, dyBody) = httpGetText(
            "https://weather.googleapis.com/v1/forecast/days:lookup?key=$encKey&location.latitude=$latStr&location.longitude=$lngStr&unitsSystem=METRIC&days=7&pageSize=7&languageCode=$lang",
            extraHeaders = headers,
        )

        val cur = JSONObject(curBody)
        val hoursRoot = if (hrCode in 200..299) JSONObject(hrBody) else JSONObject()
        val daysRoot = if (dyCode in 200..299) JSONObject(dyBody) else JSONObject()

        val curCondObj = cur.optJSONObject("weatherCondition")
        val (cond, condLabel) = mapGoogleWeatherType(
            curCondObj?.optString("type", ""),
            curCondObj?.optJSONObject("description")?.optString("text", ""),
        )

        val tempC = cur.optJSONObject("temperature")?.optDouble("degrees", baseCity.tempC.toDouble())?.roundToInt()
            ?: baseCity.tempC
        val feelsLikeC = cur.optJSONObject("feelsLikeTemperature")?.optDouble("degrees", tempC.toDouble())?.roundToInt()
            ?: tempC
        val humidity = cur.optInt("relativeHumidity", baseCity.humidity).coerceIn(1, 100)
        val rawDewPoint = cur.optJSONObject("dewPoint")?.optDouble("degrees", Double.NaN)
        val dewPointC = if (rawDewPoint != null && rawDewPoint.isFinite()) {
            rawDewPoint.roundToInt()
        } else {
            computeDewPointC(tempC, humidity)
        }

        val windObj = cur.optJSONObject("wind")
        val windKmh = windObj?.optJSONObject("speed")?.optDouble("value", baseCity.windKmh.toDouble())?.roundToInt()
            ?: baseCity.windKmh
        val windGustKmh = windObj?.optJSONObject("gust")?.optDouble("value", max(windKmh + 8.0, windKmh * 1.35))?.roundToInt()
            ?: max(windKmh + 8, (windKmh * 1.35).roundToInt())
        val windDeg = windObj?.optJSONObject("direction")?.optDouble("degrees", 225.0) ?: 225.0
        val visibilityKm = ((cur.optJSONObject("visibility")?.optDouble("distance", 10.0) ?: 10.0) * 10.0).roundToInt() / 10.0
        val pressureHpa = cur.optJSONObject("airPressure")?.optDouble("meanSeaLevelMillibars", 1013.0)?.roundToInt() ?: 1013

        val curPrecip = cur.optJSONObject("precipitation")
        val curRainQpf = curPrecip?.optJSONObject("qpf")?.optDouble("quantity", 0.0) ?: 0.0
        val curSnowQpf = curPrecip?.optJSONObject("snowQpf")?.optDouble("quantity", 0.0) ?: 0.0
        val curRain1h = max(curRainQpf, curSnowQpf).coerceAtLeast(0.0)
        val curProb = curPrecip?.optJSONObject("probability")?.optInt("percent", 0) ?: 0

        val forecastHours = hoursRoot.optJSONArray("forecastHours") ?: JSONArray()
        val firstHrPrecip = forecastHours.optJSONObject(0)?.optJSONObject("precipitation")
        val nextHrRate = max(
            firstHrPrecip?.optJSONObject("qpf")?.optDouble("quantity", curRain1h) ?: curRain1h,
            firstHrPrecip?.optJSONObject("snowQpf")?.optDouble("quantity", 0.0) ?: 0.0,
        ).coerceAtLeast(0.0)
        val nextHrProb = firstHrPrecip?.optJSONObject("probability")?.optInt("percent", curProb) ?: curProb

        val nowcast60m = (0..11).map { i ->
            val t = i / 11.0
            val rate = ((curRain1h * (1.0 - t * 0.65) + nextHrRate * (t * 0.65)) * 100.0).roundToInt() / 100.0
            val interpProb = (curProb * (1.0 - t) + nextHrProb * t).roundToInt().coerceIn(0, 100)
            val prob = if (rate >= 0.1) max(interpProb, min(98, (45.0 + rate * 10.0).roundToInt())) else interpProb
            buildRainMinutePoint(i * 5, rate, prob)
        }
        val peak60m = nowcast60m.maxOfOrNull { it.mmPerHour } ?: 0.0

        val hourlyList = mutableListOf<HourlyForecastItem>()
        val hoursByDate = mutableMapOf<String, MutableList<JSONObject>>()
        for (i in 0 until forecastHours.length()) {
            val h = forecastHours.optJSONObject(i) ?: continue
            val ddt = h.optJSONObject("displayDateTime")
            val y = ddt?.optInt("year", 0) ?: 0
            val m = ddt?.optInt("month", 0) ?: 0
            val d = ddt?.optInt("day", 0) ?: 0
            if (y > 0 && m > 0 && d > 0) {
                val key = String.format(Locale.US, "%04d-%02d-%02d", y, m, d)
                hoursByDate.getOrPut(key) { mutableListOf() }.add(h)
            }
            if (hourlyList.size < 12) {
                val hrNum = ddt?.optInt("hours", i) ?: i
                val timeLabel = if (i == 0) AppStrings.nowLabel() else String.format(Locale.US, "%02d:00", hrNum)
                val hc = h.optJSONObject("weatherCondition")
                val (hCond, _) = mapGoogleWeatherType(
                    hc?.optString("type", ""),
                    hc?.optJSONObject("description")?.optString("text", ""),
                )
                val hp = h.optJSONObject("precipitation")
                val hMm = max(
                    hp?.optJSONObject("qpf")?.optDouble("quantity", 0.0) ?: 0.0,
                    hp?.optJSONObject("snowQpf")?.optDouble("quantity", 0.0) ?: 0.0,
                )
                hourlyList.add(
                    HourlyForecastItem(
                        time = timeLabel,
                        tempC = h.optJSONObject("temperature")?.optDouble("degrees", tempC.toDouble())?.roundToInt() ?: tempC,
                        condition = hCond,
                        rainChance = hp?.optJSONObject("probability")?.optInt("percent", 0) ?: 0,
                        rainMm = (hMm * 10.0).roundToInt() / 10.0,
                        windKmh = h.optJSONObject("wind")?.optJSONObject("speed")?.optDouble("value", windKmh.toDouble())?.roundToInt()
                            ?: windKmh,
                    )
                )
            }
        }

        val forecastDays = daysRoot.optJSONArray("forecastDays") ?: JSONArray()
        val dailyList = mutableListOf<DailyForecastItem>()
        val targetHours = listOf(0, 3, 6, 9, 12, 15, 18, 21)
        for (i in 0 until min(7, forecastDays.length())) {
            val dObj = forecastDays.optJSONObject(i) ?: continue
            val dd = dObj.optJSONObject("displayDate")
            val y = dd?.optInt("year", 0) ?: 0
            val m = dd?.optInt("month", 0) ?: 0
            val dayNum = dd?.optInt("day", 0) ?: 0
            val dKey = if (y > 0 && m > 0 && dayNum > 0) {
                String.format(Locale.US, "%04d-%02d-%02d", y, m, dayNum)
            } else {
                SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(System.currentTimeMillis() + i * 86_400_000L))
            }
            val (dayLabel, dateLabel) = formatDayShort(dKey, i)

            val dayPart = dObj.optJSONObject("daytimeForecast")
            val nightPart = dObj.optJSONObject("nighttimeForecast")
            val primaryPart = dayPart ?: nightPart
            val dc = primaryPart?.optJSONObject("weatherCondition")
            val (dCond, dCondLabel) = mapGoogleWeatherType(
                dc?.optString("type", ""),
                dc?.optJSONObject("description")?.optString("text", ""),
            )

            val dp = dayPart?.optJSONObject("precipitation")
            val np = nightPart?.optJSONObject("precipitation")
            val dProb = max(
                dp?.optJSONObject("probability")?.optInt("percent", 0) ?: 0,
                np?.optJSONObject("probability")?.optInt("percent", 0) ?: 0,
            )
            val dTotalMm = (
                max(
                    dp?.optJSONObject("qpf")?.optDouble("quantity", 0.0) ?: 0.0,
                    dp?.optJSONObject("snowQpf")?.optDouble("quantity", 0.0) ?: 0.0,
                ) + max(
                    np?.optJSONObject("qpf")?.optDouble("quantity", 0.0) ?: 0.0,
                    np?.optJSONObject("snowQpf")?.optDouble("quantity", 0.0) ?: 0.0,
                )
            ).let { (it * 10.0).roundToInt() / 10.0 }

            val dWind = max(
                dayPart?.optJSONObject("wind")?.optJSONObject("speed")?.optDouble("value", 0.0)?.roundToInt() ?: 0,
                nightPart?.optJSONObject("wind")?.optJSONObject("speed")?.optDouble("value", 0.0)?.roundToInt() ?: 0,
            ).let { if (it > 0) it else windKmh }

            val dayHours = hoursByDate[dKey]
            val nextDObj = forecastDays.optJSONObject(i + 1)
            val nextDd = nextDObj?.optJSONObject("displayDate")
            val nextKey = if (nextDd != null && nextDd.optInt("year", 0) > 0) {
                String.format(
                    Locale.US,
                    "%04d-%02d-%02d",
                    nextDd.optInt("year", 0),
                    nextDd.optInt("month", 0),
                    nextDd.optInt("day", 0),
                )
            } else {
                SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(System.currentTimeMillis() + (i + 1) * 86_400_000L))
            }
            val nextDayHours = hoursByDate[nextKey]
            var dayRainSlots: List<DayRainSlot>? = null
            var dayTempSlots: List<DayTempSlot>? = null
            if (dayHours != null && dayHours.size >= 10) {
                val rSlots = mutableListOf<DayRainSlot>()
                val tSlots = mutableListOf<DayTempSlot>()
                for (targetH in targetHours) {
                    val match = dayHours.firstOrNull { h ->
                        val hVal = h.optJSONObject("displayDateTime")?.optInt("hours", -1) ?: -1
                        hVal in targetH until (targetH + 3)
                    } ?: dayHours.first()
                    val lbl = String.format(Locale.US, "%02d:00", targetH)
                    val mp = match.optJSONObject("precipitation")
                    val mm = max(
                        mp?.optJSONObject("qpf")?.optDouble("quantity", 0.0) ?: 0.0,
                        mp?.optJSONObject("snowQpf")?.optDouble("quantity", 0.0) ?: 0.0,
                    )
                    rSlots.add(
                        DayRainSlot(
                            hourLabel = lbl,
                            mmPerHour = (mm * 100.0).roundToInt() / 100.0,
                            rainChance = mp?.optJSONObject("probability")?.optInt("percent", 0) ?: 0,
                        )
                    )
                    val tVal = match.optJSONObject("temperature")?.optDouble("degrees", tempC.toDouble())?.roundToInt() ?: tempC
                    val fVal = match.optJSONObject("feelsLikeTemperature")?.optDouble("degrees", tVal.toDouble())?.roundToInt() ?: tVal
                    tSlots.add(DayTempSlot(hourLabel = lbl, tempC = tVal, feelsLikeC = fVal))
                }
                // Closing midnight (00:00) slot from next day's 00:00 hour (or last hour of day)
                val midnightMatch = nextDayHours?.firstOrNull { h ->
                    (h.optJSONObject("displayDateTime")?.optInt("hours", -1) ?: -1) == 0
                } ?: dayHours.lastOrNull()
                if (midnightMatch != null) {
                    val mp = midnightMatch.optJSONObject("precipitation")
                    val mm = max(
                        mp?.optJSONObject("qpf")?.optDouble("quantity", 0.0) ?: 0.0,
                        mp?.optJSONObject("snowQpf")?.optDouble("quantity", 0.0) ?: 0.0,
                    )
                    rSlots.add(
                        DayRainSlot(
                            hourLabel = "00:00",
                            mmPerHour = (mm * 100.0).roundToInt() / 100.0,
                            rainChance = mp?.optJSONObject("probability")?.optInt("percent", 0) ?: 0,
                        )
                    )
                    val tVal = midnightMatch.optJSONObject("temperature")?.optDouble("degrees", tempC.toDouble())?.roundToInt() ?: tempC
                    val fVal = midnightMatch.optJSONObject("feelsLikeTemperature")?.optDouble("degrees", tVal.toDouble())?.roundToInt() ?: tVal
                    tSlots.add(DayTempSlot(hourLabel = "00:00", tempC = tVal, feelsLikeC = fVal))
                } else {
                    rSlots.add(rSlots.last().copy(hourLabel = "00:00"))
                    tSlots.add(tSlots.last().copy(hourLabel = "00:00"))
                }
                dayRainSlots = rSlots
                dayTempSlots = tSlots
            }

            dailyList.add(
                DailyForecastItem(
                    day = dayLabel,
                    date = dateLabel,
                    condition = dCond,
                    conditionLabel = dCondLabel,
                    lowC = dObj.optJSONObject("minTemperature")?.optDouble("degrees", (tempC - 3).toDouble())?.roundToInt()
                        ?: (tempC - 3),
                    highC = dObj.optJSONObject("maxTemperature")?.optDouble("degrees", (tempC + 3).toDouble())?.roundToInt()
                        ?: (tempC + 3),
                    rainChance = dProb,
                    rainTotalMm = dTotalMm,
                    rainWindow = dayRainSlots?.let { computeRainWindow(it) }
                        ?: if (dTotalMm > 0.2) AppStrings.tr("Showers likely", "Możliwe opady")
                        else AppStrings.tr("Dry all day", "Sucho cały dzień"),
                    dayRainSlots = dayRainSlots,
                    dayTempSlots = dayTempSlots,
                    windKmh = dWind,
                )
            )
        }

        val roadCondition = deriveRoadCondition(curRain1h, peak60m, tempC, cond)
        val (headline, subtext) = deriveRainHeadline(nowcast60m, baseCity.name, cond, visibilityKm)
        val highC = dailyList.firstOrNull()?.highC ?: (tempC + 2)
        val lowC = dailyList.firstOrNull()?.lowC ?: (tempC - 2)

        val isDay = cur.optBoolean("isDaytime", true)
        val sunEvents = forecastDays.optJSONObject(0)?.optJSONObject("sunEvents")
        val sunriseStr = extractIsoLocalHhMm(sunEvents?.optString("sunriseTime", ""))
        val sunsetStr = extractIsoLocalHhMm(sunEvents?.optString("sunsetTime", ""))
        val nowHhMm = SimpleDateFormat("HH:mm", Locale.US).format(Date())
        val (daylightLeft, daylightProg) = computeDaylightStats(nowHhMm, sunriseStr, sunsetStr, isDay)
        val pressureTrend = when {
            pressureHpa <= 1004 -> "Falling"
            pressureHpa >= 1022 -> "Rising"
            else -> "Steady"
        }

        return baseCity.copy(
            tempC = tempC,
            feelsLikeC = feelsLikeC,
            highC = highC,
            lowC = lowC,
            condition = cond,
            conditionLabel = condLabel,
            rainRateMmH = (max(curRain1h, nowcast60m.firstOrNull()?.mmPerHour ?: 0.0) * 10.0).roundToInt() / 10.0,
            rainSummaryHeadline = headline,
            rainSummarySubtext = subtext,
            roadCondition = roadCondition,
            wiperRecommendation = deriveWiper(max(curRain1h, peak60m * 0.65), cond),
            drivingAdvisory = deriveDrivingAdvisory(roadCondition, visibilityKm, windGustKmh, tempC, cond),
            visibilityKm = visibilityKm,
            windKmh = windKmh,
            windGustKmh = windGustKmh,
            windDirection = degToCompass(windDeg),
            humidity = humidity,
            dewPointC = dewPointC,
            nowcast60m = nowcast60m,
            hourly = hourlyList.ifEmpty { baseCity.hourly },
            daily = dailyList.ifEmpty { baseCity.daily },
            dataSourceLabel = "Google Maps Weather",
            pressureHpa = pressureHpa,
            pressureTrend = pressureTrend,
            isDay = isDay,
            sunriseTime = sunriseStr,
            sunsetTime = sunsetStr,
            daylightMinutesLeft = daylightLeft,
            daylightProgress = daylightProg,
        )
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------
    private fun httpGetText(
        urlString: String,
        extraHeaders: Map<String, String> = emptyMap(),
    ): Pair<Int, String> {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Accept-Language", AppStrings.apiLangCode())
            setRequestProperty("User-Agent", "OneUiAutoWeather/1.4")
            extraHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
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

    private fun derivePressureTrend(currentHpa: Double, earlierHpa: Double): String {
        val delta = currentHpa - earlierHpa
        return when {
            delta >= 1.4 -> "Rising"
            delta <= -1.4 -> "Falling"
            else -> "Steady"
        }
    }

    private fun parseHhMmToMinutes(hhmm: String): Int? {
        val parts = hhmm.trim().split(":")
        if (parts.size < 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return h * 60 + m
    }

    private fun extractIsoLocalHhMm(iso: String?): String {
        if (iso.isNullOrBlank()) return ""
        return runCatching {
            val utcFmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val cleaned = iso.substringBefore(".").substringBefore("Z").substringBefore("+")
            val parsed = utcFmt.parse(cleaned) ?: return ""
            SimpleDateFormat("HH:mm", Locale.US).format(parsed)
        }.getOrDefault("")
    }

    private fun computeDaylightStats(
        curHhMm: String,
        sunriseHhMm: String,
        sunsetHhMm: String,
        isDay: Boolean,
    ): Pair<Int?, Float?> {
        val sr = parseHhMmToMinutes(sunriseHhMm) ?: return null to null
        val ss = parseHhMmToMinutes(sunsetHhMm) ?: return null to null
        val cur = parseHhMmToMinutes(curHhMm) ?: return null to null
        val daySpan = (ss - sr).coerceAtLeast(60)
        return if (isDay && cur in sr..ss) {
            val left = (ss - cur).coerceAtLeast(0)
            val progress = ((cur - sr).toFloat() / daySpan.toFloat()).coerceIn(0f, 1f)
            left to progress
        } else {
            val nightSpan = (24 * 60 - (ss - sr)).coerceAtLeast(60)
            val leftUntilSunrise = when {
                cur < sr -> sr - cur
                cur >= ss -> (24 * 60 - cur) + sr
                else -> 0
            }
            val elapsedNight = when {
                cur >= ss -> cur - ss
                cur < sr -> (24 * 60 - ss) + cur
                cur - sr < ss - cur -> nightSpan
                else -> 0
            }
            val nightProgress = (elapsedNight.toFloat() / nightSpan.toFloat()).coerceIn(0f, 1f)
            leftUntilSunrise to nightProgress
        }
    }

    private fun mapWmoCode(code: Int): Pair<WeatherCondition, String> = when {
        code == 0 -> WeatherCondition.CLEAR to AppStrings.tr("Clear Skies", "Bezchmurnie")
        code == 1 || code == 2 -> WeatherCondition.PARTLY_CLOUDY to AppStrings.tr("Partly Cloudy", "Częściowe zachmurzenie")
        code == 3 -> WeatherCondition.CLOUDY to AppStrings.tr("Overcast", "Pochmurno")
        code == 45 || code == 48 -> WeatherCondition.FOG to AppStrings.tr("Fog & Mist", "Mgła i zamglenia")
        code == 56 || code == 57 -> WeatherCondition.SLEET to AppStrings.tr("Freezing Drizzle", "Marznąca mżawka")
        code in 51..55 -> WeatherCondition.DRIZZLE to AppStrings.tr("Light Drizzle", "Lekka mżawka")
        code == 61 || code == 63 || code == 80 || code == 81 -> WeatherCondition.RAIN to AppStrings.tr("Steady Rain", "Opady deszczu")
        code == 66 || code == 67 -> WeatherCondition.SLEET to AppStrings.tr("Freezing Rain", "Marznący deszcz")
        code == 65 || code == 82 -> WeatherCondition.HEAVY_RAIN to AppStrings.tr("Heavy Rain", "Silny deszcz")
        code == 71 -> WeatherCondition.SNOW to AppStrings.tr("Light Snow", "Lekki śnieg")
        code == 73 || code == 77 || code == 85 -> WeatherCondition.SNOW to AppStrings.tr("Snowfall", "Opady śniegu")
        code == 75 || code == 86 -> WeatherCondition.SNOW to AppStrings.tr("Heavy Snow", "Silny śnieg")
        code >= 95 -> WeatherCondition.THUNDERSTORM to AppStrings.tr("Thunderstorm", "Burza")
        else -> WeatherCondition.CLOUDY to AppStrings.tr("Cloudy", "Pochmurno")
    }

    private fun mapOwmCode(id: Int, desc: String?): Pair<WeatherCondition, String> {
        val label = desc?.trim()?.replaceFirstChar {
            if (it.isLowerCase()) it.titlecase(AppStrings.locale()) else it.toString()
        }.orEmpty()
        val cond = when {
            id in 200..299 -> WeatherCondition.THUNDERSTORM
            id in 300..399 -> WeatherCondition.DRIZZLE
            id == 511 || id in 611..616 -> WeatherCondition.SLEET
            id == 500 || id == 501 || id == 520 || id == 521 -> WeatherCondition.RAIN
            id in 502..599 -> WeatherCondition.HEAVY_RAIN
            id in 600..699 -> WeatherCondition.SNOW
            id in 700..799 -> WeatherCondition.FOG
            id == 800 -> WeatherCondition.CLEAR
            id == 801 || id == 802 -> WeatherCondition.PARTLY_CLOUDY
            else -> WeatherCondition.CLOUDY
        }
        return cond to label.ifEmpty { AppStrings.conditionLabel(cond) }
    }

    private fun mapGoogleWeatherType(rawType: String?, rawDesc: String?): Pair<WeatherCondition, String> {
        val type = rawType?.trim()?.uppercase(Locale.US).orEmpty()
        val label = rawDesc?.trim()?.replaceFirstChar {
            if (it.isLowerCase()) it.titlecase(AppStrings.locale()) else it.toString()
        }.orEmpty()
        val cond = when {
            type.contains("THUNDER") || type.contains("HAIL") -> WeatherCondition.THUNDERSTORM
            (type.contains("RAIN") && type.contains("SNOW")) ||
                type.contains("SLEET") ||
                type.contains("FREEZING") ||
                type.contains("ICE_PELLET") ||
                type.contains("MIXED") -> WeatherCondition.SLEET
            type.contains("SNOW") || type.contains("BLIZZARD") || type.contains("FLURR") ->
                WeatherCondition.SNOW
            type.contains("HEAVY_RAIN") || type.contains("MODERATE_TO_HEAVY_RAIN") || type.contains("PERIODICALLY_HEAVY") ->
                WeatherCondition.HEAVY_RAIN
            type.contains("LIGHT_RAIN") || type.contains("DRIZZLE") || type.contains("CHANCE_OF_SHOWERS") ->
                WeatherCondition.DRIZZLE
            type.contains("RAIN") || type.contains("SHOWER") -> WeatherCondition.RAIN
            type.contains("FOG") || type.contains("MIST") || type.contains("HAZE") -> WeatherCondition.FOG
            type == "CLEAR" || type == "MOSTLY_CLEAR" -> WeatherCondition.CLEAR
            type == "PARTLY_CLOUDY" || type == "MOSTLY_CLOUDY" -> WeatherCondition.PARTLY_CLOUDY
            else -> WeatherCondition.CLOUDY
        }
        return cond to label.ifEmpty { AppStrings.conditionLabel(cond) }
    }

    private fun buildRainMinutePoint(offset: Int, rate: Double, prob: Int): RainMinutePoint {
        val intensity = when {
            rate < 0.08 -> "Dry"
            rate < 2.2 -> "Light Rain"
            rate < 6.5 -> "Moderate Rain"
            else -> "Heavy Rain"
        }
        return RainMinutePoint(
            minuteOffset = offset,
            label = if (offset == 0) AppStrings.nowLabel() else "+$offset min",
            mmPerHour = rate,
            probability = prob,
            intensityLabel = intensity,
            wiperSpeed = deriveWiper(rate),
        )
    }

    private fun deriveWiper(rate: Double, condition: WeatherCondition? = null): String {
        val byRate = when {
            rate >= 6.5 -> "High"
            rate >= 2.2 -> "Normal"
            rate >= 0.08 -> "Intermittent"
            else -> "Off"
        }
        return when (condition) {
            WeatherCondition.HEAVY_RAIN, WeatherCondition.THUNDERSTORM ->
                if (byRate == "High") "High" else "Normal"
            WeatherCondition.DRIZZLE, WeatherCondition.RAIN, WeatherCondition.SLEET, WeatherCondition.SNOW ->
                if (byRate == "Off") "Intermittent" else byRate
            else -> byRate
        }
    }

    private fun computeHourlyEvapMm(
        tempC: Double,
        humidity: Double,
        dewPointC: Double,
        windKmh: Double,
        isDay: Boolean,
        weatherCode: Int,
    ): Double {
        val tempFactor = when {
            tempC <= 0.0 -> 0.02
            tempC <= 5.0 -> 0.02 + tempC * 0.014
            tempC <= 15.0 -> 0.09 + (tempC - 5.0) * 0.026
            else -> (0.35 + (tempC - 15.0) * 0.045).coerceAtMost(0.95)
        }
        val spread = (tempC - dewPointC).coerceAtLeast(0.0)
        val baseRhFactor = ((100.0 - humidity.coerceIn(10.0, 100.0)) / 45.0).coerceIn(0.12, 1.35)
        val rhFactor = when {
            humidity >= 95.0 || spread <= 1.0 -> 0.10
            spread <= 2.0 -> baseRhFactor * 0.45
            spread <= 4.0 -> baseRhFactor * 0.75
            else -> baseRhFactor
        }
        val sunFactor = if (!isDay) {
            0.35
        } else {
            when {
                weatherCode == 0 -> 1.65
                weatherCode == 1 || weatherCode == 2 -> 1.25
                else -> 0.70
            }
        }
        val windFactor = (0.65 + windKmh.coerceAtLeast(0.0) * 0.025).coerceIn(0.65, 1.60)
        return tempFactor * rhFactor * sunFactor * windFactor
    }

    private fun deriveRoadCondition(
        curRate: Double,
        peak60m: Double,
        tempC: Int = 10,
        condition: WeatherCondition = WeatherCondition.CLOUDY,
        surfaceFilmMm: Double = 0.0,
        humidity: Int = 70,
        dewPointC: Int = tempC - 5,
        isDay: Boolean = true,
    ): String {
        val eff = max(curRate, peak60m * 0.75)
        val isLiquidPrecip = condition == WeatherCondition.DRIZZLE ||
            condition == WeatherCondition.RAIN ||
            condition == WeatherCondition.HEAVY_RAIN ||
            condition == WeatherCondition.THUNDERSTORM
        val dewSpread = tempC - dewPointC
        val nightCondensation = !isDay && humidity >= 92 && dewSpread <= 1 && tempC <= 6
        val residualWet = surfaceFilmMm >= 0.45
        val residualDamp = surfaceFilmMm >= 0.06
        return when {
            condition == WeatherCondition.SLEET -> if (tempC <= 0) "Icy" else "Slushy"
            condition == WeatherCondition.SNOW -> "Snowy"
            condition == WeatherCondition.FOG && tempC <= 0 -> "Icy"
            tempC <= 0 && (eff >= 0.08 || isLiquidPrecip || residualWet || residualDamp || nightCondensation) -> "Icy"
            eff >= 7.0 -> "Standing Water"
            eff >= 1.8 || condition == WeatherCondition.HEAVY_RAIN || condition == WeatherCondition.THUNDERSTORM -> "Wet"
            eff >= 0.8 && condition == WeatherCondition.RAIN -> "Wet"
            residualWet -> "Wet"
            eff >= 0.08 || condition == WeatherCondition.DRIZZLE || condition == WeatherCondition.RAIN -> "Damp"
            residualDamp || nightCondensation -> "Damp"
            condition == WeatherCondition.FOG && tempC <= 2 -> "Damp"
            else -> "Dry"
        }
    }

    private fun deriveRainHeadline(
        nowcast: List<RainMinutePoint>,
        cityName: String,
        condition: WeatherCondition = WeatherCondition.CLOUDY,
        visibilityKm: Double = 10.0,
    ): Pair<String, String> {
        val cur = nowcast.firstOrNull()?.mmPerHour ?: 0.0
        val peakPt = nowcast.maxByOrNull { it.mmPerHour }
        val peak = peakPt?.mmPerHour ?: 0.0
        val startMin = nowcast.firstOrNull { it.mmPerHour >= 0.08 }?.minuteOffset
        val endMin = nowcast.drop(1).firstOrNull { it.mmPerHour < 0.08 }?.minuteOffset
        return AppStrings.deriveRainHeadline(
            cur = cur,
            peak = peak,
            peakOffset = peakPt?.minuteOffset ?: 30,
            startMin = startMin,
            endMin = endMin,
            cityName = cityName,
            condition = condition,
            visibilityKm = visibilityKm,
        )
    }

    private fun deriveDrivingAdvisory(
        road: String,
        visKm: Double,
        gustKmh: Int,
        tempC: Int,
        condition: WeatherCondition = WeatherCondition.CLOUDY,
    ): String = AppStrings.deriveDrivingAdvisory(road, visKm, gustKmh, tempC, condition)

    private fun computeRainWindow(slots: List<DayRainSlot>): String {
        val wet = slots.filter { it.mmPerHour >= 0.12 || it.rainChance >= 45 }
        return when {
            wet.isEmpty() -> AppStrings.tr("Dry all day", "Sucho cały dzień")
            wet.size >= 7 -> AppStrings.tr("Most of day", "Większość dnia")
            wet.size == 1 -> AppStrings.tr("Around ${wet.first().hourLabel}", "Około ${wet.first().hourLabel}")
            wet.first().hourLabel == "00:00" && wet.last().hourLabel == "00:00" -> "00:00 – 24:00"
            else -> "${wet.first().hourLabel} – ${wet.last().hourLabel}"
        }
    }

    private fun formatDayShort(isoDate: String, idx: Int): Pair<String, String> {
        val parsed = runCatching {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(isoDate)
        }.getOrNull() ?: Date(System.currentTimeMillis() + idx * 86_400_000L)
        return AppStrings.formatDayName(parsed, idx) to AppStrings.formatShortDate(parsed)
    }

    /**
     * Fetches a lightweight 3-stop Trip Weather forecast (Start now -> Midpoint at +50% ETA -> Destination at arrival ETA)
     * using Open-Meteo hourly point forecasts + IMGW warning check so drivers know road & rain conditions ahead.
     */
    fun fetchRouteWeatherReport(
        origin: WeatherCityData,
        destination: WeatherCityData,
    ): RouteWeatherReport {
        val distKm = haversineKm(origin.lat, origin.lng, destination.lat, destination.lng)
        // Approximate road distance (~1.22x straight-line) and highway average (~82 km/h)
        val roadKm = (distKm * 1.22).coerceAtLeast(5.0)
        val etaMin = ((roadKm / 82.0) * 60.0).roundToInt().coerceIn(10, 480)
        val midLat = (origin.lat + destination.lat) * 0.5
        val midLng = (origin.lng + destination.lng) * 0.5
        val midEta = (etaMin / 2).coerceAtLeast(5)

        val midPlace = runCatching { reverseGeocode(midLat, midLng) }.getOrNull()
        val midLabel = if (midPlace != null && midPlace.name.isNotBlank() && !midPlace.name.equals("Current Location", ignoreCase = true)) {
            midPlace.name
        } else {
            AppStrings.tr("Midpoint", "Połowa trasy")
        }

        val originPt = RouteWeatherPoint(
            role = "ORIGIN",
            label = origin.name,
            lat = origin.lat,
            lng = origin.lng,
            etaMinutes = 0,
            tempC = origin.tempC,
            condition = origin.condition,
            conditionLabel = origin.conditionLabel,
            rainRateMmH = origin.rainRateMmH,
            rainChance = origin.hourly.firstOrNull()?.rainChance ?: if (origin.rainRateMmH > 0.1) 70 else 10,
            roadCondition = origin.roadCondition,
            windGustKmh = origin.windGustKmh,
            imgwLevel = origin.imgwWarnings.maxOfOrNull { it.level } ?: 0,
        )

        val midPt = fetchSingleRoutePoint(
            role = "MIDPOINT",
            label = midLabel,
            lat = midLat,
            lng = midLng,
            etaMinutes = midEta,
            fallback = originPt,
        )

        val destFallback = RouteWeatherPoint(
            role = "DESTINATION",
            label = destination.name,
            lat = destination.lat,
            lng = destination.lng,
            etaMinutes = etaMin,
            tempC = destination.tempC,
            condition = destination.condition,
            conditionLabel = destination.conditionLabel,
            rainRateMmH = destination.rainRateMmH,
            rainChance = destination.hourly.firstOrNull()?.rainChance ?: if (destination.rainRateMmH > 0.1) 65 else 15,
            roadCondition = destination.roadCondition,
            windGustKmh = destination.windGustKmh,
            imgwLevel = destination.imgwWarnings.maxOfOrNull { it.level } ?: 0,
        )
        val destPt = fetchSingleRoutePoint(
            role = "DESTINATION",
            label = destination.name,
            lat = destination.lat,
            lng = destination.lng,
            etaMinutes = etaMin,
            fallback = destFallback,
        )

        val waypoints = listOf(originPt, midPt, destPt)
        val roadRank = mapOf(
            "Dry" to 0,
            "Damp" to 1,
            "Wet" to 2,
            "Standing Water" to 3,
            "Slushy" to 4,
            "Snowy" to 4,
            "Icy" to 5,
        )
        val worstPoint = waypoints.maxByOrNull { pt ->
            (roadRank[pt.roadCondition] ?: 0) * 10 + pt.imgwLevel * 8 + if (pt.windGustKmh >= 55) 4 else 0
        } ?: destPt
        val worstRoad = worstPoint.roadCondition

        val maxRain = waypoints.maxOfOrNull { it.rainRateMmH } ?: 0.0
        val maxGust = waypoints.maxOfOrNull { it.windGustKmh } ?: 0
        val maxImgw = waypoints.maxOfOrNull { it.imgwLevel } ?: 0

        val summaryEn = when {
            maxImgw >= 2 -> "IMGW Level $maxImgw alert along route toward ${destination.name} — drive with extra caution."
            worstRoad == "Icy" || worstRoad == "Slushy" -> "Slick / icy road risk near ${worstPoint.label} (${worstPoint.tempC}°C) — slow down on bridges."
            worstRoad == "Snowy" -> "Snowy stretches expected near ${worstPoint.label} — allow longer braking distance."
            maxRain >= 2.0 -> String.format(Locale.US, "Heavier rain (%.1f mm/h) near %s in ~%d min.", maxRain, worstPoint.label, worstPoint.etaMinutes)
            maxRain >= 0.2 -> "Light rain expected near ${worstPoint.label} — wet tarmac along route."
            maxGust >= 55 -> "Strong crosswinds up to $maxGust km/h along open stretches toward ${destination.name}."
            else -> "Dry & smooth weather corridor expected all the way to ${destination.name}."
        }
        val summaryPl = when {
            maxImgw >= 2 -> "Ostrzeżenie IMGW ${maxImgw}° na trasie do ${destination.name} — zachowaj ostrożność."
            worstRoad == "Icy" || worstRoad == "Slushy" -> "Ryzyko oblodzenia w okolicy ${worstPoint.label} (${worstPoint.tempC}°C) — zwolnij na mostach."
            worstRoad == "Snowy" -> "Zaśnieżona nawierzchnia w okolicy ${worstPoint.label} — zachowaj większy odstęp."
            maxRain >= 2.0 -> String.format(Locale.US, "Silniejszy deszcz (%.1f mm/h) koło %s za ~%d min.", maxRain, worstPoint.label, worstPoint.etaMinutes)
            maxRain >= 0.2 -> "Przelotne opady na trasie w okolicy ${worstPoint.label} — mokra jezdnia."
            maxGust >= 55 -> "Silne podmuchy wiatru bocznego do $maxGust km/h na trasie do ${destination.name}."
            else -> "Spokojna i sucha pogoda na całej trasie do ${destination.name}."
        }

        return RouteWeatherReport(
            originId = origin.id,
            originName = origin.name,
            destinationId = destination.id,
            destinationName = destination.name,
            distanceKm = roadKm,
            etaMinutes = etaMin,
            waypoints = waypoints,
            worstRoad = worstRoad,
            summaryEn = summaryEn,
            summaryPl = summaryPl,
            fetchedAtMs = System.currentTimeMillis(),
        )
    }

    private fun fetchSingleRoutePoint(
        role: String,
        label: String,
        lat: Double,
        lng: Double,
        etaMinutes: Int,
        fallback: RouteWeatherPoint,
    ): RouteWeatherPoint {
        return runCatching {
            val url = String.format(
                Locale.US,
                "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f&hourly=temperature_2m,precipitation,precipitation_probability,weather_code,wind_gusts_10m&forecast_days=2&timezone=auto",
                lat,
                lng,
            )
            val root = JSONObject(httpGetText(url))
            val hr = root.optJSONObject("hourly") ?: return fallback
            val times = hr.optJSONArray("time") ?: return fallback
            val temps = hr.optJSONArray("temperature_2m") ?: return fallback
            val precips = hr.optJSONArray("precipitation") ?: return fallback
            val probs = hr.optJSONArray("precipitation_probability") ?: return fallback
            val codes = hr.optJSONArray("weather_code") ?: return fallback
            val gusts = hr.optJSONArray("wind_gusts_10m") ?: return fallback

            val offsetHours = (etaMinutes / 60.0).roundToInt().coerceIn(0, 12)
            val nowIsoPrefix = SimpleDateFormat("yyyy-MM-dd'T'HH", Locale.US).format(Date())
            var baseIdx = 0
            for (i in 0 until times.length()) {
                if (times.optString(i, "").startsWith(nowIsoPrefix)) {
                    baseIdx = i
                    break
                }
            }
            val idx = (baseIdx + offsetHours).coerceIn(0, (times.length() - 1).coerceAtLeast(0))
            val tC = temps.optDouble(idx, fallback.tempC.toDouble()).roundToInt()
            val rainMm = max(0.0, precips.optDouble(idx, 0.0))
            val prob = probs.optInt(idx, 0)
            val (cond, condLabel) = mapWmoCode(codes.optInt(idx, 3))
            val gust = gusts.optDouble(idx, fallback.windGustKmh.toDouble()).roundToInt()
            val road = deriveRoadCondition(rainMm, rainMm, tC, cond)
            val warnings = runCatching {
                fetchImgwWarningsForLocation(lat, lng, label, "")
            }.getOrDefault(emptyList())

            RouteWeatherPoint(
                role = role,
                label = label,
                lat = lat,
                lng = lng,
                etaMinutes = etaMinutes,
                tempC = tC,
                condition = cond,
                conditionLabel = condLabel,
                rainRateMmH = rainMm,
                rainChance = prob,
                roadCondition = road,
                windGustKmh = gust,
                imgwLevel = warnings.maxOfOrNull { it.level } ?: 0,
            )
        }.getOrDefault(fallback)
    }

    private fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val sinLat = sin(dLat / 2.0)
        val sinLon = sin(dLon / 2.0)
        val a = sinLat * sinLat + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sinLon * sinLon
        return 2.0 * r * atan2(sqrt(a), sqrt(max(0.0, 1.0 - a)))
    }
}
