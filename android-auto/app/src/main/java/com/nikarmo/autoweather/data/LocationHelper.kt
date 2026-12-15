package com.nikarmo.autoweather.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

sealed class LocationFetchResult {
    data class Success(val lat: Double, val lng: Double) : LocationFetchResult()
    data object PermissionMissing : LocationFetchResult()
    data object LocationDisabled : LocationFetchResult()
    data object NoFixAvailable : LocationFetchResult()
}

/**
 * Pure-Android GPS / Network / Fused location helper using android.location.LocationManager
 * (no Google Play Services dependency required).
 * Designed to work reliably on both real Android Auto head units and the Desktop Head Unit (DHU)
 * emulator across Android API 26-35.
 */
object LocationHelper {

    private const val FRESH_CACHE_MAX_AGE_MS = 90 * 1000L
    private const val FRESH_FIX_TIMEOUT_MS = 6_500L
    private const val COARSE_ACCURACY_THRESHOLD_M = 1_000f
    private val locationExecutor = Executors.newCachedThreadPool()
    private val mainHandler = Handler(Looper.getMainLooper())

    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun isLocationEnabled(context: Context): Boolean {
        val manager = context.applicationContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return false
        return runCatching { LocationManagerCompat.isLocationEnabled(manager) }.getOrDefault(true)
    }

    private fun isValidLocation(loc: Location?): Boolean {
        if (loc == null) return false
        if (!loc.latitude.isFinite() || !loc.longitude.isFinite()) return false
        if (loc.latitude < -90.0 || loc.latitude > 90.0) return false
        if (loc.longitude < -180.0 || loc.longitude > 180.0) return false
        // Ignore uninitialized (0.0, 0.0) fixes emitted by fresh emulators
        if (abs(loc.latitude) < 0.0001 && abs(loc.longitude) < 0.0001) return false
        return true
    }

    private fun locationAgeMs(loc: Location): Long {
        val elapsedNanos = loc.elapsedRealtimeNanos
        if (elapsedNanos > 0L) {
            val diffMs = (SystemClock.elapsedRealtimeNanos() - elapsedNanos) / 1_000_000L
            if (diffMs >= 0L) return diffMs
        }
        val wallDiff = System.currentTimeMillis() - loc.time
        return if (wallDiff >= 0L) wallDiff else Long.MAX_VALUE
    }

    private fun isBetterLocation(candidate: Location, currentBest: Location?): Boolean {
        if (currentBest == null) return true
        val candAge = locationAgeMs(candidate)
        val bestAge = locationAgeMs(currentBest)
        val ageDeltaMs = bestAge - candAge // positive means candidate is newer

        if (ageDeltaMs > 90_000L) return true
        if (ageDeltaMs < -90_000L) return false

        val candAcc = if (candidate.hasAccuracy()) candidate.accuracy else 5_000f
        val bestAcc = if (currentBest.hasAccuracy()) currentBest.accuracy else 5_000f
        val isMuchMoreAccurate = candAcc + 250f < bestAcc
        val isMuchLessAccurate = candAcc > bestAcc + 500f

        return when {
            isMuchMoreAccurate -> true
            isMuchLessAccurate -> false
            else -> ageDeltaMs > 0L
        }
    }

    @SuppressLint("MissingPermission")
    private fun findBestCachedLocation(manager: LocationManager): Location? {
        val providers = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(LocationManager.FUSED_PROVIDER)
            }
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.PASSIVE_PROVIDER)
            runCatching { manager.allProviders }.getOrNull()?.let { addAll(it) }
        }.distinct()

        var best: Location? = null
        for (provider in providers) {
            val loc = runCatching { manager.getLastKnownLocation(provider) }.getOrNull() ?: continue
            if (!isValidLocation(loc)) continue
            if (isBetterLocation(loc, best)) {
                best = loc
            }
        }
        return best
    }

    @SuppressLint("MissingPermission")
    suspend fun fetchCurrentLocation(
        context: Context,
        forceFresh: Boolean = false,
    ): LocationFetchResult {
        if (!hasLocationPermission(context)) {
            return LocationFetchResult.PermissionMissing
        }

        val manager = context.applicationContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return LocationFetchResult.NoFixAvailable

        val cached = findBestCachedLocation(manager)
        val locationOn = runCatching { LocationManagerCompat.isLocationEnabled(manager) }.getOrDefault(true)

        // 1. Unless a forced fresh lookup was requested, reuse a recent accurate fix (<= 90s old) immediately
        if (!forceFresh && cached != null) {
            val ageMs = locationAgeMs(cached)
            val accurateEnough = !cached.hasAccuracy() || cached.accuracy <= COARSE_ACCURACY_THRESHOLD_M
            if (ageMs in 0..FRESH_CACHE_MAX_AGE_MS && accurateEnough) {
                return LocationFetchResult.Success(cached.latitude, cached.longitude)
            }
        }

        if (!locationOn) {
            return if (cached != null) {
                LocationFetchResult.Success(cached.latitude, cached.longitude)
            } else {
                LocationFetchResult.LocationDisabled
            }
        }

        // 2. Race all enabled providers in parallel so a stalled indoor GPS provider never blocks Network/Fused,
        //    while avoiding letting a stale coarse cell-tower fix beat an active GPS/Fused fix.
        val fresh = withTimeoutOrNull(FRESH_FIX_TIMEOUT_MS) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                requestFirstFreshApi30(manager)
            } else {
                requestFirstFreshLegacy(manager)
            }
        }

        if (isValidLocation(fresh) && fresh != null) {
            return LocationFetchResult.Success(fresh.latitude, fresh.longitude)
        }

        // 3. Re-check cached location (passive/GPS/network may have updated during the race)
        val fallback = findBestCachedLocation(manager) ?: cached
        if (isValidLocation(fallback) && fallback != null) {
            return LocationFetchResult.Success(fallback.latitude, fallback.longitude)
        }

        return LocationFetchResult.NoFixAvailable
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestFirstFreshApi30(manager: LocationManager): Location? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null

        val candidateProviders = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(LocationManager.FUSED_PROVIDER)
            }
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
        }.filter { provider ->
            runCatching { manager.isProviderEnabled(provider) }.getOrDefault(false)
        }

        if (candidateProviders.isEmpty()) return null

        val hasPreciseProvider = candidateProviders.any {
            it == LocationManager.GPS_PROVIDER ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && it == LocationManager.FUSED_PROVIDER)
        }
        val result = CompletableDeferred<Location?>()
        val signals = mutableListOf<CancellationSignal>()
        var remaining = candidateProviders.size
        var coarseFallback: Location? = null
        val lock = Any()

        for (provider in candidateProviders) {
            val signal = CancellationSignal()
            signals.add(signal)
            try {
                manager.getCurrentLocation(provider, signal, locationExecutor) { location ->
                    synchronized(lock) {
                        remaining -= 1
                        if (isValidLocation(location) && location != null) {
                            val isCoarseNetwork = provider == LocationManager.NETWORK_PROVIDER &&
                                hasPreciseProvider &&
                                location.hasAccuracy() &&
                                location.accuracy > COARSE_ACCURACY_THRESHOLD_M
                            if (isCoarseNetwork && remaining > 0) {
                                if (isBetterLocation(location, coarseFallback)) {
                                    coarseFallback = location
                                }
                            } else if (!result.isCompleted) {
                                result.complete(location)
                            }
                        }
                        if (remaining <= 0 && !result.isCompleted) {
                            result.complete(coarseFallback)
                        }
                    }
                }
            } catch (_: Throwable) {
                synchronized(lock) {
                    remaining -= 1
                    if (remaining <= 0 && !result.isCompleted) {
                        result.complete(coarseFallback)
                    }
                }
            }
        }

        return try {
            val awaited = withTimeoutOrNull(4_500L) { result.await() }
            awaited ?: synchronized(lock) { coarseFallback }
        } finally {
            signals.forEach { runCatching { it.cancel() } }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestFirstFreshLegacy(manager: LocationManager): Location? {
        val candidateProviders = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER,
        ).filter { provider ->
            runCatching { manager.isProviderEnabled(provider) }.getOrDefault(false)
        }

        if (candidateProviders.isEmpty()) return null

        val result = CompletableDeferred<Location?>()
        val finished = AtomicBoolean(false)

        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                if (isValidLocation(location) && finished.compareAndSet(false, true)) {
                    runCatching { manager.removeUpdates(this) }
                    result.complete(location)
                }
            }

            @Deprecated("Deprecated in Android API 29")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
        }

        mainHandler.post {
            var registeredAny = false
            for (provider in candidateProviders) {
                val ok = runCatching {
                    manager.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper())
                    true
                }.getOrDefault(false)
                if (ok) registeredAny = true
            }
            if (!registeredAny && finished.compareAndSet(false, true)) {
                result.complete(null)
            }
        }

        return try {
            result.await()
        } finally {
            finished.set(true)
            mainHandler.post { runCatching { manager.removeUpdates(listener) } }
        }
    }

    private val drivingLock = Any()
    private var drivingLocationListener: LocationListener? = null
    private var lastDrivingBearingLat: Double = Double.NaN
    private var lastDrivingBearingLng: Double = Double.NaN

    private fun computeBearingDeg(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Float {
        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val dLambda = Math.toRadians(lng2 - lng1)
        val y = kotlin.math.sin(dLambda) * kotlin.math.cos(phi2)
        val x = kotlin.math.cos(phi1) * kotlin.math.sin(phi2) -
            kotlin.math.sin(phi1) * kotlin.math.cos(phi2) * kotlin.math.cos(dLambda)
        return (((Math.toDegrees(kotlin.math.atan2(y, x)) + 360.0) % 360.0)).toFloat()
    }

    /**
     * Passively listens for vehicle movement while Android Auto is active so the app can
     * automatically re-geocode and refresh weather, IMGW warnings, air quality, radar,
     * and live heading-up bearing when the driver travels into a new area.
     */
    @SuppressLint("MissingPermission")
    fun startDrivingLocationUpdates(
        context: Context,
        minTimeMs: Long = 30_000L,
        minDistanceM: Float = 250f,
        onLocation: (Double, Double, Float?, Float?) -> Unit,
    ) {
        val appCtx = context.applicationContext
        if (!hasLocationPermission(appCtx)) return
        val manager = appCtx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return

        val candidateProviders = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(LocationManager.FUSED_PROVIDER)
            }
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
        }.filter { provider ->
            runCatching { manager.isProviderEnabled(provider) }.getOrDefault(false)
        }
        if (candidateProviders.isEmpty()) return

        synchronized(drivingLock) {
            val prevListener = drivingLocationListener
            if (prevListener != null) {
                mainHandler.post { runCatching { manager.removeUpdates(prevListener) } }
            }
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    if (isValidLocation(location)) {
                        val speedKmh = if (location.hasSpeed()) location.speed * 3.6f else null
                        var bearing: Float? = if (location.hasBearing() && (!location.hasSpeed() || location.speed >= 2.2f)) {
                            location.bearing
                        } else {
                            null
                        }
                        if (bearing == null && lastDrivingBearingLat.isFinite() && lastDrivingBearingLng.isFinite()) {
                            val results = FloatArray(1)
                            Location.distanceBetween(
                                lastDrivingBearingLat,
                                lastDrivingBearingLng,
                                location.latitude,
                                location.longitude,
                                results,
                            )
                            if (results[0] >= 200f) {
                                bearing = computeBearingDeg(
                                    lastDrivingBearingLat,
                                    lastDrivingBearingLng,
                                    location.latitude,
                                    location.longitude,
                                )
                            }
                        }
                        lastDrivingBearingLat = location.latitude
                        lastDrivingBearingLng = location.longitude
                        onLocation(location.latitude, location.longitude, bearing, speedKmh)
                    }
                }

                @Deprecated("Deprecated in Android API 29")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
                override fun onProviderEnabled(provider: String) {}
                override fun onProviderDisabled(provider: String) {}
            }
            drivingLocationListener = listener
            mainHandler.post {
                for (provider in candidateProviders) {
                    runCatching {
                        manager.requestLocationUpdates(
                            provider,
                            minTimeMs,
                            minDistanceM,
                            listener,
                            Looper.getMainLooper(),
                        )
                    }
                }
            }
        }
    }

    fun stopDrivingLocationUpdates(context: Context) {
        val manager = context.applicationContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return
        synchronized(drivingLock) {
            val listener = drivingLocationListener ?: return
            drivingLocationListener = null
            mainHandler.post { runCatching { manager.removeUpdates(listener) } }
        }
    }
}
