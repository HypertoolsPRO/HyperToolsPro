package com.dsh.pillmaster;

import android.content.ComponentName;
import android.content.Intent;
import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * 在 HyperOS 控制中心的「移动网络」详情面板里加一个 5G 开关。
 *
 * <p>按 Hyper5GSwitch 1.3.4（同为 libxposed 102）的做法重写：
 * 拿控制中心插件 ClassLoader → hook DetailPanelDelegate / DetailPanelController
 * 的 onCreate / setupDetailHeader / updateTexts / onDestroy，
 * 把插件自己的 detail_header 布局插进 scale_content，复用其中的 CheckBox；
 * 只在「移动网络」面板显示（按 detailAdapter.getSettingsIntent() 判断），
 * 并 hook MiuiCellularTile$CellSignalCallback#setDefaultSim 同步双卡切换后的状态。</p>
 */
final class FiveGSwitch {

    private static WeakReference<View> header = new WeakReference<View>(null);
    private static WeakReference<CompoundButton> toggle = new WeakReference<CompoundButton>(null);
    private static Context pluginContext;
    /** 最近一次从配置拿到的值；Core.cfg 可用时以它为准。 */
    private static volatile boolean enabled = true;
    private static WeakReference<Object> lastController = new WeakReference<Object>(null);
    private static boolean panelHooked;
    private static boolean callbackHooked;

    private FiveGSwitch() {
    }

    /** 配置更新时同步：关掉就立即隐藏已有的行。 */
    static void setEnabled(boolean on) {
        enabled = on;
        View view = header.get();
        if (view != null) {
            view.setVisibility(on ? View.VISIBLE : View.GONE);
        }
    }

    /** 自检用：面板 hook / 行是否已插入 / 绑定到的控件。 */
    static String debugState() {
        View v = header.get();
        CompoundButton b = toggle.get();
        return "hook=" + panelHooked + "/" + callbackHooked
                + " on=" + featureOn()
                + " row=" + (v != null)
                + " vis=" + (v == null ? "-" : v.getVisibility())
                + " box=" + (b == null ? "-" : b.getClass().getSimpleName());
    }

    /** 是否启用：Core.cfg 随时会被配置广播更新，优先用它的实时值。 */
    private static boolean featureOn() {
        Cfg c = Core.cfg;
        return c != null ? c.fiveGEnabled : enabled;
    }

    static void install(ClassLoader systemuiCl) {
        enabled = Core.cfg == null || Core.cfg.fiveGEnabled;
        try {
            final Class<?> factory = XposedHelpers.findClassIfExists(
                    "com.android.systemui.shared.plugins.PluginInstance$PluginFactory", systemuiCl);
            if (factory == null) {
                Xlog.e("5g", "找不到 PluginInstance$PluginFactory", null);
                return;
            }
            Method[] methods = factory.getDeclaredMethods();
            for (int i = 0; i < methods.length; i++) {
                final Method m = methods[i];
                if (!"createPluginContext".equals(m.getName())) {
                    continue;
                }
                XposedBridge.hookMethod(m, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        try {
                            Object ctx = param.getResult();
                            if (!(ctx instanceof Context)) {
                                return;
                            }
                            ComponentName cn = componentName(param.thisObject);
                            if (cn == null) {
                                return;
                            }
                            if (!"miui.systemui.plugin".equals(cn.getPackageName())
                                    || cn.getClassName() == null
                                    || !cn.getClassName().contains("MiuiControlCenter")) {
                                return;
                            }
                            Xlog.boot("5g", "控制中心插件已创建，开始挂 5G 面板");
                            hookPanel(((Context) ctx).getClassLoader());
                        } catch (Throwable t) {
                            Xlog.e("5g", "插件 hook 失败", t);
                        }
                    }
                });
                Xlog.i("5g", "已挂 createPluginContext");
            }
        } catch (Throwable t) {
            Xlog.e("5g", "安装 systemui 5G hook 失败", t);
        }
    }

    private static ComponentName componentName(Object factory) {
        if (factory == null) {
            return null;
        }
        Object v = field(factory, "mComponentName");
        if (v instanceof ComponentName) {
            return (ComponentName) v;
        }
        v = field(factory, "componentName");
        return v instanceof ComponentName ? (ComponentName) v : null;
    }

    private static Object field(Object target, String name) {
        if (target == null) {
            return null;
        }
        for (Class<?> c = target.getClass(); c != null; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(target);
            } catch (NoSuchFieldException ignored) {
            } catch (Throwable t) {
                Xlog.e("5g", "读取字段 " + name + " 失败", t);
                return null;
            }
        }
        return null;
    }

    private static void hookPanel(ClassLoader pluginCl) {
        if (panelHooked) {
            return;
        }
        try {
            Class<?> cls = null;
            try {
                cls = Class.forName("miui.systemui.controlcenter.panel.secondary.detail.DetailPanelDelegate",
                        false, pluginCl);
            } catch (Throwable ignored) {
            }
            if (cls == null) {
                try {
                    cls = Class.forName("miui.systemui.controlcenter.panel.detail.DetailPanelController",
                            false, pluginCl);
                } catch (Throwable ignored) {
                }
            }
            if (cls == null) {
                Xlog.e("5g", "找不到详情面板类", null);
                return;
            }
            panelHooked = true;
            Method[] methods = cls.getDeclaredMethods();
            int n = 0;
            for (int i = 0; i < methods.length; i++) {
                String name = methods[i].getName();
                if (!"onCreate".equals(name) && !"setupDetailHeader".equals(name)
                        && !"updateTexts".equals(name) && !"onDestroy".equals(name)
                        && !"updateResources".equals(name) && !"updateBackgroundColor".equals(name)) {
                    continue;
                }
                XposedBridge.hookMethod(methods[i], new PanelHook());
                n++;
            }
            Xlog.boot("5g", "5G 面板已挂 " + cls.getName() + " 共 " + n + " 个方法");
            hookCellCallback(pluginCl);
        } catch (Throwable t) {
            Xlog.e("5g", "挂 5G 面板失败", t);
        }
    }

    /** 双卡切换后刷新开关状态（Hyper5GSwitch 的做法）。 */
    private static void hookCellCallback(ClassLoader pluginCl) {
        if (callbackHooked) {
            return;
        }
        try {
            Class<?> cls = Class.forName(
                    "miui.systemui.controlcenter.qs.tiles.MiuiCellularTile$CellSignalCallback",
                    false, pluginCl);
            for (Method m : cls.getDeclaredMethods()) {
                if (!"setDefaultSim".equals(m.getName()) || m.getParameterTypes().length != 1) {
                    continue;
                }
                XposedBridge.hookMethod(m, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        refresh();
                    }
                });
                callbackHooked = true;
                Xlog.boot("5g", "已挂 CellSignalCallback#setDefaultSim");
                return;
            }
        } catch (Throwable t) {
            Xlog.i("5g", "CellSignalCallback 未挂上: " + t);
        }
    }

    private static final class PanelHook extends XC_MethodHook {
        @Override
        protected void afterHookedMethod(MethodHookParam param) {
            try {
                String name = param.method.getName();
                if ("onCreate".equals(name)) {
                    lastController = new WeakReference<Object>(param.thisObject);
                    inject(param.thisObject);
                } else if ("onDestroy".equals(name)) {
                    header = new WeakReference<View>(null);
                    toggle = new WeakReference<CompoundButton>(null);
                } else {
                    refresh(param.thisObject);
                }
            } catch (Throwable t) {
                Xlog.e("5g", "面板 hook 出错 " + param.method.getName(), t);
            }
        }
    }

    /** 刷新可见性、标题与开关状态。 */
    private static void refresh() {
        refresh(lastController.get());
    }

    private static void refresh(Object controller) {
        View view = header.get();
        if (view == null) {
            return;
        }
        if (controller == null) {
            controller = lastController.get();
        }
        boolean show = featureOn() && isCellularPanel(controller);
        view.setVisibility(show ? View.VISIBLE : View.GONE);
        if (!show) {
            return;
        }
        TextView title = (TextView) view.findViewById(android.R.id.title);
        if (title != null) {
            title.setText("5G 网络");
        }
        bind(controller);
    }

    /** 只有「移动网络」这一页显示这一行，其他详情面板（Wi-Fi/蓝牙…）隐藏。 */
    private static boolean isCellularPanel(Object controller) {
        Object adapter = field(controller, "detailAdapter");
        if (adapter == null) {
            // 字段名对不上时不要直接判死：先显示，避免整行消失
            return true;
        }
        Object intent = call(adapter, "getSettingsIntent");
        if (!(intent instanceof Intent)) {
            return false;
        }
        ComponentName cn = ((Intent) intent).getComponent();
        return cn != null
                && "com.android.phone".equals(cn.getPackageName())
                && cn.getClassName() != null
                && cn.getClassName().contains("MobileNetworkSettings");
    }

    private static void inject(Object controller) {
        View root = (View) call(controller, "getView");
        Context ctx = (Context) call(controller, "getContext");
        if (root == null || ctx == null) {
            Xlog.e("5g", "onCreate 拿不到 view/context", null);
            return;
        }
        String pkg = ctx.getPackageName();
        ViewGroup host = (ViewGroup) root.findViewById(
                ctx.getResources().getIdentifier("scale_content", "id", pkg));
        if (host == null) {
            Xlog.e("5g", "找不到 scale_content", null);
            return;
        }
        int layout = ctx.getResources().getIdentifier("detail_header", "layout", pkg);
        if (layout == 0) {
            Xlog.e("5g", "找不到 detail_header 布局", null);
            return;
        }
        ViewGroup view = (ViewGroup) LayoutInflater.from(ctx).inflate(layout, host, false);
        view.setId(android.R.id.content);
        if (view.getChildCount() > 0) {
            view.getChildAt(0).setId(android.R.id.title);
        }
        ViewGroup.LayoutParams lp = view.getLayoutParams();
        if (lp instanceof ViewGroup.MarginLayoutParams) {
            ((ViewGroup.MarginLayoutParams) lp).topMargin = 0;
        }
        header = new WeakReference<View>(view);
        pluginContext = ctx;
        host.addView(view, Math.min(1, host.getChildCount()), lp);
        Xlog.boot("5g", "5G 开关行已插入移动网络面板");
        refresh(controller);
    }

    private static void bind(Object controller) {
        View view = header.get();
        if (view == null) {
            return;
        }
        TextView title = (TextView) view.findViewById(android.R.id.title);
        if (title != null) {
            title.setText("5G 网络");
        }
        CompoundButton box = toggle.get();
        if (box == null) {
            box = findToggle(view);
        }
        if (box == null) {
            Xlog.e("5g", "detail_header 里没有开关控件，改用自绘开关", null);
            if (pluginContext == null) {
                return;
            }
            android.widget.LinearLayout row = new android.widget.LinearLayout(pluginContext);
            row.setOrientation(android.widget.LinearLayout.HORIZONTAL);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            int pad = (int) (pluginContext.getResources().getDisplayMetrics().density * 14);
            row.setPadding(pad, pad, pad, pad);
            TextView label = new TextView(pluginContext);
            label.setText("5G 网络");
            label.setTextSize(15f);
            row.addView(label, new android.widget.LinearLayout.LayoutParams(0,
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            android.widget.Switch sw = new android.widget.Switch(pluginContext);
            sw.setChecked(fiveGOn());
            row.addView(sw);
            if (view instanceof android.view.ViewGroup) {
                ((android.view.ViewGroup) view).addView(row);
            }
            box = sw;
            Xlog.boot("5g", "已自绘 5G 开关行");
        }
        toggle = new WeakReference<CompoundButton>(box);
        box.setChecked(fiveGOn());
        box.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton button, boolean checked) {
                Xlog.i("5g", "开关点击 -> " + checked);
                setFiveG(checked);
            }
        });
        Xlog.boot("5g", "5G 开关已绑定(" + box.getClass().getName() + ")，当前=" + box.isChecked()
                + " panel=" + isCellularPanel(controller));
    }

    /** 布局里的开关可能是 MIUI 自定义的 Switch，按类型找而不是写死 id。 */
    private static CompoundButton findToggle(View view) {
        if (view instanceof CompoundButton) {
            return (CompoundButton) view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                CompoundButton found = findToggle(group.getChildAt(i));
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static Object call(Object target, String method) {
        if (target == null) {
            return null;
        }
        for (Class<?> c = target.getClass(); c != null; c = c.getSuperclass()) {
            try {
                Method m = c.getDeclaredMethod(method);
                m.setAccessible(true);
                return m.invoke(target);
            } catch (NoSuchMethodException ignored) {
            } catch (Throwable t) {
                Xlog.e("5g", "调用 " + method + " 失败", t);
                return null;
            }
        }
        return null;
    }

    private static Object telephony() throws Throwable {
        Class<?> cls = Class.forName("miui.telephony.TelephonyManager");
        return cls.getMethod("getDefault").invoke(null);
    }

    static boolean fiveGOn() {
        try {
            Object tm = telephony();
            return (Boolean) tm.getClass().getMethod("isUserFiveGEnabled").invoke(tm);
        } catch (Throwable t) {
            Xlog.d("5g", "读取 5G 状态失败: " + t);
            return false;
        }
    }

    static void setFiveG(boolean on) {
        // 先在本进程直接调（和 5G Switch 一样），失败再交给电话进程
        try {
            Object tm = telephony();
            tm.getClass().getMethod("setUserFiveGEnabled", boolean.class).invoke(tm, on);
            Xlog.i("5g", "5G -> " + on);
            return;
        } catch (Throwable t) {
            Xlog.e("5g", "直接切换失败，改走电话进程", t);
        }
        try {
            Context ctx = Core.app;
            if (ctx != null) {
                Intent i = new Intent(PrefStore.ACTION_5G_SET);
                i.putExtra("on", on);
                i.setPackage("com.android.phone");
                i.addFlags(Intent.FLAG_RECEIVER_REGISTERED_ONLY);
                ctx.sendBroadcast(i);
                Xlog.i("5g", "已请求电话进程切换 5G -> " + on);
                return;
            }
        } catch (Throwable t) {
            Xlog.e("5g", "发广播失败", t);
        }
        try {
            Object tm = telephony();
            tm.getClass().getMethod("setUserFiveGEnabled", boolean.class).invoke(tm, on);
            Xlog.i("5g", "5G -> " + on);
        } catch (Throwable t) {
            Xlog.e("5g", "切换 5G 失败", t);
        }
    }
}
