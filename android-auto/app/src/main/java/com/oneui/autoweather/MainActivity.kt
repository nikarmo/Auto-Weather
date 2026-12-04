package com.oneui.autoweather

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneui.autoweather.data.MockWeatherRepository
import com.oneui.autoweather.data.UnitSystem
import com.oneui.autoweather.data.WeatherFormatters
import com.oneui.autoweather.data.WeatherProvider
import kotlin.math.max

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MockWeatherRepository.init(this)
        setContent {
            val scheme = darkColorScheme(
                primary = Color(0xFF2563EB),
                secondary = Color(0xFF38BDF8),
                background = Color(0xFF090C11),
                surface = Color(0xFF151A23),
                onBackground = Color(0xFFF4F7FB),
                onSurface = Color(0xFFF4F7FB),
            )
            MaterialTheme(colorScheme = scheme) {
                Surface(modifier = Modifier.fillMaxSize(), color = scheme.background) {
                    OneUiCompanionScreen()
                }
            }
        }
    }
}

@Composable
private fun OneUiCompanionScreen() {
    val activeCity by MockWeatherRepository.selectedCity.collectAsState()
    val cities by MockWeatherRepository.citiesFlow.collectAsState()
    val units by MockWeatherRepository.units.collectAsState()
    val provider by MockWeatherRepository.provider.collectAsState()
    val isRefreshing by MockWeatherRepository.isRefreshing.collectAsState()
    val statusMessage by MockWeatherRepository.statusMessage.collectAsState()
    val maxRate = max(8.0, activeCity.nowcast60m.maxOfOrNull { it.mmPerHour } ?: 8.0)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // Header Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "One UI Auto Weather",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
                Text(
                    text = "Connect to Android Auto for car screen mode",
                    fontSize = 13.sp,
                    color = Color(0xFF94A3B8),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { MockWeatherRepository.refreshActiveCity() },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D2432)),
                ) {
                    Text(
                        text = if (isRefreshing) "..." else "Sync",
                        color = Color(0xFF38BDF8),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Button(
                    onClick = { MockWeatherRepository.toggleUnits() },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D2432)),
                ) {
                    Text(
                        text = if (units == UnitSystem.METRIC) "°C" else "°F",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        // Switchable Weather API Provider Card (Syncs directly with Android Auto)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF151A23))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Weather Data Source",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
                Text(
                    text = activeCity.dataSourceLabel,
                    fontSize = 12.sp,
                    color = Color(0xFF38BDF8),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                WeatherProvider.entries.forEach { option ->
                    val selected = option == provider
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (selected) Color(0xFF2563EB) else Color(0xFF1D2432))
                            .clickable { MockWeatherRepository.setProvider(option) }
                            .padding(vertical = 12.dp, horizontal = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = option.displayName,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) Color.White else Color(0xFFCBD5E1),
                        )
                    }
                }
            }

            if (statusMessage != null) {
                Text(
                    text = statusMessage ?: "",
                    fontSize = 12.sp,
                    color = Color(0xFFFBBF24),
                )
            }
        }

        // One UI Squircle Weather Hero Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF1B3A63), Color(0xFF152946), Color(0xFF0E1726))
                    )
                )
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "${activeCity.name} · ${activeCity.region}",
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
            Text(
                text = activeCity.routeCorridor,
                fontSize = 13.sp,
                color = Color(0xFFBAE6FD),
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = WeatherFormatters.formatTempShort(activeCity.tempC, units),
                fontSize = 64.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White,
            )
            Text(
                text = "${activeCity.conditionLabel} · Feels ${
                    WeatherFormatters.formatTempShort(activeCity.feelsLikeC, units)
                }",
                fontSize = 15.sp,
                color = Color(0xFFE2E8F0),
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Road ${activeCity.roadCondition} · Wipers ${activeCity.wiperRecommendation}",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFFFBBF24),
            )
            Text(
                text = activeCity.drivingAdvisory,
                fontSize = 13.sp,
                color = Color(0xFFCBD5E1),
            )
        }

        // One UI 60-Minute Rain Nowcast Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(Color(0xFF151A23))
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = activeCity.rainSummaryHeadline,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
            Text(
                text = activeCity.rainSummarySubtext,
                fontSize = 13.sp,
                color = Color(0xFF94A3B8),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                activeCity.nowcast60m.forEach { pt ->
                    val fraction = if (pt.mmPerHour < 0.1) 0.1f else ((pt.mmPerHour / maxRate).toFloat()).coerceIn(0.18f, 1f)
                    val barColor = when {
                        pt.mmPerHour >= 6.5 -> Color(0xFFFBBF24)
                        pt.mmPerHour >= 2.2 -> Color(0xFF3B82F6)
                        pt.mmPerHour >= 0.15 -> Color(0xFF38BDF8)
                        else -> Color(0xFF334155)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height((88 * fraction).dp)
                            .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 3.dp, bottomEnd = 3.dp))
                            .background(barColor)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Now", fontSize = 11.sp, color = Color(0xFF94A3B8))
                Text("+15m", fontSize = 11.sp, color = Color(0xFF94A3B8))
                Text("+30m", fontSize = 11.sp, color = Color(0xFF94A3B8))
                Text("+45m", fontSize = 11.sp, color = Color(0xFF94A3B8))
                Text("+60m", fontSize = 11.sp, color = Color(0xFF94A3B8))
            }
        }

        // City Switcher (Syncs Directly with Android Auto Session)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(Color(0xFF151A23))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Saved Routes & Cities",
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
            cities.forEach { city ->
                val isSelected = city.id == activeCity.id
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (isSelected) Color(0xFF2563EB) else Color(0xFF1D2432))
                        .clickable { MockWeatherRepository.selectCity(city.id) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = city.name,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                        Text(
                            text = city.rainSummaryHeadline,
                            fontSize = 12.sp,
                            color = if (isSelected) Color(0xFFDBEAFE) else Color(0xFF94A3B8),
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = WeatherFormatters.formatTempShort(city.tempC, units),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                }
            }
        }
    }
}
