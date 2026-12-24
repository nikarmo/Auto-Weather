package com.nikarmo.autoweather.data

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PolandCountiesTest {
    private val counties = File("src/main/assets/${PolandCounties.ASSET_NAME}").useLines { PolandCounties(it) }

    @Test
    fun coversAllCounties() = assertEquals(380, counties.size)

    @Test
    fun placesThatShareANameWithABigCityResolveToTheirOwnCounty() {
        assertEquals("1012", counties.findTeryt(51.0674, 19.4450)) // Radomsko, not Radom
        assertEquals("2413", counties.findTeryt(50.4456, 18.8615)) // Tarnowskie Góry, not Tarnów
        assertEquals("2407", counties.findTeryt(50.6690, 18.6844)) // Lubliniec, not Lublin
        assertEquals("0404", counties.findTeryt(53.3486, 18.4251)) // Chełmno, not Chełm
        assertEquals("0802", counties.findTeryt(52.0546, 15.0986)) // Krosno Odrzańskie, not Krosno
        assertEquals("0612", counties.findTeryt(51.1473, 21.9689)) // Opole Lubelskie, not Opole
        assertEquals("3019", counties.findTeryt(53.1510, 16.7382)) // Piła
        assertEquals("3217", counties.findTeryt(53.2716, 16.4672)) // Wałcz
    }

    @Test
    fun cityCountiesAreToldApartFromTheirSurroundings() {
        assertEquals("1465", counties.findTeryt(52.2297, 21.0122)) // Warsaw
        assertEquals("1421", counties.findTeryt(52.1706, 20.8119)) // Pruszków
        assertEquals("2262", counties.findTeryt(54.5250, 18.5650)) // Gdynia harbour, off the coastline
    }

    @Test
    fun placesAbroadHaveNoCounty() {
        assertNull(counties.findTeryt(49.8209, 18.2625)) // Ostrava
        assertNull(counties.findTeryt(49.8397, 24.0297)) // Lviv
        assertNull(counties.findTeryt(52.5200, 13.4050)) // Berlin
    }
}
