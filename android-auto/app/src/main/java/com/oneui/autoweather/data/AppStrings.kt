package com.oneui.autoweather.data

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
            WeatherCondition.SNOW -> "Opady śniegu"
            WeatherCondition.THUNDERSTORM -> "Burza"
            WeatherCondition.FOG -> "Mgła i zamglenia"
        }
    }

    fun roadCondition(road: String): String {
        if (!isPolish) return road
        return when (road) {
            "Dry" -> "Sucha"
            "Damp" -> "Wilgotna"
            "Wet" -> "Mokra"
            "Standing Water" -> "Kałuże"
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
        if (!isPolish) return label
        return when (label) {
            "Dry" -> "Sucho"
            "Light Rain" -> "Lekki deszcz"
            "Moderate Rain" -> "Umiark. deszcz"
            "Heavy Rain" -> "Silny deszcz"
            else -> label
        }
    }

    fun visibilityStatus(visKm: Double): String = when {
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
            headline.equals("Steady rain for the next hour", ignoreCase = true) -> "Ciągły deszcz przez godzinę"
            headline.equals("Heavy rain for the next hour", ignoreCase = true) -> "Silny deszcz przez godzinę"
            headline.equals("Steady snow for the next hour", ignoreCase = true) -> "Ciągły śnieg przez godzinę"
            headline.equals("Heavy snow for the next hour", ignoreCase = true) -> "Silny śnieg przez godzinę"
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
        isSnow: Boolean = false,
    ): Pair<String, String> {
        if (peak < 0.15) {
            return if (isSnow) {
                tr("Light snow flurries possible", "Możliwy przelotny śnieg") to tr(
                    "Cold conditions across $cityName; watch for slick patches.",
                    "Zimowe warunki w $cityName; uwaga na śliskie odcinki.",
                )
            } else {
                tr(
                    "No rain expected this hour",
                    "Brak deszczu w tej godzinie",
                ) to tr(
                    "Dry pavement expected across $cityName for the next 60 minutes.",
                    "Sucha nawierzchnia w $cityName przez najbliższe 60 minut.",
                )
            }
        }
        if (cur < 0.15) {
            val s = startMin ?: 15
            return (if (isSnow) tr("Snow starting in $s min", "Śnieg za $s min") else tr("Rain starting in $s min", "Deszcz za $s min")) to tr(
                String.format(Locale.US, "Peaking around %.1f mm/h near +%dm.", peak, peakOffset),
                String.format(Locale.US, "Maks. około %.1f mm/h w okolicach +%dm.", peak, peakOffset),
            )
        }
        if (endMin != null) {
            return if (isSnow) {
                if (isPolish) {
                    "Koniec śniegu za $endMin min" to
                        String.format(Locale.US, "Opady słabną z %.1f mm/h; spokojniej po +%dm.", cur, endMin)
                } else {
                    val prefix = if (cur >= 1.5) "Snow" else "Light snow"
                    "$prefix ending in $endMin min" to
                        String.format(Locale.US, "Tapering from %.1f mm/h; easing after +%dm.", cur, endMin)
                }
            } else if (isPolish) {
                val prefix = if (cur >= 2.2) "Koniec deszczu" else "Koniec mżawki"
                "$prefix za $endMin min" to
                    String.format(Locale.US, "Słabnie z %.1f mm/h; suchsze drogi po +%dm.", cur, endMin)
            } else {
                val prefix = if (cur >= 2.2) "Rain" else "Light rain"
                "$prefix ending in $endMin min" to
                    String.format(Locale.US, "Tapering from %.1f mm/h; drier roads after +%dm.", cur, endMin)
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

    fun deriveDrivingAdvisory(road: String, visKm: Double, gustKmh: Int, tempC: Int): String = when {
        road == "Icy" -> tr(
            "Icy road surface; watch for black ice on bridges and reduce speed.",
            "Oblodzona nawierzchnia; uwaga na gołoledź na mostach, zwolnij.",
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
        visKm < 3.5 -> tr(
            String.format(Locale.US, "Reduced visibility (%.1f km); use dipped headlights.", visKm),
            String.format(Locale.US, "Ograniczona widoczność (%.1f km); zachowaj dystans.", visKm),
        )
        gustKmh >= 45 -> tr(
            "Strong crosswind gusts up to $gustKmh km/h on bridges and open roads.",
            "Silne podmuchy wiatru do $gustKmh km/h na mostach i otwartych odcinkach.",
        )
        road == "Wet" -> tr(
            "Wet tarmac with moderate spray; allow extra braking distance.",
            "Mokry asfalt; zachowaj większy odstęp przy hamowaniu.",
        )
        road == "Damp" -> tr(
            "Slightly slick road markings; intermittent wipers recommended.",
            "Lekko śliska nawierzchnia; zalecane wycieraczki przerywane.",
        )
        else -> tr(
            "Good driving visibility and dry road surface along main routes.",
            "Dobra widoczność i sucha nawierzchnia na głównych trasach.",
        )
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
}
