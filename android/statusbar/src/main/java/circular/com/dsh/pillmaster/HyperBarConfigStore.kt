package com.dsh.pillmaster

import android.util.Base64
import com.cyzah.circular.framework.device.RootShell
import com.hyperlyric.status.combinedstatus.model.CombinedStatusConfig
import com.hyperlyric.status.combinedstatus.model.CombinedStyle
import org.json.JSONObject

/** App-process preview cache; also writes the SystemUI config used for live style switching. */
object HyperBarConfigStore {
    private const val FILE = "/data/system/dsh_hyperbar_config.json"
    @Volatile @JvmStatic var current: CombinedStatusConfig? = null

    private fun styleFor(id: Int): CombinedStyle = when (id) {
        1 -> CombinedStyle.CAPSULE
        2 -> CombinedStyle.CRESCENT
        else -> CombinedStyle.IOS26
    }

    /** Enable HyperBar for a selected style, or disable it while Circular is selected. */
    @JvmStatic fun updateEngine(styleId: Int, enabled: Boolean) {
        Thread {
            try {
                val existing = try {
                    val p = RootShell.start("cat $FILE 2>/dev/null", true)
                    val text = p.inputStream.bufferedReader().use { it.readText() }.trim()
                    p.waitFor()
                    if (text.isEmpty()) null else CombinedStatusConfig.fromJsonObject(JSONObject(text))
                } catch (_: Throwable) {
                    null
                }
                val style = styleFor(styleId)
                var cfg = existing ?: CombinedStatusConfig(enabled = enabled, style = style)
                cfg = cfg.copy(enabled = enabled, style = style)
                if (enabled) {
                    cfg = cfg.edit(style) {
                        it.copy(showNetworkLabel = true, numbers = true)
                    }
                }
                current = cfg
                val json = cfg.toJsonObject().toString()
                val b64 = Base64.encodeToString(json.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                RootShell.start("echo '$b64' | base64 -d > $FILE; chmod 644 $FILE", true).waitFor()
            } catch (_: Throwable) {
            }
        }.start()
    }
}
