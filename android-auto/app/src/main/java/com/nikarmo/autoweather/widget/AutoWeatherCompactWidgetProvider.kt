package com.nikarmo.autoweather.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.nikarmo.autoweather.MainActivity
import com.nikarmo.autoweather.R
import com.nikarmo.autoweather.data.AppStrings
import com.nikarmo.autoweather.data.MockWeatherRepository
import com.nikarmo.autoweather.data.UnitSystem
import com.nikarmo.autoweather.data.WeatherCityData
import com.nikarmo.autoweather.data.WeatherFormatters
import com.nikarmo.autoweather.data.hasLiveData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Minimalist Samsung One UI-styled 4x1 Home Screen Widget for Auto Weather.
 * Adapts automatically to system Light/Dark One UI theme and shows icon, temperature,
 * city/condition, and road/rain or IMGW status in a compact single-row strip.
 */
class AutoWeatherCompactWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_REFRESH_COMPACT_WIDGET =
            "com.nikarmo.autoweather.action.REFRESH_COMPACT_WIDGET"

        fun updateAllCompactWidgets(context: Context) {
            try {
                val appCtx = context.applicationContext
                val mgr = AppWidgetManager.getInstance(appCtx)
                val ids = mgr.getAppWidgetIds(
                    ComponentName(appCtx, AutoWeatherCompactWidgetProvider::class.java)
                )
                if (ids.isEmpty()) return
                val city = MockWeatherRepository.selectedCity.value
                val units = MockWeatherRepository.units.value
                val views = buildRemoteViews(appCtx, city, units)
                for (id in ids) {
                    mgr.updateAppWidget(id, views)
                }
            } catch (_: Throwable) {
                // Keep widget updates resilient across launcher restarts
            }
        }

        private fun buildRemoteViews(
            context: Context,
            city: WeatherCityData,
            units: UnitSystem,
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_auto_weather_compact)
            AutoWeatherWidgetProvider.applyWidgetBackgroundOpacity(views)
            AutoWeatherWidgetProvider.applyImgwBadge(views, city)

            views.setImageViewResource(
                R.id.widget_compact_icon,
                AutoWeatherWidgetProvider.iconResForCondition(city.condition, city.isDay),
            )
            views.setTextViewText(
                R.id.widget_compact_temp,
                WeatherFormatters.formatTempShort(city.tempC, units),
            )

            val titlePrefix = if (city.isCurrentLocation) "GPS · " else ""
            val condShort = AppStrings.conditionLabel(city.condition, city.conditionLabel)
            views.setTextViewText(
                R.id.widget_compact_city,
                "$titlePrefix${city.name} · $condShort",
            )

            val (rawStatusText, statusColor) = AutoWeatherWidgetProvider.resolveRoadRainStatus(context, city)
            val hasImgw = city.imgwWarnings.isNotEmpty()
            val hasActiveOrIncomingRain = city.rainRateMmH >= 0.2 ||
                city.nowcast60m.any { it.mmPerHour >= 0.3 }
            val sunEvent = AutoWeatherWidgetProvider.nextSunEventLabel(city)
            val statusText = if (!hasImgw && !hasActiveOrIncomingRain && sunEvent.isNotEmpty()) {
                val roadLabel = AppStrings.tr("Road", "Droga")
                val pressureArrow = when (city.pressureTrend) {
                    "Rising" -> "↗"
                    "Falling" -> "↘"
                    else -> "→"
                }
                "$roadLabel: ${AppStrings.roadCondition(city.roadCondition)} · $sunEvent · ${city.pressureHpa}$pressureArrow"
            } else {
                rawStatusText
            }
            views.setTextViewText(R.id.widget_compact_status, statusText)
            views.setTextColor(R.id.widget_compact_status, statusColor)

            // Tap card -> launch MainActivity
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val launchPi = PendingIntent.getActivity(
                context,
                1101,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_compact_root, launchPi)

            // Tap refresh icon -> refresh both widgets
            val refreshIntent = Intent(context, AutoWeatherCompactWidgetProvider::class.java).apply {
                action = ACTION_REFRESH_COMPACT_WIDGET
            }
            val refreshPi = PendingIntent.getBroadcast(
                context,
                1102,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_compact_refresh_btn, refreshPi)

            if (!city.hasLiveData) {
                // Placeholder numbers must not look like a forecast
                views.setTextViewText(R.id.widget_compact_temp, "—")
                views.setImageViewResource(R.id.widget_compact_icon, R.drawable.ic_weather_cloudy)
                views.setTextViewText(R.id.widget_compact_status, AppStrings.tr("No forecast yet", "Brak prognozy"))
                views.setTextViewText(R.id.widget_compact_city, "$titlePrefix${city.name}")
            }

            return views
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val appCtx = context.applicationContext
        MockWeatherRepository.init(appCtx, refresh = false)
        AutoWeatherWidgetProvider.updateAllWidgets(appCtx)

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                MockWeatherRepository.refreshActiveCitySync(appCtx)
                AutoWeatherWidgetProvider.updateAllWidgets(appCtx)
            } catch (_: Throwable) {
                // Keep cached widget state on offline failure
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH_COMPACT_WIDGET) {
            val appCtx = context.applicationContext
            MockWeatherRepository.init(appCtx, refresh = false)
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    MockWeatherRepository.refreshActiveCitySync(appCtx)
                    AutoWeatherWidgetProvider.updateAllWidgets(appCtx)
                } catch (_: Throwable) {
                    // Ignore transient network errors
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}
