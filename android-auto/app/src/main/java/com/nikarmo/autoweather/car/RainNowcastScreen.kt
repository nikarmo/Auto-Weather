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

class RainNowcastScreen(carContext: CarContext) : Screen(carContext) {

    override fun onGetTemplate(): Template {
        return try {
            val city = MockWeatherRepository.selectedCity.value
            if (!city.hasLiveData) {
                return MessageTemplate.Builder(AppStrings.noLiveForecast(city.name))
                    .applyHeaderCompat(
                        carContext = carContext,
                        title = AppStrings.tr("60-Min Rain", "Deszcz 60 min"),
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

            // Select evenly spaced key intervals when driving list limit is tight (e.g. 6 items)
            val sourcePoints = if (maxItems <= 6) {
                city.nowcast60m.filterIndexed { index, _ -> index % 2 == 0 }.take(maxItems)
            } else {
                city.nowcast60m.take(maxItems)
            }

            val listBuilder = ItemList.Builder()
            sourcePoints.forEach { pt ->
                val rateStr = WeatherFormatters.formatRainRate(pt.mmPerHour, units)
                val ptLabel = AppStrings.localizeHourLabel(pt.label)
                val intensity = AppStrings.rainIntensity(pt.intensityLabel)
                listBuilder.addItem(
                    Row.Builder()
                        .setTitle("$ptLabel · $intensity ($rateStr)")
                        .addText("${AppStrings.tr("Chance", "Szansa")} ${pt.probability}%")
                        .build()
                )
            }

            ListTemplate.Builder()
                .applyHeaderCompat(
                    carContext = carContext,
                    title = "${city.name} · ${AppStrings.tr("60-Min Rain", "Deszcz 60 min")}",
                    startAction = Action.BACK,
                )
                .setSingleList(listBuilder.build())
                .build()
        } catch (e: Throwable) {
            MessageTemplate.Builder(
                AppStrings.tr(
                    "Unable to load rain nowcast: ${e.message ?: e::class.java.simpleName}",
                    "Nie udało się wczytać opadów: ${e.message ?: e::class.java.simpleName}",
                )
            )
                .applyHeaderCompat(
                    carContext = carContext,
                    title = AppStrings.tr("60-Min Rain", "Deszcz 60 min"),
                    startAction = Action.BACK,
                )
                .build()
        }
    }
}
