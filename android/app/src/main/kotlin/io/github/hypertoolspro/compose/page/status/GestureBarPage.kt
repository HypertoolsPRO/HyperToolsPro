package io.github.hypertoolspro.compose.page.status

import io.github.hypertoolspro.AppTextUi
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.dsh.pillmaster.AutoRules
import com.dsh.pillmaster.Cfg
import com.dsh.pillmaster.ModuleConfig
import com.dsh.pillmaster.StatusGestureBridge
import io.github.hypertoolspro.R
import io.github.hypertoolspro.compose.component.AppCard
import io.github.hypertoolspro.compose.component.CollapsingPage
import io.github.hypertoolspro.compose.component.PreferenceDropdown
import io.github.hypertoolspro.compose.component.PreferenceSlider
import io.github.hypertoolspro.compose.component.PreferenceSwitch
import io.github.hypertoolspro.compose.component.SectionTitle
import io.github.hypertoolspro.compose.component.imageVector
import io.github.hypertoolspro.compose.component.SettingsActionWithArrow
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Tune

@Composable
internal fun GestureBarPage(
    isActive: Boolean,
    legacyRevision: Int,
    onOpenAutoImmersion: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenTouchAnimation: () -> Unit,
) {
    val context = LocalContext.current
    val scope = remember { LegacyStatusGestureState(context) }
    val revision = scope.revision
    val cfg = scope.cfg
    val defaults = remember { Cfg() }
    var autoRulesOn by remember { mutableStateOf(AutoRules.enabled(context)) }

    LaunchedEffect(legacyRevision) {
        scope.reload()
        autoRulesOn = AutoRules.enabled(context)
    }
    LaunchedEffect(isActive) {
        if (isActive) {
            scope.reload()
            autoRulesOn = AutoRules.enabled(context)
        }
    }
    DisposableEffect(Unit) { onDispose { scope.flush() } }

    CollapsingPage(title = stringResource(R.string.nav_gesture)) {
        item {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AndroidView(
                    factory = { StatusGestureBridge.createGesturePreview(it, scope.cfg) },
                    update = { StatusGestureBridge.updateGesturePreview(it, scope.cfg) },
                    modifier = Modifier.fillMaxWidth().height(120.dp),
                )
            }
        }

        item { SectionTitle(AppTextUi.tr("导航显示")) }
        item {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                PreferenceSwitch(
                    title = AppTextUi.tr("启用小白条控制"),
                    summary = AppTextUi.tr("关闭后恢复系统原生小白条，下面的外观设置暂时不生效"),
                    icon = null,
                    checked = cfg.enabled,
                    onCheckedChange = { value ->
                        scope.update { it.enabled = value }
                    },
                )
                PreferenceDropdown(
                    title = AppTextUi.tr("显示控制"),
                    summary = null,
                    icon = null,
                    items = listOf(AppTextUi.tr("始终显示"), AppTextUi.tr("自动隐藏"), AppTextUi.tr("始终隐藏")),
                    selectedIndex = cfg.showMode.coerceIn(0, 2),
                    onSelectedIndexChange = { value ->
                        scope.update { it.showMode = value }
                    },
                )
                PreferenceSwitch(
                    title = AppTextUi.tr("自动沉浸规则总开关"),
                    summary = AppTextUi.tr("关闭后所有应用都不注入自动沉浸规则"),
                    icon = null,
                    checked = autoRulesOn,
                    onCheckedChange = { value ->
                        autoRulesOn = value
                        AutoRules.setEnabled(context, value)
                        ModuleConfig.write(context)
                    },
                )
                AnimatedVisibility(
                    visible = autoRulesOn,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    SettingsActionWithArrow(
                        title = AppTextUi.tr("选择应用与样式"),
                        icon = MiuixIcons.Symbol.Tune.imageVector,
                        onClick = onOpenAutoImmersion,
                    )
                }
            }
        }

        item { SectionTitle(AppTextUi.tr("位置与尺寸")) }
        item {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                PreferenceSlider(
                    title = AppTextUi.tr("小白条上下位置"),
                    icon = null,
                    value = cfg.handleOffsetDp.toFloat(),
                    valueText = "${cfg.handleOffsetDp} dp",
                    valueRange = -5f..5f,
                    steps = 9,
                    resetVisible = cfg.handleOffsetDp != defaults.handleOffsetDp,
                    onReset = {
                        scope.update { it.handleOffsetDp = defaults.handleOffsetDp }
                    },
                    onValueChange = { value ->
                        scope.edit { it.handleOffsetDp = value.toInt() }
                    },
                    onValueChangeFinished = { scope.commit() },
                )
                PreferenceSlider(
                    title = AppTextUi.tr("背景垫高高度"),
                    icon = null,
                    value = cfg.liftHeightDp.toFloat(),
                    valueText = "${cfg.liftHeightDp} dp",
                    valueRange = 0f..24f,
                    steps = 23,
                    resetVisible = cfg.liftHeightDp != defaults.liftHeightDp,
                    onReset = {
                        scope.update { it.liftHeightDp = defaults.liftHeightDp }
                        scope.pushCutout()
                    },
                    onValueChange = { value ->
                        scope.edit { it.liftHeightDp = value.toInt() }
                    },
                    onValueChangeFinished = {
                        scope.commit()
                        scope.pushCutout()
                    },
                )
            }
        }

        if (cfg.showMode == Cfg.SHOW_AUTO) {
            item { SectionTitle(AppTextUi.tr("触摸唤醒与动画")) }
            item {
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    SettingsActionWithArrow(
                        title = AppTextUi.tr("触摸唤醒与动画"),
                        summary = stringResource(R.string.gesture_touch_entry_summary),
                        icon = null,
                        onClick = onOpenTouchAnimation,
                    )
                }
            }
        }

        item { SectionTitle(AppTextUi.tr("外观")) }
        item {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                SettingsActionWithArrow(
                    title = AppTextUi.tr("外观"),
                    summary = stringResource(R.string.gesture_appearance_entry_summary),
                    icon = null,
                    onClick = onOpenAppearance,
                )
            }
        }
    }
}
