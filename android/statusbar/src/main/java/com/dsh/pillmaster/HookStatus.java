package com.dsh.pillmaster;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;

/** 「运行状态」：读 SystemUI 进程上报的 Hook 挂载结果。 */
final class HookStatus {

    private HookStatus() {
    }

    /** 给非 SuperIslandModule 的 Hook（如三合一）上报状态。 */
    static void report(String name, boolean ok) {
        try {
            android.content.Context c =
                    (android.content.Context) de.robv.android.xposed.XposedHelpers
                            .callStaticMethod(Class.forName("android.app.ActivityThread"),
                                    "currentApplication");
            if (c == null) return;
            c.getSharedPreferences("hook_status", android.content.Context.MODE_PRIVATE)
                    .edit().putString(name, (ok ? "1" : "0") + "|"
                            + System.currentTimeMillis()).apply();
        } catch (Throwable ignored) {
        }
    }

    static void show(Activity a) {
        SharedPreferences p = a.getSharedPreferences("hook_status", Activity.MODE_PRIVATE);
        String[] names = {"通知入口", "焦点通知", "状态栏图标", "横幅抑制", "充电岛",
                "Toast", "人脸", "按钮代理", "低电量"};
        StringBuilder sb = new StringBuilder();
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat(
                "MM-dd HH:mm:ss", java.util.Locale.US);
        for (String name : names) {
            String v = p.getString(name, null);
            sb.append(name).append("：");
            if (v == null) {
                sb.append("未上报");
            } else {
                String[] parts = v.split("\\|", 2);
                boolean ok = "1".equals(parts[0]);
                sb.append(ok ? "已挂载" : "失败");
                if (parts.length > 1) {
                    try {
                        sb.append("  ").append(f.format(new java.util.Date(
                                Long.parseLong(parts[1]))));
                    } catch (Throwable ignored) {
                    }
                }
            }
            sb.append("\n");
        }
        new AlertDialog.Builder(a)
                .setTitle("Hook 运行状态")
                .setMessage(sb.toString().trim())
                .setPositiveButton("知道了", null)
                .show();
    }
}
