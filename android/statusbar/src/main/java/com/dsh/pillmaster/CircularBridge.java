package com.dsh.pillmaster;

import android.content.pm.ApplicationInfo;

import io.github.libxposed.api.XposedModuleInterface;

/**
 * 把 Circular 3.2.0 的状态图标代码接进本模块。
 *
 * <p>Circular 原本是 libxposed 102 的独立模块（{@code ModuleMain : XposedModule}），
 * 现在整个模块走经典 XposedBridgeApi 82/93，所以由 {@link HookInit} 在 SystemUI 进程里
 * 手动创建它、手动走一次 {@code onPackageReady}，和 102 框架替我们做的时机一致。</p>
 */
final class CircularBridge {

    private static volatile boolean installed;
    private static volatile com.cyzah.circular.hook.runtime.ModuleMain moduleRef;

    private CircularBridge() {
    }

    static void install(ClassLoader loader, ApplicationInfo info) {
        if (installed) {
            return;
        }
        installed = true;
        try {
            com.cyzah.circular.hook.runtime.ModuleMain module =
                    new com.cyzah.circular.hook.runtime.ModuleMain();
            HookInit.attachTo(module);
            module.onPackageReady(new Param(loader, info));
            moduleRef = module;
            HookStatus.report("三合一图标", true);
            Xlog.i("icons", "Circular 状态图标已接入 SystemUI");
        } catch (Throwable t) {
            HookStatus.report("三合一图标", false);
            Xlog.e("icons", "Circular 状态图标接入失败", t);
        }
    }

    /** 演示：在系统界面里重播一次接通充电的充能动画。 */
    static void playChargeDemo() {
        com.cyzah.circular.hook.runtime.ModuleMain module = moduleRef;
        if (module == null) {
            Xlog.i("icons", "演示失败：Circular 还没接入");
            return;
        }
        try {
            module.startChargeShowcase(android.os.SystemClock.uptimeMillis());
            module.requestBatteryRedraw();
            Xlog.i("icons", "充能演示已触发");
        } catch (Throwable t) {
            Xlog.e("icons", "充能演示失败", t);
        }
    }

    private static final class Param implements XposedModuleInterface.PackageReadyParam {

        private final ClassLoader loader;
        private final ApplicationInfo info;

        Param(ClassLoader loader, ApplicationInfo info) {
            this.loader = loader;
            this.info = info;
        }

        @Override
        public String getPackageName() {
            return "com.android.systemui";
        }

        @Override
        public ClassLoader getClassLoader() {
            return loader;
        }

        @Override
        public ClassLoader getDefaultClassLoader() {
            return loader;
        }

        @Override
        public android.app.AppComponentFactory getAppComponentFactory() {
            return null;
        }

        @Override
        public ApplicationInfo getApplicationInfo() {
            return info;
        }

        @Override
        public boolean isFirstPackage() {
            return true;
        }
    }
}
