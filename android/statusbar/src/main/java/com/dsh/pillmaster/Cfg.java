package com.dsh.pillmaster;

import android.content.Intent;
import android.content.SharedPreferences;

/** 全部可调项。字段名与 SharedPreferences key 一致，方便跨进程传递。 */
public final class Cfg {

    /** 手势提示线显示控制：始终显示 / 自动隐藏 / 始终隐藏。 */
    public static final int SHOW_ALWAYS = 0;
    public static final int SHOW_AUTO = 1;
    public static final int SHOW_HIDE = 2;

    /** 小白条颜色：沿用系统自动反色 / 固定白色 / 固定黑色。 */
    public static final int PILL_AUTO = 0;
    /** 1 = 取色（自选颜色，存在 pillCustomColor）。 */
    public static final int PILL_CUSTOM = 1;

    public boolean enabled = false;
    public int showMode = SHOW_AUTO;
    public int pillColor = PILL_AUTO;
    /** 取色模式下的颜色（ARGB，alpha 由不透明度单独控制）。 */
    public int pillCustomColor = 0xFFFFFFFF;
    public int alpha = 100;
    public int lenScale = 100;
    public int thickScale = 100;
    /** 小白条高度（dp，0 = 沿用旧的粗细百分比）。 */
    public int handleHeightDp = 5;
    /** 小白条段数：1 = 单段，3 = 三段式。 */
    public int pillSegments = 1;
    /** 状态栏自动隐藏延迟（秒，0 = 立即）。 */
    public int statusBarHideDelaySec = 3;
    public boolean statusBarShowOnHandle = true;
    public boolean statusBarShowOnNotify = true;
    public boolean statusBarKeepOnMedia = true;
    public boolean statusBarHideGlobal = false;
    /** 三段式中间段相对长度（百分比权重；两边自动等分剩余）。 */
    public int segMiddle = 100;
    /** 三段式段间间隔（dp）。 */
    public int segGapDp = 3;
    /** 小白条上下偏移（dp，负值上移）。 */
    public int handleOffsetDp = 0;
    /** 小白条背景垫高高度（dp，0 = 0dp，不再跟随系统）。 */
    public int liftHeightDp = 15;

    /** 触摸底部手势区域时临时显示（时长由 autoHideMs 控制）。 */
    public boolean touchReveal = true;
    /** 切换 Activity 时重新计时（关闭后只有切换应用才重新计时）。 */
    public boolean autoHideOnActivity = true;
    /** 自动隐藏 / 触摸唤醒的显示时长（ms）。 */
    public int autoHideMs = 3000;
    /** 触摸唤醒范围：距屏幕底部多少 dp 内的触摸才算手势区（原来写死 64dp，容易误触）。 */
    public int wakeZoneDp = 24;



    /** 状态栏网速图标自定义。 */
    public boolean netEnabled = false;
    public int netStyle = 1;       // 1 默认 / 2 双行 / 3 单行
    public int netIndicator = 2;   // 1 无 / 2 箭头 / 3 圆点
    public int netLowLevel = 1;    // KB/s
    public boolean netHideSlow = false;
    public boolean netHideUnit = false;
    public int netAlign = 1;       // 1 默认 / 2 左 / 3 中 / 4 右
    public boolean netBold = false;
    /** 是否在移动网络面板显示 5G 开关。 */
    public boolean fiveGEnabled = false;
    /** 是否强制允许小窗（清空 MIUI 黑名单）。 */
    public boolean freeformEnabled = false;
    /** 网速文字粗细：0 = 常规（400），100 = 最粗（900）。 */
    public int netWeightPct = 0;
    public int netFontSize = 13;
    public int netFixedWidth = 10;
    public int netMarginLeft = 0;
    public int netMarginRight = 0;
    public int netOffsetY = 8;
    public boolean netClockStyle = false;

    /** 在系统设置首页显示本模块入口。 */
    public boolean settingsEntry = true;
    /** 隐藏桌面图标（activity-alias 禁用）。 */
    public boolean hideLauncherIcon = false;

    /** 横屏时隐藏屏幕缺口（挖孔）。 */
    public boolean hideCutout = false;
    /** 屏幕缺口只对名单内的应用生效。 */
    public boolean cutoutOnly = false;
    /** 屏幕缺口名单（逗号分隔包名）。 */
    public String cutoutApps = "";

    /** 滑动跟随动画。 */
    public boolean motion = true;
    public int motionHoldMs = 260;
    public int motionScale = 50;
    public int motionRangeDp = 6;
    public int motionReturn = 100;

    public String exceptions = "";
    public boolean exceptionsIsWhite = false;

    public boolean debug = false;
    public boolean tintEnabled = true;
    public boolean tintForce = false;
    /** HyperOS 4 / Android 17 新导航栏适配。 */
    public boolean hyperos4 = true;
    /** 澎湃3 兼容总开关：控制仅在 HyperOS 3 上需要的额外 Hook。 */
    public boolean h3Compat = true;
    /** 安全模式：停用 system_server 的侵入式 Hook（重启手机生效）。 */
    public boolean safeMode = false;


    public static Cfg defaults() {
        return new Cfg();
    }

    public static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    public static int clamp(int v, int lo, int hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    public Cfg copy() {
        Cfg c = new Cfg();
        c.enabled = enabled;
        c.showMode = showMode;
        c.pillColor = pillColor;
        c.pillCustomColor = pillCustomColor;
        c.alpha = alpha;
        c.lenScale = lenScale;
        c.thickScale = thickScale;
        c.handleHeightDp = handleHeightDp;
        c.pillSegments = pillSegments;
        c.statusBarHideDelaySec = statusBarHideDelaySec;
        c.statusBarShowOnHandle = statusBarShowOnHandle;
        c.statusBarShowOnNotify = statusBarShowOnNotify;
        c.statusBarKeepOnMedia = statusBarKeepOnMedia;
        c.statusBarHideGlobal = statusBarHideGlobal;
        c.segMiddle = segMiddle;
        c.segGapDp = segGapDp;
        c.handleOffsetDp = handleOffsetDp;
        c.liftHeightDp = liftHeightDp;
        c.touchReveal = touchReveal;
        c.autoHideOnActivity = autoHideOnActivity;
        c.autoHideMs = autoHideMs;
        c.wakeZoneDp = wakeZoneDp;
        c.netEnabled = netEnabled;
        c.netStyle = netStyle;
        c.netIndicator = netIndicator;
        c.netLowLevel = netLowLevel;
        c.netHideSlow = netHideSlow;
        c.netHideUnit = netHideUnit;
        c.netAlign = netAlign;
        c.netBold = netBold;
        c.fiveGEnabled = fiveGEnabled;
        c.freeformEnabled = freeformEnabled;
        c.netWeightPct = netWeightPct;
        c.netFontSize = netFontSize;
        c.netFixedWidth = netFixedWidth;
        c.netMarginLeft = netMarginLeft;
        c.netMarginRight = netMarginRight;
        c.netOffsetY = netOffsetY;
        c.netClockStyle = netClockStyle;
        c.settingsEntry = settingsEntry;
        c.hideLauncherIcon = hideLauncherIcon;
        c.hideCutout = hideCutout;
        c.cutoutOnly = cutoutOnly;
        c.cutoutApps = cutoutApps;
        c.motion = motion;
        c.motionHoldMs = motionHoldMs;
        c.motionScale = motionScale;
        c.motionRangeDp = motionRangeDp;
        c.motionReturn = motionReturn;
        c.exceptions = exceptions;
        c.exceptionsIsWhite = exceptionsIsWhite;
        c.debug = debug;
        c.tintEnabled = tintEnabled;
        c.tintForce = tintForce;
        c.hyperos4 = hyperos4;
        c.h3Compat = h3Compat;
        c.safeMode = safeMode;
        return c;
    }

    public boolean inExceptions(String pkg) {
        if (pkg == null || pkg.length() == 0) {
            return false;
        }
        String list = exceptions;
        if (list == null || list.trim().length() == 0) {
            return false;
        }
        String[] parts = list.split(",");
        for (String p : parts) {
            String t = p.trim();
            if (t.length() > 0 && t.equals(pkg)) {
                return true;
            }
        }
        return false;
    }

    /** 这个前台包是否还需要接管小白条。 */
    public boolean shouldTouch(String pkg) {
        if (!enabled) {
            return false;
        }
        if (pkg == null || pkg.length() == 0) {
            return true;
        }
        boolean hit = inExceptions(pkg);
        return exceptionsIsWhite ? hit : !hit;
    }

    public void read(SharedPreferences sp) {
        enabled = sp.getBoolean("enabled", enabled);
        // 旧版 style=0 隐藏 / style=1 动态；迁移到新的三态显示控制
        int oldStyle = sp.getInt("style", 1);
        showMode = clamp(sp.getInt("showMode", oldStyle == 0 ? SHOW_HIDE : SHOW_AUTO), SHOW_ALWAYS, SHOW_HIDE);
        int pc = sp.getInt("pillColor", 0);
        if (pc >= 2) {
            // 旧版「黑色」
            pillColor = PILL_CUSTOM;
            pillCustomColor = 0xFF000000;
        } else if (pc == 1) {
            // 旧版「白色」或新版「取色」，优先读已保存的自定义颜色
            pillColor = PILL_CUSTOM;
            pillCustomColor = sp.getInt("pillCustomColor", 0xFFFFFFFF);
        } else {
            pillColor = PILL_AUTO;
        }
        alpha = clamp(sp.getInt("alpha", alpha), 1, 120);
        lenScale = clamp(sp.getInt("lenScale", lenScale), 40, 240);
        thickScale = clamp(sp.getInt("thickScale", thickScale), 40, 200);
        handleHeightDp = clamp(sp.getInt("handleHeightDp", handleHeightDp), 2, 16);
        pillSegments = clamp(sp.getInt("pillSegments", pillSegments), 1, 3) == 3 ? 3 : 1;
        statusBarHideDelaySec = clamp(sp.getInt("statusBarHideDelaySec", statusBarHideDelaySec), 0, 30);
        statusBarShowOnHandle = sp.getBoolean("statusBarShowOnHandle", statusBarShowOnHandle);
        statusBarShowOnNotify = sp.getBoolean("statusBarShowOnNotify", statusBarShowOnNotify);
        statusBarKeepOnMedia = sp.getBoolean("statusBarKeepOnMedia", statusBarKeepOnMedia);
        statusBarHideGlobal = sp.getBoolean("statusBarHideGlobal", statusBarHideGlobal);
        segMiddle = clamp(sp.getInt("segMiddle", segMiddle), 20, 200);
        segGapDp = clamp(sp.getInt("segGapDp", segGapDp), 0, 20);
        handleOffsetDp = clamp(sp.getInt("handleOffsetDp", handleOffsetDp), -5, 5);
        liftHeightDp = clamp(sp.getInt("liftHeightDp", liftHeightDp), 0, 24);
        touchReveal = sp.getBoolean("touchReveal", touchReveal);
        autoHideOnActivity = sp.getBoolean("autoHideOnActivity", autoHideOnActivity);
        autoHideMs = clamp(sp.getInt("autoHideMs", autoHideMs), 500, 10000);
        wakeZoneDp = clamp(sp.getInt("wakeZoneDp", wakeZoneDp), 8, 64);
        netEnabled = sp.getBoolean("netEnabled", netEnabled);
        netStyle = sp.getInt("netStyle", netStyle);
        netIndicator = sp.getInt("netIndicator", netIndicator);
        netLowLevel = sp.getInt("netLowLevel", netLowLevel);
        netHideSlow = sp.getBoolean("netHideSlow", netHideSlow);
        netHideUnit = sp.getBoolean("netHideUnit", netHideUnit);
        netAlign = sp.getInt("netAlign", netAlign);
        netBold = sp.getBoolean("netBold", netBold);
        fiveGEnabled = sp.getBoolean("fiveGEnabled", fiveGEnabled);
        freeformEnabled = sp.getBoolean("freeformEnabled", freeformEnabled);
        netWeightPct = clamp(sp.getInt("netWeightPct", netBold ? 60 : netWeightPct), 0, 100);
        netFontSize = sp.getInt("netFontSize", netFontSize);
        netFontSize = Cfg.clamp(netFontSize, 8, 30);
        netFixedWidth = sp.getInt("netFixedWidth", netFixedWidth);
        netMarginLeft = sp.getInt("netMarginLeft", netMarginLeft);
        netMarginRight = sp.getInt("netMarginRight", netMarginRight);
        netOffsetY = sp.getInt("netOffsetY", netOffsetY);
        netClockStyle = sp.getBoolean("netClockStyle", netClockStyle);
        netStyle = Cfg.clamp(netStyle, 1, 3);
        netIndicator = Cfg.clamp(netIndicator, 1, 3);
        netAlign = Cfg.clamp(netAlign, 1, 4);
        netFontSize = Cfg.clamp(netFontSize, 8, 30);
        netFixedWidth = Cfg.clamp(netFixedWidth, 0, 100);
        netOffsetY = Cfg.clamp(netOffsetY, 0, 16);
        settingsEntry = sp.getBoolean("settingsEntry", settingsEntry);
        hideLauncherIcon = sp.getBoolean("hideLauncherIcon", hideLauncherIcon);
        hideCutout = sp.getBoolean("hideCutout", hideCutout);
        cutoutOnly = sp.getBoolean("cutoutOnly", cutoutOnly);
        cutoutApps = sp.getString("cutoutApps", cutoutApps);
        motion = sp.getBoolean("motion", motion);
        motionHoldMs = clamp(sp.getInt("motionHoldMs", motionHoldMs), 0, 2000);
        motionScale = clamp(sp.getInt("motionScale", motionScale), 0, 150);
        motionRangeDp = clamp(sp.getInt("motionRangeDp", motionRangeDp), 0, 6);
        motionReturn = clamp(sp.getInt("motionReturn", motionReturn), 25, 400);
        exceptions = sp.getString("exceptions", exceptions);
        exceptionsIsWhite = sp.getBoolean("exceptionsIsWhite", exceptionsIsWhite);
        debug = sp.getBoolean("debug", debug);
        tintEnabled = sp.getBoolean("tintEnabled", tintEnabled);
        tintForce = sp.getBoolean("tintForce", tintForce);
        hyperos4 = sp.getBoolean("hyperos4", hyperos4);
        h3Compat = sp.getBoolean("h3Compat", h3Compat);
        safeMode = sp.getBoolean("safeMode", safeMode);
        // 2.0.6 起取消「全部应用」，只认勾选的
        if (exceptions == null) {
            exceptions = "";
        }
        // 模块总开关由 LSPosed 作用域决定
        enabled = true;
    }

    public void write(SharedPreferences.Editor e) {
        e.putBoolean("enabled", enabled);
        e.putInt("showMode", showMode);
        e.putInt("pillColor", pillColor);
        e.putInt("pillCustomColor", pillCustomColor);
        e.putInt("alpha", alpha);
        e.putInt("lenScale", lenScale);
        e.putInt("thickScale", thickScale);
        e.putInt("handleHeightDp", handleHeightDp);
        e.putInt("pillSegments", pillSegments);
        e.putInt("statusBarHideDelaySec", statusBarHideDelaySec);
        e.putBoolean("statusBarShowOnHandle", statusBarShowOnHandle);
        e.putBoolean("statusBarShowOnNotify", statusBarShowOnNotify);
        e.putBoolean("statusBarKeepOnMedia", statusBarKeepOnMedia);
        e.putBoolean("statusBarHideGlobal", statusBarHideGlobal);
        e.putInt("segMiddle", segMiddle);
        e.putInt("segGapDp", segGapDp);
        e.putInt("handleOffsetDp", handleOffsetDp);
        e.putInt("liftHeightDp", liftHeightDp);
        e.putBoolean("touchReveal", touchReveal);
        e.putBoolean("autoHideOnActivity", autoHideOnActivity);
        e.putInt("autoHideMs", autoHideMs);
        e.putInt("wakeZoneDp", wakeZoneDp);
        e.putBoolean("netEnabled", netEnabled);
        e.putInt("netStyle", netStyle);
        e.putInt("netIndicator", netIndicator);
        e.putInt("netLowLevel", netLowLevel);
        e.putBoolean("netHideSlow", netHideSlow);
        e.putBoolean("netHideUnit", netHideUnit);
        e.putInt("netAlign", netAlign);
        e.putBoolean("netBold", netBold);
        e.putBoolean("fiveGEnabled", fiveGEnabled);
        e.putBoolean("freeformEnabled", freeformEnabled);
        e.putInt("netWeightPct", netWeightPct);
        e.putInt("netFontSize", netFontSize);
        e.putInt("netFixedWidth", netFixedWidth);
        e.putInt("netMarginLeft", netMarginLeft);
        e.putInt("netMarginRight", netMarginRight);
        e.putInt("netOffsetY", netOffsetY);
        e.putBoolean("netClockStyle", netClockStyle);
        e.putBoolean("settingsEntry", settingsEntry);
        e.putBoolean("hideLauncherIcon", hideLauncherIcon);
        e.putBoolean("hideCutout", hideCutout);
        e.putBoolean("cutoutOnly", cutoutOnly);
        e.putString("cutoutApps", cutoutApps);
        e.putBoolean("motion", motion);
        e.putInt("motionHoldMs", motionHoldMs);
        e.putInt("motionScale", motionScale);
        e.putInt("motionRangeDp", motionRangeDp);
        e.putInt("motionReturn", motionReturn);
        e.putString("exceptions", exceptions);
        e.putBoolean("exceptionsIsWhite", exceptionsIsWhite);
        e.putBoolean("debug", debug);
        e.putBoolean("tintEnabled", tintEnabled);
        e.putBoolean("tintForce", tintForce);
        e.putBoolean("hyperos4", hyperos4);
        e.putBoolean("h3Compat", h3Compat);
        e.putBoolean("safeMode", safeMode);
    }

    public void putTo(Intent i) {
        i.putExtra("enabled", enabled);
        i.putExtra("showMode", showMode);
        i.putExtra("pillColor", pillColor);
        i.putExtra("pillCustomColor", pillCustomColor);
        i.putExtra("alpha", alpha);
        i.putExtra("lenScale", lenScale);
        i.putExtra("thickScale", thickScale);
        i.putExtra("handleHeightDp", handleHeightDp);
        i.putExtra("pillSegments", pillSegments);
        i.putExtra("statusBarHideDelaySec", statusBarHideDelaySec);
        i.putExtra("statusBarShowOnHandle", statusBarShowOnHandle);
        i.putExtra("statusBarShowOnNotify", statusBarShowOnNotify);
        i.putExtra("statusBarKeepOnMedia", statusBarKeepOnMedia);
        i.putExtra("statusBarHideGlobal", statusBarHideGlobal);
        i.putExtra("segMiddle", segMiddle);
        i.putExtra("segGapDp", segGapDp);
        i.putExtra("handleOffsetDp", handleOffsetDp);
        i.putExtra("liftHeightDp", liftHeightDp);
        i.putExtra("touchReveal", touchReveal);
        i.putExtra("autoHideOnActivity", autoHideOnActivity);
        i.putExtra("autoHideMs", autoHideMs);
        i.putExtra("wakeZoneDp", wakeZoneDp);
        i.putExtra("netEnabled", netEnabled);
        i.putExtra("netStyle", netStyle);
        i.putExtra("netIndicator", netIndicator);
        i.putExtra("netLowLevel", netLowLevel);
        i.putExtra("netHideSlow", netHideSlow);
        i.putExtra("netHideUnit", netHideUnit);
        i.putExtra("netAlign", netAlign);
        i.putExtra("netBold", netBold);
        i.putExtra("fiveGEnabled", fiveGEnabled);
        i.putExtra("freeformEnabled", freeformEnabled);
        i.putExtra("netWeightPct", netWeightPct);
        i.putExtra("netFontSize", netFontSize);
        i.putExtra("netFixedWidth", netFixedWidth);
        i.putExtra("netMarginLeft", netMarginLeft);
        i.putExtra("netMarginRight", netMarginRight);
        i.putExtra("netOffsetY", netOffsetY);
        i.putExtra("netClockStyle", netClockStyle);
        i.putExtra("settingsEntry", settingsEntry);
        i.putExtra("hideLauncherIcon", hideLauncherIcon);
        i.putExtra("hideCutout", hideCutout);
        i.putExtra("cutoutOnly", cutoutOnly);
        i.putExtra("cutoutApps", cutoutApps);
        i.putExtra("motion", motion);
        i.putExtra("motionHoldMs", motionHoldMs);
        i.putExtra("motionScale", motionScale);
        i.putExtra("motionRangeDp", motionRangeDp);
        i.putExtra("motionReturn", motionReturn);
        i.putExtra("exceptions", exceptions);
        i.putExtra("exceptionsIsWhite", exceptionsIsWhite);
        i.putExtra("debug", debug);
        i.putExtra("tintEnabled", tintEnabled);
        i.putExtra("tintForce", tintForce);
        i.putExtra("hyperos4", hyperos4);
        i.putExtra("h3Compat", h3Compat);
        i.putExtra("safeMode", safeMode);
    }

    public static Cfg fromIntent(Intent i, Cfg base) {
        Cfg c = base == null ? new Cfg() : base.copy();
        c.enabled = i.getBooleanExtra("enabled", c.enabled);
        c.showMode = clamp(i.getIntExtra("showMode", c.showMode), SHOW_ALWAYS, SHOW_HIDE);
        c.pillColor = clamp(i.getIntExtra("pillColor", c.pillColor), PILL_AUTO, PILL_CUSTOM);
        c.pillCustomColor = i.getIntExtra("pillCustomColor", c.pillCustomColor);
        c.alpha = clamp(i.getIntExtra("alpha", c.alpha), 1, 120);
        c.lenScale = clamp(i.getIntExtra("lenScale", c.lenScale), 40, 240);
        c.thickScale = clamp(i.getIntExtra("thickScale", c.thickScale), 40, 200);
        c.handleHeightDp = clamp(i.getIntExtra("handleHeightDp", c.handleHeightDp), 2, 16);
        c.pillSegments = clamp(i.getIntExtra("pillSegments", c.pillSegments), 1, 3) == 3 ? 3 : 1;
        c.statusBarHideDelaySec = clamp(i.getIntExtra("statusBarHideDelaySec", c.statusBarHideDelaySec), 0, 30);
        c.statusBarShowOnHandle = i.getBooleanExtra("statusBarShowOnHandle", c.statusBarShowOnHandle);
        c.statusBarShowOnNotify = i.getBooleanExtra("statusBarShowOnNotify", c.statusBarShowOnNotify);
        c.statusBarKeepOnMedia = i.getBooleanExtra("statusBarKeepOnMedia", c.statusBarKeepOnMedia);
        c.statusBarHideGlobal = i.getBooleanExtra("statusBarHideGlobal", c.statusBarHideGlobal);
        c.segMiddle = clamp(i.getIntExtra("segMiddle", c.segMiddle), 20, 200);
        c.segGapDp = clamp(i.getIntExtra("segGapDp", c.segGapDp), 0, 20);
        c.handleOffsetDp = clamp(i.getIntExtra("handleOffsetDp", c.handleOffsetDp), -5, 5);
        c.liftHeightDp = clamp(i.getIntExtra("liftHeightDp", c.liftHeightDp), 0, 24);
        c.touchReveal = i.getBooleanExtra("touchReveal", c.touchReveal);
        c.autoHideOnActivity = i.getBooleanExtra("autoHideOnActivity", c.autoHideOnActivity);
        c.autoHideMs = clamp(i.getIntExtra("autoHideMs", c.autoHideMs), 500, 10000);
        c.netEnabled = i.getBooleanExtra("netEnabled", c.netEnabled);
        c.netStyle = i.getIntExtra("netStyle", c.netStyle);
        c.netIndicator = i.getIntExtra("netIndicator", c.netIndicator);
        c.netLowLevel = i.getIntExtra("netLowLevel", c.netLowLevel);
        c.netHideSlow = i.getBooleanExtra("netHideSlow", c.netHideSlow);
        c.netHideUnit = i.getBooleanExtra("netHideUnit", c.netHideUnit);
        c.netAlign = i.getIntExtra("netAlign", c.netAlign);
        c.netBold = i.getBooleanExtra("netBold", c.netBold);
        c.fiveGEnabled = i.getBooleanExtra("fiveGEnabled", c.fiveGEnabled);
        c.freeformEnabled = i.getBooleanExtra("freeformEnabled", c.freeformEnabled);
        c.netWeightPct = clamp(i.getIntExtra("netWeightPct", c.netWeightPct), 0, 100);
        c.netFontSize = i.getIntExtra("netFontSize", c.netFontSize);
        c.netFixedWidth = i.getIntExtra("netFixedWidth", c.netFixedWidth);
        c.netMarginLeft = i.getIntExtra("netMarginLeft", c.netMarginLeft);
        c.netMarginRight = i.getIntExtra("netMarginRight", c.netMarginRight);
        c.netOffsetY = i.getIntExtra("netOffsetY", c.netOffsetY);
        c.netClockStyle = i.getBooleanExtra("netClockStyle", c.netClockStyle);
        c.settingsEntry = i.getBooleanExtra("settingsEntry", c.settingsEntry);
        c.hideLauncherIcon = i.getBooleanExtra("hideLauncherIcon", c.hideLauncherIcon);
        c.hideCutout = i.getBooleanExtra("hideCutout", c.hideCutout);
        c.cutoutOnly = i.getBooleanExtra("cutoutOnly", c.cutoutOnly);
        c.cutoutApps = i.getStringExtra("cutoutApps") == null ? c.cutoutApps : i.getStringExtra("cutoutApps");
        c.motion = i.getBooleanExtra("motion", c.motion);
        c.motionHoldMs = clamp(i.getIntExtra("motionHoldMs", c.motionHoldMs), 0, 2000);
        c.motionScale = clamp(i.getIntExtra("motionScale", c.motionScale), 0, 150);
        c.motionRangeDp = clamp(i.getIntExtra("motionRangeDp", c.motionRangeDp), 0, 6);
        c.motionReturn = clamp(i.getIntExtra("motionReturn", c.motionReturn), 25, 400);
        String ex = i.getStringExtra("exceptions");
        c.exceptions = ex == null ? c.exceptions : ex;
        c.exceptionsIsWhite = i.getBooleanExtra("exceptionsIsWhite", c.exceptionsIsWhite);
        c.debug = i.getBooleanExtra("debug", c.debug);
        c.tintEnabled = i.getBooleanExtra("tintEnabled", c.tintEnabled);
        c.tintForce = i.getBooleanExtra("tintForce", c.tintForce);
        c.hyperos4 = i.getBooleanExtra("hyperos4", c.hyperos4);
        c.h3Compat = i.getBooleanExtra("h3Compat", c.h3Compat);
        c.safeMode = i.getBooleanExtra("safeMode", c.safeMode);
        return c;
    }
}