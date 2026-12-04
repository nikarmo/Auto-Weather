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
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.core.graphics.drawable.IconCompat
import com.oneui.autoweather.R
import com.oneui.autoweather.data.CarCanvasMode
import com.oneui.autoweather.data.MockWeatherRepository
import com.oneui.autoweather.data.UnitSystem
import com.oneui.autoweather.data.WeatherCondition
import com.oneui.autoweather.data.WeatherFormatters

class WeatherDashboardScreen(carContext: CarContext) : Screen(carContext) {

    override fun onGetTemplate(): Template {
        return try {
            buildFullScreenOneUiTemplate()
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
     * Full-Screen NavigationTemplate (Free-Drive Mode):
     * No bulky default Android Auto side pane — 100% of the car display renders our
     * multi-tile Samsung One UI Weather & Radar Canvas, controlled by a sleek 4-button ActionStrip.
     */
    private fun buildFullScreenOneUiTemplate(): Template {
        val mode = MockWeatherRepository.canvasMode.value

        // NavigationTemplate ActionStrip allows up to 4 actions with at most 1 titled button (no custom background colors)
        val actionStrip = when (mode) {
            CarCanvasMode.DAY_RAIN -> ActionStrip.Builder()
                .addAction(
                    Action.Builder()
                        .setTitle("One UI")
                        .setOnClickListener {
                            MockWeatherRepository.setCanvasMode(CarCanvasMode.ONE_UI_DASHBOARD)
                            invalidate()
                        }
                        .build()
                )
                .addAction(
                    Action.Builder()
                        .setIcon(
                            CarIcon.Builder(
                                IconCompat.createWithResource(carContext, R.drawable.ic_chevron_left)
                            ).build()
                        )
                        .setOnClickListener {
                            MockWeatherRepository.previousDay()
                            invalidate()
                        }
                        .build()
                )
                .addAction(
                    Action.Builder()
                        .setIcon(
                            CarIcon.Builder(
                                IconCompat.createWithResource(carContext, R.drawable.ic_chevron_right)
                            ).build()
                        )
                        .setOnClickListener {
                            MockWeatherRepository.nextDay()
                            invalidate()
                        }
                        .build()
                )
                .addAction(
                    Action.Builder()
                        .setIcon(
                            CarIcon.Builder(
                                IconCompat.createWithResource(carContext, R.drawable.ic_units)
                            ).build()
                        )
                        .setOnClickListener {
                            MockWeatherRepository.setCanvasMode(CarCanvasMode.DAY_TEMP)
                            invalidate()
                        }
                        .build()
                )
                .build()

            CarCanvasMode.DAY_TEMP -> ActionStrip.Builder()
                .addAction(
                    Action.Builder()
                        .setTitle("One UI")
                        .setOnClickListener {
                            MockWeatherRepository.setCanvasMode(CarCanvasMode.ONE_UI_DASHBOARD)
                            invalidate()
                        }
                        .build()
                )
                .addAction(
                    Action.Builder()
                        .setIcon(
                            CarIcon.Builder(
                                IconCompat.createWithResource(carContext, R.drawable.ic_chevron_left)
                            ).build()
                        )
                        .setOnClickListener {
                            MockWeatherRepository.previousDay()
                            invalidate()
                        }
                        .build()
                )
                .addAction(
                    Action.Builder()
                        .setIcon(
                            CarIcon.Builder(
                                IconCompat.createWithResource(carContext, R.drawable.ic_chevron_right)
                            ).build()
                        )
                        .setOnClickListener {
                            MockWeatherRepository.nextDay()
                            invalidate()
                        }
                        .build()
                )
                .addAction(
                    Action.Builder()
                        .setIcon(
                            CarIcon.Builder(
                                IconCompat.createWithResource(carContext, R.drawable.ic_rain_drop)
                            ).build()
                        )
                        .setOnClickListener {
                            MockWeatherRepository.setCanvasMode(CarCanvasMode.DAY_RAIN)
                            invalidate()
                        }
                        .build()
                )
                .build()

            CarCanvasMode.ONE_UI_DASHBOARD -> ActionStrip.Builder()
                .addAction(
                    Action.Builder()
                        .setTitle("Radar")
                        .setOnClickListener {
                            MockWeatherRepository.setCanvasMode(CarCanvasMode.RAIN_RADAR)
                            invalidate()
                        }
                        .build()
                )
                .addAction(
                    Action.Builder()
                        .setIcon(
                            CarIcon.Builder(
                                IconCompat.createWithResource(carContext, R.drawable.ic_rain_drop)
                            ).build()
                        )
                        .setOnClickListener {
                            MockWeatherRepository.setCanvasMode(CarCanvasMode.DAY_RAIN)
                            invalidate()
                        }
                        .build()
                )
                .addAction(
                    Action.Builder()
                        .setIcon(
                            CarIcon.Builder(
                                IconCompat.createWithResource(carContext, R.drawable.ic_units)
                            ).build()
                        )
                        .setOnClickListener {
                            MockWeatherRepository.setCanvasMode(CarCanvasMode.DAY_TEMP)
                            invalidate()
                        }
                        .build()
                )
                .addAction(
                    Action.Builder()
                        .setIcon(
                            CarIcon.Builder(
                                IconCompat.createWithResource(carContext, R.drawable.ic_calendar)
                            ).build()
                        )
                        .setOnClickListener {
                            MockWeatherRepository.setCanvasMode(CarCanvasMode.RAIN_OUTLOOK)
                            invalidate()
                        }
                        .build()
                )
                .build()

            CarCanvasMode.RAIN_OUTLOOK, CarCanvasMode.RAIN_RADAR -> ActionStrip.Builder()
                .addAction(
                    Action.Builder()
                        .setTitle("One UI")
                        .setOnClickListener {
                            MockWeatherRepository.setCanvasMode(CarCanvasMode.ONE_UI_DASHBOARD)
                            invalidate()
                        }
                        .build()
                )
                .addAction(
                    Action.Builder()
                        .setIcon(
                            CarIcon.Builder(
                                IconCompat.createWithResource(carContext, R.drawable.ic_rain_drop)
                            ).build()
                        )
                        .setOnClickListener {
                            MockWeatherRepository.setCanvasMode(CarCanvasMode.DAY_RAIN)
                            invalidate()
                        }
                        .build()
                )
                .addAction(
                    Action.Builder()
                        .setIcon(
                            CarIcon.Builder(
                                IconCompat.createWithResource(carContext, R.drawable.ic_units)
                            ).build()
                        )
                        .setOnClickListener {
                            MockWeatherRepository.setCanvasMode(CarCanvasMode.DAY_TEMP)
                            invalidate()
                        }
                        .build()
                )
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
                .build()
        }

        return NavigationTemplate.Builder()
            .setActionStrip(actionStrip)
            .build()
    }

    /**
     * Emergency fallback if host restricts NavigationTemplate.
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
        val drivingMetrics =
            "Road ${city.roadCondition} · Wipers ${city.wiperRecommendation} · Vis ${
                WeatherFormatters.formatDistance(city.visibilityKm, units)
            } · Wind ${WeatherFormatters.formatSpeed(city.windKmh, units)} ${city.windDirection}"

        val paneBuilder = Pane.Builder()
            .addRow(
                Row.Builder()
                    .setTitle(tempSummary)
                    .addText(city.rainSummaryHeadline)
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
                    .setTitle("7-Day")
                    .setOnClickListener {
                        screenManager.push(ForecastScreen(carContext))
                    }
                    .build()
            )

        if (carContext.carAppApiLevel >= 4) {
            paneBuilder.setImage(
                CarIcon.Builder(
                    IconCompat.createWithResource(carContext, weatherIconRes)
                ).build()
            )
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
