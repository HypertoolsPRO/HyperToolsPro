package io.github.hypertoolspro.pet

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Receives foreground-app changes from the SystemUI module and resolves the
 * scene-selected pet model. Protected by android.permission.STATUS_BAR_SERVICE
 * in the manifest, so only SystemUI / the system can send it.
 */
class PetSceneReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_FOREGROUND) return
        val packageName = intent.getStringExtra(EXTRA_FOREGROUND)?.trim().orEmpty()
        if (packageName.isEmpty()) return
        val pending = goAsync()
        PetSceneRuntime.requestRecompute(
            context = context.applicationContext,
            foregroundPackage = packageName,
            onDone = { pending.finish() },
        )
    }

    companion object {
        const val ACTION_FOREGROUND = "io.github.hypertoolspro.pet.FOREGROUND"
        const val EXTRA_FOREGROUND = "foreground_package"
    }
}
