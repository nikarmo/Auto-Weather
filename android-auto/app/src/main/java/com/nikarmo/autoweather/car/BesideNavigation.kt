package com.nikarmo.autoweather.car

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.nikarmo.autoweather.data.AppStrings
import com.nikarmo.autoweather.data.DeparturePlanner
import com.nikarmo.autoweather.data.UnitSystem
import com.nikarmo.autoweather.data.WeatherCityData
import com.nikarmo.autoweather.data.WeatherFormatters
import com.nikarmo.autoweather.data.hasLiveData

/**
 * The same car app registered as a weather app. A navigation app takes the place of the map in
 * Android Auto; a weather app does not, so Android Auto can show it next to the navigation.
 */
class WeatherBesideNavigationService : WeatherCarAppService() {
    override val besideNavigation = true
}

/** Chooses which of the two car services Android Auto can see. Exactly one is enabled at a time. */
object CarWindowMode {
    private fun component(context: Context, service: Class<*>) = ComponentName(context, service)

    // The component state is the setting itself, so the two can never disagree
    fun isBesideNavigation(context: Context): Boolean =
        context.packageManager.getComponentEnabledSetting(component(context, WeatherBesideNavigationService::class.java)) ==
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED

    fun setBesideNavigation(context: Context, beside: Boolean) {
        val full = component(context, WeatherCarAppService::class.java)
        val side = component(context, WeatherBesideNavigationService::class.java)
        val (on, off) = if (beside) side to full else full to side
        val pm = context.packageManager
        pm.setComponentEnabledSetting(on, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        pm.setComponentEnabledSetting(off, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
    }
}

/**
 * Rows of the panel. Beside the dashboard tiles it adds what they do not show; on its own
 * ([withTiles] is false) it starts with the current weather. Titles and row count never change:
 * Android Auto allows only a few template changes in a row, and updates that keep them do not count.
 */
internal fun besideNavigationRows(
    city: WeatherCityData,
    units: UnitSystem,
    withTiles: Boolean,
    nowMs: Long = System.currentTimeMillis(),
): List<Pair<String, String>> {
    fun day(index: Int) = city.daily.getOrNull(index)?.let {
        "${WeatherFormatters.formatTempShort(it.highC, units)} / ${WeatherFormatters.formatTempShort(it.lowC, units)} · " +
            "${AppStrings.conditionLabel(it.condition, it.conditionLabel)} · ${it.rainChance}%"
    }.orEmpty()

    val departure = AppStrings.tr("Best departure", "Kiedy wyjechać") to
        DeparturePlanner.plan(city, units, nowMs)?.headline.orEmpty()
    val road = AppStrings.tr("On the road", "Na drodze") to city.drivingAdvisory
    val rows = if (withTiles) {
        listOf(
            departure,
            road,
            AppStrings.tr("Tomorrow", "Jutro") to day(1),
            AppStrings.tr("Day after tomorrow", "Pojutrze") to day(2),
        )
    } else {
        listOf(
            AppStrings.nowLabel() to "${WeatherFormatters.formatTemp(city.tempC, units)} · " +
                "${AppStrings.conditionLabel(city.condition, city.conditionLabel)} · ${city.name}",
            AppStrings.tr("Rain", "Deszcz") to AppStrings.localizeRainHeadline(city.rainSummaryHeadline),
            road,
            departure,
        )
    }
    val noData = AppStrings.tr("No forecast yet", "Brak prognozy")
    return rows.map { (title, text) -> title to if (city.hasLiveData && text.isNotBlank()) text else noData }
}
