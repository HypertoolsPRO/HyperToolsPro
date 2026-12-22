package com.dsh.pillmaster;

import android.os.SystemClock;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.InputStreamReader;
import java.util.HashMap;
import java.util.Map;

/** 采样取色/视图取色的颜色缓存：SystemUI 写入，system_server 注入时读取。 */
final class AutoColorCache {

    private static final String EXT =
            "/storage/emulated/0/Android/media/io.github.hypertoolspro/auto_color_cache.json";
    private static final String DATA =
            "/data/media/0/Android/media/io.github.hypertoolspro/auto_color_cache.json";
    private static final String TMP =
            "/data/local/tmp/dsh_auto_color_cache.json";
    private static final String SYS =
            "/data/system/dsh_auto_color_cache.json";

    private static final Map<String, Integer> MEMORY = new HashMap<String, Integer>();
    private static boolean loaded;
    private static long loadedMtime = -1L;
    private static long lastWrite;
    private static String lastKey = "";
    private static int lastColor;
    private static boolean dirty;

    private AutoColorCache() {
    }

    static synchronized void observe(String pkg, String act, int color) {
        try {
            if (pkg == null || pkg.isEmpty() || act == null || act.isEmpty()) return;
            if ((color >>> 24) == 0) return;
            if (!loaded) loadIfChanged();
            String key = key(pkg, act);
            long now = SystemClock.uptimeMillis();
            if (key.equals(lastKey) && color == lastColor) {
                if (dirty && now - lastWrite >= 900L) {
                    lastWrite = now;
                    writeAsync();
                    dirty = false;
                }
                return;
            }
            lastKey = key;
            lastColor = color;
            Integer old = MEMORY.get(key);
            if (old != null && old.intValue() == color) return;
            MEMORY.put(key, Integer.valueOf(color));
            dirty = true;
            if (now - lastWrite >= 900L) {
                lastWrite = now;
                writeAsync();
                dirty = false;
            }
        } catch (Throwable ignored) {
        }
    }

    static synchronized int lookup(String pkg, String act) {
        try {
            if (pkg == null || act == null) return 0;
            loadIfChanged();
            Integer v = MEMORY.get(key(pkg, act));
            return v == null ? 0 : v.intValue();
        } catch (Throwable ignored) {
            return 0;
        }
    }

    static long mtime() {
        long t = 0L;
        String[] paths = {EXT, DATA, TMP, SYS};
        for (String p : paths) {
            try {
                long m = new File(p).lastModified();
                if (m > t) t = m;
            } catch (Throwable ignored) {
            }
        }
        return t;
    }

    private static String key(String pkg, String act) {
        String a = act.trim();
        String p = pkg.trim();
        if (a.startsWith(p + "/")) a = a.substring(p.length() + 1);
        if (a.startsWith(".")) a = p + a;
        return p + "|" + a;
    }

    private static void loadIfChanged() {
        long m = mtime();
        if (loaded && m == loadedMtime) return;
        loaded = true;
        loadedMtime = m;
        Map<String, Integer> out = new HashMap<String, Integer>();
        String[] paths = {EXT, DATA, TMP, SYS};
        for (String path : paths) {
            try {
                File f = new File(path);
                if (!f.canRead()) continue;
                StringBuilder sb = new StringBuilder();
                BufferedReader r = new BufferedReader(new FileReader(f));
                try {
                    String line;
                    while ((line = r.readLine()) != null) sb.append(line);
                } finally {
                    r.close();
                }
                JSONObject o = new JSONObject(sb.toString());
                java.util.Iterator<String> it = o.keys();
                while (it.hasNext()) {
                    String k = it.next();
                    int v = o.optInt(k, 0);
                    if (v != 0) out.put(k, Integer.valueOf(v));
                }
                if (!out.isEmpty()) break;
            } catch (Throwable ignored) {
            }
        }
        MEMORY.clear();
        MEMORY.putAll(out);
    }

    private static void writeAsync() {
        final String text;
        try {
            JSONObject o = new JSONObject();
            for (Map.Entry<String, Integer> e : MEMORY.entrySet()) {
                o.put(e.getKey(), e.getValue().intValue());
            }
            text = o.toString();
        } catch (Throwable t) {
            return;
        }
        new Thread(new Runnable() {
            public void run() {
                writeText(text);
            }
        }, "AutoColorCacheWrite").start();
    }

    private static void writeText(String text) {
        String[] paths = {EXT, DATA, TMP, SYS};
        try {
            for (String path : paths) {
                try {
                    File f = new File(path);
                    File dir = f.getParentFile();
                    if (dir != null && !dir.exists()) dir.mkdirs();
                    File tmp = new File(path + ".tmp");
                    FileOutputStream out = new FileOutputStream(tmp);
                    try {
                        out.write(text.getBytes("UTF-8"));
                    } finally {
                        out.close();
                    }
                    if (tmp.renameTo(f)) {
                        f.setReadable(true, false);
                        loadedMtime = mtime();
                        dirty = false;
                        return;
                    }
                    try {
                        FileOutputStream out2 = new FileOutputStream(f);
                        try {
                            out2.write(text.getBytes("UTF-8"));
                        } finally {
                            out2.close();
                        }
                        f.setReadable(true, false);
                        loadedMtime = mtime();
                        return;
                    } catch (Throwable ignored) {
                    }
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
    }
}
