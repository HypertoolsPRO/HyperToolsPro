package com.dsh.pillmaster;

import android.view.View;
import android.view.ViewGroup;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** 找出系统界面里的小白条视图，并安装绘制拦截。 */
final class Scanner {

    private static final String[] BAR_CLASSES = {
            "com.android.systemui.navigationbar.views.NavigationBarView",
            "com.android.systemui.navigationbar.views.MiuiNavigationBarImpl",
            "com.android.systemui.navigationbar.NavigationBarView",
            "com.android.systemui.statusbar.phone.NavigationBarView",
            "com.android.systemui.navigationbar.gestural.GestureHintView"
    };

    private Scanner() {
    }

    static void install(ClassLoader cl) {
        try {
            XposedBridge.hookAllMethods(View.class, "onAttachedToWindow", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        final View v = (View) param.thisObject;
                        if (v == null) return;
                        // Reuse this single generic view hook for status-bar auto-hide too.
                        StatusBarAutoHide.onViewAttached(v);
                        String name = v.getClass().getName();
                        if (!name.contains("NavStubView")
                                && !name.contains("MiuiDecorationBottomView")
                                && !name.contains("HomeHandle")
                                && !name.contains("GestureHint")
                                && !name.contains("GestureHandle")
                                && !name.contains("NavigationHandle")
                                && !name.contains("PillView")
                                && !name.contains("NavHandle")
                                && !name.contains("NavigationBarView")) {
                            return;
                        }
                        if (Core.app == null) {
                            try {
                                Core.boot(v.getContext().getApplicationContext());
                            } catch (Throwable t) {
                                Xlog.e("scan", "兜底 boot 失败", t);
                            }
                        }
                        int kind = classify(name);
                        if (kind != 0) {
                            Core.hub.register(v, kind);
                        } else if (name.contains("NavigationBarView")) {
                            scanChildren(v, 0);
                            Core.main.postDelayed(new Runnable() {
                                @Override
                                public void run() {
                                    try {
                                        scanChildren(v, 0);
                                    } catch (Throwable ignored) {
                                    }
                                }
                            }, 400L);
                        }
                    } catch (Throwable t) {
                        Xlog.e("scan", "onAttachedToWindow", t);
                    }
                }
            });
            XposedBridge.hookAllMethods(View.class, "onDetachedFromWindow", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        View v = (View) param.thisObject;
                        if (v == null) return;
                        String n = v.getClass().getName();
                        if (!n.contains("NavStubView") && !n.contains("MiuiDecorationBottomView")
                                && !n.contains("HomeHandle") && !n.contains("GestureHint")
                                && !n.contains("GestureHandle") && !n.contains("NavigationHandle")
                                && !n.contains("PillView") && !n.contains("NavHandle")) {
                            return;
                        }
                        if (classify(n) == 0) {
                            return;
                        }
                        Core.hub.unregister(v);
                    } catch (Throwable ignored) {
                    }
                }
            });
            Xlog.i("scan", "视图扫描已安装 (" + Core.selfPkg + ")");
        } catch (Throwable t) {
            Xlog.e("scan", "install", t);
        }

        HandleRenderer.install(cl);
        NetSpeedHook.install(cl);
        for (int i = 0; i < BAR_CLASSES.length; i++) {
            hookClassAttach(BAR_CLASSES[i], cl);
        }
    }

    private static void hookClassAttach(final String clsName, ClassLoader cl) {
        try {
            Class<?> c = XposedHelpers.findClassIfExists(clsName, cl);
            if (c == null) {
                return;
            }
            XposedBridge.hookAllMethods(c, "onAttachedToWindow", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        View view = (View) param.thisObject;
                        if (view instanceof ViewGroup) {
                            scanChildren(view, 0);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    static void scanChildren(View v, int depth) {
        if (depth > 12 || !(v instanceof ViewGroup)) {
            return;
        }
        ViewGroup group = (ViewGroup) v;
        int n = group.getChildCount();
        for (int i = 0; i < n; i++) {
            View child = group.getChildAt(i);
            if (child == null) {
                continue;
            }
            int kind = classify(child.getClass().getName());
            if (kind != 0) {
                Core.hub.register(child, kind);
            }
            scanChildren(child, depth + 1);
        }
    }

    static int classify(String cls) {
        if (cls == null) {
            return 0;
        }
        if (cls.contains("NavStubView")) {
            return PillHub.KIND_LAUNCHER;
        }
        if (cls.contains("MiuiDecorationBottomView")
                || cls.contains("HomeHandle")
                || cls.contains("GestureHint")
                || cls.contains("GestureHandle")
                || cls.contains("NavigationHandle")
                || cls.contains("PillView")
                || cls.contains("NavHandle")) {
            return PillHub.KIND_SYSTEMUI;
        }
        return 0;
    }
}
