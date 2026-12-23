package io.github.hypertoolspro.pet

import io.github.hypertoolspro.R
import io.github.hypertoolspro.compose.theme.MAX_PET_WIDGET_GLASS_BLUR

internal val PET_WIDGET_GLASS_CARD_DARK = intArrayOf(
    R.drawable.pet_widget_glass_card_dark_l00,
    R.drawable.pet_widget_glass_card_dark_l01,
    R.drawable.pet_widget_glass_card_dark_l02,
    R.drawable.pet_widget_glass_card_dark_l03,
    R.drawable.pet_widget_glass_card_dark_l04,
    R.drawable.pet_widget_glass_card_dark_l05,
    R.drawable.pet_widget_glass_card_dark_l06,
    R.drawable.pet_widget_glass_card_dark_l07,
    R.drawable.pet_widget_glass_card_dark_l08,
    R.drawable.pet_widget_glass_card_dark_l09,
    R.drawable.pet_widget_glass_card_dark_l10,
    R.drawable.pet_widget_glass_card_dark_l11,
    R.drawable.pet_widget_glass_card_dark_l12,
    R.drawable.pet_widget_glass_card_dark_l13,
    R.drawable.pet_widget_glass_card_dark_l14,
    R.drawable.pet_widget_glass_card_dark_l15,
    R.drawable.pet_widget_glass_card_dark_l16,
    R.drawable.pet_widget_glass_card_dark_l17,
    R.drawable.pet_widget_glass_card_dark_l18,
    R.drawable.pet_widget_glass_card_dark_l19,
    R.drawable.pet_widget_glass_card_dark_l20,
)

internal val PET_WIDGET_GLASS_CARD_LIGHT = intArrayOf(
    R.drawable.pet_widget_glass_card_light_l00,
    R.drawable.pet_widget_glass_card_light_l01,
    R.drawable.pet_widget_glass_card_light_l02,
    R.drawable.pet_widget_glass_card_light_l03,
    R.drawable.pet_widget_glass_card_light_l04,
    R.drawable.pet_widget_glass_card_light_l05,
    R.drawable.pet_widget_glass_card_light_l06,
    R.drawable.pet_widget_glass_card_light_l07,
    R.drawable.pet_widget_glass_card_light_l08,
    R.drawable.pet_widget_glass_card_light_l09,
    R.drawable.pet_widget_glass_card_light_l10,
    R.drawable.pet_widget_glass_card_light_l11,
    R.drawable.pet_widget_glass_card_light_l12,
    R.drawable.pet_widget_glass_card_light_l13,
    R.drawable.pet_widget_glass_card_light_l14,
    R.drawable.pet_widget_glass_card_light_l15,
    R.drawable.pet_widget_glass_card_light_l16,
    R.drawable.pet_widget_glass_card_light_l17,
    R.drawable.pet_widget_glass_card_light_l18,
    R.drawable.pet_widget_glass_card_light_l19,
    R.drawable.pet_widget_glass_card_light_l20,
)

internal val PET_WIDGET_GLASS_BUTTON_DARK = intArrayOf(
    R.drawable.pet_widget_glass_button_dark_l00,
    R.drawable.pet_widget_glass_button_dark_l01,
    R.drawable.pet_widget_glass_button_dark_l02,
    R.drawable.pet_widget_glass_button_dark_l03,
    R.drawable.pet_widget_glass_button_dark_l04,
    R.drawable.pet_widget_glass_button_dark_l05,
    R.drawable.pet_widget_glass_button_dark_l06,
    R.drawable.pet_widget_glass_button_dark_l07,
    R.drawable.pet_widget_glass_button_dark_l08,
    R.drawable.pet_widget_glass_button_dark_l09,
    R.drawable.pet_widget_glass_button_dark_l10,
    R.drawable.pet_widget_glass_button_dark_l11,
    R.drawable.pet_widget_glass_button_dark_l12,
    R.drawable.pet_widget_glass_button_dark_l13,
    R.drawable.pet_widget_glass_button_dark_l14,
    R.drawable.pet_widget_glass_button_dark_l15,
    R.drawable.pet_widget_glass_button_dark_l16,
    R.drawable.pet_widget_glass_button_dark_l17,
    R.drawable.pet_widget_glass_button_dark_l18,
    R.drawable.pet_widget_glass_button_dark_l19,
    R.drawable.pet_widget_glass_button_dark_l20,
)

internal val PET_WIDGET_GLASS_BUTTON_LIGHT = intArrayOf(
    R.drawable.pet_widget_glass_button_light_l00,
    R.drawable.pet_widget_glass_button_light_l01,
    R.drawable.pet_widget_glass_button_light_l02,
    R.drawable.pet_widget_glass_button_light_l03,
    R.drawable.pet_widget_glass_button_light_l04,
    R.drawable.pet_widget_glass_button_light_l05,
    R.drawable.pet_widget_glass_button_light_l06,
    R.drawable.pet_widget_glass_button_light_l07,
    R.drawable.pet_widget_glass_button_light_l08,
    R.drawable.pet_widget_glass_button_light_l09,
    R.drawable.pet_widget_glass_button_light_l10,
    R.drawable.pet_widget_glass_button_light_l11,
    R.drawable.pet_widget_glass_button_light_l12,
    R.drawable.pet_widget_glass_button_light_l13,
    R.drawable.pet_widget_glass_button_light_l14,
    R.drawable.pet_widget_glass_button_light_l15,
    R.drawable.pet_widget_glass_button_light_l16,
    R.drawable.pet_widget_glass_button_light_l17,
    R.drawable.pet_widget_glass_button_light_l18,
    R.drawable.pet_widget_glass_button_light_l19,
    R.drawable.pet_widget_glass_button_light_l20,
)

internal const val PET_WIDGET_GLASS_LEVEL_COUNT = 21
internal const val PET_WIDGET_FIXED_GLASS_LEVEL = 0
internal const val PET_WIDGET_GLASS_LEVEL_STEP = 5
internal fun petWidgetGlassLevel(value: Long): Int {
    val step = (value.coerceIn(0, MAX_PET_WIDGET_GLASS_BLUR) / PET_WIDGET_GLASS_LEVEL_STEP).toInt()
    return step.coerceIn(0, PET_WIDGET_GLASS_LEVEL_COUNT - 1)
}
