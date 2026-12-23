package io.github.hypertoolspro.compose.page.settings.extensions

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.hypertoolspro.R
import io.github.hypertoolspro.XposedPrefsSyncApp
import io.github.hypertoolspro.compose.component.AppCard
import io.github.hypertoolspro.compose.component.DetailPage
import io.github.hypertoolspro.compose.component.PreferenceDropdown
import io.github.hypertoolspro.compose.component.PreferenceSwitch
import io.github.hypertoolspro.compose.component.SettingsActionWithArrow
import io.github.hypertoolspro.compose.data.FlutterPrefsRepository
import io.github.hypertoolspro.compose.data.rememberBooleanPreference
import io.github.hypertoolspro.compose.data.rememberStringPreference
import io.github.hypertoolspro.pet.CatDenSettings
import io.github.hypertoolspro.pet.PetIslandNotification
import io.github.hypertoolspro.pet.PetSceneRuntime
import io.github.hypertoolspro.pet.isPetModelId

private enum class PetIslandPage { Main, SeparateSettings, ModelSelection }

@Composable
internal fun PetIslandSettingsPage(
    prefs: FlutterPrefsRepository,
    onBack: () -> Unit,
) {
    var page by remember { mutableStateOf(PetIslandPage.Main) }
    AnimatedContent(
        targetState = page,
        transitionSpec = {
            if (targetState != PetIslandPage.Main) {
                (slideInHorizontally(tween(300, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(300))) togetherWith
                    (slideOutHorizontally(tween(300, easing = FastOutSlowInEasing)) { -it / 3 } + fadeOut(tween(200)))
            } else {
                (slideInHorizontally(tween(300, easing = FastOutSlowInEasing)) { -it / 3 } + fadeIn(tween(300))) togetherWith
                    (slideOutHorizontally(tween(300, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(200)))
            }
        },
        label = "petIslandPage",
        modifier = Modifier.fillMaxSize(),
    ) { current ->
        when (current) {
            PetIslandPage.Main -> PetIslandMainPage(
                prefs = prefs,
                onBack = onBack,
                onOpenSeparateSettings = { page = PetIslandPage.SeparateSettings },
                onOpenModelSelection = { page = PetIslandPage.ModelSelection },
            )
            PetIslandPage.SeparateSettings -> PetSeparateIslandSettingsPage(
                prefs = prefs,
                onBack = { page = PetIslandPage.Main },
            )
            PetIslandPage.ModelSelection -> PetScenePage(
                prefs = prefs,
                onBack = { page = PetIslandPage.Main },
            )
        }
    }
}

@Composable
private fun PetIslandMainPage(
    prefs: FlutterPrefsRepository,
    onBack: () -> Unit,
    onOpenSeparateSettings: () -> Unit,
    onOpenModelSelection: () -> Unit,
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
    val mode = rememberStringPreference(prefs, CatDenSettings.DISPLAY_MODE, CatDenSettings.KEEP)
    val separate = CatDenSettings.displayMode(mode.value) == CatDenSettings.SEPARATE
    val island = prefs.keepIslandSettings()
    LaunchedEffect(Unit) {
        XposedPrefsSyncApp.requestRemoteSync(context)
        PetIslandNotification.refresh(context)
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
            }
        }
        if (separate) {
            item {
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    SettingsActionWithArrow(
                        title = stringResource(R.string.pet_separate_settings),
                        summary = stringResource(R.string.pet_separate_settings_summary),
                        onClick = onOpenSeparateSettings,
                    )
                }
            }
            item {
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    SettingsActionWithArrow(
                        title = stringResource(R.string.pet_scene_manage),
                        summary = stringResource(R.string.pet_scene_manage_summary),
                        onClick = onOpenModelSelection,
                    )
                }
            }
        }
    }
}
