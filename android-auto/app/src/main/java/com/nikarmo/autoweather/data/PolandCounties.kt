package com.nikarmo.autoweather.data

import kotlin.math.cos
import kotlin.math.hypot

/**
 * Finds the Polish county (powiat) that contains a point, so IMGW warnings can be matched by real
 * borders. Data format and source: scripts/build-poland-counties.py. Mirrors server/polandCounties.ts.
 */
class PolandCounties(lines: Sequence<String>) {

    private class County(
        val teryt4: String,
        /** Flat [lng, lat, lng, lat, ...] rings; holes are ordinary rings (even-odd rule). */
        val rings: List<DoubleArray>,
        val minLng: Double,
        val maxLng: Double,
        val minLat: Double,
        val maxLat: Double,
    )

    private val counties: List<County> = lines.filter { it.isNotBlank() }.map(::parseCounty).toList()

    val size: Int get() = counties.size

    /** 4-digit TERYT county code, or null when the point is outside Poland. */
    fun findTeryt(lat: Double, lng: Double): String? {
        counties.firstOrNull { contains(it, lat, lng) }?.let { return it.teryt4 }

        // Borders are simplified, so accept a point just outside every polygon
        val pad = 0.05
        return counties
            .filter {
                lng >= it.minLng - pad && lng <= it.maxLng + pad &&
                    lat >= it.minLat - pad && lat <= it.maxLat + pad
            }
            .map { it.teryt4 to distanceToBorderKm(it, lat, lng) }
            .filter { it.second <= EDGE_TOLERANCE_KM }
            .minByOrNull { it.second }
            ?.first
    }

    private fun parseCounty(line: String): County {
        val (teryt4, body) = line.trim().split('|')
        var minLng = Double.MAX_VALUE
        var maxLng = -Double.MAX_VALUE
        var minLat = Double.MAX_VALUE
        var maxLat = -Double.MAX_VALUE
        val rings = body.split(';').map { rawRing ->
            val nums = rawRing.split(' ')
            val ring = DoubleArray(nums.size)
            var x = 0
            var y = 0
            for (i in nums.indices step 2) {
                x += nums[i].toInt()
                y += nums[i + 1].toInt()
                val lng = x / SCALE
                val lat = y / SCALE
                ring[i] = lng
                ring[i + 1] = lat
                minLng = minOf(minLng, lng)
                maxLng = maxOf(maxLng, lng)
                minLat = minOf(minLat, lat)
                maxLat = maxOf(maxLat, lat)
            }
            ring
        }
        return County(teryt4, rings, minLng, maxLng, minLat, maxLat)
    }

    private fun contains(c: County, lat: Double, lng: Double): Boolean {
        if (lng < c.minLng || lng > c.maxLng || lat < c.minLat || lat > c.maxLat) return false
        var inside = false
        for (r in c.rings) {
            var j = r.size - 2
            for (i in r.indices step 2) {
                val crosses = (r[i + 1] > lat) != (r[j + 1] > lat)
                if (crosses && lng < (r[j] - r[i]) * (lat - r[i + 1]) / (r[j + 1] - r[i + 1]) + r[i]) {
                    inside = !inside
                }
                j = i
            }
        }
        return inside
    }

    private fun distanceToBorderKm(c: County, lat: Double, lng: Double): Double {
        val kx = KM_PER_DEG_LAT * cos(Math.toRadians(lat))
        var best = Double.MAX_VALUE
        for (r in c.rings) {
            var j = r.size - 2
            for (i in r.indices step 2) {
                val ax = (r[j] - lng) * kx
                val ay = (r[j + 1] - lat) * KM_PER_DEG_LAT
                val dx = (r[i] - r[j]) * kx
                val dy = (r[i + 1] - r[j + 1]) * KM_PER_DEG_LAT
                val t = (-(ax * dx + ay * dy) / (dx * dx + dy * dy)).coerceIn(0.0, 1.0)
                best = minOf(best, hypot(ax + t * dx, ay + t * dy))
                j = i
            }
        }
        return best
    }

    companion object {
        const val ASSET_NAME = "poland_counties.txt"
        private const val SCALE = 1000.0
        private const val KM_PER_DEG_LAT = 111.2
        private const val EDGE_TOLERANCE_KM = 2.0
    }
}
