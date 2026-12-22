package com.dsh.pillmaster;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.os.Handler;
import android.os.Looper;

import com.cyzah.circular.data.settings.ConfigProvider;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** 整个模块的配置快照：主配置 + 自动规则，自动写入，可备份/导入。 */
public final class ModuleConfig {

    public static final int FORMAT = 2;
    public static final String PRESET_SECTION_STATUS = "legacy_status";
    public static final String PRESET_SECTION_ICONS = "legacy_icons";
    public static final String PRESET_SECTION_AUTO = "legacy_auto";
    private static final String NAME = "module_config.json";
    private static final String HYPERBAR_PREFS = "hyperbar_combined";
    private static final String AUTO_APPS = "/data/system/dsh_auto_apps.txt";
    private static final String AUTO_ON = "/data/system/dsh_auto_on";
    private static final String AUTO_GLOBAL = "/data/system/dsh_auto_global";
    private static final String AUTO_GLOBAL_EXCLUDE = "/data/system/dsh_auto_global_exclude_system";
    private static final String AUTO_LANDSCAPE_DISABLE = "/data/system/dsh_auto_landscape_disable";
    private static final String AUTO_STYLE = "/data/system/dsh_auto_app_style.json";
    private static final String AUTO_ACT_STYLE = "/data/system/dsh_auto_act_style.json";
    private static final String AUTO_DISABLED = "/data/system/dsh_auto_disabled.tsv";
    private static final String AUTO_STATUS_HIDE = "/data/system/dsh_auto_statusbar_apps.txt";
    private static final long MAX_BYTES = 2 * 1024 * 1024L;
    private static SharedPreferences watchedCircular;
    private static SharedPreferences.OnSharedPreferenceChangeListener circularListener;
    private static SharedPreferences watchedHyperbar;
    private static SharedPreferences.OnSharedPreferenceChangeListener hyperbarListener;
    private static Context watchContext;
    private static final Object WRITE_LOCK = new Object();
    private static boolean writeScheduled;
    private static Handler writeHandler;
    private static Runnable writeTask;

    private ModuleConfig() {
    }

    public static File internalFile(Context c) {
        return new File(c.getFilesDir(), NAME);
    }

    public static File externalFile(Context c) {
        File dir = SuperIslandConfig.file(c).getParentFile();
        return dir == null ? internalFile(c) : new File(dir, NAME);
    }

    public static String externalPath(Context c) {
        return externalFile(c).getAbsolutePath();
    }

    // ------------------------------------------------------------ 自动写入

    /** 每次主配置保存后调用；由 PrefStore 和 SuperIslandConfig 触发。 */
    /** 后台调度一次写入，多次调用会合并（300ms 内只写最后一次）。 */
    public static void write(final Context c) {
        synchronized (WRITE_LOCK) {
            if (writeScheduled) return;
            writeScheduled = true;
        }
        Bg.postDelayed(() -> {
            synchronized (WRITE_LOCK) {
                writeScheduled = false;
            }
            writeNow(c);
        }, 300L);
    }

    /** 实际写盘；调用方负责在后台线程执行。 */
    public static void writeNow(Context c) {
        try {
            JSONObject root = build(c);
            String text = root.toString(2);
            writeText(internalFile(c), text);
            File ext = externalFile(c);
            if (!ext.equals(internalFile(c))) writeText(ext, text);
        } catch (Throwable ignored) {
        }
    }

    private static JSONObject build(Context c) throws Exception {
        return build(c, false);
    }

    private static JSONObject build(Context c, boolean includeAuto) throws Exception {
        JSONObject root = new JSONObject();
        root.put("format", FORMAT);
        root.put("savedAt", System.currentTimeMillis());
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            root.put("appVersion", pi.versionName);
        } catch (Throwable ignored) {
        }

        root.put("main", dumpPrefs(PrefStore.sp(c)));
        root.put("circular", dumpPrefs(circularPrefs(c)));
        root.put("hyperbar", dumpPrefs(hyperbarPrefs(c)));

        String superText = readLatestSuper(c);
        if (superText != null && !superText.trim().isEmpty()) {
            root.put("superIsland", new JSONObject(superText));
        }
        JSONObject auto = readAuto();
        if (auto.length() > 0) {
            root.put("auto", auto);
        }
        // 兼容旧版只存 autoApps 的配置
        if (includeAuto || auto.length() > 0) {
            String apps = auto.optString("apps", "");
            if (!apps.trim().isEmpty()) root.put("autoApps", apps.trim());
        }
        return root;
    }

    // ------------------------------------------------------------ 自动加载

    /** App 启动时调用：模块配置文件是统一来源，存在就恢复整套设置。 */
    public static boolean autoLoad(Context c) {
        try {
            File f = latestModuleFile(c);
            if (f == null) return false;
            JSONObject root = new JSONObject(readText(f));
            // 启动时以 /data/system 里的实时自动规则文件为准，避免旧快照覆盖新勾选
            apply(c, root, false);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** 一键恢复：清空主配置并重建默认值。 */
    public static void resetToDefaults(Context c) {
        try {
            PrefStore.sp(c).edit().clear().apply();
            // 清空旧 Circular 设置后让 InstallDefaults 重新灌入默认值。
            circularPrefs(c).edit().clear().apply();
            try {
                ConfigProvider.prefs(c);
            } catch (Throwable ignored) {
            }
            notifyCircular(c);
            hyperbarPrefs(c).edit().clear().apply();
            String defaultHyperbar = "{\"enabled\":true,\"style\":\"crescent\",\"chargeDemo\":true}";
            hyperbarPrefs(c).edit().putString("config", defaultHyperbar).apply();
            notifyHyperbar(c);
            writeRootFile("/data/system/dsh_hyperbar_config.json", defaultHyperbar);
            Cfg cfg = Cfg.defaults();
            PrefStore.save(c, cfg);
            SuperIslandConfig def = new SuperIslandConfig();
            def.save(c);
            clearAuto();
            write(c);
        } catch (Throwable ignored) {
        }
    }

    /**
     * Applies one legacy section from a configuration preset.
     *
     * <p>Each section is replaced as a whole. The auto-rule master flag lives in
     * the legacy main preferences store but belongs to the auto-rule section, so
     * applying the status-bar section preserves the current master flag.</p>
     */
    public static void applyPresetSection(Context c, String section, JSONObject payload) throws Exception {
        if (c == null || section == null || payload == null) return;
        if (PRESET_SECTION_STATUS.equals(section)) {
            JSONObject main = payload.optJSONObject("main");
            if (main == null) main = new JSONObject();
            boolean autoOn = PrefStore.sp(c).getBoolean(AutoRules.PREF_ON, false);
            JSONObject mainCopy = new JSONObject(main.toString());
            mainCopy.remove(AutoRules.PREF_ON);
            applyPrefs(PrefStore.sp(c), mainCopy);
            if (autoOn) {
                PrefStore.sp(c).edit().putBoolean(AutoRules.PREF_ON, true).apply();
            }
            PrefStore.save(c, PrefStore.load(c));
        } else if (PRESET_SECTION_ICONS.equals(section)) {
            JSONObject circular = payload.optJSONObject("circular");
            if (circular != null) {
                applyPrefs(circularPrefs(c), circular);
                try {
                    ConfigProvider.prefs(c);
                } catch (Throwable ignored) {
                }
                notifyCircular(c);
            }
            JSONObject hyperbar = payload.optJSONObject("hyperbar");
            if (hyperbar != null) {
                applyPrefs(hyperbarPrefs(c), hyperbar);
                notifyHyperbar(c);
            }
        } else if (PRESET_SECTION_AUTO.equals(section)) {
            JSONObject auto = payload.optJSONObject("auto");
            if (auto == null) auto = new JSONObject();
            applyAutoFiles(c, auto);
            boolean autoOn = payload.has("autoRulesOn")
                    ? payload.optBoolean("autoRulesOn", false)
                    : "1".equals(auto.optString("on", "0").trim());
            PrefStore.sp(c).edit().putBoolean(AutoRules.PREF_ON, autoOn).apply();
            PrefStore.save(c, PrefStore.load(c));
        }
    }

    /** Resets one legacy section to the same defaults as the old module-wide reset. */
    public static void resetPresetSection(Context c, String section) {
        if (c == null || section == null) return;
        try {
            if (PRESET_SECTION_STATUS.equals(section)) {
                boolean autoOn = PrefStore.sp(c).getBoolean(AutoRules.PREF_ON, false);
                SharedPreferences.Editor e = PrefStore.sp(c).edit();
                e.clear();
                if (autoOn) e.putBoolean(AutoRules.PREF_ON, true);
                e.apply();
                PrefStore.save(c, Cfg.defaults());
            } else if (PRESET_SECTION_ICONS.equals(section)) {
                circularPrefs(c).edit().clear().apply();
                try {
                    ConfigProvider.prefs(c);
                } catch (Throwable ignored) {
                }
                notifyCircular(c);
                hyperbarPrefs(c).edit().clear().apply();
                String defaultHyperbar = "{\"enabled\":true,\"style\":\"crescent\",\"chargeDemo\":true}";
                hyperbarPrefs(c).edit().putString("config", defaultHyperbar).apply();
                notifyHyperbar(c);
                writeRootFile("/data/system/dsh_hyperbar_config.json", defaultHyperbar);
            } else if (PRESET_SECTION_AUTO.equals(section)) {
                PrefStore.sp(c).edit().putBoolean(AutoRules.PREF_ON, false).apply();
                clearAuto();
                PrefStore.save(c, PrefStore.load(c));
            }
        } catch (Throwable ignored) {
        }
    }

    /** 监听状态图标设置，变化后延迟写模块配置。 */
    public static void watch(Context c) {
        try {
            Context app = c.getApplicationContext();
            SharedPreferences sp = circularPrefs(app);
            watchContext = app;
            if (sp != watchedCircular) {
                watchedCircular = sp;
                circularListener = (prefs, key) -> scheduleWrite();
                sp.registerOnSharedPreferenceChangeListener(circularListener);
            }
            SharedPreferences hp = hyperbarPrefs(app);
            if (hp != watchedHyperbar) {
                watchedHyperbar = hp;
                hyperbarListener = (prefs, key) -> scheduleWrite();
                hp.registerOnSharedPreferenceChangeListener(hyperbarListener);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void scheduleWrite() {
        final Context c = watchContext;
        if (c == null) return;
        if (writeHandler == null) writeHandler = new Handler(Looper.getMainLooper());
        if (writeTask != null) writeHandler.removeCallbacks(writeTask);
        writeTask = () -> {
            writeTask = null;
            write(c);
        };
        writeHandler.postDelayed(writeTask, 250L);
    }

    // ------------------------------------------------------------ 手动导入 / 导出

    public static void export(Context c, OutputStream out) throws Exception {
        out.write(exportBytes(c));
        out.flush();
    }

    public static byte[] exportBytes(Context c) throws Exception {
        return build(c, true).toString(2).getBytes(StandardCharsets.UTF_8);
    }

    /** 只读文件头，给「导入前确认」用：时间 / 版本 / 配置条目数。 */
    public static JSONObject peek(byte[] data) throws Exception {
        if (data == null || data.length == 0) {
            throw new IllegalArgumentException("文件是空的");
        }
        if (data.length > MAX_BYTES) {
            throw new IllegalArgumentException("配置文件过大");
        }
        JSONObject root = new JSONObject(new String(data, StandardCharsets.UTF_8));
        if (!root.has("main")) {
            throw new IllegalArgumentException("不是模块配置文件");
        }
        int fmt = root.optInt("format", 0);
        if (fmt > FORMAT) {
            throw new IllegalArgumentException("配置来自更新版本（format " + fmt + "），请先升级模块");
        }
        return root;
    }

    /** 各类配置的条目数，用于确认对话框。 */
    public static String describe(JSONObject root) {
        StringBuilder sb = new StringBuilder();
        JSONObject main = root.optJSONObject("main");
        JSONObject circular = root.optJSONObject("circular");
        JSONObject hyperbar = root.optJSONObject("hyperbar");
        JSONObject superIsland = root.optJSONObject("superIsland");
        if (main != null) {
            sb.append("主配置 ").append(main.length()).append(" 项");
        }
        if (hyperbar != null) {
            if (sb.length() > 0) sb.append(" · ");
            String cfg = hyperbar.optString("config", "");
            sb.append("统一状态图标 ").append(cfg.trim().isEmpty() ? 0 : 1).append(" 项");
        }
        JSONObject auto = root.optJSONObject("auto");
        String apps = auto != null ? auto.optString("apps", "") : root.optString("autoApps", "");
        if (!apps.isEmpty()) {
            int n = 0;
            for (String line : apps.split("\n")) {
                if (!line.trim().isEmpty()) n++;
            }
            if (sb.length() > 0) sb.append(" · ");
            sb.append("自动规则 ").append(n).append(" 个应用");
        }
        if (auto != null) {
            String on = auto.optString("on", "");
            int appStyles = countKeys(auto.optString("appStyle", ""));
            int actStyles = countKeys(auto.optString("actStyle", ""));
            int disabled = countLines(auto.optString("disabled", ""));
            int statusHide = countLines(auto.optString("statusHide", ""));
            if (sb.length() > 0) sb.append(" · ");
            sb.append("样式 ").append(appStyles + actStyles).append(" 项");
            if (disabled > 0) sb.append(" · 禁用 ").append(disabled).append(" 条");
            if (statusHide > 0) sb.append(" · 状态栏隐藏 ").append(statusHide).append(" 个");
            if ("0".equals(on.trim())) sb.append(" · 自动规则关闭");
            if ("1".equals(auto.optString("global", "").trim())) sb.append(" · 全局自动规则");
            if ("1".equals(auto.optString("globalExcludeSystem", "").trim())) sb.append(" · 排除系统应用");
            if ("1".equals(auto.optString("landscapeDisable", "").trim())) sb.append(" · 横屏禁用沉浸");
        }
        return sb.toString();
    }

    public static boolean importFrom(Context c, InputStream in) throws Exception {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        byte[] b = new byte[8192];
        long total = 0;
        int n;
        while ((n = in.read(b)) > 0) {
            total += n;
            if (total > MAX_BYTES) throw new IllegalArgumentException("配置文件过大");
            buf.write(b, 0, n);
        }
        return importBytes(c, buf.toByteArray());
    }

    public static boolean importBytes(Context c, byte[] data) throws Exception {
        JSONObject root = peek(data);
        apply(c, root);
        write(c);
        return true;
    }

    // ------------------------------------------------------------ 应用

    private static void apply(Context c, JSONObject root) throws Exception {
        apply(c, root, true);
    }

    private static void apply(Context c, JSONObject root, boolean applyAuto) throws Exception {
        JSONObject main = root.optJSONObject("main");
        if (main != null) {
            applyPrefs(PrefStore.sp(c), main);
        }

        JSONObject circular = root.optJSONObject("circular");
        if (circular != null) {
            applyPrefs(circularPrefs(c), circular);
            try {
                ConfigProvider.prefs(c);
            } catch (Throwable ignored) {
            }
            notifyCircular(c);
        }

        JSONObject hyperbar = root.optJSONObject("hyperbar");
        if (hyperbar != null) {
            applyPrefs(hyperbarPrefs(c), hyperbar);
            notifyHyperbar(c);
        }

        JSONObject superIsland = root.optJSONObject("superIsland");
        if (superIsland != null) {
            writeSuper(c, superIsland.toString());
        }

        JSONObject auto = root.optJSONObject("auto");
        if (applyAuto && auto != null) {
            applyAutoFiles(c, auto);
        } else if (applyAuto && root.has("autoApps")) {
            writeAutoApps(root.optString("autoApps", ""));
        }

        // 重新走一遍主配置保存：写外部 XML、发广播，并刷新模块配置
        Cfg cfg = PrefStore.load(c);
        PrefStore.save(c, cfg);
    }

    private static void notifyCircular(Context c) {
        try {
            c.getContentResolver().notifyChange(ConfigProvider.URI, null);
        } catch (Throwable ignored) {
        }
    }

    private static void notifyHyperbar(Context c) {
        try {
            String json = hyperbarPrefs(c).getString("config", "");
            if (json == null || json.trim().isEmpty()) return;
            writeRootFile("/data/system/dsh_hyperbar_config.json", json);
            android.content.Intent intent = new android.content.Intent(PrefStore.ACTION_HYPERBAR_CONFIG)
                    .setPackage("com.android.systemui")
                    .putExtra("config", json);
            c.sendBroadcast(intent);
        } catch (Throwable ignored) {
        }
    }

    private static SharedPreferences hyperbarPrefs(Context c) {
        return c.getSharedPreferences(HYPERBAR_PREFS, Context.MODE_PRIVATE);
    }

    private static SharedPreferences circularPrefs(Context c) {
        return c.createDeviceProtectedStorageContext().getSharedPreferences("settings", 0);
    }

    /** 自动规则的全部落盘文件；只有 root 读得到。 */
    private static JSONObject readAuto() {
        JSONObject o = new JSONObject();
        try {
            o.put("apps", readRootFile(AUTO_APPS));
            o.put("on", readRootFile(AUTO_ON));
            o.put("global", readRootFile(AUTO_GLOBAL));
            o.put("globalExcludeSystem", readRootFile(AUTO_GLOBAL_EXCLUDE));
            o.put("landscapeDisable", readRootFile(AUTO_LANDSCAPE_DISABLE));
            o.put("appStyle", readRootFile(AUTO_STYLE));
            o.put("actStyle", readRootFile(AUTO_ACT_STYLE));
            o.put("disabled", readRootFile(AUTO_DISABLED));
            o.put("statusHide", readRootFile(AUTO_STATUS_HIDE));
        } catch (Throwable ignored) {
        }
        return o;
    }

    private static String readRootFile(String path) {
        try {
            String s = com.dsh.pillmaster.auto.Shell.INSTANCE.run(
                    "cat " + path + " 2>/dev/null");
            return s == null ? "" : s;
        } catch (Throwable t) {
            return "";
        }
    }

    private static void writeRootFile(String path, String text) {
        try {
            String body = text == null ? "" : text;
            String b64 = android.util.Base64.encodeToString(
                    body.getBytes(StandardCharsets.UTF_8),
                    android.util.Base64.NO_WRAP);
            com.dsh.pillmaster.auto.Shell.INSTANCE.run(
                    "echo '" + b64 + "' | base64 -d > " + path + "\n"
                            + "chmod 644 " + path + "\n"
                            + "chcon u:object_r:system_data_file:s0 " + path + " 2>/dev/null");
        } catch (Throwable ignored) {
        }
    }

    private static void writeAutoApps(String text) {
        writeRootFile(AUTO_APPS, text);
    }

    private static void applyAutoFiles(Context c, JSONObject auto) {
        writeRootFile(AUTO_APPS, auto.optString("apps", ""));
        writeRootFile(AUTO_ON, auto.optString("on", ""));
        if (auto.has("global")) {
            writeRootFile(AUTO_GLOBAL, auto.optString("global", "0"));
        }
        if (auto.has("globalExcludeSystem")) {
            writeRootFile(AUTO_GLOBAL_EXCLUDE, auto.optString("globalExcludeSystem", "1"));
        }
        if (auto.has("landscapeDisable")) {
            writeRootFile(AUTO_LANDSCAPE_DISABLE, auto.optString("landscapeDisable", "0"));
        }
        writeRootFile(AUTO_STYLE, auto.optString("appStyle", ""));
        writeRootFile(AUTO_ACT_STYLE, auto.optString("actStyle", ""));
        writeRootFile(AUTO_DISABLED, auto.optString("disabled", ""));
        if (auto.has("statusHide")) {
            writeRootFile(AUTO_STATUS_HIDE, auto.optString("statusHide", ""));
        }
    }

    private static void clearAuto() {
        writeRootFile(AUTO_APPS, "");
        writeRootFile(AUTO_ON, "0");
        writeRootFile(AUTO_GLOBAL, "0");
        writeRootFile(AUTO_GLOBAL_EXCLUDE, "1");
        writeRootFile(AUTO_LANDSCAPE_DISABLE, "0");
        writeRootFile(AUTO_STYLE, "{}");
        writeRootFile(AUTO_ACT_STYLE, "{}");
        writeRootFile(AUTO_DISABLED, "");
        writeRootFile(AUTO_STATUS_HIDE, "");
    }

    private static int countKeys(String json) {
        try {
            return json == null || json.trim().isEmpty() ? 0 : new JSONObject(json).length();
        } catch (Throwable t) {
            return 0;
        }
    }

    private static int countLines(String text) {
        int n = 0;
        if (text == null) return 0;
        for (String line : text.split("\n")) {
            if (!line.trim().isEmpty()) n++;
        }
        return n;
    }

    private static JSONObject dumpPrefs(SharedPreferences sp) throws Exception {
        JSONObject out = new JSONObject();
        for (Map.Entry<String, ?> e : sp.getAll().entrySet()) {
            Object v = e.getValue();
            if (v instanceof Set) {
                JSONArray arr = new JSONArray();
                for (Object o : (Set<?>) v) arr.put(String.valueOf(o));
                out.put(e.getKey(), arr);
            } else if (v != null) {
                out.put(e.getKey(), v);
            }
        }
        return out;
    }

    private static void applyPrefs(SharedPreferences sp, JSONObject obj) throws Exception {
        SharedPreferences.Editor e = sp.edit();
        e.clear();
        java.util.Iterator<String> keys = obj.keys();
        while (keys.hasNext()) {
            String k = keys.next();
            Object v = obj.opt(k);
            if (v == null || v == JSONObject.NULL) continue;
            if (v instanceof Boolean) e.putBoolean(k, (Boolean) v);
            else if (v instanceof Integer) e.putInt(k, (Integer) v);
            else if (v instanceof Long) e.putLong(k, (Long) v);
            else if (v instanceof Float) e.putFloat(k, (Float) v);
            else if (v instanceof Double) e.putFloat(k, ((Double) v).floatValue());
            else if (v instanceof JSONArray) {
                JSONArray arr = (JSONArray) v;
                Set<String> set = new HashSet<>();
                for (int i = 0; i < arr.length(); i++) set.add(arr.optString(i));
                e.putStringSet(k, set);
            } else {
                e.putString(k, String.valueOf(v));
            }
        }
        e.apply();
    }

    // ------------------------------------------------------------ 文件工具

    private static File latestModuleFile(Context c) {
        File a = internalFile(c);
        File b = externalFile(c);
        File best = null;
        if (readable(a)) best = a;
        if (readable(b) && (best == null || b.lastModified() > best.lastModified())) best = b;
        return best;
    }


    private static String readLatestSuper(Context c) throws Exception {
        File a = SuperIslandConfig.internalFile(c);
        File b = SuperIslandConfig.file(c);
        File f = a;
        if (!readable(f) || (readable(b) && b.lastModified() > f.lastModified())) f = b;
        return readable(f) ? readText(f) : null;
    }

    private static void writeSuper(Context c, String text) throws Exception {
        writeText(SuperIslandConfig.internalFile(c), text);
        File ext = SuperIslandConfig.file(c);
        if (!ext.equals(SuperIslandConfig.internalFile(c))) writeText(ext, text);
    }

    private static boolean readable(File f) {
        try {
            return f != null && f.exists() && f.canRead();
        } catch (Throwable t) {
            return false;
        }
    }

    private static String readText(File f) throws Exception {
        FileInputStream in = new FileInputStream(f);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            long total = 0;
            int n;
            while ((n = in.read(b)) > 0) {
                total += n;
                if (total > MAX_BYTES) throw new IllegalArgumentException("配置文件过大");
                out.write(b, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            in.close();
        }
    }

    private static void writeText(File f, String text) throws Exception {
        if (f == null) return;
        File dir = f.getParentFile();
        if (dir != null && !dir.exists()) dir.mkdirs();
        File tmp = new File(f.getPath() + ".tmp");
        FileOutputStream out = new FileOutputStream(tmp);
        try {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        } finally {
            out.close();
        }
        if (f.exists()) f.delete();
        if (!tmp.renameTo(f)) throw new IllegalStateException("写入失败");
        try {
            f.setReadable(true, false);
            if (dir != null) {
                dir.setReadable(true, false);
                dir.setExecutable(true, false);
            }
        } catch (Throwable ignored) {
        }
    }
}
