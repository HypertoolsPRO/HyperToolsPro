package com.dsh.pillmaster;

import java.io.BufferedReader;
import java.io.InputStreamReader;

/** 极简 root 执行器：只用来重启系统界面/桌面，让 LSPosed 重新加载模块。 */
final class Sh {

    private static String suPath;
    private static boolean probed;
    private static boolean rooted;

    private Sh() {
    }

    static synchronized void resetProbe() {
        probed = false;
        rooted = false;
        suPath = null;
    }

    /** 一键请求 Root：清掉旧探测结果，重新走 su 授权。 */
    static synchronized boolean requestRoot() {
        resetProbe();
        return hasRoot();
    }

    static synchronized boolean cachedRoot() {
        return probed && rooted;
    }

    static synchronized boolean hasRoot() {
        if (probed) {
            return rooted;
        }
        probed = true;
        String[] paths = {"su", "/system/bin/su", "/system/xbin/su", "/sbin/su",
                "/debug_ramdisk/su"};
        for (int i = 0; i < paths.length; i++) {
            if (probe(paths[i])) {
                suPath = paths[i];
                rooted = true;
                return true;
            }
        }
        rooted = false;
        return false;
    }

    static String exec(String cmd) {
        if (!hasRoot()) {
            return "";
        }
        Process p = null;
        try {
            p = Runtime.getRuntime().exec(new String[]{suPath, "-c", cmd});
            return drain(p);
        } catch (Throwable t) {
            return "";
        } finally {
            if (p != null) {
                try {
                    p.destroy();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    /** 打开一个长期 root 进程（例如 logcat 事件流）。调用方负责 destroy。 */
    static Process open(String cmd) {
        if (!hasRoot()) {
            return null;
        }
        try {
            return Runtime.getRuntime().exec(new String[]{suPath, "-c", cmd});
        } catch (Throwable t) {
            return null;
        }
    }

    static boolean run(String cmd) {
        if (!hasRoot()) {
            return false;
        }
        Process p = null;
        try {
            p = Runtime.getRuntime().exec(new String[]{suPath, "-c", cmd});
            drain(p);
            return p.waitFor() == 0;
        } catch (Throwable t) {
            return false;
        } finally {
            if (p != null) {
                try {
                    p.destroy();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static boolean probe(String bin) {
        Process p = null;
        try {
            p = Runtime.getRuntime().exec(new String[]{bin, "-c", "id"});
            String out = drain(p);
            int code = p.waitFor();
            return code == 0 && out.contains("uid=0");
        } catch (Throwable t) {
            return false;
        } finally {
            if (p != null) {
                try {
                    p.destroy();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static String drain(Process p) {
        try {
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = r.readLine()) != null) {
                sb.append(line).append('\n');
                if (sb.length() > 4096) {
                    break;
                }
            }
            return sb.toString();
        } catch (Throwable t) {
            return "";
        }
    }
}
