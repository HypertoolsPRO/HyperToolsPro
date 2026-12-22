package io.github.hypertoolspro.compose.page.status

import io.github.hypertoolspro.AppTextUi
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.util.Base64
import com.dsh.pillmaster.AutoRules
import com.dsh.pillmaster.LegacyAppSelection
import com.dsh.pillmaster.ModuleConfig
import com.dsh.pillmaster.PrefStore
import com.dsh.pillmaster.auto.AutoStore
import com.dsh.pillmaster.auto.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** 自动沉浸规则的一条应用记录；活动清单直接来自应用 manifest。 */
internal data class AutoImmersionApp(
    val packageName: String,
    val label: String,
    val isSystem: Boolean,
    val activities: List<String>,
)

/** 活动规则子页需要的三份输入：manifest 活动、DISABLED 行、ACT_STYLE。 */
internal data class AutoImmersionActivityRules(
    val activities: List<String>,
    val disabled: Set<String>,
    val actStyles: JSONObject,
)

/** 样式编辑结果，字段与旧 dsh_auto_app_style.json / dsh_auto_act_style.json 一致。 */
internal data class AutoImmersionStyleSelection(
    val style: String,
    val color: String,
    val navColorDisabled: Int,
    val dialogMode: Int,
    val popupMode: Int,
)

/** 默认样式弹层内的生效范围开关。 */
internal data class AutoImmersionGlobalScope(
    val global: Boolean,
    val excludeSystem: Boolean,
    val landscapeDisable: Boolean,
)

internal data class AutoImmersionSnapshot(
    val apps: Set<String> = emptySet(),
    val appStyles: JSONObject = JSONObject(),
    val actStyles: JSONObject = JSONObject(),
    val global: Boolean = false,
    val excludeSystem: Boolean = true,
    val landscapeDisable: Boolean = false,
) {
    /** 旧页面在默认样式为空时按 sf（采样取色）展示。 */
    val defaultStyle: String
        get() = appStyles.optJSONObject("*")?.optString("style", "").orEmpty().ifEmpty { "sf" }

    val actStylePackages: Set<String>
        get() {
            val result = LinkedHashSet<String>()
            val keys = actStyles.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val separator = key.indexOf('|')
                if (separator > 0) result.add(key.substring(0, separator))
            }
            return result
        }
}

internal fun normalizeAutoImmersionColor(value: String): String? {
    var text = value.trim().removePrefix("#").uppercase()
    if (!text.matches(Regex("[0-9A-F]{6}([0-9A-F]{2})?"))) return null
    if (text.length == 6) text += "FF"
    return "#$text"
}

internal fun autoImmersionStyleLabel(style: String): String = when (style) {
    "floating" -> AppTextUi.tr("去除垫高")
    "sf" -> AppTextUi.tr("采样取色")
    "view" -> AppTextUi.tr("视图取色")
    "color" -> AppTextUi.tr("自定义颜色")
    "disabled" -> AppTextUi.tr("禁用")
    "" -> AppTextUi.tr("未设置")
    else -> style
}

/**
 * 自动沉浸规则的数据层。
 *
 * 所有落盘文件仍使用旧版 AutoStore 路径和格式；写入走 root，chmod 644 并设置
 * system_data_file 上下文。同一进程内的读改写用 Mutex 串行化，避免连点或弹层同时保存
 * 时互相覆盖。写入前重新读取目标文件，尽量保留悬浮窗服务刚写进去的其他应用样式。
 */
internal class AutoImmersionStore(context: Context) {

    private val appContext = context.applicationContext

    suspend fun loadSnapshot(): AutoImmersionSnapshot? = withContext(Dispatchers.IO) {
        val command = buildString {
            append("echo ").append(MARK_APPS).append('\n')
            append("cat ").append(shellQuote(AutoStore.APPS)).append(" 2>/dev/null\n")
            append("echo\n")
            append("echo ").append(MARK_STYLE).append('\n')
            append("cat ").append(shellQuote(AutoStore.STYLE)).append(" 2>/dev/null\n")
            append("echo\n")
            append("echo ").append(MARK_ACT_STYLE).append('\n')
            append("cat ").append(shellQuote(AutoStore.ACT_STYLE)).append(" 2>/dev/null\n")
            append("echo\n")
            append("echo ").append(MARK_GLOBAL).append('\n')
            append("cat ").append(shellQuote(AutoStore.GLOBAL)).append(" 2>/dev/null\n")
            append("echo\n")
            append("echo ").append(MARK_GLOBAL_EXCLUDE).append('\n')
            append("cat ").append(shellQuote(AutoStore.GLOBAL_EXCLUDE_SYSTEM)).append(" 2>/dev/null\n")
            append("echo\n")
            append("echo ").append(MARK_LANDSCAPE).append('\n')
            append("cat ").append(shellQuote(AutoStore.LANDSCAPE_DISABLE)).append(" 2>/dev/null\n")
            append("echo\n")
        }
        val output = Shell.run(command) ?: return@withContext null
        if (!output.contains(MARK_APPS)) return@withContext null

        val sections = HashMap<String, StringBuilder>()
        var current = ""
        for (line in output.lineSequence()) {
            val marker = line.trim()
            if (marker in READ_MARKERS) {
                current = READ_MARKERS.getValue(marker)
                sections.getOrPut(current) { StringBuilder() }
                continue
            }
            if (current.isNotEmpty()) sections.getOrPut(current) { StringBuilder() }.appendLine(line)
        }
        val raw = { key: String -> sections[key]?.toString().orEmpty() }
        AutoImmersionSnapshot(
            apps = parseLines(raw("apps")),
            appStyles = parseJson(raw("style")),
            actStyles = parseJson(raw("actStyle")),
            global = raw("global").trim() == "1",
            excludeSystem = raw("globalExclude").trim().let { if (it.isEmpty()) true else it == "1" },
            landscapeDisable = raw("landscape").trim() == "1",
        )
    }

    suspend fun loadApps(snapshot: AutoImmersionSnapshot): List<AutoImmersionApp> =
        withContext(Dispatchers.IO) {
            val pm = appContext.packageManager
            val packages: List<String> = try {
                pm.getInstalledApplications(0)
                    .asSequence()
                    .map { it.packageName }
                    .toList()
            } catch (_: Throwable) {
                snapshot.apps.toList()
            }
            packages.distinct().mapNotNull { packageName ->
                val info = try {
                    pm.getApplicationInfo(packageName, 0)
                } catch (_: Throwable) {
                    null
                } ?: return@mapNotNull null
                val activities = try {
                    pm.getPackageInfo(packageName, PackageManager.GET_ACTIVITIES)
                        .activities
                        ?.mapNotNull { it?.name }
                        ?.sorted()
                        .orEmpty()
                } catch (_: Throwable) {
                    emptyList()
                }
                val label = try {
                    pm.getApplicationLabel(info).toString()
                } catch (_: Throwable) {
                    packageName
                }
                AutoImmersionApp(
                    packageName = packageName,
                    label = label,
                    isSystem = isSystemApp(info),
                    activities = activities,
                )
            }.sortedBy { it.label.lowercase() }
        }

    /** 开启全局生效时同步打开总开关，保留旧页面行为。 */
    suspend fun setGlobal(on: Boolean): Boolean = locked {
        if (!writeFiles(listOf(AutoStore.GLOBAL to flagText(on)))) return@locked false
        if (on) AutoRules.setEnabled(appContext, true)
        touchModuleConfig()
        true
    }

    suspend fun setExcludeSystem(on: Boolean): Boolean = locked {
        writeSimpleFiles(AutoStore.GLOBAL_EXCLUDE_SYSTEM to flagText(on))
    }

    suspend fun setLandscapeDisable(on: Boolean): Boolean = locked {
        writeSimpleFiles(AutoStore.LANDSCAPE_DISABLE to flagText(on))
    }

    suspend fun saveRecordSelection(selected: Set<String>): Boolean = locked {
        LegacyAppSelection.save(appContext, LegacyAppSelection.TARGET_AUTO, selected).success
    }

    suspend fun setDefaultStyle(selection: AutoImmersionStyleSelection): Boolean = locked {
        val text = readText(AutoStore.STYLE) ?: return@locked false
        val all = parseJson(text)
        val star = JSONObject()
        star.put("style", selection.style.ifEmpty { "sf" })
        star.put("color", normalizeAutoImmersionColor(selection.color) ?: "#FFFF0000")
        star.put("navColorDisabled", selection.navColorDisabled)
        star.put("dialogMode", selection.dialogMode)
        star.put("popupMode", selection.popupMode)
        val oldStar = all.optJSONObject("*")
        val lift = oldStar?.opt("lift")
        if (lift != null && lift != JSONObject.NULL) star.put("lift", lift)
        all.put("*", star)
        val wrote = writeFiles(listOf(AutoStore.STYLE to all.toString()))
        if (wrote) touchModuleConfig()
        wrote
    }

    suspend fun setAppStyle(packageName: String, selection: AutoImmersionStyleSelection): Boolean =
        locked {
            val text = readText(AutoStore.STYLE) ?: return@locked false
            val all = parseJson(text)
            if (selection.style.isEmpty()) {
                val lift = all.optJSONObject(packageName)?.opt("lift")
                if (lift != null && lift != JSONObject.NULL) {
                    all.put(packageName, JSONObject().put("lift", lift))
                } else {
                    all.remove(packageName)
                }
            } else {
                val obj = JSONObject()
                obj.put("style", selection.style)
                if (selection.style == "color") {
                    obj.put(
                        "color",
                        normalizeAutoImmersionColor(selection.color) ?: "#FFFF0000",
                    )
                }
                obj.put("navColorDisabled", selection.navColorDisabled)
                obj.put("dialogMode", selection.dialogMode)
                obj.put("popupMode", selection.popupMode)
                val lift = all.optJSONObject(packageName)?.opt("lift")
                if (lift != null && lift != JSONObject.NULL) obj.put("lift", lift)
                all.put(packageName, obj)
            }
            val wrote = writeFiles(listOf(AutoStore.STYLE to all.toString()))
            if (wrote) touchModuleConfig()
            wrote
        }

    suspend fun setActStyle(key: String, selection: AutoImmersionStyleSelection): Boolean = locked {
        val text = readText(AutoStore.ACT_STYLE) ?: return@locked false
        val all = parseJson(text)
        if (selection.style.isEmpty()) {
            val lift = all.optJSONObject(key)?.opt("lift")
            if (lift != null && lift != JSONObject.NULL) {
                all.put(key, JSONObject().put("lift", lift))
            } else {
                all.remove(key)
            }
        } else {
            val obj = JSONObject()
            obj.put("style", selection.style)
            obj.put("color", normalizeAutoImmersionColor(selection.color) ?: "#FFFF0000")
            obj.put("navColorDisabled", selection.navColorDisabled)
            obj.put("dialogMode", selection.dialogMode)
            obj.put("popupMode", selection.popupMode)
            val lift = all.optJSONObject(key)?.opt("lift")
            if (lift != null && lift != JSONObject.NULL) obj.put("lift", lift)
            all.put(key, obj)
        }
        val wrote = writeFiles(listOf(AutoStore.ACT_STYLE to all.toString()))
        if (wrote) touchModuleConfig()
        wrote
    }

    suspend fun clearOwnStyles(): Boolean = locked {
        val text = readText(AutoStore.STYLE) ?: return@locked false
        val all = parseJson(text)
        val keys = ArrayList<String>()
        val iterator = all.keys()
        while (iterator.hasNext()) {
            val key = iterator.next()
            if (key != "*") keys.add(key)
        }
        for (key in keys) all.remove(key)
        val wrote = writeFiles(
            listOf(
                AutoStore.STYLE to all.toString(),
                AutoStore.ACT_STYLE to "{}",
            )
        )
        if (wrote) touchModuleConfig()
        wrote
    }

    suspend fun removeApp(packageName: String): Boolean = locked {
        val appsText = readText(AutoStore.APPS) ?: return@locked false
        val statusText = readText(AutoStore.STATUS_HIDE) ?: return@locked false
        val styleText = readText(AutoStore.STYLE) ?: return@locked false
        val actStyleText = readText(AutoStore.ACT_STYLE) ?: return@locked false
        val disabledText = readText(AutoStore.DISABLED) ?: return@locked false

        val apps = parseLines(appsText).toMutableSet().apply { remove(packageName) }
        val status = parseLines(statusText).toMutableSet().apply { remove(packageName) }
        val appStyles = parseJson(styleText).apply { remove(packageName) }
        val actStyles = parseJson(actStyleText)
        val prefix = "$packageName|"
        val styleKeys = ArrayList<String>()
        val iterator = actStyles.keys()
        while (iterator.hasNext()) {
            val key = iterator.next()
            if (key.startsWith(prefix)) styleKeys.add(key)
        }
        for (key in styleKeys) actStyles.remove(key)
        val disabled = disabledText.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith(prefix) }
            .toList()

        val wrote = writeFiles(
            listOf(
                AutoStore.APPS to linesText(apps),
                AutoStore.STATUS_HIDE to linesText(status),
                AutoStore.STYLE to appStyles.toString(),
                AutoStore.ACT_STYLE to actStyles.toString(),
                AutoStore.DISABLED to linesText(disabled),
            )
        )
        if (wrote) touchModuleConfig()
        wrote
    }

    /** 清空名单、样式和开关，但保留 root 文件本身，等价于旧页面的「清空」。 */
    suspend fun clearSettings(): Boolean = locked {
        val files = listOf(
            AutoStore.APPS to "",
            AutoStore.STYLE to "{}",
            AutoStore.ACT_STYLE to "{}",
            AutoStore.DISABLED to "",
            AutoStore.STATUS_HIDE to "",
            AutoStore.ON to "0\n",
            AutoStore.GLOBAL to "0\n",
            AutoStore.GLOBAL_EXCLUDE_SYSTEM to "1\n",
            AutoStore.LANDSCAPE_DISABLE to "0\n",
        )
        if (!writeFiles(files)) return@locked false
        AutoRules.setEnabled(appContext, false)
        touchModuleConfig()
        true
    }

    /** 卸载前清理：删除自动沉浸全部落盘文件，并关闭自动规则偏好。 */
    suspend fun cleanupAll(): Boolean = locked {
        val paths = LinkedHashSet<String>().apply {
            add(AutoStore.APPS)
            add(AutoStore.RULES)
            add(AutoStore.STYLE)
            add(AutoStore.ACT_STYLE)
            add(AutoStore.DISABLED)
            add(AutoStore.STATUS_HIDE)
            add(AutoStore.POLL)
            add(AutoStore.ON)
            add(AutoStore.GLOBAL)
            add(AutoStore.GLOBAL_EXCLUDE_SYSTEM)
            add(AutoStore.LANDSCAPE_DISABLE)
            addAll(LEGACY_EDGE_FILES)
        }
        val command = buildString {
            append("set -e\n")
            append("rm -f ")
            append(paths.joinToString(" ") { shellQuote(it) })
            append('\n')
            append("echo ").append(OK_MARKER).append('\n')
        }
        val output = Shell.run(command)
        if (output?.contains(OK_MARKER) != true) return@locked false
        // 直接改偏好而不调用 AutoRules.setEnabled(false)，避免刚删掉的 dsh_auto_on 又被写回来。
        PrefStore.sp(appContext).edit().putBoolean(AutoRules.PREF_ON, false).apply()
        touchModuleConfig()
        true
    }

    suspend fun loadActivityRules(packageName: String): AutoImmersionActivityRules? =
        withContext(Dispatchers.IO) {
            val disabledText = readText(AutoStore.DISABLED) ?: return@withContext null
            val styleText = readText(AutoStore.ACT_STYLE) ?: return@withContext null
            val activities = try {
                appContext.packageManager.getPackageInfo(packageName, PackageManager.GET_ACTIVITIES)
                    .activities
                    ?.mapNotNull { it?.name }
                    ?.sorted()
                    .orEmpty()
            } catch (_: Throwable) {
                emptyList()
            }
            AutoImmersionActivityRules(
                activities = activities,
                disabled = parseLines(disabledText),
                actStyles = parseJson(styleText),
            )
        }

    suspend fun saveActivityDisabled(
        packageName: String,
        activities: List<String>,
        disabledActivities: Set<String>,
    ): Boolean = locked {
        val text = readText(AutoStore.DISABLED) ?: return@locked false
        val prefix = "$packageName|"
        val kept = text.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith(prefix) }
            .toList()
        val appended = activities.distinct()
            .filter { it in disabledActivities }
            .map { prefix + it }
        val wrote = writeFiles(listOf(AutoStore.DISABLED to linesText(kept + appended)))
        if (wrote) touchModuleConfig()
        wrote
    }

    suspend fun forceStop(packageName: String): Boolean = withContext(Dispatchers.IO) {
        val command = "set -e\nam force-stop ${shellQuote(packageName)}\necho $OK_MARKER\n"
        Shell.run(command)?.contains(OK_MARKER) == true
    }

    suspend fun launchIntent(packageName: String): android.content.Intent? =
        withContext(Dispatchers.IO) {
            try {
                appContext.packageManager.getLaunchIntentForPackage(packageName)
            } catch (_: Throwable) {
                null
            }
        }

    private suspend fun <T> locked(block: suspend () -> T): T = withContext(Dispatchers.IO) {
        writeMutex.withLock { block() }
    }

    private fun writeSimpleFiles(vararg files: Pair<String, String>): Boolean {
        val wrote = writeFiles(files.toList())
        if (wrote) touchModuleConfig()
        return wrote
    }

    private fun writeFiles(files: List<Pair<String, String>>): Boolean {
        val script = buildString {
            append("set -e\n")
            for ((path, content) in files) {
                val encoded = Base64.encodeToString(
                    content.toByteArray(Charsets.UTF_8),
                    Base64.NO_WRAP,
                )
                val temp = "$path.dsh.tmp"
                append("printf '%s' '").append(encoded).append("' | base64 -d > ")
                append(shellQuote(temp)).append('\n')
                append("chmod 644 ").append(shellQuote(temp)).append('\n')
                append("chcon u:object_r:system_data_file:s0 ")
                append(shellQuote(temp)).append(" 2>/dev/null || true\n")
                append("mv -f ").append(shellQuote(temp)).append(' ')
                append(shellQuote(path)).append('\n')
                append("chmod 644 ").append(shellQuote(path)).append('\n')
                append("chcon u:object_r:system_data_file:s0 ")
                append(shellQuote(path)).append(" 2>/dev/null || true\n")
            }
            append("echo ").append(OK_MARKER).append('\n')
        }
        return Shell.run(script)?.contains(OK_MARKER) == true
    }

    private fun readText(path: String): String? =
        Shell.run("cat ${shellQuote(path)} 2>/dev/null")

    private fun touchModuleConfig() {
        try {
            ModuleConfig.write(appContext)
        } catch (_: Throwable) {
        }
    }

    private companion object {
        val writeMutex = Mutex()

        const val OK_MARKER = "__DSH_AUTO_OK__"
        const val MARK_APPS = "__DSH_AUTO_READ_APPS__"
        const val MARK_STYLE = "__DSH_AUTO_READ_STYLE__"
        const val MARK_ACT_STYLE = "__DSH_AUTO_READ_ACT_STYLE__"
        const val MARK_GLOBAL = "__DSH_AUTO_READ_GLOBAL__"
        const val MARK_GLOBAL_EXCLUDE = "__DSH_AUTO_READ_GLOBAL_EXCLUDE__"
        const val MARK_LANDSCAPE = "__DSH_AUTO_READ_LANDSCAPE__"

        val READ_MARKERS = mapOf(
            MARK_APPS to "apps",
            MARK_STYLE to "style",
            MARK_ACT_STYLE to "actStyle",
            MARK_GLOBAL to "global",
            MARK_GLOBAL_EXCLUDE to "globalExclude",
            MARK_LANDSCAPE to "landscape",
        )

        /** 旧清理逻辑里还会删这些自动规则遗留文件，其余路径都来自 AutoStore。 */
        val LEGACY_EDGE_FILES = listOf(
            "/data/system/dsh_auto_edge",
            "/data/system/dsh_auto_edge_yes",
            "/data/system/dsh_auto_edge_no",
        )

        fun flagText(on: Boolean): String = if (on) "1\n" else "0\n"

        fun parseLines(text: String): Set<String> {
            val result = LinkedHashSet<String>()
            for (line in text.lineSequence()) {
                val value = line.trim()
                if (value.isNotEmpty()) result.add(value)
            }
            return result
        }

        fun linesText(lines: Collection<String>): String =
            if (lines.isEmpty()) "" else lines.joinToString("\n") + "\n"

        fun parseJson(text: String): JSONObject = try {
            if (text.isBlank()) JSONObject() else JSONObject(text)
        } catch (_: Throwable) {
            JSONObject()
        }

        fun isSystemApp(info: ApplicationInfo): Boolean =
            (info.flags and (
                ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP
                )) != 0

        fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"
    }
}
