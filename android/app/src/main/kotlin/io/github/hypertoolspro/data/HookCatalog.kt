package io.github.hypertoolspro.data

import android.content.Context
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.query.enums.StringMatchType

/**
 * 扫描本 APK 里的 Hook，供「Hook 管理」页面列出。
 *
 * 既包括继承 `BaseHook` 的顶层 Hook，也包括不继承 `BaseHook` 但在模块内以 `*Hook`
 * 命名的子 Hook / 安装器。这样新增 Hook 类不需要再手工登记；其中子 Hook 的停用入口
 * 由各安装器自行检查调试名单。
 *
 * 用 DexKit 读 dex 而不是 `Class.forName`，因为 libxposed api 是 `compileOnly`，
 * App 进程并没有那些类，真正加载 hook 类只会白白触发类解析。
 *
 * 结果按 APK 缓存（同一安装包内不会变）。
 */
object HookCatalog {

    private const val BASE_HOOK = "io.github.hypertoolspro.xposed.hook.BaseHook"
    private const val BASE_HOOK_SIMPLE_NAME = "BaseHook"
    private const val APP_PACKAGE_PREFIX = "io.github.hypertoolspro."
    private const val DEXKIT_LIBRARY = "dexkit"

    @Volatile
    private var cached: List<String>? = null

    /** 可能耗时数百毫秒，务必在 IO 线程调用。 */
    fun load(context: Context): List<String> {
        cached?.let { return it }
        val names = scan(context)
        if (names.isNotEmpty()) cached = names
        return names
    }

    private fun scan(context: Context): List<String> = runCatching {
        System.loadLibrary(DEXKIT_LIBRARY)
        val apkPath = context.applicationInfo.sourceDir
        DexKitBridge.create(apkPath).use { bridge ->
            val names = linkedSetOf<String>()
            bridge.findClass {
                matcher { superClass(BASE_HOOK) }
            }.forEach { addHookName(names, it.name, it.simpleName) }
            bridge.findClass {
                matcher { className("Hook", StringMatchType.EndsWith, false) }
            }.forEach { addHookName(names, it.name, it.simpleName) }
            names.filter { it != BASE_HOOK_SIMPLE_NAME }.sorted()
        }
    }.getOrDefault(emptyList())

    private fun addHookName(names: MutableSet<String>, className: String, simpleName: String) {
        if (!className.startsWith(APP_PACKAGE_PREFIX) || className.contains('$')) return
        if (simpleName.isBlank() || simpleName == BASE_HOOK_SIMPLE_NAME) return
        names += simpleName
    }
}
