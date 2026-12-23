package io.github.hypertoolspro.compose.page.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.hypertoolspro.R
import io.github.hypertoolspro.compose.component.AppCard
import io.github.hypertoolspro.compose.component.PreferenceDropdown
import io.github.hypertoolspro.compose.component.PreferenceSlider
import io.github.hypertoolspro.compose.component.PreferenceSwitch
import io.github.hypertoolspro.compose.component.SectionTitle
import io.github.hypertoolspro.compose.data.FlutterPrefsRepository
import io.github.hypertoolspro.compose.data.rememberBooleanPreference
import io.github.hypertoolspro.compose.data.rememberLongPreference
import io.github.hypertoolspro.compose.data.rememberStringPreference

@Composable
internal fun IslandOtherContent(prefs: FlutterPrefsRepository) {
    val expandedAction = rememberStringPreference(prefs, KEY_EXPANDED_ACTION, ACTION_NONE)
    val bigAction = rememberStringPreference(prefs, KEY_BIG_ACTION, ACTION_NONE)
    val ignoreOngoing = rememberBooleanPreference(prefs, KEY_IGNORE_ONGOING, true)
    val speed = rememberLongPreference(prefs, KEY_MARQUEE_SPEED, DEFAULT_MARQUEE_SPEED)
    var speedDraft by remember { mutableFloatStateOf(speed.value.toFloat()) }

    LaunchedEffect(Unit) {
        if (!prefs.getBoolean(KEY_MARQUEE_FEATURE, false)) {
            prefs.putBoolean(KEY_MARQUEE_FEATURE, true)
        }
    }
    LaunchedEffect(speed.value) { speedDraft = speed.value.toFloat() }

    val expandedValues = listOf(ACTION_NONE, ACTION_CANCEL, ACTION_HIDE)
    val bigValues = listOf(ACTION_NONE, ACTION_CANCEL)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
            SectionTitle(stringResource(R.string.swipe_actions))
            AppCard(modifier = Modifier.fillMaxWidth()) {
                PreferenceDropdown(
                    stringResource(R.string.expanded_collapse_action),
                    null,
                    null,
                    expandedActionLabels(),
                    expandedValues.indexOf(expandedAction.value).coerceAtLeast(0),
                ) { expandedAction.value = expandedValues[it]; prefs.putString(KEY_EXPANDED_ACTION, expandedValues[it]) }
                PreferenceDropdown(
                    stringResource(R.string.big_collapse_action),
                    null,
                    null,
                    bigActionLabels(),
                    bigValues.indexOf(bigAction.value).coerceAtLeast(0),
                ) { bigAction.value = bigValues[it]; prefs.putString(KEY_BIG_ACTION, bigValues[it]) }
                PreferenceSwitch(
                    stringResource(R.string.ignore_ongoing),
                    null,
                    null,
                    ignoreOngoing.value,
                ) { ignoreOngoing.value = it; prefs.putBoolean(KEY_IGNORE_ONGOING, it) }
            }
            SectionTitle(stringResource(R.string.marquee))
            AppCard(modifier = Modifier.fillMaxWidth()) {
                PreferenceSlider(
                    title = stringResource(R.string.marquee_speed),
                    icon = null,
                    value = speedDraft,
                    valueText = stringResource(R.string.marquee_speed_value, speedDraft.toInt()),
                    valueRange = 20f..500f,
                    steps = 47,
                    resetVisible = speedDraft.toLong() != DEFAULT_MARQUEE_SPEED,
                    onReset = {
                        speedDraft = DEFAULT_MARQUEE_SPEED.toFloat()
                        speed.value = DEFAULT_MARQUEE_SPEED
                        prefs.remove(KEY_MARQUEE_SPEED)
                    },
                    onValueChange = { speedDraft = it },
                    onValueChangeFinished = {
                        val next = speedDraft.toLong()
                        speed.value = next
                        prefs.putLong(KEY_MARQUEE_SPEED, next)
                    },
                )
            }
    }
}

@Composable
private fun expandedActionLabels() = listOf(
    stringResource(R.string.action_none),
    stringResource(R.string.action_clear_notification),
    stringResource(R.string.action_hide_island),
)

@Composable
private fun bigActionLabels() = listOf(
    stringResource(R.string.action_none),
    stringResource(R.string.action_clear_notification),
)

private const val KEY_EXPANDED_ACTION = "pref_expanded_collapse_action"
private const val KEY_BIG_ACTION = "pref_big_island_collapse_action"
private const val KEY_IGNORE_ONGOING = "pref_island_swipe_ignore_ongoing"
private const val KEY_MARQUEE_FEATURE = "pref_marquee_feature"
private const val KEY_MARQUEE_SPEED = "pref_marquee_speed"
private const val DEFAULT_MARQUEE_SPEED = 100L
private const val ACTION_NONE = "none"
private const val ACTION_CANCEL = "cancel_notification"
private const val ACTION_HIDE = "hide_island"
