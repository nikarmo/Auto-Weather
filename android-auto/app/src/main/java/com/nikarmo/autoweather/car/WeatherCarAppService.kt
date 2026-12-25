package com.nikarmo.autoweather.car

import android.content.Intent
import android.content.res.Configuration
import androidx.car.app.CarAppService
import androidx.car.app.Screen
import androidx.car.app.ScreenManager
import androidx.car.app.Session
import androidx.car.app.validation.HostValidator
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.nikarmo.autoweather.data.CarCanvasMode
import com.nikarmo.autoweather.data.MockWeatherRepository

open class WeatherCarAppService : CarAppService() {
    /** Radar and a short summary instead of the full-screen dashboard. */
    protected open val besideNavigation = false

    override fun createHostValidator(): HostValidator {
        return HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
    }

    override fun onCreateSession(): Session {
        return object : Session() {
            private var surfaceRenderer: OneUiCarSurfaceRenderer? = null
            private var isRegisteredAutoRefresh = false

            override fun onCreateScreen(intent: Intent): Screen {
                try {
                    MockWeatherRepository.init(carContext)
                    MockWeatherRepository.setCarSessionActive(true, carContext)
                    // Only the radar fits next to the summary, so gestures must not switch views there
                    MockWeatherRepository.lockedCanvasMode = if (besideNavigation) CarCanvasMode.RAIN_RADAR else null
                    MockWeatherRepository.setCanvasMode(
                        if (besideNavigation) CarCanvasMode.RAIN_RADAR else CarCanvasMode.ONE_UI_DASHBOARD,
                        triggerRefresh = false,
                    )
                    MockWeatherRepository.triggerStartupGpsRefreshIfEnabled(carContext)
                } catch (_: Throwable) {
                    // Never crash session startup if storage or network initialization throws
                }

                if (surfaceRenderer == null) {
                    surfaceRenderer = OneUiCarSurfaceRenderer(carContext, lifecycle, besideNavigation)
                    lifecycle.addObserver(object : DefaultLifecycleObserver {
                        override fun onStart(owner: LifecycleOwner) {
                            try {
                                MockWeatherRepository.setCarSessionActive(true, carContext)
                            } catch (_: Throwable) {}
                            if (!isRegisteredAutoRefresh) {
                                isRegisteredAutoRefresh = true
                                try {
                                    MockWeatherRepository.registerAutoRefreshClient(carContext)
                                } catch (_: Throwable) {}
                            }
                        }

                        override fun onStop(owner: LifecycleOwner) {
                            try {
                                MockWeatherRepository.setCarSessionActive(false, carContext)
                            } catch (_: Throwable) {}
                            if (isRegisteredAutoRefresh) {
                                isRegisteredAutoRefresh = false
                                try {
                                    MockWeatherRepository.unregisterAutoRefreshClient()
                                } catch (_: Throwable) {}
                            }
                        }

                        override fun onDestroy(owner: LifecycleOwner) {
                            try {
                                MockWeatherRepository.setCarSessionActive(false, carContext)
                            } catch (_: Throwable) {}
                            if (isRegisteredAutoRefresh) {
                                isRegisteredAutoRefresh = false
                                try {
                                    MockWeatherRepository.unregisterAutoRefreshClient()
                                } catch (_: Throwable) {}
                            }
                            surfaceRenderer = null
                        }
                    })
                }
                return WeatherDashboardScreen(carContext, besideNavigation)
            }

            override fun onNewIntent(intent: Intent) {
                super.onNewIntent(intent)
                try {
                    val manager = carContext.getCarService(ScreenManager::class.java)
                    if (manager.stackSize > 1) {
                        manager.popToRoot()
                    }
                    MockWeatherRepository.triggerStartupGpsRefreshIfEnabled(carContext, minGapMs = 60_000L)
                    surfaceRenderer?.scheduleRender()
                } catch (_: Throwable) {
                    // Ignore transient host intent transitions
                }
            }

            override fun onCarConfigurationChanged(newConfiguration: Configuration) {
                super.onCarConfigurationChanged(newConfiguration)
                try {
                    MockWeatherRepository.refreshRadarIfNeeded(carContext.isDarkMode, force = false)
                    surfaceRenderer?.scheduleRender()
                    if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                        val manager = carContext.getCarService(ScreenManager::class.java)
                        if (manager.stackSize > 0) {
                            manager.top.invalidate()
                        }
                    }
                } catch (_: Throwable) {
                    // Ignore transient configuration transition errors
                }
            }
        }
    }
}
