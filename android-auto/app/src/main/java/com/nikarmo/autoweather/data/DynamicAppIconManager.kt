package com.nikarmo.autoweather.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * Dynamically switches the phone launcher icon using Android activity-aliases
 * to match the active city's current weather condition whenever weather refreshes.
 *
 * When the companion phone Activity is in the foreground, changes are queued and
 * applied smoothly in MainActivity.onStop() so Android's PackageManager never
 * disrupts the active UI session. When refreshed from background / Android Auto
 * while the phone Activity is not visible, the icon updates immediately.
 */
object DynamicAppIconManager {
    enum class WeatherLauncherIcon(
        val aliasSuffix: String,
        val defaultManifestEnabled: Boolean = false,
    ) {
        CLEAR(".LauncherClear"),
        CLEAR_NIGHT(".LauncherClearNight"),
        PARTLY_CLOUDY(".LauncherPartlyCloudy", defaultManifestEnabled = true),
        PARTLY_CLOUDY_NIGHT(".LauncherPartlyCloudyNight"),
        CLOUDY(".LauncherCloudy"),
        RAIN(".LauncherRain"),
        STORM(".LauncherStorm"),
        SNOW(".LauncherSnow"),
        SLEET(".LauncherSleet"),
        FOG(".LauncherFog"),
    }

    val DEFAULT_ICON = WeatherLauncherIcon.PARTLY_CLOUDY

    private val lock = Any()

    @Volatile
    private var pendingTarget: WeatherLauncherIcon? = null

    fun iconForCondition(condition: WeatherCondition, isDay: Boolean = true): WeatherLauncherIcon = when (condition) {
        WeatherCondition.CLEAR -> if (isDay) WeatherLauncherIcon.CLEAR else WeatherLauncherIcon.CLEAR_NIGHT
        WeatherCondition.PARTLY_CLOUDY -> if (isDay) WeatherLauncherIcon.PARTLY_CLOUDY else WeatherLauncherIcon.PARTLY_CLOUDY_NIGHT
        WeatherCondition.CLOUDY -> WeatherLauncherIcon.CLOUDY
        WeatherCondition.DRIZZLE,
        WeatherCondition.RAIN,
        WeatherCondition.HEAVY_RAIN -> WeatherLauncherIcon.RAIN
        WeatherCondition.THUNDERSTORM -> WeatherLauncherIcon.STORM
        WeatherCondition.SNOW -> WeatherLauncherIcon.SNOW
        WeatherCondition.SLEET -> WeatherLauncherIcon.SLEET
        WeatherCondition.FOG -> WeatherLauncherIcon.FOG
    }

    fun syncForCondition(
        context: Context,
        condition: WeatherCondition,
        dynamicEnabled: Boolean,
        applyImmediately: Boolean,
        isDay: Boolean = true,
    ) {
        val target = if (dynamicEnabled) iconForCondition(condition, isDay) else DEFAULT_ICON
        val appCtx = context.applicationContext
        synchronized(lock) {
            if (isSoleActiveIcon(appCtx, target)) {
                pendingTarget = null
                return
            }
            if (applyImmediately) {
                pendingTarget = null
                applyIconLocked(appCtx, target)
            } else {
                pendingTarget = target
            }
        }
    }

    fun applyPendingIfNeeded(context: Context) {
        val appCtx = context.applicationContext
        synchronized(lock) {
            val target = pendingTarget ?: return
            pendingTarget = null
            if (!isSoleActiveIcon(appCtx, target)) {
                applyIconLocked(appCtx, target)
            }
        }
    }

    private fun isAliasEnabled(
        pm: PackageManager,
        packageName: String,
        icon: WeatherLauncherIcon,
    ): Boolean {
        val component = ComponentName(packageName, "$packageName${icon.aliasSuffix}")
        return when (pm.getComponentEnabledSetting(component)) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED -> false
            else -> icon.defaultManifestEnabled
        }
    }

    private fun isSoleActiveIcon(context: Context, target: WeatherLauncherIcon): Boolean {
        val pm = context.packageManager
        val pkg = context.packageName
        return runCatching {
            WeatherLauncherIcon.entries.all { candidate ->
                val enabled = isAliasEnabled(pm, pkg, candidate)
                if (candidate == target) enabled else !enabled
            }
        }.getOrDefault(false)
    }

    private fun applyIconLocked(context: Context, target: WeatherLauncherIcon) {
        val pm = context.packageManager
        val pkg = context.packageName
        runCatching {
            // Enable the target alias FIRST so the launcher never sees zero launcher activities
            val targetComponent = ComponentName(pkg, "$pkg${target.aliasSuffix}")
            pm.setComponentEnabledSetting(
                targetComponent,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP,
            )

            // Disable every other alias
            WeatherLauncherIcon.entries.forEach { candidate ->
                if (candidate != target) {
                    val comp = ComponentName(pkg, "$pkg${candidate.aliasSuffix}")
                    if (isAliasEnabled(pm, pkg, candidate)) {
                        pm.setComponentEnabledSetting(
                            comp,
                            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                            PackageManager.DONT_KILL_APP,
                        )
                    }
                }
            }
        }
    }
}
