package io.github.hypertoolspro.xposed.islanddispatch

import android.content.Context
import io.github.hypertoolspro.xposed.islanddispatch.broadcast.IslandDispatcherBroadcaster
import io.github.hypertoolspro.xposed.ConfigManager
import io.github.hypertoolspro.data.IslandMaster
import io.github.hypertoolspro.xposed.islanddispatch.core.IslandDispatchState
import io.github.hypertoolspro.xposed.islanddispatch.definition.IslandDispatchContract
import io.github.hypertoolspro.xposed.islanddispatch.definition.IslandRequest
import io.github.hypertoolspro.xposed.islanddispatch.invoke.IslandDispatcherNotifier
import io.github.hypertoolspro.xposed.islanddispatch.receiver.IslandDispatcherReceiver
import io.github.hypertoolspro.xposed.log
import io.github.libxposed.api.XposedModule

object IslandDispatcher {

    const val ACTION = IslandDispatchContract.ACTION
    const val ACTION_CANCEL = IslandDispatchContract.ACTION_CANCEL
    const val EXTRA_NOTIF_ID = IslandDispatchContract.EXTRA_NOTIF_ID
    const val PERM = IslandDispatchContract.PERM
    const val NOTIF_ID = IslandDispatchContract.NOTIF_ID
    const val CHANNEL_ID = IslandDispatchContract.CHANNEL_ID
    const val SILENT_CHANNEL_ID = IslandDispatchContract.SILENT_CHANNEL_ID

    private val registerLock = Any()

    fun register(context: Context, xposedModule: XposedModule) {
        if (IslandDispatchState.registered) return
        synchronized(registerLock) {
            if (IslandDispatchState.registered) return
            val appCtx = context.applicationContext ?: context
            IslandDispatchState.module = xposedModule
            IslandDispatcherNotifier.ensureChannels(appCtx)
            IslandDispatcherReceiver.register(appCtx)
            IslandDispatchState.registered = true
            ConfigManager.init(xposedModule)
            ConfigManager.addChangeListener(IslandMaster.PREF_KEY) {
                if (!ConfigManager.isIslandMasterEnabled()) {
                    IslandDispatcherNotifier.cancelAll(appCtx)
                }
            }
            xposedModule.log { "${IslandDispatchContract.TAG}: registered in pid=${android.os.Process.myPid()}" }
        }
    }

    fun post(context: Context, request: IslandRequest): Boolean =
        IslandDispatcherNotifier.post(context, request)

    /**
     * 本次代发实际使用的通知 ID。取消 / 预清空同一条代发通知时必须用同一个 ID，
     * 否则会清错槽位（可见代发与「仅上岛」的代发槽位不同，见 [IslandDispatcherNotifier.resolveNotificationId]）。
     */
    fun resolveNotificationId(request: IslandRequest): Int =
        IslandDispatcherNotifier.resolveNotificationId(request)

    fun sendBroadcast(context: Context, request: IslandRequest) {
        IslandDispatcherBroadcaster.send(context, request)
    }

    fun cancel(context: Context, notifId: Int) {
        IslandDispatcherNotifier.cancel(context, notifId)
    }
}
