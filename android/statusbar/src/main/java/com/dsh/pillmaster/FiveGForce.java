package com.dsh.pillmaster;

import java.lang.reflect.Method;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * 让 MIUI 在「移动网络」面板里显示 5G 开关。
 * MIUI 用 FiveGUtils 里的一个布尔方法决定是否显示；这里把所有像
 * “isFiveGNetworkForceVisible(Visable)” 的布尔方法都强制成 true。
 */
final class FiveGForce {

    private FiveGForce() {
    }

    static void install(ClassLoader cl) {
        try {
            Class<?> cls = XposedHelpers.findClassIfExists("com.android.phone.utils.FiveGUtils", cl);
            if (cls == null) {
                Xlog.e("5g", "找不到 com.android.phone.utils.FiveGUtils", null);
                return;
            }
            int hooked = 0;
            Method[] methods = cls.getDeclaredMethods();
            for (int i = 0; i < methods.length; i++) {
                Method m = methods[i];
                String name = m.getName();
                if (m.getReturnType() != boolean.class || name == null) {
                    continue;
                }
                String lower = name.toLowerCase();
                boolean looksLikeFlag = lower.contains("fiveg")
                        && (lower.contains("visible") || lower.contains("visable")
                        || lower.contains("force") || lower.contains("enable"));
                if (!looksLikeFlag) {
                    continue;
                }
                try {
                    m.setAccessible(true);
                    XposedBridge.hookMethod(m, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (fiveGEnabled()) {
                                param.setResult(Boolean.TRUE);
                            }
                        }
                    });
                    hooked++;
                    Xlog.boot("5g", "已 hook " + name);
                } catch (Throwable t) {
                    Xlog.e("5g", "hook " + name + " 失败", t);
                }
            }
            if (hooked == 0) {
                Xlog.e("5g", "FiveGUtils 里没有找到可 hook 的 5G 显示开关", null);
            } else {
                Xlog.boot("5g", "5G 面板开关已强制显示，共 " + hooked + " 处");
            listen();
            }
        } catch (Throwable t) {
            Xlog.e("5g", "5G 面板 hook 失败", t);
        }
    }

    /** 电话进程里接收切换请求，真正调用 MIUI 的 5G 开关。 */
    private static void listen() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object app = at.getMethod("currentApplication").invoke(null);
            if (!(app instanceof android.content.Context)) {
                // hook 太早，Application 还没建好，等一会儿再注册
                final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
                h.postDelayed(new Runnable() {
                    public void run() {
                        listen();
                    }
                }, 1500L);
                Xlog.i("5g", "电话进程 Context 未就绪，稍后重试");
                return;
            }
            final android.content.Context ctx = (android.content.Context) app;
            android.content.BroadcastReceiver rx = new android.content.BroadcastReceiver() {
                @Override
                public void onReceive(android.content.Context c, android.content.Intent intent) {
                    if (intent == null) {
                        return;
                    }
                    if (PrefStore.ACTION_CONFIG.equals(intent.getAction())) {
                        onConfig(intent);
                        return;
                    }
                    boolean on = intent.getBooleanExtra("on", true);
                    set(on);
                }
            };
            android.content.IntentFilter filter = new android.content.IntentFilter(PrefStore.ACTION_5G_SET);
            filter.addAction(PrefStore.ACTION_CONFIG);
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                ctx.registerReceiver(rx, filter, android.content.Context.RECEIVER_EXPORTED);
            } else {
                ctx.registerReceiver(rx, filter);
            }
            Xlog.boot("5g", "电话进程 5G 切换通道就绪（含配置广播）");
        } catch (Throwable t) {
            Xlog.e("5g", "注册 5G 切换通道失败", t);
        }
    }

    /** 电话进程缓存的开关值；null = 还没读到，读一次配置文件。 */
    private static volatile Boolean fiveG;

    private static boolean fiveGEnabled() {
        Boolean cached = fiveG;
        if (cached != null) {
            return cached;
        }
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object app = at.getMethod("currentApplication").invoke(null);
            if (app instanceof android.content.Context) {
                fiveG = CfgLoader.load((android.content.Context) app).fiveGEnabled;
                Xlog.boot("5g", "电话进程读配置 fiveGEnabled=" + fiveG);
                return fiveG;
            }
        } catch (Throwable t) {
            Xlog.e("5g", "读配置失败，按开启处理", t);
        }
        // 读不到配置时保持和 Hyper5GSwitch 一致：模块在作用域里就让开关显示，
        // 后续收到的配置广播会把它纠正回用户设置。
        fiveG = Boolean.TRUE;
        return true;
    }

    /** 设置页保存配置时会发 ACTION_CONFIG，电话进程靠它实时更新。 */
    private static void onConfig(android.content.Intent intent) {
        if (intent == null) {
            return;
        }
        boolean on = intent.getBooleanExtra("fiveGEnabled", fiveG == null || fiveG);
        if (fiveG == null || fiveG != on) {
            fiveG = on;
            Xlog.boot("5g", "收到配置广播 fiveGEnabled=" + on);
        }
    }

    private static void set(boolean on) {
        try {
            Class<?> cls = Class.forName("miui.telephony.TelephonyManager");
            Object tm = cls.getMethod("getDefault").invoke(null);
            tm.getClass().getMethod("setUserFiveGEnabled", boolean.class).invoke(tm, on);
            Xlog.i("5g", "电话进程已切换 5G -> " + on);
        } catch (Throwable t) {
            Xlog.e("5g", "电话进程切换 5G 失败", t);
        }
    }
}
