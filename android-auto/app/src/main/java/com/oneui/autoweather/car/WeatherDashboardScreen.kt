package com.oneui.autoweather.car

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.annotations.ExperimentalCarApi
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarColor
import androidx.car.app.model.CarIcon
import androidx.car.app.model.Header
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.Pane
import androidx.car.app.model.PaneTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.MapWithContentTemplate
import androidx.core.graphics.drawable.IconCompat
import com.oneui.autoweather.R
import com.oneui.autoweather.data.CarCanvasMode
import com.oneui.autoweather.data.MockWeatherRepository
import com.oneui.autoweather.data.UnitSystem
import com.oneui.autoweather.data.WeatherCondition
import com.oneui.autoweather.data.WeatherFormatters

@OptIn(ExperimentalCarApi::class)
class WeatherDashboardScreen(carContext: CarContext) : Screen(carContext) {

    override fun onGetTemplate(): Template {
        return try {
            if (carContext.carAppApiLevel >= 7) {
                buildOneUiMapDashboardTemplate()
            } else {
                buildFallbackPaneTemplate()
            }
        } catch (_: Exception) {
            try {
                buildFallbackPaneTemplate()
            } catch (fallbackError: Exception) {
                MessageTemplate.Builder(
                    "Weather screen error: ${fallbackError.message ?: fallbackError::class.java.simpleName}"
                )
                    .setTitle("One UI Weather")
                    .setHeaderAction(Action.APP_ICON)
                    .build()
            }
        }
    }

    /**
     * Car API Level 7+ (modern Android Auto):
     * Displays the full custom Samsung One UI Weather & Rain Radar Surface Canvas alongside
     * a compact One UI control pane.
     */
    private fun buildOneUiMapDashboardTemplate(): Template {
        val city = MockWeatherRepository.selectedCity.value
        val units = MockWeatherRepository.units.value
        val mode = MockWeatherRepository.canvasMode.value

        val tempSummary = "${WeatherFormatters.formatTemp(city.tempC, units)} · ${city.conditionLabel}"
        val modeToggleLabel =
            if (mode == CarCanvasMode.ONE_UI_DASHBOARD) "Live Radar" else "One UI View"

        val pane = Pane.Builder()
            .addRow(
                Row.Builder()
                    .setTitle(tempSummary)
                    .addText(city.rainSummaryHeadline)
                    .build()
            )
            .addRow(
                Row.Builder()
                    .setTitle("Road ${city.roadCondition}")
                    .addText("Wipers ${city.wiperRecommendation} · ${city.routeCorridor}")
                    .build()
            )
            .addAction(
                Action.Builder()
                    .setTitle(modeToggleLabel)
                    .setBackgroundColor(CarColor.BLUE)
                    .setOnClickListener {
                        MockWeatherRepository.toggleCanvasMode()
                        invalidate()
                    }
                    .build()
            )
            .addAction(
                Action.Builder()
                    .setTitle("7-Day")
                    .setOnClickListener {
                        screenManager.push(ForecastScreen(carContext))
                    }
                    .build()
            )
            .build()

        val header = Header.Builder()
            .setStartHeaderAction(Action.APP_ICON)
            .setTitle(city.name)
            .build()

        val contentTemplate = PaneTemplate.Builder(pane)
            .setHeader(header)
            .build()

        val unitLabel = if (units == UnitSystem.METRIC) "°C" else "°F"

        // ActionStrip on MapWithContentTemplate: 1 icon-only + 1 text action (strictly compliant)
        val actionStrip = ActionStrip.Builder()
            .addAction(
                Action.Builder()
                    .setIcon(
                        CarIcon.Builder(
                            IconCompat.createWithResource(carContext, R.drawable.ic_city)
                        ).build()
                    )
                    .setOnClickListener {
                        screenManager.push(LocationsScreen(carContext))
                    }
                    .build()
            )
            .addAction(
                Action.Builder()
                    .setTitle(unitLabel)
                    .setOnClickListener {
                        MockWeatherRepository.toggleUnits()
                        invalidate()
                    }
                    .build()
            )
            .build()

        return MapWithContentTemplate.Builder()
            .setContentTemplate(contentTemplate)
            .setActionStrip(actionStrip)
            .build()
    }

    /**
     * Fallback for older Car API Levels (< 7): crisp native PaneTemplate.
     */
    private fun buildFallbackPaneTemplate(): Template {
        val city = MockWeatherRepository.selectedCity.value
        val units = MockWeatherRepository.units.value

        val weatherIconRes = when (city.condition) {
            WeatherCondition.THUNDERSTORM -> R.drawable.ic_weather_storm
            WeatherCondition.CLEAR, WeatherCondition.PARTLY_CLOUDY -> R.drawable.ic_weather_sun
            else -> R.drawable.ic_weather_rain
        }

        val tempSummary = "${WeatherFormatters.formatTemp(city.tempC, units)} · ${city.conditionLabel}"
        val rangeSummary =
            "Feels ${WeatherFormatters.formatTempShort(city.feelsLikeC, units)} · H ${
                WeatherFormatters.formatTempShort(city.highC, units)
            } / L ${WeatherFormatters.formatTempShort(city.lowC, units)}"

        val drivingMetrics =
            "Road ${city.roadCondition} · Wipers ${city.wiperRecommendation} · Vis ${
                WeatherFormatters.formatDistance(city.visibilityKm, units)
            } · Wind ${WeatherFormatters.formatSpeed(city.windKmh, units)} ${city.windDirection}"

        val paneBuilder = Pane.Builder()
            .addRow(
                Row.Builder()
                    .setTitle(tempSummary)
                    .addText(rangeSummary)
                    .build()
            )
            .addRow(
                Row.Builder()
                    .setTitle(city.rainSummaryHeadline)
                    .addText(city.rainSummarySubtext)
                    .build()
            )
            .addRow(
                Row.Builder()
                    .setTitle("Driving Conditions")
                    .addText(drivingMetrics)
                    .build()
            )
            .addAction(
                Action.Builder()
                    .setTitle("60-Min Rain")
                    .setBackgroundColor(CarColor.BLUE)
                    .setOnClickListener {
                        screenManager.push(RainNowcastScreen(carContext))
                    }
                    .build()
            )
            .addAction(
                Action.Builder()
                    .setTitle("7-Day Outlook")
                    .setOnClickListener {
                        screenManager.push(ForecastScreen(carContext))
                    }
                    .build()
            )

        if (carContext.carAppApiLevel >= 4) {
            val largeIcon = CarIcon.Builder(
                IconCompat.createWithResource(carContext, weatherIconRes)
            ).build()
            paneBuilder.setImage(largeIcon)
        }

        val unitLabel = if (units == UnitSystem.METRIC) "°C" else "°F"

        val actionStrip = ActionStrip.Builder()
            .addAction(
                Action.Builder()
                    .setIcon(
                        CarIcon.Builder(
                            IconCompat.createWithResource(carContext, R.drawable.ic_city)
                        ).build()
                    )
                    .setOnClickListener {
                        screenManager.push(LocationsScreen(carContext))
                    }
                    .build()
            )
            .addAction(
                Action.Builder()
                    .setTitle(unitLabel)
                    .setOnClickListener {
                        MockWeatherRepository.toggleUnits()
                        invalidate()
                    }
                    .build()
            )
            .build()

        return PaneTemplate.Builder(paneBuilder.build())
            .setTitle("${city.name} · Weather")
            .setHeaderAction(Action.APP_ICON)
            .setActionStrip(actionStrip)
            .build()
    }
}
