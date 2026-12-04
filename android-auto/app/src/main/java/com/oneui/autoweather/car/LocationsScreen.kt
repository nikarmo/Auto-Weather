package com.oneui.autoweather.car

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import com.oneui.autoweather.data.MockWeatherRepository
import com.oneui.autoweather.data.UnitSystem
import com.oneui.autoweather.data.WeatherFormatters

class LocationsScreen(carContext: CarContext) : Screen(carContext) {

    override fun onGetTemplate(): Template {
        val activeCity = MockWeatherRepository.selectedCity.value
        val units = MockWeatherRepository.units.value
        val provider = MockWeatherRepository.provider.value

        val listBuilder = ItemList.Builder()
        MockWeatherRepository.getCities().forEach { city ->
            val activeTag = if (city.id == activeCity.id) " (Active)" else ""
            val temp = WeatherFormatters.formatTemp(city.tempC, units)

            listBuilder.addItem(
                Row.Builder()
                    .setTitle("${city.name}$activeTag · $temp")
                    .addText("${city.rainSummaryHeadline} · Road ${city.roadCondition}")
                    .setOnClickListener {
                        MockWeatherRepository.selectCity(city.id)
                        screenManager.pop()
                    }
                    .build()
            )
        }

        val unitLabel = if (units == UnitSystem.METRIC) "°C / mm" else "°F / in"
        val actionStrip = ActionStrip.Builder()
            .addAction(
                Action.Builder()
                    .setTitle(provider.shortLabel)
                    .setOnClickListener {
                        MockWeatherRepository.toggleProvider()
                        invalidate()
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

        return ListTemplate.Builder()
            .setTitle("Cities · ${provider.shortLabel}")
            .setHeaderAction(Action.BACK)
            .setActionStrip(actionStrip)
            .setSingleList(listBuilder.build())
            .build()
    }
}
