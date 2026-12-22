package com.dsh.pillmaster;

import java.lang.reflect.Method;
import java.util.ArrayList;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * 强制允许小窗：清空 MIUI 的小窗黑名单，并让系统认为所有应用都可调整大小 / 支持分屏。
 * 挂在 system_server（android 进程），改完重启手机生效。
 */
final class Freeform {

    private static final String[] LIST_FIELDS = {
            "FREEFORM_BLACK_LIST",
            "ABNORMAL_FREEFORM_BLACK_LIST",
            "START_FROM_FREEFORM_BLACK_LIST_ACTIVITY",
            "FOREGROUND_PIN_APP_BLACK_LIST"
    };

    private static final String[] LIST_METHODS = {
            "getFreeformBlackList",
            "getFreeformBlackListFromCloud",
            "getAbnormalFreeformBlackList",
            "getAbnormalFreeformBlackListFromCloud",
            "getStartFromFreeformBlackList",
            "getStartFromFreeformBlackListFromCloud",
            "getForegroundPinAppBlackList",
            "getForegroundPinAppBlackListFromCloud"
    };

    private Freeform() {
    }

    static final String FLAG_FILE = "/data/system/dsh_freeform";

    static void install(ClassLoader cl) {
        if (SafeMode.enabled()) {
            Xlog.i("safe", "Freeform 安全模式已开启，跳过安装");
            return;
        }

        Boolean wanted = readFlagFile();
        String src = "file";
        if (wanted == null) {
            src = "cfg";
            try {
                Cfg cfg = CfgLoader.load();
                wanted = Boolean.valueOf(cfg != null && cfg.freeformEnabled);
            } catch (Throwable t) {
                Xlog.e("freeform", "读取配置失败", t);
            }
        }
        Xlog.i("freeform", "开关状态=" + wanted + " 来源=" + src
                + " 进程=" + currentProcess());
        if (wanted != null && !wanted.booleanValue()) {
            Xlog.i("freeform", "未开启，跳过");
            return;
        }
        hookTrue(cl, "android.app.ActivityTaskManager", "supportsSplitScreen");
        hookTrue(cl, "com.android.server.wm.Task", "isResizeable");
        hookTrue(cl, "com.android.server.wm.Task", "isResizable");
        hookSettings(cl);
        hookMiuiAdapter(cl);
        hookTrue(cl, "android.util.MiuiMultiWindowUtils", "isForceResizeable");
        hookTrue(cl, "android.util.MiuiMultiWindowUtils", "supportFreeform");
        Breadcrumb.mark("小窗");
        Xlog.i("freeform", "强制允许小窗已安装");
    }

    private static String currentProcess() {
        try {
            java.io.BufferedReader r = new java.io.BufferedReader(
                    new java.io.FileReader("/proc/self/cmdline"));
            try {
                String line = r.readLine();
                return line == null ? "?" : line.replace('\u0000', ' ').trim();
            } finally {
                r.close();
            }
        } catch (Throwable t) {
            return "?";
        }
    }

    private static Boolean readFlagFile() {
        try {
            java.io.File f = new java.io.File(FLAG_FILE);
            if (!f.exists()) {
                return null;
            }
            java.io.BufferedReader r = new java.io.BufferedReader(new java.io.FileReader(f));
            try {
                String line = r.readLine();
                if (line == null) {
                    return null;
                }
                return Boolean.valueOf("1".equals(line.trim()));
            } finally {
                r.close();
            }
        } catch (Throwable t) {
            Xlog.e("freeform", "读取标记文件失败", t);
            return null;
        }
    }

    private static void hookTrue(ClassLoader cl, String className, String method) {
        try {
            Class<?> cls = XposedHelpers.findClassIfExists(className, cl);
            if (cls == null) {
                Xlog.e("freeform", "找不到 " + className, null);
                return;
            }
            int hooked = 0;
            Method[] methods = cls.getDeclaredMethods();
            for (int i = 0; i < methods.length; i++) {
                Method m = methods[i];
                if (!method.equals(m.getName()) || m.getReturnType() != boolean.class) {
                    continue;
                }
                XposedBridge.hookMethod(m, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        param.setResult(Boolean.TRUE);
                    }
                });
                hooked++;
            }
            Xlog.i("freeform", "hook " + className + "#" + method + " x" + hooked);
        } catch (Throwable t) {
            Xlog.e("freeform", "hook " + className + "#" + method + " 失败", t);
        }
    }

    private static void hookSettings(ClassLoader cl) {
        try {
            Class<?> atm = XposedHelpers.findClassIfExists(
                    "com.android.server.wm.ActivityTaskManagerService", cl);
            if (atm == null) {
                Xlog.e("freeform", "找不到 ActivityTaskManagerService", null);
            } else {
                XposedBridge.hookAllMethods(atm, "retrieveSettings", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        try {
                            XposedHelpers.setBooleanField(param.thisObject,
                                    "mDevEnableNonResizableMultiWindow", true);
                            Xlog.i("freeform", "已打开非可调应用多窗口开关");
                        } catch (Throwable t) {
                            Xlog.e("freeform", "写 mDevEnableNonResizableMultiWindow 失败", t);
                        }
                    }
                });
            }
            Class<?> observer = XposedHelpers.findClassIfExists(
                    "com.android.server.wm.WindowManagerService$SettingsObserver", cl);
            if (observer != null) {
                XposedBridge.hookAllMethods(observer, "updateDevEnableNonResizableMultiWindow",
                        new XC_MethodHook() {
                            @Override
                            protected void beforeHookedMethod(MethodHookParam param) {
                                param.setResult(Boolean.FALSE);
                            }
                        });
                Xlog.i("freeform", "已阻止系统重置多窗口开关");
            } else {
                Xlog.e("freeform", "找不到 WMS$SettingsObserver", null);
            }
        } catch (Throwable t) {
            Xlog.e("freeform", "hook 系统多窗口开关失败", t);
        }
    }

    private static void hookMiuiAdapter(ClassLoader cl) {
        try {
            Class<?> adapter = XposedHelpers.findClassIfExists(
                    "android.util.MiuiMultiWindowAdapter", cl);
            if (adapter == null) {
                Xlog.e("freeform", "找不到 MiuiMultiWindowAdapter", null);
                return;
            }
            for (int i = 0; i < LIST_FIELDS.length; i++) {
                try {
                    XposedHelpers.setStaticObjectField(adapter, LIST_FIELDS[i],
                            new ArrayList<String>());
                } catch (Throwable t) {
                    Xlog.e("freeform", "清空名单失败 " + LIST_FIELDS[i], t);
                }
            }
            for (int i = 0; i < LIST_METHODS.length; i++) {
                XposedBridge.hookAllMethods(adapter, LIST_METHODS[i], new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        param.setResult(new ArrayList<String>());
                    }
                });
            }
            Xlog.i("freeform", "小窗黑名单已清空");
        } catch (Throwable t) {
            Xlog.e("freeform", "hook MiuiMultiWindowAdapter 失败", t);
        }
    }
}
