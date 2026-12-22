package com.dsh.pillmaster;

import android.content.Context;

import org.json.JSONObject;

import java.io.File;

/**
 * 精简后的配置工具：只保留文件路径与「低电量弹窗抑制」这一项。
 * 超级岛相关配置已随功能一起移除。
 */
public final class SuperIslandConfig {

    public static final String SELF_PKG = "io.github.hypertoolspro";

    public SuperIslandConfig() {
    }

    // ---------------------------------------------------------------- 文件路径

    public static File outDir() {
        File d = new File("/sdcard/Android/media/" + SELF_PKG);
        if (!d.exists()) d.mkdirs();
        return d;
    }

    public static File outFile(String name) {
        return new File(outDir(), name);
    }

    public static File internalFile(Context c) {
        File d = new File(c.getFilesDir(), "superisland");
        if (!d.exists()) d.mkdirs();
        return new File(d, "config.json");
    }

    public static File file(Context c) {
        return new File(outDir(), "superisland/config.json");
    }

    public static File readOutFile(String name) {
        return outFile(name);
    }

    public static void prune(File dir, String prefix, int keep) {
        try {
            File[] fs = dir.listFiles();
            if (fs == null || fs.length <= keep) return;
            java.util.Arrays.sort(fs, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
            for (int i = keep; i < fs.length; i++) {
                if (fs[i].getName().startsWith(prefix)) fs[i].delete();
            }
        } catch (Throwable ignored) {
        }
    }

    // ---------------------------------------------------------------- 读写

    public static SuperIslandConfig loadForHook() {
        SuperIslandConfig c = new SuperIslandConfig();
        try {
            File f = outFile("superisland/config.json");
            if (!f.canRead()) return c;
            StringBuilder sb = new StringBuilder();
            java.io.BufferedReader r = new java.io.BufferedReader(
                    new java.io.FileReader(f));
            try {
                String line;
                while ((line = r.readLine()) != null) sb.append(line);
            } finally {
                r.close();
            }
            JSONObject o = new JSONObject(sb.toString());

        } catch (Throwable ignored) {
        }
        return c;
    }

    public static SuperIslandConfig load(Context c) {
        return loadForHook();
    }

    public void save(Context c) {
        try {
            File dir = outFile("superisland/config.json").getParentFile();
            if (dir != null && !dir.exists()) dir.mkdirs();
            JSONObject o = new JSONObject();

            java.io.FileOutputStream out = new java.io.FileOutputStream(
                    outFile("superisland/config.json"));
            try {
                out.write(o.toString().getBytes("UTF-8"));
            } finally {
                out.close();
            }
        } catch (Throwable ignored) {
        }
    }
}
