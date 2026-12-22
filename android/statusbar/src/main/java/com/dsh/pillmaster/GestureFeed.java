package com.dsh.pillmaster;

import android.os.SystemClock;
import android.view.MotionEvent;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** 只观察触摸，不消费事件；拿到底部手势区的 DOWN/MOVE/UP 交给 Core。 */
final class GestureFeed {

    private static long lastSig;

    private GestureFeed() {
    }

    static void install(ClassLoader cl) {
        hookDispatch("com.android.systemui.navigationbar.views.NavigationBarFrame", cl);
        hookMiuiReceiver(cl);
        hookInputReceiverBase(cl);
        hookInputMonitorReceiver(cl);
        hookListener("com.android.systemui.navigationbar.gestural.DisplayBackGestureHandlerImpl$inputEventReceiver$1", cl);
        hookTouchView("com.android.systemui.navigationbar.views.NavigationBarView", cl);
        hookTouchView("com.android.systemui.navigationbar.gestural.NavigationHandle", cl);
        Xlog.i("gesture", "触摸监听已安装");
    }

    private static void hookDispatch(String clsName, ClassLoader cl) {
        try {
            Class<?> c = XposedHelpers.findClassIfExists(clsName, cl);
            if (c == null) {
                return;
            }
            XposedHelpers.findAndHookMethod(c, "dispatchTouchEvent", new Object[]{MotionEvent.class, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (param.args.length > 0 && param.args[0] instanceof MotionEvent) {
                        feed((MotionEvent) param.args[0]);
                    }
                }
            }});
            Xlog.i("gesture", "触摸已挂 " + clsName);
        } catch (Throwable t) {
            Xlog.d("gesture", "挂 " + clsName + " 失败: " + t);
        }
    }

    /** MIUI MultiTaskSwitch 的输入流，HyperNavBar 的首选来源。 */
    private static void hookMiuiReceiver(ClassLoader cl) {
        String clsName = "com.android.wm.shell.multitasking.miuimultiwinswitch.miuiwindowdecor.MulWinSwitchEventController$EventReceiver";
        hookInputMethod(clsName, cl, "onInputEvent");
    }

    private static void hookInputReceiverBase(ClassLoader cl) {
        try {
            Class<?> c = XposedHelpers.findClassIfExists("android.view.InputEventReceiver", cl);
            if (c == null) {
                return;
            }
            XposedBridge.hookAllMethods(c, "dispatchInputEvent", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    for (int i = 0; i < param.args.length; i++) {
                        if (param.args[i] instanceof MotionEvent) {
                            feed((MotionEvent) param.args[i]);
                            return;
                        }
                    }
                }
            });
            Xlog.i("gesture", "InputEventReceiver 已挂");
        } catch (Throwable t) {
            Xlog.d("gesture", "挂 InputEventReceiver 失败: " + t);
        }
    }

    private static void hookInputMonitorReceiver(ClassLoader cl) {
        try {
            Class<?> c = XposedHelpers.findClassIfExists(
                    "com.android.systemui.shared.system.InputMonitorCompat", cl);
            if (c == null) {
                return;
            }
            XposedBridge.hookAllMethods(c, "getInputReceiver", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        Object receiver = param.getResult();
                        if (receiver == null) {
                            return;
                        }
                        Object inner = XposedHelpers.getObjectField(receiver, "mReceiver");
                        if (inner != null) {
                            hookInputMethod(inner.getClass().getName(), inner.getClass().getClassLoader(), "onInputEvent");
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable t) {
            Xlog.d("gesture", "挂 InputMonitor 失败: " + t);
        }
    }

    private static void hookListener(String clsName, ClassLoader cl) {
        hookInputMethod(clsName, cl, "onInputEvent");
    }

    private static void hookInputMethod(String clsName, ClassLoader cl, String method) {
        try {
            Class<?> c = XposedHelpers.findClassIfExists(clsName, cl);
            if (c == null) {
                return;
            }
            XposedBridge.hookAllMethods(c, method, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    for (int i = 0; i < param.args.length; i++) {
                        if (param.args[i] instanceof MotionEvent) {
                            feed((MotionEvent) param.args[i]);
                            return;
                        }
                    }
                }
            });
            Xlog.i("gesture", "监听已挂 " + clsName);
        } catch (Throwable t) {
            Xlog.d("gesture", "挂 " + clsName + " 失败: " + t);
        }
    }

    private static void hookTouchView(String clsName, ClassLoader cl) {
        try {
            Class<?> c = XposedHelpers.findClassIfExists(clsName, cl);
            if (c == null) {
                return;
            }
            String[] methods = {"onTouchEvent", "onInterceptTouchEvent"};
            for (int i = 0; i < methods.length; i++) {
                try {
                    XposedHelpers.findAndHookMethod(c, methods[i], new Object[]{MotionEvent.class, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (param.args.length > 0 && param.args[0] instanceof MotionEvent) {
                                feed((MotionEvent) param.args[0]);
                            }
                        }
                    }});
                } catch (Throwable ignored) {
                }
            }
            Xlog.i("gesture", "触摸已挂 " + clsName);
        } catch (Throwable t) {
            Xlog.d("gesture", "挂 " + clsName + " 失败: " + t);
        }
    }

    static void feed(MotionEvent e) {
        if (e == null) {
            return;
        }
        long lag = SystemClock.uptimeMillis() - e.getEventTime();
        if (lag > 700L || lag < -1000L) {
            return;
        }
        int action = e.getActionMasked();
        if (action != MotionEvent.ACTION_DOWN && action != MotionEvent.ACTION_MOVE
                && action != MotionEvent.ACTION_UP && action != MotionEvent.ACTION_CANCEL) {
            return;
        }
        float x = e.getRawX();
        float y = e.getRawY();
        long sig = (((e.getEventTime() * 1000003L) ^ (action * 1000003L)) ^ (long) (x * 7f)) ^ ((long) (y * 7f) << 20);
        if (sig == lastSig) {
            return;
        }
        lastSig = sig;

        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
            StatusBarAutoHide.onHandleTouch(x, y);
            StatusBarAutoHide.onAnyTouch();
        }
        if (action == MotionEvent.ACTION_DOWN) {
            Core.onTouchDown(x, y);
        } else if (action == MotionEvent.ACTION_MOVE) {
            Core.onTouchMove(x, y);
        } else {
            Core.onTouchUp();
        }
    }
}
