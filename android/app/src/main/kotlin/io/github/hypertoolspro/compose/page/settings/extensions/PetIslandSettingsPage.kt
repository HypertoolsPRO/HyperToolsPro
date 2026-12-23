package io.github.hypertoolspro.compose.page.settings.extensions

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.hypertoolspro.R
import io.github.hypertoolspro.XposedPrefsSyncApp
import io.github.hypertoolspro.compose.component.AppCard
import io.github.hypertoolspro.compose.component.DetailPage
import io.github.hypertoolspro.compose.component.FixedIslandWidthPreference
import io.github.hypertoolspro.compose.component.IslandSettingsVisibility
import io.github.hypertoolspro.compose.component.PreferenceDropdown
import io.github.hypertoolspro.compose.component.PreferenceSlider
import io.github.hypertoolspro.compose.component.PreferenceSwitch
import io.github.hypertoolspro.compose.component.SettingsActionWithArrow
import io.github.hypertoolspro.compose.data.FlutterPrefsRepository
import io.github.hypertoolspro.compose.data.rememberBooleanPreference
import io.github.hypertoolspro.compose.data.rememberLongPreference
import io.github.hypertoolspro.compose.data.rememberStringPreference
import io.github.hypertoolspro.pet.CatDenSettings
import io.github.hypertoolspro.pet.PetIslandNotification
import io.github.hypertoolspro.pet.PetSceneRuntime
import io.github.hypertoolspro.pet.isPetModelId
import io.github.hypertoolspro.utils.IslandWidthPreferences
import io.github.hypertoolspro.utils.IslandWidthTarget

@Composable
internal fun PetIslandSettingsPage(
    prefs: FlutterPrefsRepository,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val modelId by rememberStringPreference(prefs, CatDenSettings.MODEL_ID, "")
    val show = rememberBooleanPreference(
        prefs, CatDenSettings.SHOW_ON_ISLAND, CatDenSettings.SHOW_ON_ISLAND_DEFAULT,
    )
    val quiet = rememberBooleanPreference(prefs, CatDenSettings.QUIET, CatDenSettings.QUIET_DEFAULT)
    val ignoreTerrain = rememberBooleanPreference(
        prefs, CatDenSettings.IGNORE_TERRAIN, CatDenSettings.IGNORE_TERRAIN_DEFAULT,
    )
    val refreshRate = rememberLongPreference(
        prefs, CatDenSettings.REFRESH_RATE, CatDenSettings.REFRESH_RATE_DEFAULT.toLong(),
    )
    var refreshDraft by remember { mutableFloatStateOf(refreshRate.value.toFloat()) }
    LaunchedEffect(refreshRate.value) { refreshDraft = refreshRate.value.toFloat() }
    val separateTransparency = rememberLongPreference(
        prefs,
        CatDenSettings.SEPARATE_ISLAND_TRANSPARENCY,
        CatDenSettings.SEPARATE_ISLAND_TRANSPARENCY_DEFAULT.toLong(),
    )
    var transparencyDraft by remember {
        mutableFloatStateOf(separateTransparency.value.toFloat())
    }
    LaunchedEffect(separateTransparency.value) {
        transparencyDraft = separateTransparency.value.toFloat()
    }
    val mode = rememberStringPreference(prefs, CatDenSettings.DISPLAY_MODE, CatDenSettings.KEEP)
    val expandable = rememberBooleanPreference(
        prefs, CatDenSettings.EXPANDABLE, CatDenSettings.EXPANDABLE_DEFAULT,
    )
    val hideOnLockScreen = rememberBooleanPreference(
        prefs,
        CatDenSettings.HIDE_ON_LOCKSCREEN,
        CatDenSettings.HIDE_ON_LOCKSCREEN_DEFAULT,
    )
    val showNotificationCenter = rememberBooleanPreference(
        prefs,
        CatDenSettings.SHOW_NOTIFICATION_CENTER,
        CatDenSettings.SHOW_NOTIFICATION_CENTER_DEFAULT,
    )
    val separate = CatDenSettings.displayMode(mode.value) == CatDenSettings.SEPARATE
    val island = prefs.keepIslandSettings()
    var showScenes by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        XposedPrefsSyncApp.requestRemoteSync(context)
        PetIslandNotification.refresh(context)
    }

    if (showScenes) {
        PetScenePage(prefs, onBack = { showScenes = false })
        return
    }

    DetailPage(title = stringResource(R.string.pet_island_entry_title), onBack = onBack) {
        item {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                PreferenceSwitch(
                    title = stringResource(R.string.cat_den_show),
                    summary = stringResource(
                        when {
                            !isPetModelId(modelId) -> R.string.pet_model_empty_hint
                            separate -> R.string.pet_display_separate_hint
                            island.masterEnabled && island.defaultProfile.islandEnabled -> R.string.cat_den_show_hint
                            else -> R.string.cat_den_enable_island
                        },
                    ),
                    icon = null,
                    checked = show.value,
                    onCheckedChange = { enabled ->
                        show.value = enabled
                        prefs.putBoolean(CatDenSettings.SHOW_ON_ISLAND, enabled)
                        XposedPrefsSyncApp.requestRemoteSync(context)
                        PetIslandNotification.refresh(context)
                        PetSceneRuntime.requestRecompute(context)
                    },
                )
                PreferenceDropdown(
                    title = stringResource(R.string.pet_display_mode),
                    summary = null,
                    icon = null,
                    items = listOf(
                        stringResource(R.string.pet_display_keep),
                        stringResource(R.string.pet_display_separate),
                    ),
                    selectedIndex = if (separate) 1 else 0,
                    enabled = show.value,
                    onSelectedIndexChange = { index ->
                        val value = if (index == 1) CatDenSettings.SEPARATE else CatDenSettings.KEEP
                        mode.value = value
                        prefs.putString(CatDenSettings.DISPLAY_MODE, value)
                        XposedPrefsSyncApp.requestRemoteSync(context)
                        PetIslandNotification.refresh(context)
                        PetSceneRuntime.requestRecompute(context)
                    },
                )
                if (separate) {
                    PreferenceSwitch(
                        title = stringResource(R.string.pet_display_expandable),
                        summary = stringResource(R.string.pet_display_expandable_hint),
                        icon = null,
                        checked = expandable.value,
                        enabled = show.value,
                        onCheckedChange = { enabled ->
                            expandable.value = enabled
                            prefs.putBoolean(CatDenSettings.EXPANDABLE, enabled)
                        },
                    )
                }
                if (separate && expandable.value) {
                    Column(modifier = Modifier.fillMaxWidth().padding(start = 16.dp)) {
                        PreferenceSwitch(
                            title = stringResource(R.string.pet_display_hide_on_lockscreen),
                            summary = stringResource(R.string.pet_display_hide_on_lockscreen_hint),
                            icon = null,
                            checked = hideOnLockScreen.value,
                            enabled = show.value,
                            onCheckedChange = { enabled ->
                                hideOnLockScreen.value = enabled
                                prefs.putBoolean(CatDenSettings.HIDE_ON_LOCKSCREEN, enabled)
                                XposedPrefsSyncApp.requestRemoteSync(context)
                                PetIslandNotification.refresh(context)
                            },
                        )
                        PreferenceSwitch(
                            title = stringResource(R.string.pet_display_show_notification_center),
                            summary = stringResource(R.string.pet_display_show_notification_center_hint),
                            icon = null,
                            checked = showNotificationCenter.value,
                            enabled = show.value,
                            onCheckedChange = { enabled ->
                                showNotificationCenter.value = enabled
                                prefs.putBoolean(CatDenSettings.SHOW_NOTIFICATION_CENTER, enabled)
                                XposedPrefsSyncApp.requestRemoteSync(context)
                                PetIslandNotification.refresh(context)
                            },
                        )
                    }
                }
                val separateEnabled = separate && show.value
                val fixedWidthEnabled by rememberBooleanPreference(
                    prefs, CatDenSettings.FIXED_WIDTH_ENABLED, false,
                )
                val fixedWidth by rememberLongPreference(
                    prefs, CatDenSettings.FIXED_WIDTH, IslandWidthPreferences.DEFAULT_DP.toLong(),
                )
                IslandSettingsVisibility(visible = separateEnabled) {
                    Column {
                        FixedIslandWidthPreference(
                            title = R.string.pet_display_fixed_width_enabled,
                            target = IslandWidthTarget.PET,
                            checked = fixedWidthEnabled,
                            widthDp = IslandWidthPreferences.clamp(fixedWidth),
                            onCheckedChange = {
                                if (separateEnabled) prefs.putBoolean(CatDenSettings.FIXED_WIDTH_ENABLED, it)
                            },
                            onWidthChange = {
                                if (separateEnabled) prefs.putLong(CatDenSettings.FIXED_WIDTH, it.toLong())
                            },
                        )
                    }
                }
                if (separate) {
                    PreferenceSlider(
                        title = stringResource(R.string.cat_den_separate_island_transparency),
                        summary = stringResource(
                            R.string.cat_den_separate_island_transparency_hint,
                        ),
                        icon = null,
                        value = transparencyDraft,
                        valueText = stringResource(
                            R.string.percent_value,
                            transparencyDraft.toInt(),
                        ),
                        valueRange = 0f..CatDenSettings.SEPARATE_ISLAND_TRANSPARENCY_MAX.toFloat(),
                        steps = CatDenSettings.SEPARATE_ISLAND_TRANSPARENCY_MAX - 1,
                        resetVisible = transparencyDraft.toInt() !=
                            CatDenSettings.SEPARATE_ISLAND_TRANSPARENCY_DEFAULT,
                        onReset = {
                            transparencyDraft = 0f
                            separateTransparency.value = 0L
                            prefs.remove(CatDenSettings.SEPARATE_ISLAND_TRANSPARENCY)
                            XposedPrefsSyncApp.requestRemoteSync(context)
                        },
                        onValueChange = { transparencyDraft = it },
                        onValueChangeFinished = {
                            val value = transparencyDraft.toLong().coerceIn(
                                0L,
                                CatDenSettings.SEPARATE_ISLAND_TRANSPARENCY_MAX.toLong(),
                            )
                            separateTransparency.value = value
                            if (value == 0L) {
                                prefs.remove(CatDenSettings.SEPARATE_ISLAND_TRANSPARENCY)
                            } else {
                                prefs.putLong(
                                    CatDenSettings.SEPARATE_ISLAND_TRANSPARENCY,
                                    value,
                                )
                            }
                            XposedPrefsSyncApp.requestRemoteSync(context)
                        },
                    )
                }
                PreferenceSwitch(
                    title = stringResource(R.string.cat_den_quiet),
                    summary = stringResource(R.string.cat_den_quiet_hint),
                    icon = null,
                    checked = quiet.value,
                    enabled = show.value,
                    onCheckedChange = { enabled ->
                        quiet.value = enabled
                        prefs.putBoolean(CatDenSettings.QUIET, enabled)
                    },
                )
                PreferenceSwitch(
                    title = stringResource(R.string.cat_den_ignore_terrain),
                    summary = stringResource(R.string.cat_den_ignore_terrain_hint),
                    icon = null,
                    checked = ignoreTerrain.value,
                    enabled = show.value,
                    onCheckedChange = { enabled ->
                        ignoreTerrain.value = enabled
                        prefs.putBoolean(CatDenSettings.IGNORE_TERRAIN, enabled)
                        XposedPrefsSyncApp.requestRemoteSync(context)
                    },
                )
                PreferenceSlider(
                    title = stringResource(R.string.cat_den_refresh_rate),
                    summary = stringResource(R.string.cat_den_refresh_rate_hint),
                    icon = null,
                    value = refreshDraft,
                    valueText = if (refreshDraft.toInt() == 0) {
                        stringResource(R.string.follow_system)
                    } else {
                        stringResource(R.string.fps_value, refreshDraft.toInt())
                    },
                    valueRange = 0f..CatDenSettings.REFRESH_RATE_MAX.toFloat(),
                    steps = CatDenSettings.REFRESH_RATE_MAX - 1,
                    resetVisible = refreshDraft.toInt() != CatDenSettings.REFRESH_RATE_DEFAULT,
                    onReset = {
                        refreshDraft = CatDenSettings.REFRESH_RATE_DEFAULT.toFloat()
                        refreshRate.value = CatDenSettings.REFRESH_RATE_DEFAULT.toLong()
                        prefs.remove(CatDenSettings.REFRESH_RATE)
                        XposedPrefsSyncApp.requestRemoteSync(context)
                    },
                    onValueChange = { refreshDraft = it },
                    onValueChangeFinished = {
                        val value = refreshDraft.toLong().coerceIn(
                            0L, CatDenSettings.REFRESH_RATE_MAX.toLong(),
                        )
                        refreshRate.value = value
                        if (value == 0L) prefs.remove(CatDenSettings.REFRESH_RATE) else {
                            prefs.putLong(CatDenSettings.REFRESH_RATE, value)
                        }
                        XposedPrefsSyncApp.requestRemoteSync(context)
                    },
                )
            }
        }
        if (separate) {
            item {
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    SettingsActionWithArrow(
                        title = stringResource(R.string.pet_scene_manage),
                        summary = stringResource(R.string.pet_scene_manage_summary),
                        onClick = { showScenes = true },
                    )
                }
            }
        }
    }
}
