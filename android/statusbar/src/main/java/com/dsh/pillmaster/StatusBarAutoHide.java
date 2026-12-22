package com.dsh.pillmaster;

import android.animation.ValueAnimator;
import android.app.KeyguardManager;
import android.content.Context;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.WeakHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** 状态栏自动隐藏：只对自动规则勾选的应用生效，下拉通知栏时恢复。 */
final class StatusBarAutoHide {

    private static final Set<View> BARS =
            Collections.newSetFromMap(new WeakHashMap<View, Boolean>());
    private static final java.util.Map<Class<?>, Boolean> BAR_ROOT_CACHE =
            Collections.synchronizedMap(new WeakHashMap<Class<?>, Boolean>());
    private static volatile Set<String> apps = new HashSet<String>();
    private static volatile long lastAppsAt;
    private static volatile boolean shadeExpanded;
    private static volatile boolean installed;
    private static String delayPkg = "";
    private static long hideAt;
    private static boolean wasShade;
    private static float fadeAlpha = 1f;
    private static ValueAnimator fadeAnim;
    private static boolean fadeInit;
    private static boolean fadeHidden;
    private static long lastLyricCheckAt;
    private static boolean lyricActive;
    private static long lastMediaCheckAt;
    private static boolean mediaActiveCache;

    private StatusBarAutoHide() {
    }

    static void install(ClassLoader cl) {
        if (installed) return;
        installed = true;
        try {
            // The generic View.onAttachedToWindow hook already lives in Scanner. Reusing that
            // single hook avoids two broad callbacks on every attached view.
            hookPanel(cl, "com.android.systemui.shade.NotificationPanelViewController");
            hookPanel(cl, "com.android.systemui.statusbar.phone.NotificationPanelViewController");
            // With the Dynamic Island master enabled the modern notification hook calls
            // Core.onNotificationPosted(), so installing a second listener hook here would
            // stack two callbacks on the same SystemUI notification method.
            if (!HookInit.isIslandMasterEnabled()) {
                hookNotifications(cl);
            }
            Xlog.i("statusbar", "状态栏自动隐藏 Hook 已安装");
        } catch (Throwable t) {
            Xlog.e("statusbar", "安装失败", t);
        }
    }

    private static boolean isBarRoot(String name) {
        if (name == null) return false;
        if (name.contains("Icon") || name.contains("Signal") || name.contains("Battery")) {
            return false;
        }
        return name.contains("PhoneStatusBarView")
                || name.endsWith("StatusBarView")
                || name.contains("MiuiStatusBarView")
                || name.endsWith("MiuiStatusBar");
    }

    static void onViewAttached(View v) {
        if (v == null) return;
        try {
            Class<?> type = v.getClass();
            Boolean cached;
            synchronized (BAR_ROOT_CACHE) {
                cached = BAR_ROOT_CACHE.get(type);
            }
            boolean barRoot;
            if (cached == null) {
                barRoot = isBarRoot(type.getName());
                synchronized (BAR_ROOT_CACHE) {
                    BAR_ROOT_CACHE.put(type, barRoot);
                }
            } else {
                barRoot = cached;
            }
            if (!barRoot) return;
            synchronized (BARS) {
                BARS.add(v);
            }
            apply();
        } catch (Throwable ignored) {
        }
    }

    private static void hookPanel(ClassLoader cl, String clsName) {
        try {
            Class<?> c = XposedHelpers.findClassIfExists(clsName, cl);
            if (c == null) return;
            String[] methods = {"updateExpansionAndVisibility", "setExpandedFraction"};
            for (String m : methods) {
                try {
                    XposedBridge.hookAllMethods(c, m, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                java.lang.reflect.Field f = param.thisObject.getClass()
                                        .getDeclaredField("mExpandedFraction");
                                f.setAccessible(true);
                                float v = ((Number) f.get(param.thisObject)).floatValue();
                                shadeExpanded = v > 0.02f;
                                apply();
                            } catch (Throwable ignored) {
                            }
                        }
                    });
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void loadApps() {
        long now = android.os.SystemClock.uptimeMillis();
        if (now - lastAppsAt < 2000L && !apps.isEmpty()) return;
        lastAppsAt = now;
        Set<String> out = new HashSet<String>();
        String[] paths = {
                "/data/system/dsh_auto_statusbar_apps.txt",
                "/storage/emulated/0/Android/media/io.github.hypertoolspro/auto_statusbar_apps.txt",
                "/data/media/0/Android/media/io.github.hypertoolspro/auto_statusbar_apps.txt"
        };
        for (String path : paths) {
            try {
                File f = new File(path);
                if (!f.canRead()) continue;
                BufferedReader r = new BufferedReader(new FileReader(f));
                try {
                    String line;
                    while ((line = r.readLine()) != null) {
                        String s = line.trim();
                        if (!s.isEmpty()) out.add(s);
                    }
                } finally {
                    r.close();
                }
                if (!out.isEmpty()) break;
            } catch (Throwable ignored) {
            }
        }
        try {
            Set<String> selected = new HashSet<String>();
            String[] sp = {
                    "/data/system/dsh_auto_apps.txt",
                    "/storage/emulated/0/Android/media/io.github.hypertoolspro/auto_apps.txt"
            };
            for (String path : sp) {
                File f = new File(path);
                if (!f.canRead()) continue;
                BufferedReader r = new BufferedReader(new FileReader(f));
                try {
                    String line;
                    while ((line = r.readLine()) != null) {
                        String s = line.trim();
                        if (!s.isEmpty()) selected.add(s);
                    }
                } finally {
                    r.close();
                }
                if (!selected.isEmpty()) break;
            }
            if (!selected.isEmpty()) out.retainAll(selected);
            else out.clear();
        } catch (Throwable ignored) {
        }
        apps = out;
    }

    private static void applyAlpha(boolean hide) {
        if (!fadeInit) {
            fadeInit = true;
            fadeHidden = hide;
            fadeAlpha = hide ? 0f : 1f;
        } else if (hide != fadeHidden) {
            fadeHidden = hide;
            animateTo(hide ? 0f : 1f);
        }
        synchronized (BARS) {
            for (View v : BARS) {
                if (v == null) continue;
                try {
                    v.setAlpha(fadeAlpha);
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static void animateTo(float target) {
        try {
            if (fadeAnim != null) fadeAnim.cancel();
            fadeAnim = ValueAnimator.ofFloat(fadeAlpha, target);
            fadeAnim.setDuration(220L);
            fadeAnim.setInterpolator(new DecelerateInterpolator());
            fadeAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                public void onAnimationUpdate(ValueAnimator animation) {
                    fadeAlpha = ((Number) animation.getAnimatedValue()).floatValue();
                    synchronized (BARS) {
                        for (View v : BARS) {
                            if (v == null) continue;
                            try {
                                v.setAlpha(fadeAlpha);
                            } catch (Throwable ignored) {
                            }
                        }
                    }
                }
            });
            fadeAnim.start();
        } catch (Throwable ignored) {
        }
    }

    /** 触摸/滑动底部小白条时临时显示状态栏。 */
    static void onHandleTouch(float x, float y) {
        try {
            Cfg c = Core.cfg;
            if (c == null || !c.statusBarShowOnHandle) return;
            if (!isTarget()) return;
            float h = android.content.res.Resources.getSystem()
                    .getDisplayMetrics().heightPixels;
            float d = android.content.res.Resources.getSystem()
                    .getDisplayMetrics().density;
            if (y < h - 64f * d) return;
            hideAt = android.os.SystemClock.uptimeMillis() + readDelayOrCfg() * 1000L;
            apply();
        } catch (Throwable ignored) {
        }
    }

    /** 收到新通知时临时显示状态栏。 */
    static void onNotification(Object sbn) {
        try {
            Cfg c = Core.cfg;
            if (c == null || !c.statusBarShowOnNotify) return;
            if (sbn != null) {
                try {
                    String pkg = (String) sbn.getClass().getMethod("getPackageName").invoke(sbn);
                    boolean ongoing = ((Boolean) sbn.getClass().getMethod("isOngoing").invoke(sbn));
                    if ("io.github.hypertoolspro".equals(pkg) || "com.android.systemui".equals(pkg)
                            || ongoing) {
                        return;
                    }
                } catch (Throwable ignored) {
                }
            }
            if (!isTarget()) return;
            hideAt = android.os.SystemClock.uptimeMillis() + readDelayOrCfg() * 1000L;
            apply();
        } catch (Throwable ignored) {
        }
    }

    /** 状态栏临时显示时，屏幕上的任何触摸都会重新计时。 */
    static void onAnyTouch() {
        try {
            Cfg c = Core.cfg;
            if (c == null || fadeHidden) return;
            if (!isTarget()) return;
            hideAt = android.os.SystemClock.uptimeMillis() + readDelayOrCfg() * 1000L;
        } catch (Throwable ignored) {
        }
    }

    private static long readDelayOrCfg() {
        int v = readDelay();
        if (v < 0) {
            v = 3;
            try {
                if (Core.cfg != null) v = Cfg.clamp(Core.cfg.statusBarHideDelaySec, 0, 30);
            } catch (Throwable ignored) {
            }
        }
        return v;
    }

    private static boolean isTarget() {
        String pkg = Core.topPkg;
        if (pkg == null || pkg.isEmpty()) return false;
        boolean global = readGlobal();
        if (!global) {
            loadApps();
            if (!apps.contains(pkg)) return false;
        } else if ("com.android.systemui".equals(pkg) || pkg.equals(Core.selfPkg)
                || "android".equals(pkg)) {
            return false;
        }
        try {
            Context c = Core.app;
            if (c != null) {
                KeyguardManager km = (KeyguardManager) c.getSystemService(Context.KEYGUARD_SERVICE);
                if (km != null && km.isKeyguardLocked()) return false;
            }
        } catch (Throwable ignored) {
        }
        if (isLandscape()) return false;
        return true;
    }

    private static boolean isLandscape() {
        try {
            return Core.app != null && Core.app.getResources().getConfiguration().orientation
                    == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void hookNotifications(ClassLoader cl) {
        // Notifications can traverse several listener classes/superclasses. Hooking every
        // existing candidate stacks duplicate callbacks; use the actual implementation first
        // and only fall back to the next candidate when it does not declare the method.
        String[] names = {
                "com.android.systemui.statusbar.notification.MiuiNotificationListener",
                "com.android.systemui.statusbar.phone.MiuiNotificationListener",
                "com.android.systemui.statusbar.notification.NotificationListener",
                "com.android.systemui.statusbar.phone.NotificationListenerWithPlugins",
                "com.android.systemui.statusbar.phone.NotificationListener",
                "com.android.systemui.statusbar.notification.collection.NotificationListener",
                "com.android.systemui.statusbar.notification.collection.coordinator.NotificationListener",
                "com.android.systemui.statusbar.NotificationListener",
                "android.service.notification.NotificationListenerService"
        };
        for (String name : names) {
            try {
                Class<?> c = XposedHelpers.findClassIfExists(name, cl);
                if (c == null) continue;
                boolean declaresPosted = false;
                for (java.lang.reflect.Method m : c.getDeclaredMethods()) {
                    if ("onNotificationPosted".equals(m.getName())) {
                        declaresPosted = true;
                        break;
                    }
                }
                if (!declaresPosted) continue;
                XposedBridge.hookAllMethods(c, "onNotificationPosted", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        Object sbn = null;
                        try {
                            if (param.args != null && param.args.length > 0) sbn = param.args[0];
                        } catch (Throwable ignored) {
                        }
                        onNotification(sbn);
                    }
                });
                Xlog.i("statusbar", "通知监听已挂 " + name);
                return;
            } catch (Throwable ignored) {
            }
        }
    }

    /** 媒体在后台播放时，保留状态栏，避免状态栏歌词被隐藏。 */
    private static boolean mediaActive(long now) {
        if (now - lastMediaCheckAt < 700L) return mediaActiveCache;
        lastMediaCheckAt = now;
        boolean active = false;
        try {
            Context c = Core.app;
            if (c != null) {
                android.media.session.MediaSessionManager msm =
                        (android.media.session.MediaSessionManager)
                        c.getSystemService(Context.MEDIA_SESSION_SERVICE);
                if (msm != null) {
                    java.util.List<android.media.session.MediaController> list =
                            msm.getActiveSessions(null);
                    if (list != null) {
                        for (android.media.session.MediaController mc : list) {
                            if (mc == null) continue;
                            android.media.session.PlaybackState st = mc.getPlaybackState();
                            if (st == null) continue;
                            int s = st.getState();
                            if (s != android.media.session.PlaybackState.STATE_PLAYING
                                    && s != android.media.session.PlaybackState.STATE_BUFFERING
                                    && s != android.media.session.PlaybackState.STATE_CONNECTING) {
                                continue;
                            }
                            String mp = mc.getPackageName();
                            if (mp != null && !mp.equals(Core.topPkg)
                                    && !"com.android.systemui".equals(mp)) {
                                active = true;
                                break;
                            }
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        mediaActiveCache = active;
        return active;
    }

    /** 焦点歌词/状态栏歌词正在显示时，不能连同状态栏根视图一起隐藏。 */
    private static boolean lyricsActive(long now) {
        if (now - lastLyricCheckAt < 300L) return lyricActive;
        lastLyricCheckAt = now;
        boolean show = false;
        try {
            ClassLoader loader = Core.loader;
            if (loader == null) loader = StatusBarAutoHide.class.getClassLoader();
            Class<?> c = Class.forName(
                    "com.android.systemui.baiyang.lyrics.StatusbarLyricsManager",
                    false, loader);
            java.lang.reflect.Field a = c.getDeclaredField("isShowLyrics");
            a.setAccessible(true);
            Object v = a.get(null);
            if (v instanceof java.util.concurrent.atomic.AtomicBoolean) {
                show = ((java.util.concurrent.atomic.AtomicBoolean) v).get();
            }
            if (!show) {
                try {
                    java.lang.reflect.Field b = c.getDeclaredField("isShowFocusNotify");
                    b.setAccessible(true);
                    Object o = b.get(null);
                    if (o instanceof java.util.concurrent.atomic.AtomicBoolean) {
                        show = ((java.util.concurrent.atomic.AtomicBoolean) o).get();
                    }
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
        lyricActive = show;
        return show;
    }

    private static boolean readGlobal() {
        try {
            String text = readWhole("/data/system/dsh_statusbar_global");
            if (text != null && !text.trim().isEmpty()) {
                return "1".equals(text.trim()) || "true".equalsIgnoreCase(text.trim());
            }
            if (Core.cfg != null) return Core.cfg.statusBarHideGlobal;
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static int readDelay() {
        try {
            String text = readWhole("/data/system/dsh_statusbar_delay");
            if (text == null || text.trim().isEmpty()) {
                text = readWhole("/storage/emulated/0/Android/media/io.github.hypertoolspro/statusbar_delay");
            }
            if (text == null) return -1;
            int v = Integer.parseInt(text.trim());
            return Cfg.clamp(v, 0, 30);
        } catch (Throwable ignored) {
            return -1;
        }
    }

    static void apply() {
        try {
            loadApps();
            boolean target = false;
            String pkg = Core.topPkg;
            boolean global = readGlobal();
            if (pkg != null && (global || apps.contains(pkg))) {
                if (global && ("com.android.systemui".equals(pkg)
                        || pkg.equals(Core.selfPkg) || "android".equals(pkg))) {
                    target = false;
                } else {
                    target = true;
                }
            }
            if (target) {
                try {
                    Context c = Core.app;
                    if (c != null) {
                        KeyguardManager km = (KeyguardManager) c.getSystemService(Context.KEYGUARD_SERVICE);
                        if (km != null && km.isKeyguardLocked()) target = false;
                    }
                } catch (Throwable ignored) {
                }
            }
            long now = android.os.SystemClock.uptimeMillis();
            boolean lyrics = lyricsActive(now);
            if (target && isLandscape()) {
                target = false;
                hideAt = now + readDelayOrCfg() * 1000L;
            }
            if (target && lyrics) {
                target = false;
                hideAt = now + readDelayOrCfg() * 1000L;
            }
            if (target && Core.cfg != null && Core.cfg.statusBarKeepOnMedia && mediaActive(now)) {
                target = false;
                hideAt = now + readDelayOrCfg() * 1000L;
            }
            int delaySec = readDelay();
            if (delaySec < 0) {
                delaySec = 3;
                try {
                    if (Core.cfg != null) {
                        delaySec = Cfg.clamp(Core.cfg.statusBarHideDelaySec, 0, 30);
                    }
                } catch (Throwable ignored) {
                }
            }
            long delay = delaySec * 1000L;
            boolean hide = false;
            if (shadeExpanded) {
                hideAt = now + delay;
                wasShade = true;
                hide = false;
            } else if (target) {
                if (!pkg.equals(delayPkg) || (wasShade && now >= hideAt)) {
                    hideAt = now + delay;
                    delayPkg = pkg;
                }
                wasShade = false;
                if (delay <= 0L || now >= hideAt) hide = true;
            } else {
                delayPkg = "";
                hideAt = 0L;
                wasShade = false;
            }
            applyAlpha(hide);
        } catch (Throwable ignored) {
        }
    }

    private static String readWhole(String path) {
        try {
            File f = new File(path);
            if (!f.canRead()) return null;
            BufferedReader r = new BufferedReader(new FileReader(f));
            try {
                String line = r.readLine();
                return line == null ? null : line.trim();
            } finally {
                r.close();
            }
        } catch (Throwable t) {
            return null;
        }
    }

    static String status() {
        return "bars=" + BARS.size() + " apps=" + apps.size() + " shade=" + shadeExpanded;
    }
}
