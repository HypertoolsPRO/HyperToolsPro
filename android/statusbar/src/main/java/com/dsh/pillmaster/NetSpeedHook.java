package com.dsh.pillmaster;

import android.graphics.Typeface;
import android.net.TrafficStats;
import android.os.Handler;
import android.os.Message;
import android.os.SystemClock;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.AbsoluteSizeSpan;
import android.util.TypedValue;

import android.view.ViewGroup;
import android.widget.TextView;

import java.lang.reflect.Field;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * 状态栏网速图标：把数值/单位合成到一个 TextView，并处理双行、字号、对齐和间距。
 * 文本合成思路参考 HyperCeiler 的网络指示器实现，保留本模块的箭头/圆点选项。
 */
final class NetSpeedHook {

    private static final String VIEW = "com.android.systemui.statusbar.views.NetworkSpeedView";
    private static final String CONTROLLER = "com.android.systemui.statusbar.policy.NetworkSpeedController";

    static volatile boolean installed;
    static volatile int applied;
    private static ClassLoader hookLoader;
    private static java.lang.ref.WeakReference<android.view.View> lastView =
            new java.lang.ref.WeakReference<android.view.View>(null);
    /** 网速数字 TextView；系统绕过视图方法直接 setText 时用它兜底。 */
    private static java.lang.ref.WeakReference<TextView> lastNum =
            new java.lang.ref.WeakReference<TextView>(null);
    /** 原生单位 TextView；它一旦被系统改写，也要立即重新合成数值/单位。 */
    private static java.lang.ref.WeakReference<TextView> lastUnit =
            new java.lang.ref.WeakReference<TextView>(null);
    private static long lastRx = -1L;
    private static long lastTx = -1L;
    private static long lastAt;
    private static String lastDual = "↓ --\n↑ --";
    private static volatile boolean applying;
    private static long lastFixLog;
    /** 网速视图最近一次由系统写入的原始“数值/单位”。状态栏、锁屏等可能各有自己的视图。 */
    private static final java.util.Map<android.view.View, RawText> rawTexts =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<android.view.View, RawText>());
    /** 每个网速视图首次套用自定义样式前的官方状态；状态栏/锁屏/控制中心可能各有一份。 */
    private static final java.util.Map<android.view.View, Baseline> baselines =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<android.view.View, Baseline>());

    private static final class RawText {
        final String number;
        final String unit;

        RawText(String number, String unit) {
            this.number = number == null ? "" : number;
            this.unit = unit == null ? "" : unit;
        }
    }

    private static final class TextState {
        final String text;
        final float textSize;
        final Typeface typeface;
        final android.content.res.ColorStateList colors;
        final float letterSpacing;
        final float textScaleX;
        final int shadowColor;
        final float shadowDx;
        final float shadowDy;
        final float shadowRadius;
        final String fontFeatureSettings;
        final int alignment;
        final int maxLines;
        final boolean includeFontPadding;
        final float lineSpacingExtra;
        final float lineSpacingMultiplier;
        final int paddingLeft;
        final int paddingTop;
        final int paddingRight;
        final int paddingBottom;
        final float translationY;
        final int visibility;
        final int width;

        TextState(TextView view) {
            text = view.getText() == null ? "" : view.getText().toString();
            textSize = view.getTextSize();
            typeface = view.getTypeface();
            colors = view.getTextColors();
            letterSpacing = view.getLetterSpacing();
            textScaleX = view.getTextScaleX();
            shadowColor = view.getShadowColor();
            shadowDx = view.getShadowDx();
            shadowDy = view.getShadowDy();
            shadowRadius = view.getShadowRadius();
            fontFeatureSettings = view.getFontFeatureSettings();
            alignment = view.getTextAlignment();
            maxLines = view.getMaxLines();
            includeFontPadding = view.getIncludeFontPadding();
            lineSpacingExtra = view.getLineSpacingExtra();
            lineSpacingMultiplier = view.getLineSpacingMultiplier();
            paddingLeft = view.getPaddingLeft();
            paddingTop = view.getPaddingTop();
            paddingRight = view.getPaddingRight();
            paddingBottom = view.getPaddingBottom();
            translationY = view.getTranslationY();
            visibility = view.getVisibility();
            ViewGroup.LayoutParams layoutParams = view.getLayoutParams();
            width = layoutParams == null ? Integer.MIN_VALUE : layoutParams.width;
        }

        void restore(TextView view) {
            ViewGroup.LayoutParams layoutParams = view.getLayoutParams();
            if (layoutParams != null && width != Integer.MIN_VALUE) {
                layoutParams.width = width;
                view.setLayoutParams(layoutParams);
            }
            view.setTextSize(TypedValue.COMPLEX_UNIT_PX, textSize);
            view.setTypeface(typeface);
            if (colors != null) {
                view.setTextColor(colors);
            }
            view.setLetterSpacing(letterSpacing);
            view.setTextScaleX(textScaleX);
            view.setShadowLayer(shadowRadius, shadowDx, shadowDy, shadowColor);
            view.setFontFeatureSettings(fontFeatureSettings);
            view.setTextAlignment(alignment);
            view.setSingleLine(maxLines == 1);
            view.setMaxLines(maxLines);
            view.setIncludeFontPadding(includeFontPadding);
            view.setLineSpacing(lineSpacingExtra, lineSpacingMultiplier);
            view.setPadding(paddingLeft, paddingTop, paddingRight, paddingBottom);
            view.setTranslationY(translationY);
            view.setVisibility(visibility);
            view.setText(text);
        }
    }

    private static final class Baseline {
        final TextState number;
        final TextState unit;
        final int paddingStart;
        final int paddingTop;
        final int paddingEnd;
        final int paddingBottom;
        final float translationY;
        final boolean clipChildren;
        final boolean clipToPadding;

        Baseline(android.view.View view, TextView number, TextView unit) {
            this.number = new TextState(number);
            this.unit = unit == null ? null : new TextState(unit);
            paddingStart = view.getPaddingStart();
            paddingTop = view.getPaddingTop();
            paddingEnd = view.getPaddingEnd();
            paddingBottom = view.getPaddingBottom();
            translationY = view.getTranslationY();
            if (view instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) view;
                clipChildren = group.getClipChildren();
                clipToPadding = group.getClipToPadding();
            } else {
                clipChildren = true;
                clipToPadding = true;
            }
        }
    }

    private static void captureBaseline(android.view.View view, TextView number, TextView unit) {
        synchronized (baselines) {
            if (baselines.containsKey(view)) {
                return;
            }
            baselines.put(view, new Baseline(view, number, unit));
        }
    }

    private static void restoreAllBaselines() {
        java.util.List<android.view.View> views;
        synchronized (baselines) {
            views = new java.util.ArrayList<android.view.View>(baselines.keySet());
        }
        for (android.view.View view : views) {
            restoreBaseline(view);
            view.requestLayout();
        }
    }

    private static void restoreBaseline(android.view.View view) {
        Baseline saved;
        synchronized (baselines) {
            saved = baselines.remove(view);
        }
        if (saved == null) {
            return;
        }
        Object numberObject = XposedHelpers.getObjectField(view, "mNetworkSpeedNumberText");
        Object unitObject = XposedHelpers.getObjectField(view, "mNetworkSpeedUnitText");
        if (numberObject instanceof TextView) {
            saved.number.restore((TextView) numberObject);
            if (saved.unit != null && unitObject instanceof TextView) {
                saved.unit.restore((TextView) unitObject);
            }
        }
        view.setPaddingRelative(saved.paddingStart, saved.paddingTop, saved.paddingEnd, saved.paddingBottom);
        view.setTranslationY(saved.translationY);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            group.setClipChildren(saved.clipChildren);
            group.setClipToPadding(saved.clipToPadding);
        }
    }

    private NetSpeedHook() {
    }

    static synchronized void install(ClassLoader cl) {
        hookLoader = cl;
        if (installed) return;
        // 默认关闭网速功能时不要挂全局 TextView.setText / onAttachedToWindow 级别的 Hook。
        // 首次打开该功能后由 reapply() 延迟安装，可显著减少 SystemUI 的常驻 Hook。
        Cfg initial = Core.cfg;
        if (initial != null && !initial.netEnabled) return;
        // 不再在每次加载时强制打开系统的「显示网速」开关：
        // 用户手动关掉后，重启手机 / 重启系统界面都不应该被模块重新打开。
        try {
            Class<?> view = XposedHelpers.findClassIfExists(VIEW, cl);
            if (view != null) {
                XC_MethodHook applyHook = new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        apply((android.view.View) param.thisObject);
                    }
                };
                XposedBridge.hookAllMethods(view, "onFinishInflate", applyHook);
                XposedBridge.hookAllMethods(view, "updateNetworkSpeed$1", applyHook);
                XposedBridge.hookAllMethods(view, "updateResources$15", applyHook);
                XposedBridge.hookAllMethods(view, "updateVisibility", applyHook);
                // 数值和单位分别放在两个 TextView 时，系统更新和自定义图标很容易叠字。
                // 这里先保存系统传入的原始“数值/单位”，渲染时再合成一份完整文本，
                // 并隐藏单位 TextView；双行样式仍直接把两行文本交给系统写入。
                XposedBridge.hookAllMethods(view, "setNetworkSpeed", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        try {
                            Cfg c = Core.cfg;
                            if (c == null || !c.netEnabled || param.args.length < 2) return;
                            Object target = param.thisObject;
                            if (target instanceof android.view.View) {
                                rawTexts.put((android.view.View) target, new RawText(
                                        asText(param.args[0]), asText(param.args[1])));
                            }
                            if (c.netStyle != 2) return;
                            param.args[0] = dualText(c.netIndicator, c.netHideUnit);
                            param.args[1] = "";
                        } catch (Throwable ignored) {
                        }
                    }
                });
            }
        } catch (Throwable t) {
            Xlog.e("netspeed", "NetworkSpeedView hook 失败", t);
        }

        try {
            Class<?> controller = XposedHelpers.findClassIfExists(CONTROLLER, cl);
            if (controller != null) {
                Field f = controller.getDeclaredField("mBgHandler");
                f.setAccessible(true);
                Class<?> handler = f.getType();
                XposedBridge.hookAllMethods(handler, "handleMessage", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        try {
                            Cfg c = Core.cfg;
                            if (c == null || !c.netEnabled || param.args.length == 0
                                    || !(param.args[0] instanceof Message)) {
                                return;
                            }
                            Message msg = (Message) param.args[0];
                            if (msg.what != 200001) {
                                return;
                            }
                            Handler h = (Handler) param.thisObject;
                            h.removeMessages(200001);
                            h.sendEmptyMessageDelayed(200001, 1000L);
                        } catch (Throwable ignored) {
                        }
                    }
                });
            }
        } catch (Throwable t) {
            Xlog.e("netspeed", "NetworkSpeedController hook 失败", t);
        }

        // 系统偶尔会绕过 updateNetworkSpeed 直接 setText；这里盯住网速数字 TextView，
        // 一旦合成文本被系统改写，立即补回，避免又出现数值/单位叠字。
        try {
            XC_MethodHook guard = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    keepCustomText(param.thisObject, param.args.length > 0 ? param.args[0] : null);
                }
            };
            XposedBridge.hookAllMethods(TextView.class, "setText", guard);
            XposedBridge.hookAllMethods(TextView.class, "setTextSize", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    keepCustomText(param.thisObject, null);
                }
            });
            Xlog.boot("netspeed", "网速文本兜底已安装");
        } catch (Throwable t) {
            Xlog.e("netspeed", "网速文本兜底安装失败", t);
        }
        installed = true;
        Cfg boot = Core.cfg;
        Xlog.i("netspeed", "网速图标 Hook 已安装 cfg="
                + (boot == null ? "null" : ("net=" + boot.netEnabled
                + " size=" + boot.netFontSize + " bold=" + boot.netBold
                + " align=" + boot.netAlign)));
    }

    /** 配置晚到（开机后才下发）时，对已经在显示的网速视图重新套一遍样式。 */
    static void reapply() {
        try {
            Cfg current = Core.cfg;
            if (current == null) return;
            if (!current.netEnabled) {
                restoreAllBaselines();
                return;
            }
            if (!installed && hookLoader != null) {
                install(hookLoader);
            }
            android.view.View v = lastView.get();
            if (v == null) {
                Xlog.i("netspeed", "配置更新时还没有网速视图");
                return;
            }
            apply(v);
            v.requestLayout();
            Xlog.i("netspeed", "配置更新后已重新套用样式");
        } catch (Throwable t) {
            Xlog.e("netspeed", "重新套用失败", t);
        }
    }

    /** 数值/单位合成文本被系统改写时补回，避免两个 TextView 再次叠字。 */
    private static void keepCustomText(Object target, Object text) {
        TextView num = lastNum.get();
        if (num == null || applying) {
            return;
        }
        boolean numberChanged = target == num;
        if (!numberChanged) {
            TextView unit = lastUnit.get();
            if (unit == null || target != unit) {
                return;
            }
        }
        Cfg c = Core.cfg;
        if (c == null || !c.netEnabled) {
            return;
        }
        if (!numberChanged && c.netStyle == 2) {
            // 双行样式完全由网速数值驱动，单位 TextView 的变化无需再次排版。
            return;
        }
        android.view.View v = lastView.get();
        if (v == null) {
            return;
        }
        String expected;
        if (c.netStyle == 2) {
            expected = lastDual;
        } else {
            RawText raw = rawTexts.get(v);
            if (raw == null) {
                return;
            }
            expected = totalPlain(c, raw.number, raw.unit, c.netStyle == 1);
        }
        if (numberChanged && text != null && expected.contentEquals(asText(text))) {
            return;
        }
        long now = android.os.SystemClock.elapsedRealtime();
        if (now - lastFixLog > 30000L) {
            lastFixLog = now;
            Xlog.boot("netspeed", "系统改写了网速文本，已重新应用合成文本");
        }
        applying = true;
        try {
            apply(v);
            v.requestLayout();
        } catch (Throwable t) {
            Xlog.d("netspeed", "补回合成文本失败: " + t);
        } finally {
            applying = false;
        }
    }

    private static String asText(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private static String stripNativeIndicator(String text) {
        String value = asText(text).trim();
        return value.replaceFirst("^[↓↑⇅•△▽▲▼☖☗⛉⛊]\\s*", "").trim();
    }

    private static String visibleUnit(Cfg c, String unit) {
        String value = asText(unit).trim();
        // 保持现有开关语义：只隐藏低速 B/s 单位，KB/s、MB/s 等仍保留。
        if (c.netHideUnit && "B/s".equalsIgnoreCase(value)) {
            return "";
        }
        return value;
    }

    private static String totalPlain(Cfg c, String rawNumber, String rawUnit, boolean twoLines) {
        String number = stripNativeIndicator(rawNumber);
        String unit = visibleUnit(c, rawUnit);
        String prefix = c.netIndicator == 2 ? "⇅ " : c.netIndicator == 3 ? "• " : "";
        if (!twoLines) {
            return prefix + number + (unit.isEmpty() ? "" : " " + unit);
        }
        String result = prefix + number;
        if (!unit.isEmpty()) {
            // 图标占一列，第二行缩进到数值下面，避免单位跑到圆点/箭头下方。
            result += "\n" + (prefix.isEmpty() ? "" : "  ") + unit;
        }
        return result;
    }

    private static CharSequence totalText(Cfg c, String rawNumber, String rawUnit,
                                          boolean twoLines, float unitSizePx) {
        String number = stripNativeIndicator(rawNumber);
        String unit = visibleUnit(c, rawUnit);
        String prefix = c.netIndicator == 2 ? "⇅ " : c.netIndicator == 3 ? "• " : "";
        StringBuilder builder = new StringBuilder();
        builder.append(prefix).append(number);
        int unitStart = -1;
        if (!unit.isEmpty()) {
            if (twoLines) {
                builder.append('\n').append(prefix.isEmpty() ? "" : "  ");
            } else {
                builder.append(' ');
            }
            unitStart = builder.length();
            builder.append(unit);
        }
        SpannableStringBuilder result = new SpannableStringBuilder(builder.toString());
        if (unitStart >= 0 && unitSizePx > 0f) {
            // 保留系统原本“单位比数值略小”的层级；全部塞进一个 TextView 后仍要视觉一致。
            result.setSpan(new AbsoluteSizeSpan(Math.max(1, Math.round(unitSizePx)), false),
                    unitStart, unitStart + unit.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return result;
    }

    private static RawText rawFor(android.view.View view, TextView number, TextView unit) {
        RawText cached = rawTexts.get(view);
        String rawUnit = "";
        if (unit != null && unit.getText() != null) {
            rawUnit = unit.getText().toString();
        }
        if (rawUnit.isEmpty() && cached != null) {
            rawUnit = cached.unit;
        }

        // 优先读取系统保存的原始数值字段；如果它已经被双行/单行自定义文本覆盖，
        // 就退回最近一次 setNetworkSpeed 传进来的原始值。
        String rawNumber = null;
        try {
            Object value = XposedHelpers.getObjectField(view, "mNetworkSpeedNumber");
            if (value != null) {
                String candidate = String.valueOf(value);
                if (!candidate.isEmpty() && !looksComposed(candidate, rawUnit)) {
                    rawNumber = candidate;
                }
            }
        } catch (Throwable ignored) {
        }
        if (rawNumber == null && cached != null) {
            rawNumber = cached.number;
        }
        if (rawNumber == null) {
            rawNumber = number.getText() == null ? "" : number.getText().toString();
        }
        RawText result = new RawText(rawNumber, rawUnit);
        rawTexts.put(view, result);
        return result;
    }

    private static boolean looksComposed(String value, String unit) {
        if (value == null) {
            return false;
        }
        if (value.indexOf('\n') >= 0) {
            // 双行样式（无论是我们的“默认”还是上下行）都会带换行。
            return true;
        }
        // 单行合成文本会把单位一起放进数字字段；原生数值字段通常只有数字。
        return unit != null && !unit.isEmpty() && value.contains(unit);
    }

    private static String dualText(int indicator, boolean hideUnit) {
        long now = SystemClock.elapsedRealtime();
        long rx = TrafficStats.getTotalRxBytes();
        long tx = TrafficStats.getTotalTxBytes();
        if (lastAt == 0L || lastRx < 0L) {
            lastAt = now;
            lastRx = rx;
            lastTx = tx;
            return lastDual;
        }
        long dt = now - lastAt;
        if (dt < 500L) {
            return lastDual;
        }
        long dRx = Math.max(0L, rx - lastRx);
        long dTx = Math.max(0L, tx - lastTx);
        lastAt = now;
        lastRx = rx;
        lastTx = tx;
        String downPrefix = indicator == 2 ? "↓ " : indicator == 3 ? "• " : "";
        String upPrefix = indicator == 2 ? "↑ " : indicator == 3 ? "• " : "";
        String down = speedText(dRx * 1000L / dt);
        String up = speedText(dTx * 1000L / dt);
        if (hideUnit) {
            down = down.replace(" B/s", "");
            up = up.replace(" B/s", "");
        }
        lastDual = downPrefix + down + "\n" + upPrefix + up;
        return lastDual;
    }

    private static String speedText(long bytesPerSec) {
        if (bytesPerSec >= 1024L * 1024L) {
            return String.format(java.util.Locale.US, "%.1f MB/s", bytesPerSec / 1048576f);
        }
        if (bytesPerSec >= 1024L) {
            return String.format(java.util.Locale.US, "%.1f KB/s", bytesPerSec / 1024f);
        }
        return bytesPerSec + " B/s";
    }

    private static void apply(android.view.View v) {
        applying = true;
        try {
            Cfg c = Core.cfg;
            if (c == null) {
                return;
            }
            if (!c.netEnabled) {
                restoreBaseline(v);
                return;
            }
            applied++;
            lastView = new java.lang.ref.WeakReference<android.view.View>(v);
            Object n = XposedHelpers.getObjectField(v, "mNetworkSpeedNumberText");
            Object u = XposedHelpers.getObjectField(v, "mNetworkSpeedUnitText");
            if (!(n instanceof TextView)) {
                return;
            }
            TextView num = (TextView) n;
            TextView unit = u instanceof TextView ? (TextView) u : null;
            captureBaseline(v, num, unit);
            lastNum = new java.lang.ref.WeakReference<TextView>(num);
            lastUnit = new java.lang.ref.WeakReference<TextView>(unit);
            RawText raw = rawFor(v, num, unit);

            if (c.netClockStyle) {
                int style = v.getResources().getIdentifier(
                        "TextAppearance.StatusBar.Clock", "style", "com.android.systemui");
                if (style != 0) {
                    num.setTextAppearance(style);
                    if (unit != null) {
                        unit.setTextAppearance(style);
                    }
                }
            }

            // 米客的 13 是“默认”，只有大于 13 才按一半比例放大
            if (c.netFontSize > 13) {
                float size = Cfg.clamp(c.netFontSize, 14, 30) * 0.5f;
                num.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
                if (unit != null) {
                    unit.setTextSize(TypedValue.COMPLEX_UNIT_SP, size * 0.78f);
                }
            }
            int weightPct = Cfg.clamp(c.netWeightPct, 0, 100);
            if (weightPct > 0) {
                Typeface face = null;
                if (android.os.Build.VERSION.SDK_INT >= 28) {
                    face = Typeface.create(Typeface.create("sans-serif", Typeface.NORMAL),
                            400 + weightPct * 5, false);
                } else if (weightPct >= 40) {
                    face = Typeface.DEFAULT_BOLD;
                }
                if (face != null) {
                    num.setTypeface(face);
                    if (unit != null) {
                        unit.setTypeface(face);
                    }
                }
            }

            if (c.netAlign >= 2) {
                int align = c.netAlign == 2 ? TextView.TEXT_ALIGNMENT_VIEW_START
                        : c.netAlign == 3 ? TextView.TEXT_ALIGNMENT_CENTER
                        : TextView.TEXT_ALIGNMENT_VIEW_END;
                num.setTextAlignment(align);
            }

            if (unit != null) {
                if (c.netAlign >= 2) {
                    unit.setTextAlignment(c.netAlign == 2 ? TextView.TEXT_ALIGNMENT_VIEW_START
                            : c.netAlign == 3 ? TextView.TEXT_ALIGNMENT_CENTER
                            : TextView.TEXT_ALIGNMENT_VIEW_END);
                }
                // 完整的“数值+单位”统一写进数字 TextView，原生单位 TextView 必须隐藏。
                // 否则两个 View 各自排版，就会出现截图中 ·KB/s 与数值叠在一起的样子。
                unit.setVisibility(android.view.View.GONE);
                unit.setTranslationY(0f);
            }

            v.setPaddingRelative((int) Core.dp(c.netMarginLeft), 0,
                    (int) Core.dp(c.netMarginRight), 0);
            v.setTranslationY(Core.dp((c.netOffsetY - 8) * 0.5f));

            int fixed = Cfg.clamp(c.netFixedWidth, 0, 100);
            ViewGroup.LayoutParams lp = num.getLayoutParams();
            if (lp != null && fixed > 10) {
                lp.width = (int) Core.dp(fixed);
                num.setLayoutParams(lp);
            }

            int alignment = c.netAlign == 2 ? TextView.TEXT_ALIGNMENT_VIEW_START
                    : c.netAlign == 3 ? TextView.TEXT_ALIGNMENT_CENTER
                    : c.netAlign == 4 ? TextView.TEXT_ALIGNMENT_VIEW_END
                    : TextView.TEXT_ALIGNMENT_VIEW_START;
            float unitSize = unit != null ? unit.getTextSize() : num.getTextSize() * 0.78f;

            if (c.netStyle == 3) {
                num.setSingleLine(true);
                num.setMaxLines(1);
                num.setIncludeFontPadding(false);
                num.setTranslationY(0f);
                num.setPadding(0, 0, 0, 0);
                num.setTextAlignment(alignment);
                num.setText(totalText(c, raw.number, raw.unit, false, unitSize));
            } else if (c.netStyle == 2) {
                // 上下行双排；图标由我们自己绘制，系统单位 View 保持隐藏。
                float dualSize = Math.min(8f, Math.max(5f,
                        c.netFontSize > 13 ? c.netFontSize * 0.5f : c.netFontSize * 0.7f));
                num.setTextSize(TypedValue.COMPLEX_UNIT_SP, dualSize);
                num.setIncludeFontPadding(false);
                num.setTranslationY(0f);
                num.setPadding(0, 0, 0, 0);
                num.setSingleLine(false);
                num.setMaxLines(2);
                num.setLineSpacing(0f, 0.82f);
                num.setTextAlignment(alignment);
                num.setText(dualText(c.netIndicator, c.netHideUnit));
                if (v instanceof ViewGroup) {
                    ViewGroup group = (ViewGroup) v;
                    group.setClipChildren(false);
                    group.setClipToPadding(false);
                }
                v.setTranslationY(Math.max(0f, (c.netOffsetY - 8) * 0.5f));
            } else {
                // “默认”样式：保留官方“数值在上、单位在下”的两行结构，但合成到一个 TextView。
                num.setIncludeFontPadding(false);
                num.setTranslationY(0f);
                num.setPadding(0, 0, 0, 0);
                num.setSingleLine(false);
                num.setMaxLines(2);
                num.setLineSpacing(0f, 0.82f);
                num.setTextAlignment(alignment);
                num.setText(totalText(c, raw.number, raw.unit, true, unitSize));
                if (v instanceof ViewGroup) {
                    ViewGroup group = (ViewGroup) v;
                    group.setClipChildren(false);
                    group.setClipToPadding(false);
                }
                v.setTranslationY(Math.max(0f, (c.netOffsetY - 8) * 0.5f));
            }
        } catch (Throwable ignored) {
        } finally {
            applying = false;
        }
        try {
            // 三合一（Circular）会按图标容器里所有子视图的宽度重新排版；
            // 网速文字一变就必须让父容器重新 measure，否则它还按旧宽度算，
            // 会把右侧图标挤出/裁掉。
            v.requestLayout();
            android.view.ViewParent parent = v.getParent();
            if (parent instanceof android.view.View) {
                ((android.view.View) parent).requestLayout();
            }
        } catch (Throwable ignored) {
        }
    }
}
