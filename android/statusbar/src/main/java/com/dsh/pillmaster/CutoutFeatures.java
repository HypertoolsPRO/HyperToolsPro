package com.dsh.pillmaster;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Rect;
import android.os.Build;
import android.provider.Settings;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileReader;

import org.json.JSONObject;
import java.util.HashSet;
import java.util.Set;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * 移植自「挖孔开关」的横屏隐藏屏幕缺口，只在 system_server（android 进程）里运行。
 *
 * 隐藏缺口有两条路径：
 *  1) 开机/改分辨率生成 cutout 时改写 pathAndDisplayCutoutFromSpec（pathAndDisplayCutoutFromSpec）；
 *  2) 旋转时系统不会重新生成 cutout，而是用 DisplayCutout#getRotated() 把物理 cutout 转到新方向，
 *     WindowManager 再用 DisplayContent#calculateDisplayCutoutForRotation() 下发。
 *     所以还要在这两处把横屏结果换成 NO_CUTOUT，否则「隐藏缺口」只在开机那次生成时有机会命中，
 *     转屏时永远看不到效果。
 *
 * 开关状态由 App 通过广播 + /data/system 状态文件 + Settings.Global 三路同步：
 * 广播给 system_server 即时生效（不需要 root），Settings.Global 负责重启后仍在，
 * 状态文件给没有 root、广播又被拦的情况兜底。
 */
final class CutoutFeatures {

    private static final String TAG = "PillCutout";
    private static final String CUTOUT_CLASS = "android.view.DisplayCutout";

    static final String SETTING_HIDE = "dsh_cutout_hide";
    static final String SETTING_DEBUG = "dsh_cutout_debug";

    private static volatile boolean hideCutout;
    private static volatile boolean onlySelected;
    private static volatile Set<String> selectedApps = new HashSet<String>();
    private static volatile boolean receiverReady;
    private static volatile int rotateHooks;
    private static volatile int rotateCalls;
    private static volatile int rotateApplied;
    private static volatile int framesApplied;
    private static volatile boolean landscapeNow;
    private static volatile int liftHeightDp;
    private static volatile Set<String> statusApps = new HashSet<String>();
    private static volatile int statusDelaySec = 3;
    private static volatile String statusDelayPkg = "";
    private static volatile long statusHideAt;
    private static volatile String statusInsetPkg = "";
    private static volatile boolean statusGlobal;
    private static volatile int navType = -1;
    private static java.lang.ref.WeakReference<Object> sWms =
            new java.lang.ref.WeakReference<Object>(null);
    private static long lastRelayoutAt;
    private static volatile int naturalW;
    private static volatile int naturalH;
    private static volatile Object noCutout;
    private static volatile String lastDebug;
    private static volatile Context sysCtx;

    private CutoutFeatures() {
    }

    static void install(ClassLoader cl) {
        if (SafeMode.enabled()) {
            Xlog.i("safe", "CutoutFeatures 安全模式已开启，跳过安装");
            return;
        }

        hideCutout = readState(CutoutClient.HIDE_FILE);
        onlySelected = readState(CutoutClient.CUTOUT_ONLY_FILE);
        selectedApps = readApps(CutoutClient.CUTOUT_APPS_FILE);
        liftHeightDp = readInt(CutoutClient.LIFT_FILE, 15);
        statusApps = readApps("/data/system/dsh_auto_statusbar_apps.txt");
        statusApps.retainAll(readApps("/data/system/dsh_auto_apps.txt"));
        statusDelaySec = Math.max(0, Math.min(30, readInt("/data/system/dsh_statusbar_delay", 3)));
        statusGlobal = readInt("/data/system/dsh_statusbar_global", 0) == 1;
        // 没有 root 写 /data/system 时，退回读 App 的私有配置（PrefStore 已设为全局可读）
        try {
            de.robv.android.xposed.XSharedPreferences xsp =
                    new de.robv.android.xposed.XSharedPreferences("io.github.hypertoolspro", "config");
            xsp.reload();
            hideCutout = xsp.getBoolean("hideCutout", hideCutout);
            onlySelected = xsp.getBoolean("cutoutOnly", onlySelected);
            if (selectedApps.isEmpty()) {
                selectedApps = parseApps(xsp.getString("cutoutApps", ""));
            }
            liftHeightDp = xsp.getInt("liftHeightDp", liftHeightDp);
        } catch (Throwable ignored) {
        }
        // 不再改写开机生成 cutout 的 pathAndDisplayCutoutFromSpec：
        // 那个 cutout 是整块屏幕的物理缺口，横屏时改掉会一直留到竖屏（转回竖屏缺口也消失）。
        // 横屏隐藏只放在转屏/InsetsState 这一层做，每次旋转都会重算，不会残留。
        try {
            hookRotation(cl);
        } catch (Throwable t) {
            Xlog.e("cutout", "转屏 cutout hook 失败", t);
        }
        try {
            hookWindowInsets(cl, 0);
        } catch (Throwable t) {
            Xlog.e("cutout", "窗口 cutout hook 失败", t);
        }
        hookWms(cl);
        startPoller();
        startInit();
        writeDebug();
        Xlog.boot("cutout", "挖孔功能安装 rotateHook=" + rotateHooks
                + " hide=" + hideCutout + " only=" + onlySelected
                + " apps=" + selectedApps.size());
        XposedBridge.log(TAG + " install rotate=" + rotateHooks
                + " hide=" + hideCutout + " only=" + onlySelected
                + " apps=" + selectedApps.size());
    }

    /* ---------------- 显示缺口（转屏路径） ---------------- */

    /**
     * 转屏时系统不会重新走 pathAndDisplayCutoutFromSpec，而是由
     * DisplayContent#calculateDisplayCutoutForRotation() 把物理 cutout 转到新方向后下发
     * （内部走 DisplayCutout#getRotated()，结果还会进 RotationCache）。
     *
     * 这里只拦最外层的 calculateDisplayCutoutForRotation()：它每次调用的返回值都要经过本 hook，
     * 所以开关变化能即时反映，也不会把 NO_CUTOUT 写进 RotationCache 导致关了还一直没缺口
     * （直接改 getRotated 的返回值会污染缓存）。
     */
    private static void hookRotation(ClassLoader cl) {
        Class<?> cutout = findClass(CUTOUT_CLASS, cl);
        if (cutout == null) {
            return;
        }
        Object nc = null;
        try {
            nc = XposedHelpers.getStaticObjectField(cutout, "NO_CUTOUT");
        } catch (Throwable ignored) {
        }
        noCutout = nc;

        int count = 0;
        Class<?> dc = findClass("com.android.server.wm.DisplayContent", cl);
        if (dc != null && nc != null) {
            try {
                Set<XC_MethodHook.Unhook> hs = XposedBridge.hookAllMethods(dc,
                        "calculateDisplayCutoutForRotation", new XC_MethodHook() {
                            @Override
                            protected void afterHookedMethod(MethodHookParam param) {
                                if (!hideCutout || onlySelected) {
                                    return;
                                }
                                rotateCalls++;
                                Object r = param.getResult();
                                Object nc2 = noCutout;
                                if (r == null || nc2 == null || r == nc2) {
                                    return;
                                }
                                try {
                                    if (!landscapeForRotation(param)) {
                                        return;
                                    }
                                    Breadcrumb.mark("挖孔转屏");
                                    param.setResult(nc2);
                                    rotateApplied++;
                                } catch (Throwable t) {
                                    Xlog.d("cutout", "calculateDisplayCutout 处理失败: " + t);
                                }
                            }
                        });
                count += hs == null ? 0 : hs.size();
            } catch (Throwable t) {
                Xlog.d("cutout", "calculateDisplayCutoutForRotation hook 失败: " + t);
            }
        }
        // DisplayFrames#update(rotation, w, h, cutout, ...) 是 InsetsState 里
        // displayCutout 的直接来源，很多机型会把 calculateDisplayCutoutForRotation
        // 内联掉；直接改这里的入参最稳，且不受 RotationCache 影响。
        Class<?> frames = findClass("com.android.server.wm.DisplayFrames", cl);
        if (frames != null && nc != null) {
            try {
                Set<XC_MethodHook.Unhook> hs = XposedBridge.hookAllMethods(frames, "update",
                        new XC_MethodHook() {
                            @Override
                            protected void beforeHookedMethod(MethodHookParam param) {
                                if (param.args == null || param.args.length < 4) {
                                    return;
                                }
                                try {
                                    int w = ((Number) param.args[1]).intValue();
                                    int h = ((Number) param.args[2]).intValue();
                                    if (w > 0 && h > 0) {
                                        landscapeNow = w > h;
                                    }
                                    if (!hideCutout || onlySelected || !landscapeNow) {
                                        return;
                                    }
                                    Object cut = param.args[3];
                                    Object nc2 = noCutout;
                                    if (cut == null || nc2 == null || cut == nc2) {
                                        return;
                                    }
                                    param.args[3] = nc2;
                                    Breadcrumb.mark("挖孔");
                                    framesApplied++;
                                } catch (Throwable t) {
                                    Xlog.d("cutout", "DisplayFrames.update 处理失败: " + t);
                                }
                            }
                        });
                count += hs == null ? 0 : hs.size();
                rotateHooks = count;
            } catch (Throwable t) {
                Xlog.d("cutout", "DisplayFrames.update hook 失败: " + t);
            }
        }
        rotateHooks = count;
        Xlog.i("cutout", "转屏 cutout hook=" + count);
    }

    /**
     * 白名单模式：不改整块屏幕的 cutout，只把选中应用窗口的 InsetsState
     * 里的 DisplayCutout 换成 NO_CUTOUT。应用切换/重新布局时立即生效。
     */
    private static void hookWindowInsets(final ClassLoader cl, final int attempt) {
        final Class<?> ws = findClass("com.android.server.wm.WindowState", cl);
        if (ws == null) {
            if (attempt < 120) {
                new Thread(new Runnable() {
                    public void run() {
                        try {
                            Thread.sleep(500L);
                        } catch (InterruptedException ignored) {
                        }
                        hookWindowInsets(cl, attempt + 1);
                    }
                }, "PillWindowStateRetry").start();
            } else {
                Xlog.i("cutout", "找不到 WindowState，窗口级 Insets 不可用");
            }
            return;
        }
        // 抬高高度不依赖挖孔开关，先装它
        hookLift(ws);
        hookStatusBar(ws);
        try {
            XposedBridge.hookAllMethods(ws, "getInsetsState", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        if (!hideCutout || !onlySelected || !isLandscape()) {
                            return;
                        }
                        Object state = param.getResult();
                        Object nc = noCutout;
                        if (state == null || nc == null) {
                            return;
                        }
                        Object attrs = XposedHelpers.getObjectField(
                                param.thisObject, "mAttrs");
                        Object pkg = XposedHelpers.getObjectField(attrs, "packageName");
                        if (!(pkg instanceof String) || !selectedApps.contains(pkg)) {
                            return;
                        }
                        try {
                            XposedHelpers.setBooleanField(state, "mRemoveCutout", true);
                        } catch (Throwable ignored) {
                        }
                        try {
                            XposedHelpers.callMethod(state, "setDisplayCutout", nc);
                        } catch (Throwable t) {
                            Object wrapper = XposedHelpers.getObjectField(
                                    state, "mDisplayCutout");
                            XposedHelpers.callMethod(wrapper, "set", nc);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
            Xlog.i("cutout", "窗口级缺口 Hook 已安装");
        } catch (Throwable t) {
            Xlog.e("cutout", "WindowState#getInsetsState hook 失败", t);
        }
    }

    /** 抓住 WMS 实例，抬高高度变化时强制重排一次，让当前窗口立即重算 insets。 */
    private static void hookWms(ClassLoader cl) {
        try {
            Class<?> c = findClass("com.android.server.wm.WindowManagerService", cl);
            if (c == null) return;
            for (java.lang.reflect.Constructor<?> ctor : c.getDeclaredConstructors()) {
                ctor.setAccessible(true);
                XposedBridge.hookMethod(ctor, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        sWms = new java.lang.ref.WeakReference<Object>(param.thisObject);
                    }
                });
            }
        } catch (Throwable t) {
            Xlog.d("cutout", "WMS hook 跳过: " + t);
        }
    }

    private static void forceRelayoutBurst() {
        for (int i = 0; i < 4; i++) {
            final long delay = i * 220L;
            new Thread(new Runnable() {
                public void run() {
                    try {
                        Thread.sleep(delay);
                    } catch (InterruptedException ignored) {
                    }
                    lastRelayoutAt = 0L;
                    triggerRelayout();
                }
            }, "PillLiftBurst").start();
        }
    }

    private static void triggerRelayout() {
        Object w = sWms.get();
        if (w == null) return;
        long now = android.os.SystemClock.uptimeMillis();
        if (now - lastRelayoutAt < 150L) return;
        lastRelayoutAt = now;
        try {
            java.lang.reflect.Field f = w.getClass().getDeclaredField("mWindowPlacerLocked");
            f.setAccessible(true);
            Object placer = f.get(w);
            if (placer == null) return;
            try {
                java.lang.reflect.Method m = placer.getClass().getDeclaredMethod("requestTraversal");
                m.setAccessible(true);
                m.invoke(placer);
            } catch (Throwable ignored) {
            }
            try {
                java.lang.reflect.Method m = placer.getClass().getDeclaredMethod("performSurfacePlacement");
                m.setAccessible(true);
                m.invoke(placer);
            } catch (Throwable ignored) {
            }
        } catch (Throwable ignored) {
        }
    }

    /** 抬高高度：把应用窗口的 navigationBars inset 改成指定 dp。0 = 不处理（自动）。 */
    private static void hookLift(Class<?> ws) {
        try {
            XposedBridge.hookAllMethods(ws, "getInsetsState", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        // getInsetsState() 和 getInsetsState(boolean) 都要接
                        if (param.args != null && param.args.length > 1) return;
                        Object state = param.getResult();
                        if (state == null) return;
                        Object attrs = XposedHelpers.getObjectField(
                                param.thisObject, "mAttrs");
                        Object pkgObj = XposedHelpers.getObjectField(attrs, "packageName");
                        if (!(pkgObj instanceof String)) return;
                        String pkg = (String) pkgObj;
                        // 全局生效：桌面/启动器也包含；只跳过系统进程、SystemUI 和模块自身
                        if ("android".equals(pkg) || "io.github.hypertoolspro".equals(pkg)
                                || pkg.contains("systemui")) {
                            return;
                        }
                        Object typeObj = XposedHelpers.getObjectField(attrs, "type");
                        if (typeObj instanceof Integer && ((Integer) typeObj).intValue() >= 2000) {
                            return;
                        }
                        int px;
                        try {
                            px = PerPageLift.px(param.thisObject, liftHeightDp);
                        } catch (Throwable t) {
                            float density = Resources.getSystem().getDisplayMetrics().density;
                            px = Math.round(liftHeightDp * density);
                        }
                        Object changed = modifyLift(state, px);
                        if (changed != null && changed.getClass() == state.getClass()) {
                            param.setResult(changed);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
            Xlog.i("cutout", "抬高高度 Hook 已安装");
        } catch (Throwable t) {
            Xlog.e("cutout", "抬高高度 Hook 失败", t);
        }
    }

    private static Object modifyLift(Object state, int navH) throws Exception {
        Class<?> c = state.getClass();
        java.lang.reflect.Constructor<?> ctor = c.getDeclaredConstructor(c, boolean.class);
        ctor.setAccessible(true);
        Object copy = ctor.newInstance(state, Boolean.TRUE);

        java.lang.reflect.Method sourceSize = c.getDeclaredMethod("sourceSize");
        sourceSize.setAccessible(true);
        java.lang.reflect.Method sourceAt = c.getDeclaredMethod("sourceAt", int.class);
        sourceAt.setAccessible(true);
        int size = ((Integer) sourceSize.invoke(copy)).intValue();
        int nav = navType();
        boolean changed = false;

        Rect base = null;
        try {
            java.lang.reflect.Method getDf = c.getDeclaredMethod("getDisplayFrame");
            getDf.setAccessible(true);
            Object o = getDf.invoke(copy);
            if (o instanceof Rect) base = (Rect) o;
        } catch (Throwable ignored) {
        }
        android.util.DisplayMetrics dm = Resources.getSystem().getDisplayMetrics();
        int left = base != null ? base.left : 0;
        int right = base != null && base.width() > 0 ? base.right : dm.widthPixels;
        int bottom = base != null && base.height() > 0 ? base.bottom : dm.heightPixels;
        int top = Math.max(0, bottom - navH);

        for (int i = 0; i < size; i++) {
            Object src = sourceAt.invoke(copy, Integer.valueOf(i));
            if (src == null) continue;
            java.lang.reflect.Method getType = src.getClass().getMethod("getType");
            int type = ((Integer) getType.invoke(src)).intValue();
            if (type != nav) continue;
            java.lang.reflect.Method setFrame =
                    src.getClass().getDeclaredMethod("setFrame", Rect.class);
            setFrame.setAccessible(true);
            Rect old = null;
            try {
                java.lang.reflect.Method getFrame =
                        src.getClass().getDeclaredMethod("getFrame");
                getFrame.setAccessible(true);
                Object o = getFrame.invoke(src);
                if (o instanceof Rect) old = (Rect) o;
            } catch (Throwable ignored) {
            }
            Rect nr;
            if (navH <= 0) {
                nr = new Rect(0, 0, 0, 0);
            } else {
                nr = new Rect(left, top, right, bottom);
            }
            if (nr.equals(old)) continue;
            setFrame.invoke(src, nr);
            changed = true;
        }
        return changed ? copy : null;
    }

    /** 勾选应用内把 statusBars inset 置 0，配合 SystemUI 隐藏状态栏实现沉浸。 */
    private static void hookStatusBar(Class<?> ws) {
        try {
            XposedBridge.hookAllMethods(ws, "getInsetsState", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        if (statusApps.isEmpty() && !statusGlobal) return;
                        if (param.args != null && param.args.length > 1) return;
                        Object state = param.getResult();
                        if (state == null) return;
                        Object attrs = XposedHelpers.getObjectField(param.thisObject, "mAttrs");
                        Object pkgObj = XposedHelpers.getObjectField(attrs, "packageName");
                        if (!(pkgObj instanceof String)) return;
                        String pkg = (String) pkgObj;
                        if ("android".equals(pkg) || "io.github.hypertoolspro".equals(pkg)
                                || pkg.contains("systemui")) return;
                        if (isLandscape()) {
                            statusDelayPkg = "";
                            statusHideAt = 0L;
                            statusInsetPkg = "";
                            return;
                        }
                        long now = android.os.SystemClock.uptimeMillis();
                        if (!statusGlobal && !statusApps.contains(pkg)) {
                            int type = 0;
                            try {
                                type = ((Number) attrs.getClass().getField("type").get(attrs)).intValue();
                            } catch (Throwable ignored) {
                            }
                            // 只让普通应用窗口重置计时；输入法、通知栏等系统窗口不算离开
                            if (type >= 1 && type <= 99 && pkg.equals(statusDelayPkg)) {
                                statusDelayPkg = "";
                                statusHideAt = 0L;
                                statusInsetPkg = "";
                            }
                            return;
                        }
                        if (!pkg.equals(statusDelayPkg)) {
                            statusDelayPkg = pkg;
                            statusHideAt = now + statusDelaySec * 1000L;
                        }
                        if (now < statusHideAt) return;
                        Object changed = modifyStatusBars(state);
                        if (changed != null && changed.getClass() == state.getClass()) {
                            if (!pkg.equals(statusInsetPkg)) {
                                statusInsetPkg = pkg;
                                forceRelayoutBurst();
                            }
                            param.setResult(changed);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
            Xlog.i("statusbar", "状态栏自动沉浸 Hook 已安装");
        } catch (Throwable t) {
            Xlog.e("statusbar", "状态栏 Insets Hook 失败", t);
        }
    }

    private static Object modifyStatusBars(Object state) throws Exception {
        Class<?> c = state.getClass();
        java.lang.reflect.Constructor<?> ctor = c.getDeclaredConstructor(c, boolean.class);
        ctor.setAccessible(true);
        Object copy = ctor.newInstance(state, Boolean.TRUE);
        java.lang.reflect.Method sourceSize = c.getDeclaredMethod("sourceSize");
        sourceSize.setAccessible(true);
        java.lang.reflect.Method sourceAt = c.getDeclaredMethod("sourceAt", int.class);
        sourceAt.setAccessible(true);
        int size = ((Integer) sourceSize.invoke(copy)).intValue();
        int statusType = statusType();
        boolean changed = false;
        for (int i = 0; i < size; i++) {
            Object src = sourceAt.invoke(copy, Integer.valueOf(i));
            if (src == null) continue;
            java.lang.reflect.Method getType = src.getClass().getMethod("getType");
            if (((Integer) getType.invoke(src)).intValue() != statusType) continue;
            java.lang.reflect.Method setFrame =
                    src.getClass().getDeclaredMethod("setFrame", Rect.class);
            setFrame.setAccessible(true);
            setFrame.invoke(src, new Rect(0, 0, 0, 0));
            changed = true;
        }
        return changed ? copy : null;
    }

    private static int statusType() throws Exception {
        Class<?> type = Class.forName("android.view.WindowInsets$Type");
        java.lang.reflect.Method m = type.getDeclaredMethod("statusBars");
        m.setAccessible(true);
        return ((Integer) m.invoke(null)).intValue();
    }

    private static int navType() throws Exception {
        if (navType >= 0) return navType;
        Class<?> type = Class.forName("android.view.WindowInsets$Type");
        java.lang.reflect.Method m = type.getDeclaredMethod("navigationBars");
        m.setAccessible(true);
        navType = ((Integer) m.invoke(null)).intValue();
        return navType;
    }

    private static boolean isLandscape() {
        try {
            Resources r = Resources.getSystem();
            Configuration c = r.getConfiguration();
            if (c.screenWidthDp > 0 && c.screenHeightDp > 0) {
                return c.screenWidthDp > c.screenHeightDp;
            }
            return c.orientation == Configuration.ORIENTATION_LANDSCAPE;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * calculateDisplayCutoutForRotation(int rotation)
     *
     * 方向判定不能只看 rotation：自然方向是横屏的机器（平板/折叠内屏）rotation 0 就是横屏。
     * 这里优先读 DisplayContent 的初始显示宽高（自然方向、开机后稳定），
     * 避免 DisplayInfo 在旋转过程中字段不同步时把竖屏误判成横屏，
     * 导致转回竖屏后缺口也被抹掉。
     */
    private static boolean landscapeForRotation(XC_MethodHook.MethodHookParam param) {
        int rot;
        try {
            rot = ((Number) param.args[0]).intValue();
        } catch (Throwable t) {
            return isLandscape();
        }
        int nw = readIntField(param.thisObject, "mInitialDisplayWidth");
        int nh = readIntField(param.thisObject, "mInitialDisplayHeight");
        if (nw <= 0 || nh <= 0) {
            readNaturalSize(param.thisObject);
            nw = naturalW;
            nh = naturalH;
        }
        if (nw <= 0 || nh <= 0) {
            // 兜底：手机默认自然竖屏
            return rot == 1 || rot == 3;
        }
        boolean naturalLandscape = nw > nh;
        return naturalLandscape ? (rot == 0 || rot == 2) : (rot == 1 || rot == 3);
    }

    private static int readIntField(Object target, String name) {
        try {
            return ((Number) XposedHelpers.getObjectField(target, name)).intValue();
        } catch (Throwable t) {
            return 0;
        }
    }

    private static void readNaturalSize(Object displayContent) {
        try {
            Object info = XposedHelpers.getObjectField(displayContent, "mDisplayInfo");
            int w = ((Number) XposedHelpers.callMethod(info, "getNaturalWidth")).intValue();
            int h = ((Number) XposedHelpers.callMethod(info, "getNaturalHeight")).intValue();
            if (w > 0 && h > 0) {
                naturalW = w;
                naturalH = h;
            }
        } catch (Throwable ignored) {
        }
    }

    private static Class<?> findClass(String name, ClassLoader cl) {
        ClassLoader[] loaders = new ClassLoader[]{
                cl, ClassLoader.getSystemClassLoader(), CutoutFeatures.class.getClassLoader(), null};
        for (int i = 0; i < loaders.length; i++) {
            try {
                Class<?> c = Class.forName(name, false, loaders[i]);
                if (c != null) {
                    return c;
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static void writeDebug() {
        String text = "hook=" + rotateHooks + " rotateHook=" + rotateHooks
                + " hide=" + hideCutout + " only=" + onlySelected
                + " apps=" + selectedApps.size()
                + " receiver=" + receiverReady
                + " rotCalls=" + rotateCalls + " rotApplied=" + rotateApplied
                + " frameApplied=" + framesApplied + " land=" + landscapeNow
                + " natural=" + naturalW + "x" + naturalH;
        if (text.equals(lastDebug)) {
            return;
        }
        lastDebug = text;
        try {
            FileOutputStream out = new FileOutputStream(new File(CutoutClient.DEBUG_FILE));
            try {
                out.write(text.getBytes("UTF-8"));
            } finally {
                out.close();
            }
        } catch (Throwable ignored) {
        }
        try {
            Context c = sysCtx;
            if (c != null) {
                Settings.Global.putString(c.getContentResolver(), SETTING_DEBUG, text);
            }
        } catch (Throwable ignored) {
        }
    }

    /* ---------------- 状态同步 ---------------- */

    private static int readInt(String path, int def) {
        try {
            File f = new File(path);
            if (!f.canRead()) return def;
            BufferedReader r = new BufferedReader(new FileReader(f));
            try {
                String line = r.readLine();
                if (line == null) return def;
                return Integer.parseInt(line.trim());
            } finally {
                r.close();
            }
        } catch (Throwable t) {
            return def;
        }
    }

    private static boolean readState(String path) {
        try {
            File f = new File(path);
            if (!f.canRead()) {
                return false;
            }
            BufferedReader r = new BufferedReader(new FileReader(f));
            try {
                String line = r.readLine();
                return line != null && line.trim().startsWith("1");
            } finally {
                r.close();
            }
        } catch (Throwable t) {
            return false;
        }
    }

    private static Set<String> parseApps(String text) {
        Set<String> out = new HashSet<String>();
        if (text == null) {
            return out;
        }
        String[] parts = text.split("[,\\n\\r]+");
        for (int i = 0; i < parts.length; i++) {
            String p = parts[i].trim();
            if (p.length() > 0) {
                out.add(p);
            }
        }
        return out;
    }

    private static Set<String> readApps(String path) {
        try {
            File f = new File(path);
            if (!f.canRead()) {
                return new HashSet<String>();
            }
            BufferedReader r = new BufferedReader(new FileReader(f));
            StringBuilder sb = new StringBuilder();
            try {
                String line;
                while ((line = r.readLine()) != null) {
                    sb.append(line).append('\n');
                }
            } finally {
                r.close();
            }
            return parseApps(sb.toString());
        } catch (Throwable t) {
            return new HashSet<String>();
        }
    }

    private static void writeApps(String path, Set<String> apps) {
        try {
            StringBuilder sb = new StringBuilder();
            for (String p : apps) {
                if (sb.length() > 0) sb.append(',');
                sb.append(p);
            }
            File f = new File(path);
            FileOutputStream out = new FileOutputStream(f);
            try {
                out.write(sb.toString().getBytes("UTF-8"));
            } finally {
                out.close();
            }
            f.setReadable(true, false);
        } catch (Throwable t) {
            Xlog.d("cutout", "写名单失败 " + path + ": " + t);
        }
    }

    private static void writeInt(String path, int value) {
        try {
            File f = new File(path);
            FileOutputStream out = new FileOutputStream(f);
            try {
                out.write(String.valueOf(value).getBytes("UTF-8"));
            } finally {
                out.close();
            }
            f.setReadable(true, false);
        } catch (Throwable t) {
            Xlog.d("cutout", "写数值失败 " + path + ": " + t);
        }
    }

    private static void writeState(String path, boolean on) {
        try {
            File f = new File(path);
            FileOutputStream out = new FileOutputStream(f);
            try {
                out.write(on ? new byte[]{'1'} : new byte[]{'0'});
            } finally {
                out.close();
            }
            f.setReadable(true, false);
        } catch (Throwable t) {
            Xlog.d("cutout", "写状态失败 " + path + ": " + t);
        }
    }

    private static int readGlobal(String key, int def) {
        Context c = sysCtx;
        if (c == null) {
            return def;
        }
        try {
            return Settings.Global.getInt(c.getContentResolver(), key, def);
        } catch (Throwable t) {
            return def;
        }
    }

    private static void writeGlobal(String key, boolean on) {
        Context c = sysCtx;
        if (c == null) {
            return;
        }
        try {
            Settings.Global.putInt(c.getContentResolver(), key, on ? 1 : 0);
        } catch (Throwable t) {
            Xlog.d("cutout", "写 Settings.Global 失败 " + key + ": " + t);
        }
    }

    private static void startPoller() {
        Thread t = new Thread(new Runnable() {
            public void run() {
                int tick = 0;
                while (true) {
                    try {
                        tick++;
                        if (tick % 5 == 0) {
                            // 只在这个独立线程里写自检，避免在 WindowManager 持锁的
                            // cutout 调用路径里做 Settings/文件写入导致卡死。
                            writeDebug();
                        }
                        boolean h = new File(CutoutClient.HIDE_FILE).canRead()
                                ? readState(CutoutClient.HIDE_FILE)
                                : readGlobal(SETTING_HIDE, hideCutout ? 1 : 0) == 1;
                        if (h != hideCutout) {
                            hideCutout = h;
                            writeDebug();
                            Xlog.i("cutout", "状态同步 hide=" + h);
                        }
                        boolean o = new File(CutoutClient.CUTOUT_ONLY_FILE).canRead()
                                ? readState(CutoutClient.CUTOUT_ONLY_FILE)
                                : onlySelected;
                        Set<String> a = new File(CutoutClient.CUTOUT_APPS_FILE).canRead()
                                ? readApps(CutoutClient.CUTOUT_APPS_FILE)
                                : selectedApps;
                        if (o != onlySelected || !a.equals(selectedApps)) {
                            onlySelected = o;
                            selectedApps = a;
                            writeDebug();
                            Xlog.i("cutout", "名单同步 only=" + o + " apps=" + a.size());
                        }
                        if (tick % 5 == 1) {
                            Set<String> sa = readApps("/data/system/dsh_auto_statusbar_apps.txt");
                            sa.retainAll(readApps("/data/system/dsh_auto_apps.txt"));
                            if (!sa.equals(statusApps)) {
                                statusApps = sa;
                                Xlog.i("statusbar", "自动规则名单同步 " + sa.size());
                            }
                            int sd = Math.max(0, Math.min(30,
                                    readInt("/data/system/dsh_statusbar_delay", statusDelaySec)));
                            if (sd != statusDelaySec) {
                                statusDelaySec = sd;
                                Xlog.i("statusbar", "隐藏延迟同步 " + sd + "s");
                            }
                            boolean sg = readInt("/data/system/dsh_statusbar_global", 0) == 1;
                            if (sg != statusGlobal) {
                                statusGlobal = sg;
                                Xlog.i("statusbar", "全局状态栏 " + (sg ? "开启" : "关闭"));
                            }
                        }
                        int lift = readInt(CutoutClient.LIFT_FILE, liftHeightDp);
                        lift = Math.max(0, Math.min(24, lift));
                        if (lift != liftHeightDp) {
                            liftHeightDp = lift;
                            forceRelayoutBurst();
                            writeDebug();
                            Xlog.i("cutout", "抬高高度同步 " + lift + "dp");
                        }
                        try {
                            if (PerPageLift.takeChanged()) forceRelayoutBurst();
                        } catch (Throwable ignored) {
                        }
                    } catch (Throwable ignored) {
                    }
                    try {
                        Thread.sleep(1000L);
                    } catch (InterruptedException e) {
                        return;
                    }
                }
            }
        }, "PillCutoutPoll");
        t.setDaemon(true);
        t.start();
    }

    /**
     * 等 system_server 的 Context 就绪：读 Settings.Global 兜底、注册广播接收器、
     * 打开 dsh_cutout_debug 自检。以前这里没被调用，App 拨开关只能靠 root 写文件，
     * 没 root 时改完必须重启才可能生效，重启后又会因为读不到 prefs 而恢复关闭。
     */
    private static void startInit() {
        Thread t = new Thread(new Runnable() {
            public void run() {
                for (int i = 0; i < 120 && !receiverReady; i++) {
                    try {
                        Context ctx = systemContext();
                        if (ctx != null) {
                            sysCtx = ctx;
                            if (!new File(CutoutClient.HIDE_FILE).canRead()) {
                                int h = readGlobal(SETTING_HIDE, -1);
                                if (h >= 0) {
                                    hideCutout = h == 1;
                                }
                            }
                            register(ctx);
                            receiverReady = true;
                            writeDebug();
                            Xlog.i("cutout", "system_server 就绪 hide=" + hideCutout);
                            return;
                        }
                    } catch (Throwable ignored) {
                    }
                    try {
                        Thread.sleep(1000L);
                    } catch (InterruptedException e) {
                        return;
                    }
                }
            }
        }, "PillCutoutInit");
        t.setDaemon(true);
        t.start();
    }

    private static void register(Context ctx) {
        BroadcastReceiver rx = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (intent == null || !CutoutClient.ACTION.equals(intent.getAction())) {
                    return;
                }
                try {
                    if (intent.getBooleanExtra(PerPageLift.EXTRA_RELOAD, false)) {
                        PerPageLift.invalidate();
                        forceRelayoutBurst();
                    }
                } catch (Throwable ignored) {
                }
                hideCutout = intent.getBooleanExtra(CutoutClient.EXTRA_HIDE, hideCutout);
                onlySelected = intent.getBooleanExtra(CutoutClient.EXTRA_CUTOUT_ONLY,
                        onlySelected);
                String appsExtra = intent.getStringExtra(CutoutClient.EXTRA_CUTOUT_APPS);
                if (appsExtra != null) {
                    selectedApps = parseApps(appsExtra);
                    writeApps(CutoutClient.CUTOUT_APPS_FILE, selectedApps);
                }
                int lift = intent.getIntExtra(CutoutClient.EXTRA_LIFT, liftHeightDp);
                int oldLift = liftHeightDp;
                liftHeightDp = Math.max(0, Math.min(24, lift));
                writeInt(CutoutClient.LIFT_FILE, liftHeightDp);
                if (oldLift != liftHeightDp) forceRelayoutBurst();
                writeState(CutoutClient.HIDE_FILE, hideCutout);
                writeState(CutoutClient.CUTOUT_ONLY_FILE, onlySelected);
                writeGlobal(SETTING_HIDE, hideCutout);
                writeDebug();
                Xlog.i("cutout", "开关 hide=" + hideCutout + " only=" + onlySelected
                        + " apps=" + selectedApps.size());
                XposedBridge.log(TAG + " switch hide=" + hideCutout
                        + " only=" + onlySelected + " apps=" + selectedApps.size());
            }
        };
        IntentFilter filter = new IntentFilter(CutoutClient.ACTION);
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                ctx.registerReceiver(rx, filter, Context.RECEIVER_EXPORTED);
            } else {
                ctx.registerReceiver(rx, filter);
            }
        } catch (Throwable t) {
            try {
                ctx.registerReceiver(rx, filter);
            } catch (Throwable t2) {
                Xlog.d("cutout", "注册广播失败: " + t2);
            }
        }
    }

    private static Context systemContext() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object thread = XposedHelpers.callStaticMethod(at, "currentActivityThread");
            if (thread != null) {
                Context ctx = (Context) XposedHelpers.callMethod(thread, "getSystemContext");
                // 必须用 system_server 的 android 包上下文；systemui 上下文注册广播会
                // 触发 "caller package android is not running in ... systemui" 的 SecurityException。
                if (ctx != null && "android".equals(ctx.getPackageName())) {
                    return ctx;
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            // system_server 早期 currentActivityThread 可能还没设好；
            // AppGlobals 里的初始 Application 就是 android 包的系统上下文。
            Class<?> ag = Class.forName("android.app.AppGlobals");
            Object app = XposedHelpers.callStaticMethod(ag, "getInitialApplication");
            if (app instanceof Context) {
                Context ctx = (Context) app;
                if ("android".equals(ctx.getPackageName())) {
                    return ctx;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }
}
