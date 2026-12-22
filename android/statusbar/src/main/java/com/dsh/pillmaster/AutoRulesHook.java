package com.dsh.pillmaster;

import android.content.Context;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/** system_server：把自动沉浸规则并进 NBI 返回的 activityRules。 */
public final class AutoRulesHook {

    private static final String APPS = "/data/system/dsh_auto_apps.txt";
    private static final String STYLE = "/data/system/dsh_auto_app_style.json";
    private static final String ON = "/data/system/dsh_auto_on";
    private static final String GLOBAL = "/data/system/dsh_auto_global";
    private static final String GLOBAL_EXCLUDE = "/data/system/dsh_auto_global_exclude_system";
    private static final String LANDSCAPE_DISABLE = "/data/system/dsh_auto_landscape_disable";
    private static final String OFF = "/data/system/dsh_auto_disabled.tsv";
    private static final String ACT_STYLE = "/data/system/dsh_auto_act_style.json";
    private static final String APPS_COPY = "/storage/emulated/0/Android/media/io.github.hypertoolspro/auto_apps.txt";
    private static final String STYLE_COPY = "/storage/emulated/0/Android/media/io.github.hypertoolspro/auto_app_style.json";
    private static final String STATUS_HIDE_COPY = "/storage/emulated/0/Android/media/io.github.hypertoolspro/auto_statusbar_apps.txt";

    private static long lastLoad;
    private static long lastStyleMtime = -1;
    private static long lastColorCacheMtime = -1;
    private static long stamp = -1;

    private static boolean on;
    private static boolean global;
    private static boolean globalExcludeSystem = true;
    private static boolean landscapeDisable;
    private static volatile int failCount;
    private static final Set<String> apps = new HashSet<String>();
    private static final Map<String, JSONObject> styles = new HashMap<String, JSONObject>();
    private static final Set<String> injected = new HashSet<String>();
    private static final Set<String> disabled = new HashSet<String>();
    private static final Map<String, JSONObject> actStyles = new HashMap<String, JSONObject>();
    /** pkg -> (活动名 <-> alias/targetActivity)，按包缓存。 */
    private static final Map<String, Map<String, List<String>>> aliasCache =
            new HashMap<String, Map<String, List<String>>>();
    private static final Map<String, List<String>> activityCache =
            new HashMap<String, List<String>>();
    /** 按包缓存已生成的 activityRules，配置变化时整体清空。 */
    private static final Map<String, JSONObject> ruleCache =
            new HashMap<String, JSONObject>();

    /** manifest 里明显的 SDK / 广告 / 登录中转页，不注入。 */
    private static final String[] SKIP_PREFIX = {
            "com.alipay.sdk.", "com.tencent.connect.", "com.tencent.tauth.",
            "com.facebook.", "com.google.android.gms.", "com.google.android.gms.ads.",
            "com.bytedance.sdk.", "com.ss.android.socialbase.", "com.sensorsdata.",
            "com.umeng.", "com.huawei.hms.", "com.tencent.bugly.", "com.miui.analytics.",
            "com.xiaomi.gamecenter.sdk.", "com.qihoo.", "com.baidu.mobstat."
    };

    private AutoRulesHook() {
    }

    private static void log(String msg) {
        Xlog.i("auto", msg);
    }

    public static void install(ClassLoader cl) {
        if (SafeMode.enabled()) {
            Xlog.i("safe", "AutoRulesHook 安全模式已开启，跳过安装");
            return;
        }

        log("system_server starting: pid=" + android.os.Process.myPid());
        log("install: pid=" + android.os.Process.myPid());
        Class<?> c;
        try {
            c = Class.forName("com.android.nbi.MiuiNBIController", false, cl);
        } catch (Throwable t) {
            log("没有 MiuiNBIController，自动规则不可用");
            Xlog.i("auto", "没有 MiuiNBIController，跳过");
            return;
        }
        java.lang.reflect.Method m = null;
        Class<?> k = c;
        while (k != null && m == null) {
            try {
                m = k.getDeclaredMethod("getSystemNBIRules", String.class);
            } catch (Throwable ignored) {
                k = k.getSuperclass();
            }
        }
        if (m == null) {
            log("没有 getSystemNBIRules，自动规则不可用");
            Xlog.i("auto", "没有 getSystemNBIRules，跳过");
            return;
        }
        m.setAccessible(true);
        XposedBridge.hookMethod(m, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                try {
                    inject(param);
                } catch (Throwable t) {
                    Xlog.e("auto", "注入异常", t);
                }
            }
        });
        log("hooked " + m.getDeclaringClass().getName() + "#getSystemNBIRules");
        try {
            refresh();
        } catch (Throwable ignored) {
        }
    }

    private static void inject(XC_MethodHook.MethodHookParam param) {
        if (param.args == null || param.args.length == 0 || !(param.args[0] instanceof String)) {
            return;
        }
        String pkg = (String) param.args[0];
        refresh();
        if (!on || (!global && !apps.contains(pkg))) {
            return;
        }
        if (global && globalExcludeSystem && isSystemApp(pkg)) {
            return;
        }
        if (landscapeDisable && isLandscape()) {
            return;
        }
        Object r = param.getResult();
        Bundle b = r instanceof Bundle ? (Bundle) r : new Bundle();
        JSONObject obj;
        try {
            String orig = b.getString("activityRules");
            obj = orig == null || orig.length() == 0 ? new JSONObject() : new JSONObject(orig);
        } catch (Throwable t) {
            obj = new JSONObject();
        }
        JSONObject ours = ruleCache.get(pkg);
        if (ours == null) {
            List<String> acts = new ArrayList<String>();
            Set<String> seenActs = new HashSet<String>();
            for (String a : manifestActivities(pkg)) {
                if (a != null && seenActs.add(a)) acts.add(a);
            }
            JSONObject st = styles.get(pkg);
            JSONObject def = styles.get("*");
            // 未单独设置时统一用系统 NBI 的实时底部采样 sf；不再需要手动开关
            if ((st == null || st.optString("style", "").isEmpty())
                    && (def == null || def.optString("style", "").isEmpty())) {
                try {
                    def = new JSONObject();
                    def.put("style", "sf");
                    def.put("color", "#FFFF0000");
                    def.put("navColorDisabled", 0);
                    def.put("dialogMode", 1);
                    def.put("popupMode", 1);
                } catch (Throwable ignored) {
                }
            }
            if (acts.isEmpty()) {
                return;
            }
            ours = new JSONObject();
            for (String a : acts) {
                String normalized = normalizeAct(pkg, a);
                putRule(ours, pkg, normalized, st, def);
                Map<String, List<String>> aliasMap = aliasMap(pkg);
                if (aliasMap != null) {
                    List<String> alts = aliasMap.get(normalized);
                    if (alts != null) {
                        for (String alt : alts) {
                            putRule(ours, pkg, alt, st, def);
                        }
                    }
                }
            }
            ruleCache.put(pkg, ours);
        }
        try {
            java.util.Iterator<String> keys = ours.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                obj.put(k, ours.opt(k));
            }
            b.putBoolean("enable", true);
            b.putString("versionCode", "");
            b.putString("activityRules", obj.toString());
            Breadcrumb.mark("自动规则 " + pkg);
            param.setResult(b);
        } catch (Throwable t) {
            failCount++;
            Xlog.e("auto", "写入规则失败(" + failCount + ")", t);
            if (failCount >= 5) {
                on = false;
                log("注入连续失败 5 次，已停用自动规则直到下次重启");
            }
            return;
        }
        if (injected.add(pkg)) {
            log("inject " + pkg + " rules=" + ours.length());
        }
    }

    private static int inheritedInt(JSONObject own, JSONObject app, JSONObject def,
                                    String key, int fallback) {
        if (own != null && own.has(key)) {
            int v = own.optInt(key, fallback);
            if (v >= 0) return v;
        }
        if (app != null && app.has(key)) {
            int v = app.optInt(key, fallback);
            if (v >= 0) return v;
        }
        if (def != null && def.has(key)) {
            int v = def.optInt(key, fallback);
            if (v >= 0) return v;
        }
        return fallback;
    }

    private static boolean isLandscape() {
        try {
            Context ctx = appContext();
            if (ctx == null) return false;
            return ctx.getResources().getConfiguration().orientation
                    == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isSystemApp(String pkg) {
        try {
            Context ctx = appContext();
            if (ctx == null) return false;
            android.content.pm.ApplicationInfo ai =
                    ctx.getPackageManager().getApplicationInfo(pkg, 0);
            return (ai.flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
                    || (ai.flags & android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** 统一 activity 名：相对名补包名，已全限定不动。 */
    private static String normalizeAct(String pkg, String act) {
        if (act == null) return null;
        act = act.trim();
        if (act.length() == 0) return act;
        if (act.startsWith(".")) return pkg + act;
        if (act.indexOf('.') < 0) return pkg + "." + act;
        return act;
    }

    private static boolean skipActivity(String name) {
        for (String p : SKIP_PREFIX) {
            if (name.startsWith(p)) return true;
        }
        return false;
    }

    /** manifest 里声明的 Activity（含未启动过的页面），按包缓存。 */
    private static List<String> manifestActivities(String pkg) {
        List<String> cached = activityCache.get(pkg);
        if (cached != null) return cached;
        List<String> list = new ArrayList<String>();
        try {
            Context ctx = appContext();
            if (ctx != null) {
                PackageInfo pi = ctx.getPackageManager().getPackageInfo(
                        pkg, PackageManager.GET_ACTIVITIES);
                if (pi != null && pi.activities != null) {
                    for (ActivityInfo ai : pi.activities) {
                        if (ai == null || ai.name == null || !ai.enabled) continue;
                        if (ai.name.indexOf('$') >= 0) continue;
                        if (skipActivity(ai.name)) continue;
                        String name = normalizeAct(pkg, ai.name);
                        if (!list.contains(name)) list.add(name);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        activityCache.put(pkg, list);
        return list;
    }

    /** 把 alias 与 targetActivity 双向连起来，alias 被记录时 target 也能命中。 */
    private static Map<String, List<String>> aliasMap(String pkg) {
        Map<String, List<String>> cached = aliasCache.get(pkg);
        if (cached != null) return cached;
        Map<String, List<String>> map = new HashMap<String, List<String>>();
        try {
            Context ctx = appContext();
            if (ctx != null) {
                PackageInfo pi = ctx.getPackageManager().getPackageInfo(
                        pkg, PackageManager.GET_ACTIVITIES);
                if (pi != null && pi.activities != null) {
                    for (ActivityInfo ai : pi.activities) {
                        if (ai == null || ai.name == null || ai.targetActivity == null) {
                            continue;
                        }
                        String name = normalizeAct(pkg, ai.name);
                        String target = normalizeAct(pkg, ai.targetActivity);
                        link(map, name, target);
                        link(map, target, name);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        aliasCache.put(pkg, map);
        return map;
    }

    private static void link(Map<String, List<String>> map, String a, String b) {
        if (a == null || b == null || a.equals(b)) return;
        List<String> list = map.get(a);
        if (list == null) {
            list = new ArrayList<String>();
            map.put(a, list);
        }
        if (!list.contains(b)) list.add(b);
    }

    private static Context appContext() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object app = at.getMethod("currentApplication").invoke(null);
            if (app instanceof Context) return (Context) app;
        } catch (Throwable ignored) {
        }
        try {
            Class<?> ag = Class.forName("android.app.AppGlobals");
            Object app = ag.getMethod("getInitialApplication").invoke(null);
            if (app instanceof Context) return (Context) app;
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void putRule(JSONObject obj, String pkg, String act,
                                JSONObject st, JSONObject def) {
        if (act == null || act.length() == 0) return;
        String key = pkg + "|" + act;
        if (disabled.contains(key)) return;
        JSONObject s2 = actStyles.get(key);
        if (s2 == null || s2.optString("style", "").isEmpty()) {
            s2 = st;
        }
        if (s2 == null || s2.optString("style", "").isEmpty()) {
            s2 = def;   // 没有应用/活动单独样式时，才用全局默认样式
        }
        if (s2 == null || s2.optString("style", "").isEmpty()) {
            return;
        }
        // 单独样式可以选择不保存底部三项；缺省时按 应用 → 全局默认 回退
        JSONObject app = s2 == st ? null : st;
        int nav = inheritedInt(s2, app, def, "navColorDisabled", 0);
        int dm = inheritedInt(s2, app, def, "dialogMode", 1);
        int pm = inheritedInt(s2, app, def, "popupMode", 1);
        JSONObject rule = new JSONObject();
        String style = s2.optString("style", "floating");
        AutoRules.applyStyle(rule, style,
                s2.optString("color", "#FFFF0000"), nav, dm, pm);
        if ("sf".equals(style) || "view".equals(style)) {
            int cached = AutoColorCache.lookup(pkg, act);
            if (cached != 0) {
                try {
                    rule.put("mode", 1);
                    rule.put("color", cached);
                    rule.remove("sf_sampling_mode");
                } catch (Throwable ignored) {
                }
            }
        }
        try {
            obj.put(act, rule);
        } catch (Throwable ignored) {
        }
    }

    private static void writeStatusHideCopy() {
        try {
            File f = new File(STATUS_HIDE_COPY);
            File dir = f.getParentFile();
            if (dir != null && !dir.exists()) dir.mkdirs();
            FileOutputStream out = new FileOutputStream(f);
            try {
                out.write(join(lines(new File("/data/system/dsh_auto_statusbar_apps.txt"))).getBytes("UTF-8"));
            } finally {
                out.close();
            }
            f.setReadable(true, false);
        } catch (Throwable ignored) {
        }
    }

    private static void writeStyleCopy() {
        try {
            File f = new File(STYLE_COPY);
            File dir = f.getParentFile();
            if (dir != null && !dir.exists()) dir.mkdirs();
            FileOutputStream out = new FileOutputStream(f);
            try {
                out.write(join(lines(new File(STYLE))).getBytes("UTF-8"));
            } finally {
                out.close();
            }
            f.setReadable(true, false);
        } catch (Throwable ignored) {
        }
    }

    private static void writeAppsCopy() {
        try {
            File f = new File(APPS_COPY);
            File dir = f.getParentFile();
            if (dir != null && !dir.exists()) dir.mkdirs();
            StringBuilder sb = new StringBuilder();
            for (String p : apps) sb.append(p).append('\n');
            FileOutputStream out = new FileOutputStream(f);
            try {
                out.write(sb.toString().getBytes("UTF-8"));
            } finally {
                out.close();
            }
            f.setReadable(true, false);
        } catch (Throwable ignored) {
        }
    }

    private static void refresh() {
        long now = System.currentTimeMillis();
        long s = new File(STYLE).lastModified();
        // 样式文件（含全局默认 *）一变就绕过 1 秒节流，切完开关马上打开应用也能生效
        if (s != lastStyleMtime) {
            lastStyleMtime = s;
            lastLoad = 0;
        }
        if (now - lastLoad < 1000) {
            return;
        }
        lastLoad = now;
        long a = new File(APPS).lastModified();
        long globalStamp = new File(GLOBAL).lastModified()
                + new File(GLOBAL_EXCLUDE).lastModified() * 2
                + new File(LANDSCAPE_DISABLE).lastModified() * 3;
        long cacheMtime = AutoColorCache.mtime();
        if (cacheMtime != lastColorCacheMtime) {
            lastColorCacheMtime = cacheMtime;
        }
        long onStamp = new File(ON).lastModified();
        onStamp += new File(OFF).lastModified();
        onStamp += new File(ACT_STYLE).lastModified();
        long t = a * 31 + s * 17 + onStamp + cacheMtime * 13 + globalStamp * 7;
        if (t == stamp) {
            return;
        }
        stamp = t;
        ruleCache.clear();
        activityCache.clear();
        aliasCache.clear();
        injected.clear();
        try {
            apps.clear();
            apps.addAll(lines(new File(APPS)));
            // 没有开关文件视为开启（兼容旧配置）；写 0 才是显式关闭
            global = "1".equals(first(new File(GLOBAL)));
            globalExcludeSystem = !"0".equals(first(new File(GLOBAL_EXCLUDE)));
            landscapeDisable = "1".equals(first(new File(LANDSCAPE_DISABLE)));
            on = !"0".equals(first(new File(ON))) && (global || !apps.isEmpty());
            log("规则已加载 on=" + on + " apps=" + apps.size() + " (manifest 静态清单)");
            writeAppsCopy();
            writeStyleCopy();
            writeStatusHideCopy();
            disabled.clear();
            for (String line : lines(new File(OFF))) {
                disabled.add(line);
            }
            actStyles.clear();
            String as = join(lines(new File(ACT_STYLE)));
            if (as.length() > 0) {
                JSONObject o = new JSONObject(as);
                java.util.Iterator<String> it = o.keys();
                while (it.hasNext()) {
                    String k = it.next();
                    JSONObject v = o.optJSONObject(k);
                    if (v != null) {
                        actStyles.put(k, v);
                    }
                }
            }

            styles.clear();
            String st = join(lines(new File(STYLE)));
            if (st.length() > 0) {
                JSONObject o = new JSONObject(st);
                java.util.Iterator<String> it = o.keys();
                while (it.hasNext()) {
                    String k = it.next();
                    JSONObject v = o.optJSONObject(k);
                    if (v != null) {
                        styles.put(k, v);
                    }
                }
            }

        } catch (Throwable t2) {
            Xlog.e("auto", "读取配置失败", t2);
        }
    }

    private static String first(File f) {
        List<String> l = lines(f);
        return l.isEmpty() ? "" : l.get(0).trim();
    }

    private static List<String> lines(File f) {
        List<String> out = new ArrayList<String>();
        if (f == null || !f.exists()) {
            return out;
        }
        BufferedReader r = null;
        try {
            r = new BufferedReader(new FileReader(f));
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (line.length() > 0) {
                    out.add(line);
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (r != null) {
                try {
                    r.close();
                } catch (Throwable ignored) {
                }
            }
        }
        return out;
    }

    private static String join(List<String> l) {
        StringBuilder sb = new StringBuilder();
        for (String s : l) {
            sb.append(s);
        }
        return sb.toString();
    }
}
