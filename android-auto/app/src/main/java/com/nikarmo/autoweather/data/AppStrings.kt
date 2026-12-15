package com.nikarmo.autoweather.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
}
