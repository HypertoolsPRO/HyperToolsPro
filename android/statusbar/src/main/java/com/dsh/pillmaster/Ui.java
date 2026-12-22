package com.dsh.pillmaster;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;

import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Map;
import java.util.WeakHashMap;

/** 设计令牌（跟随系统深浅色）+ 小部件工厂。 */
final class Ui {

    static int TEXT;
    static int TEXT2;
    static int TEXT3;
    static int CARD;
    static int CARD_HI;
    static int STROKE;
    static int ACCENT;
    static int TRACK;
    static int NAV;
    static int NAV_SEL;
    static int STATUS_BG;
    static int STATUS_STROKE;
    static int PREVIEW_TOP;
    static int PREVIEW_BOTTOM;
    static boolean NIGHT;

    static final int GOOD = 0xFF30D158;
    static final int DANGER = 0xFFFF453A;

    private static Typeface font;

    private Ui() {
    }

    static void init(Context c) {
        Resources r = c.getResources();
        TEXT = r.getColor(R.color.ui_text, null);
        TEXT2 = r.getColor(R.color.ui_text2, null);
        TEXT3 = r.getColor(R.color.ui_text3, null);
        CARD = r.getColor(R.color.ui_card, null);
        CARD_HI = r.getColor(R.color.ui_card_hi, null);
        STROKE = r.getColor(R.color.ui_stroke, null);
        ACCENT = r.getColor(R.color.ui_accent, null);
        TRACK = r.getColor(R.color.ui_track, null);
        NAV = r.getColor(R.color.ui_nav, null);
        NAV_SEL = r.getColor(R.color.ui_nav_sel, null);
        STATUS_BG = r.getColor(R.color.ui_status_bg, null);
        STATUS_STROKE = r.getColor(R.color.ui_status_stroke, null);
        PREVIEW_TOP = r.getColor(R.color.preview_top, null);
        PREVIEW_BOTTOM = r.getColor(R.color.preview_bottom, null);
        NIGHT = (r.getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    static int dp(Context c, float v) {
        return (int) (v * c.getResources().getDisplayMetrics().density + 0.5f);
    }

    static int sp(Context c, float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v,
                c.getResources().getDisplayMetrics());
    }

    /** 跟随系统字体：不写死 MiSans 文件，交给系统的 sans-serif 解析。 */
    static Typeface font(Context c) {
        if (font != null) {
            return font;
        }
        font = Typeface.create("sans-serif", Typeface.NORMAL);
        return font;
    }

    static TextView text(Context c, String s, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(font(c));
        t.setLineSpacing(dp(c, 3), 1f);
        t.setIncludeFontPadding(false);
        return t;
    }

    static TextView bold(Context c, String s, float sp, int color) {
        TextView t = text(c, s, sp, color);
        t.setTypeface(Typeface.create(font(c), Typeface.BOLD));
        return t;
    }

    static TextView section(Context c, String s) {
        TextView t = bold(c, s, 12.5f, TEXT3);
        t.setLetterSpacing(0.06f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(c, 6);
        lp.topMargin = dp(c, 8);
        lp.bottomMargin = dp(c, 8);
        t.setLayoutParams(lp);
        return t;
    }

    /** 给悬浮弹窗统一加上淡入 / 缩放打开和淡出关闭动画。 */
    static final long DUR_IN = 260L;
    static final long DUR_OUT = 200L;

    /** 统一的进场曲线：快起慢收。 */
    static android.view.animation.Interpolator easeIn() {
        return new android.view.animation.PathInterpolator(0.2f, 0.9f, 0.1f, 1f);
    }

    /** 统一的退场曲线：慢起快收。 */
    static android.view.animation.Interpolator easeOut() {
        return new android.view.animation.PathInterpolator(0.4f, 0f, 0.9f, 0.35f);
    }

    static void animateIn(final View v, float dx) {
        v.animate().cancel();
        v.setVisibility(View.VISIBLE);
        v.setAlpha(0f);
        v.setTranslationX(dx);
        v.animate().alpha(1f).translationX(0f)
                .setDuration(DUR_IN)
                .setInterpolator(easeIn())
                .withLayer()
                .start();
    }

    static void animateOut(final View v, float dx, final Runnable end) {
        v.animate().cancel();
        v.animate().alpha(0f).translationX(dx)
                .setDuration(DUR_OUT)
                .setInterpolator(easeOut())
                .withLayer()
                .withEndAction(new Runnable() {
                    public void run() {
                        v.setAlpha(1f);
                        v.setTranslationX(0f);
                        if (end != null) {
                            end.run();
                        }
                    }
                })
                .start();
    }

    static GradientDrawable round(int fill, int radius, int strokeWidth, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(radius);
        if (strokeWidth > 0) {
            d.setStroke(strokeWidth, stroke);
        }
        return d;
    }

    static LinearLayout card(Context c) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(c, 18);
        box.setPadding(pad, dp(c, 16), pad, dp(c, 16));
        box.setBackground(round(CARD, dp(c, 24), 1, STROKE));
        box.setElevation(dp(c, 1));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(c, 16);
        box.setLayoutParams(lp);
        return box;
    }

    static void hint(LinearLayout box, String s) {
        TextView t = text(box.getContext(), s, 12.5f, TEXT2);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(box.getContext(), 6);
        box.addView(t, lp);
    }

    private static final Map<View, ValueAnimator> VISIBILITY_ANIMATORS =
            new WeakHashMap<View, ValueAnimator>();

    /** 高度 + 透明度展开/收起，避免 setVisibility 的硬切。 */
    static void animateVisibility(final View v, final boolean show) {
        if (v == null) {
            return;
        }
        ValueAnimator old = VISIBILITY_ANIMATORS.get(v);
        if (old != null) {
            VISIBILITY_ANIMATORS.remove(v);
            old.cancel();
        }
        final ViewGroup.LayoutParams lp = v.getLayoutParams();
        if (lp == null) {
            v.setVisibility(show ? View.VISIBLE : View.GONE);
            return;
        }
        if (show) {
            if (v.getVisibility() == View.VISIBLE && lp.height != 0) {
                return;
            }
            v.setVisibility(View.VISIBLE);
            int width = v.getWidth();
            if (width <= 0) {
                View parent = (View) v.getParent();
                width = parent == null ? 0 : parent.getWidth();
            }
            v.measure(View.MeasureSpec.makeMeasureSpec(Math.max(0, width), View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            final int target = v.getMeasuredHeight();
            if (target <= 0) {
                lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                v.setLayoutParams(lp);
                v.setAlpha(1f);
                return;
            }
            lp.height = 0;
            v.setLayoutParams(lp);
            v.setAlpha(0f);
            v.setTranslationY(-dp(v.getContext(), 4));
            ValueAnimator animator = ValueAnimator.ofInt(0, target);
            animator.setDuration(260L);
            animator.setInterpolator(new DecelerateInterpolator());
            animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                public void onAnimationUpdate(ValueAnimator a) {
                    int h = ((Integer) a.getAnimatedValue()).intValue();
                    lp.height = h;
                    v.setLayoutParams(lp);
                    float f = target <= 0 ? 1f : h / (float) target;
                    v.setAlpha(f);
                    v.setTranslationY(-dp(v.getContext(), 4) * (1f - f));
                }
            });
            animator.addListener(new android.animation.AnimatorListenerAdapter() {
                public void onAnimationEnd(android.animation.Animator a) {
                    if (VISIBILITY_ANIMATORS.get(v) != a) {
                        return;
                    }
                    lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                    v.setLayoutParams(lp);
                    v.setAlpha(1f);
                    v.setTranslationY(0f);
                    VISIBILITY_ANIMATORS.remove(v);
                }
            });
            VISIBILITY_ANIMATORS.put(v, animator);
            animator.start();
        } else {
            if (v.getVisibility() != View.VISIBLE) {
                return;
            }
            final int start = v.getHeight();
            if (start <= 0) {
                v.setVisibility(View.GONE);
                lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                v.setLayoutParams(lp);
                return;
            }

            ValueAnimator animator = ValueAnimator.ofInt(start, 0);
            animator.setDuration(220L);
            animator.setInterpolator(new DecelerateInterpolator());
            animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                public void onAnimationUpdate(ValueAnimator a) {
                    int h = ((Integer) a.getAnimatedValue()).intValue();
                    lp.height = h;
                    v.setLayoutParams(lp);
                    v.setAlpha(start <= 0 ? 0f : h / (float) start);
                }
            });
            animator.addListener(new android.animation.AnimatorListenerAdapter() {
                public void onAnimationEnd(android.animation.Animator a) {
                    if (VISIBILITY_ANIMATORS.get(v) != a) {
                        return;
                    }
                    v.setVisibility(View.GONE);
                    lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                    v.setLayoutParams(lp);
                    v.setAlpha(1f);
                    VISIBILITY_ANIMATORS.remove(v);
                }
            });
            VISIBILITY_ANIMATORS.put(v, animator);
            animator.start();
        }
    }}
