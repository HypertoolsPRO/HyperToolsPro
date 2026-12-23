package io.github.hypertoolspro.compose.service

import com.dsh.pillmaster.ModuleConfig
import io.github.hypertoolspro.data.ConfigStorageSchema
import android.content.Context
import android.content.SharedPreferences
import io.github.hypertoolspro.compose.theme.MAX_UI_GLASS_BLUR_RADIUS
import io.github.hypertoolspro.compose.theme.MAX_UI_GLASS_TRANSPARENCY
import io.github.hypertoolspro.compose.theme.MAX_WALLPAPER_BLUR_RADIUS
import io.github.hypertoolspro.compose.theme.MAX_WALLPAPER_BRIGHTNESS
import io.github.hypertoolspro.compose.theme.MAX_WALLPAPER_DARK_BRIGHTNESS
import io.github.hypertoolspro.compose.theme.NavigationBarStyle
import io.github.hypertoolspro.compose.theme.PREF_CARD_GLASS_BLUR_RADIUS
import io.github.hypertoolspro.compose.theme.PREF_CARD_GLASS_ENABLED
import io.github.hypertoolspro.compose.theme.PREF_CARD_GLASS_TRANSPARENCY
import io.github.hypertoolspro.compose.theme.PREF_GLASS_EFFECTS_ENABLED
import io.github.hypertoolspro.compose.theme.MAX_PET_WIDGET_GLASS_BLUR
import io.github.hypertoolspro.compose.theme.PREF_PET_WIDGET_GLASS_BLUR
import io.github.hypertoolspro.compose.theme.PREF_PET_WIDGET_GLASS_HOME
import io.github.hypertoolspro.compose.theme.PREF_PET_WIDGET_GLASS_ASSISTANT
import io.github.hypertoolspro.compose.theme.PREF_NAVIGATION_BAR_GLASS_BLUR_RADIUS
import io.github.hypertoolspro.compose.theme.PREF_NAVIGATION_BAR_GLASS_ENABLED
import io.github.hypertoolspro.compose.theme.PREF_NAVIGATION_BAR_GLASS_TRANSPARENCY
import io.github.hypertoolspro.compose.theme.PREF_NAVIGATION_BAR_STYLE
import io.github.hypertoolspro.compose.theme.PREF_UI_GLASS_BLUR_RADIUS
import io.github.hypertoolspro.compose.theme.PREF_UI_GLASS_ENABLED
import io.github.hypertoolspro.compose.theme.PREF_UI_GLASS_TRANSPARENCY
import io.github.hypertoolspro.compose.theme.PREF_WALLPAPER_BLUR_RADIUS
import io.github.hypertoolspro.compose.theme.PREF_WALLPAPER_BRIGHTNESS
import io.github.hypertoolspro.compose.theme.PREF_WALLPAPER_DARK_BRIGHTNESS
import io.github.hypertoolspro.pet.CatDenSettings
import io.github.hypertoolspro.data.SystemUiEffectLevel
import io.github.hypertoolspro.utils.IslandBehaviorConfig
import io.github.hypertoolspro.utils.IslandMediaBackgroundConfig
import io.github.hypertoolspro.utils.IslandWidthPreferences
import io.github.hypertoolspro.utils.SoftGlassSceneBrightnessConfig
import io.github.hypertoolspro.xposed.hook.SystemUI.extensions.StatusBarScrollToTopHook.StatusBarScrollToTopMode
import org.json.JSONArray
import org.json.JSONObject

internal object ConfigBackupService {
    private const val prefsName = "FlutterSharedPreferences"
    private const val legacyStoragePrefix = "flutter."
    private const val schemaVersion = 2
    private const val appConfigPrefix = "pref_app_config_"
    private const val whitelistKey = "pref_generic_whitelist"

    private fun isLocalPetKey(key: String) =
        key == CatDenSettings.ADOPTED ||
            key == CatDenSettings.MODEL_ID ||
            key == CatDenSettings.SCENE_EFFECTIVE_MODEL ||
            key == CatDenSettings.SCENE_EFFECTIVE_VISIBLE ||
            key == CatDenSettings.SCENE_REVISION ||
            key == CatDenSettings.RESTORE_KEEP_MODE_V1 ||
            key == CatDenSettings.RANDOM_OFF_DEFAULT_V1

    fun exportJson(context: Context): String {
        val prefs = prefs(context)
        migrateLegacyPrefs(prefs)
        val settings = JSONObject()
        logicalEntries(prefs).forEach { (key, value) ->
            if (isBackupKey(key)) {
                settings.put(key, exportValue(value))
            }
        }
        val appVersion = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
        }.getOrDefault("")
        settings.put("pref_config_app_version", appVersion)
        settings.put("pref_config_schema_version", schemaVersion)
        val legacy = runCatching {
            JSONObject(String(ModuleConfig.exportBytes(context), Charsets.UTF_8))
        }.getOrNull()
        return JSONObject()
            .put("version", schemaVersion)
            .put("appVersion", appVersion)
            .put("settings", settings)
            .apply { if (legacy != null) put("legacy", legacy) }
            .toString(2)
    }

    fun importJson(context: Context, raw: String): Int {
        val root = runCatching { JSONObject(raw) }.getOrElse { throw InvalidConfigException() }
        val settings = root.optJSONObject("settings")
        val legacy = when {
            root.has("legacy") -> root.optJSONObject("legacy") ?: throw InvalidConfigException()
            settings == null && root.has("main") -> root
            else -> null
        }
        if (settings == null && legacy == null) throw InvalidConfigException()
        // Validate the legacy part before touching the base configuration.
        if (legacy != null) {
            if (runCatching {
                    ModuleConfig.peek(legacy.toString().toByteArray(Charsets.UTF_8))
                }.isFailure
            ) {
                throw InvalidConfigException()
            }
        }
        var imported = 0
        if (settings != null) {
            imported += importBaseJson(context, root, settings)
        }
        if (legacy != null) {
            if (runCatching {
                    ModuleConfig.importBytes(context, legacy.toString().toByteArray(Charsets.UTF_8))
                }.isFailure
            ) {
                throw InvalidConfigException()
            }
            imported += legacyEntryCount(legacy)
        }
        return imported
    }

    private fun importBaseJson(context: Context, root: JSONObject, settings: JSONObject): Int {
        val values = linkedMapOf<String, Any>()
        settings.keys().forEach { key ->
            // 密钥和本机宠物状态不随备份迁移，也忽略旧文件中可能存在的副本。
            if (key in ConfigStorageSchema.privateKeys || isLocalPetKey(key)) return@forEach
            if (!isBackupKey(key) || !validPackageConfig(key, settings.opt(key))) {
                throw InvalidConfigException()
            }
            val value = settings.opt(key)
            if (value is Boolean || value is String || value is Number) {
                values[key] = when (key) {
                    CatDenSettings.SHOW_ON_ISLAND, CatDenSettings.QUIET, CatDenSettings.IGNORE_TERRAIN,
                    CatDenSettings.EXPANDABLE,
                    CatDenSettings.SHOW_IN_BOTTOM_BAR, CatDenSettings.FIXED_WIDTH_ENABLED,
                    CatDenSettings.WIDGET_HOME_ENABLED, CatDenSettings.WIDGET_ASSISTANT_ENABLED,
                    CatDenSettings.WIDGET_ACTIVE,
                    PREF_GLASS_EFFECTS_ENABLED, PREF_UI_GLASS_ENABLED, PREF_CARD_GLASS_ENABLED,
                    PREF_NAVIGATION_BAR_GLASS_ENABLED, PREF_PET_WIDGET_GLASS_HOME,
                    PREF_PET_WIDGET_GLASS_ASSISTANT, IslandMediaBackgroundConfig.KEY ->
                        value as? Boolean ?: throw InvalidConfigException()
                    CatDenSettings.DISPLAY_MODE -> CatDenSettings.displayMode(value as? String ?: throw InvalidConfigException())
                    CatDenSettings.FIXED_WIDTH -> (value as? Number)?.toLong()
                        ?.let { IslandWidthPreferences.clamp(it).toLong() } ?: throw InvalidConfigException()
                    CatDenSettings.REFRESH_RATE -> (value as? Number)?.toLong()
                        ?.coerceIn(0, CatDenSettings.REFRESH_RATE_MAX.toLong())
                        ?: throw InvalidConfigException()
                    CatDenSettings.SEPARATE_ISLAND_TRANSPARENCY -> (value as? Number)?.toLong()
                        ?.coerceIn(0, CatDenSettings.SEPARATE_ISLAND_TRANSPARENCY_MAX.toLong())
                        ?: throw InvalidConfigException()
                    PREF_UI_GLASS_TRANSPARENCY, PREF_CARD_GLASS_TRANSPARENCY,
                    PREF_NAVIGATION_BAR_GLASS_TRANSPARENCY -> (value as? Number)?.toLong()
                        ?.coerceIn(0, MAX_UI_GLASS_TRANSPARENCY) ?: throw InvalidConfigException()
                    PREF_UI_GLASS_BLUR_RADIUS, PREF_CARD_GLASS_BLUR_RADIUS,
                    PREF_NAVIGATION_BAR_GLASS_BLUR_RADIUS -> (value as? Number)?.toLong()
                        ?.coerceIn(0, MAX_UI_GLASS_BLUR_RADIUS) ?: throw InvalidConfigException()
                    PREF_PET_WIDGET_GLASS_BLUR -> (value as? Number)?.toLong()
                        ?.coerceIn(0, MAX_PET_WIDGET_GLASS_BLUR) ?: throw InvalidConfigException()
                    PREF_WALLPAPER_BLUR_RADIUS -> (value as? Number)?.toLong()
                        ?.coerceIn(0, MAX_WALLPAPER_BLUR_RADIUS) ?: throw InvalidConfigException()
                    PREF_WALLPAPER_BRIGHTNESS -> (value as? Number)?.toLong()
                        ?.coerceIn(0, MAX_WALLPAPER_BRIGHTNESS) ?: throw InvalidConfigException()
                    PREF_WALLPAPER_DARK_BRIGHTNESS -> (value as? Number)?.toLong()
                        ?.coerceIn(0, MAX_WALLPAPER_DARK_BRIGHTNESS) ?: throw InvalidConfigException()
                    PREF_NAVIGATION_BAR_STYLE -> NavigationBarStyle.entries
                        .firstOrNull { it.storedValue == value }?.storedValue ?: throw InvalidConfigException()
                    SoftGlassSceneBrightnessConfig.BRIGHTNESS_KEY -> SoftGlassSceneBrightnessConfig.brightness(
                        (value as? Number)?.toLong() ?: throw InvalidConfigException(),
                    )
                    StatusBarScrollToTopMode.KEY -> StatusBarScrollToTopMode.fromStoredValue(
                        value as? String ?: throw InvalidConfigException(),
                    ).storedValue
                    SystemUiEffectLevel.KEY -> SystemUiEffectLevel.fromStoredValue(
                        (value as? Number)?.toLong() ?: throw InvalidConfigException(),
                    ).toLong()
                    IslandBehaviorConfig.STYLE_KEY -> IslandBehaviorConfig.style(
                        value as? String ?: throw InvalidConfigException(),
                    )
                    IslandBehaviorConfig.COLOR_KEY -> IslandBehaviorConfig.color(
                        value as? String ?: throw InvalidConfigException(),
                    )
                    // 指示器几何参数是连续值，越界会让滑条落空，导入时先收敛到合法区间。
                    IslandBehaviorConfig.INDICATOR_GAP_KEY -> IslandBehaviorConfig.indicatorGap(
                        (value as? Number)?.toLong() ?: throw InvalidConfigException(),
                    )
                    IslandBehaviorConfig.INDICATOR_ANGLE_KEY -> IslandBehaviorConfig.indicatorAngle(
                        (value as? Number)?.toLong() ?: throw InvalidConfigException(),
                    )
                    IslandBehaviorConfig.INDICATOR_WIDTH_KEY -> IslandBehaviorConfig.indicatorWidth(
                        (value as? Number)?.toLong() ?: throw InvalidConfigException(),
                    )
                    else -> value
                }
            } else if (value != null && value !== JSONObject.NULL) {
                throw InvalidConfigException()
            }
        }
        root.optString("appVersion").trim().takeIf(String::isNotEmpty)?.let { appVersion ->
            values.putIfAbsent("pref_config_app_version", appVersion)
        }

        val prefs = prefs(context)
        val editor = prefs.edit()
        // 恢复是一份完整快照：先移除由备份管理的当前设置，再写入文件中的值。
        // 密钥、本机宠物状态等不在备份范围内的键不会被清除。
        logicalEntries(prefs).keys.filter(::isBackupKey).forEach {
            editor.remove(storageKey(it))
        }
        var count = 0
        values.forEach { (key, value) ->
            when (value) {
                is Boolean -> editor.putBoolean(storageKey(key), value)
                is Number -> if (ConfigStorageSchema.isDouble(key, value)) {
                    editor.putString(storageKey(key), ConfigStorageSchema.encodeDouble(value))
                } else {
                    editor.putLong(storageKey(key), value.toLong())
                }
                is String -> editor.putString(storageKey(key), value)
            }
            count++
        }
        val importedVersion = root.optInt("version", 1)
        if (importedVersion >= schemaVersion) {
            editor.putLong(storageKey("pref_config_schema_version"), schemaVersion.toLong())
        }
        if (!editor.commit()) throw IllegalStateException("SharedPreferences commit failed")
        return count + migrateLegacyPrefs(prefs, force = importedVersion < schemaVersion)
    }

    private fun legacyEntryCount(root: JSONObject): Int {
        var count = 0
        listOf("main", "circular", "hyperbar", "superIsland").forEach { section ->
            count += root.optJSONObject(section)?.length() ?: 0
        }
        count += root.optJSONObject("auto")?.length() ?: 0
        return count
    }

    fun cleanUninstalled(context: Context): Int {
        val prefs = prefs(context)
        migrateLegacyPrefs(prefs)
        val installed = context.packageManager.getInstalledApplications(0).mapTo(mutableSetOf()) { it.packageName }
        val entries = logicalEntries(prefs)
        val editor = prefs.edit()
        var count = 0
        entries.keys.filter { it.startsWith(appConfigPrefix) }.forEach { key ->
            if (key.removePrefix(appConfigPrefix) !in installed) {
                editor.remove(storageKey(key))
                count++
            }
        }
        val enabled = csv(entries[whitelistKey] as? String)
        val remaining = enabled.intersect(installed)
        if (remaining.size != enabled.size) {
            editor.putString(storageKey(whitelistKey), remaining.joinToString(","))
            count += enabled.size - remaining.size
        }
        if (!editor.commit()) throw IllegalStateException("SharedPreferences commit failed")
        return count
    }

    private fun migrateLegacyPrefs(prefs: SharedPreferences, force: Boolean = false): Int {
        val entries = logicalEntries(prefs)
        val current = (entries["pref_config_schema_version"] as? Number)?.toInt() ?: 1
        val migrateAllLegacyFields = force || current < schemaVersion
        // Previous v2 backups could still contain this key because the migration did not know it.
        val channelFields = if (migrateAllLegacyFields) ConfigStorageSchema.channelFields
            else ConfigStorageSchema.channelFields.filterKeys { it == "status_bar_icon" }
        val channelKeys = entries.keys.filter { key -> channelFields.values.any { key.startsWith(it.prefix) } }
        if (!migrateAllLegacyFields && channelKeys.isEmpty()) return 0

        val packages = csv(entries[whitelistKey] as? String).toMutableSet()
        entries.keys.forEach { key ->
            when {
                key.startsWith(appConfigPrefix) -> packages += key.removePrefix(appConfigPrefix)
                else -> legacyPackageName(key)?.takeIf(String::isNotEmpty)?.let(packages::add)
            }
        }
        val sortedPackages = packages.sortedByDescending(String::length)
        val sortedFields = channelFields.entries.sortedByDescending { it.value.prefix.length }
        val channelsByPackage = channelKeys.mapNotNull { key ->
            for ((name, field) in sortedFields) {
                if (!key.startsWith(field.prefix)) continue
                val rest = key.removePrefix(field.prefix)
                val pkg = sortedPackages.firstOrNull { rest.startsWith("${it}_") } ?: continue
                val channelId = rest.substring(pkg.length + 1).takeIf(String::isNotEmpty) ?: continue
                return@mapNotNull LegacyChannelValue(key, pkg, channelId, name, field)
            }
            null
        }.groupBy(LegacyChannelValue::packageName)

        val editor = prefs.edit()
        var count = 0
        packages.forEach { packageName ->
            val configKey = "$appConfigPrefix$packageName"
            val config = runCatching { JSONObject(entries[configKey] as? String ?: "{}") }.getOrElse { JSONObject() }
            if (migrateAllLegacyFields) {
                count += migrateSection(config, "toast", packageName, ConfigStorageSchema.toastFields, entries)
                count += migrateSection(config, "notification", packageName, ConfigStorageSchema.notificationFields, entries)
            }

            val channels = config.optJSONObject("channels") ?: JSONObject()
            if (migrateAllLegacyFields) {
                (entries["pref_channels_$packageName"] as? String)?.takeIf(String::isNotEmpty)?.let { raw ->
                    channels.put("enabled", JSONArray(csv(raw).toList()))
                    count++
                }
            }
            val channelSettings = channels.optJSONObject("settings") ?: JSONObject()
            channelsByPackage[packageName].orEmpty().forEach { entry ->
                val channel = channelSettings.optJSONObject(entry.channelId) ?: JSONObject()
                val value = entries[entry.key]
                if (value != entry.field.defaultValue && (migrateAllLegacyFields || !channel.has(entry.name))) {
                    channel.put(entry.name, exportValue(value))
                    channelSettings.put(entry.channelId, channel)
                    count++
                }
            }
            if (channelSettings.length() > 0) channels.put("settings", channelSettings)
            if (channels.length() > 0) config.put("channels", channels)
            if (config.length() > 0) editor.putString(storageKey(configKey), config.toString())
        }
        val migratedKeys = if (migrateAllLegacyFields) {
            entries.keys.filter(::isLegacyAppConfigKey)
        } else {
            channelsByPackage.values.flatten().map(LegacyChannelValue::key)
        }
        if (!migrateAllLegacyFields && migratedKeys.isEmpty()) return 0
        migratedKeys.forEach { editor.remove(storageKey(it)) }
        editor.putLong(storageKey("pref_config_schema_version"), schemaVersion.toLong())
        if (!editor.commit()) throw IllegalStateException("SharedPreferences commit failed")
        return count
    }

    private data class LegacyChannelValue(
        val key: String,
        val packageName: String,
        val channelId: String,
        val name: String,
        val field: ConfigStorageSchema.LegacyField,
    )

    private fun migrateSection(
        config: JSONObject,
        sectionName: String,
        packageName: String,
        fields: Map<String, ConfigStorageSchema.LegacyField>,
        entries: Map<String, Any?>,
    ): Int {
        val section = config.optJSONObject(sectionName) ?: JSONObject()
        var count = 0
        fields.forEach { (name, field) ->
            val value = entries["${field.prefix}$packageName"] ?: return@forEach
            if (value != field.defaultValue) {
                section.put(name, exportValue(value))
                count++
            } else {
                section.remove(name)
            }
        }
        if (section.length() == 0) config.remove(sectionName) else config.put(sectionName, section)
        return count
    }

    private fun logicalEntries(prefs: SharedPreferences): Map<String, Any?> = prefs.all
        .filterKeys { it.startsWith(legacyStoragePrefix) }
        .mapKeys { it.key.removePrefix(legacyStoragePrefix) }

    private fun exportValue(value: Any?): Any = if (value is String && value.startsWith(ConfigStorageSchema.DOUBLE_PREFIX)) {
        ConfigStorageSchema.decodeDouble(value) ?: value
    } else {
        value ?: JSONObject.NULL
    }

    private fun validPackageConfig(key: String, value: Any?): Boolean {
        if (!key.startsWith(appConfigPrefix)) return true
        val packageName = key.removePrefix(appConfigPrefix)
        return packageName.matches(Regex("^[A-Za-z0-9._]+$")) && value is String &&
            runCatching { JSONObject(value) }.isSuccess
    }

    private fun legacyPackageName(key: String): String? {
        (ConfigStorageSchema.toastFields.values + ConfigStorageSchema.notificationFields.values).firstOrNull { key.startsWith(it.prefix) }?.let {
            return key.removePrefix(it.prefix)
        }
        return key.takeIf { it.startsWith("pref_channels_") }?.removePrefix("pref_channels_")
    }

    private fun isLegacyAppConfigKey(key: String): Boolean =
        legacyPackageName(key) != null || ConfigStorageSchema.channelFields.values.any { key.startsWith(it.prefix) }

    internal fun isBackupKey(key: String): Boolean =
        key.startsWith("pref_") && key !in ConfigStorageSchema.privateKeys && !isLocalPetKey(key)

    private fun storageKey(key: String) = legacyStoragePrefix + key
    private fun prefs(context: Context) = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
    private fun csv(value: String?): Set<String> = value.orEmpty().split(',').filter(String::isNotEmpty).toSet()
}

internal class InvalidConfigException : IllegalArgumentException()
