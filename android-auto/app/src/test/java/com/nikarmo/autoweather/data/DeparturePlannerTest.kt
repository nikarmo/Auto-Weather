package com.nikarmo.autoweather.data

import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Same cases as tests/departure.test.ts, so the web and Android advice stay in step. */
class DeparturePlannerTest {
    private val now = 1_800_000_000_000L
    private val realLocale = Locale.getDefault()

    @Before fun english() = Locale.setDefault(Locale.US)

    @After fun restoreLocale() = Locale.setDefault(realLocale)

    private fun hour(
        tempC: Int = 15,
        condition: WeatherCondition = WeatherCondition.CLOUDY,
        rainMm: Double = 0.0,
        gustKmh: Int = 20,
        visibilityKm: Double = 15.0,
        roadWet: Boolean = false,
    ) = HourlyForecastItem("", tempC, condition, 0, rainMm, 10, gustKmh, visibilityKm, roadWet)

    private fun city(firstHour: Int = 8, step: Int = 1, count: Int = 12, at: (Int) -> HourlyForecastItem? = { null }): WeatherCityData {
        val hourly = List(count) { i ->
            val label = String.format(Locale.US, "%02d:00", (firstHour + i * step) % 24)
            (at(i) ?: hour()).copy(time = if (i == 0) "Now" else label)
        }
        val h = hourly[0]
        return WeatherCityData(
            id = "a", name = "A", region = "", routeCorridor = "", lat = 50.0, lng = 19.0,
            tempC = h.tempC, feelsLikeC = h.tempC, highC = 0, lowC = 0,
            condition = h.condition, conditionLabel = "", rainRateMmH = h.rainMm,
            rainSummaryHeadline = "", rainSummarySubtext = "", roadCondition = if (h.roadWet == true) "Damp" else "Dry",
            wiperRecommendation = "Off", drivingAdvisory = "", visibilityKm = h.visibilityKm ?: 15.0,
            windKmh = 10, windGustKmh = h.gustKmh ?: 0, windDirection = "N", humidity = 60, dewPointC = 5,
            nowcast60m = emptyList(), hourly = hourly, daily = emptyList(), lastUpdatedMs = now,
        )
    }

    private fun plan(city: WeatherCityData) = DeparturePlanner.plan(city, UnitSystem.METRIC, now)
    private fun levels(city: WeatherCityData) = plan(city)!!.hours.joinToString("") { it.level.toString() }
    private fun assertContains(text: String, part: String) = assertTrue("$text / $part", text.contains(part))

    @Test
    fun typicalDays() {
        assertContains(plan(city())!!.headline, "any time")

        val icy = city { if (it < 2) hour(tempC = -1, roadWet = true) else null }
        assertEquals("220000000000", levels(icy))
        assertContains(plan(icy)!!.headline, "after 10:00")

        val stormy = city {
            when (it) {
                3 -> hour(rainMm = 1.2)
                4 -> hour(condition = WeatherCondition.THUNDERSTORM, rainMm = 9.0)
                else -> null
            }
        }
        assertEquals("000120000000", levels(stormy))
        assertContains(plan(stormy)!!.headline, "now, before 11:00")
        assertContains(plan(stormy)!!.reason, "Worst from 12:00")
    }

    @Test
    fun limits() {
        fun at(h: HourlyForecastItem) = plan(city { if (it == 5) h else null })!!.hours[5].level
        assertEquals(listOf(0, 1, 1, 2), listOf(0.4, 0.5, 6.4, 6.5).map { at(hour(rainMm = it)) })
        assertEquals(listOf(0, 1, 1, 2), listOf(4.0, 3.9, 1.0, 0.9).map { at(hour(visibilityKm = it)) })
        assertEquals(listOf(0, 1, 1, 2), listOf(49, 50, 69, 70).map { at(hour(gustKmh = it)) })
        assertEquals(listOf(0, 1, 1, 2), listOf(3, 2, 1, 0).map { at(hour(tempC = it, roadWet = true)) })
        assertEquals(0, at(hour(tempC = -8)))
    }

    @Test
    fun daysWithoutAGoodHour() {
        assertContains(plan(city { hour(gustKmh = 80) })!!.headline, "Put the trip off")
        assertContains(plan(city { hour(gustKmh = if (it in 4..5) 60 else 80) })!!.headline, "12:00–14:00")
        assertContains(plan(city { hour(gustKmh = 60) })!!.headline, "take care")
    }

    @Test
    fun aSingleGoodHourDoesNotHideALongerStretch() {
        val p = plan(city { if (it in 1..2) hour(rainMm = 3.0) else null })!!
        assertContains(p.headline, "after 11:00")
        assertContains(p.reason, "only until 09:00")
    }

    @Test
    fun currentRoadStateAndMidnight() {
        val c = city(firstHour = 20) { if (it == 0) hour(tempC = 1) else null }.copy(roadCondition = "Icy")
        assertEquals(2, plan(c)!!.hours[0].level)
        assertEquals(listOf("23:00", "00:00", "01:00"), plan(c)!!.hours.subList(3, 6).map { it.time })
    }

    @Test
    fun noAdviceFromUnsuitableForecasts() {
        assertNull(plan(city().copy(lastUpdatedMs = now - 2 * 3_600_000L)))
        assertNull(plan(city().copy(lastUpdatedMs = 0L)))
        assertNull(plan(city(count = 4)))
        assertNull(plan(city(step = 3)))
    }
}
