package com.nikarmo.autoweather.car

import android.Manifest
import android.os.Handler
import android.os.Looper
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.model.Action
import androidx.car.app.model.CarColor
import androidx.car.app.model.CarIcon
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.nikarmo.autoweather.R
import com.nikarmo.autoweather.data.AppStrings
import com.nikarmo.autoweather.data.CarCanvasMode
import com.nikarmo.autoweather.data.MockWeatherRepository
import com.nikarmo.autoweather.data.UnitSystem
import com.nikarmo.autoweather.data.WeatherFormatters
import com.nikarmo.autoweather.data.WeatherProvider
import com.nikarmo.autoweather.data.hasLiveData

class LocationsScreen(carContext: CarContext) : Screen(carContext) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var isPopping = false
    private val unitsIcon: CarIcon by lazy {
        CarIcon.Builder(IconCompat.createWithResource(carContext, R.drawable.ic_units))
            .setTint(CarColor.DEFAULT)
            .build()
    }

    private val repoListener: () -> Unit = {
        mainHandler.post {
            try {
                if (!isPopping && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                    invalidate()
                }
            } catch (_: Throwable) {
                // Ignore transient host transition errors
            }
        }
    }

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                MockWeatherRepository.addChangeListener(repoListener)
            }

            override fun onStop(owner: LifecycleOwner) {
                MockWeatherRepository.removeChangeListener(repoListener)
            }

            override fun onDestroy(owner: LifecycleOwner) {
                MockWeatherRepository.removeChangeListener(repoListener)
                mainHandler.removeCallbacksAndMessages(null)
            }
        })
    }

    private fun popSafely() {
        mainHandler.post {
            try {
                if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                    screenManager.pop()
                }
            } catch (_: Throwable) {
                isPopping = false
            }
        }
    }

    private fun triggerGpsRefresh() {
        MockWeatherRepository.refreshCurrentLocation(carContext, forceFresh = true) { ok, msg ->
            mainHandler.post {
                try {
                    CarToast.makeText(
                        carContext,
                        msg,
                        if (ok) CarToast.LENGTH_SHORT else CarToast.LENGTH_LONG
                    ).show()
                } catch (_: Throwable) {}
                if (ok && !isPopping) {
                    isPopping = true
                    popSafely()
                }
            }
        }
    }

    override fun onGetTemplate(): Template {
        return try {
            buildLocationsTemplate()
        } catch (e: Throwable) {
            MessageTemplate.Builder(
                AppStrings.tr(
                    "Unable to load places: ${e.message ?: e::class.java.simpleName}",
                    "Nie udało się wczytać miejsc: ${e.message ?: e::class.java.simpleName}",
                )
            )
                .applyHeaderCompat(
                    carContext = carContext,
                    title = AppStrings.tr("Places", "Miejsca"),
                    startAction = Action.BACK,
                )
                .build()
        }
    }

    private fun buildLocationsTemplate(): Template {
        val activeCity = MockWeatherRepository.selectedCity.value
        val units = MockWeatherRepository.units.value
        val provider = MockWeatherRepository.provider.value
        val isLocating = MockWeatherRepository.isLocating.value
        val hasLocationPerm = MockWeatherRepository.hasLocationPermission(carContext)

        val maxItems = try {
            carContext
                .getCarService(ConstraintManager::class.java)
                .getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST)
                .coerceIn(1, 12)
        } catch (_: Throwable) {
            6
        }

        val listBuilder = ItemList.Builder()
        var addedCount = 0

        // Row 1: Check Current GPS Location right from Android Auto
        if (addedCount < maxItems) {
            val gpsTitle = when {
                isLocating -> AppStrings.tr("Checking Current Location (GPS)…", "Sprawdzanie lokalizacji (GPS)…")
                hasLocationPerm -> AppStrings.tr("Use Current Location (GPS)", "Użyj bieżącej lokalizacji (GPS)")
                else -> AppStrings.tr("Current Location (Allow GPS)", "Bieżąca lokalizacja (Zezwól na GPS)")
            }
            val gpsSubtext = if (hasLocationPerm) {
                AppStrings.tr("Refresh live GPS position & weather here", "Odśwież pozycję GPS i pogodę tutaj")
            } else {
                AppStrings.tr("Tap to grant location permission on your phone", "Dotknij, aby nadać uprawnienia GPS na telefonie")
            }

            listBuilder.addItem(
                Row.Builder()
                    .setTitle(gpsTitle)
                    .addText(gpsSubtext)
                    .setOnClickListener {
                        if (isPopping || MockWeatherRepository.isLocating.value) return@setOnClickListener
                        if (!MockWeatherRepository.hasLocationPermission(carContext)) {
                            try {
                                carContext.requestPermissions(
                                    listOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION,
                                    )
                                ) { granted, _ ->
                                    if (granted.isNotEmpty()) {
                                        triggerGpsRefresh()
                                    } else {
                                        try {
                                            CarToast.makeText(
                                                carContext,
                                                AppStrings.tr(
                                                    "Allow location permission in Auto Weather on your phone",
                                                    "Zezwól na lokalizację w Auto Weather na telefonie",
                                                ),
                                                CarToast.LENGTH_LONG
                                            ).show()
                                        } catch (_: Throwable) {}
                                    }
                                }
                            } catch (_: Throwable) {
                                try {
                                    CarToast.makeText(
                                        carContext,
                                        AppStrings.tr(
                                            "Open Auto Weather on your phone to allow GPS",
                                            "Otwórz Auto Weather na telefonie, aby włączyć GPS",
                                        ),
                                        CarToast.LENGTH_LONG
                                    ).show()
                                } catch (_: Throwable) {}
                            }
                            return@setOnClickListener
                        }
                        triggerGpsRefresh()
                    }
                    .build()
            )
            addedCount++
        }

        // Row 2: Explicit Highway / Night HUD Mode Toggle inside Android Auto
        if (addedCount < maxItems && maxItems >= 3) {
            val isHighwayActive = MockWeatherRepository.canvasMode.value == CarCanvasMode.HIGHWAY_HUD
            val hudTitle = if (isHighwayActive) {
                AppStrings.tr("Highway HUD · Night (On)", "Tryb Autostrada · Noc (Włączony)")
            } else {
                AppStrings.tr("Highway HUD · Night", "Tryb Autostrada · Noc")
            }
            val hudSubtitle = if (isHighwayActive) {
                AppStrings.tr("Tap to return to full forecast", "Dotknij, aby wrócić do pełnej prognozy")
            } else {
                AppStrings.tr("Dimmed minimalist night driving view", "Przyciemniony minimalistyczny widok nocny")
            }
            listBuilder.addItem(
                Row.Builder()
                    .setTitle(hudTitle)
                    .addText(hudSubtitle)
                    .setOnClickListener {
                        if (isPopping) return@setOnClickListener
                        isPopping = true
                        MockWeatherRepository.setCanvasMode(
                            if (isHighwayActive) CarCanvasMode.ONE_UI_DASHBOARD else CarCanvasMode.HIGHWAY_HUD
                        )
                        popSafely()
                    }
                    .build()
            )
            addedCount++
        }

        // Remaining rows: Saved Cities & Places synced with the Phone Companion App
        val remainingSlots = (maxItems - addedCount).coerceAtLeast(0)
        MockWeatherRepository.getCities().take(remainingSlots).forEach { city ->
            val gpsPrefix = if (city.isCurrentLocation) "GPS · " else ""
            val activeTag = if (city.id == activeCity.id) AppStrings.tr(" (Active)", " (Aktywne)") else ""
            val temp = if (city.hasLiveData) WeatherFormatters.formatTemp(city.tempC, units) else "—"
            val headline = AppStrings.localizeRainHeadline(city.rainSummaryHeadline)
            val road = AppStrings.roadCondition(city.roadCondition)

            listBuilder.addItem(
                Row.Builder()
                    .setTitle("$gpsPrefix${city.name}$activeTag · $temp")
                    .addText(
                        if (city.hasLiveData) {
                            "$headline · ${AppStrings.tr("Road", "Droga")} $road"
                        } else {
                            AppStrings.tr("No forecast yet", "Brak prognozy")
                        }
                    )
                    .setOnClickListener {
                        if (isPopping) return@setOnClickListener
                        isPopping = true
                        MockWeatherRepository.selectCity(city.id)
                        popSafely()
                    }
                    .build()
            )
        }

        // ListTemplate ActionStrip allows at most 2 actions with at most 1 titled button
        val providerActionLabel = when (provider) {
            WeatherProvider.OPEN_METEO -> "Meteo"
            WeatherProvider.IMGW -> "IMGW"
            WeatherProvider.OPEN_WEATHER_MAP -> "OWM"
            WeatherProvider.GOOGLE_WEATHER -> "Google"
        }
        val headerEndActions = listOf(
            Action.Builder()
                .setTitle(providerActionLabel)
                .setOnClickListener {
                    try {
                        MockWeatherRepository.toggleProvider()
                        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                            invalidate()
                        }
                    } catch (_: Throwable) {}
                }
                .build(),
            Action.Builder()
                .setIcon(unitsIcon)
                .setOnClickListener {
                    try {
                        MockWeatherRepository.toggleUnits()
                        val nextLabel = if (MockWeatherRepository.units.value == UnitSystem.METRIC) {
                            "°C / mm"
                        } else {
                            "°F / in"
                        }
                        CarToast.makeText(carContext, nextLabel, CarToast.LENGTH_SHORT).show()
                        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                            invalidate()
                        }
                    } catch (_: Throwable) {}
                }
                .build(),
        )

        return ListTemplate.Builder()
            .applyHeaderCompat(
                carContext = carContext,
                title = "${AppStrings.tr("Places", "Miejsca")} · ${provider.shortLabel}",
                startAction = Action.BACK,
                endActions = headerEndActions,
            )
            .setSingleList(listBuilder.build())
            .build()
    }
}
