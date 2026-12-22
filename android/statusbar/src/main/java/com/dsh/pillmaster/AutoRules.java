package com.dsh.pillmaster;

import android.content.Context;

import org.json.JSONObject;

/** 自动沉浸规则的开关与样式 → NBI 字段映射。 */
public final class AutoRules {

    public static final String PREF_ON = "auto_rules_on";
    public static final String ON = "/data/system/dsh_auto_on";

    private AutoRules() {
    }

    public static boolean enabled(Context c) {
        return PrefStore.sp(c).getBoolean(PREF_ON, false);
    }

    public static void setEnabled(Context c, boolean v) {
        PrefStore.sp(c).edit().putBoolean(PREF_ON, v).apply();
        final boolean on = v;
        Bg.run(() -> Sh.run("echo " + (on ? "1" : "0") + " > " + ON + "; chmod 644 " + ON));
    }

    public static void applyStyle(JSONObject dst, String style, String color, int navColorDisabled) {
        applyStyle(dst, style, color, navColorDisabled, 1, 1);
    }

    public static void applyStyle(JSONObject dst, String style, String color, int navColorDisabled,
                                  int dialogMode, int popupMode) {
        try {
            int mode = 1;
            String col = null;
            int sf = 0;
            if ("disabled".equals(style)) {
                mode = 0;
            } else if ("floating".equals(style)) {
                mode = 2;
            } else if ("sf".equals(style)) {
                mode = 1;
                sf = 1;
            } else if ("view".equals(style)) {
                mode = 1;
                col = "1";
            } else if ("color".equals(style)) {
                mode = 1;
                col = normalizeColor(color);
            }
            dst.put("mode", mode);
            if (col == null) {
                dst.put("color", JSONObject.NULL);
            } else if ("1".equals(col)) {
                dst.put("color", 1);
            } else {
                dst.put("color", parseColor(col));
            }
            if (sf == 1) {
                dst.put("sf_sampling_mode", 1);
            }
            dst.put("dialogMode", dialogMode);
            dst.put("popupMode", popupMode);
            dst.put("appNavColorDisabled", navColorDisabled);
        } catch (Throwable ignored) {
        }
    }

    private static String normalizeColor(String v) {
        if (v == null) {
            return "#FFFFFFFF";
        }
        v = v.trim().toUpperCase();
        if (v.matches("#?[0-9A-F]{6}")) {
            return "#" + v.replace("#", "") + "FF";
        }
        if (!v.matches("#[0-9A-F]{8}")) {
            return "#FFFFFFFF";
        }
        return v;
    }

    private static int parseColor(String v) {
        try {
            if (v.startsWith("#") && v.length() == 9) {
                long a = Long.parseLong(v.substring(1, 3), 16);
                long r = Long.parseLong(v.substring(3, 5), 16);
                long g = Long.parseLong(v.substring(5, 7), 16);
                long b = Long.parseLong(v.substring(7, 9), 16);
                return (int) ((a << 24) | (r << 16) | (g << 8) | b);
            }
            return (int) Long.parseLong(v.replace("#", ""), 16);
        } catch (Throwable t) {
            return 0xFFFFFFFF;
        }
    }
}
