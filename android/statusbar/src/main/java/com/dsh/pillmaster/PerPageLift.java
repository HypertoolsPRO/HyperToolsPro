package com.dsh.pillmaster;

import android.content.Context;
import android.content.Intent;
import android.content.res.Resources;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Locale;

/**
 * Per-activity navigation-bar lift, ported from the legacy HyperTools
 * "本页垫高" feature. The value lives in dsh_auto_act_style.json under
 * <package>|<activity>.lift; app-level and wildcard fallbacks are kept so
 * existing fork data still works.
 */
public final class PerPageLift {
    static final String ACT_STYLE = "/data/system/dsh_auto_act_style.json";
    static final String APP_STYLE = "/data/system/dsh_auto_app_style.json";
    public static final String EXTRA_RELOAD = "reloadLift";

    private static final int MAX = 33;
    private static final int GLOBAL_MAX = 24;
    private static final long REFRESH_MS = 500L;
    private static final String TAG = "dsh_perpage_lift";

    private static volatile JSONObject actMap = new JSONObject();
    private static volatile JSONObject appMap = new JSONObject();
    private static volatile long actStamp = Long.MIN_VALUE;
    private static volatile long appStamp = Long.MIN_VALUE;
    private static volatile long lastCheck;
    private static volatile boolean changed;

    private PerPageLift() {
    }

    static int clamp(int value) {
        return Math.max(0, Math.min(MAX, value));
    }

    /** Used by the overlay UI for the "same as global" label. */
    static int globalDp(Context context) {
        try {
            int value = PrefStore.sp(context).getInt("liftHeightDp", 15);
            return Math.max(0, Math.min(GLOBAL_MAX, value));
        } catch (Throwable ignored) {
            return 15;
        }
    }

    /**
     * Resolve the per-window lift in pixels. The fallback is the current global
     * liftHeightDp from CutoutFeatures.
     */
    public static int px(Object windowState, int fallbackDp) {
        try {
            Object attrs = field(windowState, "mAttrs");
            Object pkgObject = attrs == null ? null : field(attrs, "packageName");
            String pkg = pkgObject instanceof String ? (String) pkgObject : null;
            String act = null;
            try {
                act = activityOf(windowState, attrs, pkg);
            } catch (Throwable ignored) {
            }
            int dp = dpFor(pkg, act, fallbackDp);
            return Math.round(dp * Resources.getSystem().getDisplayMetrics().density);
        } catch (Throwable ignored) {
            return Math.round(clamp(fallbackDp)
                    * Resources.getSystem().getDisplayMetrics().density);
        }
    }

    public static int dpFor(String pkg, String act, int fallbackDp) {
        try {
            refresh(false);
            if (pkg != null && act != null) {
                int value = liftFrom(actMap.optJSONObject(pkg + "|" + act));
                if (value >= 0) return value;
            }
            if (pkg != null) {
                int value = liftFrom(actMap.optJSONObject(pkg + "|*"));
                if (value >= 0) return value;
            }
            if (pkg != null) {
                int value = liftFrom(appMap.optJSONObject(pkg));
                if (value >= 0) return value;
                value = liftFrom(appMap.optJSONObject("*"));
                if (value >= 0) return value;
            }
        } catch (Throwable ignored) {
        }
        return clamp(fallbackDp);
    }

    private static int liftFrom(JSONObject object) {
        if (object == null || !object.has("lift")) return -1;
        return clamp(object.optInt("lift", -1));
    }

    public static synchronized void invalidate() {
        lastCheck = 0L;
        changed = true;
        refresh(true);
    }

    public static synchronized boolean takeChanged() {
        refresh(false);
        boolean result = changed;
        changed = false;
        return result;
    }

    private static synchronized void refresh(boolean force) {
        long now = SystemClock.uptimeMillis();
        if (!force && now - lastCheck < REFRESH_MS) return;
        lastCheck = now;

        long actFileStamp = new File(ACT_STYLE).lastModified();
        long appFileStamp = new File(APP_STYLE).lastModified();
        if ((force || actFileStamp != actStamp)) {
            JSONObject next = readJson(ACT_STYLE);
            if (next != null) {
                actMap = next;
                actStamp = actFileStamp;
                changed = true;
            }
        }
        if ((force || appFileStamp != appStamp)) {
            JSONObject next = readJson(APP_STYLE);
            if (next != null) {
                appMap = next;
                appStamp = appFileStamp;
                changed = true;
            }
        }
    }

    private static JSONObject readJson(String path) {
        try (FileInputStream in = new FileInputStream(path)) {
            String text = readAll(in, 512 * 1024).trim();
            if (!text.isEmpty()) return new JSONObject(text);
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static String readRootText(String path) {
        Process process = Sh.open("cat " + path + " 2>/dev/null");
        if (process == null) return null;
        InputStream in = null;
        try {
            in = process.getInputStream();
            String text = readAll(in, 512 * 1024);
            process.waitFor();
            return text;
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Throwable ignored) {
                }
            }
            process.destroy();
        }
    }

    private static String readAll(InputStream in, int maxBytes) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int count;
        while ((count = in.read(buffer)) > 0) {
            out.write(buffer, 0, count);
            if (out.size() >= maxBytes) break;
        }
        return new String(out.toByteArray(), "UTF-8");
    }

    private static JSONObject json(String text) {
        try {
            if (text != null && !text.trim().isEmpty()) return new JSONObject(text);
        } catch (Throwable ignored) {
        }
        return new JSONObject();
    }

    private static void updateChip(TextView chip, boolean override, int globalDp) {
        if (chip == null) return;
        Context context = chip.getContext();
        final long textColor;
        final long background;
        final long stroke;
        if (override) {
            chip.setText(ModuleText.tr("恢复全局"));
            textColor = 0xFFFFD08A;
            background = 0x33FFB74D;
            stroke = 0x55FFB74D;
        } else {
            chip.setText(String.format(Locale.ROOT,
                    ModuleText.tr("同全局 %d dp"), globalDp));
            textColor = 0xFFB9C0CC;
            background = 0x14FFFFFF;
            stroke = 0x26FFFFFF;
        }
        chip.setTextColor((int) textColor);
        chip.setBackground(pill((int) background, (int) stroke, 10, context));
    }

    private static GradientDrawable pill(int color, int strokeColor, int radiusDp, Context context) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(context, radiusDp));
        drawable.setStroke(dp(context, 1), strokeColor);
        return drawable;
    }

    private static int dp(Context context, float value) {
        return (int) (value * context.getResources().getDisplayMetrics().density + 0.5f);
    }

    /**
     * Add the per-page slider under the activity style chips. The parent is the
     * existing chips container in AutoOverlayService.
     */
    public static void attach(LinearLayout parent, final String pkg, String activity) {
        if (parent == null) return;
        try {
            final Context context = parent.getContext();
            for (int i = parent.getChildCount() - 1; i >= 0; i--) {
                if (TAG.equals(parent.getChildAt(i).getTag())) parent.removeViewAt(i);
            }
            if (pkg == null || pkg.isEmpty()) return;
            final String page = activity == null ? "*" : activity;
            final int global = globalDp(context);
            final boolean[] override = {false};
            final boolean[] touched = {false};
            final int[] current = {global};

            LinearLayout panel = new LinearLayout(context);
            panel.setTag(TAG);
            panel.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams panelLp = new LinearLayout.LayoutParams(-1, -2);
            panelLp.topMargin = dp(context, 10);
            panel.setLayoutParams(panelLp);
            panel.setPadding(dp(context, 10), dp(context, 8), dp(context, 10), dp(context, 6));
            panel.setBackground(pill(0x17FFFFFF, 0x26FFFFFF, 14, context));

            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView label = new TextView(context);
            label.setText(ModuleText.tr("本页垫高"));
            label.setTextSize(11f);
            label.setTextColor(0xFFC7CDD8);
            row.addView(label, new LinearLayout.LayoutParams(0, -2, 1f));

            final TextView value = new TextView(context);
            value.setTextSize(12f);
            value.setTextColor(0xFF7FB2FF);
            value.setTypeface(value.getTypeface(), Typeface.BOLD);
            value.setText(global + " dp");
            row.addView(value);

            final TextView chip = new TextView(context);
            chip.setTextSize(10f);
            chip.setPadding(dp(context, 8), dp(context, 3), dp(context, 8), dp(context, 3));
            LinearLayout.LayoutParams chipLp = new LinearLayout.LayoutParams(-2, -2);
            chipLp.leftMargin = dp(context, 8);
            row.addView(chip, chipLp);
            updateChip(chip, false, global);
            panel.addView(row);

            final SeekBar bar = new SeekBar(context);
            bar.setMax(MAX);
            bar.setProgress(global);
            panel.addView(bar, new LinearLayout.LayoutParams(-1, dp(context, 28)));
            parent.addView(panel);

            final Handler handler = new Handler(Looper.getMainLooper());
            final Runnable save = new Runnable() {
                @Override
                public void run() {
                    saveLift(context, pkg, page, current[0]);
                }
            };
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    value.setText(progress + " dp");
                    if (!fromUser) return;
                    touched[0] = true;
                    override[0] = true;
                    current[0] = progress;
                    updateChip(chip, true, global);
                    handler.removeCallbacks(save);
                    handler.postDelayed(save, 300L);
                }

                @Override
                public void onStartTrackingTouch(SeekBar seekBar) {
                }

                @Override
                public void onStopTrackingTouch(SeekBar seekBar) {
                    if (!touched[0]) return;
                    handler.removeCallbacks(save);
                    current[0] = seekBar.getProgress();
                    saveLift(context, pkg, page, current[0]);
                }
            });
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    handler.removeCallbacks(save);
                    if (override[0]) {
                        override[0] = false;
                        touched[0] = false;
                        current[0] = global;
                        bar.setProgress(global);
                        value.setText(global + " dp");
                        updateChip(chip, false, global);
                        saveLift(context, pkg, page, -1);
                    } else {
                        override[0] = true;
                        touched[0] = true;
                        current[0] = bar.getProgress();
                        updateChip(chip, true, global);
                        saveLift(context, pkg, page, current[0]);
                    }
                }
            });

            new Thread(new Runnable() {
                @Override
                public void run() {
                    final int pageDp = readPageDp(pkg, page);
                    if (pageDp < 0) return;
                    handler.post(new Runnable() {
                        @Override
                        public void run() {
                            if (touched[0]) return;
                            override[0] = true;
                            current[0] = pageDp;
                            bar.setProgress(pageDp);
                            value.setText(pageDp + " dp");
                            updateChip(chip, true, global);
                        }
                    });
                }
            }, "PerPageLiftLoad").start();
        } catch (Throwable ignored) {
        }
    }

    private static int readPageDp(String pkg, String page) {
        try {
            JSONObject object = json(readRootText(ACT_STYLE)).optJSONObject(pkg + "|" + page);
            if (object != null && object.has("lift")) {
                return clamp(object.optInt("lift", -1));
            }
        } catch (Throwable ignored) {
        }
        return -1;
    }

    private static void saveLift(final Context context, final String pkg,
                                 final String page, final int lift) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    if (!Sh.hasRoot() && !Sh.requestRoot()) return;
                    JSONObject all = json(readRootText(ACT_STYLE));
                    String key = pkg + "|" + page;
                    JSONObject own = all.optJSONObject(key);
                    if (own == null) {
                        if (lift < 0) return;
                        own = new JSONObject();
                    }
                    if (lift < 0) {
                        own.remove("lift");
                    } else {
                        own.put("lift", clamp(lift));
                    }
                    if (own.length() == 0) all.remove(key);
                    else all.put(key, own);

                    String encoded = Base64.encodeToString(
                            all.toString().getBytes("UTF-8"), Base64.NO_WRAP);
                    String command = "echo '" + encoded + "' | base64 -d > " + ACT_STYLE
                            + " ; chmod 644 " + ACT_STYLE;
                    if (!Sh.run(command)) {
                        Sh.requestRoot();
                        if (!Sh.run(command)) return;
                    }
                    ModuleConfig.write(context);
                    Intent intent = new Intent(CutoutClient.ACTION);
                    intent.putExtra(EXTRA_RELOAD, true);
                    context.sendBroadcast(intent);
                } catch (Throwable ignored) {
                }
            }
        }, "PerPageLiftSave").start();
    }

    private static String activityOf(Object window, Object attrs, String pkg) {
        String normalized = normalize(title(attrs));
        if (normalized != null) return normalized;
        Object token = field(window, "mToken");
        if (token == null) token = field(window, "mActivityRecord");
        Object component = call(token, "getActivityComponent");
        if (component == null) component = call(token, "getComponent");
        if (component != null) {
            Object name = call(component, "getClassName");
            if (name instanceof String) return (String) name;
        }
        return null;
    }

    private static String title(Object object) {
        if (object == null) return null;
        Object value = call(object, "getTitle");
        if (value == null) value = field(object, "mTitle");
        if (value == null) value = field(object, "title");
        if (value == null) return null;
        String text = value.toString().trim();
        return text.isEmpty() ? null : text;
    }

    private static String normalize(String value) {
        if (value == null) return null;
        int space = value.indexOf(' ');
        if (space > 0) value = value.substring(0, space);
        int slash = value.indexOf('/');
        if (slash > 0) {
            String pkg = value.substring(0, slash);
            String activity = value.substring(slash + 1);
            if (activity.startsWith(".")) return pkg + activity;
            if (activity.indexOf('.') < 0) return pkg + "." + activity;
            return activity;
        }
        return value.indexOf('.') < 0 ? null : value;
    }

    private static Object field(Object object, String name) {
        if (object == null) return null;
        for (Class<?> type = object.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(object);
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static Object call(Object object, String name) {
        if (object == null) return null;
        try {
            Method method = object.getClass().getMethod(name);
            method.setAccessible(true);
            return method.invoke(object);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
