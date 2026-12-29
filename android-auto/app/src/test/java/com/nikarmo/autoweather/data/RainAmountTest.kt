package com.nikarmo.autoweather.data

import org.junit.Assert.assertEquals
import org.junit.Test

class RainAmountTest {
    @Test
    fun chartBarsCarryTheirUnitAndStayEmptyOnDryDays() {
        assertEquals("", WeatherFormatters.formatRainBar(0.0, UnitSystem.METRIC))
        assertEquals("<1 mm", WeatherFormatters.formatRainBar(0.6, UnitSystem.METRIC))
        assertEquals("12 mm", WeatherFormatters.formatRainBar(12.2, UnitSystem.METRIC))
        assertEquals("<0.1 in", WeatherFormatters.formatRainBar(1.0, UnitSystem.IMPERIAL))
    }
}
