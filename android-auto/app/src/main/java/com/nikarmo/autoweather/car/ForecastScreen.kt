package com.nikarmo.autoweather.car

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.model.Action
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import com.nikarmo.autoweather.data.AppStrings
import com.nikarmo.autoweather.data.MockWeatherRepository
import com.nikarmo.autoweather.data.WeatherFormatters
import com.nikarmo.autoweather.data.hasLiveData

class ForecastScreen(carContext: CarContext) : Screen(carContext) {

    override fun onGetTemplate(): Template {
        return try {
            val city = MockWeatherRepository.selectedCity.value
            if (!city.hasLiveData) {
                return MessageTemplate.Builder(AppStrings.noLiveForecast(city.name))
                    .applyHeaderCompat(
                        carContext = carContext,
                        title = AppStrings.tr("7-Day Rain Outlook", "Prognoza 7-dniowa"),
                        startAction = Action.BACK,
                    )
                    .build()
            }
            val units = MockWeatherRepository.units.value

            val maxItems = try {
                carContext
                    .getCarService(ConstraintManager::class.java)
                    .getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST)
                    .coerceIn(1, 12)
            } catch (_: Throwable) {
                6
            }

            val listBuilder = ItemList.Builder()
            city.daily.take(maxItems).forEach { day ->
                val hi = WeatherFormatters.formatTempShort(day.highC, units)
                val lo = WeatherFormatters.formatTempShort(day.lowC, units)
                val rainVol = WeatherFormatters.formatRainTotal(day.rainTotalMm, units)
                val dayName = AppStrings.localizeDayName(day.day)
                val condLabel = AppStrings.conditionLabel(day.condition, day.conditionLabel)
                val window = AppStrings.localizeRainWindow(day.rainWindow)

                listBuilder.addItem(
                    Row.Builder()
                        .setTitle("$dayName (${day.date}) · $hi / $lo · ${day.rainChance}% ${AppStrings.tr("rain", "deszczu")}")
                        .addText("$condLabel · $rainVol · $window")
                        .build()
                )
            }

            ListTemplate.Builder()
                .applyHeaderCompat(
                    carContext = carContext,
                    title = "${city.name} · ${AppStrings.tr("7-Day Rain Outlook", "Prognoza 7-dniowa")}",
                    startAction = Action.BACK,
                )
                .setSingleList(listBuilder.build())
                .build()
        } catch (e: Throwable) {
            MessageTemplate.Builder(
                AppStrings.tr(
                    "Unable to load 7-day forecast: ${e.message ?: e::class.java.simpleName}",
                    "Nie udało się wczytać prognozy: ${e.message ?: e::class.java.simpleName}",
                )
            )
                .applyHeaderCompat(
                    carContext = carContext,
                    title = AppStrings.tr("7-Day Rain Outlook", "Prognoza 7-dniowa"),
                    startAction = Action.BACK,
                )
                .build()
        }
    }
}
