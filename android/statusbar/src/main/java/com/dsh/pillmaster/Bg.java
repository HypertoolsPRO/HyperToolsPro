package com.dsh.pillmaster;

import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 后台串行执行器：写文件、root 调用、配置快照都丢到这里，别卡主线程。 */
final class Bg {

    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "PillBg");
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private Bg() {
    }

    static void run(Runnable r) {
        try {
            IO.execute(r);
        } catch (Throwable ignored) {
        }
    }

    static void post(Runnable r) {
        MAIN.post(r);
    }

    /** 延后到下一帧之后执行，避免和首次布局抢时间。 */
    static void postDelayed(Runnable r, long ms) {
        MAIN.postDelayed(r, ms);
    }
}
