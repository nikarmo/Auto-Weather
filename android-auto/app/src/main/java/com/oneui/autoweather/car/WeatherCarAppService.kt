package com.oneui.autoweather.car

import android.content.Intent
import android.content.res.Configuration
import androidx.car.app.CarAppService
import androidx.car.app.Screen
import androidx.car.app.ScreenManager
import androidx.car.app.Session
import androidx.car.app.validation.HostValidator
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.oneui.autoweather.data.CarCanvasMode
import com.oneui.autoweather.data.MockWeatherRepository

class WeatherCarAppService : CarAppService() {
    override fun createHostValidator(): HostValidator {
        return HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
    }

    override fun onCreateSession(): Session {
        return object : Session() {
            private var surfaceRenderer: OneUiCarSurfaceRenderer? = null

            override fun onCreateScreen(intent: Intent): Screen {
                try {
                    MockWeatherRepository.init(carContext)
                    MockWeatherRepository.setCanvasMode(CarCanvasMode.ONE_UI_DASHBOARD)
                } catch (_: Throwable) {
                    // Never crash session startup if storage or network initialization throws
                }

                if (surfaceRenderer == null) {
                    surfaceRenderer = OneUiCarSurfaceRenderer(carContext, lifecycle)
                    lifecycle.addObserver(object : DefaultLifecycleObserver {
                        override fun onDestroy(owner: LifecycleOwner) {
                            surfaceRenderer = null
                        }
                    })
                }
                return WeatherDashboardScreen(carContext)
            }

            override fun onNewIntent(intent: Intent) {
                super.onNewIntent(intent)
                try {
                    val manager = carContext.getCarService(ScreenManager::class.java)
                    if (manager.stackSize > 1) {
                        manager.popToRoot()
                    }
                    surfaceRenderer?.scheduleRender()
                } catch (_: Throwable) {
                    // Ignore transient host intent transitions
                }
            }

            override fun onCarConfigurationChanged(newConfiguration: Configuration) {
                super.onCarConfigurationChanged(newConfiguration)
                try {
                    MockWeatherRepository.refreshRadarIfNeeded(carContext.isDarkMode)
                    surfaceRenderer?.scheduleRender()
                } catch (_: Throwable) {
                    // Ignore transient configuration transition errors
                }
            }
        }
    }
}
