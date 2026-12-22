package com.dsh.pillmaster;

import android.app.ActivityManager;
import android.content.Context;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.util.List;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/** 注入进程里的总控：配置、前台、绘制策略、触摸、取色。 */
public final class Core {

    static final PillHub hub = new PillHub();
    static final GesturePolicy policy = new GesturePolicy();
    static final GestureMotion motion = new GestureMotion();

    static volatile Cfg cfg = Cfg.defaults();
    static volatile String topPkg;
    static volatile String topAct;
    static String selfPkg = "";
    static ClassLoader loader;
    static Context app;
    static Handler main;
    static long lastTickAt;

    private static boolean booted;
    private static boolean started;
    private static boolean restored;
    private static boolean lastHidden;
    private static boolean touchActive;
    private static int tintColor = 0xFFEDEDED;
    static long lastHookTaskAt;
    private static long lastPollAt;

    private Core() {
    }

    /**
     * Entry point for the modern notification hook when the Dynamic Island master is enabled.
     * Legacy auto-hide must not install its own notification listener in that mode; the modern
     * hook owns that target and calls back here once per posted notification.
     */
    public static void onNotificationPosted(Object sbn) {
        try {
            StatusBarAutoHide.onNotification(sbn);
        } catch (Throwable ignored) {
        }
    }

    /* ---------------------------- 入口 ---------------------------- */

    static void attach(XC_LoadPackage.LoadPackageParam lp) {
        selfPkg = lp.packageName;
        loader = lp.classLoader;
        try {
            Class<?> appCls = XposedHelpers.findClassIfExists("android.app.Application", lp.classLoader);
            if (appCls == null) {
                appCls = android.app.Application.class;
            }
            XposedBridge.hookAllMethods(appCls, "attach", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        for (int i = 0; i < param.args.length; i++) {
                            if (param.args[i] instanceof Context) {
                                boot((Context) param.args[i]);
                                return;
                            }
                        }
                    } catch (Throwable t) {
                        Xlog.e("core", "boot 失败", t);
                    }
                }
            });
        } catch (Throwable t) {
            Xlog.e("core", "Application.attach hook 失败", t);
        }
    }

    static synchronized void boot(Context context) {
        if (booted) {
            return;
        }
        booted = true;
        app = context;
        main = new Handler(Looper.getMainLooper());
        cfg = CfgLoader.load(context);
        Xlog.setVerbose(cfg.debug);
        Xlog.boot("core", "启动 " + selfPkg + " debug=" + cfg.debug);

        applyPolicy(SystemClock.uptimeMillis());
        policy.reveal(SystemClock.uptimeMillis());

        if ("com.android.systemui".equals(selfPkg)) {
            try {
                PrefStore.push(context, cfg);
                Xlog.i("core", "配置已转发给其它进程");
            } catch (Throwable t) {
                Xlog.e("core", "转发配置失败", t);
            }
        }
        try {
            Bridge.register(context);
        } catch (Throwable t) {
            Xlog.e("core", "注册配置通道失败", t);
        }
        try {
            Scanner.install(loader);
        } catch (Throwable t) {
            Xlog.e("core", "Scanner 安装失败", t);
        }
        if ("com.android.systemui".equals(selfPkg)) {
            try {
                StatusBarAutoHide.install(loader);
            } catch (Throwable t) {
                Xlog.e("core", "状态栏自动隐藏安装失败", t);
            }
        }
        try {
            GestureFeed.install(loader);
        } catch (Throwable t) {
            Xlog.e("core", "GestureFeed 安装失败", t);
        }
        if ("com.android.systemui".equals(selfPkg)) {
            try {
                HyperOs4.install(loader);
            } catch (Throwable t) {
                Xlog.e("core", "HyperOS4 适配安装失败", t);
            }
            HyperOs4.onWake();
        }
        start();
        scheduleReloads();
    }

    /** 开机时 App 的私有配置可能还没解锁/还没就绪，隔一段时间再读一次并应用。 */
    static void scheduleReloads() {
        final Runnable reload = new Runnable() {
            @Override
            public void run() {
                try {
                    Cfg c = CfgLoader.load(app);
                    if (c != null && differs(c, cfg)) {
                        Xlog.i("core", "延迟重读配置生效");
                        applyCfg(c);
                    }
                } catch (Throwable t) {
                    Xlog.e("core", "延迟重读配置失败", t);
                }
            }
        };
        long[] delays = {4000L, 10000L, 20000L, 45000L, 90000L};
        for (int i = 0; i < delays.length; i++) {
            main.postDelayed(reload, delays[i]);
        }
    }

    private static boolean differs(Cfg a, Cfg b) {
        if (a == null || b == null) {
            return false;
        }
        return a.enabled != b.enabled
                || a.showMode != b.showMode || a.alpha != b.alpha
                || a.pillColor != b.pillColor || a.pillCustomColor != b.pillCustomColor
                || a.lenScale != b.lenScale || a.thickScale != b.thickScale
                || a.handleHeightDp != b.handleHeightDp || a.pillSegments != b.pillSegments
                || a.statusBarHideDelaySec != b.statusBarHideDelaySec
                || a.statusBarShowOnHandle != b.statusBarShowOnHandle
                || a.statusBarShowOnNotify != b.statusBarShowOnNotify
                || a.statusBarKeepOnMedia != b.statusBarKeepOnMedia
                || a.statusBarHideGlobal != b.statusBarHideGlobal
                || a.segMiddle != b.segMiddle || a.segGapDp != b.segGapDp
                || a.handleOffsetDp != b.handleOffsetDp
                || a.liftHeightDp != b.liftHeightDp
                || a.touchReveal != b.touchReveal
                || a.autoHideOnActivity != b.autoHideOnActivity
                || a.autoHideMs != b.autoHideMs || a.wakeZoneDp != b.wakeZoneDp
                || a.netStyle != b.netStyle || a.netFontSize != b.netFontSize
                || a.netWeightPct != b.netWeightPct || a.netFixedWidth != b.netFixedWidth
                || a.netAlign != b.netAlign || a.hideCutout != b.hideCutout
                || a.cutoutOnly != b.cutoutOnly
                || !String.valueOf(a.cutoutApps).equals(String.valueOf(b.cutoutApps))
                || a.fiveGEnabled != b.fiveGEnabled || a.freeformEnabled != b.freeformEnabled;
    }

    /** 解锁后立刻重读一次配置（开机时可能读不到 App 的私有配置）。 */
    static void reloadNow() {
        try {
            Cfg c = CfgLoader.load(app);
            if (c != null && differs(c, cfg)) {
                Xlog.i("core", "解锁后重读配置生效");
                applyCfg(c);
            }
        } catch (Throwable t) {
            Xlog.e("core", "解锁后重读失败", t);
        }
    }

    static synchronized void start() {
        if (started) {
            return;
        }
        started = true;
        lastTickAt = 0L;
        main.postDelayed(new Runnable() {
            @Override
            public void run() {
                long delay;
                try {
                    delay = tick();
                } catch (Throwable t) {
                    Xlog.e("core", "tick 异常", t);
                    delay = 200L;
                }
                if (started) {
                    main.postDelayed(this, delay);
                }
            }
        }, 120L);
    }

    static void applyCfg(Cfg c) {
        if (c == null) {
            return;
        }
        cfg = c;
        Xlog.setVerbose(c.debug);
        applyPolicy(SystemClock.uptimeMillis());
        if ("com.android.systemui".equals(selfPkg)) {
            HyperOs4.onWake();
        }
        HandleRenderer.invalidateAll();
        if ("com.android.systemui".equals(selfPkg)) {
            FiveGSwitch.setEnabled(c.fiveGEnabled);
            NetSpeedHook.reapply();
        }
        hub.invalidateAll();
        Xlog.i("core", "配置已更新 mode=" + c.showMode + " alpha=" + c.alpha
                + " touch=" + c.touchReveal + " motion=" + c.motion);
    }

    private static void applyPolicy(long now) {
        Cfg c = cfg;
        policy.configure(c.showMode, c.autoHideOnActivity, c.touchReveal, c.autoHideMs, now);
        motion.configure(c.motionHoldMs, c.motionScale, c.motionReturn);
        if (!c.motion || c.showMode != Cfg.SHOW_AUTO) {
            motion.reset();
        }
        if (!c.touchReveal || c.showMode != Cfg.SHOW_AUTO) {
            policy.clearTouchReveal();
            policy.clearSwipeReveal();
            touchActive = false;
        }
    }

    static float dp(float v) {
        Context c = app;
        return v * (c == null ? 3.0f : c.getResources().getDisplayMetrics().density);
    }

    static boolean ownsDraw() {
        Cfg c = cfg;
        return c != null && c.enabled && c.shouldTouch(topPkg);
    }

    /* ---------------------------- 主循环 ---------------------------- */

    private static long tick() {
        long now = SystemClock.uptimeMillis();
        long dt = lastTickAt == 0L ? 16L : Math.min(80L, now - lastTickAt);
        lastTickAt = now;

        pollTopIfStale(now);
        if ("com.android.systemui".equals(selfPkg)) {
            StatusBarAutoHide.apply();
        }

        Cfg c = cfg;
        if (!(c.enabled && c.shouldTouch(topPkg))) {
            if (!restored) {
                restored = true;
                hub.restoreAll();
            }
            return 300L;
        }
        restored = false;

        hub.step(dt, computeTint(c), c);

        boolean hidden = policy.hidden(now);
        if (hidden != lastHidden) {
            lastHidden = hidden;
            HandleRenderer.invalidateAll();
        }
        return 200L;
    }

    private static int computeTint(Cfg c) {
        if (c.pillColor == Cfg.PILL_CUSTOM) {
            tintColor = c.pillCustomColor | 0xFF000000;
        } else {
            // 官方自动反色：不覆盖 NavigationHandle 自己的 paint
            tintColor = 0;
        }
        return tintColor;
    }

    /** 原版 1.22 的前台轮询兜底。 */
    private static void pollTopIfStale(long now) {
        if (now - lastHookTaskAt < 2500L || now - lastPollAt < 1200L) {
            return;
        }
        lastPollAt = now;
        try {
            ActivityManager am = (ActivityManager) app.getSystemService(Context.ACTIVITY_SERVICE);
            if (am == null) {
                return;
            }
            List<ActivityManager.RunningTaskInfo> tasks = am.getRunningTasks(1);
            if (tasks == null || tasks.isEmpty() || tasks.get(0) == null
                    || tasks.get(0).topActivity == null) {
                return;
            }
            onTopTask(tasks.get(0).topActivity.getPackageName(),
                    tasks.get(0).topActivity.flattenToString());
        } catch (Throwable ignored) {
        }
    }

    /** 系统界面自己的前台观察者 / AMWrapper 都会走到这里。 */
    static void onTopTask(String pkg, String act) {
        if (pkg == null || pkg.length() == 0) {
            return;
        }
        boolean changed = topPkg != null && !topPkg.equals(pkg);
        lastHookTaskAt = SystemClock.uptimeMillis();
        topPkg = pkg;
        if (act != null) {
            topAct = act;
        }
        long now = SystemClock.uptimeMillis();
        policy.foreground(pkg, act == null ? pkg : act, now);
        if (changed) {
                HandleRenderer.invalidateAll();
        }
    }

    /* ---------------------------- 触摸 ---------------------------- */

    static void onTouchDown(float x, float y) {
        Cfg c = cfg;
        if (c == null || !ownsDraw() || c.showMode != Cfg.SHOW_AUTO) {
            return;
        }
        float h = screenHeight();
        int zone = c.wakeZoneDp;
        if (zone < 8) {
            zone = 8;
        }
        if (zone > 64) {
            zone = 64;
        }
        if (y < h - dp(zone)) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        touchActive = true;
        if (c.touchReveal) {
            policy.touchDown(now);
        }
        if (c.motion) {
            policy.swipeDown(now);
            motion.start(x, y, now);
        } else {
            motion.reset();
        }
        HyperOs4.onWake();
        HandleRenderer.invalidateAll();
    }

    static void onTouchMove(float x, float y) {
        Cfg c = cfg;
        if (c == null || !touchActive) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (c.touchReveal) {
            policy.touchEvent(now);
        }
        if (c.motion) {
            policy.swipeEvent(now);
            motion.move(x, y, dp(c.motionRangeDp), now);
        }
        HandleRenderer.invalidateAll();
    }

    static void onTouchUp() {
        Cfg c = cfg;
        if (c == null || !touchActive) {
            return;
        }
        touchActive = false;
        long now = SystemClock.uptimeMillis();
        if (c.touchReveal) {
            policy.touchUp(now);
        }
        if (c.motion) {
            policy.swipeUp(now);
            motion.release(now);
        }
        HandleRenderer.invalidateAll();
    }

    private static float screenHeight() {
        try {
            return app.getResources().getDisplayMetrics().heightPixels;
        } catch (Throwable ignored) {
            return 2400f;
        }
    }

    static String statusText() {
        Cfg c = cfg;
        long now = SystemClock.uptimeMillis();
        StringBuilder sb = new StringBuilder("进程=");
        sb.append(selfPkg)
                .append("\n视图=").append(hub.count()).append(" ").append(hub.describe())
                .append("\n前台=").append(topPkg).append(" / ").append(topAct)
                .append("\n显示=").append(policy.state(now))
                .append(" 触摸=").append(touchActive ? 1 : 0)
                .append(" HyperOS4=").append(HyperOs4.detected())
                .append("\n颜色=#").append(String.format("%08X", Integer.valueOf(tintColor)))
                .append(" 模式=").append(c.showMode).append(" alpha=").append(c.alpha)
                .append(" 触摸唤醒=").append(c.touchReveal)
                
                .append("\n视图状态=").append(hub.debugState())
                .append("\n5g: panel=").append(FiveGSwitch.debugState())
                .append("\nnet=").append(NetSpeedHook.installed)
                .append(" applied=").append(NetSpeedHook.applied)
                .append("\n日志:\n").append(Xlog.dump());
        return sb.toString();
    }
}
