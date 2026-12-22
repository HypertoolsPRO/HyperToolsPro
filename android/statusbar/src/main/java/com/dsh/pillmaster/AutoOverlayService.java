package com.dsh.pillmaster;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 活动悬浮窗：常驻显示当前前台 Activity，并允许直接给这个 Activity 写样式。
 * 只读 /data/system 下的名单和样式文件，写回 dsh_auto_act_style.json；
 * 真正的注入仍然由 system_server 里的 AutoRulesHook 完成。
 */
public final class AutoOverlayService extends Service {

    public static final String ACTION_STOP = "io.github.hypertoolspro.STOP_AUTO_OVERLAY";
    private static final String CHANNEL = "dsh_auto_overlay";
    private static final int NOTIFY_ID = 2107;
    private static final String ACT_STYLE = "/data/system/dsh_auto_act_style.json";
    private static final String APP_STYLE = "/data/system/dsh_auto_app_style.json";
    private static final String APPS = "/data/system/dsh_auto_apps.txt";
    private static final String STATUS_HIDE = "/data/system/dsh_auto_statusbar_apps.txt";

    private static volatile boolean running;

    private WindowManager wm;
    private WindowManager.LayoutParams lp;
    private LinearLayout card;
    private TextView title;
    private TextView activity;
    private TextView pkgText;
    private TextView status;
    private TextView selectBtn;
    private android.widget.CheckBox statusCb;
    private boolean statusCbUpdating;
    private LinearLayout appChips;
    private LinearLayout chips;
    private TextView reload;

    private String curPkg = "";
    private String curAct = "";
    private String curStyle = "";
    private String curAppStyle = "";
    private String lastKey = "";
    private Set<String> selected = new LinkedHashSet<String>();
    private Set<String> statusHideApps = new LinkedHashSet<String>();
    private boolean statusGlobal;
    private boolean autoGlobal;
    private boolean autoExcludeSystem = true;
    private JSONObject cachedActStyles = new JSONObject();
    private JSONObject cachedAppStyles = new JSONObject();
    private long lastCacheAt;

    private final Pattern compPattern = Pattern.compile(
            "([A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)+)/([A-Za-z0-9_.$]+)");

    public static boolean isRunning() {
        return running;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        running = true;
        startForegroundSafe();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!Settings.canDrawOverlays(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (card == null) showOverlay();
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        running = false;
        if (logcat != null) {
            try {
                logcat.destroy();
            } catch (Throwable ignored) {
            }
            logcat = null;
        }
        if (card != null && wm != null) {
            try {
                wm.removeView(card);
            } catch (Throwable ignored) {
            }
        }
        card = null;
        try {
            stopForeground(true);
        } catch (Throwable ignored) {
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void startForegroundSafe() {
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                if (nm != null && nm.getNotificationChannel(CHANNEL) == null) {
                    NotificationChannel ch = new NotificationChannel(
                            CHANNEL, ModuleText.tr("活动悬浮窗"), NotificationManager.IMPORTANCE_LOW);
                    ch.setShowBadge(false);
                    nm.createNotificationChannel(ch);
                }
            }
            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(this, CHANNEL)
                    : new Notification.Builder(this);
            b.setSmallIcon(R.mipmap.ic_launcher)
                    .setContentTitle(ModuleText.tr("活动悬浮窗"))
                    .setContentText(ModuleText.tr("显示当前 Activity，可直接设置样式"))
                    .setOngoing(true);
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIFY_ID, b.build(),
                        android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(NOTIFY_ID, b.build());
            }
        } catch (Throwable ignored) {
        }
    }

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void showOverlay() {
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        if (wm == null) {
            stopSelf();
            return;
        }
        card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(12), dp(14), dp(10));
        card.setBackground(rounded(0xF21B1B1D, 0x33FFFFFF, 18));
        card.setMinimumWidth(dp(300));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        title = text(ModuleText.tr("等待前台应用"), 14f, Color.WHITE, true);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView close = text("×", 22f, 0xFFFFFFFF, false);
        close.setGravity(Gravity.CENTER);
        close.setIncludeFontPadding(false);
        close.setPadding(0, 0, 0, dp(2));
        close.setBackground(rounded(0x2AFFFFFF, 0x00000000, 17));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(dp(34), dp(34));
        clp.leftMargin = dp(10);
        close.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                stopSelf();
            }
        });
        head.addView(close, clp);
        card.addView(head);

        activity = text(ModuleText.tr("打开一个已勾选的应用"), 12.5f, 0xFF9AD0FF, true);
        activity.setPadding(0, dp(4), 0, 0);
        activity.setSingleLine(true);
        activity.setEllipsize(android.text.TextUtils.TruncateAt.END);
        card.addView(activity);

        pkgText = text("", 9.5f, 0x88FFFFFF, false);
        pkgText.setSingleLine(true);
        card.addView(pkgText);

        selectBtn = text(ModuleText.tr("☐ 勾选此应用（加入自动规则）"), 11f, 0xFF6FB4FF, true);
        selectBtn.setGravity(Gravity.CENTER_VERTICAL);
        selectBtn.setSingleLine(true);
        selectBtn.setPadding(dp(10), 0, dp(10), 0);
        selectBtn.setBackground(rounded(0x1FFFFFFF, 0x33FFFFFF, 10));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, dp(34));
        slp.topMargin = dp(8);
        selectBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                toggleSelected();
            }
        });
        card.addView(selectBtn, slp);

        statusCb = new android.widget.CheckBox(this);
        statusCb.setText(ModuleText.tr("状态栏自动隐藏（仅此应用）"));
        statusCb.setTextSize(10f);
        statusCb.setTextColor(0xCCFFFFFF);
        statusCb.setPadding(0, dp(6), 0, 0);
        statusCb.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(android.widget.CompoundButton buttonView, boolean isChecked) {
                if (!statusCbUpdating) toggleStatusHide(isChecked);
            }
        });
        card.addView(statusCb);

        TextView appTitle = text(ModuleText.tr("应用样式（整个 App）"), 9.5f, 0x99FFFFFF, true);
        appTitle.setPadding(0, dp(8), 0, 0);
        card.addView(appTitle);
        appChips = new LinearLayout(this);
        appChips.setOrientation(LinearLayout.VERTICAL);
        appChips.setPadding(0, dp(4), 0, 0);
        card.addView(appChips);

        TextView actTitle = text(ModuleText.tr("当前活动（当前页面）"), 9.5f, 0x99FFFFFF, true);
        actTitle.setPadding(0, dp(7), 0, 0);
        card.addView(actTitle);
        chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.VERTICAL);
        chips.setPadding(0, dp(4), 0, 0);
        card.addView(chips);

        status = text(ModuleText.tr("需要 Root 读取前台 Activity"), 9.5f, 0xAAFFFFFF, false);
        status.setPadding(0, dp(5), 0, 0);
        card.addView(status);

        reload = text(ModuleText.tr("重载当前应用"), 12f, 0xFFFFFFFF, true);
        reload.setGravity(Gravity.CENTER);
        reload.setSingleLine(true);
        reload.setBackground(rounded(0xFF2F7DF6, 0x00000000, 12));
        reload.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                reloadCurrent();
            }
        });

        TextView refresh = text(ModuleText.tr("刷新活动"), 12f, 0xFFFFFFFF, true);
        refresh.setGravity(Gravity.CENTER);
        refresh.setSingleLine(true);
        refresh.setBackground(rounded(0x22FFFFFF, 0x33FFFFFF, 12));
        refresh.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                refreshCurrentActivity();
            }
        });

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.addView(refresh, new LinearLayout.LayoutParams(0, dp(34), 1f));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(0, dp(34), 1f);
        rlp.leftMargin = dp(8);
        actions.addView(reload, rlp);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-1, dp(34));
        alp.topMargin = dp(14);
        card.addView(actions, alp);

        lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                Build.VERSION.SDK_INT >= 26
                        ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                        : WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.END;
        lp.x = dp(12);
        lp.y = dp(150);
        try {
            wm.addView(card, lp);
        } catch (Throwable t) {
            stopSelf();
            return;
        }

        card.setOnTouchListener(new View.OnTouchListener() {
            float downX, downY;
            int startX, startY;

            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = e.getRawX();
                        downY = e.getRawY();
                        startX = lp.x;
                        startY = lp.y;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        int dx = (int) (e.getRawX() - downX);
                        int dy = (int) (e.getRawY() - downY);
                        if (Math.abs(dx) > dp(4) || Math.abs(dy) > dp(4)) {
                            lp.x = startX - dx;
                            lp.y = startY + dy;
                            try {
                                wm.updateViewLayout(card, lp);
                            } catch (Throwable ignored) {
                            }
                            return true;
                        }
                        return false;
                    default:
                        return false;
                }
            }
        });

        startTracking();
    }

    private TextView text(String s, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(t.getTypeface(), Typeface.BOLD);
        return t;
    }

    private GradientDrawable rounded(int fill, int stroke, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp(radius));
        d.setStroke(dp(1), stroke);
        return d;
    }

    private Process logcat;
    private long lastUsageAt;

    private void startTracking() {
        // 优先用 logcat 事件流：切 Activity 时几乎立刻更新，不再等 dumpsys。
        new Thread(new Runnable() {
            public void run() {
                refreshCache();
                while (running) {
                    Process p = Sh.open("/system/bin/logcat -b events -T 1 -s "
                            + "am_resume_activity am_focused_activity "
                            + "wm_resume_activity wm_set_resumed_activity "
                            + "wm_focused_window wm_focus_window 2>/dev/null");
                    if (p == null) {
                        try {
                            Thread.sleep(2000L);
                        } catch (InterruptedException e) {
                            return;
                        }
                        continue;
                    }
                    logcat = p;
                    try {
                        java.io.BufferedReader r = new java.io.BufferedReader(
                                new java.io.InputStreamReader(p.getInputStream()));
                        String line;
                        while (running && (line = r.readLine()) != null) {
                            Matcher m = compPattern.matcher(line);
                            if (m.find()) {
                                handleComponent(m.group(1), m.group(2));
                            }
                        }
                    } catch (Throwable ignored) {
                    } finally {
                        try {
                            p.destroy();
                        } catch (Throwable ignored) {
                        }
                        logcat = null;
                    }
                    try {
                        Thread.sleep(600L);
                    } catch (InterruptedException e) {
                        return;
                    }
                }
            }
        }, "AutoOverlayLogcat").start();

        // 兜底轮询：logcat 被系统杀掉或某些 ROM 不输出事件时用。
        new Thread(new Runnable() {
            public void run() {
                int tick = 0;
                while (running) {
                    try {
                        tick++;
                        if (tick % 5 == 1) refreshCache();
                        String line = Sh.exec("dumpsys window 2>/dev/null | grep -m1 mCurrentFocus");
                        Matcher m = compPattern.matcher(line == null ? "" : line);
                        boolean usable = m.find();
                        if (usable) {
                            String probe = m.group(1);
                            if (probe.equals(getPackageName())
                                    || probe.equals("com.android.systemui")
                                    || probe.toLowerCase().contains("inputmethod")) {
                                usable = false;
                            }
                        }
                        if (!usable) {
                            line = Sh.exec("dumpsys activity activities 2>/dev/null | grep -m1 ResumedActivity");
                            m = compPattern.matcher(line == null ? "" : line);
                            usable = m.find();
                        }
                        if (usable) {
                            handleComponent(m.group(1), m.group(2));
                        }
                    } catch (Throwable ignored) {
                    }
                    try {
                        Thread.sleep(2500L);
                    } catch (InterruptedException e) {
                        return;
                    }
                }
            }
        }, "AutoOverlayPoll").start();

        // 使用情况访问权限：不需要 root，能拿到 Activity 类名时优先用它。
        new Thread(new Runnable() {
            public void run() {
                lastUsageAt = System.currentTimeMillis();
                while (running) {
                    try {
                        UsageStatsManager usm = (UsageStatsManager) getSystemService(USAGE_STATS_SERVICE);
                        if (usm != null) {
                            long end = System.currentTimeMillis();
                            UsageEvents events = usm.queryEvents(end - 5000L, end);
                            if (events != null) {
                                UsageEvents.Event ev = new UsageEvents.Event();
                                String pkg = null, cls = null;
                                long best = 0;
                                while (events.hasNextEvent()) {
                                    events.getNextEvent(ev);
                                    if (ev.getEventType() != UsageEvents.Event.ACTIVITY_RESUMED) continue;
                                    if (ev.getTimeStamp() < best) continue;
                                    best = ev.getTimeStamp();
                                    pkg = ev.getPackageName();
                                    cls = ev.getClassName();
                                }
                                if (pkg != null && cls != null && !cls.isEmpty()
                                        && best > lastUsageAt) {
                                    lastUsageAt = best;
                                    handleComponent(pkg, cls);
                                }
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                    try {
                        Thread.sleep(600L);
                    } catch (InterruptedException e) {
                        return;
                    }
                }
            }
        }, "AutoOverlayUsage").start();
    }

    /** 手动刷新当前前台 Activity，优先 dumpsys，失败再用 UsageStats。 */
    private void refreshCurrentActivity() {
        runOnUi(new Runnable() {
            public void run() {
                if (status != null) status.setText(ModuleText.tr("正在刷新当前活动…"));
            }
        });
        new Thread(new Runnable() {
            public void run() {
                refreshCache();
                String pkg = null;
                String act = null;
                try {
                    String line = Sh.exec("dumpsys window 2>/dev/null | grep -m1 mCurrentFocus");
                    Matcher m = compPattern.matcher(line == null ? "" : line);
                    if (m.find()) {
                        String p = m.group(1);
                        if (!p.equals(getPackageName()) && !p.equals("com.android.systemui")
                                && !p.toLowerCase().contains("inputmethod")) {
                            pkg = p;
                            act = m.group(2);
                        }
                    }
                    if (pkg == null) {
                        line = Sh.exec("dumpsys activity activities 2>/dev/null | grep -m1 ResumedActivity");
                        m = compPattern.matcher(line == null ? "" : line);
                        if (m.find()) {
                            pkg = m.group(1);
                            act = m.group(2);
                        }
                    }
                } catch (Throwable ignored) {
                }
                if (pkg == null) {
                    try {
                        UsageStatsManager usm =
                                (UsageStatsManager) getSystemService(USAGE_STATS_SERVICE);
                        if (usm != null) {
                            long end = System.currentTimeMillis();
                            UsageEvents events = usm.queryEvents(end - 600000L, end);
                            if (events != null) {
                                UsageEvents.Event ev = new UsageEvents.Event();
                                long best = 0;
                                while (events.hasNextEvent()) {
                                    events.getNextEvent(ev);
                                    if (ev.getEventType() != UsageEvents.Event.ACTIVITY_RESUMED) continue;
                                    if (ev.getTimeStamp() < best) continue;
                                    best = ev.getTimeStamp();
                                    pkg = ev.getPackageName();
                                    act = ev.getClassName();
                                }
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                }
                final String fp = pkg;
                final String fa = act;
                if (fp != null && fa != null && !fa.isEmpty()) {
                    handleComponent(fp, fa, true);
                    runOnUi(new Runnable() {
                        public void run() {
                            if (status != null) status.setText(ModuleText.tr("已刷新当前活动 · 点击重载应用生效"));
                        }
                    });
                } else {
                    runOnUi(new Runnable() {
                        public void run() {
                            if (status != null) status.setText(ModuleText.tr("未获取到当前活动，请检查 Root / 使用情况访问权限"));
                        }
                    });
                }
            }
        }, "AutoOverlayRefresh").start();
    }

    private void handleComponent(String pkg, String act) {
        handleComponent(pkg, act, false);
    }

    private void handleComponent(String pkg, String act, boolean force) {
        if (pkg == null || act == null) return;
        if (pkg.equals(getPackageName()) || pkg.equals("com.android.systemui")) return;
        if (act.startsWith(".")) act = pkg + act;
        else if (act.indexOf('.') < 0) act = pkg + "." + act;
        if (act.contains("Splash") || act.contains("Loading") || act.contains("Startup")) {
            return;
        }
        final String fp = pkg;
        final String fa = act;
        if (!force && (pkg + "|" + act).equals(lastKey)) return;
        lastKey = pkg + "|" + act;
        final String style = resolveStyle(pkg, act);
        runOnUi(new Runnable() {
            public void run() {
                applyCurrent(fp, fa, style);
            }
        });
    }

    private void refreshCache() {
        Set<String> out = new LinkedHashSet<String>();
        String text = Sh.exec("cat " + APPS + " 2>/dev/null");
        if (text != null) {
            for (String line : text.split("[\r\n]+")) {
                String s = line.trim();
                if (!s.isEmpty()) out.add(s);
            }
        }
        selected = out;
        cachedActStyles = json(Sh.exec("cat " + ACT_STYLE + " 2>/dev/null"));
        cachedAppStyles = json(Sh.exec("cat " + APP_STYLE + " 2>/dev/null"));
        Set<String> sh = new LinkedHashSet<String>();
        String sht = Sh.exec("cat " + STATUS_HIDE + " 2>/dev/null");
        if (sht != null) {
            for (String line : sht.split("[\\r\\n]+")) {
                String x = line.trim();
                if (!x.isEmpty()) sh.add(x);
            }
        }
        statusHideApps = sh;
        statusGlobal = AutoStatusGlobal.get(this);
        try {
            autoGlobal = "1".equals(Sh.exec("cat /data/system/dsh_auto_global 2>/dev/null").trim());
            autoExcludeSystem = !"0".equals(Sh.exec(
                    "cat /data/system/dsh_auto_global_exclude_system 2>/dev/null").trim());
        } catch (Throwable ignored) {
            autoGlobal = false;
            autoExcludeSystem = true;
        }
        lastCacheAt = android.os.SystemClock.uptimeMillis();
    }

    private boolean isSelected(String pkg) {
        if (autoGlobal && autoExcludeSystem && isSystemApp(pkg)) return false;
        return autoGlobal || selected.contains(pkg);
    }

    private boolean isSystemApp(String pkg) {
        try {
            android.content.pm.ApplicationInfo ai =
                    getPackageManager().getApplicationInfo(pkg, 0);
            return (ai.flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
                    || (ai.flags & android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private String resolveStyle(String pkg, String act) {
        JSONObject own = cachedActStyles.optJSONObject(pkg + "|" + act);
        if (own != null && !own.optString("style", "").isEmpty()) {
            return own.optString("style", "");
        }
        JSONObject app = cachedAppStyles.optJSONObject(pkg);
        if (app != null && !app.optString("style", "").isEmpty()) {
            return app.optString("style", "");
        }
        JSONObject def = cachedAppStyles.optJSONObject("*");
        if (def != null && !def.optString("style", "").isEmpty()) {
            return def.optString("style", "");
        }
        return "sf";
    }

    private JSONObject json(String text) {
        try {
            if (text != null && !text.trim().isEmpty()) return new JSONObject(text);
        } catch (Throwable ignored) {
        }
        return new JSONObject();
    }

    private void applyCurrent(String pkg, String act, String style) {
        curPkg = pkg;
        curAct = act;
        curStyle = resolveStyle(pkg, act);
        JSONObject appOwn = cachedAppStyles.optJSONObject(pkg);
        JSONObject actOwn = cachedActStyles.optJSONObject(pkg + "|" + act);
        curAppStyle = appOwn == null ? "" : appOwn.optString("style", "");
        String actStyle = actOwn == null ? "" : actOwn.optString("style", "");
        String label = pkg;
        try {
            label = getPackageManager().getApplicationLabel(
                    getPackageManager().getApplicationInfo(pkg, 0)).toString();
        } catch (Throwable ignored) {
        }
        title.setText(label);
        activity.setText(activityLabel(act));
        pkgText.setText(pkg + " / " + shortName(act));
        boolean sel = isSelected(pkg);
        boolean globalExcluded = autoGlobal && autoExcludeSystem && isSystemApp(pkg);
        if (globalExcluded) {
            status.setText(ModuleText.tr("全局生效，但系统应用已排除"));
        } else if (autoGlobal) {
            status.setText(ModuleText.tr("全局生效 · 当前：") + label(curStyle));
        } else {
            status.setText(sel ? ModuleText.tr("已勾选 · 当前：") + label(curStyle) : ModuleText.tr("未勾选，不会注入"));
        }
        status.setTextColor(sel ? 0xAA9AD0FF : 0xAAFFB86B);
        if (selectBtn != null) {
            selectBtn.setEnabled(!autoGlobal);
            selectBtn.setAlpha(1f);
            selectBtn.setText(globalExcluded ? ModuleText.tr("☐ 系统应用已排除（全局）")
                    : (autoGlobal ? ModuleText.tr("☑ 已勾选此应用（全局生效）")
                    : (sel ? ModuleText.tr("☑ 已勾选此应用 · 点击取消") : ModuleText.tr("☐ 勾选此应用（加入自动规则）"))));
            selectBtn.setTextColor(sel ? 0xFF9AD0FF : 0xFF6FB4FF);
        }
        if (statusCb != null) {
            statusCbUpdating = true;
            if (statusGlobal) {
                statusCb.setText(ModuleText.tr("已启用全局状态栏沉浸"));
                statusCb.setEnabled(false);
                statusCb.setAlpha(1f);
                statusCb.setChecked(true);
            } else {
                statusCb.setText(ModuleText.tr("状态栏自动隐藏（仅此应用）"));
                statusCb.setEnabled(sel);
                statusCb.setAlpha(sel ? 1f : 0.45f);
                statusCb.setChecked(statusHideApps.contains(pkg));
            }
            statusCbUpdating = false;
        }
        rebuildChips(appChips, curAppStyle, sel, true);
        rebuildChips(chips, actStyle, sel, false);
        try {
            PerPageLift.attach(chips, curPkg, curAct);
        } catch (Throwable ignored) {
        }
    }

    private String shortName(String act) {
        if (act == null) return "";
        int i = act.lastIndexOf('.');
        return i < 0 ? act : act.substring(i + 1);
    }

    /** 复用自动规则页的中文分类：广告 LandTransparentAdActivity。 */
    private String activityLabel(String act) {
        String simple = shortName(act);
        try {
            Class<?> c = Class.forName("com.dsh.pillmaster.auto.ActivityNames");
            Object inst = c.getField("INSTANCE").get(null);
            Object v = c.getMethod("label", String.class).invoke(inst, simple);
            if (v instanceof String && ((String) v).length() > 0) {
                return (String) v;
            }
        } catch (Throwable ignored) {
        }
        return simple;
    }

    private String label(String style) {
        if ("floating".equals(style)) return ModuleText.tr("去除垫高");
        if ("view".equals(style)) return ModuleText.tr("视图取色");
        if ("sf".equals(style)) return ModuleText.tr("采样取色");
        if ("disabled".equals(style)) return ModuleText.tr("禁用");
        return ModuleText.tr("跟随全局");
    }

    private void rebuildChips(LinearLayout box, String ownStyle, boolean enabled, boolean isApp) {
        box.removeAllViews();
        String[] labels = {ModuleText.tr("跟随全局"), ModuleText.tr("去除垫高"), ModuleText.tr("采样取色"), ModuleText.tr("视图取色"), ModuleText.tr("禁用")};
        String[] values = {"", "floating", "sf", "view", "disabled"};
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        box.addView(row, new LinearLayout.LayoutParams(-1, dp(33)));
        for (int i = 0; i < labels.length; i++) {
            final String value = values[i];
            final boolean isApplication = isApp;
            boolean on = value.equals(ownStyle == null ? "" : ownStyle);
            TextView chip = text(labels[i], 10f,
                    on ? Color.WHITE : 0xCCFFFFFF, on);
            chip.setGravity(Gravity.CENTER);
            chip.setSingleLine(true);
            chip.setPadding(dp(2), 0, dp(2), 0);
            chip.setBackground(on
                    ? rounded(0xFF2F7DF6, 0x00000000, 12)
                    : rounded(0x2AFFFFFF, 0x22FFFFFF, 12));
            chip.setEnabled(enabled);
            chip.setAlpha(enabled ? 1f : 0.55f);
            chip.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    saveStyle(value, isApplication);
                }
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1f);
            if (i < labels.length - 1) p.rightMargin = dp(3);
            row.addView(chip, p);
        }
    }

    private void toggleStatusHide(final boolean on) {
        final String pkg = curPkg;
        if (pkg == null || pkg.isEmpty()) return;
        new Thread(new Runnable() {
            public void run() {
                try {
                    Set<String> set = new LinkedHashSet<String>(statusHideApps);
                    if (on) set.add(pkg);
                    else set.remove(pkg);
                    StringBuilder body = new StringBuilder();
                    for (String p : set) body.append(p).append('\n');
                    String b64 = android.util.Base64.encodeToString(
                            body.toString().getBytes("UTF-8"),
                            android.util.Base64.NO_WRAP);
                    Sh.run("echo '" + b64 + "' | base64 -d > " + STATUS_HIDE
                            + "; chmod 644 " + STATUS_HIDE);
                    statusHideApps = set;
                    ModuleConfig.write(AutoOverlayService.this);
                    runOnUi(new Runnable() {
                        public void run() {
                            status.setText(on ? ModuleText.tr("已开启状态栏自动隐藏") : ModuleText.tr("已关闭状态栏自动隐藏"));
                        }
                    });
                } catch (Throwable t) {
                    runOnUi(new Runnable() {
                        public void run() {
                            status.setText(ModuleText.tr("状态栏开关保存失败"));
                        }
                    });
                }
            }
        }, "AutoOverlayStatusBar").start();
    }

    private void toggleSelected() {
        final String pkg = curPkg;
        if (pkg == null || pkg.isEmpty()) return;
        if (autoGlobal) return;
        status.setText(ModuleText.tr("正在更新名单…"));
        new Thread(new Runnable() {
            public void run() {
                try {
                    Set<String> set = new LinkedHashSet<String>();
                    String text = Sh.exec("cat " + APPS + " 2>/dev/null");
                    if (text != null) {
                        for (String line : text.split("[\\r\\n]+")) {
                            String s = line.trim();
                            if (!s.isEmpty()) set.add(s);
                        }
                    }
                    boolean removing = set.contains(pkg);
                    if (removing) set.remove(pkg);
                    else set.add(pkg);
                    if (removing) {
                        try {
                            String st = Sh.exec("cat " + STATUS_HIDE + " 2>/dev/null");
                            Set<String> ss = new LinkedHashSet<String>(statusHideApps);
                            ss.remove(pkg);
                            StringBuilder sb = new StringBuilder();
                            for (String p : ss) sb.append(p).append('\n');
                            String sb64 = android.util.Base64.encodeToString(
                                    sb.toString().getBytes("UTF-8"), android.util.Base64.NO_WRAP);
                            Sh.run("echo '" + sb64 + "' | base64 -d > " + STATUS_HIDE
                                    + "; chmod 644 " + STATUS_HIDE);
                            statusHideApps = ss;
                        } catch (Throwable ignored) {
                        }
                    }
                    StringBuilder body = new StringBuilder();
                    for (String p : set) body.append(p).append('\n');
                    String b64 = android.util.Base64.encodeToString(
                            body.toString().getBytes("UTF-8"),
                            android.util.Base64.NO_WRAP);
                    Sh.run("echo '" + b64 + "' | base64 -d > " + APPS
                            + "; chmod 644 " + APPS);
                    selected = set;
                    ModuleConfig.write(AutoOverlayService.this);
                    final boolean now = set.contains(pkg);
                    runOnUi(new Runnable() {
                        public void run() {
                            applyCurrent(pkg, curAct, resolveStyle(pkg, curAct));
                            status.setText(now ? ModuleText.tr("已勾选 · 当前：") + label(curStyle)
                                    : ModuleText.tr("已取消勾选，不会注入"));
                        }
                    });
                } catch (Throwable t) {
                    runOnUi(new Runnable() {
                        public void run() {
                            status.setText(ModuleText.tr("名单更新失败"));
                        }
                    });
                }
            }
        }, "AutoOverlaySelect").start();
    }

    private void saveStyle(final String style, final boolean isApp) {
        final String pkg = curPkg;
        final String act = curAct;
        if (pkg.isEmpty() || act.isEmpty()) return;
        status.setText(ModuleText.tr("正在保存…"));
        new Thread(new Runnable() {
            public void run() {
                try {
                    String path = isApp ? APP_STYLE : ACT_STYLE;
                    JSONObject all = json(Sh.exec("cat " + path + " 2>/dev/null"));
                    String key = isApp ? pkg : (pkg + "|" + act);
                    if (style.isEmpty()) {
                        JSONObject own = all.optJSONObject(key);
                        Object lift = own == null ? null : own.opt("lift");
                        if (lift != null && lift != JSONObject.NULL) {
                            JSONObject keep = new JSONObject();
                            keep.put("lift", lift);
                            all.put(key, keep);
                        } else {
                            all.remove(key);
                        }
                    } else {
                        JSONObject own = all.optJSONObject(key);
                        if (own == null) own = new JSONObject();
                        own.put("style", style);
                        all.put(key, own);
                    }
                    if (isApp) cachedAppStyles = all;
                    else cachedActStyles = all;
                    String b64 = android.util.Base64.encodeToString(
                            all.toString().getBytes("UTF-8"),
                            android.util.Base64.NO_WRAP);
                    Sh.run("echo '" + b64 + "' | base64 -d > " + path
                            + "; chmod 644 " + path);
                    ModuleConfig.write(AutoOverlayService.this);
                    runOnUi(new Runnable() {
                        public void run() {
                            applyCurrent(pkg, act, resolveStyle(pkg, act));
                            status.setText(ModuleText.tr("已保存 · ") + (isApp ? ModuleText.tr("应用") : ModuleText.tr("活动"))
                                    + "：" + label(style));
                        }
                    });
                } catch (Throwable t) {
                    runOnUi(new Runnable() {
                        public void run() {
                            status.setText(ModuleText.tr("保存失败"));
                        }
                    });
                }
            }
        }, "AutoOverlaySave").start();
    }

    private void reloadCurrent() {
        final String pkg = curPkg;
        if (pkg == null || pkg.isEmpty()) return;
        status.setText(ModuleText.tr("正在重载…"));
        new Thread(new Runnable() {
            public void run() {
                String target = null;
                try {
                    Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
                    if (launch != null && launch.getComponent() != null) {
                        target = launch.getComponent().flattenToShortString();
                    }
                } catch (Throwable ignored) {
                }
                Sh.run("am force-stop " + pkg);
                try {
                    Thread.sleep(250L);
                } catch (InterruptedException ignored) {
                }
                // 不用 monkey：它可能注入额外事件，导致旋转锁定被关掉
                if (target != null) {
                    Sh.run("am start -n " + target);
                } else {
                    Sh.run("am start -a android.intent.action.MAIN "
                            + "-c android.intent.category.LAUNCHER -p " + pkg);
                }
                runOnUi(new Runnable() {
                    public void run() {
                        status.setText(ModuleText.tr("已重载，规则会自动重新注入"));
                    }
                });
            }
        }, "AutoOverlayReload").start();
    }

    private void runOnUi(Runnable r) {
        android.os.Handler h = new android.os.Handler(getMainLooper());
        h.post(r);
    }
}
