package com.dsh.pillmaster;

import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.View;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * 小白条视图登记表：只负责长度 / 粗细 / 染色。
 * 显隐与滑动跟随已经交给 HandleRenderer 在 onDraw 里做，这里不再改 alpha / translation。
 */
public final class PillHub {

    public static final int KIND_SYSTEMUI = 1;
    public static final int KIND_LAUNCHER = 2;
    public static final int KIND_UNKNOWN = 3;

    private final Map<View, Pill> mPills = new WeakHashMap<View, Pill>();
    private int mInstalled;

    public static final class Pill {
        final WeakReference<View> ref;
        final String cls;
        final int kind;
        int appliedTint;
        boolean warned;

        Pill(View v, int kind) {
            ref = new WeakReference<View>(v);
            this.kind = kind;
            cls = v.getClass().getName();
        }
    }

    public int count() {
        return mInstalled;
    }

    public List<Pill> snapshot() {
        ArrayList<Pill> out = new ArrayList<Pill>();
        synchronized (mPills) {
            Iterator<Map.Entry<View, Pill>> it = mPills.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<View, Pill> e = it.next();
                if (e.getKey() == null) {
                    it.remove();
                } else {
                    out.add(e.getValue());
                }
            }
        }
        return out;
    }

    public boolean contains(View v) {
        synchronized (mPills) {
            return mPills.containsKey(v);
        }
    }

    public void register(View v, int kind) {
        if (v == null) {
            return;
        }
        synchronized (mPills) {
            if (mPills.containsKey(v)) {
                return;
            }
            if (kind == KIND_SYSTEMUI && v.getClass().getName().contains("NavigationHandle")) {
                // 清掉上一版 2.2.0 写在 View 上的 scale，避免和绘制层的缩放叠加
                try {
                    v.setScaleX(1f);
                    v.setScaleY(1f);
                    v.setTranslationX(0f);
                    v.setTranslationY(0f);
                } catch (Throwable ignored) {
                }
            }
            mPills.put(v, new Pill(v, kind));
            mInstalled++;
            Xlog.d("hub", "发现小白条视图 " + simple(v.getClass().getName()) + " kind=" + kind + " 共" + mInstalled);
        }
    }

    public void unregister(View v) {
        if (v == null) {
            return;
        }
        Pill p;
        synchronized (mPills) {
            p = mPills.remove(v);
            if (p != null) {
                mInstalled--;
            }
        }
        if (p != null) {
            try {
                restoreOne(v, p);
            } catch (Throwable ignored) {
            }
        }
    }

    /** 只保留染色；长度/粗细、显隐、位移都在 onDraw 绘制层完成。 */
    public void step(long dt, int tint, Cfg cfg) {
        List<Pill> list = snapshot();
        for (int i = 0; i < list.size(); i++) {
            Pill p = list.get(i);
            View v = p.ref.get();
            if (v == null || !v.isAttachedToWindow()) {
                continue;
            }
            try {
                applyTint(v, p, tint, cfg);
            } catch (Throwable t) {
                Xlog.e("hub", "step 出错 " + p.cls, t);
            }
        }
    }

    public void invalidateAll() {
        List<Pill> list = snapshot();
        for (int i = 0; i < list.size(); i++) {
            View v = list.get(i).ref.get();
            if (v != null) {
                try {
                    v.invalidate();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    public void restoreAll() {
        List<Pill> list = snapshot();
        for (int i = 0; i < list.size(); i++) {
            Pill p = list.get(i);
            View v = p.ref.get();
            if (v != null) {
                try {
                    restoreOne(v, p);
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private void restoreOne(View v, Pill p) {
        try {
            v.setAlpha(1f);
            v.setVisibility(View.VISIBLE);
            v.setScaleX(1f);
            v.setScaleY(1f);
            v.setTranslationX(0f);
            v.setTranslationY(0f);
            v.setLayerPaint(null);
            v.setLayerType(View.LAYER_TYPE_NONE, null);
        } catch (Throwable ignored) {
        }
        p.appliedTint = 0;
    }

    private void applyTint(View v, Pill p, int tint, Cfg cfg) {
        if (tint == 0) {
            if (p.appliedTint != 0) {
                try {
                    v.setLayerPaint(null);
                    v.setLayerType(View.LAYER_TYPE_NONE, null);
                } catch (Throwable ignored) {
                }
                p.appliedTint = 0;
            }
            return;
        }
        if (!cfg.tintEnabled) {
            if (p.appliedTint != 0) {
                try {
                    v.setLayerPaint(null);
                    v.setLayerType(View.LAYER_TYPE_NONE, null);
                } catch (Throwable ignored) {
                }
                p.appliedTint = 0;
            }
            return;
        }
        int color = tint | 0xFF000000;
        if (color == p.appliedTint) {
            return;
        }
        int w = v.getWidth();
        int h = v.getHeight();
        boolean known = p.cls.contains("NavigationHandle") || p.cls.contains("NavStub")
                || p.cls.contains("GestureHint") || p.cls.contains("HomeHandle");
        boolean pillLike = known || (w <= dim(340f) && h <= dim(34f))
                || (w <= dim(2000f) && h <= dim(38f));
        if (!pillLike && !cfg.tintForce) {
            if (!p.warned) {
                p.warned = true;
                Xlog.i("hub", "视图偏大(" + w + "x" + h + ")，跳过染色: " + simple(p.cls));
            }
            return;
        }
        try {
            Drawable bg = v.getBackground();
            if (bg instanceof GradientDrawable) {
                ((GradientDrawable) bg).setColor(color);
            } else if (bg instanceof ColorDrawable) {
                ((ColorDrawable) bg).setColor(color);
            }
            Paint paint = new Paint();
            paint.setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN));
            v.setLayerType(View.LAYER_TYPE_HARDWARE, null);
            v.setLayerPaint(paint);
            p.appliedTint = color;
        } catch (Throwable t) {
            Xlog.d("hub", "染色失败 " + p.cls + ": " + t);
        }
    }

    private static int dim(float dp) {
        return (int) (dp * (Core.app == null ? 3.0f : Core.app.getResources().getDisplayMetrics().density));
    }

    static String simple(String cls) {
        int i = cls.lastIndexOf('.');
        return i < 0 ? cls : cls.substring(i + 1);
    }

    /** 自检：在屏视图的实际 alpha 与官方 paint 颜色。 */
    String debugState() {
        StringBuilder sb = new StringBuilder();
        List<Pill> list = snapshot();
        for (int i = 0; i < list.size(); i++) {
            Pill p = list.get(i);
            View v = p.ref.get();
            if (v == null || !v.isAttachedToWindow()) {
                continue;
            }
            int color = 0;
            try {
                java.lang.reflect.Method m = v.getClass().getMethod("getHandleColor");
                Object o = m.invoke(v);
                if (o instanceof Integer) {
                    color = ((Integer) o).intValue();
                }
            } catch (Throwable ignored) {
            }
            sb.append(simple(p.cls)).append("(a=")
                    .append(String.format("%.2f", Float.valueOf(v.getAlpha())))
                    .append(",c=#").append(String.format("%08X", Integer.valueOf(color))).append(") ");
        }
        return sb.toString().trim();
    }

    public String describe() {
        StringBuilder sb = new StringBuilder();
        List<Pill> list = snapshot();
        for (int i = 0; i < list.size(); i++) {
            Pill p = list.get(i);
            View v = p.ref.get();
            sb.append(p.kind == KIND_LAUNCHER ? "桌面:" : "系统:");
            sb.append(simple(p.cls));
            if (v != null && v.isAttachedToWindow()) {
                sb.append("(在屏)");
            }
            sb.append(' ');
        }
        return sb.toString().trim();
    }
}
