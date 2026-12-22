package com.dsh.pillmaster;

import de.robv.android.xposed.XposedBridge;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Locale;

/** 环形日志 + Xposed 日志，方便在设置页自检。 */
public final class Xlog {

    private static final int MAX = 120;
    private static final ArrayDeque<String> RING = new ArrayDeque<String>();
    private static final ThreadLocal<SimpleDateFormat> FMT =
            new ThreadLocal<SimpleDateFormat>() {
                @Override
                protected SimpleDateFormat initialValue() {
                    return new SimpleDateFormat("MM-dd HH:mm:ss", Locale.US);
                }
            };
    private static volatile boolean verbose = false;

    private Xlog() {
    }

    public static void setVerbose(boolean v) {
        verbose = v;
    }

    public static void boot(String tag, String msg) {
        push(tag, msg, null, true);
    }

    public static void i(String tag, String msg) {
        push(tag, msg, null, false);
    }

    public static void d(String tag, String msg) {
        if (verbose) {
            push(tag, msg, null, false);
        } else {
            pushSilent(tag, msg);
        }
    }

    public static void e(String tag, String msg, Throwable t) {
        push(tag, msg, t, true);
    }

    private static String stamp() {
        try {
            return FMT.get().format(new Date());
        } catch (Throwable t) {
            return "";
        }
    }

    private static void pushSilent(String tag, String msg) {
        synchronized (RING) {
            RING.addLast(stamp() + " " + tag + ": " + msg);
            while (RING.size() > MAX) {
                RING.pollFirst();
            }
        }
    }

    private static void push(String tag, String msg, Throwable t, boolean force) {
        String time = stamp();
        String line = "[" + time + "] [小白条] " + tag + ": " + msg;
        if (t != null) {
            line = line + " / " + t.getClass().getSimpleName() + ": " + t.getMessage();
        }
        synchronized (RING) {
            StringBuilder sb = new StringBuilder(time).append(' ')
                    .append(tag).append(": ").append(msg);
            if (t != null) {
                sb.append(" / ").append(t);
            }
            RING.addLast(sb.toString());
            while (RING.size() > MAX) {
                RING.pollFirst();
            }
        }
        if (verbose || force) {
            try {
                XposedBridge.log(line);
            } catch (Throwable ignored) {
            }
        }
    }

    public static void clear() {
        synchronized (RING) {
            RING.clear();
        }
    }

    public static String dump() {
        StringBuilder sb = new StringBuilder();
        synchronized (RING) {
            for (String s : RING) {
                sb.append(s).append('\n');
            }
        }
        return sb.toString();
    }
}
