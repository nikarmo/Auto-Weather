package com.nikarmo.autoweather.car

import android.os.Handler
import android.os.Looper
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarColor
import androidx.car.app.model.CarIcon
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.Pane
import androidx.car.app.model.PaneTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.MapWithContentTemplate
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.nikarmo.autoweather.R
import com.nikarmo.autoweather.data.AppStrings
import com.nikarmo.autoweather.data.CarCanvasMode
import com.nikarmo.autoweather.data.GeminiVoiceBriefingManager
import com.nikarmo.autoweather.data.LocationHelper
import com.nikarmo.autoweather.data.MockWeatherRepository
import com.nikarmo.autoweather.data.UnitSystem
import com.nikarmo.autoweather.data.WeatherCondition
import com.nikarmo.autoweather.data.WeatherFormatters
import com.nikarmo.autoweather.data.hasLiveData
import com.nikarmo.autoweather.data.isFreshForAlerts

class WeatherDashboardScreen(
    carContext: CarContext,
    private val besideNavigation: Boolean = false,
) : Screen(carContext) {

    private enum class ActionStripGroup {
        ONE_UI,
        HIGHWAY_HUD,
        DAY_RAIN,
        DAY_TEMP,
        RAIN_OUTLOOK,
        RAIN_RADAR,
    }

    companion object {
        private const val AUTO_HIDE_CONTROLS_MS = 4_000L
        private const val HOST_WAKE_COOLDOWN_MS = 1_800L
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val iconCache = mutableMapOf<Int, CarIcon>()
    private var lastRenderedGroup: ActionStripGroup? = null
    private var lastRenderedVoiceActive: Boolean = false
    private var lastRenderedMapStripVisible: Boolean = false
    private var showMapActionStrip: Boolean = false
    private var isPanModeActive: Boolean = false
    private var lastAutoHideMs: Long = 0L
    private var lastInvalidateMs: Long = 0L
    private var hasReturnedNavigationTemplate: Boolean = false
    private var lastAlertSignature: String = ""
    private var lastBesideRows: List<Pair<String, String>> = emptyList()
    private var pendingClearAlertRunnable: Runnable? = null

    private val pendingInvalidateRunnable = Runnable {
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) &&
            runCatching { screenManager.top === this }.getOrDefault(false)
        ) {
            lastInvalidateMs = System.currentTimeMillis()
            try {
                invalidate()
            } catch (_: Throwable) {
                // Ignore transient Car Host binder failures during rapid tab changes
            }
        }
    }

    private val autoHideControlsRunnable = Runnable {
        if (!isPanModeActive && !GeminiVoiceBriefingManager.isActive() && showMapActionStrip) {
            showMapActionStrip = false
            val now = System.currentTimeMillis()
            lastAutoHideMs = now
            MockWeatherRepository.lastMapStripHiddenMs = now
            requestSafeInvalidate()
        }
    }

    private val repoModeListener: () -> Unit = {
        mainHandler.post {
            if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return@post
            val nextGroup = stripGroupFor(MockWeatherRepository.canvasMode.value)
            val changed = when {
                !besideNavigation -> nextGroup != lastRenderedGroup
                tilesBesidePanel -> false // The tiles redraw themselves
                else -> currentBesideRows() != lastBesideRows
            }
            if (changed) {
                requestSafeInvalidate()
            }
            evaluateInDriveAlertIfStarted()
        }
    }

    private fun evaluateInDriveAlertIfStarted() {
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
        if (MockWeatherRepository.isLocating.value) return
        val city = MockWeatherRepository.selectedCity.value
        if (MockWeatherRepository.forceGpsOnStart.value &&
            !city.isCurrentLocation &&
            LocationHelper.hasLocationPermission(carContext)
        ) {
            return
        }
        val units = MockWeatherRepository.units.value
        // Freshness is part of the signature so live data equal to an old snapshot is still evaluated
        val sig = "${city.isFreshForAlerts(System.currentTimeMillis())}|${city.id}|${city.dataSourceLabel}|${city.tempC}|${city.roadCondition}|${city.windGustKmh}|${city.imgwWarnings.size}|${city.rainRateMmH}|${city.capeJkg}|${city.pressureHpa}|${city.pressureDelta3h}|${city.humidity}"
        if (sig == lastAlertSignature) return
        lastAlertSignature = sig

        val alert = MockWeatherRepository.evaluateInDriveSafetyAlert(city, units) ?: return
        MockWeatherRepository.postInDriveAlert(alert)
        runCatching {
            CarToast.makeText(carContext, alert.title, CarToast.LENGTH_LONG).show()
        }
        if (MockWeatherRepository.inDriveVoiceAlertsEnabled.value) {
            GeminiVoiceBriefingManager.speakShortAlert(carContext, alert.spokenText)
        }
        val prevClear = pendingClearAlertRunnable
        if (prevClear != null) {
            mainHandler.removeCallbacks(prevClear)
        }
        val clearTask = Runnable {
            MockWeatherRepository.clearInDriveAlert(alert.id)
        }
        pendingClearAlertRunnable = clearTask
        mainHandler.postDelayed(clearTask, 12_200L)
    }

    private val voiceStateListener: (GeminiVoiceBriefingManager.BriefingState) -> Unit = { state ->
        mainHandler.post {
            val nextActive = state != GeminiVoiceBriefingManager.BriefingState.IDLE
            if (nextActive) {
                mainHandler.removeCallbacks(autoHideControlsRunnable)
                showMapActionStrip = true
            } else {
                scheduleControlsAutoHide()
            }
            if (nextActive != lastRenderedVoiceActive || showMapActionStrip != lastRenderedMapStripVisible) {
                requestSafeInvalidate()
            }
        }
    }

    private val carInteractionListener: (Boolean) -> Unit = { fromHostWake ->
        mainHandler.post {
            registerUserActivity(fromHostWake = fromHostWake)
        }
    }

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                MockWeatherRepository.addChangeListener(repoModeListener)
                MockWeatherRepository.addCarInteractionListener(carInteractionListener)
                MockWeatherRepository.startDrivingAutoGps(carContext)
                GeminiVoiceBriefingManager.addStateListener(voiceStateListener)
                if (showMapActionStrip || isPanModeActive || GeminiVoiceBriefingManager.isActive()) {
                    scheduleControlsAutoHide()
                }
            }

            override fun onStop(owner: LifecycleOwner) {
                MockWeatherRepository.stopDrivingAutoGps(carContext)
                MockWeatherRepository.removeChangeListener(repoModeListener)
                MockWeatherRepository.removeCarInteractionListener(carInteractionListener)
                GeminiVoiceBriefingManager.removeStateListener(voiceStateListener)
                mainHandler.removeCallbacks(autoHideControlsRunnable)
            }

            override fun onDestroy(owner: LifecycleOwner) {
                MockWeatherRepository.stopDrivingAutoGps(carContext)
                MockWeatherRepository.removeChangeListener(repoModeListener)
                MockWeatherRepository.removeCarInteractionListener(carInteractionListener)
                GeminiVoiceBriefingManager.removeStateListener(voiceStateListener)
                GeminiVoiceBriefingManager.stop()
                mainHandler.removeCallbacksAndMessages(null)
            }
        })
    }

    private fun scheduleControlsAutoHide() {
        mainHandler.removeCallbacks(autoHideControlsRunnable)
        if (!isPanModeActive && !GeminiVoiceBriefingManager.isActive()) {
            mainHandler.postDelayed(autoHideControlsRunnable, AUTO_HIDE_CONTROLS_MS)
        }
    }

    private fun registerUserActivity(fromHostWake: Boolean = false) {
        if (besideNavigation) return // No auto-hiding controls there
        if (fromHostWake && (System.currentTimeMillis() - lastAutoHideMs) < HOST_WAKE_COOLDOWN_MS) {
            return
        }
        val wasHidden = !showMapActionStrip
        showMapActionStrip = true
        scheduleControlsAutoHide()
        if (wasHidden && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            requestSafeInvalidate()
        }
    }

    private fun toggleVoiceBriefingSafely() {
        val city = MockWeatherRepository.selectedCity.value
        val units = MockWeatherRepository.units.value
        val geminiKey = MockWeatherRepository.getEffectiveGeminiApiKey()
        GeminiVoiceBriefingManager.toggleBriefing(
            context = carContext,
            city = city,
            units = units,
            geminiApiKey = geminiKey,
        ) { toastMessage ->
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                runCatching {
                    CarToast.makeText(carContext, toastMessage, CarToast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun stripGroupFor(mode: CarCanvasMode): ActionStripGroup = when (mode) {
        CarCanvasMode.ONE_UI_DASHBOARD -> ActionStripGroup.ONE_UI
        CarCanvasMode.HIGHWAY_HUD -> ActionStripGroup.HIGHWAY_HUD
        CarCanvasMode.DAY_RAIN -> ActionStripGroup.DAY_RAIN
        CarCanvasMode.DAY_TEMP -> ActionStripGroup.DAY_TEMP
        CarCanvasMode.RAIN_OUTLOOK -> ActionStripGroup.RAIN_OUTLOOK
        CarCanvasMode.RAIN_RADAR -> ActionStripGroup.RAIN_RADAR
    }

    /**
     * Switches canvas mode immediately on the Surface and only invalidates the Car Host template
     * when the ActionStrip buttons actually change, coalescing rapid taps to prevent HostException crashes.
     */
    private fun switchCanvasMode(nextMode: CarCanvasMode) {
        try {
            MockWeatherRepository.setCanvasMode(nextMode)
            // repoModeListener schedules a single coalesced main-thread invalidate if the ActionStrip changed
        } catch (_: Throwable) {
            // Keep screen stable on transient state errors
        }
    }

    private fun requestSafeInvalidate() {
        mainHandler.removeCallbacks(pendingInvalidateRunnable)
        val elapsed = System.currentTimeMillis() - lastInvalidateMs
        val delayMs = if (elapsed >= 360L) 0L else (360L - elapsed)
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

    private fun buildMinimalNavigationTemplate(): Template {
        val actionStrip = ActionStrip.Builder()
            .addAction(
                Action.Builder()
                    .setIcon(tintedIcon(R.drawable.ic_controls))
                    .setOnClickListener(safeClick { /* restores controls */ })
                    .build()
            )
            .build()
        return NavigationTemplate.Builder()
            .setActionStrip(actionStrip)
            .build()
    }

    private val tilesBesidePanel get() = carContext.carAppApiLevel >= 7

    private fun currentBesideRows() =
        besideNavigationRows(MockWeatherRepository.selectedCity.value, MockWeatherRepository.units.value)

    /** Dashboard tiles with a panel beside them, or a panel alone on cars without that layout. */
    private fun buildBesideNavigationTemplate(): Template {
        MockWeatherRepository.isMapActionStripVisible = false
        val voiceActive = GeminiVoiceBriefingManager.isActive()
        lastRenderedVoiceActive = voiceActive
        val speakerIcon = tintedIcon(if (voiceActive) R.drawable.ic_speaker_stop else R.drawable.ic_speaker)
        return if (tilesBesidePanel) buildAudioPanel(voiceActive, speakerIcon) else buildSummaryPanel(speakerIcon)
    }

    /**
     * Android Auto requires a panel beside the tiles, so it is only a button that reads the forecast.
     * OneUiCarSurfaceRenderer.areaUnderPanel counts on one row with two lines.
     */
    private fun buildAudioPanel(voiceActive: Boolean, speakerIcon: CarIcon): Template {
        val button = Row.Builder()
            .setImage(speakerIcon, Row.IMAGE_TYPE_ICON)
            .setTitle(AppStrings.tr("Read forecast", "Czytaj prognozę"))
            .addText(if (voiceActive) AppStrings.tr("Tap to stop", "Zatrzymaj") else AppStrings.tr("Tap to listen", "Posłuchaj"))
            .setOnClickListener(safeClick { toggleVoiceBriefingSafely() })
            .build()
        return MapWithContentTemplate.Builder()
            .setContentTemplate(ListTemplate.Builder().setSingleList(ItemList.Builder().addItem(button).build()).build())
            .build()
    }

    private fun buildSummaryPanel(speakerIcon: CarIcon): Template {
        val rows = currentBesideRows()
        lastBesideRows = rows
        val limit = runCatching {
            carContext.getCarService(ConstraintManager::class.java)
                .getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_PANE)
        }.getOrDefault(rows.size)
        val pane = Pane.Builder()
        for ((title, text) in rows.take(limit.coerceAtLeast(1))) {
            pane.addRow(Row.Builder().setTitle(title).addText(text).build())
        }
        return PaneTemplate.Builder(pane.build())
            .applyHeaderCompat(
                carContext = carContext,
                title = AppStrings.tr("Weather", "Pogoda"),
                startAction = Action.APP_ICON,
                endActions = listOf(
                    Action.Builder()
                        .setIcon(speakerIcon)
                        .setOnClickListener(safeClick { toggleVoiceBriefingSafely() })
                        .build(),
                    Action.Builder()
                        .setIcon(tintedIcon(R.drawable.ic_city))
                        .setOnClickListener(safeClick { openLocationsSafely() })
                        .build(),
                ),
            )
            .build()
    }

    override fun onGetTemplate(): Template {
        if (besideNavigation) return buildBesideNavigationTemplate()
        return try {
            val tpl = buildFullScreenOneUiTemplate(includeMapActionStrip = true)
            hasReturnedNavigationTemplate = true
            tpl
        } catch (_: Throwable) {
            // Stay on NavigationTemplate without MapActionStrip before switching template types,
            // preventing Android Auto template-refresh type mismatch / 5-step HostExceptions.
            try {
                val tpl = buildFullScreenOneUiTemplate(includeMapActionStrip = false)
                hasReturnedNavigationTemplate = true
                tpl
            } catch (_: Throwable) {
                if (hasReturnedNavigationTemplate) {
                    // Never change template class on an active NavigationTemplate screen;
                    // doing so throws a fatal HostException during view switches.
                    return buildMinimalNavigationTemplate()
                }
                try {
                    buildFallbackPaneTemplate()
                } catch (fallbackError: Throwable) {
                    MessageTemplate.Builder(
                        AppStrings.tr(
                            "Weather screen error: ${fallbackError.message ?: fallbackError::class.java.simpleName}",
                            "Błąd ekranu pogody: ${fallbackError.message ?: fallbackError::class.java.simpleName}",
                        )
                    )
                        .applyHeaderCompat(
                            carContext = carContext,
                            title = "Auto Weather",
                            startAction = Action.APP_ICON,
                        )
                        .build()
                }
            }
        }
    }

    private val activeHighwayIcon: CarIcon by lazy {
        CarIcon.Builder(IconCompat.createWithResource(carContext, R.drawable.ic_highway_hud))
            .setTint(CarColor.BLUE)
            .build()
    }

    private fun tintedIcon(resId: Int): CarIcon {
        return iconCache.getOrPut(resId) {
            CarIcon.Builder(IconCompat.createWithResource(carContext, resId))
                .setTint(CarColor.DEFAULT)
                .build()
        }
    }

    private fun safeClick(block: () -> Unit): () -> Unit = {
        try {
            registerUserActivity(fromHostWake = false)
            block()
        } catch (_: Throwable) {
            // Prevent any action callback exception from crashing CarAppService
        }
    }

    /**
     * Full-Screen NavigationTemplate supporting both touchscreens and non-touchscreen
     * rotary knob / D-pad / touchpad controllers:
     * - Top ActionStrip (max 4 actions, 1 titled button) stays host-compliant across all Car API levels
     *   without using FLAG_IS_PERSISTENT (which triggers host validation failures on several AA builds)
     * - Side MapActionStrip (API 2+) provides standard Action.PAN + Prev/Next/Places controls
     */
    private fun buildFullScreenOneUiTemplate(includeMapActionStrip: Boolean): Template {
        val mode = MockWeatherRepository.canvasMode.value
        val voiceActive = GeminiVoiceBriefingManager.isActive()
        val controlsExpanded = showMapActionStrip || isPanModeActive || voiceActive
        val shouldShowMapStrip = includeMapActionStrip && controlsExpanded
        lastRenderedGroup = stripGroupFor(mode)
        lastRenderedVoiceActive = voiceActive
        lastRenderedMapStripVisible = controlsExpanded
        val nextMapStripVisible = shouldShowMapStrip && carContext.carAppApiLevel >= 2
        if (MockWeatherRepository.isMapActionStripVisible && !nextMapStripVisible) {
            MockWeatherRepository.lastMapStripHiddenMs = System.currentTimeMillis()
        }
        MockWeatherRepository.isMapActionStripVisible = nextMapStripVisible

        // NavigationTemplate requires an ActionStrip with >= 1 action.
        // When idle (after 4s), collapse the top strip to a single subtle menu icon (•••)
        // and hide the side MapActionStrip completely so weather widgets fill the full window;
        // clicking the icon or touching the screen immediately restores all controls.
        val actionStrip = if (!controlsExpanded) {
            ActionStrip.Builder()
                .addAction(
                    Action.Builder()
                        .setIcon(tintedIcon(R.drawable.ic_controls))
                        .setOnClickListener(safeClick { /* registerUserActivity() in safeClick expands controls */ })
                        .build()
                )
                .build()
        } else when (mode) {
            CarCanvasMode.DAY_RAIN -> ActionStrip.Builder()
                .addAction(
                    Action.Builder()
                        .setTitle(AppStrings.tr("Forecast", "Prognoza"))
                        .setOnClickListener(safeClick { switchCanvasMode(CarCanvasMode.ONE_UI_DASHBOARD) })
                        .build()
                )
                .addAction(
                    Action.Builder()
                        .setIcon(tintedIcon(R.drawable.ic_chevron_left))
                        .setOnClickListener(safeClick { MockWeatherRepository.previousDay() })
                        .build()
                )
                .addAction(
                    Action.Builder()
                        .setIcon(tintedIcon(R.drawable.ic_chevron_right))
                        .setOnClickListener(safeClick { MockWeatherRepository.nextDay() })
                        .build()
                )
                .addAction(
                    Action.Builder()
                        .setIcon(tintedIcon(R.drawable.ic_units))
                        .setOnClickListener(safeClick { switchCanvasMode(CarCanvasMode.DAY_TEMP) })
                        .build()
                )
                .build()

            CarCanvasMode.DAY_TEMP -> ActionStrip.Builder()
                .addAction(
                    Action.Builder()
                        .setTitle(AppStrings.tr("Forecast", "Prognoza"))
                        .setOnClickListener(safeClick { switchCanvasMode(CarCanvasMode.ONE_UI_DASHBOARD) })
                        .build()
                )
                .addAction(
                    Action.Builder()
                        .setIcon(tintedIcon(R.drawable.ic_chevron_left))
                        .setOnClickListener(safeClick { MockWeatherRepository.previousDay() })
                        .build()
                )
                .addAction(
                    Action.Builder()
                        .setIcon(tintedIcon(R.drawable.ic_chevron_right))
                        .setOnClickListener(safeClick { MockWeatherRepository.nextDay() })
                        .build()
                )
                .addAction(
                    Action.Builder()
                        .setIcon(tintedIcon(R.drawable.ic_rain_drop))
                        .setOnClickListener(safeClick { switchCanvasMode(CarCanvasMode.DAY_RAIN) })
                        .build()
                )
                .build()

            CarCanvasMode.ONE_UI_DASHBOARD -> ActionStrip.Builder()
                .addAction(
                    Action.Builder()
                        .setTitle("Radar")
                        .setOnClickListener(safeClick { switchCanvasMode(CarCanvasMode.RAIN_RADAR) })
                        .build()
                )
                .addAction(
                    Action.Builder()
                        .setIcon(tintedIcon(R.drawable.ic_rain_drop))
                        .setOnClickListener(safeClick { switchCanvasMode(CarCanvasMode.DAY_RAIN) })
                        .build()
                )
                .addAction(
                    Action.Builder()
                        .setIcon(tintedIcon(R.drawable.ic_calendar))
                        .setOnClickListener(safeClick { switchCanvasMode(CarCanvasMode.RAIN_OUTLOOK) })
                        .build()
                )
                .addAction(
                    Action.Builder()
                        .setIcon(tintedIcon(R.drawable.ic_city))
                        .setOnClickListener(safeClick { openLocationsSafely() })
                        .build()
                )
                .build()

            CarCanvasMode.HIGHWAY_HUD -> ActionStrip.Builder()
                .addAction(
                    Action.Builder()
                        .setTitle(AppStrings.tr("Forecast", "Prognoza"))
                        .setOnClickListener(safeClick { switchCanvasMode(CarCanvasMode.ONE_UI_DASHBOARD) })
                        .build()
                )
                .addAction(
                    Action.Builder()
                        .setIcon(tintedIcon(R.drawable.ic_rain_drop))
                        .setOnClickListener(safeClick { switchCanvasMode(CarCanvasMode.RAIN_RADAR) })
                        .build()
                )
                .addAction(
                    Action.Builder()
                        .setIcon(tintedIcon(R.drawable.ic_calendar))
                        .setOnClickListener(safeClick { switchCanvasMode(CarCanvasMode.RAIN_OUTLOOK) })
                        .build()
                )
                .addAction(
                    Action.Builder()
                        .setIcon(tintedIcon(R.drawable.ic_city))
                        .setOnClickListener(safeClick { openLocationsSafely() })
                        .build()
                )
                .build()

            CarCanvasMode.RAIN_OUTLOOK,
            CarCanvasMode.RAIN_RADAR,
            -> ActionStrip.Builder()
                .addAction(
                    Action.Builder()
                        .setTitle(AppStrings.tr("Forecast", "Prognoza"))
                        .setOnClickListener(safeClick { switchCanvasMode(CarCanvasMode.ONE_UI_DASHBOARD) })
                        .build()
                )
                .addAction(
                    Action.Builder()
                        .setIcon(tintedIcon(R.drawable.ic_rain_drop))
                        .setOnClickListener(safeClick { switchCanvasMode(CarCanvasMode.DAY_RAIN) })
                        .build()
                )
                .addAction(
                    Action.Builder()
                        .setIcon(tintedIcon(R.drawable.ic_units))
                        .setOnClickListener(safeClick { switchCanvasMode(CarCanvasMode.DAY_TEMP) })
                        .build()
                )
                .addAction(
                    Action.Builder()
                        .setIcon(tintedIcon(R.drawable.ic_city))
                        .setOnClickListener(safeClick { openLocationsSafely() })
                        .build()
                )
                .build()
        }

        val builder = NavigationTemplate.Builder()
            .setActionStrip(actionStrip)

        // Touchpad / Rotary / Touch MapActionStrip (Car API Level 2+):
        // Auto-hides after 4s of inactivity so weather widgets fill the entire Coolwalk tile,
        // and immediately reappears when the screen or touchpad is used.
        if (shouldShowMapStrip && carContext.carAppApiLevel >= 2) {
            val panIcon = tintedIcon(R.drawable.ic_pan_steer)
            val speakerIcon = tintedIcon(
                if (voiceActive) R.drawable.ic_speaker_stop else R.drawable.ic_speaker
            )
            val mapStripBuilder = ActionStrip.Builder()
                .addAction(
                    Action.Builder(Action.PAN)
                        .setIcon(panIcon)
                        .build()
                )
            if (mode == CarCanvasMode.RAIN_RADAR) {
                mapStripBuilder
                    .addAction(
                        Action.Builder()
                            .setIcon(tintedIcon(R.drawable.ic_zoom_in))
                            .setOnClickListener(safeClick { MockWeatherRepository.adjustRadarZoom(+0.5f) })
                            .build()
                    )
                    .addAction(
                        Action.Builder()
                            .setIcon(tintedIcon(R.drawable.ic_zoom_out))
                            .setOnClickListener(safeClick { MockWeatherRepository.adjustRadarZoom(-0.5f) })
                            .build()
                    )
            } else {
                val isHighwayActive = mode == CarCanvasMode.HIGHWAY_HUD
                mapStripBuilder
                    .addAction(
                        Action.Builder()
                            .setIcon(if (isHighwayActive) activeHighwayIcon else tintedIcon(R.drawable.ic_highway_hud))
                            .setOnClickListener(safeClick {
                                switchCanvasMode(
                                    if (isHighwayActive) {
                                        CarCanvasMode.ONE_UI_DASHBOARD
                                    } else {
                                        CarCanvasMode.HIGHWAY_HUD
                                    }
                                )
                            })
                            .build()
                    )
                    .addAction(
                        Action.Builder()
                            .setIcon(tintedIcon(R.drawable.ic_chevron_right))
                            .setOnClickListener(safeClick { MockWeatherRepository.cycleCanvasMode(+1) })
                            .build()
                    )
            }
            val mapActionStrip = mapStripBuilder
                .addAction(
                    Action.Builder()
                        .setIcon(speakerIcon)
                        .setOnClickListener(safeClick { toggleVoiceBriefingSafely() })
                        .build()
                )
                .build()

            builder.setMapActionStrip(mapActionStrip)
            builder.setPanModeListener { inPanMode ->
                isPanModeActive = inPanMode
                if (inPanMode) {
                    mainHandler.removeCallbacks(autoHideControlsRunnable)
                    showMapActionStrip = true
                } else {
                    scheduleControlsAutoHide()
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
            WeatherCondition.SNOW -> R.drawable.ic_weather_snow
            WeatherCondition.SLEET -> R.drawable.ic_weather_sleet
            WeatherCondition.FOG -> R.drawable.ic_weather_fog
            WeatherCondition.CLEAR -> if (city.isDay) R.drawable.ic_weather_sun else R.drawable.ic_weather_moon
            WeatherCondition.PARTLY_CLOUDY -> if (city.isDay) R.drawable.ic_weather_sun else R.drawable.ic_weather_partly_cloudy_night
            else -> R.drawable.ic_weather_rain
        }

        val tempSummary = if (!city.hasLiveData) AppStrings.tr("No forecast yet", "Brak prognozy") else "${WeatherFormatters.formatTemp(city.tempC, units)} · ${AppStrings.conditionLabel(city.condition, city.conditionLabel)}"
        val windshield = AppStrings.windshieldRisk(city.tempC, city.dewPointC, city.humidity)
        val glassLabel = if (windshield != null) windshield.first else AppStrings.tr("Clear glass", "Szyby czyste")
        val drivingMetrics = if (!city.hasLiveData) {
            "—"
        } else {
            "${AppStrings.tr("Road", "Droga")} ${AppStrings.roadCondition(city.roadCondition)} · $glassLabel · ${AppStrings.tr("Vis", "Wid.")} ${
                WeatherFormatters.formatDistance(city.visibilityKm, units)
            } · ${AppStrings.tr("Wind", "Wiatr")} ${WeatherFormatters.formatSpeed(city.windKmh, units)} ${AppStrings.windDir(city.windDirection)}"
        }

        val paneBuilder = Pane.Builder()
            .addRow(
                Row.Builder()
                    .setTitle(tempSummary)
                    .addText(
                        if (city.hasLiveData) {
                            AppStrings.localizeRainHeadline(city.rainSummaryHeadline)
                        } else {
                            AppStrings.noLiveForecast(city.name)
                        }
                    )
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
                    .setOnClickListener(safeClick {
                        if (screenManager.top !is RainNowcastScreen) {
                            screenManager.push(RainNowcastScreen(carContext))
                        }
                    })
                    .build()
            )
            .addAction(
                Action.Builder()
                    .setTitle(AppStrings.tr("7-Day", "7 dni"))
                    .setOnClickListener(safeClick {
                        if (screenManager.top !is ForecastScreen) {
                            screenManager.push(ForecastScreen(carContext))
                        }
                    })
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
        val voiceActive = GeminiVoiceBriefingManager.isActive()
        lastRenderedVoiceActive = voiceActive
        val speakerIcon = tintedIcon(
            if (voiceActive) R.drawable.ic_speaker_stop else R.drawable.ic_speaker
        )
        val headerEndActions = listOf(
            Action.Builder()
                .setIcon(speakerIcon)
                .setOnClickListener(safeClick { toggleVoiceBriefingSafely() })
                .build(),
            Action.Builder()
                .setIcon(tintedIcon(R.drawable.ic_city))
                .setOnClickListener(safeClick { openLocationsSafely() })
                .build(),
            Action.Builder()
                .setTitle(unitLabel)
                .setOnClickListener(safeClick {
                    MockWeatherRepository.toggleUnits()
                    requestSafeInvalidate()
                })
                .build(),
        )

        return PaneTemplate.Builder(paneBuilder.build())
            .applyHeaderCompat(
                carContext = carContext,
                title = "${city.name} · ${AppStrings.tr("Weather", "Pogoda")}",
                startAction = Action.APP_ICON,
                endActions = headerEndActions,
            )
            .build()
    }
}
