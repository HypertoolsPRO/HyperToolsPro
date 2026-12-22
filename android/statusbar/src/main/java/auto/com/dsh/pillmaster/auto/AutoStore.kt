package com.dsh.pillmaster.auto

/** 自动沉浸所有落盘位置（唯一来源，Hook 侧的 Java 常量与此保持一致）。 */
object AutoStore {
    private const val DIR = "/data/system"

    const val APPS = "$DIR/dsh_auto_apps.txt"
    const val RULES = "$DIR/dsh_auto_rules.tsv"
    const val STYLE = "$DIR/dsh_auto_app_style.json"
    const val ACT_STYLE = "$DIR/dsh_auto_act_style.json"
    const val DISABLED = "$DIR/dsh_auto_disabled.tsv"
    const val STATUS_HIDE = "$DIR/dsh_auto_statusbar_apps.txt"
    const val POLL = "$DIR/dsh_auto_poll"
    const val ON = "$DIR/dsh_auto_on"
    const val GLOBAL = "$DIR/dsh_auto_global"
    const val LANDSCAPE_DISABLE = "$DIR/dsh_auto_landscape_disable"
    const val GLOBAL_EXCLUDE_SYSTEM = "$DIR/dsh_auto_global_exclude_system"
    const val DAEMON_LOG = "/sdcard/Download/DSH-Go/dsh_auto-daemon.log"
}
