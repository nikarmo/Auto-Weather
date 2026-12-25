package com.nikarmo.autoweather.car

import com.nikarmo.autoweather.data.UnitSystem
import com.nikarmo.autoweather.data.WeatherCityData
import com.nikarmo.autoweather.data.WeatherCondition
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BesideNavigationTest {
    private val now = 1_800_000_000_000L
    private val realLocale = Locale.getDefault()

    @Before fun english() = Locale.setDefault(Locale.US)

    @After fun restoreLocale() = Locale.setDefault(realLocale)

    private fun city(tempC: Int, road: String, updatedMs: Long) = WeatherCityData(
        id = "a", name = "Katowice", region = "", routeCorridor = "", lat = 50.0, lng = 19.0,
        tempC = tempC, feelsLikeC = tempC, highC = 0, lowC = 0,
        condition = WeatherCondition.CLOUDY, conditionLabel = "Overcast", rainRateMmH = 0.0,
        rainSummaryHeadline = "No rain expected this hour", rainSummarySubtext = "", roadCondition = road,
        wiperRecommendation = "Off", drivingAdvisory = if (road == "Icy") "Black ice possible." else "Dry road at 21°.", visibilityKm = 30.0,
        windKmh = 10, windGustKmh = 17, windDirection = "N", humidity = 60, dewPointC = 5,
        nowcast60m = emptyList(),
        hourly = emptyList(),
        daily = emptyList(), lastUpdatedMs = updatedMs,
    )

    private fun rows(city: WeatherCityData) = besideNavigationRows(city, UnitSystem.METRIC, now)

    @Test
    fun titlesStayTheSameSoUpdatesDoNotUseUpTheTemplateLimit() {
        val rows = listOf(city(4, "Wet", now), city(-3, "Icy", now), city(0, "Dry", 0L)).map(::rows)
        assertEquals(1, rows.map { r -> r.map { it.first } }.distinct().size)
        assertEquals(3, rows.distinct().size)
        assertTrue(rows[0][0].second.startsWith("4°C"))
        assertTrue(rows.flatten().none { it.second.isBlank() })
    }

    @Test
    fun placeholderNumbersAreNeverShown() {
        assertTrue(rows(city(21, "Dry", 0L)).none { it.second.contains("21") })
    }
}
