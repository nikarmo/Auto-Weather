package com.nikarmo.autoweather.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveDataTest {
    private val now = 1_800_000_000_000L

    private fun city(lastUpdatedMs: Long) = WeatherCityData(
        id = "a", name = "A", region = "", routeCorridor = "", lat = 52.0, lng = 21.0,
        tempC = -4, feelsLikeC = -8, highC = 0, lowC = -6,
        condition = WeatherCondition.SNOW, conditionLabel = "Snow", rainRateMmH = 1.0,
        rainSummaryHeadline = "", rainSummarySubtext = "", roadCondition = "Icy",
        wiperRecommendation = "Normal", drivingAdvisory = "Ice", visibilityKm = 1.0,
        windKmh = 40, windGustKmh = 80, windDirection = "N", humidity = 90, dewPointC = -5,
        nowcast60m = emptyList(), hourly = emptyList(), daily = emptyList(),
        airQuality = AirQualityInfo(level = 5, labelPl = "", labelEn = "", source = "GIOŚ"),
        capeJkg = 2000, lastUpdatedMs = lastUpdatedMs,
    )

    @Test
    fun alertsNeedLiveAndRecentData() {
        assertFalse(city(0L).isFreshForAlerts(now))
        assertTrue(city(now - 5 * 60_000L).isFreshForAlerts(now))
        assertFalse(city(now - 3 * 3_600_000L).isFreshForAlerts(now))
        assertTrue(city(now - 3 * 3_600_000L).hasLiveData)
    }

    @Test
    fun aNewPlaceInheritsNoHazardsFromItsTemplate() {
        val blank = city(now).withoutWeather()
        assertFalse(blank.hasLiveData)
        assertEquals("Dry", blank.roadCondition)
        assertEquals(0, blank.windGustKmh)
        assertEquals(0, blank.capeJkg)
        assertNull(blank.airQuality)
    }

    @Test
    fun rememberedWarningsForgetTheOldestFirst() {
        var seen = emptyList<String>()
        repeat(NotifiedWarnings.MAX_REMEMBERED + 20) {
            seen = NotifiedWarnings.add(seen, NotifiedWarnings.key("city", "w$it"))
        }
        val restored = NotifiedWarnings.decode(NotifiedWarnings.encode(seen))
        assertEquals(NotifiedWarnings.MAX_REMEMBERED, restored.size)
        assertFalse("city:w19" in restored)
        assertTrue("city:w20" in restored)
        assertEquals("city:w${NotifiedWarnings.MAX_REMEMBERED + 19}", restored.last())
        assertEquals(emptyList<String>(), NotifiedWarnings.decode(null))
    }
}
