package com.dsh.pillmaster;

import android.content.Context;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 旧版「自动记录 / 状态栏自动隐藏 / 屏幕缺口」三套应用名单的统一读写入口。
 *
 * <p>数据格式必须保持兼容：屏幕缺口名单在旧版 {@code Cfg.cutoutApps}（逗号分隔），
 * 自动记录/状态栏隐藏名单在 {@code /data/system} 下的换行文本文件。新 Compose 页面
 * 通过这一层读写，避免 UI 侧重复拼 root 脚本。
 */
public final class LegacyAppSelection {
    public static final String TARGET_CUTOUT = "cutout";
    public static final String TARGET_STATUS = "status";
    public static final String TARGET_AUTO = "auto";

    private static final String AUTO_APPS = "/data/system/dsh_auto_apps.txt";
    private static final String STATUS_APPS = "/data/system/dsh_auto_statusbar_apps.txt";

    private LegacyAppSelection() {
    }

    public static final class LoadResult {
        public final boolean success;
        public final Set<String> packages;
        public final String error;

        LoadResult(boolean success, Set<String> packages, String error) {
            this.success = success;
            this.packages = packages;
            this.error = error;
        }
    }

    public static final class SaveResult {
        public final boolean success;
        public final int count;
        public final String message;

        SaveResult(boolean success, int count, String message) {
            this.success = success;
            this.count = count;
            this.message = message;
        }
    }

    public static LoadResult load(Context context, String target) {
        try {
            if (TARGET_CUTOUT.equals(target)) {
                Cfg cfg = PrefStore.load(context);
                return new LoadResult(true, parseCommaList(cfg.cutoutApps), null);
            }
            if (!Sh.hasRoot()) {
                return new LoadResult(false, Collections.<String>emptySet(), "没有 Root 权限");
            }
            String path = TARGET_STATUS.equals(target) ? STATUS_APPS : AUTO_APPS;
            return new LoadResult(true, parseLines(Sh.exec("cat " + path + " 2>/dev/null")), null);
        } catch (Throwable t) {
            return new LoadResult(false, Collections.<String>emptySet(), "读取失败");
        }
    }

    public static SaveResult save(Context context, String target, Set<String> selected) {
        try {
            if (selected == null) selected = Collections.emptySet();
            if (TARGET_CUTOUT.equals(target)) {
                Cfg cfg = PrefStore.load(context);
                cfg.cutoutApps = joinSelected(selected, ",");
                PrefStore.save(context, cfg);
                StatusGestureBridge.pushCutout(context, cfg);
                return new SaveResult(
                        true,
                        selected.size(),
                        selected.isEmpty() ? "未选择应用，缺口不会隐藏" : "已选 " + selected.size() + " 个应用"
                );
            }

            if (!Sh.hasRoot()) {
                return new SaveResult(false, 0, "保存失败：没有 Root 权限");
            }

            if (TARGET_STATUS.equals(target)) {
                // 状态栏自动隐藏名单必须是自动记录名单的子集，否则状态栏 Hook 交集后不会生效。
                Set<String> auto = parseLines(Sh.exec("cat " + AUTO_APPS + " 2>/dev/null"));
                auto.addAll(selected);
                return writeLists(
                        context,
                        auto,
                        selected,
                        selected.size(),
                        selected.isEmpty() ? "未选择应用，状态栏不会自动隐藏" : "已选 " + selected.size() + " 个应用"
                );
            }

            // 自动记录名单变化后，把状态栏名单裁剪到新的自动记录名单内。
            Set<String> status = parseLines(Sh.exec("cat " + STATUS_APPS + " 2>/dev/null"));
            status.retainAll(selected);
            return writeLists(
                    context,
                    selected,
                    status,
                    selected.size(),
                    selected.isEmpty() ? "已清空自动记录的应用" : "已选 " + selected.size() + " 个应用"
            );
        } catch (Throwable t) {
            return new SaveResult(false, 0, "保存失败");
        }
    }

    private static SaveResult writeLists(
            Context context,
            Set<String> auto,
            Set<String> status,
            int count,
            String successMessage
    ) {
        StringBuilder script = new StringBuilder();
        script.append("set -e\n");
        script.append(writeFile(AUTO_APPS, auto));
        script.append(writeFile(STATUS_APPS, status));
        script.append("chmod 644 ").append(AUTO_APPS).append(" ").append(STATUS_APPS).append("\n");
        script.append("chcon u:object_r:system_data_file:s0 ").append(AUTO_APPS).append(" 2>/dev/null || true\n");
        script.append("chcon u:object_r:system_data_file:s0 ").append(STATUS_APPS).append(" 2>/dev/null || true\n");
        script.append("exit 0\n");
        boolean ok = Sh.run(script.toString());
        if (!ok) {
            return new SaveResult(false, 0, "保存失败：Root 写入失败");
        }
        try {
            ModuleConfig.write(context);
        } catch (Throwable ignored) {
        }
        return new SaveResult(true, count, successMessage);
    }

    private static String writeFile(String path, Set<String> packages) {
        StringBuilder out = new StringBuilder();
        out.append("cat > ").append(path).append(" <<'DSHEOF'\n");
        for (String pkg : packages) {
            if (pkg != null && !pkg.trim().isEmpty()) out.append(pkg.trim()).append('\n');
        }
        out.append("DSHEOF\n");
        return out.toString();
    }

    private static Set<String> parseCommaList(String value) {
        LinkedHashSet<String> result = new LinkedHashSet<>();
        if (value == null) return result;
        for (String item : value.split(",")) {
            String pkg = item.trim();
            if (!pkg.isEmpty()) result.add(pkg);
        }
        return result;
    }

    private static Set<String> parseLines(String value) {
        LinkedHashSet<String> result = new LinkedHashSet<>();
        if (value == null) return result;
        for (String item : value.split("\n")) {
            String pkg = item.trim();
            if (!pkg.isEmpty()) result.add(pkg);
        }
        return result;
    }

    private static String joinSelected(Set<String> selected, String delimiter) {
        StringBuilder out = new StringBuilder();
        for (String pkg : selected) {
            if (pkg == null || pkg.trim().isEmpty()) continue;
            if (out.length() > 0) out.append(delimiter);
            out.append(pkg.trim());
        }
        return out.toString();
    }
}
