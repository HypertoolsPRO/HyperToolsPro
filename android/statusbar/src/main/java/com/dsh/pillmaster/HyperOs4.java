package com.dsh.pillmaster;

import android.graphics.Rect;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * HyperOS 4（Android 17）适配层。
 *
 * 这一版系统界面把小白条改成了：
 *  - com.android.systemui.navigationbar.views.NavigationBarView（包名从 navigationbar 挪到 navigationbar.views）
 *  - com.android.systemui.navigationbar.gestural.NavigationHandle（还是普通 View，画法没变）
 *  - 新增 HomeHandleVisibilityController / HomeHandleControlService：
 *    桌面通过 Binder 请求隐藏时，直接把整个导航栏 Surface 的 alpha 设成 0，
 *    所以只改 View alpha 是压不住它的。
 *
 * 这里只做三件事：
 *  1) 记录真正的前台任务（ActivityManagerWrapper 是系统界面自己在用的取任务入口，
 *     比 ActivityManager.getRunningTasks 在 Android 17 上更可靠）；
 *  2) 当规则需要提示线时，跳过桌面的整层 Surface 隐藏请求，
 *     让小白条能一直留在桌面上。
 */
final class HyperOs4 {

    private static final String CTRL = "com.android.systemui.navigationbar.HomeHandleVisibilityController";
    private static final String BINDER = "com.android.systemui.navigationbar.HomeHandleControlService";
    private static final String AMW = "com.android.systemui.shared.system.ActivityManagerWrapper";

    private HyperOs4() {
    }

    static void install(ClassLoader cl) {
        hookTaskSource(cl);
        hookTopObserver(cl);
        hookSurfaceHide(cl);
    }

    /** MIUI 自己的前台 Activity 观察者：比 ActivityManager 稳，切换应用时第一时间知道。 */
    private static void hookTopObserver(ClassLoader cl) {
        try {
            Class<?> c = XposedHelpers.findClassIfExists(
                    "com.miui.systemui.functions.MiuiTopActivityObserver", cl);
            if (c == null) {
                return;
            }
            Xlog.i("hyper", "找到 MiuiTopActivityObserver");
            XposedBridge.hookAllMethods(c, "onTaskMovedToFront", new XC_MethodHook() {
                protected void afterHookedMethod(MethodHookParam p) {
                    readTask(p.args);
                }
            });
            XposedBridge.hookAllMethods(c, "updateTopActivity", new XC_MethodHook() {
                protected void afterHookedMethod(MethodHookParam p) {
                    readTask(p.args);
                }
            });
        } catch (Throwable t) {
            Xlog.d("hyper", "hookTopObserver 失败: " + t);
        }
    }

    /**
     * 唤醒时把导航栏 Surface 拉回可见。优先用系统自己的 applyShowTransaction()，
     * 它会把 scHidden 复位并把 SurfaceControl alpha 设为 1；失败再手动补一次。
     */
    static void onWake() {
        Object ctrl = null;
        try {
            ctrl = instance();
            if (ctrl != null) {
                java.lang.reflect.Method m = ctrl.getClass().getMethod(
                        "applyShowTransaction", android.view.SurfaceControl.Transaction.class);
                m.invoke(ctrl, new Object[]{null});
                Xlog.d("hyper", "已用 applyShowTransaction 恢复导航栏");
                return;
            }
        } catch (Throwable t) {
            Xlog.d("hyper", "applyShowTransaction 失败: " + t);
        }
        try {
            if (ctrl == null) {
                return;
            }
            Object sc = XposedHelpers.callMethod(ctrl, "getNavBarSurfaceControl");
            if (!(sc instanceof android.view.SurfaceControl)) {
                return;
            }
            android.view.SurfaceControl.Transaction t =
                    new android.view.SurfaceControl.Transaction();
            t.setAlpha((android.view.SurfaceControl) sc, 1f);
            t.apply();
            t.close();
        } catch (Throwable t) {
            Xlog.d("hyper", "恢复 Surface alpha 失败: " + t);
        }
    }

    private static Object instance() {
        try {
            if (ctrlInstance == null && !ctrlTried) {
                ctrlTried = true;
                Class<?> ctrl = XposedHelpers.findClassIfExists(CTRL, Core.loader);
                if (ctrl != null) {
                    ctrlInstance = XposedHelpers.getStaticObjectField(ctrl, "instance");
                }
            }
            return ctrlInstance;
        } catch (Throwable t) {
            return null;
        }
    }

    private static void readTask(Object[] args) {
        try {
            for (int i = 0; i < args.length; i++) {
                Object o = args[i];
                if (o == null || !o.getClass().getName().equals("android.app.ActivityManager$RunningTaskInfo")) {
                    continue;
                }
                android.content.ComponentName cn =
                        (android.content.ComponentName) XposedHelpers.getObjectField(o, "topActivity");
                if (cn != null) {
                    Core.onTopTask(cn.getPackageName(), cn.flattenToString());
                }
                return;
            }
        } catch (Throwable ignored) {
        }
    }

    private static Object ctrlInstance;
    private static boolean ctrlTried;

    /** MIUI 自己在锁屏 / 通知中心 / 全屏时把小白条藏起来，这时候要跟着藏，别硬顶。 */
    /** 自检用：这个进程里有没有 HyperOS 4 的新控制器。 */
    static boolean detected() {
        try {
            if (ctrlInstance != null) {
                return true;
            }
            return XposedHelpers.findClassIfExists(CTRL, Core.loader) != null;
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean active() {
        Cfg c = Core.cfg;
        return c != null && c.enabled && c.hyperos4;
    }

    /* ---------------- 前台任务：借系统界面自己的入口 ---------------- */

    private static void hookTaskSource(ClassLoader cl) {
        try {
            Class<?> w = XposedHelpers.findClassIfExists(AMW, cl);
            if (w == null) {
                return;
            }
            Xlog.i("hyper", "找到 ActivityManagerWrapper");
            try {
                XposedHelpers.findAndHookMethod(w, "getRunningTask", new Object[]{new XC_MethodHook() {
                    protected void afterHookedMethod(MethodHookParam p) {
                        try {
                            Object t = p.getResult();
                            if (t == null) {
                                return;
                            }
                            android.content.ComponentName cn =
                                    (android.content.ComponentName) XposedHelpers.getObjectField(t, "topActivity");
                            if (cn != null) {
                                Core.onTopTask(cn.getPackageName(), cn.flattenToString());
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                }});
            } catch (Throwable t) {
                Xlog.d("hyper", "hook getRunningTask 失败: " + t);
            }
            try {
                XposedHelpers.findAndHookMethod(w, "getRunningTasks", new Object[]{int.class, new XC_MethodHook() {
                    protected void afterHookedMethod(MethodHookParam p) {
                        try {
                            Object[] arr = (Object[]) p.getResult();
                            if (arr == null || arr.length == 0 || arr[0] == null) {
                                return;
                            }
                            android.content.ComponentName cn =
                                    (android.content.ComponentName) XposedHelpers.getObjectField(arr[0], "topActivity");
                            if (cn != null) {
                                Core.onTopTask(cn.getPackageName(), cn.flattenToString());
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                }});
            } catch (Throwable t) {
                Xlog.d("hyper", "hook getRunningTasks 失败: " + t);
            }
        } catch (Throwable t) {
            Xlog.d("hyper", "hookTaskSource 失败: " + t);
        }
    }

    /* ---------------- 桌面整层隐藏 ---------------- */

    private static void hookSurfaceHide(ClassLoader cl) {
        try {
            Class<?> r = XposedHelpers.findClassIfExists(BINDER + "$mBinder$1$hideHomeHandle$1", cl);
            if (r == null) {
                return;
            }
            XposedHelpers.findAndHookMethod(r, "getOrThrow", new Object[]{new XC_MethodHook() {
                protected void beforeHookedMethod(MethodHookParam p) {
                    try {
                        if (!active()) {
                            return;
                        }
                        // 模块自己控制可见性：不让 MIUI 把整层 Surface 设成 0，
                        // 否则 View 怎么改 alpha 都显示不出来。

                        Xlog.d("hyper", "跳过桌面整层隐藏");
                        Object bounds = null;
                        try {
                            Class<?> ctrl = XposedHelpers.findClassIfExists(CTRL, Core.loader);
                            if (ctrl != null) {
                                Object inst = XposedHelpers.getStaticObjectField(ctrl, "instance");
                                if (inst != null) {
                                    bounds = XposedHelpers.callMethod(inst, "getNavBarBounds");
                                }
                            }
                        } catch (Throwable ignored) {
                        }
                        try {
                            Object t = XposedHelpers.getObjectField(p.thisObject, "$t");
                            if (t instanceof android.view.SurfaceControl.Transaction) {
                                ((android.view.SurfaceControl.Transaction) t).close();
                            }
                        } catch (Throwable ignored) {
                        }
                        p.setResult(bounds != null ? bounds : new Rect());
                    } catch (Throwable ignored) {
                    }
                }
            }});
            Xlog.i("hyper", "已挂桌面整层隐藏拦截");
        } catch (Throwable t) {
            Xlog.d("hyper", "hookSurfaceHide 失败: " + t);
        }
    }
}
