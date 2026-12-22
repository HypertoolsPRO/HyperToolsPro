package io.github.hypertoolspro.xposed.islanddispatch.definition

object IslandDispatchContract {
    const val ACTION = "io.github.hypertoolspro.ACTION_SHOW_ISLAND"
    const val ACTION_CANCEL = "io.github.hypertoolspro.ACTION_CANCEL_ISLAND"
    const val ACTION_CONFIG_REFRESH = "io.github.hypertoolspro.ACTION_CONFIG_REFRESH"
    const val ACTION_CONFIG_CHANGED = "io.github.hypertoolspro.ACTION_CONFIG_CHANGED"

    /** 调试工具：手动触发一次系统防烧屏位移。 */
    const val ACTION_DEBUG_BURN_IN_SHIFT = "io.github.hypertoolspro.action.DEBUG_BURN_IN_SHIFT"
    const val EXTRA_NOTIF_ID = "notif_id"
    const val EXTRA_SUPPRESS_SOURCE_HEADS_UP =
        "hypertools.suppress_source_heads_up"
    const val EXTRA_PROXY_ACTION = "hypertools.proxy_action"

    const val PERM = "io.github.hypertoolspro.SEND_ISLAND"
    const val NOTIF_ID = 0x48594944

    const val CHANNEL_ID = "hypertools_dispatcher"
    const val CHANNEL_NAME = "HyperTools"
    const val SILENT_CHANNEL_ID = "hypertools_dispatcher_silent"
    const val SILENT_CHANNEL_NAME = "HyperTools Silent"
    const val TAG = "HyperTools[Dispatcher]"
}
