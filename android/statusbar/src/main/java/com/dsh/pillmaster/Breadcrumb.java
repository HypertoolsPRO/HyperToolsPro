package com.dsh.pillmaster;

import java.io.File;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;

/** 系统框架 Hook 的活动面包屑：崩溃后能看出最后是哪一项在动。 */
final class Breadcrumb {

    private static final String FILE = "/data/system/dsh_hook_breadcrumb.tsv";
    private static final long MIN_GAP = 1000L;
    private static final java.util.Map<String, Long> LAST = new java.util.HashMap<>();

    private Breadcrumb() {
    }

    static void mark(String name) {
        try {
            long now = System.currentTimeMillis();
            Long last = LAST.get(name);
            if (last != null && now - last < MIN_GAP) return;
            LAST.put(name, now);
            String line = now + "\t" + name + "\n";
            FileOutputStream out = new FileOutputStream(FILE, true);
            try {
                out.write(line.getBytes("UTF-8"));
            } finally {
                out.close();
            }
            trim();
        } catch (Throwable ignored) {
        }
    }

    private static void trim() {
        try {
            File f = new File(FILE);
            if (f.length() < 32 * 1024) return;
            String all = "";
            RandomAccessFile raf = new RandomAccessFile(f, "r");
            try {
                byte[] buf = new byte[(int) Math.min(f.length(), 16 * 1024)];
                raf.seek(Math.max(0, f.length() - buf.length));
                raf.readFully(buf);
                all = new String(buf, "UTF-8");
            } finally {
                raf.close();
            }
            int cut = all.indexOf('\n');
            if (cut >= 0) all = all.substring(cut + 1);
            FileOutputStream out = new FileOutputStream(f, false);
            try {
                out.write(all.getBytes("UTF-8"));
            } finally {
                out.close();
            }
        } catch (Throwable ignored) {
        }
    }

    /** 自检页用：返回最后 N 行（时间 特征）。 */
    static String tail(int lines) {
        try {
            File f = new File(FILE);
            if (!f.canRead()) return "";
            java.io.BufferedReader r = new java.io.BufferedReader(new java.io.FileReader(f));
            java.util.ArrayDeque<String> q = new java.util.ArrayDeque<>();
            try {
                String line;
                while ((line = r.readLine()) != null) {
                    if (q.size() >= lines) q.removeFirst();
                    q.addLast(line);
                }
            } finally {
                r.close();
            }
            StringBuilder sb = new StringBuilder();
            java.text.SimpleDateFormat fmt = new java.text.SimpleDateFormat(
                    "MM-dd HH:mm:ss", java.util.Locale.US);
            for (String s : q) {
                String[] p = s.split("\t", 2);
                long t = 0;
                try {
                    t = Long.parseLong(p[0]);
                } catch (Throwable ignored) {
                }
                sb.append(fmt.format(new java.util.Date(t))).append("  ")
                        .append(p.length > 1 ? p[1] : "").append('\n');
            }
            return sb.toString().trim();
        } catch (Throwable t) {
            return "";
        }
    }
}
