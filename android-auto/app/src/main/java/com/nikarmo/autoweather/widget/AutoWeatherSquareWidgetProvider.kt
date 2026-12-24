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
 * Compact 2x2 Cielo Dashboard & Home Screen Square Tile Widget for Auto Weather.
 * Designed for glanceable 2x2 widget slots (phone launchers & Android Auto Cielo widget dashboard)
 * with big icon + temperature, high/low summary, and road/rain or IMGW status pill.
 */
class AutoWeatherSquareWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_REFRESH_SQUARE_WIDGET =
            "com.nikarmo.autoweather.action.REFRESH_SQUARE_WIDGET"

        fun updateAllSquareWidgets(context: Context) {
            try {
                val appCtx = context.applicationContext
                val mgr = AppWidgetManager.getInstance(appCtx)
                val ids = mgr.getAppWidgetIds(
                    ComponentName(appCtx, AutoWeatherSquareWidgetProvider::class.java)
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
            val views = RemoteViews(context.packageName, R.layout.widget_auto_weather_square)
            AutoWeatherWidgetProvider.applyWidgetBackgroundOpacity(views)

            val titlePrefix = if (city.isCurrentLocation) "GPS · " else ""
            views.setTextViewText(R.id.widget_square_city, "$titlePrefix${city.name}")

            views.setImageViewResource(
                R.id.widget_square_icon,
                AutoWeatherWidgetProvider.iconResForCondition(city.condition, city.isDay),
            )
            views.setTextViewText(
                R.id.widget_square_temp,
                WeatherFormatters.formatTempShort(city.tempC, units),
            )

            val condShort = AppStrings.carConditionLabel(city.condition, city.conditionLabel)
            val hiLo = "${WeatherFormatters.formatTempShort(city.highC, units)}/" +
                WeatherFormatters.formatTempShort(city.lowC, units)
            views.setTextViewText(R.id.widget_square_cond, "$condShort · $hiLo")

            val (rawStatusText, statusColor) = AutoWeatherWidgetProvider.resolveRoadRainStatus(context, city, units)
            val topImgw = city.imgwWarnings.maxByOrNull { it.level }
            val hasActiveOrIncomingRain = AutoWeatherWidgetProvider.hasRain(city)
            val hint = AutoWeatherWidgetProvider.driverHint(context, city, units)
            val pillText = when {
                topImgw != null -> "IMGW ${topImgw.level}° · ${topImgw.event}"
                hasActiveOrIncomingRain -> AppStrings.localizeRainHeadline(city.rainSummaryHeadline)
                hint != null -> rawStatusText
                else -> {
                    val arrow = when (city.pressureTrend) {
                        "Rising" -> "↗"
                        "Falling" -> "↘"
                        else -> "→"
                    }
                    "${AppStrings.tr("Road", "Droga")}: ${AppStrings.roadCondition(city.roadCondition)} · ${city.pressureHpa}$arrow"
                }
            }
            views.setTextViewText(R.id.widget_square_status, if (pillText.isNotBlank()) pillText else rawStatusText)
            views.setTextColor(R.id.widget_square_status, statusColor)

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
                putExtra(MainActivity.EXTRA_INITIAL_TAB, "NOW")
            }
            val launchPi = PendingIntent.getActivity(
                context,
                1301,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_square_root, launchPi)

            val refreshIntent = Intent(context, AutoWeatherSquareWidgetProvider::class.java).apply {
                action = ACTION_REFRESH_SQUARE_WIDGET
            }
            val refreshPi = PendingIntent.getBroadcast(
                context,
                1302,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_square_refresh_btn, refreshPi)

            if (!city.hasLiveData) {
                // Placeholder numbers must not look like a forecast
                views.setTextViewText(R.id.widget_square_temp, "—")
                views.setImageViewResource(R.id.widget_square_icon, R.drawable.ic_weather_cloudy)
                views.setTextViewText(R.id.widget_square_status, AppStrings.tr("No forecast yet", "Brak prognozy"))
                views.setTextViewText(R.id.widget_square_cond, "")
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
        if (intent.action == ACTION_REFRESH_SQUARE_WIDGET) {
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
