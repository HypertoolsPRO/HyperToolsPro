package com.dsh.pillmaster;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

/** 设置页里的效果预览：暗色壁纸 + 真实取色算法画出来的小白条，可拖动试滑动跟随。 */
final class PreviewView extends View {



    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private Cfg cfg = Cfg.defaults();
    private float lift;
    private float dragStartY;
    private boolean dragging;
    private long shownAt;
    private long lastFrameAt;
    private float autoAlpha = 1f;
    private float shownPh = -1f;
    private float shownBg = -1f;

    PreviewView(Context c) {
        super(c);
        setLayerType(LAYER_TYPE_SOFTWARE, null);
    }

    void setCfg(Cfg c) {
        this.cfg = c;
        shownAt = SystemClock.uptimeMillis();
        autoAlpha = 1f;
        lastFrameAt = 0L;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        float r = Ui.dp(getContext(), 20);

        android.graphics.Path clip = new android.graphics.Path();
        clip.addRoundRect(new RectF(0, 0, w, h), r, r, android.graphics.Path.Direction.CW);
        canvas.save();
        canvas.clipPath(clip);

        long now = SystemClock.uptimeMillis();
        if (shownAt == 0L) {
            shownAt = now;
        }
        if (lastFrameAt == 0L) {
            lastFrameAt = now;
        }
        long dt = Math.max(1L, Math.min(80L, now - lastFrameAt));
        lastFrameAt = now;
        if (cfg.showMode == Cfg.SHOW_AUTO) {
            long hideAt = shownAt + Cfg.clamp(cfg.autoHideMs, 500, 10000);
            if (now >= hideAt) {
                autoAlpha = Math.max(0f, autoAlpha - dt / 220f);
            } else {
                autoAlpha = 1f;
            }
            if (autoAlpha > 0f) {
                postInvalidateOnAnimation();
            }
        } else {
            autoAlpha = 1f;
        }

        paint.setShader(new LinearGradient(0, 0, w, h,
                Ui.PREVIEW_TOP, Ui.PREVIEW_BOTTOM, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, paint);
        paint.setShader(null);

        // 假壁纸：一团柔光 + 底部压暗，方便看“融入”效果
        paint.setColor(Ui.NIGHT ? 0x1A7FB8FF : 0x1A6EA8FF);
        canvas.drawCircle(w * 0.78f, h * 0.24f, w * 0.3f, paint);
        paint.setColor(Ui.NIGHT ? 0x0DFFFFFF : 0x12000000);
        canvas.drawCircle(w * 0.2f, h * 0.7f, w * 0.24f, paint);
        paint.setColor(Ui.NIGHT ? 0x33000000 : 0x14000000);
        canvas.drawRect(0, h * 0.66f, w, h, paint);

        // 高度/背景垫高做插值，滑条拖动时预览跟着平滑变化
        float targetPh = Ui.dp(getContext(), Cfg.clamp(cfg.handleHeightDp, 2, 16));
        float targetBg = Ui.dp(getContext(), Cfg.clamp(cfg.liftHeightDp, 0, 24));
        if (shownPh < 0f) shownPh = targetPh;
        if (shownBg < 0f) shownBg = targetBg;
        float k = 1f - (float) Math.pow(0.001f, dt / 180f);
        shownPh += (targetPh - shownPh) * k;
        shownBg += (targetBg - shownBg) * k;
        if (Math.abs(targetPh - shownPh) > 0.15f || Math.abs(targetBg - shownBg) > 0.15f) {
            postInvalidateOnAnimation();
        }

        float pw = Math.min(w * 0.46f * (Cfg.clamp(cfg.lenScale, 40, 240) / 100.0f), w * 0.86f);
        float ph = Math.max(Ui.dp(getContext(), 2.5f), shownPh);
        float cx = w / 2.0f;
        float cy = h * 0.85f + lift + Cfg.clamp(cfg.handleOffsetDp, -5, 5)
                * getResources().getDisplayMetrics().density;

        // 背景垫高：底部一条随高度变化的半透明垫层，和真实导航栏位置一致
        if (shownBg > 0.8f) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Ui.NIGHT ? 0x22FFFFFF : 0x18000000);
            float top = Math.max(0f, h - shownBg);
            canvas.drawRoundRect(new RectF(0, top, w, h + ph),
                    Ui.dp(getContext(), 10), Ui.dp(getContext(), 10), paint);
        }

        rect.set(cx - pw / 2, cy - ph / 2, cx + pw / 2, cy + ph / 2);

        boolean hidden = cfg.showMode == Cfg.SHOW_HIDE
                || (cfg.showMode == Cfg.SHOW_AUTO && autoAlpha <= 0.001f);
        int color = previewColor();
        int baseAlpha = Color.alpha(color);
        color = (color & 0xFFFFFF) | (Math.round(baseAlpha * (hidden ? 0f : autoAlpha)) << 24);

        if (hidden) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Ui.dp(getContext(), 1.5f));
            paint.setColor(Ui.NIGHT ? 0x66FFFFFF : 0x55000000);
            canvas.drawRoundRect(rect, ph / 2, ph / 2, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Ui.TEXT3);
            paint.setTextSize(Ui.sp(getContext(), 11));
            canvas.drawText(cfg.showMode == Cfg.SHOW_AUTO ? ModuleText.tr("已自动隐藏") : ModuleText.tr("已隐藏"),
                    cx - pw * 0.22f, rect.top - Ui.dp(getContext(), 30), paint);
        } else if (cfg.alpha <= 0) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Ui.dp(getContext(), 1.5f));
            paint.setColor(Ui.NIGHT ? 0x55FFFFFF : 0x44000000);
            canvas.drawRoundRect(rect, ph / 2, ph / 2, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Ui.TEXT3);
            paint.setTextSize(Ui.sp(getContext(), 11));
            canvas.drawText(ModuleText.tr("0% 完全透明"), cx - pw * 0.18f, rect.top - Ui.dp(getContext(), 30), paint);
        } else {
            paint.setColor(0x40000000);
            drawPill(canvas, new RectF(rect.left, rect.top + Ui.dp(getContext(), 2f),
                    rect.right, rect.bottom + Ui.dp(getContext(), 2f)), ph);
            paint.setColor(color);
            drawPill(canvas, rect, ph);
        }

        paint.setColor(Ui.TEXT3);
        paint.setTextSize(Ui.sp(getContext(), 10.5f));
        String tip = cfg.showMode == Cfg.SHOW_AUTO
                ? ModuleText.tr("3 秒后自动隐藏 · 上下拖动可唤醒")
                : ModuleText.tr("上下拖动试试滑动跟随");
        canvas.drawText(tip, Ui.dp(getContext(), 14),
                rect.top - Ui.dp(getContext(), 12), paint);
        canvas.restore();
    }

    private void drawPill(Canvas canvas, RectF r, float ph) {
        if (cfg.pillSegments != 3) {
            canvas.drawRoundRect(r, ph / 2, ph / 2, paint);
            return;
        }
        float gap = Ui.dp(getContext(), Cfg.clamp(cfg.segGapDp, 0, 20));
        gap = Math.min(gap, r.width() / 4f);
        float avail = r.width() - gap * 2f;
        if (avail <= 1f) {
            canvas.drawRoundRect(r, ph / 2, ph / 2, paint);
            return;
        }
        float mid = Cfg.clamp(cfg.segMiddle, 20, 200);
        float side = Math.max(10f, (300f - mid) / 2f);
        float sum = mid + side * 2f;
        float[] weights = new float[]{side, mid, side};
        float left = r.left;
        for (int i = 0; i < 3; i++) {
            float seg = avail * weights[i] / sum;
            canvas.drawRoundRect(new RectF(left, r.top, left + seg, r.bottom),
                    ph / 2, ph / 2, paint);
            left += seg + gap;
        }
    }

    /** 预览里的条子颜色：官方自动时按预览场景亮度模拟系统的黑/白反色。 */
    private int previewColor() {
        int base;
        if (cfg.pillColor == Cfg.PILL_CUSTOM) {
            base = cfg.pillCustomColor | 0xFF000000;
        } else {
            base = Ui.NIGHT ? 0x80FFFFFF : 0x66000000;
        }
        int a = Math.round(Color.alpha(base) * (Cfg.clamp(cfg.alpha, 1, 120) / 100.0f));
        if (a > 255) {
            a = 255;
        }
        if (a > 0 && a < 6) {
            a = 6;
        }
        return (base & 0xFFFFFF) | (a << 24);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                dragging = true;
                dragStartY = e.getY();
                lift = 0f;
                shownAt = SystemClock.uptimeMillis();
                autoAlpha = 1f;
                lastFrameAt = 0L;
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (dragging) {
                    shownAt = SystemClock.uptimeMillis();
                    autoAlpha = 1f;
                    float dy = e.getY() - dragStartY;
                    float max = Ui.dp(getContext(), 40);
                    lift = Math.max(-max, Math.min(0f, dy * 0.7f));
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                bounceBack();
                return true;
            default:
                return super.onTouchEvent(e);
        }
    }

    private void bounceBack() {
        postOnAnimation(new Runnable() {
            public void run() {
                lift *= 0.72f;
                if (Math.abs(lift) < 0.6f) {
                    lift = 0f;
                    invalidate();
                } else {
                    invalidate();
                    postOnAnimation(this);
                }
            }
        });
    }
}
