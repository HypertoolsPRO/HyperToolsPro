package io.github.hypertoolspro

import android.app.LocaleManager
import android.content.Context
import org.json.JSONObject
import java.util.Locale

/**
 * 硬编码界面文案的多语言兜底。
 *
 * 资源文案继续由 Android 的 values-* 提供；这里只处理历史上直接写在 Kotlin/Compose
 * 字符串里的界面文字。本对象不依赖 Compose，供 Hook 进程安全调用；界面侧通过
 * AppTextUi 观察语言变化。
 */
internal object AppText {
    private var appContext: Context? = null
    private val loaded = mutableMapOf<String, Map<String, String>>()

    @Volatile
    private var language = "en"

    fun init(context: Context) {
        if (appContext == null) {
            appContext = context.applicationContext
            load()
            refresh(context)
        }
    }

    fun refresh(context: Context) {
        language = resolveLanguage(context.applicationContext ?: context)
    }

    fun tr(source: String): String {
        val language = language
        if (language == "zh") return source
        return loaded[language]?.get(source)
            ?: loaded["en"]?.get(source)
            ?: source
    }

    fun trFmt(source: String, vararg args: Any?): String =
        String.format(Locale.ROOT, tr(source), *args)

    private fun resolveLanguage(context: Context): String {
        val manager = context.getSystemService(LocaleManager::class.java)
        val applicationLocales = manager?.applicationLocales
        val tag = if (applicationLocales != null && !applicationLocales.isEmpty) {
            applicationLocales[0].toLanguageTag()
        } else {
            context.resources.configuration.locales[0].toLanguageTag()
        }
        val language = tag.substringBefore('-').lowercase(Locale.ROOT)
        return when (language) {
            "zh" -> "zh"
            "ja" -> "ja"
            "ru" -> "ru"
            "tr" -> "tr"
            "ar" -> "ar"
            "pt" -> "pt"
            "en" -> "en"
            else -> "en"
        }
    }

    private fun load() {
        if (loaded.isNotEmpty()) return
        val context = appContext ?: return
        try {
            val json = context.assets.open("ui_i18n.json").bufferedReader().use { it.readText() }
            val root = JSONObject(json)
            for (key in root.keys()) {
                val language = root.optJSONObject(key) ?: continue
                val map = HashMap<String, String>(language.length())
                val keys = language.keys()
                while (keys.hasNext()) {
                    val source = keys.next()
                    map[source] = language.optString(source)
                }
                loaded[key] = map
            }
        } catch (_: Throwable) {
            // 资源缺失时保持原样，避免影响启动。
        }
    }
}
