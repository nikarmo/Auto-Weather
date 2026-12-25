package com.nikarmo.autoweather.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nikarmo.autoweather.BuildConfig
import com.nikarmo.autoweather.data.AppStrings
import com.nikarmo.autoweather.data.AppUpdateInfo
import com.nikarmo.autoweather.data.AppUpdateState
import com.nikarmo.autoweather.data.AppUpdater
import com.nikarmo.autoweather.data.UpdateStep

private fun statusText(state: AppUpdateState): String? = when (state.step) {
    UpdateStep.IDLE -> null
    UpdateStep.CHECKING -> AppStrings.tr("Checking…", "Sprawdzam…")
    UpdateStep.UP_TO_DATE -> AppStrings.tr("You have the latest version.", "Masz najnowszą wersję.")
    UpdateStep.OFFLINE -> AppStrings.tr(
        "Could not connect. Check your internet connection.",
        "Nie udało się połączyć. Sprawdź połączenie z internetem.",
    )
    UpdateStep.CHECK_FAILED -> AppStrings.tr(
        "The update page is not working right now. Try again later.",
        "Strona z aktualizacjami teraz nie działa. Spróbuj później.",
    )
    UpdateStep.DOWNLOADING -> AppStrings.tr("Downloading… ${state.percent}%", "Pobieranie… ${state.percent}%")
    UpdateStep.NEEDS_PERMISSION -> AppStrings.tr(
        "Allow Auto Weather to install apps, then come back here.",
        "Zezwól Auto Weather na instalowanie aplikacji i wróć tutaj.",
    )
    UpdateStep.CONFIRM -> AppStrings.tr(
        "Confirm the installation in the Android window.",
        "Potwierdź instalację w okienku Androida.",
    )
    UpdateStep.FAILED -> AppStrings.tr(
        "The update could not be downloaded. Try again.",
        "Nie udało się pobrać aktualizacji. Spróbuj ponownie.",
    )
}

/** Shown on the Now tab until the new version is installed or postponed. */
@Composable
fun AppUpdateNotice(palette: MobilePalette) {
    val state by AppUpdater.state.collectAsState()
    if (state.showNotice) AppUpdateContent(state, palette, isNotice = true)
}

/** Installed version and a manual check, at the end of the Places tab. */
@Composable
fun AppUpdateSettings(palette: MobilePalette) {
    val state by AppUpdater.state.collectAsState()
    AppUpdateContent(state, palette, isNotice = false)
}

@Composable
internal fun AppUpdateContent(state: AppUpdateState, palette: MobilePalette, isNotice: Boolean) {
    val context = LocalContext.current
    val available = state.available
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(palette.cardBg)
            .border(1.dp, palette.cardBorder, RoundedCornerShape(26.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = if (isNotice && available != null) {
                AppStrings.tr("New version: ${available.versionName}", "Nowa wersja: ${available.versionName}")
            } else {
                AppStrings.tr("App updates", "Aktualizacje aplikacji")
            },
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary,
        )
        if (!isNotice) {
            val installed = AppStrings.tr("Installed: ", "Zainstalowana: ") + BuildConfig.VERSION_NAME
            val offered = available?.let { AppStrings.tr("\nAvailable: ", "\nDostępna: ") + it.versionName }.orEmpty()
            Text(text = installed + offered, fontSize = 13.sp, lineHeight = 18.sp, color = palette.textSecondary)
        }
        val status = statusText(state)
            ?: AppStrings.tr("Your places and settings will stay.", "Twoje miejsca i ustawienia zostaną.").takeIf { available != null }
        if (status != null) {
            Text(text = status, fontSize = 13.sp, lineHeight = 18.sp, color = palette.textSecondary)
        }
        if (available != null && state.mayLeaveAndroidAuto) {
            AndroidAutoHelp(available, palette)
        }
        Row(
            modifier = Modifier.padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (available != null) {
                UpdateButton(AppStrings.tr("Update", "Aktualizuj"), palette.accentBlue, Color.White, !state.busy) {
                    AppUpdater.install(context)
                }
                if (isNotice) {
                    UpdateButton(AppStrings.tr("Later", "Później"), palette.slotBg, palette.textPrimary, !state.busy) {
                        AppUpdater.dismiss(context)
                    }
                }
            } else {
                val label = AppStrings.tr("Check for updates", "Sprawdź aktualizacje")
                UpdateButton(label, palette.slotBg, palette.textPrimary, !state.busy) { AppUpdater.check(context) }
            }
        }
    }
}

/** Two ways to install the new version so that Android Auto keeps showing the app. */
@Composable
private fun AndroidAutoHelp(update: AppUpdateInfo, palette: MobilePalette) {
    val context = LocalContext.current
    val command = "adb install -r -i com.android.vending ${update.apkUrl.substringAfterLast('/')}"
    Text(
        text = AppStrings.tr(
            "After a normal update the app may disappear from Android Auto. To keep it there, use one of these instead of the Update button:",
            "Po zwykłej aktualizacji aplikacja może zniknąć z Android Auto. Żeby tam została, zamiast przycisku „Aktualizuj” użyj jednego z tych sposobów:",
        ),
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Medium,
        color = palette.accentAmber,
    )
    Text(
        text = AppStrings.tr(
            "On the phone: download the APK, then open AAEnabler and choose the file.",
            "W telefonie: pobierz APK, potem otwórz AAEnabler i wybierz ten plik.",
        ),
        fontSize = 13.sp,
        lineHeight = 18.sp,
        color = palette.textPrimary,
        modifier = Modifier.padding(top = 4.dp),
    )
    UpdateButton(AppStrings.tr("Download APK", "Pobierz APK"), palette.slotBg, palette.textPrimary, true) {
        // The browser saves it in Downloads, where AAEnabler can open it
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(update.apkUrl))) }
    }
    Text(
        text = AppStrings.tr(
            "From a computer: download the same file there and run:",
            "Z komputera: pobierz tam ten sam plik i uruchom:",
        ),
        fontSize = 13.sp,
        lineHeight = 18.sp,
        color = palette.textPrimary,
        modifier = Modifier.padding(top = 4.dp),
    )
    SelectionContainer {
        Text(
            text = command,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            fontFamily = FontFamily.Monospace,
            color = palette.textPrimary,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(palette.slotBg)
                .padding(12.dp),
        )
    }
}

@Composable
private fun UpdateButton(label: String, background: Color, color: Color, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .alpha(if (enabled) 1f else 0.45f)
            .clip(RoundedCornerShape(14.dp))
            .background(background)
            .clickable(enabled = enabled, onClick = onClick)
            .heightIn(min = 44.dp)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = color)
    }
}
