package com.oneui.autoweather.car

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarColor
import androidx.car.app.model.CarIcon
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.Pane
import androidx.car.app.model.PaneTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.core.graphics.drawable.IconCompat
import com.oneui.autoweather.R
import com.oneui.autoweather.data.MockWeatherRepository
import com.oneui.autoweather.data.UnitSystem
import com.oneui.autoweather.data.WeatherCondition
import com.oneui.autoweather.data.WeatherFormatters

class WeatherDashboardScreen(carContext: CarContext) : Screen(carContext) {

    override fun onGetTemplate(): Template {
        return try {
            buildDashboardTemplate()
        } catch (e: Exception) {
            MessageTemplate.Builder(
                "Weather screen error: ${e.message ?: e::class.java.simpleName}"
            )
                .setTitle("One UI Weather")
                .setHeaderAction(Action.APP_ICON)
                .build()
        }
    }

    private fun buildDashboardTemplate(): Template {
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
            } / L ${WeatherFormatters.formatTempShort(city.lowC, units)} · ${city.routeCorridor}"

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

        // Pane.Builder.setImage requires Car App API level 4+
        if (carContext.carAppApiLevel >= 4) {
            val largeIcon = CarIcon.Builder(
                IconCompat.createWithResource(carContext, weatherIconRes)
            ).build()
            paneBuilder.setImage(largeIcon)
        }

        val unitLabel = if (units == UnitSystem.METRIC) "°C" else "°F"

        // Android Auto ActionStrip allows at most 1 titled action; additional actions must be icon-only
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
