package com.nikarmo.autoweather.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import com.nikarmo.autoweather.MainActivity
import com.nikarmo.autoweather.R
import com.nikarmo.autoweather.data.AppStrings
import com.nikarmo.autoweather.data.MockWeatherRepository
import com.nikarmo.autoweather.data.UnitSystem
import com.nikarmo.autoweather.data.WeatherCityData
import com.nikarmo.autoweather.data.WeatherFormatters
import com.nikarmo.autoweather.data.hasLiveData
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Samsung One UI-styled 4x4 Home Screen Forecast Widget for Auto Weather.
 * Shows current weather & road/rain alert at top, 5-hour strip with day/night icons
 * and rain probabilities in the middle, and a 5-day forecast list at the bottom.
 * Automatically adapts visible daily rows when resized between 4x3 and 4x5.
 */
class AutoWeatherForecastWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_REFRESH_FORECAST_WIDGET =
            "com.nikarmo.autoweather.action.REFRESH_FORECAST_WIDGET"

        private val HOURLY_SLOT_IDS = intArrayOf(
            R.id.hourly_slot_0,
            R.id.hourly_slot_1,
            R.id.hourly_slot_2,
            R.id.hourly_slot_3,
            R.id.hourly_slot_4,
        )
        private val HOURLY_TIME_IDS = intArrayOf(
            R.id.hourly_time_0,
            R.id.hourly_time_1,
            R.id.hourly_time_2,
            R.id.hourly_time_3,
            R.id.hourly_time_4,
        )
        private val HOURLY_ICON_IDS = intArrayOf(
            R.id.hourly_icon_0,
            R.id.hourly_icon_1,
            R.id.hourly_icon_2,
            R.id.hourly_icon_3,
            R.id.hourly_icon_4,
        )
        private val HOURLY_RAIN_IDS = intArrayOf(
            R.id.hourly_rain_0,
            R.id.hourly_rain_1,
            R.id.hourly_rain_2,
            R.id.hourly_rain_3,
            R.id.hourly_rain_4,
        )
        private val HOURLY_TEMP_IDS = intArrayOf(
            R.id.hourly_temp_0,
            R.id.hourly_temp_1,
            R.id.hourly_temp_2,
            R.id.hourly_temp_3,
            R.id.hourly_temp_4,
        )

        private val DAILY_ROW_IDS = intArrayOf(
            R.id.daily_row_0,
            R.id.daily_row_1,
            R.id.daily_row_2,
            R.id.daily_row_3,
            R.id.daily_row_4,
        )
        private val DAILY_DAY_IDS = intArrayOf(
            R.id.daily_day_0,
            R.id.daily_day_1,
            R.id.daily_day_2,
            R.id.daily_day_3,
            R.id.daily_day_4,
        )
        private val DAILY_ICON_IDS = intArrayOf(
            R.id.daily_icon_0,
            R.id.daily_icon_1,
            R.id.daily_icon_2,
            R.id.daily_icon_3,
            R.id.daily_icon_4,
        )
        private val DAILY_COND_IDS = intArrayOf(
            R.id.daily_cond_0,
            R.id.daily_cond_1,
            R.id.daily_cond_2,
            R.id.daily_cond_3,
            R.id.daily_cond_4,
        )
        private val DAILY_RAIN_IDS = intArrayOf(
            R.id.daily_rain_0,
            R.id.daily_rain_1,
            R.id.daily_rain_2,
            R.id.daily_rain_3,
            R.id.daily_rain_4,
        )
        private val DAILY_LOW_IDS = intArrayOf(
            R.id.daily_low_0,
            R.id.daily_low_1,
            R.id.daily_low_2,
            R.id.daily_low_3,
            R.id.daily_low_4,
        )
        private val DAILY_HIGH_IDS = intArrayOf(
            R.id.daily_high_0,
            R.id.daily_high_1,
            R.id.daily_high_2,
            R.id.daily_high_3,
            R.id.daily_high_4,
        )

        fun updateAllForecastWidgets(context: Context) {
            try {
                val appCtx = context.applicationContext
                val mgr = AppWidgetManager.getInstance(appCtx)
                val ids = mgr.getAppWidgetIds(
                    ComponentName(appCtx, AutoWeatherForecastWidgetProvider::class.java)
                )
                if (ids.isEmpty()) return
                val city = MockWeatherRepository.selectedCity.value
                val units = MockWeatherRepository.units.value
                for (id in ids) {
                    val options = mgr.getAppWidgetOptions(id)
                    val views = AutoWeatherWidgetProvider.buildForHeights(options) { h ->
                        buildRemoteViews(appCtx, city, units, h)
                    }
                    mgr.updateAppWidget(id, views)
                }
            } catch (_: Throwable) {
                // Keep widget updates resilient across launcher restarts
            }
        }

        private fun parseClockMinutes(raw: String): Int? {
            val trimmed = raw.trim()
            val parts = trimmed.split(":")
            if (parts.size < 2) return null
            val h = parts[0].toIntOrNull() ?: return null
            val m = parts[1].take(2).toIntOrNull() ?: 0
            if (h !in 0..23 || m !in 0..59) return null
            return h * 60 + m
        }

        private fun isHourlySlotDay(slotTime: String, slotIndex: Int, city: WeatherCityData): Boolean {
            if (slotIndex == 0 ||
                slotTime.equals("Now", ignoreCase = true) ||
                slotTime.equals("Teraz", ignoreCase = true)
            ) {
                return city.isDay
            }
            val slotMin = parseClockMinutes(slotTime) ?: return city.isDay
            val sunriseMin = parseClockMinutes(city.sunriseTime)
            val sunsetMin = parseClockMinutes(city.sunsetTime)
            if (sunriseMin != null && sunsetMin != null && sunsetMin > sunriseMin) {
                return slotMin in sunriseMin until sunsetMin
            }
            return slotMin in (6 * 60) until (20 * 60)
        }

        /** Header and hourly strip take about 170 dp; a readable day row needs at least 20 dp. */
        private fun resolveMaxDailyRows(heightDp: Int): Int =
            if (heightDp <= 0) 5 else ((heightDp - 170) / 20).coerceIn(1, 5)

        private fun buildRemoteViews(
            context: Context,
            city: WeatherCityData,
            units: UnitSystem,
            heightDp: Int,
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_auto_weather_forecast)
            AutoWeatherWidgetProvider.applyWidgetBackgroundOpacity(views)

            // Header: City, updated time, condition + Hi/Lo, road/rain status, icon & hero temp
            val titlePrefix = if (city.isCurrentLocation) "GPS · " else ""
            views.setTextViewText(R.id.widget_forecast_city, "$titlePrefix${city.name}")

            val timeFmt = SimpleDateFormat("HH:mm", Locale.US)
            val stampMs = if (city.lastUpdatedMs > 0L) city.lastUpdatedMs else System.currentTimeMillis()
            views.setTextViewText(R.id.widget_forecast_updated, timeFmt.format(Date(stampMs)))

            val condLabel = AppStrings.conditionLabel(city.condition, city.conditionLabel)
            val hiLoText = "${WeatherFormatters.formatTempShort(city.highC, units)}/" +
                WeatherFormatters.formatTempShort(city.lowC, units)
            views.setTextViewText(R.id.widget_forecast_subtitle, "$condLabel · $hiLoText")

            val (roadRainText, roadColor) = AutoWeatherWidgetProvider.resolveRoadRainStatus(context, city, units)
            views.setTextViewText(R.id.widget_forecast_road, roadRainText)
            views.setTextColor(R.id.widget_forecast_road, roadColor)

            views.setImageViewResource(
                R.id.widget_forecast_icon,
                AutoWeatherWidgetProvider.iconResForCondition(city.condition, city.isDay),
            )
            views.setTextViewText(
                R.id.widget_forecast_temp,
                WeatherFormatters.formatTempShort(city.tempC, units),
            )

            // Hourly forecast strip (5 upcoming slots)
            views.setViewVisibility(R.id.widget_forecast_hourly_section, View.VISIBLE)
            val hourlySlots = city.hourly.take(HOURLY_SLOT_IDS.size)
            for (i in HOURLY_SLOT_IDS.indices) {
                if (i < hourlySlots.size) {
                    val slot = hourlySlots[i]
                    val slotIsDay = isHourlySlotDay(slot.time, i, city)
                    views.setViewVisibility(HOURLY_SLOT_IDS[i], View.VISIBLE)
                    views.setTextViewText(
                        HOURLY_TIME_IDS[i],
                        AppStrings.localizeHourLabel(slot.time),
                    )
                    views.setImageViewResource(
                        HOURLY_ICON_IDS[i],
                        AutoWeatherWidgetProvider.iconResForCondition(slot.condition, slotIsDay),
                    )
                    val rainLabel = if (slot.rainChance >= 15) "${slot.rainChance}%" else " "
                    views.setTextViewText(HOURLY_RAIN_IDS[i], rainLabel)
                    views.setTextViewText(
                        HOURLY_TEMP_IDS[i],
                        WeatherFormatters.formatTempShort(slot.tempC, units),
                    )
                } else {
                    views.setViewVisibility(HOURLY_SLOT_IDS[i], View.INVISIBLE)
                }
            }

            // Multi-day forecast rows (up to 5 days, adapts to widget height)
            val maxDailyRows = resolveMaxDailyRows(heightDp)
            val dailyItems = city.daily.take(maxDailyRows)
            for (i in DAILY_ROW_IDS.indices) {
                if (i < dailyItems.size) {
                    val dayItem = dailyItems[i]
                    views.setViewVisibility(DAILY_ROW_IDS[i], View.VISIBLE)
                    views.setTextViewText(
                        DAILY_DAY_IDS[i],
                        AppStrings.localizeDayName(dayItem.day),
                    )
                    views.setImageViewResource(
                        DAILY_ICON_IDS[i],
                        AutoWeatherWidgetProvider.iconResForCondition(dayItem.condition, isDay = true),
                    )
                    views.setTextViewText(
                        DAILY_COND_IDS[i],
                        AppStrings.carConditionLabel(dayItem.condition, dayItem.conditionLabel),
                    )
                    val dayRainText = if (dayItem.rainChance >= 15) "${dayItem.rainChance}%" else ""
                    views.setTextViewText(DAILY_RAIN_IDS[i], dayRainText)
                    views.setTextViewText(
                        DAILY_LOW_IDS[i],
                        WeatherFormatters.formatTempShort(dayItem.lowC, units),
                    )
                    views.setTextViewText(
                        DAILY_HIGH_IDS[i],
                        WeatherFormatters.formatTempShort(dayItem.highC, units),
                    )
                } else {
                    views.setViewVisibility(DAILY_ROW_IDS[i], View.GONE)
                }
            }

            // Tap header -> open MainActivity on Now tab
            val nowIntent = Intent(context, MainActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
                putExtra(MainActivity.EXTRA_INITIAL_TAB, "NOW")
            }
            val nowPi = PendingIntent.getActivity(
                context,
                1201,
                nowIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_forecast_header, nowPi)

            // Tap hourly or 5-day forecast -> open MainActivity directly on Forecast tab
            val forecastIntent = Intent(context, MainActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
                putExtra(MainActivity.EXTRA_INITIAL_TAB, "FORECAST")
            }
            val forecastPi = PendingIntent.getActivity(
                context,
                1202,
                forecastIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_forecast_hourly_section, forecastPi)
            views.setOnClickPendingIntent(R.id.widget_forecast_daily_section, forecastPi)

            // Tap refresh icon -> refresh live weather across all widgets
            val refreshIntent = Intent(context, AutoWeatherForecastWidgetProvider::class.java).apply {
                action = ACTION_REFRESH_FORECAST_WIDGET
            }
            val refreshPi = PendingIntent.getBroadcast(
                context,
                1203,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_forecast_refresh_btn, refreshPi)

            if (!city.hasLiveData) {
                // Placeholder numbers must not look like a forecast
                views.setTextViewText(R.id.widget_forecast_temp, "—")
                views.setImageViewResource(R.id.widget_forecast_icon, R.drawable.ic_weather_cloudy)
                views.setTextViewText(R.id.widget_forecast_road, AppStrings.tr("No forecast yet", "Brak prognozy"))
                views.setTextViewText(R.id.widget_forecast_subtitle, "")
                views.setTextViewText(R.id.widget_forecast_updated, "")
                views.setViewVisibility(R.id.widget_forecast_hourly_section, View.INVISIBLE)
                DAILY_ROW_IDS.forEach { views.setViewVisibility(it, View.GONE) }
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

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        try {
            val appCtx = context.applicationContext
            MockWeatherRepository.init(appCtx)
            val city = MockWeatherRepository.selectedCity.value
            val units = MockWeatherRepository.units.value
            val views = AutoWeatherWidgetProvider.buildForHeights(newOptions) { h ->
                buildRemoteViews(appCtx, city, units, h)
            }
            appWidgetManager.updateAppWidget(appWidgetId, views)
        } catch (_: Throwable) {
            // Ignore resize update failure
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH_FORECAST_WIDGET) {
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
