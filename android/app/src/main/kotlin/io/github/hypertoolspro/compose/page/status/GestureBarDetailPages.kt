package io.github.hypertoolspro.compose.page.status

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import com.dsh.pillmaster.Cfg
import io.github.hypertoolspro.AppTextUi
import io.github.hypertoolspro.compose.component.AppCard
import io.github.hypertoolspro.compose.component.ColorPaletteDialog
import io.github.hypertoolspro.compose.component.DetailPage
import io.github.hypertoolspro.compose.component.PreferenceDropdown
import io.github.hypertoolspro.compose.component.PreferenceSlider
import io.github.hypertoolspro.compose.component.PreferenceSwitch
import io.github.hypertoolspro.compose.component.SettingsActionWithArrow
import io.github.hypertoolspro.compose.component.imageVector
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Tune

@Composable
internal fun GestureAppearancePage(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = remember { LegacyStatusGestureState(context) }
    val cfg = scope.cfg
    val defaults = remember { Cfg() }
    var showCustomColor by remember { mutableStateOf(false) }

    DisposableEffect(Unit) { onDispose { scope.flush() } }

    DetailPage(
        title = AppTextUi.tr("外观"),
        onBack = {
            scope.flush()
            onBack()
        },
    ) {
        item {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                PreferenceDropdown(
                    title = AppTextUi.tr("小白条颜色"),
                    summary = AppTextUi.tr("官方颜色跟随系统反色；取色使用自选颜色"),
                    icon = null,
                    items = listOf(AppTextUi.tr("官方颜色"), AppTextUi.tr("取色")),
                    selectedIndex = cfg.pillColor.coerceIn(0, 1),
                    onSelectedIndexChange = { value ->
                        scope.update { it.pillColor = value }
                    },
                )
                if (cfg.pillColor == Cfg.PILL_CUSTOM) {
                    SettingsActionWithArrow(
                        title = AppTextUi.tr("自定义颜色"),
                        summary = String.format("#%06X", cfg.pillCustomColor and 0xFFFFFF),
                        icon = MiuixIcons.Symbol.Tune.imageVector,
                        onClick = { showCustomColor = true },
                    )
                    if (showCustomColor) {
                        ColorPaletteDialog(
                            show = true,
                            title = AppTextUi.tr("自定义颜色"),
                            initialColor = Color(cfg.pillCustomColor),
                            onDismiss = { showCustomColor = false },
                            onSave = { color ->
                                scope.update {
                                    it.pillCustomColor = color.toArgb()
                                    it.pillColor = Cfg.PILL_CUSTOM
                                }
                                showCustomColor = false
                            },
                        )
                    }
                }
                PreferenceSlider(
                    title = AppTextUi.tr("不透明度"),
                    icon = null,
                    value = cfg.alpha.toFloat(),
                    valueText = "${cfg.alpha}%",
                    valueRange = 1f..120f,
                    steps = 118,
                    resetVisible = cfg.alpha != defaults.alpha,
                    onReset = {
                        scope.update { it.alpha = defaults.alpha }
                    },
                    onValueChange = { value -> scope.edit { it.alpha = value.toInt() } },
                    onValueChangeFinished = { scope.commit() },
                )
                PreferenceSlider(
                    title = AppTextUi.tr("长度"),
                    icon = null,
                    value = cfg.lenScale.toFloat(),
                    valueText = "${cfg.lenScale}%",
                    valueRange = 40f..240f,
                    steps = 199,
                    resetVisible = cfg.lenScale != defaults.lenScale,
                    onReset = {
                        scope.update { it.lenScale = defaults.lenScale }
                    },
                    onValueChange = { value -> scope.edit { it.lenScale = value.toInt() } },
                    onValueChangeFinished = { scope.commit() },
                )
                PreferenceSlider(
                    title = AppTextUi.tr("小白条粗细"),
                    icon = null,
                    value = cfg.handleHeightDp.toFloat(),
                    valueText = "${cfg.handleHeightDp} dp",
                    valueRange = 2f..16f,
                    steps = 13,
                    resetVisible = cfg.handleHeightDp != defaults.handleHeightDp,
                    onReset = {
                        scope.update { it.handleHeightDp = defaults.handleHeightDp }
                    },
                    onValueChange = { value -> scope.edit { it.handleHeightDp = value.toInt() } },
                    onValueChangeFinished = { scope.commit() },
                )
                PreferenceDropdown(
                    title = AppTextUi.tr("小横条样式"),
                    summary = null,
                    icon = null,
                    items = listOf(AppTextUi.tr("单段"), AppTextUi.tr("三段")),
                    selectedIndex = if (cfg.pillSegments == 3) 1 else 0,
                    onSelectedIndexChange = { value ->
                        scope.update { it.pillSegments = if (value == 1) 3 else 1 }
                    },
                )
                PreferenceSlider(
                    title = AppTextUi.tr("三段·中间长度"),
                    icon = null,
                    value = cfg.segMiddle.toFloat(),
                    valueText = "${cfg.segMiddle}%",
                    valueRange = 20f..200f,
                    steps = 179,
                    resetVisible = cfg.segMiddle != defaults.segMiddle,
                    onReset = {
                        scope.update { it.segMiddle = defaults.segMiddle }
                    },
                    onValueChange = { value -> scope.edit { it.segMiddle = value.toInt() } },
                    onValueChangeFinished = { scope.commit() },
                )
                PreferenceSlider(
                    title = AppTextUi.tr("三段·间隔"),
                    icon = null,
                    value = cfg.segGapDp.toFloat(),
                    valueText = "${cfg.segGapDp} dp",
                    valueRange = 0f..20f,
                    steps = 19,
                    resetVisible = cfg.segGapDp != defaults.segGapDp,
                    onReset = {
                        scope.update { it.segGapDp = defaults.segGapDp }
                    },
                    onValueChange = { value -> scope.edit { it.segGapDp = value.toInt() } },
                    onValueChangeFinished = { scope.commit() },
                )
            }
        }
    }
}

@Composable
internal fun GestureTouchAnimationPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = remember { LegacyStatusGestureState(context) }
    val cfg = scope.cfg
    val defaults = remember { Cfg() }

    DisposableEffect(Unit) { onDispose { scope.flush() } }

    DetailPage(
        title = AppTextUi.tr("触摸唤醒与动画"),
        onBack = {
            scope.flush()
            onBack()
        },
    ) {
        item {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                PreferenceSlider(
                    title = AppTextUi.tr("唤醒范围"),
                    summary = AppTextUi.tr("距屏幕底部多少 dp 内算手势区"),
                    icon = null,
                    value = cfg.wakeZoneDp.toFloat(),
                    valueText = "${cfg.wakeZoneDp} dp",
                    valueRange = 8f..64f,
                    steps = 55,
                    resetVisible = cfg.wakeZoneDp != defaults.wakeZoneDp,
                    onReset = {
                        scope.update { it.wakeZoneDp = defaults.wakeZoneDp }
                    },
                    onValueChange = { value ->
                        scope.edit { it.wakeZoneDp = value.toInt() }
                    },
                    onValueChangeFinished = { scope.commit() },
                )
                PreferenceSwitch(
                    title = AppTextUi.tr("触摸唤醒"),
                    summary = AppTextUi.tr("触摸底部手势区临时显示"),
                    icon = null,
                    checked = cfg.touchReveal,
                    onCheckedChange = { value ->
                        scope.update { it.touchReveal = value }
                    },
                )
                PreferenceSwitch(
                    title = AppTextUi.tr("切换活动时重新显示"),
                    summary = AppTextUi.tr("仅切换应用时重新计时"),
                    icon = null,
                    checked = cfg.autoHideOnActivity,
                    onCheckedChange = { value ->
                        scope.update { it.autoHideOnActivity = value }
                    },
                )
                PreferenceSwitch(
                    title = AppTextUi.tr("滑动跟随动画"),
                    summary = AppTextUi.tr("拖动时跟随手指，松手回弹"),
                    icon = null,
                    checked = cfg.motion,
                    onCheckedChange = { value ->
                        scope.update { it.motion = value }
                    },
                )
                PreferenceSlider(
                    title = AppTextUi.tr("回弹延迟"),
                    icon = null,
                    value = cfg.motionHoldMs.toFloat(),
                    valueText = "${cfg.motionHoldMs} ms",
                    valueRange = 0f..1000f,
                    steps = 999,
                    resetVisible = cfg.motionHoldMs != defaults.motionHoldMs,
                    onReset = {
                        scope.update { it.motionHoldMs = defaults.motionHoldMs }
                    },
                    onValueChange = { value -> scope.edit { it.motionHoldMs = value.toInt() } },
                    onValueChangeFinished = { scope.commit() },
                )
                PreferenceSlider(
                    title = AppTextUi.tr("跟随幅度"),
                    icon = null,
                    value = cfg.motionScale.toFloat(),
                    valueText = "${cfg.motionScale}%",
                    valueRange = 0f..100f,
                    steps = 99,
                    resetVisible = cfg.motionScale != defaults.motionScale,
                    onReset = {
                        scope.update { it.motionScale = defaults.motionScale }
                    },
                    onValueChange = { value -> scope.edit { it.motionScale = value.toInt() } },
                    onValueChangeFinished = { scope.commit() },
                )
                PreferenceSlider(
                    title = AppTextUi.tr("跟随范围"),
                    icon = null,
                    value = cfg.motionRangeDp.toFloat(),
                    valueText = "${cfg.motionRangeDp} dp",
                    valueRange = 0f..6f,
                    steps = 5,
                    resetVisible = cfg.motionRangeDp != defaults.motionRangeDp,
                    onReset = {
                        scope.update { it.motionRangeDp = defaults.motionRangeDp }
                    },
                    onValueChange = { value -> scope.edit { it.motionRangeDp = value.toInt() } },
                    onValueChangeFinished = { scope.commit() },
                )
                PreferenceSlider(
                    title = AppTextUi.tr("回弹速度"),
                    icon = null,
                    value = cfg.motionReturn.toFloat(),
                    valueText = "${cfg.motionReturn}%",
                    valueRange = 25f..400f,
                    steps = 374,
                    resetVisible = cfg.motionReturn != defaults.motionReturn,
                    onReset = {
                        scope.update { it.motionReturn = defaults.motionReturn }
                    },
                    onValueChange = { value -> scope.edit { it.motionReturn = value.toInt() } },
                    onValueChangeFinished = { scope.commit() },
                )
                PreferenceSlider(
                    title = AppTextUi.tr("自动隐藏时间"),
                    icon = null,
                    value = cfg.autoHideMs.toFloat(),
                    valueText = "${cfg.autoHideMs} ms",
                    valueRange = 500f..10000f,
                    steps = 9499,
                    resetVisible = cfg.autoHideMs != defaults.autoHideMs,
                    onReset = {
                        scope.update { it.autoHideMs = defaults.autoHideMs }
                    },
                    onValueChange = { value -> scope.edit { it.autoHideMs = value.toInt() } },
                    onValueChangeFinished = { scope.commit() },
                )
            }
        }
    }
}
