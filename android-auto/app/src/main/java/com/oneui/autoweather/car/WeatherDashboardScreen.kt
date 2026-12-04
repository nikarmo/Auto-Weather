package com.oneui.autoweather.car

import android.os.Handler
import android.os.Looper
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
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.oneui.autoweather.R
import com.oneui.autoweather.data.AppStrings
import com.oneui.autoweather.data.CarCanvasMode
import com.oneui.autoweather.data.MockWeatherRepository
import com.oneui.autoweather.data.UnitSystem
import com.oneui.autoweather.data.WeatherCondition
import com.oneui.autoweather.data.WeatherFormatters

class WeatherDashboardScreen(carContext: CarContext) : Screen(carContext) {

    private enum class ActionStripGroup {
        ONE_UI,
        DAY_RAIN,
        DAY_TEMP,
        SECONDARY,
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val iconCache = mutableMapOf<Int, CarIcon>()
    private var lastRenderedGroup: ActionStripGroup? = null
    private var lastInvalidateMs: Long = 0L
    private var isInPanMode: Boolean = false

    private val pendingInvalidateRunnable = Runnable {
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            lastInvalidateMs = System.currentTimeMillis()
            try {
                invalidate()
            } catch (_: Throwable) {
                // Ignore transient Car Host binder failures during rapid tab changes
            }
        }
    }

    private val repoModeListener: () -> Unit = {
        val nextGroup = stripGroupFor(MockWeatherRepository.canvasMode.value)
        if (nextGroup != lastRenderedGroup) {
            requestSafeInvalidate()
        }
    }

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                MockWeatherRepository.addChangeListener(repoModeListener)
            }

            override fun onStop(owner: LifecycleOwner) {
                MockWeatherRepository.removeChangeListener(repoModeListener)
            }

            override fun onDestroy(owner: LifecycleOwner) {
                MockWeatherRepository.removeChangeListener(repoModeListener)
                mainHandler.removeCallbacksAndMessages(null)
            }
        })
    }

    private fun stripGroupFor(mode: CarCanvasMode): ActionStripGroup = when (mode) {
        CarCanvasMode.ONE_UI_DASHBOARD -> ActionStripGroup.ONE_UI
        CarCanvasMode.DAY_RAIN -> ActionStripGroup.DAY_RAIN
        CarCanvasMode.DAY_TEMP -> ActionStripGroup.DAY_TEMP
        CarCanvasMode.RAIN_OUTLOOK, CarCanvasMode.RAIN_RADAR -> ActionStripGroup.SECONDARY
    }

    /**
     * Switches canvas mode immediately on the Surface and only invalidates the Car Host template
     * when the ActionStrip buttons actually change, coalescing rapid taps to prevent HostException crashes.
     */
    private fun switchCanvasMode(nextMode: CarCanvasMode) {
        MockWeatherRepository.setCanvasMode(nextMode)
        val nextGroup = stripGroupFor(nextMode)
        if (nextGroup != lastRenderedGroup) {
            requestSafeInvalidate()
        }
    }

    private fun requestSafeInvalidate() {
        mainHandler.removeCallbacks(pendingInvalidateRunnable)
        val elapsed = System.currentTimeMillis() - lastInvalidateMs
        val delayMs = if (elapsed >= 160L) 0L else (160L - elapsed)
        if (delayMs == 0L) {
            mainHandler.post(pendingInvalidateRunnable)
        } else {
            mainHandler.postDelayed(pendingInvalidateRunnable, delayMs)
        }
    }

    private fun openLocationsSafely() {
        try {
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) &&
                screenManager.top !is LocationsScreen
            ) {
                screenManager.push(LocationsScreen(carContext))
            }
        } catch (_: Throwable) {
            // Prevent crash on double-tap or host transition
        }
    }

    override fun onGetTemplate(): Template {
        return try {
            buildFullScreenOneUiTemplate()
        } catch (_: Throwable) {
            try {
                buildFallbackPaneTemplate()
            } catch (fallbackError: Throwable) {
                MessageTemplate.Builder(
                    AppStrings.tr(
                        "Weather screen error: ${fallbackError.message ?: fallbackError::class.java.simpleName}",
                        "Błąd ekranu pogody: ${fallbackError.message ?: fallbackError::class.java.simpleName}",
                    )
                )
                    .setTitle(AppStrings.tr("Auto Weather", "Pogoda Auto"))
                    .setHeaderAction(Action.APP_ICON)
                    .build()
            }
        }
    }

    private fun tintedIcon(resId: Int, tint: CarColor = CarColor.DEFAULT): CarIcon {
        val key = if (tint == CarColor.DEFAULT) resId else (resId * 31 + 17)
        return iconCache.getOrPut(key) {
            CarIcon.Builder(IconCompat.createWithResource(carContext, resId))
                .setTint(tint)
                .build()
        }
    }

    private fun applyPersistentFlagIfSupported(builder: Action.Builder): Action.Builder {
        if (carContext.carAppApiLevel >= 5) {
            builder.setFlags(Action.FLAG_IS_PERSISTENT)
        }
        return builder
    }

    /**
     * Full-Screen NavigationTemplate supporting both touchscreens and non-touchscreen
     * rotary knob / D-pad / touchpad controllers:
     * - Top ActionStrip stays persistent (API 5+) for quick mode & day switching
     * - Side MapActionStrip (API 2+) provides Action.PAN + stable Prev/Next/Places buttons
     *   whose slots never change when cycling views, so rotary focus never drops.
     */
    private fun buildFullScreenOneUiTemplate(): Template {
        val mode = MockWeatherRepository.canvasMode.value
        lastRenderedGroup = stripGroupFor(mode)

        // NavigationTemplate ActionStrip allows up to 4 actions with at most 1 titled button
        val actionStrip = when (mode) {
            CarCanvasMode.DAY_RAIN -> ActionStrip.Builder()
                .addAction(
                    applyPersistentFlagIfSupported(
                        Action.Builder()
                            .setTitle(AppStrings.tr("Forecast", "Prognoza"))
                            .setOnClickListener { switchCanvasMode(CarCanvasMode.ONE_UI_DASHBOARD) }
                    ).build()
                )
                .addAction(
                    applyPersistentFlagIfSupported(
                        Action.Builder()
                            .setIcon(tintedIcon(R.drawable.ic_chevron_left))
                            .setOnClickListener { MockWeatherRepository.previousDay() }
                    ).build()
                )
                .addAction(
                    applyPersistentFlagIfSupported(
                        Action.Builder()
                            .setIcon(tintedIcon(R.drawable.ic_chevron_right))
                            .setOnClickListener { MockWeatherRepository.nextDay() }
                    ).build()
                )
                .addAction(
                    applyPersistentFlagIfSupported(
                        Action.Builder()
                            .setIcon(tintedIcon(R.drawable.ic_units))
                            .setOnClickListener { switchCanvasMode(CarCanvasMode.DAY_TEMP) }
                    ).build()
                )
                .build()

            CarCanvasMode.DAY_TEMP -> ActionStrip.Builder()
                .addAction(
                    applyPersistentFlagIfSupported(
                        Action.Builder()
                            .setTitle(AppStrings.tr("Forecast", "Prognoza"))
                            .setOnClickListener { switchCanvasMode(CarCanvasMode.ONE_UI_DASHBOARD) }
                    ).build()
                )
                .addAction(
                    applyPersistentFlagIfSupported(
                        Action.Builder()
                            .setIcon(tintedIcon(R.drawable.ic_chevron_left))
                            .setOnClickListener { MockWeatherRepository.previousDay() }
                    ).build()
                )
                .addAction(
                    applyPersistentFlagIfSupported(
                        Action.Builder()
                            .setIcon(tintedIcon(R.drawable.ic_chevron_right))
                            .setOnClickListener { MockWeatherRepository.nextDay() }
                    ).build()
                )
                .addAction(
                    applyPersistentFlagIfSupported(
                        Action.Builder()
                            .setIcon(tintedIcon(R.drawable.ic_rain_drop))
                            .setOnClickListener { switchCanvasMode(CarCanvasMode.DAY_RAIN) }
                    ).build()
                )
                .build()

            CarCanvasMode.ONE_UI_DASHBOARD -> ActionStrip.Builder()
                .addAction(
                    applyPersistentFlagIfSupported(
                        Action.Builder()
                            .setTitle("Radar")
                            .setOnClickListener { switchCanvasMode(CarCanvasMode.RAIN_RADAR) }
                    ).build()
                )
                .addAction(
                    applyPersistentFlagIfSupported(
                        Action.Builder()
                            .setIcon(tintedIcon(R.drawable.ic_rain_drop))
                            .setOnClickListener { switchCanvasMode(CarCanvasMode.DAY_RAIN) }
                    ).build()
                )
                .addAction(
                    applyPersistentFlagIfSupported(
                        Action.Builder()
                            .setIcon(tintedIcon(R.drawable.ic_calendar))
                            .setOnClickListener { switchCanvasMode(CarCanvasMode.RAIN_OUTLOOK) }
                    ).build()
                )
                .addAction(
                    applyPersistentFlagIfSupported(
                        Action.Builder()
                            .setIcon(tintedIcon(R.drawable.ic_city))
                            .setOnClickListener { openLocationsSafely() }
                    ).build()
                )
                .build()

            CarCanvasMode.RAIN_OUTLOOK, CarCanvasMode.RAIN_RADAR -> ActionStrip.Builder()
                .addAction(
                    applyPersistentFlagIfSupported(
                        Action.Builder()
                            .setTitle(AppStrings.tr("Forecast", "Prognoza"))
                            .setOnClickListener { switchCanvasMode(CarCanvasMode.ONE_UI_DASHBOARD) }
                    ).build()
                )
                .addAction(
                    applyPersistentFlagIfSupported(
                        Action.Builder()
                            .setIcon(tintedIcon(R.drawable.ic_rain_drop))
                            .setOnClickListener { switchCanvasMode(CarCanvasMode.DAY_RAIN) }
                    ).build()
                )
                .addAction(
                    applyPersistentFlagIfSupported(
                        Action.Builder()
                            .setIcon(tintedIcon(R.drawable.ic_units))
                            .setOnClickListener { switchCanvasMode(CarCanvasMode.DAY_TEMP) }
                    ).build()
                )
                .addAction(
                    applyPersistentFlagIfSupported(
                        Action.Builder()
                            .setIcon(tintedIcon(R.drawable.ic_city))
                            .setOnClickListener { openLocationsSafely() }
                    ).build()
                )
                .build()
        }

        val builder = NavigationTemplate.Builder()
            .setActionStrip(actionStrip)

        // Rotary / D-Pad / Non-Touchscreen MapActionStrip (Car API Level 2+)
        if (carContext.carAppApiLevel >= 2) {
            val panIcon = tintedIcon(
                R.drawable.ic_pan_steer,
                if (isInPanMode) CarColor.BLUE else CarColor.DEFAULT,
            )
            val mapActionStrip = ActionStrip.Builder()
                .addAction(
                    Action.Builder(Action.PAN)
                        .setIcon(panIcon)
                        .build()
                )
                .addAction(
                    Action.Builder()
                        .setIcon(tintedIcon(R.drawable.ic_chevron_left))
                        .setOnClickListener { MockWeatherRepository.cycleCanvasMode(-1) }
                        .build()
                )
                .addAction(
                    Action.Builder()
                        .setIcon(tintedIcon(R.drawable.ic_chevron_right))
                        .setOnClickListener { MockWeatherRepository.cycleCanvasMode(+1) }
                        .build()
                )
                .addAction(
                    Action.Builder()
                        .setIcon(tintedIcon(R.drawable.ic_city))
                        .setOnClickListener { openLocationsSafely() }
                        .build()
                )
                .build()

            builder.setMapActionStrip(mapActionStrip)
            builder.setPanModeListener { panActive ->
                if (isInPanMode != panActive) {
                    isInPanMode = panActive
                    requestSafeInvalidate()
                }
            }
        }

        return builder.build()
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

        val tempSummary = "${WeatherFormatters.formatTemp(city.tempC, units)} · ${AppStrings.conditionLabel(city.condition, city.conditionLabel)}"
        val drivingMetrics =
            "${AppStrings.tr("Road", "Droga")} ${AppStrings.roadCondition(city.roadCondition)} · ${AppStrings.tr("Wipers", "Wycieraczki")} ${AppStrings.wiperSpeed(city.wiperRecommendation)} · ${AppStrings.tr("Vis", "Wid.")} ${
                WeatherFormatters.formatDistance(city.visibilityKm, units)
            } · ${AppStrings.tr("Wind", "Wiatr")} ${WeatherFormatters.formatSpeed(city.windKmh, units)} ${AppStrings.windDir(city.windDirection)}"

        val paneBuilder = Pane.Builder()
            .addRow(
                Row.Builder()
                    .setTitle(tempSummary)
                    .addText(AppStrings.localizeRainHeadline(city.rainSummaryHeadline))
                    .build()
            )
            .addRow(
                Row.Builder()
                    .setTitle(AppStrings.tr("Driving Conditions", "Warunki drogowe"))
                    .addText(drivingMetrics)
                    .build()
            )
            .addAction(
                Action.Builder()
                    .setTitle(AppStrings.tr("60-Min Rain", "Deszcz 60 min"))
                    .setBackgroundColor(CarColor.BLUE)
                    .setOnClickListener {
                        try {
                            if (screenManager.top !is RainNowcastScreen) {
                                screenManager.push(RainNowcastScreen(carContext))
                            }
                        } catch (_: Throwable) {}
                    }
                    .build()
            )
            .addAction(
                Action.Builder()
                    .setTitle(AppStrings.tr("7-Day", "7 dni"))
                    .setOnClickListener {
                        try {
                            if (screenManager.top !is ForecastScreen) {
                                screenManager.push(ForecastScreen(carContext))
                            }
                        } catch (_: Throwable) {}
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
                    .setIcon(tintedIcon(R.drawable.ic_city))
                    .setOnClickListener { openLocationsSafely() }
                    .build()
            )
            .addAction(
                Action.Builder()
                    .setTitle(unitLabel)
                    .setOnClickListener {
                        MockWeatherRepository.toggleUnits()
                        requestSafeInvalidate()
                    }
                    .build()
            )
            .build()

        return PaneTemplate.Builder(paneBuilder.build())
            .setTitle("${city.name} · ${AppStrings.tr("Weather", "Pogoda")}")
            .setHeaderAction(Action.APP_ICON)
            .setActionStrip(actionStrip)
            .build()
    }
}
