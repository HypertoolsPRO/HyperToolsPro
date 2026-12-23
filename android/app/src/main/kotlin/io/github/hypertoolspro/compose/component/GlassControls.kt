package io.github.hypertoolspro.compose.component

import androidx.compose.runtime.Composable
import io.github.hypertoolspro.compose.theme.LocalCardGlassSettings
import io.github.hypertoolspro.compose.theme.LocalGlassEffectsEnabled
import io.github.hypertoolspro.compose.theme.LocalUiGlassSettings
import top.yukonga.miuix.kmp.basic.CheckboxColors
import top.yukonga.miuix.kmp.basic.CheckboxDefaults
import top.yukonga.miuix.kmp.basic.RadioButtonColors
import top.yukonga.miuix.kmp.basic.RadioButtonDefaults
import top.yukonga.miuix.kmp.basic.SliderColors
import top.yukonga.miuix.kmp.basic.SliderDefaults
import top.yukonga.miuix.kmp.basic.SwitchColors
import top.yukonga.miuix.kmp.basic.SwitchDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Controls that sit on blurred surfaces need translucent tracks/backgrounds;
 * otherwise their opaque fills hide the blur directly behind them.
 */
@Composable
internal fun glassControlsActive(): Boolean =
    LocalGlassEffectsEnabled.current &&
        (LocalUiGlassSettings.current.enabled || LocalCardGlassSettings.current.enabled)

@Composable
internal fun appSwitchColors(): SwitchColors {
    if (!glassControlsActive()) return SwitchDefaults.switchColors()
    val scheme = MiuixTheme.colorScheme
    return SwitchDefaults.switchColors(
        checkedTrackColor = scheme.primary.copy(alpha = 0.72f),
        uncheckedTrackColor = scheme.secondary.copy(alpha = 0.50f),
        disabledCheckedTrackColor = scheme.disabledPrimary.copy(alpha = 0.58f),
        disabledUncheckedTrackColor = scheme.disabledSecondary.copy(alpha = 0.36f),
    )
}

@Composable
internal fun appCheckboxColors(): CheckboxColors {
    if (!glassControlsActive()) return CheckboxDefaults.checkboxColors()
    val scheme = MiuixTheme.colorScheme
    return CheckboxDefaults.checkboxColors(
        checkedBackgroundColor = scheme.primary.copy(alpha = 0.74f),
        uncheckedBackgroundColor = scheme.secondary.copy(alpha = 0.48f),
        disabledCheckedBackgroundColor = scheme.disabledPrimary.copy(alpha = 0.58f),
        disabledUncheckedBackgroundColor = scheme.disabledSecondary.copy(alpha = 0.36f),
    )
}

@Composable
internal fun appSliderColors(): SliderColors {
    if (!glassControlsActive()) return SliderDefaults.sliderColors()
    val scheme = MiuixTheme.colorScheme
    return SliderDefaults.sliderColors(
        foregroundColor = scheme.primary.copy(alpha = 0.86f),
        backgroundColor = scheme.secondary.copy(alpha = 0.34f),
        thumbColor = scheme.primary,
        disabledForegroundColor = scheme.disabledPrimary.copy(alpha = 0.6f),
        disabledBackgroundColor = scheme.disabledSecondary.copy(alpha = 0.3f),
        disabledThumbColor = scheme.disabledPrimary.copy(alpha = 0.7f),
        keyPointColor = scheme.primary.copy(alpha = 0.6f),
        keyPointForegroundColor = scheme.onPrimary.copy(alpha = 0.92f),
    )
}

@Composable
internal fun appRadioButtonColors(): RadioButtonColors {
    if (!glassControlsActive()) return RadioButtonDefaults.radioButtonColors()
    val scheme = MiuixTheme.colorScheme
    return RadioButtonDefaults.radioButtonColors(
        selectedColor = scheme.primary.copy(alpha = 0.84f),
        disabledSelectedColor = scheme.disabledPrimary.copy(alpha = 0.55f),
    )
}
