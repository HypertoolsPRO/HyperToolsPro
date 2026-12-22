package com.dsh.pillmaster;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/**
 * 屏幕缺口预览：竖屏显示摄像头缺口，横屏隐藏缺口；
 * 内容始终避让挖孔区，缺口内侧圆角与屏幕外侧圆角都按真机观感绘制。
 */
final class CutoutPreviewView extends View {

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF screen = new RectF();
    private final RectF content = new RectF();
    private final Path outerPath = new Path();
    private final Path screenPath = new Path();
    private final Path notchPath = new Path();
    private Cfg cfg = Cfg.defaults();

    CutoutPreviewView(Context c) {
        super(c);
        setLayerType(LAYER_TYPE_SOFTWARE, null);
    }

    void setCfg(Cfg c) {
        cfg = c == null ? Cfg.defaults() : c;
        invalidate();
    }

    private float dp(float v) {
        return Ui.dp(getContext(), v);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        boolean landscape = cfg.hideCutout;

        // 外侧：预览卡整体圆角 + 渐变底
        outerPath.reset();
        outerPath.addRoundRect(new RectF(0, 0, w, h), dp(18), dp(18), Path.Direction.CW);
        canvas.save();
        canvas.clipPath(outerPath);
        p.setShader(new LinearGradient(0, 0, w, h,
                Ui.PREVIEW_TOP, Ui.PREVIEW_BOTTOM, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, p);
        p.setShader(null);

        // 屏幕外框：按真机比例给更大的外侧圆角
        if (landscape) {
            screen.set(w * 0.12f, h * 0.15f, w * 0.88f, h * 0.70f);
        } else {
            screen.set(w * 0.32f, h * 0.08f, w * 0.68f, h * 0.76f);
        }
        float sr = dp(landscape ? 16 : 18);
        screenPath.reset();
        screenPath.addRoundRect(screen, sr, sr, Path.Direction.CW);

        p.setShadowLayer(dp(10), 0, dp(4), 0x33000000);
        p.setColor(Ui.NIGHT ? 0xFF1A1E25 : 0xFFFFFFFF);
        canvas.drawRoundRect(screen, sr, sr, p);
        p.clearShadowLayer();

        float statusH = landscape ? screen.height() * 0.20f : dp(16);
        float notchH = dp(12);

        // 缺口：顶部居中的胶囊，只圆下侧两角 —— 即缺口内侧圆角
        notchPath.reset();
        if (!landscape) {
            float notchW = Math.min(screen.width() * 0.36f, dp(44));
            float nr = notchH * 0.66f;
            RectF n = new RectF(screen.centerX() - notchW / 2f, screen.top,
                    screen.centerX() + notchW / 2f, screen.top + notchH);
            notchPath.addRoundRect(n, new float[]{0, 0, 0, 0, nr, nr, nr, nr},
                    Path.Direction.CW);
        }

        // 屏幕内容：状态栏 / 内容区都裁进屏幕圆角，避免直角戳出外框
        canvas.save();
        canvas.clipPath(screenPath);
        content.set(screen.left, screen.top + statusH, screen.right, screen.bottom);
        p.setColor(Ui.NIGHT ? 0x1FFFFFFF : 0x123A5A78);
        canvas.drawRect(content, p);

        // 状态栏压在内容之上，进入挖孔区时也能看出状态栏范围
        p.setColor(Ui.NIGHT ? 0x33000000 : 0x14000000);
        canvas.drawRect(screen.left, screen.top, screen.right, screen.top + statusH, p);
        p.setColor(Ui.NIGHT ? 0x99FFFFFF : 0x991A1A1A);
        canvas.drawCircle(screen.left + dp(10), screen.top + statusH / 2f, dp(1.6f), p);
        canvas.drawCircle(screen.right - dp(10), screen.top + statusH / 2f, dp(1.6f), p);
        canvas.restore();

        // 缺口本体 + 摄像头（盖在内容之上）
        if (!landscape) {
            p.setColor(0xFF0C1016);
            canvas.drawPath(notchPath, p);
            float cy = screen.top + notchH * 0.42f;
            p.setColor(0xFF1F2937);
            canvas.drawCircle(screen.centerX(), cy, dp(3.0f), p);
            p.setColor(0xFF06090D);
            canvas.drawCircle(screen.centerX(), cy, dp(1.9f), p);
        }

        // 屏幕描边：外侧圆角收一道细线
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp(1));
        p.setColor(Ui.NIGHT ? 0x33FFFFFF : 0x1F000000);
        canvas.drawRoundRect(screen, sr, sr, p);
        p.setStyle(Paint.Style.FILL);

        p.setColor(Ui.TEXT3);
        p.setTextSize(Ui.sp(getContext(), 10.5f));
        String s1 = landscape ? ModuleText.tr("横屏：缺口已隐藏") : ModuleText.tr("竖屏：保留摄像头缺口");
        String s2 = ModuleText.tr("内容避让挖孔区");
        canvas.drawText(s1, dp(14), h - dp(26), p);
        canvas.drawText(s2, dp(14), h - dp(12), p);
        canvas.restore();
    }
}
