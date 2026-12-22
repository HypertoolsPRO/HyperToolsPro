package com.dsh.pillmaster;

/** 安全模式：停用系统框架（system_server）里的侵入式 Hook，用于排查崩溃/重启。 */
final class SafeMode {

    private SafeMode() {
    }

    static boolean enabled() {
        try {
            de.robv.android.xposed.XSharedPreferences x =
                    new de.robv.android.xposed.XSharedPreferences(
                            "io.github.hypertoolspro", "config");
            x.reload();
            return x.getBoolean("safeMode", false);
        } catch (Throwable t) {
            return false;
        }
    }
}
