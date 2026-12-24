package com.nikarmo.autoweather.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import android.widget.RemoteViews
import com.nikarmo.autoweather.MainActivity
import com.nikarmo.autoweather.R
import com.nikarmo.autoweather.data.AirQualityInfo
import com.nikarmo.autoweather.data.AppStrings
import com.nikarmo.autoweather.data.MockWeatherRepository
import com.nikarmo.autoweather.data.UnitSystem
import com.nikarmo.autoweather.data.WeatherCityData
import com.nikarmo.autoweather.data.WeatherCondition
import com.nikarmo.autoweather.data.WeatherFormatters
import com.nikarmo.autoweather.data.hasLiveData
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Samsung One UI-styled 4x2 Home Screen Widget for Auto Weather.
 * Displays live temperature, day/night sky icon, road & wiper status, 60-min rain summary,
 * and air quality (GIOŚ / Open-Meteo), with one-tap refresh and deep link to the app.
 */
class AutoWeatherWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_REFRESH_WIDGET = "com.nikarmo.autoweather.action.REFRESH_WIDGET"

        fun updateAllWidgets(context: Context) {
            try {
                val appCtx = context.applicationContext
                val mgr = AppWidgetManager.getInstance(appCtx)
                val ids = mgr.getAppWidgetIds(
                    ComponentName(appCtx, AutoWeatherWidgetProvider::class.java)
                )
                if (ids.isNotEmpty()) {
                    val city = MockWeatherRepository.selectedCity.value
                    val units = MockWeatherRepository.units.value
                    val views = buildRemoteViews(appCtx, city, units)
                    for (id in ids) {
                        mgr.updateAppWidget(id, views)
                    }
                }
                AutoWeatherCompactWidgetProvider.updateAllCompactWidgets(appCtx)
                AutoWeatherForecastWidgetProvider.updateAllForecastWidgets(appCtx)
                AutoWeatherSquareWidgetProvider.updateAllSquareWidgets(appCtx)
            } catch (_: Throwable) {
                // Keep widget updates resilient across launcher restarts
            }
        }

        internal fun isSystemDark(context: Context): Boolean {
            val uiMode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            return uiMode == Configuration.UI_MODE_NIGHT_YES
        }

        internal fun resolveRoadRainStatus(context: Context, city: WeatherCityData): Pair<String, Int> {
            val isDark = isSystemDark(context)
            val topImgw = city.imgwWarnings.maxByOrNull { it.level }
            val text = if (topImgw != null) {
                "IMGW ${topImgw.level}° · ${topImgw.event} · ${AppStrings.roadCondition(city.roadCondition)}"
            } else {
                val roadLabel = AppStrings.tr("Road", "Droga")
                val rainHeadline = AppStrings.localizeRainHeadline(city.rainSummaryHeadline)
                "$roadLabel: ${AppStrings.roadCondition(city.roadCondition)} · $rainHeadline"
            }
            val color = if (isDark) {
                when {
                    topImgw != null && topImgw.level >= 3 -> Color.parseColor("#F87171")
                    topImgw != null -> Color.parseColor("#FBBF24")
                    city.roadCondition == "Icy" || city.roadCondition == "Snowy" -> Color.parseColor("#93C5FD")
                    city.roadCondition == "Standing Water" || city.roadCondition == "Wet" -> Color.parseColor("#38BDF8")
                    else -> Color.parseColor("#FDE68A")
                }
            } else {
                when {
                    topImgw != null && topImgw.level >= 3 -> Color.parseColor("#DC2626")
                    topImgw != null -> Color.parseColor("#D97706")
                    city.roadCondition == "Icy" || city.roadCondition == "Snowy" -> Color.parseColor("#1D4ED8")
                    city.roadCondition == "Standing Water" || city.roadCondition == "Wet" -> Color.parseColor("#0284C7")
                    else -> Color.parseColor("#B45309")
                }
            }
            return text to color
        }

        internal fun nextSunEventLabel(city: WeatherCityData): String {
            return if (city.isDay && city.sunsetTime.isNotEmpty()) {
                "${AppStrings.tr("Sunset", "Zachód")} ${city.sunsetTime}"
            } else if (!city.isDay && city.sunriseTime.isNotEmpty()) {
                "${AppStrings.tr("Sunrise", "Wschód")} ${city.sunriseTime}"
            } else if (city.sunsetTime.isNotEmpty()) {
                "${AppStrings.tr("Sunset", "Zachód")} ${city.sunsetTime}"
            } else {
                ""
            }
        }

        internal fun compactPressureTrend(city: WeatherCityData): String {
            val arrow = when (city.pressureTrend) {
                "Rising" -> "↗"
                "Falling" -> "↘"
                else -> "→"
            }
            return "${city.pressureHpa} hPa $arrow"
        }

        internal fun applyWidgetBackgroundOpacity(views: RemoteViews) {
            val pct = MockWeatherRepository.widgetOpacityPercent.value.coerceIn(25, 100)
            val alpha255 = ((pct / 100.0) * 255.0).toInt().coerceIn(55, 255)
            views.setInt(R.id.widget_bg_layer, "setImageAlpha", alpha255)
        }

        internal fun applyImgwBadge(views: RemoteViews, city: WeatherCityData) {
            val topImgw = city.imgwWarnings.maxByOrNull { it.level }
            if (topImgw != null) {
                views.setTextViewText(R.id.widget_imgw_badge, "IMGW ${topImgw.level}°")
                views.setViewVisibility(R.id.widget_imgw_badge, View.VISIBLE)
            } else {
                views.setViewVisibility(R.id.widget_imgw_badge, View.GONE)
            }
        }

        private fun buildRemoteViews(
            context: Context,
            city: WeatherCityData,
            units: UnitSystem,
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_auto_weather)
            applyWidgetBackgroundOpacity(views)
            applyImgwBadge(views, city)

            // City + cleaned region + barometric pressure with trend
            val titlePrefix = if (city.isCurrentLocation) "GPS · " else ""
            views.setTextViewText(R.id.widget_city, "$titlePrefix${city.name}")
            val cleanedRegion = AppStrings.cleanRegionName(city.region)
            val pressureText = compactPressureTrend(city)
            val subHeader = if (cleanedRegion.isNotBlank()) {
                "$cleanedRegion · $pressureText"
            } else {
                pressureText
            }
            views.setTextViewText(R.id.widget_region, subHeader)
            views.setViewVisibility(R.id.widget_region, View.VISIBLE)

            // Hero temp, condition, feels-like / hi-lo + next sunrise or sunset
            views.setTextViewText(
                R.id.widget_temp,
                WeatherFormatters.formatTempShort(city.tempC, units),
            )
            views.setTextViewText(
                R.id.widget_condition,
                AppStrings.conditionLabel(city.condition, city.conditionLabel),
            )
            val feelsText = AppStrings.tr("Feels", "Odczuw.")
            val sunPart = nextSunEventLabel(city).let { if (it.isNotEmpty()) " · $it" else "" }
            val hiLo = "$feelsText ${WeatherFormatters.formatTempShort(city.feelsLikeC, units)} · " +
                "${WeatherFormatters.formatTempShort(city.highC, units)}/${WeatherFormatters.formatTempShort(city.lowC, units)}$sunPart"
            views.setTextViewText(R.id.widget_hi_lo, hiLo)

            // Day / Night weather icon
            views.setImageViewResource(
                R.id.widget_weather_icon,
                iconResForCondition(city.condition, city.isDay),
            )

            // 60-minute rain segmented bar strip
            renderRainStripBitmap(context, city)?.let { bmp ->
                views.setImageViewBitmap(R.id.widget_rain_strip, bmp)
                views.setViewVisibility(R.id.widget_rain_strip, View.VISIBLE)
            } ?: views.setViewVisibility(R.id.widget_rain_strip, View.GONE)

            // Road + 60-min rain headline (or IMGW warning priority)
            val (roadRainText, roadColor) = resolveRoadRainStatus(context, city)
            views.setTextViewText(R.id.widget_road_rain, roadRainText)
            views.setTextColor(R.id.widget_road_rain, roadColor)

            // Quick driver status pill (Storm/Hail -> Morning Frost -> Smog Recirculate -> Car Wash Window)
            val (pillText, pillColor) = resolveQuickDriverPill(context, city, units)
            if (pillText.isNotEmpty()) {
                views.setTextViewText(R.id.widget_driver_pill, pillText)
                views.setTextColor(R.id.widget_driver_pill, pillColor)
                views.setViewVisibility(R.id.widget_driver_pill, View.VISIBLE)
            } else {
                views.setViewVisibility(R.id.widget_driver_pill, View.GONE)
            }

            // Air Quality + updated time
            val aq = city.airQuality
            val timeFmt = SimpleDateFormat("HH:mm", Locale.US)
            val stampMs = if (city.lastUpdatedMs > 0L) city.lastUpdatedMs else System.currentTimeMillis()
            views.setTextViewText(R.id.widget_updated, timeFmt.format(Date(stampMs)))
            if (aq != null) {
                val aqLabel = if (AppStrings.isPolish) aq.labelPl else aq.labelEn
                val aqPrefix = AppStrings.tr("Air", "Powietrze")
                val pmPart = aq.pm25?.let { String.format(Locale.US, " · PM2.5 %.0f", it) } ?: ""
                val srcPart = if (aq.source == "GIOŚ") " · GIOŚ" else ""
                views.setTextViewText(R.id.widget_aq_text, "$aqPrefix: $aqLabel$srcPart$pmPart")
                views.setInt(R.id.widget_aq_dot, "setColorFilter", aqDotColor(aq))
                views.setViewVisibility(R.id.widget_aq_dot, View.VISIBLE)
            } else {
                val windshield = AppStrings.windshieldRisk(city.tempC, city.dewPointC, city.humidity)
                val glassStatus = if (windshield != null) windshield.first else AppStrings.tr("Clear glass", "Szyby czyste")
                views.setTextViewText(
                    R.id.widget_aq_text,
                    "$glassStatus · ${WeatherFormatters.formatSpeed(city.windKmh, units)}",
                )
                views.setViewVisibility(R.id.widget_aq_dot, View.GONE)
            }

            // Tap widget card -> launch MainActivity (safe with dynamic launcher activity-aliases)
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val launchPi = PendingIntent.getActivity(
                context,
                1001,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_root, launchPi)

            // Tap refresh icon -> broadcast ACTION_REFRESH_WIDGET
            val refreshIntent = Intent(context, AutoWeatherWidgetProvider::class.java).apply {
                action = ACTION_REFRESH_WIDGET
            }
            val refreshPi = PendingIntent.getBroadcast(
                context,
                1002,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_refresh_btn, refreshPi)

            if (!city.hasLiveData) {
                // Placeholder numbers must not look like a forecast
                views.setTextViewText(R.id.widget_temp, "—")
                views.setImageViewResource(R.id.widget_weather_icon, R.drawable.ic_weather_cloudy)
                views.setTextViewText(R.id.widget_road_rain, AppStrings.tr("No forecast yet", "Brak prognozy"))
                views.setTextViewText(R.id.widget_region, AppStrings.cleanRegionName(city.region))
                views.setTextViewText(R.id.widget_condition, "")
                views.setTextViewText(R.id.widget_hi_lo, "")
                views.setTextViewText(R.id.widget_updated, "")
                views.setTextViewText(R.id.widget_aq_text, "")
                views.setViewVisibility(R.id.widget_aq_dot, View.GONE)
                views.setViewVisibility(R.id.widget_rain_strip, View.GONE)
                views.setViewVisibility(R.id.widget_driver_pill, View.GONE)
            }

            return views
        }

        internal fun iconResForCondition(condition: WeatherCondition, isDay: Boolean): Int {
            return when (condition) {
                WeatherCondition.CLEAR -> if (isDay) R.drawable.ic_weather_sun else R.drawable.ic_weather_moon
                WeatherCondition.PARTLY_CLOUDY -> if (isDay) R.drawable.ic_weather_partly_cloudy else R.drawable.ic_weather_partly_cloudy_night
                WeatherCondition.CLOUDY -> R.drawable.ic_weather_cloudy
                WeatherCondition.DRIZZLE, WeatherCondition.RAIN, WeatherCondition.HEAVY_RAIN -> R.drawable.ic_weather_rain
                WeatherCondition.THUNDERSTORM -> R.drawable.ic_weather_storm
                WeatherCondition.SNOW -> R.drawable.ic_weather_snow
                WeatherCondition.SLEET -> R.drawable.ic_weather_sleet
                WeatherCondition.FOG -> R.drawable.ic_weather_fog
            }
        }

        private fun aqDotColor(aq: AirQualityInfo): Int {
            return when (aq.level) {
                0 -> Color.parseColor("#22C55E")
                1 -> Color.parseColor("#84CC16")
                2 -> Color.parseColor("#FACC15")
                3 -> Color.parseColor("#F97316")
                4 -> Color.parseColor("#EF4444")
                else -> Color.parseColor("#A855F7")
            }
        }

        private fun renderRainStripBitmap(context: Context, city: WeatherCityData): Bitmap? {
            return try {
                val points = city.nowcast60m.take(12)
                val count = if (points.isNotEmpty()) points.size else 12
                val width = 360
                val height = 22
                val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bmp)
                val isDark = isSystemDark(context)
                val dryColor = if (isDark) Color.parseColor("#2A3446") else Color.parseColor("#CBD5E1")
                val lightRainColor = Color.parseColor("#38BDF8")
                val modRainColor = Color.parseColor("#2563EB")
                val heavyRainColor = Color.parseColor("#F59E0B")
                val gap = 6f
                val barW = ((width - gap * (count - 1)) / count).coerceAtLeast(8f)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG)
                val maxRate = maxOf(6.0, points.maxOfOrNull { it.mmPerHour } ?: 6.0)

                for (i in 0 until count) {
                    val mm = points.getOrNull(i)?.mmPerHour ?: 0.0
                    paint.color = when {
                        mm >= 5.0 -> heavyRainColor
                        mm >= 1.5 -> modRainColor
                        mm >= 0.08 -> lightRainColor
                        else -> dryColor
                    }
                    val frac = if (mm < 0.08) {
                        0.32f
                    } else {
                        ((mm / maxRate).toFloat()).coerceIn(0.45f, 1f)
                    }
                    val bh = height * frac
                    val x = i * (barW + gap)
                    val top = height - bh
                    canvas.drawRoundRect(RectF(x, top, x + barW, height.toFloat()), 4f, 4f, paint)
                }
                bmp
            } catch (_: Throwable) {
                null
            }
        }

        private fun resolveQuickDriverPill(
            context: Context,
            city: WeatherCityData,
            units: UnitSystem,
        ): Pair<String, Int> {
            val isDark = isSystemDark(context)
            val storm = AppStrings.computeStormHailAdvice(city)
            if (storm != null) {
                val label = if (storm.level >= 2) {
                    AppStrings.tr("Hail risk", "Ryzyko gradu")
                } else {
                    AppStrings.tr("Storm alert", "Alert burzowy")
                }
                val col = if (storm.level >= 2) {
                    Color.parseColor(if (isDark) "#FCA5A5" else "#DC2626")
                } else {
                    Color.parseColor(if (isDark) "#FCD34D" else "#D97706")
                }
                return label to col
            }

            val frost = AppStrings.computeMorningFrostAdvice(city, units)
            if (frost.highRisk) {
                val col = Color.parseColor(if (isDark) "#93C5FD" else "#1D4ED8")
                return AppStrings.tr("Frost / scrape", "Skrobanie szyb") to col
            }

            if (AppStrings.isSmogRecirculationRecommended(city.airQuality)) {
                val col = Color.parseColor(if (isDark) "#FCD34D" else "#B45309")
                return AppStrings.tr("Recirculate", "Obieg zamk.") to col
            }

            val wash = AppStrings.computeCarWashWindow(city.daily)
            return if (wash.qualityLevel >= 2) {
                AppStrings.tr("Wash OK", "Myjnia OK") to Color.parseColor(if (isDark) "#34D399" else "#059669")
            } else {
                AppStrings.tr("Wait to wash", "Poczekaj z myjnią") to Color.parseColor(if (isDark) "#CBD5E1" else "#475569")
            }
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val appCtx = context.applicationContext
        MockWeatherRepository.init(appCtx, refresh = false)
        updateAllWidgets(appCtx)

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                MockWeatherRepository.refreshActiveCitySync(appCtx)
                updateAllWidgets(appCtx)
            } catch (_: Throwable) {
                // Keep cached widget state on offline failure
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH_WIDGET) {
            val appCtx = context.applicationContext
            MockWeatherRepository.init(appCtx, refresh = false)
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    MockWeatherRepository.refreshActiveCitySync(appCtx)
                    updateAllWidgets(appCtx)
                } catch (_: Throwable) {
                    // Ignore transient network errors
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}
