package com.oneui.autoweather.car

import android.content.Intent
import android.content.res.Configuration
import androidx.car.app.CarAppService
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.validation.HostValidator
import com.oneui.autoweather.data.MockWeatherRepository

class WeatherCarAppService : CarAppService() {
    override fun createHostValidator(): HostValidator {
        return HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
    }

    override fun onCreateSession(): Session {
        return object : Session() {
            private var surfaceRenderer: OneUiCarSurfaceRenderer? = null

            override fun onCreateScreen(intent: Intent): Screen {
                MockWeatherRepository.init(carContext)
                if (surfaceRenderer == null) {
                    surfaceRenderer = OneUiCarSurfaceRenderer(carContext, lifecycle)
                }
                return WeatherDashboardScreen(carContext)
            }

            override fun onCarConfigurationChanged(newConfiguration: Configuration) {
                super.onCarConfigurationChanged(newConfiguration)
                MockWeatherRepository.refreshRadarIfNeeded(carContext.isDarkMode)
                surfaceRenderer?.scheduleRender()
            }
        }
    }
}
