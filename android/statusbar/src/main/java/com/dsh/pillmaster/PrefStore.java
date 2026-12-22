package com.dsh.pillmaster;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import java.io.File;
import java.io.FileOutputStream;

/** 设置写盘 + 跨进程广播通道。 */
public final class PrefStore {

    public static final String PKG = "io.github.hypertoolspro";
    public static final String FILE = "config";
    public static final String EXT_SUB = "config.xml";

    public static final String ACTION_CONFIG = PKG + ".CONFIG";
    public static final String ACTION_PING = PKG + ".PING";
    public static final String ACTION_PONG = PKG + ".PONG";
    public static final String ACTION_CLEAR = PKG + ".CLEAR";
    public static final String ACTION_ISLAND_REFRESH = PKG + ".ISLAND_REFRESH";
    public static final String ACTION_5G_SET = PKG + ".5GSET";
    public static final String ACTION_CHARGE_DEMO = PKG + ".CHARGEDEMO";
    public static final String ACTION_HYPERBAR_CONFIG = PKG + ".HYPERBAR_CONFIG";

    private PrefStore() {
    }

    public static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public static Cfg load(Context c) {
        Cfg cfg = new Cfg();
        cfg.read(sp(c));
        return cfg;
    }

    public static void save(final Context c, final Cfg cfg) {
        SharedPreferences.Editor e = sp(c).edit();
        cfg.write(e);
        e.apply();
        push(c, cfg);
        // 磁盘镜像 / 模块快照放后台，避免每次保存卡一下
        Bg.run(() -> {
            try {
                makeReadable(c);
                writeExternal(c, cfg);
            } catch (Throwable ignored) {
            }
            ModuleConfig.writeNow(c);
        });
    }

    public static void push(Context c, Cfg cfg) {
        try {
            Intent i = new Intent(ACTION_CONFIG);
            cfg.putTo(i);
            i.addFlags(Intent.FLAG_RECEIVER_REGISTERED_ONLY);
            c.sendBroadcast(i);
        } catch (Throwable ignored) {
        }
    }

    public static void clearLog(Context c) {
        try {
            c.sendBroadcast(new Intent(ACTION_CLEAR));
        } catch (Throwable ignored) {
        }
    }

    public static void ping(Context c) {
        try {
            c.sendBroadcast(new Intent(ACTION_PING));
        } catch (Throwable ignored) {
        }
    }

    private static void makeReadable(Context c) {
        try {
            File dir = new File(c.getDataDir(), "shared_prefs");
            File f = new File(dir, EXT_SUB);
            if (dir.exists()) {
                dir.setReadable(true, false);
                dir.setExecutable(true, false);
            }
            if (f.exists()) {
                f.setReadable(true, false);
            }
            c.getDataDir().setExecutable(true, false);
        } catch (Throwable ignored) {
        }
    }

    /** systemui 读不到 data/data 时，用外部媒体目录的副本兜底。 */
    public static File externalFile(Context c) {
        try {
            File[] dirs = c.getExternalMediaDirs();
            if (dirs == null || dirs.length == 0 || dirs[0] == null) {
                return null;
            }
            if (!dirs[0].exists()) {
                dirs[0].mkdirs();
            }
            return new File(dirs[0], EXT_SUB);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void writeExternal(Context c, Cfg cfg) {
        File f = externalFile(c);
        if (f == null) {
            return;
        }
        FileOutputStream out = null;
        try {
            StringBuilder sb = new StringBuilder();
            sb.append("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n");
            put(sb, "enabled", cfg.enabled);
            put(sb, "showMode", cfg.showMode);
            put(sb, "alpha", cfg.alpha);
            put(sb, "lenScale", cfg.lenScale);
            put(sb, "thickScale", cfg.thickScale);
            put(sb, "handleOffsetDp", cfg.handleOffsetDp);
            put(sb, "touchReveal", cfg.touchReveal);
            put(sb, "autoHideOnActivity", cfg.autoHideOnActivity);
            put(sb, "autoHideMs", cfg.autoHideMs);
            put(sb, "wakeZoneDp", cfg.wakeZoneDp);
            put(sb, "netEnabled", cfg.netEnabled);
            put(sb, "netStyle", cfg.netStyle);
            put(sb, "netIndicator", cfg.netIndicator);
            put(sb, "netLowLevel", cfg.netLowLevel);
            put(sb, "netHideSlow", cfg.netHideSlow);
            put(sb, "netHideUnit", cfg.netHideUnit);
            put(sb, "netAlign", cfg.netAlign);
            put(sb, "netBold", cfg.netBold);
            put(sb, "fiveGEnabled", cfg.fiveGEnabled);
            put(sb, "freeformEnabled", cfg.freeformEnabled);
            put(sb, "netWeightPct", cfg.netWeightPct);
            put(sb, "netFontSize", cfg.netFontSize);
            put(sb, "netFixedWidth", cfg.netFixedWidth);
            put(sb, "netMarginLeft", cfg.netMarginLeft);
            put(sb, "netMarginRight", cfg.netMarginRight);
            put(sb, "netOffsetY", cfg.netOffsetY);
            put(sb, "netClockStyle", cfg.netClockStyle);
            put(sb, "settingsEntry", cfg.settingsEntry);
            put(sb, "hideLauncherIcon", cfg.hideLauncherIcon);
            put(sb, "hideCutout", cfg.hideCutout);
            put(sb, "cutoutOnly", cfg.cutoutOnly);
            put(sb, "cutoutApps", cfg.cutoutApps);
            put(sb, "motion", cfg.motion);
            put(sb, "motionHoldMs", cfg.motionHoldMs);
            put(sb, "motionScale", cfg.motionScale);
            put(sb, "motionRangeDp", cfg.motionRangeDp);
            put(sb, "motionReturn", cfg.motionReturn);
            put(sb, "tintEnabled", cfg.tintEnabled);
            put(sb, "tintForce", cfg.tintForce);
            put(sb, "hyperos4", cfg.hyperos4);
            put(sb, "h3Compat", cfg.h3Compat);
            put(sb, "safeMode", cfg.safeMode);
            put(sb, "debug", cfg.debug);
            sb.append("<string name='exceptions'>")
                    .append(cfg.exceptions == null ? "" : cfg.exceptions.replace("&", "&amp;").replace("<", "&lt;"))
                    .append("</string>\n</map>\n");
            out = new FileOutputStream(f);
            out.write(sb.toString().getBytes("UTF-8"));
            out.flush();
            f.setReadable(true, false);
        } catch (Throwable ignored) {
        } finally {
            if (out != null) {
                try {
                    out.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static void put(StringBuilder sb, String key, boolean v) {
        sb.append("<boolean name='").append(key).append("' value='").append(v).append("' />\n");
    }

    private static void put(StringBuilder sb, String key, int v) {
        sb.append("<int name='").append(key).append("' value='").append(v).append("' />\n");
    }

    private static void put(StringBuilder sb, String key, String v) {
        sb.append("<string name='").append(key).append("'>")
                .append(v == null ? "" : v.replace("&", "&amp;").replace("<", "&lt;"))
                .append("</string>\n");
    }
}