package com.nikarmo.autoweather.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.nikarmo.autoweather.MainActivity
import com.nikarmo.autoweather.R
import com.nikarmo.autoweather.widget.AutoWeatherWidgetProvider
import java.text.Normalizer
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Schedules or cancels the 30-minute background WorkManager task that refreshes
 * active weather, updates the One UI home screen widget, and posts IMGW / incoming rain alerts.
 */
object WeatherAlertScheduler {
    private const val UNIQUE_WORK_NAME = "auto_weather_bg_alerts"

    fun sync(context: Context, enabled: Boolean) {
        try {
            val wm = WorkManager.getInstance(context.applicationContext)
            if (!enabled) {
                wm.cancelUniqueWork(UNIQUE_WORK_NAME)
                return
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<WeatherAlertWorker>(
                30L,
                TimeUnit.MINUTES,
            )
                .setConstraints(constraints)
                .build()
            wm.enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        } catch (_: Throwable) {
            // Never crash if WorkManager is unavailable during early process startup
        }
    }
}

/**
 * Evaluates freshly fetched city weather and posts deduplicated Android notifications for:
 * 1. New IMGW-PIB meteorological warnings (high-importance alert channel, notified once per warning ID).
 * 2. Incoming precipitation within 5–20 minutes when currently dry (90-minute cooldown).
 */
object WeatherAlertNotifier {
    private const val PREFS_NAME = "oneui_auto_weather_alerts"
    private const val KEY_NOTIFIED_IMGW_IDS_LEGACY = "notified_imgw_ids"
    private const val KEY_NOTIFIED_IMGW = "notified_imgw_ordered"
    private const val KEY_LAST_RAIN_ALERT_MS = "last_rain_alert_ms"
    private const val KEY_LAST_FROST_ALERT_DATE = "last_frost_alert_date"
    private const val KEY_LAST_EVENING_FROST_DATE = "last_evening_frost_alert_date"
    private const val CHANNEL_IMGW = "alerts_imgw"
    private const val CHANNEL_RAIN = "alerts_rain"
    private const val CHANNEL_FROST = "alerts_frost"
    private const val RAIN_ALERT_COOLDOWN_MS = 90L * 60_000L

    fun canPostNotifications(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    private fun ensureChannels(context: Context) {
        val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val imgwChannel = NotificationChannel(
            CHANNEL_IMGW,
            AppStrings.tr("IMGW Weather Warnings", "Ostrzeżenia IMGW"),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = AppStrings.tr(
                "Official IMGW-PIB severe weather alerts for your active location",
                "Oficjalne ostrzeżenia meteorologiczne IMGW-PIB dla aktywnej lokalizacji",
            )
        }
        val rainChannel = NotificationChannel(
            CHANNEL_RAIN,
            AppStrings.tr("Incoming Rain Alerts", "Alerty o nadchodzących opadach"),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = AppStrings.tr(
                "Heads-up notifications when precipitation is expected within 15–20 minutes",
                "Powiadomienia o deszczu lub śniegu spodziewanym w ciągu 15–20 minut",
            )
        }
        val frostChannel = NotificationChannel(
            CHANNEL_FROST,
            AppStrings.tr("Morning Frost & Black Ice", "Poranny szron i gołoledź"),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = AppStrings.tr(
                "Early-morning defrost and black-ice commute heads-up when roads drop near freezing",
                "Poranne ostrzeżenie o oszronionych szybach i ryzyku gołoledzi przy temperaturach blisko 0°C",
            )
        }
        mgr.createNotificationChannel(imgwChannel)
        mgr.createNotificationChannel(rainChannel)
        mgr.createNotificationChannel(frostChannel)
    }

    private fun createLaunchPendingIntent(context: Context, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun normalizeAscii(raw: String): String {
        val decomposed = Normalizer.normalize(raw, Normalizer.Form.NFD)
        val stripped = decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        return stripped
            .replace('ł', 'l')
            .replace('Ł', 'l')
            .lowercase(Locale.US)
    }

    private fun weatherConditionSmallIcon(condition: WeatherCondition, isDay: Boolean): Int = when (condition) {
        WeatherCondition.THUNDERSTORM -> R.drawable.ic_weather_storm
        WeatherCondition.SNOW -> R.drawable.ic_weather_snow
        WeatherCondition.SLEET -> R.drawable.ic_weather_sleet
        WeatherCondition.FOG -> R.drawable.ic_weather_fog
        WeatherCondition.HEAVY_RAIN, WeatherCondition.RAIN, WeatherCondition.DRIZZLE -> R.drawable.ic_weather_rain
        WeatherCondition.CLOUDY -> R.drawable.ic_weather_cloudy
        WeatherCondition.PARTLY_CLOUDY -> if (isDay) R.drawable.ic_weather_partly_cloudy else R.drawable.ic_weather_partly_cloudy_night
        WeatherCondition.CLEAR -> if (isDay) R.drawable.ic_weather_sun else R.drawable.ic_weather_moon
    }

    private fun imgwWarningSmallIcon(warning: ImgwWarning, city: WeatherCityData): Int {
        val text = normalizeAscii("${warning.event} ${warning.description}")
        return when {
            text.contains("burz") || text.contains("grad") || text.contains("storm") || text.contains("thunder") ->
                R.drawable.ic_weather_storm
            text.contains("oblodzen") || text.contains("gololed") || text.contains("przymroz") ||
                text.contains("mroz") || text.contains("marznac") || text.contains("ice") || text.contains("frost") ->
                R.drawable.ic_notif_ice
            text.contains("snieg") || text.contains("zawie") || text.contains("zamiec") || text.contains("snow") ->
                R.drawable.ic_weather_snow
            text.contains("mgla") || text.contains("mgly") || text.contains("mgiel") || text.contains("fog") ->
                R.drawable.ic_weather_fog
            text.contains("wiatr") || text.contains("wichur") || text.contains("wind") ->
                R.drawable.ic_notif_wind
            text.contains("deszcz") || text.contains("ulew") || text.contains("opad") || text.contains("rain") ->
                R.drawable.ic_weather_rain
            text.contains("upal") || text.contains("heat") ->
                R.drawable.ic_weather_sun
            else -> weatherConditionSmallIcon(city.condition, city.isDay)
        }
    }

    fun evaluateAndNotify(context: Context, city: WeatherCityData, units: UnitSystem) {
        if (!canPostNotifications(context)) return
        ensureChannels(context)

        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val notifier = NotificationManagerCompat.from(context)

        // 1. New IMGW warnings (deduplicated per warning ID)
        if (city.imgwWarnings.isNotEmpty()) {
            var seenIds = if (sp.contains(KEY_NOTIFIED_IMGW)) {
                NotifiedWarnings.decode(sp.getString(KEY_NOTIFIED_IMGW, null))
            } else {
                sp.getStringSet(KEY_NOTIFIED_IMGW_IDS_LEGACY, emptySet()).orEmpty().toList()
            }
            var changed = false

            for (warning in city.imgwWarnings.sortedByDescending { it.level }) {
                val dedupeKey = NotifiedWarnings.key(city.id, warning.id)
                if (seenIds.contains(dedupeKey)) continue

                val title = "IMGW ${warning.level}° · ${warning.event} (${city.name})"
                val validPart = if (warning.validToShort.isNotBlank()) {
                    AppStrings.tr("Until ${warning.validToShort}", "Do ${warning.validToShort}")
                } else {
                    ""
                }
                val body = listOf(validPart, warning.description)
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
                    .ifBlank { warning.event }

                val warningIcon = imgwWarningSmallIcon(warning, city)
                val notif = NotificationCompat.Builder(context, CHANNEL_IMGW)
                    .setSmallIcon(warningIcon)
                    .setContentTitle(title)
                    .setContentText(body)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setCategory(NotificationCompat.CATEGORY_ALARM)
                    .setOnlyAlertOnce(true)
                    .setAutoCancel(true)
                    .setContentIntent(createLaunchPendingIntent(context, 2100 + (warning.id.hashCode() and 0xFF)))
                    .build()

                try {
                    notifier.notify(3000 + (dedupeKey.hashCode() and 0x7FFF), notif)
                    seenIds = NotifiedWarnings.add(seenIds, dedupeKey)
                    changed = true
                } catch (_: SecurityException) {
                    // Permission revoked concurrently
                }
            }

            if (changed) {
                sp.edit()
                    .putString(KEY_NOTIFIED_IMGW, NotifiedWarnings.encode(seenIds))
                    .remove(KEY_NOTIFIED_IMGW_IDS_LEGACY)
                    .apply()
            }
        }

        // 2. Incoming precipitation within 5–20 minutes (only when currently dry, 90-min cooldown)
        val nowMs = System.currentTimeMillis()
        val lastRainMs = sp.getLong(KEY_LAST_RAIN_ALERT_MS, 0L)
        if (nowMs - lastRainMs >= RAIN_ALERT_COOLDOWN_MS && city.rainRateMmH < 0.08) {
            val approaching = city.nowcast60m.firstOrNull { pt ->
                pt.minuteOffset in 5..20 && pt.mmPerHour >= 0.25
            }
            if (approaching != null) {
                val peakRate = city.nowcast60m
                    .filter { it.minuteOffset in 5..45 }
                    .maxOfOrNull { it.mmPerHour }
                    ?: approaching.mmPerHour
                val isSnowy = city.tempC <= 1
                val title = if (isSnowy) {
                    AppStrings.tr(
                        "Snow approaching ${city.name} in ${approaching.minuteOffset} min",
                        "Śnieg w ${city.name} za ${approaching.minuteOffset} min",
                    )
                } else {
                    AppStrings.tr(
                        "Rain approaching ${city.name} in ${approaching.minuteOffset} min",
                        "Deszcz w ${city.name} za ${approaching.minuteOffset} min",
                    )
                }
                val rateStr = WeatherFormatters.formatRainRate(peakRate, units)
                val body = AppStrings.tr(
                    "Up to $rateStr expected. ${AppStrings.localizeRainHeadline(city.rainSummaryHeadline)}.",
                    "Spodziewane opady do $rateStr. ${AppStrings.localizeRainHeadline(city.rainSummaryHeadline)}.",
                )

                val precipIcon = when {
                    isSnowy || city.condition == WeatherCondition.SNOW -> R.drawable.ic_weather_snow
                    city.condition == WeatherCondition.SLEET -> R.drawable.ic_weather_sleet
                    city.condition == WeatherCondition.THUNDERSTORM -> R.drawable.ic_weather_storm
                    else -> R.drawable.ic_weather_rain
                }
                val notif = NotificationCompat.Builder(context, CHANNEL_RAIN)
                    .setSmallIcon(precipIcon)
                    .setContentTitle(title)
                    .setContentText(body)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .setOnlyAlertOnce(true)
                    .setAutoCancel(true)
                    .setContentIntent(createLaunchPendingIntent(context, 2201))
                    .build()

                try {
                    notifier.notify(3900, notif)
                    sp.edit().putLong(KEY_LAST_RAIN_ALERT_MS, nowMs).apply()
                } catch (_: SecurityException) {
                    // Permission revoked concurrently
                }
            }
        }
    }

    /**
     * Evaluates morning windshield frost / black-ice risk once per day around the user's
     * configured commute hour (default 06:00).
     */
    fun evaluateMorningFrostAlert(
        context: Context,
        city: WeatherCityData,
        units: UnitSystem,
        preferredHour: Int,
    ) {
        if (!canPostNotifications(context)) return
        ensureChannels(context)

        val cal = Calendar.getInstance()
        val currentHour = cal.get(Calendar.HOUR_OF_DAY)
        val minWindow = (preferredHour - 1).coerceAtLeast(4)
        val maxWindow = (preferredHour + 2).coerceAtMost(10)
        if (currentHour !in minWindow..maxWindow) return

        val todayKey = "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.DAY_OF_YEAR)}"
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (sp.getString(KEY_LAST_FROST_ALERT_DATE, null) == todayKey) return

        val today = city.daily.firstOrNull()
        val morningSlotTemp = today?.dayTempSlots?.firstOrNull { it.hourLabel == "06:00" }?.tempC
        val morningTemp = minOf(city.tempC, morningSlotTemp ?: city.lowC)
        val dewGap = city.tempC - city.dewPointC
        val dampRoadOrAir = city.humidity >= 80 ||
            dewGap <= 2 ||
            city.rainRateMmH >= 0.1 ||
            city.roadCondition != "Dry" ||
            (today?.rainTotalMm ?: 0.0) >= 0.3

        val isFrostOrIceRisk = morningTemp <= 0 || (morningTemp <= 2 && dampRoadOrAir)
        if (!isFrostOrIceRisk) return

        val tempStr = WeatherFormatters.formatTemp(morningTemp, units)
        val isBlackIce = morningTemp <= 1 && (city.roadCondition == "Wet" || city.roadCondition == "Damp" || city.roadCondition == "Icy" || city.roadCondition == "Slushy" || city.humidity >= 85)
        val title = if (isBlackIce) {
            AppStrings.tr(
                "Morning Black-Ice Risk · $tempStr (${city.name})",
                "Poranne ryzyko gołoledzi · $tempStr (${city.name})",
            )
        } else {
            AppStrings.tr(
                "Morning Frost · $tempStr (${city.name})",
                "Poranny szron · $tempStr (${city.name})",
            )
        }
        val body = if (isBlackIce) {
            AppStrings.tr(
                "Allow extra defrost time and watch bridges & ramps. Road: ${AppStrings.roadCondition(city.roadCondition)}, humidity ${city.humidity}%.",
                "Zaplanuj czas na odmrożenie szyb i uważaj na mostach oraz wiaduktach. Droga: ${AppStrings.roadCondition(city.roadCondition)}, wilgotność ${city.humidity}%.",
            )
        } else {
            AppStrings.tr(
                "Expect frosted windshields before your commute. Morning low near $tempStr with ${city.humidity}% humidity.",
                "Możliwe oszronione szyby przed wyjazdem. Poranne minimum ok. $tempStr przy wilgotności ${city.humidity}%.",
            )
        }

        val notif = NotificationCompat.Builder(context, CHANNEL_FROST)
            .setSmallIcon(R.drawable.ic_notif_ice)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setContentIntent(createLaunchPendingIntent(context, 2301))
            .build()

        try {
            NotificationManagerCompat.from(context).notify(3950, notif)
            sp.edit().putString(KEY_LAST_FROST_ALERT_DATE, todayKey).apply()
        } catch (_: SecurityException) {
            // Permission revoked concurrently
        }
    }

    /**
     * Evening heads-up (18:00–22:30, once per evening) when tomorrow morning's forecast indicates
     * freezing temperatures or frosty windshields so the driver can plan extra defrost/scraping time.
     */
    fun evaluateEveningFrostHeadsUp(
        context: Context,
        city: WeatherCityData,
        units: UnitSystem,
    ) {
        if (!canPostNotifications(context)) return
        ensureChannels(context)

        val cal = Calendar.getInstance()
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val inEveningWindow = (hour in 18..21) || (hour == 22 && minute <= 30)
        if (!inEveningWindow) return

        val todayKey = "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.DAY_OF_YEAR)}"
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (sp.getString(KEY_LAST_EVENING_FROST_DATE, null) == todayKey) return

        val tomorrow = city.daily.getOrNull(1) ?: city.daily.firstOrNull() ?: return
        val morningSlot = tomorrow.dayTempSlots?.firstOrNull { it.hourLabel == "06:00" }?.tempC
        val overnightLow = listOfNotNull(morningSlot, tomorrow.lowC, city.lowC).minOrNull() ?: return
        val dampAir = city.humidity >= 80 || tomorrow.rainChance >= 35 || (city.tempC - city.dewPointC) <= 2

        val likelyFrost = overnightLow <= 0 || (overnightLow <= 2 && dampAir)
        if (!likelyFrost) return

        val tempStr = WeatherFormatters.formatTemp(overnightLow, units)
        val title = AppStrings.tr(
            "Frosted Windshields Tomorrow · $tempStr (${city.name})",
            "Jutro rano możliwe zamarznięte szyby · $tempStr (${city.name})",
        )
        val body = AppStrings.tr(
            "Overnight low near $tempStr. Plan 5 extra minutes tomorrow morning for windshield scraping or defrosting.",
            "W nocy i o świcie ok. $tempStr. Zaplanuj 5 min wcześniej jutro rano na skrobanie lub odmrożenie szyb.",
        )

        val notif = NotificationCompat.Builder(context, CHANNEL_FROST)
            .setSmallIcon(R.drawable.ic_notif_ice)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setContentIntent(createLaunchPendingIntent(context, 2302))
            .build()

        try {
            NotificationManagerCompat.from(context).notify(3951, notif)
            sp.edit().putString(KEY_LAST_EVENING_FROST_DATE, todayKey).apply()
        } catch (_: SecurityException) {
            // Permission revoked concurrently
        }
    }
}

class WeatherAlertWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        return try {
            MockWeatherRepository.init(ctx, refresh = false)
            val updated = MockWeatherRepository.refreshActiveCitySync(ctx)
            AutoWeatherWidgetProvider.updateAllWidgets(ctx)
            if (updated == null) {
                return retryOrWaitForNextRun()
            } else {
                val units = MockWeatherRepository.units.value
                if (MockWeatherRepository.backgroundAlertsEnabled.value) {
                    WeatherAlertNotifier.evaluateAndNotify(
                        context = ctx,
                        city = updated,
                        units = units,
                    )
                }
                if (MockWeatherRepository.morningFrostAlertEnabled.value) {
                    WeatherAlertNotifier.evaluateMorningFrostAlert(
                        context = ctx,
                        city = updated,
                        units = units,
                        preferredHour = MockWeatherRepository.morningFrostAlertHour.value,
                    )
                    WeatherAlertNotifier.evaluateEveningFrostHeadsUp(
                        context = ctx,
                        city = updated,
                        units = units,
                    )
                }
            }
            Result.success()
        } catch (_: Throwable) {
            retryOrWaitForNextRun()
        }
    }

    /** Retries a failed fetch a few times with backoff, then leaves it to the next periodic run. */
    private fun retryOrWaitForNextRun(): Result =
        if (runAttemptCount < MAX_RETRIES) Result.retry() else Result.success()

    private companion object {
        const val MAX_RETRIES = 3
    }
}
