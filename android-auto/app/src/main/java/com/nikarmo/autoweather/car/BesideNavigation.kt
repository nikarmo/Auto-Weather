package com.nikarmo.autoweather.car

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.nikarmo.autoweather.data.AppStrings
import com.nikarmo.autoweather.data.CarCanvasMode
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

/** Views that fit next to the panel, in the order of their tabs. */
internal val BESIDE_NAVIGATION_VIEWS = listOf(
    CarCanvasMode.ONE_UI_DASHBOARD,
    CarCanvasMode.DAY_RAIN,
    CarCanvasMode.DAY_TEMP,
    CarCanvasMode.RAIN_OUTLOOK,
)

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
 * Rows of the panel on cars that cannot show the dashboard tiles beside it. Titles and row count
 * never change: Android Auto allows only a few template changes in a row, and updates that keep
 * them do not count.
 */
internal fun besideNavigationRows(
    city: WeatherCityData,
    units: UnitSystem,
    nowMs: Long = System.currentTimeMillis(),
): List<Pair<String, String>> {
    val noData = AppStrings.tr("No forecast yet", "Brak prognozy")
    return listOf(
        AppStrings.nowLabel() to "${WeatherFormatters.formatTemp(city.tempC, units)} · " +
            "${AppStrings.conditionLabel(city.condition, city.conditionLabel)} · ${city.name}",
        AppStrings.tr("Rain", "Deszcz") to AppStrings.localizeRainHeadline(city.rainSummaryHeadline),
        AppStrings.tr("On the road", "Na drodze") to city.drivingAdvisory,
        AppStrings.tr("Best departure", "Kiedy wyjechać") to DeparturePlanner.plan(city, units, nowMs)?.headline.orEmpty(),
    ).map { (title, text) -> title to if (city.hasLiveData && text.isNotBlank()) text else noData }
}
