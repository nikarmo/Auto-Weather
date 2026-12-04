package com.oneui.autoweather.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Pure-Android GPS / Network location helper using android.location.LocationManager
 * (no Google Play Services dependency required).
 */
object LocationHelper {

    private val locationExecutor = Executors.newSingleThreadExecutor()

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

    @SuppressLint("MissingPermission")
    suspend fun getCurrentCoordinates(context: Context): Pair<Double, Double>? {
        if (!hasLocationPermission(context)) return null

        val manager = context.applicationContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return null

        // 1. Try fresh single-shot location on Android 11+ (API 30+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val providers = buildList {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    add(LocationManager.FUSED_PROVIDER)
                }
                add(LocationManager.GPS_PROVIDER)
                add(LocationManager.NETWORK_PROVIDER)
            }
            for (provider in providers) {
                val enabled = runCatching { manager.isProviderEnabled(provider) }.getOrDefault(false)
                if (!enabled) continue
                val fresh = withTimeoutOrNull(5500L) {
                    requestSingleLocationApi30(manager, provider)
                }
                if (fresh != null && fresh.latitude.isFinite() && fresh.longitude.isFinite()) {
                    return fresh.latitude to fresh.longitude
                }
            }
        }

        // 2. Fall back to the most recent cached fix across available providers
        val candidateProviders = runCatching { manager.getProviders(true) }.getOrNull().orEmpty() +
            listOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER,
            )

        var bestLocation: Location? = null
        for (provider in candidateProviders.distinct()) {
            val loc = runCatching { manager.getLastKnownLocation(provider) }.getOrNull() ?: continue
            if (!loc.latitude.isFinite() || !loc.longitude.isFinite()) continue
            if (bestLocation == null || loc.time > bestLocation.time) {
                bestLocation = loc
            }
        }

        return bestLocation?.let { it.latitude to it.longitude }
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestSingleLocationApi30(
        manager: LocationManager,
        provider: String,
    ): Location? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return suspendCancellableCoroutine { cont ->
            val signal = CancellationSignal()
            cont.invokeOnCancellation {
                runCatching { signal.cancel() }
            }
            try {
                manager.getCurrentLocation(provider, signal, locationExecutor) { location ->
                    if (cont.isActive) {
                        cont.resume(location)
                    }
                }
            } catch (_: Throwable) {
                if (cont.isActive) {
                    cont.resume(null)
                }
            }
        }
    }
}
