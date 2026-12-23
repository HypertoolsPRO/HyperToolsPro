package io.github.hypertoolspro.compose.page.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.hypertoolspro.R
import io.github.hypertoolspro.compose.component.AppCard
import io.github.hypertoolspro.compose.component.DetailPage
import io.github.hypertoolspro.compose.component.PreferenceSlider
import io.github.hypertoolspro.compose.component.PreferenceSwitch
import io.github.hypertoolspro.compose.component.SectionTitle
import io.github.hypertoolspro.compose.data.FlutterPrefsRepository
import io.github.hypertoolspro.compose.data.rememberBooleanPreference
import io.github.hypertoolspro.compose.data.rememberLongPreference
import io.github.hypertoolspro.compose.theme.DEFAULT_TOP_BAR_GLASS_ENABLED
import io.github.hypertoolspro.compose.theme.DEFAULT_UI_GLASS_BLUR_RADIUS
import io.github.hypertoolspro.compose.theme.DEFAULT_UI_GLASS_TRANSPARENCY
import io.github.hypertoolspro.compose.theme.GlassPreferences
import io.github.hypertoolspro.compose.theme.LocalCardGlassSettings
import io.github.hypertoolspro.compose.theme.LocalNavigationBarGlassSettings
import io.github.hypertoolspro.compose.theme.LocalUiGlassSettings
import io.github.hypertoolspro.compose.theme.MAX_UI_GLASS_BLUR_RADIUS
import io.github.hypertoolspro.compose.theme.MAX_UI_GLASS_TRANSPARENCY
import io.github.hypertoolspro.compose.theme.DEFAULT_PET_WIDGET_GLASS_BLUR
import io.github.hypertoolspro.compose.theme.MAX_PET_WIDGET_GLASS_BLUR
import io.github.hypertoolspro.compose.theme.PREF_TOP_BAR_GLASS_ENABLED
import io.github.hypertoolspro.compose.theme.PREF_PET_WIDGET_GLASS_BLUR
import io.github.hypertoolspro.compose.theme.PREF_PET_WIDGET_GLASS_HOME
import io.github.hypertoolspro.compose.theme.PREF_PET_WIDGET_GLASS_ASSISTANT
import io.github.hypertoolspro.compose.theme.UiGlassSettings
import io.github.hypertoolspro.pet.PetWidgetProvider
import kotlin.math.roundToInt

@Composable
internal fun BlurEffectSettingsPage(prefs: FlutterPrefsRepository, onBack: () -> Unit) {
    val interfaceGlass = LocalUiGlassSettings.current
    val navigationBarGlass = LocalNavigationBarGlassSettings.current
    val cardGlass = LocalCardGlassSettings.current
    val topBarGlassEnabled = rememberBooleanPreference(
        prefs,
        PREF_TOP_BAR_GLASS_ENABLED,
        DEFAULT_TOP_BAR_GLASS_ENABLED,
    )
    val context = LocalContext.current
    val petHomeGlass = rememberBooleanPreference(prefs, PREF_PET_WIDGET_GLASS_HOME, false)
    val petAssistantGlass = rememberBooleanPreference(prefs, PREF_PET_WIDGET_GLASS_ASSISTANT, false)
    val petGlassBlur = rememberLongPreference(
        prefs,
        PREF_PET_WIDGET_GLASS_BLUR,
        DEFAULT_PET_WIDGET_GLASS_BLUR,
    )
    DetailPage(title = stringResource(R.string.blur_effect_settings), onBack = onBack) {
        // 顶栏只有开关，没有透明度 / 模糊半径调节。
        item {
            SectionTitle(stringResource(R.string.blur_effect_top_bar_section))
            AppCard(modifier = Modifier.fillMaxWidth()) {
                PreferenceSwitch(
                    title = stringResource(R.string.top_bar_glass_effect),
                    summary = null,
                    icon = null,
                    checked = topBarGlassEnabled.value,
                ) { enabled ->
                    topBarGlassEnabled.value = enabled
                    prefs.putBoolean(PREF_TOP_BAR_GLASS_ENABLED, enabled)
                }
            }
        }
        item {
            SectionTitle(stringResource(R.string.blur_effect_interface_section))
            AppCard(modifier = Modifier.fillMaxWidth()) {
                GlassSettingsControls(
                    prefs,
                    interfaceGlass,
                    GlassPreferences.Interface,
                    title = stringResource(R.string.ui_glass_effect),
                )
            }
        }
        item {
            SectionTitle(stringResource(R.string.blur_effect_navigation_bar_section))
            AppCard(modifier = Modifier.fillMaxWidth()) {
                GlassSettingsControls(
                    prefs,
                    navigationBarGlass,
                    GlassPreferences.NavigationBar,
                    title = stringResource(R.string.navigation_bar_glass_effect),
                )
            }
        }
        item {
            SectionTitle(stringResource(R.string.blur_effect_cards_section))
            AppCard(modifier = Modifier.fillMaxWidth()) {
                GlassSettingsControls(
                    prefs,
                    cardGlass,
                    GlassPreferences.Cards,
                    title = stringResource(R.string.card_glass_effect),
                    summary = stringResource(R.string.card_glass_effect_summary),
                )
            }
        }
        item {
            SectionTitle(stringResource(R.string.blur_effect_pet_widget_section))
            AppCard(modifier = Modifier.fillMaxWidth()) {
                PreferenceSwitch(
                    title = stringResource(R.string.pet_widget_home_glass),
                    summary = stringResource(R.string.pet_widget_glass_effect_summary),
                    icon = null,
                    checked = petHomeGlass.value,
                ) { enabled ->
                    petHomeGlass.value = enabled
                    prefs.putBoolean(PREF_PET_WIDGET_GLASS_HOME, enabled)
                    PetWidgetProvider.requestUpdate(context)
                }
                PreferenceSwitch(
                    title = stringResource(R.string.pet_widget_assistant_glass),
                    summary = stringResource(R.string.pet_widget_glass_effect_summary),
                    icon = null,
                    checked = petAssistantGlass.value,
                ) { enabled ->
                    petAssistantGlass.value = enabled
                    prefs.putBoolean(PREF_PET_WIDGET_GLASS_ASSISTANT, enabled)
                    PetWidgetProvider.requestUpdate(context)
                }
                if (petHomeGlass.value || petAssistantGlass.value) {
                    PreferenceSlider(
                        title = stringResource(R.string.pet_widget_card_blur),
                        summary = stringResource(R.string.pet_widget_card_blur_summary),
                        icon = null,
                        value = petGlassBlur.value.toFloat(),
                        valueText = stringResource(
                            R.string.percent_value,
                            petGlassBlur.value.toInt(),
                        ),
                        valueRange = 0f..MAX_PET_WIDGET_GLASS_BLUR.toFloat(),
                        steps = 19,
                        resetVisible = petGlassBlur.value != DEFAULT_PET_WIDGET_GLASS_BLUR,
                        onReset = {
                            petGlassBlur.value = DEFAULT_PET_WIDGET_GLASS_BLUR
                            prefs.putLong(PREF_PET_WIDGET_GLASS_BLUR, DEFAULT_PET_WIDGET_GLASS_BLUR)
                            PetWidgetProvider.requestUpdate(context)
                        },
                        onValueChange = {
                            petGlassBlur.value = it.roundToInt().toLong()
                                .coerceIn(0L, MAX_PET_WIDGET_GLASS_BLUR)
                        },
                        onValueChangeFinished = {
                            prefs.putLong(PREF_PET_WIDGET_GLASS_BLUR, petGlassBlur.value)
                            PetWidgetProvider.requestUpdate(context)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun GlassSettingsControls(
    prefs: FlutterPrefsRepository,
    glass: UiGlassSettings,
    preferences: GlassPreferences,
    title: String,
    summary: String? = null,
) {
    PreferenceSwitch(title = title, summary = summary, icon = null, checked = glass.enabled) { enabled ->
        glass.enabled = enabled
        prefs.putBoolean(preferences.enabledKey, enabled)
    }
    AnimatedVisibility(
        visible = glass.enabled,
        enter = expandVertically(),
        exit = shrinkVertically(),
    ) {
        Column {
            GlassParameterSliders(prefs, glass, preferences)
        }
    }
}

@Composable
private fun GlassParameterSliders(
    prefs: FlutterPrefsRepository,
    glass: UiGlassSettings,
    preferences: GlassPreferences,
) {
    PreferenceSlider(
        title = stringResource(R.string.transparency),
        icon = null,
        value = glass.transparency.toFloat(),
        valueText = "${glass.transparency}%",
        valueRange = 0f..MAX_UI_GLASS_TRANSPARENCY.toFloat(),
        steps = MAX_UI_GLASS_TRANSPARENCY.toInt() - 1,
        resetVisible = glass.transparency != DEFAULT_UI_GLASS_TRANSPARENCY,
        onReset = {
            glass.transparency = DEFAULT_UI_GLASS_TRANSPARENCY
            prefs.putLong(preferences.transparencyKey, DEFAULT_UI_GLASS_TRANSPARENCY)
        },
        onValueChange = { glass.transparency = it.roundToInt().toLong() },
        onValueChangeFinished = { prefs.putLong(preferences.transparencyKey, glass.transparency) },
    )
    PreferenceSlider(
        title = stringResource(R.string.ui_glass_blur_radius),
        icon = null,
        value = glass.blurRadius.toFloat(),
        valueText = "${glass.blurRadius} dp",
        valueRange = 0f..MAX_UI_GLASS_BLUR_RADIUS.toFloat(),
        steps = MAX_UI_GLASS_BLUR_RADIUS.toInt() - 1,
        resetVisible = glass.blurRadius != DEFAULT_UI_GLASS_BLUR_RADIUS,
        onReset = {
            glass.blurRadius = DEFAULT_UI_GLASS_BLUR_RADIUS
            prefs.putLong(preferences.blurRadiusKey, DEFAULT_UI_GLASS_BLUR_RADIUS)
        },
        onValueChange = { glass.blurRadius = it.roundToInt().toLong() },
        onValueChangeFinished = { prefs.putLong(preferences.blurRadiusKey, glass.blurRadius) },
    )
}
