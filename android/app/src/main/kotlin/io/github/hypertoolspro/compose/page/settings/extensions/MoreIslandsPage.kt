package io.github.hypertoolspro.compose.page.settings.extensions

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.hypertoolspro.R
import io.github.hypertoolspro.compose.component.AppCard
import io.github.hypertoolspro.compose.component.DetailPage
import io.github.hypertoolspro.compose.component.SettingsActionWithArrow
import io.github.hypertoolspro.compose.data.FlutterPrefsRepository
import io.github.hypertoolspro.compose.data.rememberBooleanPreference
import io.github.hypertoolspro.pet.CatDenSettings
import io.github.hypertoolspro.utils.PrivacyIslandOptions

private data class IslandEntry(
    val detail: ExtensionSettingsDetail,
    val title: Int,
    val enabledKey: String,
    val summary: Int,
)

private val islandEntries = listOf(
    IslandEntry(
        ExtensionSettingsDetail.PetIsland, R.string.pet_island_entry_title, CatDenSettings.SHOW_ON_ISLAND,
        R.string.pet_island_entry_summary,
    ),
    IslandEntry(
        ExtensionSettingsDetail.Bluetooth, R.string.bluetooth_island, KEY_BLUETOOTH_ISLAND,
        R.string.ext_bluetooth_summary,
    ),
    IslandEntry(
        ExtensionSettingsDetail.HeartRate, R.string.heart_rate_island, KEY_HEART_RATE_ISLAND,
        R.string.ext_heart_rate_summary,
    ),
    IslandEntry(
        ExtensionSettingsDetail.VolumeIsland, R.string.volume_island, KEY_VOLUME_ISLAND,
        R.string.ext_volume_island_summary,
    ),
    IslandEntry(
        ExtensionSettingsDetail.Charge, R.string.charge_island, KEY_CHARGE_ISLAND,
        R.string.ext_charge_summary,
    ),
    IslandEntry(
        ExtensionSettingsDetail.FaceUnlock, R.string.face_unlock_island, KEY_FACE_UNLOCK_ISLAND,
        R.string.ext_face_summary,
    ),
    IslandEntry(
        ExtensionSettingsDetail.MusicIslandSpectrum, R.string.music_island, KEY_MUSIC_ISLAND_SPECTRUM,
        R.string.ext_spectrum_summary,
    ),
    IslandEntry(
        ExtensionSettingsDetail.PrivacyIsland, R.string.keep_island_privacy_hint, PrivacyIslandOptions.ENABLED_KEY,
        R.string.ext_privacy_island_summary,
    ),
    IslandEntry(
        ExtensionSettingsDetail.ClipboardIsland, R.string.ext_clipboard_island, KEY_CLIPBOARD_TOAST_CONVERSION,
        R.string.ext_clipboard_island_summary,
    ),
    IslandEntry(
        ExtensionSettingsDetail.ScreenRecorder, R.string.screen_recording_island, KEY_SCREEN_RECORDER_ISLAND,
        R.string.ext_screen_recording_island_summary,
    ),
)

@Composable
internal fun MoreIslandsPage(
    prefs: FlutterPrefsRepository,
    onOpenDetail: (ExtensionSettingsDetail) -> Unit,
    onBack: () -> Unit,
) {
    DetailPage(title = stringResource(R.string.more_islands), onBack = onBack) {
        item {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                islandEntries.forEach { island ->
                    val enabled = rememberBooleanPreference(prefs, island.enabledKey, false).value
                    val status = stringResource(if (enabled) R.string.state_enabled else R.string.state_disabled)
                    SettingsActionWithArrow(
                        title = stringResource(island.title),
                        summary = stringResource(island.summary, status),
                        onClick = { onOpenDetail(island.detail) },
                    )
                }
            }
        }
    }
}
