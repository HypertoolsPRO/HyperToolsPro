package com.dsh.pillmaster.auto

import android.content.Context
import android.content.Intent
import android.util.Base64
import com.hyperlyric.status.combinedstatus.model.CombinedStatusConfig
import com.hyperlyric.status.combinedstatus.model.CombinedStyle
import com.hyperlyric.status.combinedstatus.model.RingStyle
import org.json.JSONObject

/**
 * 旧状态图标设置页与 Compose 页面共用的配置读写门面。
 *
 * 这里不改变任何存储协议：
 * - SharedPreferences：hyperbar_combined / config
 * - 根文件：/data/system/dsh_hyperbar_config.json
 * - 实时广播：io.github.hypertoolspro.HYPERBAR_CONFIG
 *
 * 额外做的一件事是补回旧版 [StyleSettings.fromJsonObject] 漏读的 performanceColor，
 * 避免用户已保存的性能模式颜色被重新读取时恢复成默认色。
 */
object HyperBarCombinedConfigBridge {
    const val PREFS_NAME = "hyperbar_combined"
    const val CONFIG_KEY = "config"
    const val ROOT_CONFIG_FILE = "/data/system/dsh_hyperbar_config.json"
    const val BROADCAST_ACTION = "io.github.hypertoolspro.HYPERBAR_CONFIG"
    const val PREF_AVOID_ISLAND_RESTORE = "avoid_island_restore_v1"
    const val PREF_IOS26_SIGNAL_FIX = "ios26_signal_fix_v2"

    /** 旧页面的默认回退：enabled=true，默认样式，并关闭时钟、显示网络文字与电量数字。 */
    fun defaultConfiguration(style: CombinedStyle): CombinedStatusConfig =
        CombinedStatusConfig(enabled = true, style = style).edit(style) {
            it.copy(clock = false, showNetworkLabel = true, numbers = true)
        }

    /**
     * 读取并归一化配置，同时恢复 performanceColor。
     * fromJsonObject 对缺失字段使用默认值；这里只在该字段确实存在时覆盖，不会把缺省数据写坏。
     */
    fun parseConfigJson(json: String): CombinedStatusConfig {
        val root = JSONObject(json)
        val parsed = CombinedStatusConfig.fromJsonObject(root)
        return restorePerformanceColors(root, parsed).normalizedSim()
    }

    fun readPrefsConfig(context: Context): CombinedStatusConfig? {
        return try {
            val text = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(CONFIG_KEY, "")
                ?.trim()
                .orEmpty()
            if (text.isEmpty()) null else parseConfigJson(text)
        } catch (_: Throwable) {
            null
        }
    }

    /** 根文件读取不会校验 enabled；调用方按旧语义决定是否采用。 */
    fun readRootConfig(): CombinedStatusConfig? {
        return try {
            val process = ProcessBuilder("su", "-c", "cat $ROOT_CONFIG_FILE 2>/dev/null")
                .redirectErrorStream(false)
                .start()
            val text = process.inputStream.bufferedReader().use { it.readText() }.trim()
            process.waitFor()
            if (text.isEmpty()) null else parseConfigJson(text)
        } catch (_: Throwable) {
            null
        }
    }

    /** 写 SharedPreferences 并广播给 SystemUI；返回最终写入的 JSON。 */
    fun persistPrefsAndBroadcast(context: Context, config: CombinedStatusConfig): String {
        val json = config.toJsonObject().toString()
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(CONFIG_KEY, json)
            .apply()
        try {
            context.sendBroadcast(
                Intent(BROADCAST_ACTION)
                    .putExtra(CONFIG_KEY, json)
                    .setPackage("com.android.systemui"),
            )
        } catch (_: Throwable) {
        }
        return json
    }

    /** 显式保存时才写根文件；保持旧版的 base64 写入和 644 权限。 */
    fun writeRootConfigFile(json: String): Boolean {
        return try {
            val encoded = Base64.encodeToString(json.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            val process = ProcessBuilder(
                "su",
                "-c",
                "echo '$encoded' | base64 -d > $ROOT_CONFIG_FILE; chmod 644 $ROOT_CONFIG_FILE",
            ).redirectErrorStream(false).start()
            process.inputStream.bufferedReader().use { it.readText() }
            process.waitFor() == 0
        } catch (_: Throwable) {
            false
        }
    }

    private fun restorePerformanceColors(
        root: JSONObject,
        parsed: CombinedStatusConfig,
    ): CombinedStatusConfig {
        var config = parsed
        val profiles = root.optJSONObject("profiles")
        CombinedStyle.entries.forEach { style ->
            // 与 fromJsonObject 一致：旧版本没有 profiles 时，根字段对除 IOS26 外的样式生效。
            val source = if (profiles == null) {
                if (style == CombinedStyle.IOS26) null else root
            } else {
                profiles.optJSONObject(style.id)
            }
            val color = source?.performanceColorOrNull()
            if (color != null) {
                config = config.edit(style, RingStyle.CLASSIC) {
                    it.copy(performanceColor = color)
                }
            }
        }
        val duoColor = root.optJSONObject("duoProfile")?.performanceColorOrNull()
        if (duoColor != null) {
            config = config.edit(CombinedStyle.RING, RingStyle.APPLE_DUO) {
                it.copy(performanceColor = duoColor)
            }
        }
        return config
    }

    private fun JSONObject.performanceColorOrNull(): Int? {
        if (!has("performanceColor")) return null
        val value = opt("performanceColor") as? Number ?: return null
        return value.toInt() or 0xFF000000.toInt()
    }
}
