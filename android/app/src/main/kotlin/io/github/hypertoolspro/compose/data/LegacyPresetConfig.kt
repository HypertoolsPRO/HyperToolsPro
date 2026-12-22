package io.github.hypertoolspro.compose.data

import android.content.Context
import com.dsh.pillmaster.ModuleConfig
import org.json.JSONObject

/**
 * Legacy status-bar / gesture-bar / auto-rule configuration, exposed as
 * configuration-preset sections so new and old features can share one preset.
 */
internal const val LEGACY_STATUS_SECTION = "legacy_status"
internal const val LEGACY_ICONS_SECTION = "legacy_icons"
internal const val LEGACY_AUTO_SECTION = "legacy_auto"

internal val LEGACY_PRESET_SECTIONS = setOf(
    LEGACY_STATUS_SECTION,
    LEGACY_ICONS_SECTION,
    LEGACY_AUTO_SECTION,
)

internal object LegacyPresetConfig {
    /** Reads the complete legacy snapshot once; callers split it into preset sections. */
    fun export(context: Context): JSONObject? = runCatching {
        JSONObject(String(ModuleConfig.exportBytes(context), Charsets.UTF_8))
    }.getOrNull()

    /**
     * Builds the stored value for one preset leaf.
     *
     * The auto-rule master flag lives in the legacy main preferences store but
     * belongs to the auto-rule section, so it is moved out of [LEGACY_STATUS_SECTION].
     */
    fun sectionSnapshot(full: JSONObject, sectionId: String): JSONObject = when (sectionId) {
        LEGACY_STATUS_SECTION -> {
            val main = full.optJSONObject("main")
                ?.let { JSONObject(it.toString()) }
                ?: JSONObject()
            main.remove("auto_rules_on")
            JSONObject().put("main", main)
        }
        LEGACY_ICONS_SECTION -> JSONObject().apply {
            full.optJSONObject("circular")?.let { put("circular", it) }
            full.optJSONObject("hyperbar")?.let { put("hyperbar", it) }
        }
        LEGACY_AUTO_SECTION -> JSONObject().apply {
            full.optJSONObject("auto")?.let { put("auto", it) }
            val autoOn = full.optJSONObject("main")?.optBoolean("auto_rules_on", false) ?: false
            put("autoRulesOn", autoOn)
        }
        else -> JSONObject()
    }

    /** Number of captured fields, for the checklist summary. */
    fun count(full: JSONObject, sectionId: String): Int = when (sectionId) {
        LEGACY_STATUS_SECTION -> {
            val main = full.optJSONObject("main")
            val count = main?.length() ?: 0
            if (main?.has("auto_rules_on") == true) count - 1 else count
        }
        LEGACY_ICONS_SECTION ->
            (full.optJSONObject("circular")?.length() ?: 0) +
                (full.optJSONObject("hyperbar")?.length() ?: 0)
        LEGACY_AUTO_SECTION -> (full.optJSONObject("auto")?.length() ?: 0) + 1
        else -> 0
    }
}
