package com.dsh.pillmaster;

import android.app.KeyguardManager;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.Display;
import android.view.View;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * 参考 HyperNavBar 的绘制拦截方案：
 *  - 不修改 NavigationHandle 的 View alpha / visibility，避免和
 *    HomeHandleVisibilityController 抢 alpha；
 *  - 在 onDraw 外层用 Canvas.saveLayerAlpha 控制显隐，hidden 时直接跳过原绘制；
 *  - 滑动跟随用 Canvas.translate 实现，不动 View 的 translation。
 *
 * 同时把 View alpha 固定为 1：系统再想用 alpha=0 隐藏提示线也压不住绘制层，
 * 真正的显隐完全由本类的绘制层决定。
 */
final class HandleRenderer {

    private static final String HANDLE = "com.android.systemui.navigationbar.gestural.NavigationHandle";
    private static final Map<View, Visual> VISUALS =
            Collections.synchronizedMap(new WeakHashMap<View, Visual>());
    private static final Map<View, float[]> PIVOTS =
            Collections.synchronizedMap(new WeakHashMap<View, float[]>());
    private static long lastColorCacheAt;

    private HandleRenderer() {
    }

    private static final class Visual {
        final GestureFade fade;
        int save = -1;
        boolean drawing;

        Visual(boolean hidden) {
            fade = new GestureFade(hidden);
        }
    }

    static void install(ClassLoader cl) {
        try {
            Class<?> c = XposedHelpers.findClassIfExists(HANDLE, cl);
            if (c == null) {
                Xlog.i("draw", "没有找到 NavigationHandle");
                return;
            }
            XposedBridge.hookAllMethods(c, "onDraw", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    drawBefore(param);
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    drawAfter(param);
                }
            });
            XposedHelpers.findAndHookMethod(android.view.View.class, "setVisibility", new Object[]{int.class, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        if (!Core.ownsDraw()
                                || param.args.length == 0 || !(param.args[0] instanceof Integer)) {
                            return;
                        }
                        View v = (View) param.thisObject;
                        if (!v.getClass().getName().contains("NavigationHandle")) {
                            return;
                        }
                        Display d = v.getDisplay();
                        if (d != null && d.getDisplayId() != 0) {
                            return;
                        }
                        // 系统有时会把 home_handle 设成 INVISIBLE/GONE；保持可见，
                        // 真正的隐藏由 onDraw 绘制层完成
                        param.args[0] = Integer.valueOf(View.VISIBLE);
                    } catch (Throwable ignored) {
                    }
                }
            }});
            XposedBridge.hookAllMethods(c, "setAlpha", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        if (!Core.ownsDraw()
                                || param.args.length == 0 || !(param.args[0] instanceof Float)) {
                            return;
                        }
                        View v = (View) param.thisObject;
                        Display d = v.getDisplay();
                        if (d != null && d.getDisplayId() != 0) {
                            return;
                        }
                        // 显隐交给绘制层，View alpha 永远保持 1
                        param.args[0] = Float.valueOf(1f);
                    } catch (Throwable ignored) {
                    }
                }
            });
            Xlog.i("draw", "onDraw 拦截已安装");
        } catch (Throwable t) {
            Xlog.e("draw", "安装失败", t);
        }
    }

    private static void drawBefore(XC_MethodHook.MethodHookParam param) {
        try {
            View v = (View) param.thisObject;
            Canvas canvas = (Canvas) param.args[0];
            Display d = v.getDisplay();
            if (d != null && d.getDisplayId() != 0) {
                return;
            }
            if (isKeyguardLocked(v.getContext())) {
                param.setResult(null);
                return;
            }
            Cfg c = Core.cfg;
            if (c == null) {
                return;
            }
            if (!Core.ownsDraw()) {
                return;
            }
            long now = SystemClock.uptimeMillis();
            if (c.pillColor != Cfg.PILL_CUSTOM
                    && now - lastColorCacheAt > 700L
                    && now - Core.lastHookTaskAt > 1000L) {
                lastColorCacheAt = now;
                AutoColorCache.observe(Core.topPkg, Core.topAct, handleColor(v, c));
            }
            if (v.getAlpha() != 1f) {
                v.setAlpha(1f);
            }
            boolean hidden = Core.policy.hidden(now);
            Visual visual = VISUALS.get(v);
            if (visual == null) {
                visual = new Visual(hidden);
                VISUALS.put(v, visual);
            }
            float alpha = visual.fade.alpha(hidden, now, Core.policy.swipeRevealActive(now));
            // 允许 50–120%：超过 100% 时按完全不透明处理
            float opacity = Cfg.clamp(c.alpha, 1, 120) / 100f;
            if (opacity > 1f) {
                opacity = 1f;
            }
            alpha *= opacity;
            if (visual.fade.running(now)) {
                v.postInvalidateOnAnimation();
            }
            GestureMotion.Frame motion = c.motion ? Core.motion.frame(now) : null;
            if (motion != null && motion.running) {
                v.postInvalidateOnAnimation();
            }
            if (alpha <= 0.001f) {
                param.setResult(null);
                return;
            }
            int save = canvas.save();
            if (alpha < 0.999f) {
                canvas.saveLayerAlpha(0f, 0f, v.getWidth(), v.getHeight(),
                        Math.round(alpha * 255f));
            }
            if (motion != null && (motion.x != 0f || motion.y != 0f)) {
                canvas.translate(motion.x, motion.y);
            }
            int offsetDp = Cfg.clamp(c.handleOffsetDp, -5, 5);
            if (offsetDp != 0) {
                canvas.translate(0f, offsetDp * v.getResources().getDisplayMetrics().density);
            }
            float scaleX = Cfg.clamp(c.lenScale, 40, 240) / 100f;
            float scaleY = Cfg.clamp(c.thickScale, 40, 200) / 100f;
            float[] pivot = null;
            if (c.handleHeightDp > 0) {
                pivot = pivot(v);
                float base = pivot[4];
                if (base > 0f) {
                    scaleY = (c.handleHeightDp * v.getResources().getDisplayMetrics().density) / base;
                }
            }
            if (Math.abs(scaleX - 1f) > 0.001f || Math.abs(scaleY - 1f) > 0.001f) {
                if (pivot == null) pivot = pivot(v);
                canvas.scale(scaleX, scaleY, pivot[0], pivot[1]);
            }
            visual.save = save;
            visual.drawing = true;
            if (c.pillSegments == 3 && drawSegments(v, canvas, c, scaleX)) {
                param.setResult(null);
            }
        } catch (Throwable t) {
            Xlog.d("draw", "before 失败: " + t);
        }
    }

    private static void drawAfter(XC_MethodHook.MethodHookParam param) {
        try {
            View v = (View) param.thisObject;
            Visual visual = VISUALS.get(v);
            if (visual == null || !visual.drawing) {
                return;
            }
            Canvas canvas = (Canvas) param.args[0];
            canvas.restoreToCount(visual.save);
            visual.drawing = false;
        } catch (Throwable ignored) {
        }
    }

    /** 三段式：保持总长度不变，中间留可调间隔；返回 true 表示已自绘并跳过原 onDraw。 */
    private static boolean drawSegments(View v, Canvas canvas, Cfg c, float scaleX) {
        try {
            RectF r = pillRect(v);
            if (r == null || r.width() <= 1f || r.height() <= 1f) return false;
            float density = v.getResources().getDisplayMetrics().density;
            float gap = Cfg.clamp(c.segGapDp, 0, 20) * density / Math.max(0.4f, scaleX);
            // 两段间隔最多占一半，保证三段 + 间隔不超过总长度
            gap = Math.min(gap, r.width() / 4f);
            float avail = r.width() - gap * 2f;
            if (avail <= 3f) return false;
            float mid = Cfg.clamp(c.segMiddle, 20, 200);
            float side = Math.max(10f, (300f - mid) / 2f);
            float sum = mid + side * 2f;
            float[] widths = new float[]{avail * side / sum, avail * mid / sum, avail * side / sum};
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            paint.setColor(handleColor(v, c));
            float radius = r.height() / 2f;
            float left = r.left;
            for (int i = 0; i < 3; i++) {
                canvas.drawRoundRect(new RectF(left, r.top, left + widths[i], r.bottom),
                        radius, radius, paint);
                left += widths[i] + gap;
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static RectF pillRect(View v) {
        try {
            Object o = v.getClass().getMethod("getPillRect").invoke(v);
            if (o instanceof RectF) return (RectF) o;
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** 官方自动色从系统 Paint/背景取；取不到用白色；自定义色直接使用配置。 */
    private static int handleColor(View v, Cfg c) {
        if (c.pillColor == Cfg.PILL_CUSTOM) return c.pillCustomColor | 0xFF000000;
        try {
            for (java.lang.reflect.Field f : v.getClass().getDeclaredFields()) {
                Class<?> t = f.getType();
                if (Paint.class.isAssignableFrom(t)) {
                    f.setAccessible(true);
                    Object o = f.get(v);
                    if (o instanceof Paint) {
                        int color = ((Paint) o).getColor();
                        if (Color.alpha(color) > 0) return color;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            Drawable bg = v.getBackground();
            if (bg instanceof ColorDrawable) {
                int color = ((ColorDrawable) bg).getColor();
                if (Color.alpha(color) > 0) return color;
            }
        } catch (Throwable ignored) {
        }
        try {
            for (java.lang.reflect.Field f : v.getClass().getDeclaredFields()) {
                if (f.getType() == int.class && f.getName().toLowerCase().contains("color")) {
                    f.setAccessible(true);
                    int color = f.getInt(v);
                    if (Color.alpha(color) > 0) return color;
                }
            }
        } catch (Throwable ignored) {
        }
        return 0xFFFFFFFF;
    }

    /** 胶囊中心，缓存到 View 尺寸变化为止；缩放在 canvas 上做，避免和系统动画抢 View.scale。 */
    private static float[] pivot(View v) {
        float[] cached = PIVOTS.get(v);
        if (cached != null && cached[2] == v.getWidth() && cached[3] == v.getHeight()) {
            return cached;
        }
        float cx = v.getWidth() / 2f;
        float cy = v.getHeight() * 0.94f;
        float baseH = v.getHeight() * 0.94f;
        try {
            Object rect = v.getClass().getMethod("getPillRect").invoke(v);
            if (rect instanceof RectF) {
                cx = ((RectF) rect).centerX();
                cy = ((RectF) rect).centerY();
                if (((RectF) rect).height() > 0f) baseH = ((RectF) rect).height();
            }
        } catch (Throwable ignored) {
        }
        float[] p = new float[]{cx, cy, v.getWidth(), v.getHeight(), baseH};
        PIVOTS.put(v, p);
        return p;
    }

    private static boolean isKeyguardLocked(Context context) {
        try {
            KeyguardManager km = (KeyguardManager) context.getSystemService(Context.KEYGUARD_SERVICE);
            return km != null && km.isKeyguardLocked();
        } catch (Throwable ignored) {
            return false;
        }
    }

    static void invalidateAll() {
        try {
            for (View v : VISUALS.keySet()) {
                if (v != null && v.isAttachedToWindow()) {
                    v.invalidate();
                }
            }
        } catch (Throwable ignored) {
        }
    }

    static String describe(View v) {
        Visual visual = VISUALS.get(v);
        return visual == null ? "?" : (visual.fade.running(SystemClock.uptimeMillis()) ? "fade" : "idle");
    }
}
