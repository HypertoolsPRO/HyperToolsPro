package com.dsh.pillmaster;

import android.content.Context;
import android.content.Intent;

/** App 侧：把屏幕缺口开关同步给 system_server 里的 CutoutFeatures。 */
final class CutoutClient {

    static final String ACTION = "io.github.hypertoolspro.CUTOUT";
    static final String EXTRA_HIDE = "hide";
    static final String EXTRA_CUTOUT_ONLY = "cutoutOnly";
    static final String EXTRA_CUTOUT_APPS = "cutoutApps";
    static final String EXTRA_LIFT = "liftHeight";
    static final String HIDE_FILE = "/data/system/dsh_cutout_hide";
    static final String CUTOUT_ONLY_FILE = "/data/system/dsh_cutout_only";
    static final String CUTOUT_APPS_FILE = "/data/system/dsh_cutout_apps.txt";
    static final String DEBUG_FILE = "/data/system/dsh_cutout_debug";
    static final String LIFT_FILE = "/data/system/dsh_lift_height";

    private CutoutClient() {
    }

    static void push(Context context, Cfg cfg) {
        String hide = cfg.hideCutout ? "1" : "0";
        String only = cfg.cutoutOnly ? "1" : "0";
        String apps = cfg.cutoutApps == null ? "" : cfg.cutoutApps.replace("'", "");
        try {
            Intent i = new Intent(ACTION);
            i.putExtra(EXTRA_HIDE, cfg.hideCutout);
            i.putExtra(EXTRA_CUTOUT_ONLY, cfg.cutoutOnly);
            i.putExtra(EXTRA_CUTOUT_APPS, apps);
            i.putExtra(EXTRA_LIFT, cfg.liftHeightDp);
            context.sendBroadcast(i);
        } catch (Throwable ignored) {
        }
        // system_server 还没注册好或者没有收到广播时，用 root 直接落盘，保证下次开机生效。
        // root 调用放进后台线程，避免每次回到界面都卡一下。
        Bg.run(() -> {
        if (Sh.hasRoot()) {
            Sh.run("echo " + hide + " > " + HIDE_FILE
                    + " ; chmod 644 " + HIDE_FILE
                    + " ; echo " + only + " > " + CUTOUT_ONLY_FILE
                    + " ; chmod 644 " + CUTOUT_ONLY_FILE
                    + " ; echo '" + apps + "' > " + CUTOUT_APPS_FILE
                    + " ; chmod 644 " + CUTOUT_APPS_FILE
                    + " ; echo " + cfg.liftHeightDp + " > " + LIFT_FILE
                    + " ; chmod 644 " + LIFT_FILE);
        }
        });
    }
}
