package com.nikarmo.autoweather.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Automatic English / Polish localization driven by the phone's system language (Locale.getDefault()).
 * When the phone is set to Polish (pl / pl_PL), both the Companion App and Android Auto screens
 * automatically switch to Polish.
 */
object AppStrings {

    val isPolish: Boolean
        get() = Locale.getDefault().language.equals("pl", ignoreCase = true)

    fun tr(en: String, pl: String): String = if (isPolish) pl else en

    fun apiLangCode(): String = if (isPolish) "pl" else "en"

    fun locale(): Locale = if (isPolish) Locale("pl", "PL") else Locale.US

    fun conditionLabel(condition: WeatherCondition, fallbackEn: String = ""): String {
        if (!isPolish) {
            if (fallbackEn.isNotBlank()) return fallbackEn
            return when (condition) {
                WeatherCondition.CLEAR -> "Clear Skies"
                WeatherCondition.PARTLY_CLOUDY -> "Partly Cloudy"
                WeatherCondition.CLOUDY -> "Overcast"
                WeatherCondition.DRIZZLE -> "Light Drizzle"
                WeatherCondition.RAIN -> "Steady Rain"
                WeatherCondition.HEAVY_RAIN -> "Heavy Rain"
                WeatherCondition.SLEET -> "Rain & Snow"
                WeatherCondition.SNOW -> "Snowfall"
                WeatherCondition.THUNDERSTORM -> "Thunderstorm"
                WeatherCondition.FOG -> "Fog & Mist"
            }
        }
        return when (condition) {
            WeatherCondition.CLEAR -> "Bezchmurnie"
            WeatherCondition.PARTLY_CLOUDY -> "Częściowe zachmurzenie"
            WeatherCondition.CLOUDY -> "Pochmurno"
            WeatherCondition.DRIZZLE -> "Lekka mżawka"
            WeatherCondition.RAIN -> "Opady deszczu"
            WeatherCondition.HEAVY_RAIN -> "Silny deszcz"
            WeatherCondition.SLEET -> "Śnieg z deszczem"
            WeatherCondition.SNOW -> "Opady śniegu"
            WeatherCondition.THUNDERSTORM -> "Burza"
            WeatherCondition.FOG -> "Mgła i zamglenia"
        }
    }

    fun carConditionLabel(condition: WeatherCondition, fallbackEn: String = ""): String {
        if (!isPolish) return conditionLabel(condition, fallbackEn)
        return when (condition) {
            WeatherCondition.PARTLY_CLOUDY -> "Częśc. zachm."
            WeatherCondition.FOG -> "Mgła"
            else -> conditionLabel(condition, fallbackEn)
        }
    }

    fun roadCondition(road: String): String {
        if (!isPolish) return road
        return when (road) {
            "Dry" -> "Sucha"
            "Damp" -> "Wilgotna"
            "Wet" -> "Mokra"
            "Standing Water" -> "Kałuże"
            "Slushy" -> "Błoto pośniegowe"
            "Snowy" -> "Zaśnieżona"
            "Icy" -> "Oblodzona"
            else -> road
        }
    }

    fun wiperSpeed(wiper: String): String {
        if (!isPolish) return wiper
        return when (wiper) {
            "Off" -> "Wył."
            "Intermittent" -> "Przerywane"
            "Normal" -> "Normalne"
            "High" -> "Szybkie"
            else -> wiper
        }
    }

    /** What a daily total in millimetres means, in one word. */
    fun rainAmountWord(totalMm: Double): String = when {
        totalMm < 0.1 -> tr("Dry", "Sucho")
        totalMm < 1.0 -> tr("Almost none", "Prawie nic")
        totalMm < 4.0 -> tr("A little", "Mało")
        totalMm < 10.0 -> tr("Moderate", "Umiarkowanie")
        totalMm < 20.0 -> tr("A lot", "Dużo")
        else -> tr("Very much", "Bardzo dużo")
    }

    fun rainIntensity(label: String): String {
        if (!isPolish) {
            return if (label == "Dry") "No rain" else label
        }
        return when (label) {
            "Dry" -> "Brak opadów"
            "Light Rain" -> "Lekki deszcz"
            "Moderate Rain" -> "Umiark. deszcz"
            "Heavy Rain" -> "Silny deszcz"
            else -> label
        }
    }

    fun visibilityStatus(visKm: Double): String = when {
        visKm < 1.0 -> tr("Very Low", "Bardzo słaba")
        visKm < 5.0 -> tr("Reduced", "Ograniczona")
        visKm < 9.0 -> tr("Moderate", "Umiarkowana")
        else -> tr("Clear", "Dobra")
    }

    fun windDir(dir: String): String {
        if (!isPolish) return dir
        return dir
            .replace("W", "Z")
            .replace("E", "W")
            .replace("N", "Pn")
            .replace("S", "Pd")
    }

    fun nowLabel(): String = tr("Now", "Teraz")

    fun todayLabel(): String = tr("Today", "Dziś")

    fun formatDayName(date: Date, idx: Int): String {
        if (idx == 0) return todayLabel()
        if (!isPolish) return SimpleDateFormat("EEE", Locale.US).format(date)
        val raw = SimpleDateFormat("EEE", Locale("pl", "PL")).format(date).replace(".", "")
        return raw.replaceFirstChar { it.titlecase(Locale("pl", "PL")) }
    }

    fun formatShortDate(date: Date): String {
        if (!isPolish) return SimpleDateFormat("MMM d", Locale.US).format(date)
        val raw = SimpleDateFormat("d MMM", Locale("pl", "PL")).format(date).replace(".", "")
        return raw
    }

    fun localizeDayName(day: String): String {
        if (!isPolish) return day
        return when (day) {
            "Today" -> "Dziś"
            "Mon" -> "Pon"
            "Tue" -> "Wt"
            "Wed" -> "Śr"
            "Thu" -> "Czw"
            "Fri" -> "Pt"
            "Sat" -> "Sob"
            "Sun" -> "Ndz"
            else -> day
        }
    }

    fun localizeHourLabel(label: String): String {
        if (!isPolish) return label
        return if (label.equals("Now", ignoreCase = true)) "Teraz" else label
    }

    fun localizeRainWindow(window: String): String {
        if (!isPolish) return window
        return when {
            window.equals("Dry all day", ignoreCase = true) -> "Sucho cały dzień"
            window.equals("Most of day", ignoreCase = true) -> "Większość dnia"
            window.equals("Showers likely", ignoreCase = true) -> "Możliwe opady"
            window.equals("Late evening", ignoreCase = true) -> "Późny wieczór"
            window.equals("Morning", ignoreCase = true) -> "Rano"
            window.equals("All evening", ignoreCase = true) -> "Cały wieczór"
            window.equals("Before sunrise", ignoreCase = true) -> "Przed świtem"
            window.startsWith("Around ") -> "Około " + window.removePrefix("Around ")
            else -> window
        }
    }

    fun localizeRainHeadline(headline: String): String {
        if (!isPolish) return headline
        return when {
            headline.startsWith("Fetching live") -> "Pobieranie prognozy na żywo…"
            headline.equals("No rain expected this hour", ignoreCase = true) -> "Brak deszczu w tej godzinie"
            headline.equals("No snow expected this hour", ignoreCase = true) -> "Brak śniegu w tej godzinie"
            headline.equals("Dense fog · low visibility", ignoreCase = true) -> "Gęsta mgła · słaba widoczność"
            headline.equals("Fog · reduced visibility", ignoreCase = true) -> "Mgła · ograniczona widoczność"
            headline.equals("Rain & snow mix possible", ignoreCase = true) -> "Możliwy śnieg z deszczem"
            headline.equals("Steady rain & snow this hour", ignoreCase = true) -> "Ciągły śnieg z deszczem"
            headline.equals("Heavy rain & snow this hour", ignoreCase = true) -> "Silny śnieg z deszczem"
            headline.equals("Steady rain for the next hour", ignoreCase = true) -> "Ciągły deszcz przez godzinę"
            headline.equals("Heavy rain for the next hour", ignoreCase = true) -> "Silny deszcz przez godzinę"
            headline.equals("Steady snow for the next hour", ignoreCase = true) -> "Ciągły śnieg przez godzinę"
            headline.equals("Heavy snow for the next hour", ignoreCase = true) -> "Silny śnieg przez godzinę"
            headline.startsWith("Rain & snow in ") -> {
                val mins = headline.removePrefix("Rain & snow in ").removeSuffix(" min")
                "Śnieg z deszczem za $mins min"
            }
            headline.startsWith("Rain & snow ending in ") -> {
                val mins = headline.removePrefix("Rain & snow ending in ").removeSuffix(" min")
                "Koniec śniegu z deszczem za $mins min"
            }
            headline.startsWith("Snow starting in ") -> {
                val mins = headline.removePrefix("Snow starting in ").removeSuffix(" min")
                "Śnieg za $mins min"
            }
            headline.startsWith("Snow ending in ") -> {
                val mins = headline.removePrefix("Snow ending in ").removeSuffix(" min")
                "Koniec śniegu za $mins min"
            }
            headline.startsWith("Light snow ending in ") -> {
                val mins = headline.removePrefix("Light snow ending in ").removeSuffix(" min")
                "Koniec śniegu za $mins min"
            }
            headline.startsWith("Rain starting in ") -> {
                val mins = headline.removePrefix("Rain starting in ").removeSuffix(" min")
                "Deszcz za $mins min"
            }
            headline.startsWith("Light rain ending in ") -> {
                val mins = headline.removePrefix("Light rain ending in ").removeSuffix(" min")
                "Koniec mżawki za $mins min"
            }
            headline.startsWith("Rain ending in ") -> {
                val mins = headline.removePrefix("Rain ending in ").removeSuffix(" min")
                "Koniec deszczu za $mins min"
            }
            headline.startsWith("Heavy downpour in ") -> {
                val mins = headline.removePrefix("Heavy downpour in ").removeSuffix(" min")
                "Ulewa za $mins min"
            }
            else -> headline
        }
    }

    fun deriveRainHeadline(
        cur: Double,
        peak: Double,
        peakOffset: Int,
        startMin: Int?,
        endMin: Int?,
        cityName: String,
        condition: WeatherCondition = WeatherCondition.CLOUDY,
        visibilityKm: Double = 10.0,
    ): Pair<String, String> {
        val isSnow = condition == WeatherCondition.SNOW
        val isSleet = condition == WeatherCondition.SLEET
        val isFog = condition == WeatherCondition.FOG
        val isDrizzleOrRain = condition == WeatherCondition.DRIZZLE ||
            condition == WeatherCondition.RAIN ||
            condition == WeatherCondition.HEAVY_RAIN ||
            condition == WeatherCondition.THUNDERSTORM

        if (peak < 0.08) {
            return when {
                isFog && visibilityKm < 1.0 -> tr(
                    "Dense fog · low visibility",
                    "Gęsta mgła · słaba widoczność",
                ) to tr(
                    String.format(Locale.US, "Visibility %.1f km across %s; use fog lights and reduce speed.", visibilityKm, cityName),
                    String.format(Locale.US, "Widoczność %.1f km w %s; włącz światła przeciwmgłowe i zwolnij.", visibilityKm, cityName),
                )
                isFog -> tr(
                    "Fog · reduced visibility",
                    "Mgła · ograniczona widoczność",
                ) to tr(
                    String.format(Locale.US, "Visibility %.1f km across %s; use dipped headlights and widen distance.", visibilityKm, cityName),
                    String.format(Locale.US, "Widoczność %.1f km w %s; włącz światła mijania i zachowaj dystans.", visibilityKm, cityName),
                )
                isSleet -> tr(
                    "Rain & snow mix possible",
                    "Możliwy śnieg z deszczem",
                ) to tr(
                    "Wet slush and slick patches possible across $cityName.",
                    "Możliwe błoto pośniegowe i śliska nawierzchnia w $cityName.",
                )
                isSnow -> tr("Light snow flurries possible", "Możliwy przelotny śnieg") to tr(
                    "Cold conditions across $cityName; watch for slick patches.",
                    "Zimowe warunki w $cityName; uwaga na śliskie odcinki.",
                )
                isDrizzleOrRain -> tr("Light drizzle this hour", "Lekka mżawka w tej godzinie") to tr(
                    "Damp pavement across $cityName; watch for reduced grip.",
                    "Wilgotna nawierzchnia w $cityName; zachowaj ostrożność.",
                )
                else -> tr(
                    "No rain expected this hour",
                    "Brak deszczu w tej godzinie",
                ) to tr(
                    "No precipitation expected across $cityName for the next 60 minutes.",
                    "Brak opadów w $cityName przez najbliższe 60 minut.",
                )
            }
        }
        if (cur < 0.08) {
            val s = startMin ?: 15
            val startHeadline = when {
                isSleet -> tr("Rain & snow in $s min", "Śnieg z deszczem za $s min")
                isSnow -> tr("Snow starting in $s min", "Śnieg za $s min")
                else -> tr("Rain starting in $s min", "Deszcz za $s min")
            }
            return startHeadline to tr(
                String.format(Locale.US, "Peaking around %.1f mm/h near +%dm.", peak, peakOffset),
                String.format(Locale.US, "Maks. około %.1f mm/h w okolicach +%dm.", peak, peakOffset),
            )
        }
        if (endMin != null) {
            return when {
                isSleet -> if (isPolish) {
                    "Koniec śniegu z deszczem za $endMin min" to
                        String.format(Locale.US, "Opady słabną z %.1f mm/h; uwaga na błoto pośniegowe.", cur)
                } else {
                    "Rain & snow ending in $endMin min" to
                        String.format(Locale.US, "Tapering from %.1f mm/h; watch for wet slush after +%dm.", cur, endMin)
                }
                isSnow -> if (isPolish) {
                    "Koniec śniegu za $endMin min" to
                        String.format(Locale.US, "Opady słabną z %.1f mm/h; spokojniej po +%dm.", cur, endMin)
                } else {
                    val prefix = if (cur >= 1.5) "Snow" else "Light snow"
                    "$prefix ending in $endMin min" to
                        String.format(Locale.US, "Tapering from %.1f mm/h; easing after +%dm.", cur, endMin)
                }
                isPolish -> {
                    val prefix = if (cur >= 2.2) "Koniec deszczu" else "Koniec mżawki"
                    "$prefix za $endMin min" to
                        String.format(Locale.US, "Słabnie z %.1f mm/h; suchsze drogi po +%dm.", cur, endMin)
                }
                else -> {
                    val prefix = if (cur >= 2.2) "Rain" else "Light rain"
                    "$prefix ending in $endMin min" to
                        String.format(Locale.US, "Tapering from %.1f mm/h; drier roads after +%dm.", cur, endMin)
                }
            }
        }
        if (isSleet) {
            return if (isPolish) {
                (if (peak >= 3.5) "Silny śnieg z deszczem" else "Ciągły śnieg z deszczem") to
                    String.format(Locale.US, "Opady mieszane do %.1f mm/h w %s; śliska nawierzchnia.", peak, cityName)
            } else {
                (if (peak >= 3.5) "Heavy rain & snow this hour" else "Steady rain & snow this hour") to
                    String.format(Locale.US, "Mixed sleet peaking around %.1f mm/h across %s.", peak, cityName)
            }
        }
        if (isSnow) {
            return if (isPolish) {
                (if (peak >= 3.5) "Silny śnieg przez godzinę" else "Ciągły śnieg przez godzinę") to
                    String.format(Locale.US, "Ciągłe opady śniegu do %.1f mm/h w %s.", peak, cityName)
            } else {
                (if (peak >= 3.5) "Heavy snow for the next hour" else "Steady snow for the next hour") to
                    String.format(Locale.US, "Continuous snowfall peaking around %.1f mm/h across %s.", peak, cityName)
            }
        }
        return if (isPolish) {
            (if (peak >= 6.5) "Silny deszcz przez godzinę" else "Ciągły deszcz przez godzinę") to
                String.format(Locale.US, "Ciągłe opady do %.1f mm/h w %s.", peak, cityName)
        } else {
            (if (peak >= 6.5) "Heavy rain for the next hour" else "Steady rain for the next hour") to
                String.format(Locale.US, "Continuous rainfall peaking around %.1f mm/h across %s.", peak, cityName)
        }
    }

    fun deriveDrivingAdvisory(
        road: String,
        visKm: Double,
        gustKmh: Int,
        tempC: Int,
        condition: WeatherCondition = WeatherCondition.CLOUDY,
    ): String = when {
        road == "Icy" -> tr(
            "Icy road surface; watch for black ice on bridges and reduce speed.",
            "Oblodzona nawierzchnia; uwaga na gołoledź na mostach, zwolnij.",
        )
        condition == WeatherCondition.SLEET || road == "Slushy" -> tr(
            "Rain & snow mix with wet slush; high skid risk, slow down and keep extra distance.",
            "Śnieg z deszczem i błoto pośniegowe; wysokie ryzyko poślizgu, zwolnij i zachowaj dystans.",
        )
        condition == WeatherCondition.FOG && tempC <= 0 -> tr(
            String.format(Locale.US, "Freezing fog (%.1f km vis); use fog lights and watch for black ice.", visKm),
            String.format(Locale.US, "Marznąca mgła (widoczność %.1f km); użyj świateł przeciwmgłowych, uwaga na gołoledź.", visKm),
        )
        condition == WeatherCondition.FOG && visKm < 1.0 -> tr(
            String.format(Locale.US, "Dense fog (%.1f km vis); use fog lights, slow down and widen distance.", visKm),
            String.format(Locale.US, "Gęsta mgła (widoczność %.1f km); włącz światła przeciwmgłowe, zwolnij i zachowaj odstęp.", visKm),
        )
        condition == WeatherCondition.FOG -> tr(
            String.format(Locale.US, "Fog & mist (%.1f km vis); use dipped headlights and watch for slowdowns.", visKm),
            String.format(Locale.US, "Mgła i zamglenia (widoczność %.1f km); włącz światła mijania i zachowaj dystans.", visKm),
        )
        road == "Snowy" -> tr(
            "Snow-covered roads; reduce speed and allow longer braking distance.",
            "Zaśnieżona nawierzchnia; zwolnij i zachowaj duży odstęp przy hamowaniu.",
        )
        tempC <= 1 && road != "Dry" -> tr(
            "Near-freezing wet roads; watch for black ice on bridges.",
            "Mokra droga blisko 0°C; uwaga na gołoledź na mostach.",
        )
        road == "Standing Water" -> tr(
            "Heavy spray and pooling risk; reduce expressway speed.",
            "Dużo wody na jezdni i ryzyko aquaplaningu; zwolnij.",
        )
        visKm < 1.0 -> tr(
            String.format(Locale.US, "Very low visibility (%.1f km); use fog lights and reduce speed.", visKm),
            String.format(Locale.US, "Bardzo słaba widoczność (%.1f km); włącz światła przeciwmgłowe i zwolnij.", visKm),
        )
        visKm < 3.5 -> tr(
            String.format(Locale.US, "Reduced visibility (%.1f km); use dipped headlights.", visKm),
            String.format(Locale.US, "Ograniczona widoczność (%.1f km); włącz światła mijania i zachowaj dystans.", visKm),
        )
        gustKmh >= 45 -> tr(
            "Strong crosswind gusts up to $gustKmh km/h on bridges and open roads.",
            "Silne podmuchy wiatru do $gustKmh km/h na mostach i otwartych odcinkach.",
        )
        road == "Wet" -> tr(
            "Wet tarmac with moderate spray; allow extra braking distance.",
            "Mokry asfalt; zachowaj większy odstęp przy hamowaniu.",
        )
        road == "Damp" && tempC <= 2 -> tr(
            "Damp road near freezing; watch for slick patches on bridges.",
            "Wilgotna nawierzchnia blisko 0°C; uwaga na lokalną śliskość i mosty.",
        )
        road == "Damp" &&
            condition != WeatherCondition.DRIZZLE &&
            condition != WeatherCondition.RAIN &&
            condition != WeatherCondition.HEAVY_RAIN &&
            condition != WeatherCondition.THUNDERSTORM -> tr(
            "Damp road surface after recent precipitation; allow extra braking distance.",
            "Wilgotna nawierzchnia po wcześniejszych opadach; zachowaj ostrożność.",
        )
        road == "Damp" -> tr(
            "Slightly slick road markings; drive with care.",
            "Lekko śliska nawierzchnia; zachowaj ostrożność.",
        )
        else -> tr(
            "Good driving visibility and dry road surface along main routes.",
            "Dobra widoczność i sucha nawierzchnia na głównych trasach.",
        )
    }

    fun cleanRegionName(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return trimmed
        val stripped = trimmed.replace(
            Regex("^(?:wojew[oó]dztwo|woj\\.?)\\s+", RegexOption.IGNORE_CASE),
            "",
        ).trim()
        if (stripped.isEmpty()) return trimmed
        return stripped.replaceFirstChar { ch ->
            if (ch.isLowerCase()) ch.titlecase(locale()) else ch.toString()
        }
    }

    fun placeType(raw: String): String {
        if (!isPolish) return raw
        return when (raw.lowercase(Locale.US)) {
            "city" -> "Miasto"
            "town" -> "Miasteczko"
            "village" -> "Wieś"
            "airport", "aerodrome" -> "Lotnisko"
            "suburb", "neighbourhood" -> "Dzielnica"
            "current location" -> "Bieżąca lokalizacja"
            else -> "Miejsce"
        }
    }

    fun pressureTrendLabel(trend: String): String = when (trend) {
        "Rising" -> tr("↗ Rising", "↗ Rośnie")
        "Falling" -> tr("↘ Falling", "↘ Spada")
        else -> tr("→ Steady", "→ Stabilne")
    }

    fun crosswindAlert(gustKmh: Int): Pair<String, Boolean>? = when {
        gustKmh >= 60 -> tr("Strong crosswind!", "Silny wiatr boczny!") to true
        gustKmh >= 45 -> tr("Crosswind gusts", "Wiatr boczny") to false
        else -> null
    }

    fun windshieldRisk(tempC: Int, dewPointC: Int, humidity: Int): Pair<String, Boolean>? {
        val spread = tempC - dewPointC
        return when {
            tempC <= 1 && (humidity >= 85 || spread <= 2) ->
                tr("Windshield frost risk", "Ryzyko szronu szyb") to true
            spread <= 2 || (humidity >= 88 && tempC <= 14) ->
                tr("Fogging risk", "Parowanie szyb") to true
            spread <= 4 && humidity >= 78 ->
                tr("Mild fogging", "Możliwe parowanie") to false
            else -> null
        }
    }

    fun formatDaylightCountdown(minutesLeft: Int, isDay: Boolean): String {
        val safeMin = minutesLeft.coerceAtLeast(0)
        val hours = safeMin / 60
        val mins = safeMin % 60
        val dur = when {
            hours > 0 && mins > 0 -> "${hours}h ${mins}m"
            hours > 0 -> "${hours}h"
            else -> "${mins}m"
        }
        return if (isDay) {
            tr("Sunset in $dur", "Zachód za $dur")
        } else {
            tr("Sunrise in $dur", "Świt za $dur")
        }
    }

    fun noLiveForecast(cityName: String): String = tr(
        "$cityName: no live forecast yet. Check your connection.",
        "$cityName: brak aktualnej prognozy. Sprawdź połączenie.",
    )

    fun formatUpdatedAgo(lastUpdatedMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        if (lastUpdatedMs <= 0L) return ""
        val diffMin = ((nowMs - lastUpdatedMs).coerceAtLeast(0L) / 60_000L).toInt()
        return when {
            diffMin < 1 -> tr("Just now", "Przed chwilą")
            diffMin < 60 -> tr("${diffMin}m ago", "$diffMin min temu")
            else -> {
                val hours = diffMin / 60
                tr("${hours}h ago", "${hours} godz. temu")
            }
        }
    }

    fun bearingToCompass(deg: Float): String {
        val dirs = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        val normalized = ((deg % 360f) + 360f) % 360f
        val idx = ((normalized + 22.5f) / 45f).toInt() % 8
        return windDir(dirs[idx])
    }

    /**
     * Converts a 16-point compass wind direction (where wind blows FROM) into azimuth degrees
     * (0° = North, 90° = East, 180° = South, 270° = West).
     */
    fun compassToDegrees(dir: String): Float? {
        return when (dir.trim().uppercase(Locale.US)) {
            "N", "PŁN", "PLN" -> 0f
            "NNE" -> 22.5f
            "NE" -> 45f
            "ENE" -> 67.5f
            "E", "WSCH" -> 90f
            "ESE" -> 112.5f
            "SE" -> 135f
            "SSE" -> 157.5f
            "S", "PŁD", "PLD" -> 180f
            "SSW" -> 202.5f
            "SW" -> 225f
            "WSW" -> 247.5f
            "W", "ZACH" -> 270f
            "WNW" -> 292.5f
            "NW" -> 315f
            "NNW" -> 337.5f
            else -> null
        }
    }

    data class RelativeWindInfo(
        val arrowDeg: Float,
        val shortTag: String,
        val isRelativeToCar: Boolean,
        val isCrosswind: Boolean,
    )

    /**
     * Computes a crisp directional wind arrow (pointing in the direction the wind pushes) and
     * concise relation to the vehicle's live GPS heading when driving, or north-up compass when parked.
     */
    fun relativeWindInfo(windDirRaw: String, vehicleHeadingDeg: Float?): RelativeWindInfo? {
        val windFromDeg = compassToDegrees(windDirRaw) ?: return null
        if (vehicleHeadingDeg != null && vehicleHeadingDeg.isFinite()) {
            // Angle of wind origin relative to the car's nose (0° = straight ahead)
            val fromRel = ((windFromDeg - vehicleHeadingDeg) % 360f + 360f) % 360f
            // Direction wind pushes across the vehicle (0° = forward, 180° = straight into windshield)
            val pushDeg = (fromRel + 180f) % 360f
            val (tag, isCross) = when {
                fromRel <= 35f || fromRel >= 325f -> tr("Headwind", "Czołowy") to false
                fromRel in 145f..215f -> tr("Tailwind", "Z tyłu") to false
                fromRel in 35f..145f -> tr("Cross R", "Boczny P") to true
                else -> tr("Cross L", "Boczny L") to true
            }
            return RelativeWindInfo(
                arrowDeg = pushDeg,
                shortTag = tag,
                isRelativeToCar = true,
                isCrosswind = isCross,
            )
        }
        val pushCompassDeg = (windFromDeg + 180f) % 360f
        return RelativeWindInfo(
            arrowDeg = pushCompassDeg,
            shortTag = windDir(windDirRaw),
            isRelativeToCar = false,
            isCrosswind = false,
        )
    }

    data class RadarFrontInfo(
        val moveDeg: Float,
        val label: String,
        val isApproaching: Boolean,
    )

    /**
     * Computes storm/rain front movement direction and concise status for the Radar HUD pill.
     */
    fun radarFrontIndicator(city: WeatherCityData): RadarFrontInfo? {
        val windFromDeg = compassToDegrees(city.windDirection) ?: return null
        val moveDeg = (windFromDeg + 180f) % 360f
        val fromLabel = windDir(city.windDirection)

        val nowcast = city.nowcast60m
        val incoming = nowcast.firstOrNull { it.minuteOffset > 0 && it.mmPerHour >= 0.3 }
        val firstHalfAvg = nowcast.take(6).map { it.mmPerHour }.average().takeIf { !it.isNaN() } ?: 0.0
        val secondHalfAvg = nowcast.drop(6).map { it.mmPerHour }.average().takeIf { !it.isNaN() } ?: 0.0

        return when {
            city.rainRateMmH >= 0.3 && secondHalfAvg < firstHalfAvg * 0.55 -> RadarFrontInfo(
                moveDeg = moveDeg,
                label = tr("Easing · from $fromLabel", "Opady słabną · od $fromLabel"),
                isApproaching = false,
            )
            city.rainRateMmH >= 0.3 -> RadarFrontInfo(
                moveDeg = moveDeg,
                label = tr("Rain moving from $fromLabel", "Front od $fromLabel"),
                isApproaching = true,
            )
            incoming != null -> RadarFrontInfo(
                moveDeg = moveDeg,
                label = tr(
                    "Rain from $fromLabel · ~${incoming.minuteOffset}m",
                    "Opady od $fromLabel · ~${incoming.minuteOffset}m",
                ),
                isApproaching = true,
            )
            else -> RadarFrontInfo(
                moveDeg = moveDeg,
                label = tr("Flow from $fromLabel · dry", "Ruch od $fromLabel · sucho"),
                isApproaching = false,
            )
        }
    }

    data class CarWashWindowInfo(
        val headline: String,
        val detail: String,
        val qualityLevel: Int, // 2 = great (3+ days), 1 = decent (1-2 days), 0 = wait
    )

    /**
     * Scans the 7-day forecast for the best consecutive stretch of dry days suitable for a car wash.
     */
    fun computeCarWashWindow(daily: List<DailyForecastItem>): CarWashWindowInfo {
        if (daily.isEmpty()) {
            return CarWashWindowInfo(
                headline = tr("Check forecast", "Sprawdź prognozę"),
                detail = tr("No 7-day data yet", "Brak danych 7-dniowych"),
                qualityLevel = 1,
            )
        }
        fun isDry(day: DailyForecastItem): Boolean {
            val wetCondition = day.condition == WeatherCondition.RAIN ||
                day.condition == WeatherCondition.HEAVY_RAIN ||
                day.condition == WeatherCondition.THUNDERSTORM ||
                day.condition == WeatherCondition.SNOW ||
                day.condition == WeatherCondition.SLEET
            return !wetCondition && day.rainTotalMm < 0.4 && day.rainChance < 30
        }

        var bestStart = -1
        var bestLen = 0
        var curStart = -1
        var curLen = 0

        daily.forEachIndexed { idx, day ->
            if (isDry(day)) {
                if (curStart == -1) curStart = idx
                curLen++
                if (curLen > bestLen) {
                    bestLen = curLen
                    bestStart = curStart
                }
            } else {
                curStart = -1
                curLen = 0
            }
        }

        if (bestLen == 0 || bestStart < 0) {
            return CarWashWindowInfo(
                headline = tr("Better to wait", "Lepiej poczekać"),
                detail = tr("Rain expected across the next days", "Opady w najbliższych dniach"),
                qualityLevel = 0,
            )
        }

        val startDay = localizeDayName(daily[bestStart].day)
        val endDay = localizeDayName(daily[bestStart + bestLen - 1].day)
        val range = if (bestLen == 1) startDay else "$startDay – $endDay"

        return when {
            bestLen >= 3 -> CarWashWindowInfo(
                headline = tr("Great wash window", "Świetne okno na myjnię"),
                detail = tr("$range ($bestLen dry days)", "$range ($bestLen suche dni)"),
                qualityLevel = 2,
            )
            bestLen == 2 -> CarWashWindowInfo(
                headline = tr("Good wash window", "Dobre okno na myjnię"),
                detail = tr("$range (2 dry days)", "$range (2 suche dni)"),
                qualityLevel = 2,
            )
            else -> CarWashWindowInfo(
                headline = tr("Short dry window", "Krótkie suche okno"),
                detail = tr("$range (1 dry day)", "$range (1 suchy dzień)"),
                qualityLevel = 1,
            )
        }
    }

    data class MorningFrostAdvice(
        val headline: String,
        val detail: String,
        val highRisk: Boolean,
    )

    /**
     * Evaluates tonight / tomorrow morning windshield frost & scraping risk for the Forecast view.
     */
    fun computeMorningFrostAdvice(city: WeatherCityData, units: UnitSystem): MorningFrostAdvice {
        val tomorrow = city.daily.getOrNull(1) ?: city.daily.firstOrNull()
        val morningSlot = tomorrow?.dayTempSlots?.firstOrNull { it.hourLabel == "06:00" }?.tempC
        val lowCheck = listOfNotNull(morningSlot, tomorrow?.lowC, city.lowC).minOrNull() ?: city.tempC
        val tempStr = WeatherFormatters.formatTempShort(lowCheck, units)
        val highHumidity = city.humidity >= 80 || (city.tempC - city.dewPointC) <= 2

        return when {
            lowCheck <= 0 -> MorningFrostAdvice(
                headline = tr("Windshield scraping likely", "Możliwe skrobanie szyb"),
                detail = tr("Morning low near $tempStr — plan +5 min", "Rano ok. $tempStr — zaplanuj +5 min"),
                highRisk = true,
            )
            lowCheck <= 2 && highHumidity -> MorningFrostAdvice(
                headline = tr("Light frost possible", "Możliwy lekki szron"),
                detail = tr("Low near $tempStr · damp air (${city.humidity}%)", "Min. ok. $tempStr · wilgotno (${city.humidity}%)"),
                highRisk = true,
            )
            lowCheck <= 5 && highHumidity -> MorningFrostAdvice(
                headline = tr("Dew & fogging risk", "Rosa i parowanie szyb"),
                detail = tr("No frost ($tempStr), clear glass before driving", "Bez mrozu ($tempStr), przewietrz szyby"),
                highRisk = false,
            )
            else -> MorningFrostAdvice(
                headline = tr("No morning frost", "Brak porannego szronu"),
                detail = tr("Morning low near $tempStr — clear start", "Rano ok. $tempStr — bez skrobania"),
                highRisk = false,
            )
        }
    }

    data class CabinAirAdvice(
        val shortTag: String,
        val detailText: String,
        val isSmogRecirculate: Boolean,
        val isDefogAc: Boolean,
        val highPriority: Boolean,
    )

    fun isSmogRecirculationRecommended(aq: AirQualityInfo?): Boolean {
        if (aq == null) return false
        return aq.level >= 3 || (aq.pm25 ?: 0.0) >= 35.0 || (aq.pm10 ?: 0.0) >= 55.0
    }

    fun isPollenRecirculationRecommended(aq: AirQualityInfo?): Boolean {
        if (aq == null) return false
        return (aq.pollenLevel ?: 0) >= 3
    }

    /**
     * Combines GIOŚ / AQI particulate readings, live pollen levels, and dew-point fogging risk
     * to recommend cabin recirculation (during smog or high pollen) and/or windshield A/C dehumidifying.
     */
    fun computeCabinAirAdvice(city: WeatherCityData): CabinAirAdvice {
        val aq = city.airQuality
        val isSmog = isSmogRecirculationRecommended(aq)
        val isHighPollen = !isSmog && isPollenRecirculationRecommended(aq)
        val pollenName = if (aq != null && aq.dominantPollenPl.isNotEmpty()) {
            tr(aq.dominantPollenEn, aq.dominantPollenPl)
        } else {
            tr("pollen", "pyłki")
        }
        val spread = city.tempC - city.dewPointC
        val highFog = (city.tempC <= 1 && (city.humidity >= 85 || spread <= 2)) ||
            spread <= 2 ||
            (city.humidity >= 88 && city.tempC <= 14)
        val mildFog = !highFog && spread <= 4 && city.humidity >= 78

        return when {
            isSmog && highFog -> CabinAirAdvice(
                shortTag = tr("Recirculate + A/C", "Obieg zamk. + A/C"),
                detailText = tr(
                    "Smog & fogging — turn on cabin recirculation with A/C on windshield",
                    "Smog i parowanie — włącz obieg zamknięty z A/C na szybę",
                ),
                isSmogRecirculate = true,
                isDefogAc = true,
                highPriority = true,
            )
            isSmog -> CabinAirAdvice(
                shortTag = tr("Recirculate air", "Obieg zamknięty"),
                detailText = tr(
                    "Poor air quality (smog) — switch cabin to recirculation mode",
                    "Słabe powietrze (smog) — włącz obieg zamknięty w kabinie",
                ),
                isSmogRecirculate = true,
                isDefogAc = false,
                highPriority = true,
            )
            isHighPollen && highFog -> CabinAirAdvice(
                shortTag = tr("Recirculate + A/C", "Obieg zamk. + A/C"),
                detailText = tr(
                    "High pollen ($pollenName) & fogging — use cabin filter recirculation with A/C",
                    "Wysokie pylenie ($pollenName) i parowanie — włącz obieg zamknięty z A/C",
                ),
                isSmogRecirculate = true,
                isDefogAc = true,
                highPriority = true,
            )
            isHighPollen -> CabinAirAdvice(
                shortTag = tr("Recirculate · pollen", "Obieg zamk. · pyłki"),
                detailText = tr(
                    "High $pollenName pollen — enable cabin recirculation / allergen filter",
                    "Wysokie pylenie ($pollenName) — włącz obieg zamknięty i filtr kabinowy",
                ),
                isSmogRecirculate = true,
                isDefogAc = false,
                highPriority = true,
            )
            highFog && city.tempC <= 1 -> CabinAirAdvice(
                shortTag = tr("Defrost + A/C", "Nawiew szyb + A/C"),
                detailText = tr(
                    "Frost & fogging risk — turn on windshield defrost with A/C",
                    "Ryzyko szronu i parowania — włącz nawiew na szybę z A/C",
                ),
                isSmogRecirculate = false,
                isDefogAc = true,
                highPriority = true,
            )
            highFog -> CabinAirAdvice(
                shortTag = tr("Defog + A/C", "Nawiew szyb + A/C"),
                detailText = tr(
                    "High fogging risk — turn on windshield vent with A/C to dehumidify",
                    "Parowanie szyb — włącz nawiew na szybę z A/C (osuszanie)",
                ),
                isSmogRecirculate = false,
                isDefogAc = true,
                highPriority = true,
            )
            mildFog -> CabinAirAdvice(
                shortTag = tr("Light vent + A/C", "Lekki nawiew + A/C"),
                detailText = tr(
                    "Mild fogging possible — keep light airflow on windshield",
                    "Możliwe parowanie — ustaw lekki nawiew na szybę",
                ),
                isSmogRecirculate = false,
                isDefogAc = true,
                highPriority = false,
            )
            else -> CabinAirAdvice(
                shortTag = tr("Fresh air OK", "Świeży nawiew OK"),
                detailText = tr(
                    "Clean air & clear glass — outside fresh air intake recommended",
                    "Czyste powietrze i szyby — śmiało korzystaj ze świeżego nawiewu",
                ),
                isSmogRecirculate = false,
                isDefogAc = false,
                highPriority = false,
            )
        }
    }

    data class SunGlareAdvice(
        val isActiveGlare: Boolean,
        val isLowSun: Boolean,
        val elevationDeg: Double,
        val azimuthDeg: Double,
        val compassLabel: String,
        val shortTag: String,
        val detail: String,
        val spokenText: String,
    )

    /**
     * Pure astronomical solar altitude & azimuth calculation (no external API needed).
     * Flags active windshield sun glare when the sun is low (2°..19°), skies are clear/partly cloudy,
     * and the vehicle's live GPS heading points within ±36° of the sun's azimuth.
     */
    fun computeSunGlareAdvice(
        city: WeatherCityData,
        vehicleBearingDeg: Float?,
        nowMs: Long = System.currentTimeMillis(),
    ): SunGlareAdvice? {
        if (!city.isDay) return null
        val brightSky = city.condition == WeatherCondition.CLEAR ||
            city.condition == WeatherCondition.PARTLY_CLOUDY
        if (!brightSky) return null

        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = nowMs }
        val dayOfYear = cal.get(Calendar.DAY_OF_YEAR)
        val utcHours = cal.get(Calendar.HOUR_OF_DAY) +
            cal.get(Calendar.MINUTE) / 60.0 +
            cal.get(Calendar.SECOND) / 3600.0

        val gamma = 2.0 * PI / 365.0 * (dayOfYear - 1 + (utcHours - 12.0) / 24.0)
        val eqTimeMin = 229.18 * (
            0.000075 +
                0.001868 * cos(gamma) -
                0.032077 * sin(gamma) -
                0.014615 * cos(2.0 * gamma) -
                0.040849 * sin(2.0 * gamma)
            )
        val declRad = 0.006918 -
            0.399912 * cos(gamma) +
            0.070257 * sin(gamma) -
            0.006758 * cos(2.0 * gamma) +
            0.000907 * sin(2.0 * gamma) -
            0.002697 * cos(3.0 * gamma) +
            0.00148 * sin(3.0 * gamma)

        val trueSolarMin = (utcHours * 60.0 + eqTimeMin + 4.0 * city.lng + 1440.0) % 1440.0
        val hourAngleDeg = trueSolarMin / 4.0 - 180.0
        val hourAngleRad = Math.toRadians(hourAngleDeg)
        val latRad = Math.toRadians(city.lat)

        val sinElev = (sin(latRad) * sin(declRad) + cos(latRad) * cos(declRad) * cos(hourAngleRad))
            .coerceIn(-1.0, 1.0)
        val elevRad = asin(sinElev)
        val elevDeg = Math.toDegrees(elevRad)
        if (elevDeg < 1.5 || elevDeg > 19.5) return null

        val cosElev = cos(elevRad).coerceAtLeast(0.001)
        val cosAz = ((sin(declRad) - sin(latRad) * sinElev) / (cos(latRad) * cosElev))
            .coerceIn(-1.0, 1.0)
        var azDeg = Math.toDegrees(acos(cosAz))
        if (hourAngleDeg > 0.0) {
            azDeg = 360.0 - azDeg
        }
        val compass = bearingToCompass(azDeg.toFloat())
        val elevInt = elevDeg.roundToInt()

        val hasBearing = vehicleBearingDeg != null && vehicleBearingDeg.isFinite()
        val angleDiff = if (hasBearing) {
            val raw = abs(((vehicleBearingDeg!! - azDeg.toFloat() + 540f) % 360f) - 180f)
            raw.toDouble()
        } else {
            999.0
        }
        val activeAhead = hasBearing && angleDiff <= 36.0

        return if (activeAhead) {
            SunGlareAdvice(
                isActiveGlare = true,
                isLowSun = true,
                elevationDeg = elevDeg,
                azimuthDeg = azDeg,
                compassLabel = compass,
                shortTag = tr("Sun glare ahead", "Oślepiające słońce"),
                detail = tr(
                    "Low sun ($elevInt°) straight ahead ($compass) — lower visor",
                    "Niskie słońce ($elevInt°) prosto przed maską ($compass) — opuść osłonę",
                ),
                spokenText = tr(
                    "Low sun glare straight ahead from the $compass. Lower your sun visor.",
                    "Uwaga, niskie oślepiające słońce prosto przed maską. Opuść osłonę przeciwsłoneczną.",
                ),
            )
        } else {
            SunGlareAdvice(
                isActiveGlare = false,
                isLowSun = true,
                elevationDeg = elevDeg,
                azimuthDeg = azDeg,
                compassLabel = compass,
                shortTag = tr("Low sun ($compass)", "Niskie słońce ($compass)"),
                detail = tr(
                    "Low sun ($elevInt°) to $compass — possible glare on $compass-bound roads",
                    "Niskie słońce ($elevInt°) od $compass — możliwe oślepianie jadąc na $compass",
                ),
                spokenText = "",
            )
        }
    }

    data class SeasonalTireAdvice(
        val mode: Int, // 2 = winter tires + -20C fluid, 1 = shoulder/transition, 0 = summer OK
        val headline: String,
        val detail: String,
        val washerFluidNote: String,
    )

    /**
     * Analyzes the 7-day forecast against the classic 7°C tire compound threshold and 0°C
     * washer fluid freezing point to guide winter/summer tire swaps & winter fluid top-ups.
     */
    fun computeSeasonalTireAdvice(city: WeatherCityData, units: UnitSystem): SeasonalTireAdvice {
        val days = city.daily
        if (days.isEmpty()) {
            return SeasonalTireAdvice(
                mode = 1,
                headline = tr("Check 7-day trend", "Sprawdź trend 7-dniowy"),
                detail = tr("Waiting for 7-day forecast", "Brak danych 7-dniowych"),
                washerFluidNote = tr("Check washer fluid rating", "Sprawdź płyn do spryskiwaczy"),
            )
        }
        val coldMorningDays = days.count { it.lowC <= 7 }
        val freezingDays = days.count { it.lowC <= 0 }
        val weekMin = days.minOf { it.lowC }
        val minStr = WeatherFormatters.formatTempShort(weekMin, units)

        return when {
            freezingDays >= 1 || coldMorningDays >= 4 -> SeasonalTireAdvice(
                mode = 2,
                headline = tr("Winter tires & -20°C fluid", "Opony zimowe i płyn -20°C"),
                detail = if (freezingDays >= 1) {
                    tr(
                        "Freezing lows to $minStr ($coldMorningDays/7 days ≤7°C) — winter setup required",
                        "Nocami mróz do $minStr ($coldMorningDays/7 dni ≤7°C) — wymagane zimówki",
                    )
                } else {
                    tr(
                        "$coldMorningDays of 7 mornings ≤7°C (min $minStr) — keep winter tires",
                        "$coldMorningDays z 7 poranków ≤7°C (min $minStr) — jeździj na zimówkach",
                    )
                },
                washerFluidNote = if (freezingDays >= 1) {
                    tr("Use winter washer fluid (-20°C)", "Wlej zimowy płyn do spryskiwaczy (-20°C)")
                } else {
                    tr("Prepare winter washer fluid before frost", "Przygotuj zimowy płyn przed przymrozkiem")
                },
            )
            coldMorningDays >= 1 || weekMin <= 6 -> SeasonalTireAdvice(
                mode = 1,
                headline = tr("7°C transition window", "Okres przejściowy (próg 7°C)"),
                detail = tr(
                    "Coolest nights near $minStr ($coldMorningDays/7 days ≤7°C) — watch morning temps",
                    "Najchłodniej ok. $minStr ($coldMorningDays/7 dni ≤7°C) — obserwuj poranki",
                ),
                washerFluidNote = tr("Top up with frost-safe washer fluid", "Dolej płynu odpornego na przymrozki"),
            )
            else -> SeasonalTireAdvice(
                mode = 0,
                headline = tr("Safe for summer tires", "Bezpiecznie na opony letnie"),
                detail = tr(
                    "All 7 nights stably above 7°C (min $minStr) — summer compound optimal",
                    "Wszystkie 7 nocy powyżej 7°C (min $minStr) — opony letnie optymalne",
                ),
                washerFluidNote = tr("Summer bug-remover fluid OK", "Letni płyn przeciw owadom OK"),
            )
        }
    }

    data class StormHailAdvice(
        val level: Int, // 2 = severe storm / hail risk, 1 = thunderstorm watch
        val headline: String,
        val detail: String,
        val radarTag: String,
        val spokenText: String,
    )

    /**
     * Detects thunderstorm and hail risk using live CAPE (J/kg), WMO thunderstorm conditions,
     * heavy rain + gusts, and active IMGW storm/hail warnings.
     */
    fun computeStormHailAdvice(city: WeatherCityData): StormHailAdvice? {
        val imgwStormOrHail = city.imgwWarnings.any { w ->
            val t = "${w.event} ${w.description}".lowercase(Locale.US)
            t.contains("burz") || t.contains("grad") || t.contains("thunder") || t.contains("hail")
        }
        val imgwHailExplicit = city.imgwWarnings.any { w ->
            val t = "${w.event} ${w.description}".lowercase(Locale.US)
            t.contains("grad") || t.contains("hail")
        }
        val activeStorm = city.condition == WeatherCondition.THUNDERSTORM
        val upcomingStormHour = city.hourly.take(4).firstOrNull { it.condition == WeatherCondition.THUNDERSTORM }
        val peakRainChance4h = city.hourly.take(4).maxOfOrNull { it.rainChance } ?: 0
        val cape = city.capeJkg

        val severeHailRisk = imgwHailExplicit ||
            (activeStorm && (cape >= 1200 || city.rainRateMmH >= 8.0 || city.windGustKmh >= 55)) ||
            (cape >= 1800 && (activeStorm || upcomingStormHour != null || peakRainChance4h >= 50))

        if (severeHailRisk) {
            val capePart = if (cape >= 500) " · CAPE $cape J/kg" else ""
            return StormHailAdvice(
                level = 2,
                headline = tr("Hail & Severe Storm Risk", "Ryzyko gradu · silna burza"),
                detail = tr(
                    "Seek covered parking if possible · heavy squalls$capePart",
                    "Rozważ zadaszenie · silna komórka burzowa$capePart",
                ),
                radarTag = tr("HAIL RISK · STORM", "RYZYKO GRADU · BURZA"),
                spokenText = tr(
                    "Severe thunderstorm and hail risk near ${city.name}. Consider seeking covered shelter.",
                    "Uwaga, silna burza i ryzyko gradu w okolicy ${city.name}. Rozważ postój pod zadaszeniem.",
                ),
            )
        }

        val moderateStormWatch = activeStorm ||
            imgwStormOrHail ||
            upcomingStormHour != null ||
            (cape >= 800 && peakRainChance4h >= 45)

        if (moderateStormWatch) {
            val whenHint = when {
                activeStorm -> tr("Active thunderstorm nearby", "Aktywna burza w okolicy")
                upcomingStormHour != null -> tr(
                    "Storm cell possible around ${upcomingStormHour.time}",
                    "Komórka burzowa możliwa ok. ${upcomingStormHour.time}",
                )
                else -> tr(
                    "High storm instability (CAPE $cape J/kg)",
                    "Duża niestabilność burzowa (CAPE $cape J/kg)",
                )
            }
            return StormHailAdvice(
                level = 1,
                headline = tr("Thunderstorm Alert", "Alert burzowy"),
                detail = tr(
                    "$whenHint — watch for sudden downpours & gusts",
                    "$whenHint — uwaga na nagłe ulewy i szkwały",
                ),
                radarTag = tr("STORM ZONE", "STREFA BURZOWA"),
                spokenText = tr(
                    "Thunderstorm activity detected near ${city.name}. Watch for sudden heavy rain and wind gusts.",
                    "Uwaga, wykryto aktywność burzową w okolicy ${city.name}. Uważaj na nagłe ulewy i szkwały.",
                ),
            )
        }

        return null
    }

    data class DriverBiometAdvice(
        val level: Int, // 0 = Favorable, 1 = Neutral, 2 = Unfavorable / Fatigue Risk
        val score: Int, // 15..100 driver comfort & alertness index
        val statusLabel: String,
        val headline: String,
        val shortTag: String,
        val factorsText: String,
        val advice: String,
        val spokenText: String,
    )

    /**
     * Biomet & Driver Fatigue index combining barometric pressure drops, cabin heat stress,
     * muggy dew point / humidity, foehn/strong wind gusts, and storm/night driving load.
     */
    fun computeDriverBiometAdvice(city: WeatherCityData, units: UnitSystem): DriverBiometAdvice {
        var penalty = 0
        val factors = mutableListOf<String>()

        val delta3h = when {
            city.pressureDelta3h != 0.0 && city.pressureDelta3h.isFinite() -> city.pressureDelta3h
            city.pressureTrend == "Falling" -> -2.0
            city.pressureTrend == "Rising" -> 1.5
            else -> 0.0
        }

        when {
            delta3h <= -3.0 -> {
                penalty += 34
                val dStr = String.format(Locale.US, "%.1f", delta3h)
                factors.add(tr("Sharp drop $dStr hPa/3h", "Gwałtowny spadek $dStr hPa/3h"))
            }
            delta3h <= -1.6 || city.pressureTrend == "Falling" -> {
                penalty += 18
                if (delta3h <= -1.0) {
                    val dStr = String.format(Locale.US, "%.1f", delta3h)
                    factors.add(tr("Falling $dStr hPa/3h", "Spadek $dStr hPa/3h"))
                } else {
                    factors.add(tr("Falling pressure", "Spadające ciśnienie"))
                }
            }
            delta3h >= 3.5 -> {
                penalty += 12
                val dStr = String.format(Locale.US, "%.1f", delta3h)
                factors.add(tr("Rapid rise +$dStr hPa/3h", "Nagły wzrost +$dStr hPa/3h"))
            }
        }

        if (city.pressureHpa < 996) {
            penalty += 12
            factors.add(tr("Low pressure ${city.pressureHpa} hPa", "Niskie ciśnienie ${city.pressureHpa} hPa"))
        }

        val heatStress = city.tempC >= 30 || city.feelsLikeC >= 32
        val warmStress = !heatStress && (city.tempC >= 26 || city.feelsLikeC >= 28)
        when {
            heatStress -> {
                penalty += 30
                factors.add(tr("Heat ${WeatherFormatters.formatTemp(city.tempC, units)}", "Upał ${WeatherFormatters.formatTemp(city.tempC, units)}"))
            }
            warmStress -> {
                penalty += 14
                factors.add(tr("Warm cabin ${WeatherFormatters.formatTemp(city.tempC, units)}", "Ciepło ${WeatherFormatters.formatTemp(city.tempC, units)}"))
            }
            city.tempC <= -10 -> {
                penalty += 12
                factors.add(tr("Bitter cold ${WeatherFormatters.formatTemp(city.tempC, units)}", "Silny mróz ${WeatherFormatters.formatTemp(city.tempC, units)}"))
            }
        }

        val muggy = city.dewPointC >= 18 || (city.tempC >= 23 && city.humidity >= 72)
        val mildMuggy = !muggy && city.dewPointC >= 15 && city.tempC >= 21
        if (muggy) {
            penalty += 22
            factors.add(
                tr(
                    "Muggy · dew ${WeatherFormatters.formatTemp(city.dewPointC, units)}",
                    "Duchota · rosa ${WeatherFormatters.formatTemp(city.dewPointC, units)}",
                )
            )
        } else if (mildMuggy) {
            penalty += 10
            factors.add(tr("Humid ${city.humidity}%", "Parno ${city.humidity}%"))
        }

        if (city.windGustKmh >= 55) {
            penalty += 18
            factors.add(tr("Strong gusty wind", "Silne porywy / wiatr fenowy"))
        } else if (city.windGustKmh >= 42) {
            penalty += 8
        }

        if (city.condition == WeatherCondition.THUNDERSTORM ||
            city.condition == WeatherCondition.FOG ||
            city.condition == WeatherCondition.HEAVY_RAIN
        ) {
            penalty += 14
            factors.add(
                when (city.condition) {
                    WeatherCondition.THUNDERSTORM -> tr("Storm front", "Front burzowy")
                    WeatherCondition.FOG -> tr("Fatiguing fog", "Męcząca mgła")
                    else -> tr("Heavy rain focus load", "Ulewa · duże skupienie")
                }
            )
        }

        if (!city.isDay && penalty >= 18) {
            penalty += 8
            factors.add(tr("Night driving", "Jazda nocą"))
        }

        val score = (100 - penalty).coerceIn(15, 100)
        val level = when {
            score < 50 -> 2
            score < 76 -> 1
            else -> 0
        }

        return when (level) {
            2 -> {
                val primaryFactor = factors.firstOrNull() ?: tr("Weather stress", "Obciążenie pogodowe")
                val shortTag = when {
                    delta3h <= -3.0 -> tr("Biomet ⚠ · Pressure drop", "Biomet ⚠ · Spadek ciśn.")
                    heatStress || muggy -> tr("Biomet ⚠ · Heat/Stuffy", "Biomet ⚠ · Duchota/Upał")
                    else -> tr("Biomet ⚠ · Fatigue risk", "Biomet ⚠ · Senność")
                }
                DriverBiometAdvice(
                    level = 2,
                    score = score,
                    statusLabel = tr("Unfavorable", "Niekorzystny"),
                    headline = tr(
                        "Unfavorable biomet · driver fatigue risk",
                        "Biomet niekorzystny · ryzyko zmęczenia",
                    ),
                    shortTag = shortTag,
                    factorsText = factors.take(2).joinToString(" · ").ifEmpty { primaryFactor },
                    advice = if (heatStress || muggy) {
                        tr(
                            "Cool cabin to 20–21°C, hydrate, and plan a short break every 90 min.",
                            "Ustaw klimatyzację na 20–21°C, pij wodę i zaplanuj przerwę co 90 min.",
                        )
                    } else {
                        tr(
                            "Reaction time may slow down — refresh cabin air and take a break on long drives.",
                            "Czas reakcji może być wolniejszy — przewietrz kabinę i zrób przerwę w trasie.",
                        )
                    },
                    spokenText = tr(
                        "Unfavorable biomet conditions near ${city.name}: $primaryFactor. Keep cabin air cool and take a short break on longer drives.",
                        "Uwaga, niekorzystny biomet w okolicy ${city.name}. $primaryFactor może obniżać koncentrację — zadbaj o chłodny nawiew i przerwę w trasie.",
                    ),
                )
            }
            1 -> {
                val primaryFactor = factors.firstOrNull() ?: tr("Mild pressure change", "Wahania ciśnienia")
                DriverBiometAdvice(
                    level = 1,
                    score = score,
                    statusLabel = tr("Neutral", "Obojętny"),
                    headline = tr(
                        "Moderate biomet · keep cabin fresh",
                        "Biomet obojętny · dbaj o koncentrację",
                    ),
                    shortTag = when {
                        delta3h <= -1.6 || city.pressureTrend == "Falling" -> tr("Biomet · Falling hPa", "Biomet · Spadek hPa")
                        muggy || warmStress -> tr("Biomet · Warm/Humid", "Biomet · Parno/Ciepło")
                        else -> tr("Biomet neutral", "Biomet obojętny")
                    },
                    factorsText = factors.take(2).joinToString(" · ").ifEmpty { primaryFactor },
                    advice = tr(
                        "Keep fresh airflow at 20–21°C to prevent drowsiness on longer stretches.",
                        "Utrzymuj świeży nawiew 20–21°C, aby uniknąć znużenia na dłuższej trasie.",
                    ),
                    spokenText = "",
                )
            }
            else -> DriverBiometAdvice(
                level = 0,
                score = score,
                statusLabel = tr("Favorable", "Korzystny"),
                headline = tr(
                    "Favorable biomet · good driving focus",
                    "Biomet korzystny · dobra koncentracja",
                ),
                shortTag = tr("Biomet OK", "Biomet OK"),
                factorsText = tr(
                    "Stable ${city.pressureHpa} hPa · comfortable air",
                    "Stabilne ${city.pressureHpa} hPa · komfortowe warunki",
                ),
                advice = tr(
                    "Good biometeorological conditions for focus and reaction time.",
                    "Dobre warunki biometeorologiczne — sprzyjają koncentracji i refleksowi.",
                ),
                spokenText = "",
            )
        }
    }
}
