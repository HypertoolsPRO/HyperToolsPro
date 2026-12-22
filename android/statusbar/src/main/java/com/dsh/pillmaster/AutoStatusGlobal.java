package com.dsh.pillmaster;

import android.content.Context;

/** 状态栏沉浸全局开关；同时写文件给 system_server 读取。 */
public final class AutoStatusGlobal {

    private AutoStatusGlobal() {
    }

    public static boolean get(Context c) {
        try {
            return PrefStore.load(c).statusBarHideGlobal;
        } catch (Throwable t) {
            return false;
        }
    }

    public static void set(Context c, boolean on) {
        try {
            Cfg cfg = PrefStore.load(c);
            cfg.statusBarHideGlobal = on;
            PrefStore.save(c, cfg);
            PrefStore.push(c, cfg);
            writeFile(on ? "1" : "0");
            ModuleConfig.write(c);
        } catch (Throwable ignored) {
        }
    }

    public static void ensure(Context c) {
        try {
            writeFile(get(c) ? "1" : "0");
        } catch (Throwable ignored) {
        }
    }

    private static void writeFile(String value) {
        try {
            Sh.exec("echo " + value + " > /data/system/dsh_statusbar_global; "
                    + "chmod 644 /data/system/dsh_statusbar_global; "
                    + "chcon u:object_r:system_data_file:s0 /data/system/dsh_statusbar_global 2>/dev/null");
        } catch (Throwable ignored) {
        }
    }
}
