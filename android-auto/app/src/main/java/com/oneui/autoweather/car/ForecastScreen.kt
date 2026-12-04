package com.oneui.autoweather.car

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.model.Action
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import com.oneui.autoweather.data.MockWeatherRepository
import com.oneui.autoweather.data.WeatherFormatters

class ForecastScreen(carContext: CarContext) : Screen(carContext) {

    override fun onGetTemplate(): Template {
        val city = MockWeatherRepository.selectedCity.value
        val units = MockWeatherRepository.units.value

        val maxItems = try {
            carContext
                .getCarService(ConstraintManager::class.java)
                .getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST)
                .coerceIn(1, 12)
        } catch (_: Exception) {
            6
        }

        val listBuilder = ItemList.Builder()
        city.daily.take(maxItems).forEach { day ->
            val hi = WeatherFormatters.formatTempShort(day.highC, units)
            val lo = WeatherFormatters.formatTempShort(day.lowC, units)
            val rainVol = WeatherFormatters.formatRainTotal(day.rainTotalMm, units)

            listBuilder.addItem(
                Row.Builder()
                    .setTitle("${day.day} (${day.date}) · $hi / $lo · ${day.rainChance}% rain")
                    .addText("${day.conditionLabel} · $rainVol · ${day.rainWindow}")
                    .build()
            )
        }

        return ListTemplate.Builder()
            .setTitle("${city.name} · 7-Day Rain Outlook")
            .setHeaderAction(Action.BACK)
            .setSingleList(listBuilder.build())
            .build()
    }
}
