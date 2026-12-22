package com.dsh.pillmaster;

import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam;
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam;
import io.github.libxposed.api.XposedModuleInterface.SystemServerStartingParam;

/** LSPosed 入口：系统框架、系统界面、设置与电话服务。 */
public final class HookInit extends XposedModule {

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

    private static volatile io.github.libxposed.api.XposedInterface INSTANCE;

    /** Updated by the merged entry before dispatch so legacy hooks do not duplicate modern ones. */
    private static volatile boolean islandMasterEnabled = true;

    public static void setIslandMasterEnabled(boolean enabled) {
        islandMasterEnabled = enabled;
    }

    static boolean isIslandMasterEnabled() {
        return islandMasterEnabled;
    }

    /** 由合并后的主入口调用：把主模块实例作为 Hook 框架绑定给兼容层。 */
    public static void bindFramework(io.github.libxposed.api.XposedInterface root) {
        INSTANCE = root;
        de.robv.android.xposed.XposedBridge.XP = root;
    }

    @Override
    public void onModuleLoaded(ModuleLoadedParam p) {
        bindFramework(this);
    }

    /** 把入口实例的框架绑定给桥接里新建的模块对象，避免 Framework not attached。 */
    public static void attachTo(Object module) {
        try {
            io.github.libxposed.api.XposedInterface root = INSTANCE;
            if (root == null || !(module instanceof io.github.libxposed.api.XposedInterfaceWrapper)) {
                return;
            }
            ((io.github.libxposed.api.XposedInterfaceWrapper) module)
                    .attachFramework(root, () -> { });
        } catch (Throwable t) {
            Xlog.e("init", "attachTo 失败", t);
        }
    }

    @Override
    public void onSystemServerStarting(SystemServerStartingParam p) {
        de.robv.android.xposed.XposedBridge.XP = this;
        dispatch("android", "system", p.getClassLoader());
    }

    @Override
    public void onPackageReady(PackageReadyParam p) {
        de.robv.android.xposed.XposedBridge.XP = this;
        dispatch(p.getPackageName(), currentProcess(), p.getClassLoader());
    }

    public static void dispatch(String pkg, String process, ClassLoader cl) {
        if (pkg == null) {
            return;
        }
        de.robv.android.xposed.callbacks.XC_LoadPackage.LoadPackageParam lp =
                new de.robv.android.xposed.callbacks.XC_LoadPackage.LoadPackageParam();
        lp.packageName = pkg;
        lp.processName = process;
        lp.classLoader = cl;
        try {
            Object at = Class.forName("android.app.ActivityThread")
                    .getMethod("currentActivityThread").invoke(null);
            Object ctx = Class.forName("android.app.ActivityThread")
                    .getMethod("getSystemContext").invoke(at);
            if (ctx instanceof android.content.Context) {
                lp.appInfo = ((android.content.Context) ctx).getPackageManager()
                        .getApplicationInfo(pkg, 0);
            }
        } catch (Throwable ignored) {
        }
        lp.isFirstApplication = true;
        Xlog.i("init", "加载进程 pkg=" + pkg + " process=" + process);
        if ("com.android.phone".equals(pkg)) {
            try {
                FiveGForce.install(cl);
            } catch (Throwable t) {
                Xlog.e("init", "5G 开关安装失败", t);
            }
            return;
        }
        if ("com.android.settings".equals(pkg)) {
            // 合并后统一使用 HyperTools 的系统设置入口，不再重复注入旧入口。
            return;
        }
        if ("android".equals(pkg) || "system".equals(pkg) || "system_server".equals(pkg)) {
            String proc = currentProcess();
            if (!"system".equals(proc) && !"android".equals(proc) && !"system_server".equals(proc)) {
                Xlog.i("init", "跳过非 system_server 进程 " + proc + " (pkg=" + pkg + ")");
                return;
            }
            try {
                CutoutFeatures.install(cl);
            } catch (Throwable t) {
                Xlog.e("init", "挖孔功能安装失败", t);
            }
            try {
                Freeform.install(cl);
            } catch (Throwable t) {
                Xlog.e("init", "小窗功能安装失败", t);
            }
            try {
                AutoRulesHook.install(cl);
            } catch (Throwable t) {
                Xlog.e("init", "自动沉浸规则安装失败", t);
            }
            return;
        }
        if (!"com.android.systemui".equals(pkg)) {
            return;
        }
        try {
            Core.attach(lp);
        } catch (Throwable t) {
            Xlog.e("init", "attach 异常 " + pkg, t);
        }
        try {
            FiveGSwitch.install(cl);
        } catch (Throwable t) {
            Xlog.e("init", "5G 面板安装失败", t);
        }
        try {
            HyperBarEngine.install(cl, HyperBarEngine.readSelectedStyle());
        } catch (Throwable t) {
            Xlog.e("init", "统一状态引擎接入异常", t);
        }
    }
}
