package com.nikarmo.autoweather.data

import kotlin.math.max

enum class HazardKind { STORM, ICE, SNOW, RAIN, FOG, WIND }

/** One rated hour. Level 0 = good, 1 = take care, 2 = better to wait. */
data class DepartureHour(
    /** "HH:00", also for the current hour. */
    val time: String,
    val tempC: Int,
    val level: Int,
    /** The main problem, or null when there is none. */
    val icon: HazardKind?,
    /** Most serious first. */
    val reasons: List<String>,
)

data class DeparturePlan(val headline: String, val reason: String, val hours: List<DepartureHour>)

/** Rates the coming hours for driving and picks the best time to leave. Mirrors src/utils/departure.ts. */
object DeparturePlanner {
    private const val MIN_HOURS = 6
    private val HOUR_LABEL = Regex("""(\d{2}):\d{2}""")

    private class Hazard(val level: Int, val kind: HazardKind, val text: String)

    /** A stretch of hours with the same rating; `end` is exclusive. */
    private class Run(val level: Int, val start: Int, var end: Int) {
        val length get() = end - start
    }

    private fun hourLabel(hour: Int): String = "${((hour % 24 + 24) % 24).toString().padStart(2, '0')}:00"

    /** Hour of day of the first item, or null when the items are not one hour apart. */
    private fun firstHourOf(hourly: List<HourlyForecastItem>): Int? {
        val hours = hourly.drop(1).map { HOUR_LABEL.matchEntire(it.time)?.groupValues?.get(1)?.toInt() ?: return null }
        val first = (hours.firstOrNull() ?: return null) - 1
        return first.takeIf { hours.withIndex().all { (i, h) -> h == (first + 1 + i) % 24 } }
    }

    private fun rateHour(city: WeatherCityData, i: Int, units: UnitSystem, time: String): DepartureHour {
        val tr = AppStrings::tr
        val h = city.hourly[i]
        val isNow = i == 0
        val road = city.roadCondition
        val tempC = if (isNow) city.tempC else h.tempC
        val condition = if (isNow) city.condition else h.condition
        val rain = if (isNow) max(city.rainRateMmH, h.rainMm) else h.rainMm
        val visibilityKm = if (isNow) city.visibilityKm else h.visibilityKm
        val gust = maxOf(h.windKmh, h.gustKmh ?: 0, if (isNow) city.windGustKmh else 0)
        // Without a road estimate for the hour, assume a wet road dries in about two hours
        val wet = if (isNow) {
            road != "Dry"
        } else {
            h.roadWet ?: ((i <= 2 && road != "Dry") || city.hourly.subList(max(0, i - 2), i + 1).any { it.rainMm >= 0.1 })
        }
        val snow = condition == WeatherCondition.SNOW || (isNow && road == "Snowy")
        val sleet = condition == WeatherCondition.SLEET

        val found = buildList {
            if (condition == WeatherCondition.THUNDERSTORM) add(Hazard(2, HazardKind.STORM, tr("thunderstorm", "burza")))
            if ((isNow && road == "Icy") || (tempC <= 0 && (wet || rain >= 0.1))) {
                add(Hazard(2, HazardKind.ICE, tr("risk of ice on the road", "ryzyko lodu na drodze")))
            } else if (tempC <= 2 && wet && !snow && !sleet) {
                add(Hazard(1, HazardKind.ICE, tr("road may be slippery", "możliwa śliska droga")))
            }
            if (snow) {
                add(Hazard(1, HazardKind.SNOW, tr("snow", "śnieg")))
            } else if (sleet) {
                add(Hazard(1, HazardKind.SNOW, tr("sleet", "śnieg z deszczem")))
            }
            if (rain >= 6.5) {
                add(Hazard(2, HazardKind.RAIN, "${tr("heavy rain", "ulewa")} ${WeatherFormatters.formatRainRate(rain, units)}"))
            } else if (rain >= 0.5 && !snow && !sleet) {
                add(Hazard(1, HazardKind.RAIN, "${tr("rain", "deszcz")} ${WeatherFormatters.formatRainRate(rain, units)}"))
            }
            if (visibilityKm != null && visibilityKm < 4.0) {
                val text = "${tr("visibility", "widoczność")} ${WeatherFormatters.formatDistance(visibilityKm, units)}"
                add(Hazard(if (visibilityKm < 1.0) 2 else 1, HazardKind.FOG, text))
            } else if (condition == WeatherCondition.FOG) {
                add(Hazard(1, HazardKind.FOG, tr("fog", "mgła")))
            }
            if (gust >= 50) {
                val text = "${tr("gusts", "porywy")} ${WeatherFormatters.formatSpeed(gust, units)}"
                add(Hazard(if (gust >= 70) 2 else 1, HazardKind.WIND, text))
            }
        }.sortedByDescending { it.level }

        return DepartureHour(time, tempC, found.firstOrNull()?.level ?: 0, found.firstOrNull()?.kind, found.map { it.text })
    }

    /** Returns null when there is no fresh hourly forecast. */
    fun plan(city: WeatherCityData, units: UnitSystem, nowMs: Long = System.currentTimeMillis()): DeparturePlan? {
        // Advice on when to leave must not rest on an old forecast
        if (!city.isFreshForAlerts(nowMs)) return null
        val count = minOf(12, city.hourly.size)
        if (count < MIN_HOURS) return null
        val start = firstHourOf(city.hourly.take(count)) ?: return null

        val tr = AppStrings::tr
        val hours = List(count) { rateHour(city, it, units, hourLabel(start + it)) }
        val runs = mutableListOf<Run>()
        hours.forEachIndexed { i, h ->
            val last = runs.lastOrNull()
            if (last?.level == h.level) last.end = i + 1 else runs.add(Run(h.level, i, i + 1))
        }
        val best = hours.minOf { it.level }
        val candidates = runs.filter { it.level == best }
        val pick = candidates.firstOrNull { it.length >= 2 } ?: candidates.first()
        val from = hourLabel(start + pick.start)
        val until = hourLabel(start + pick.end)
        val now = hours[0]
        val nowText = "${tr("Now", "Teraz")}: ${now.reasons.joinToString(", ")}."

        val (headline, reason) = when {
            best == 2 -> tr("Put the trip off if you can", "Jeśli możesz, przełóż wyjazd") to
                "${tr("Difficult conditions the whole time.", "Przez cały ten czas trudne warunki.")} $nowText"

            best == 1 -> when {
                pick.length == count -> tr("You can go, but take care", "Możesz jechać, ale uważaj")
                pick.start == 0 -> tr("Lowest risk: now, until $until", "Najmniej ryzyka: teraz, do $until")
                else -> tr("Lowest risk: $from–$until", "Najmniej ryzyka: $from–$until")
            } to tr("No fully good hours ahead.", "Nie widać w pełni dobrych godzin.") + " " +
                hours[pick.start].reasons.joinToString(", ").replaceFirstChar { it.uppercase() } + "."

            pick.length == count -> tr("Good to go at any time", "Możesz jechać o dowolnej porze") to
                tr("Good conditions for the next $count hours.", "Dobre warunki przez najbliższe $count godz.")

            pick.start == 0 -> {
                val worst = runs.firstOrNull { it.level == 2 }?.takeIf { it.start > pick.end }
                val worstPart = worst?.let {
                    val at = hourLabel(start + it.start)
                    tr(" Worst from $at.", " Najgorzej od $at.")
                }.orEmpty()
                tr("Best to leave now, before $until", "Najlepiej wyjedź teraz, przed $until") to
                    "${tr("From", "Od")} $until: ${hours[pick.end].reasons.joinToString(", ")}.$worstPart"
            }

            else -> tr("Best to leave after $from", "Najlepiej wyjedź po $from") to
                if (now.level == 0) {
                    val end = hours[1].time
                    tr("It is good now, but only until $end.", "Teraz jest dobrze, ale tylko do $end.")
                } else {
                    nowText
                }
        }
        return DeparturePlan(headline, reason, hours)
    }
}
