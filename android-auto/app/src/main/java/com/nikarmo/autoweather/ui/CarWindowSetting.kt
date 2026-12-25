package com.nikarmo.autoweather.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nikarmo.autoweather.car.CarWindowMode
import com.nikarmo.autoweather.data.AppStrings

/** Full-screen car app, or a radar and a short summary that can sit next to the navigation. */
@Composable
fun CarWindowSetting(palette: MobilePalette) {
    val context = LocalContext.current
    var beside by remember { mutableStateOf(CarWindowMode.isBesideNavigation(context)) }
    val toggle = { enabled: Boolean ->
        runCatching { CarWindowMode.setBesideNavigation(context, enabled) }
        beside = CarWindowMode.isBesideNavigation(context)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.slotBg)
            .clickable { toggle(!beside) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = AppStrings.tr("Beside navigation (Android Auto)", "Obok nawigacji (Android Auto)"),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.textPrimary,
            )
            Text(
                text = AppStrings.tr(
                    "Test feature. Shows the radar and a short summary, and leaves the map window to your navigation app. Reconnect the phone to the car after changing this.",
                    "Funkcja testowa. Pokazuje radar i krótkie podsumowanie, a okno mapy zostawia nawigacji. Po zmianie podłącz telefon do auta ponownie.",
                ),
                fontSize = 11.sp,
                lineHeight = 15.sp,
                color = palette.textSecondary,
            )
        }
        Switch(
            checked = beside,
            onCheckedChange = toggle,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = palette.accentBlue,
                uncheckedThumbColor = palette.textSecondary,
                uncheckedTrackColor = palette.cardBg,
            ),
        )
    }
}
