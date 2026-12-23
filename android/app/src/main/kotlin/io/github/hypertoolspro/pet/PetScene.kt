package io.github.hypertoolspro.pet

import android.content.Context
import android.util.Log
import io.github.hypertoolspro.compose.data.FlutterPrefsRepository
import org.json.JSONObject
import java.util.concurrent.Executors
import kotlin.random.Random

internal data class PetSceneRule(
    val visible: Boolean = true,
    val modelId: String? = null,
)

internal data class PetScenes(
    val defaultVisible: Boolean = true,
    val rules: Map<String, PetSceneRule> = emptyMap(),
) {
    fun rule(packageName: String): PetSceneRule =
        rules[packageName] ?: PetSceneRule(visible = defaultVisible, modelId = null)
}

/** JSON storage shared with the PET-ISLAND scene page and the pet notification. */
internal object PetSceneStore {
    fun decode(raw: String?): PetScenes {
        if (raw.isNullOrBlank()) return PetScenes()
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return PetScenes()
        val defaultVisible = json.optBoolean("defaultVisible", true)
        val apps = json.optJSONObject("apps") ?: JSONObject()
        val result = LinkedHashMap<String, PetSceneRule>()
        for (packageName in apps.keys()) {
            val item = apps.optJSONObject(packageName) ?: continue
            val model = item.optString("model", "").takeIf { it.isNotBlank() && it != "null" }
            result[packageName] = PetSceneRule(
                visible = item.optBoolean("visible", defaultVisible),
                modelId = model,
            )
        }
        return PetScenes(defaultVisible, result)
    }

    fun encode(scenes: PetScenes): String {
        if (scenes.defaultVisible && scenes.rules.isEmpty()) return ""
        val json = JSONObject()
            .put("defaultVisible", scenes.defaultVisible)
        val apps = JSONObject()
        for ((packageName, rule) in scenes.rules) {
            val item = JSONObject().put("visible", rule.visible)
            rule.modelId?.let { item.put("model", it) }
            apps.put(packageName, item)
        }
        json.put("apps", apps)
        return json.toString()
    }

    fun withRule(scenes: PetScenes, packageName: String, rule: PetSceneRule): PetScenes {
        val rules = LinkedHashMap(scenes.rules)
        if (rule.visible == scenes.defaultVisible && rule.modelId == null) {
            rules.remove(packageName)
        } else {
            rules[packageName] = rule
        }
        return scenes.copy(rules = rules)
    }
}

/**
 * Resolves the effective pet-island model for the current foreground app and
 * publishes the derived values to the SystemUI overlay.
 *
 * The globally selected model in [CatDenSettings.MODEL_ID] is deliberately left
 * untouched: widgets and the pet-management UI continue to follow the global
 * selection, while only the separate pet island follows scenes.
 */
internal object PetSceneRuntime {
    private const val TAG = "HyperTools[PetScene]"
    private const val KEY_FOREGROUND = "foreground_package"
    private const val KEY_RANDOM_MODEL = "random_model"

    private val executor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "PetSceneRuntime").apply { isDaemon = true }
    }

    fun requestRecompute(
        context: Context,
        foregroundPackage: String? = null,
        forceRandom: Boolean = false,
        onDone: (() -> Unit)? = null,
    ) {
        val app = context.applicationContext
        executor.execute {
            try {
                recompute(app, foregroundPackage, forceRandom)
            } catch (error: Throwable) {
                Log.w(TAG, "scene resolve failed", error)
            } finally {
                onDone?.invoke()
            }
        }
    }

    /** The model the separate pet notification/overlay should use; null means hidden. */
    fun islandModelId(prefs: FlutterPrefsRepository): String? {
        val global = prefs.getString(CatDenSettings.MODEL_ID)
        val sceneMode = prefs.getBoolean(CatDenSettings.RANDOM_SWITCH_MODEL, false) ||
            prefs.getBoolean(CatDenSettings.AUTO_SWITCH_MODEL, false)
        val separate = CatDenSettings.displayMode(prefs.getString(CatDenSettings.DISPLAY_MODE)) ==
            CatDenSettings.SEPARATE
        if (!sceneMode || !separate) return global.takeIf(String::isNotBlank)
        if (!prefs.getBoolean(
                CatDenSettings.SCENE_EFFECTIVE_VISIBLE,
                CatDenSettings.SCENE_EFFECTIVE_VISIBLE_DEFAULT,
            )
        ) return null
        return prefs.getString(CatDenSettings.SCENE_EFFECTIVE_MODEL)
            .takeIf(String::isNotBlank) ?: global.takeIf(String::isNotBlank)
    }

    private fun recompute(app: Context, foreground: String?, forceRandom: Boolean) {
        val prefs = FlutterPrefsRepository(app)
        val state = app.getSharedPreferences(CatDenSettings.SCENE_STATE_PREFS, Context.MODE_PRIVATE)
        val previousForeground = state.getString(KEY_FOREGROUND, "").orEmpty()
        val newForeground = foreground?.trim().orEmpty()
        val foregroundChanged = newForeground.isNotEmpty() && newForeground != previousForeground
        if (newForeground.isNotEmpty()) {
            state.edit().putString(KEY_FOREGROUND, newForeground).apply()
        }
        val activeForeground = newForeground.ifEmpty { previousForeground }

        val randomMode = prefs.getBoolean(CatDenSettings.RANDOM_SWITCH_MODEL, false)
        val autoMode = !randomMode && prefs.getBoolean(CatDenSettings.AUTO_SWITCH_MODEL, false)
        val globalModel = prefs.getString(CatDenSettings.MODEL_ID)
        val store = PetModelStore(app)

        var visible = true
        var model = globalModel
        if (randomMode) {
            val installed = store.models()
                .map { it.id }
                .filter(::isPetModelId)
            if (installed.isNotEmpty()) {
                val currentRandom = state.getString(KEY_RANDOM_MODEL, "").orEmpty()
                val shouldPick = forceRandom || foregroundChanged ||
                    currentRandom.isBlank() || currentRandom !in installed
                val chosen = if (shouldPick) {
                    val candidates = if (installed.size > 1) installed.filter { it != currentRandom } else installed
                    candidates[Random.nextInt(candidates.size)]
                } else {
                    currentRandom
                }
                if (chosen != currentRandom) {
                    state.edit().putString(KEY_RANDOM_MODEL, chosen).apply()
                }
                model = chosen
                store.ensurePublished(chosen)
            } else {
                model = ""
            }
        } else if (autoMode) {
            val scenes = PetSceneStore.decode(prefs.getString(CatDenSettings.SCENES))
            val rule = scenes.rule(activeForeground)
            if (!rule.visible) {
                visible = false
                model = ""
            } else {
                val candidate = rule.modelId
                    ?.takeIf { isPetModelId(it) && store.model(it) != null }
                    ?: globalModel
                model = candidate
                if (model.isNotBlank() && store.model(model) != null) {
                    store.ensurePublished(model)
                }
            }
        }

        val oldVisible = prefs.getBoolean(
            CatDenSettings.SCENE_EFFECTIVE_VISIBLE,
            CatDenSettings.SCENE_EFFECTIVE_VISIBLE_DEFAULT,
        )
        val oldModel = prefs.getString(CatDenSettings.SCENE_EFFECTIVE_MODEL)
        val revision = prefs.getLong(CatDenSettings.SCENE_REVISION, 0L) + 1L
        prefs.putBoolean(CatDenSettings.SCENE_EFFECTIVE_VISIBLE, visible)
        prefs.putString(CatDenSettings.SCENE_EFFECTIVE_MODEL, model)
        prefs.putLong(CatDenSettings.SCENE_REVISION, revision)
        if (oldVisible != visible || oldModel != model) {
            PetIslandNotification.refresh(app)
        }
    }

}

/** Effective model for the island overlay in SystemUI. */
internal fun effectiveIslandModelId(
    globalModel: String,
    separate: Boolean,
    randomMode: Boolean,
    autoMode: Boolean,
    effectiveVisible: Boolean,
    effectiveModel: String,
): String {
    if (!separate || !(randomMode || autoMode)) return globalModel
    if (!effectiveVisible) return ""
    return effectiveModel.ifBlank { globalModel }
}
