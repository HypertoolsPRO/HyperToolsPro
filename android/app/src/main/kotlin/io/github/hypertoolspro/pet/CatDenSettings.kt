package io.github.hypertoolspro.pet

internal object CatDenSettings {
    const val ADOPTED = "pref_cat_den_adopted"
    // Selection points to installation-local files; only the display options are portable.
    const val MODEL_ID = "pref_cat_den_model_id"
    const val SHOW_IN_BOTTOM_BAR = "pref_cat_den_show_in_bottom_bar"
    const val WIDGET_HOME_ENABLED = "pref_cat_den_widget_home_enabled"
    const val WIDGET_ASSISTANT_ENABLED = "pref_cat_den_widget_assistant_enabled"
    const val WIDGET_ACTIVE = "pref_cat_den_widget_active"
    const val WIDGET_ACTIVE_DEFAULT = true
    /** AppWidget option used to distinguish the negative-screen widget from the home-screen one. */
    const val WIDGET_ASSISTANT_OPTION = "io.github.hypertoolspro.pet.ASSISTANT_WIDGET"
    const val SHOW_ON_ISLAND = "pref_cat_den_show_on_island"
    const val QUIET = "pref_cat_den_quiet"
    const val IGNORE_TERRAIN = "pref_cat_den_ignore_terrain"
    const val REFRESH_RATE = "pref_cat_den_refresh_rate"
    const val SEPARATE_ISLAND_TRANSPARENCY = "pref_cat_den_separate_island_transparency"
    const val DISPLAY_MODE = "pref_cat_den_display_mode"
    const val EXPANDABLE = "pref_cat_den_expandable"
    const val HIDE_ON_LOCKSCREEN = "pref_cat_den_hide_on_lockscreen"
    const val SHOW_NOTIFICATION_CENTER = "pref_cat_den_show_notification_center"
    const val SCENES = "pref_cat_den_scenes"
    const val RANDOM_SWITCH_MODEL = "pref_cat_den_random_switch_model"
    const val AUTO_SWITCH_MODEL = "pref_cat_den_auto_switch_model"
    const val SCENE_EFFECTIVE_MODEL = "pref_cat_den_scene_effective_model"
    const val SCENE_EFFECTIVE_VISIBLE = "pref_cat_den_scene_effective_visible"
    const val SCENE_REVISION = "pref_cat_den_scene_revision"
    const val FIXED_WIDTH_ENABLED = "pref_cat_den_fixed_width_enabled"
    const val FIXED_WIDTH = "pref_cat_den_fixed_width"
    // One-time migration marker; installation-local and never part of presets/backups.
    const val RESTORE_KEEP_MODE_V1 = "pref_cat_den_restore_keep_mode_v1"
    const val KEEP = "keep"
    const val SEPARATE = "separate"
    const val SHOW_ON_ISLAND_DEFAULT = true
    const val SHOW_IN_BOTTOM_BAR_DEFAULT = false
    const val QUIET_DEFAULT = false
    const val IGNORE_TERRAIN_DEFAULT = false
    const val REFRESH_RATE_DEFAULT = 0
    const val REFRESH_RATE_MAX = 120
    const val SEPARATE_ISLAND_TRANSPARENCY_DEFAULT = 0
    const val SEPARATE_ISLAND_TRANSPARENCY_MAX = 100
    const val EXPANDABLE_DEFAULT = true
    const val HIDE_ON_LOCKSCREEN_DEFAULT = false
    const val SHOW_NOTIFICATION_CENTER_DEFAULT = true
    const val AUTO_SWITCH_MODEL_DEFAULT = false
    const val RANDOM_SWITCH_MODEL_DEFAULT = false
    const val SCENE_EFFECTIVE_VISIBLE_DEFAULT = true
    const val SCENE_STATE_PREFS = "PetIslandSceneState"

    fun displayMode(value: String): String = if (value == SEPARATE) SEPARATE else KEEP
}
