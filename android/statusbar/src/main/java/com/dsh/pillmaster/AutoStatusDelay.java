package com.dsh.pillmaster;

import android.content.Context;

/** 自动规则页读写状态栏隐藏延迟，SystemUI 通过配置广播热更新。 */
public final class AutoStatusDelay {

    private AutoStatusDelay() {
    }

    public static int get(Context c) {
        try {
            return Cfg.clamp(PrefStore.load(c).statusBarHideDelaySec, 0, 30);
        } catch (Throwable t) {
            return 3;
        }
    }

    public static void ensureFile(Context c) {
        try {
            int v = get(c);
            Sh.exec("echo " + v + " > /data/system/dsh_statusbar_delay; chmod 644 /data/system/dsh_statusbar_delay; "
                    + "chcon u:object_r:system_data_file:s0 /data/system/dsh_statusbar_delay 2>/dev/null");
        } catch (Throwable ignored) {
        }
    }

    public static void set(Context c, int seconds) {
        try {
            Cfg cfg = PrefStore.load(c);
            cfg.statusBarHideDelaySec = Cfg.clamp(seconds, 0, 30);
            PrefStore.save(c, cfg);
            PrefStore.push(c, cfg);
            try {
                Sh.exec("echo " + cfg.statusBarHideDelaySec
                        + " > /data/system/dsh_statusbar_delay; chmod 644 /data/system/dsh_statusbar_delay; "
                        + "chcon u:object_r:system_data_file:s0 /data/system/dsh_statusbar_delay 2>/dev/null");
            } catch (Throwable ignored) {
            }
            ModuleConfig.write(c);
        } catch (Throwable ignored) {
        }
    }
}
