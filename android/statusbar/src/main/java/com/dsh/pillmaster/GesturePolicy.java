package com.dsh.pillmaster;

/**
 * 手势提示线显示策略，参考 HyperNavBar 的三态 + 触摸唤醒模型：
 *  - 始终显示 / 自动隐藏 / 始终隐藏；
 *  - 触摸底部手势区或滑动时，临时显示 autoHideMs 那么久；
 *  - 切换 Activity（或应用）时重新计时。
 *
 * 这个类只管“现在该不该画”，不碰 View alpha，也不碰系统可见性。
 */
final class GesturePolicy {

    static final int DEFAULT_AUTO_HIDE_MS = 3_000;
    static final long HOLD_STALE_MS = 10_000L;

    private int mode = Cfg.SHOW_AUTO;
    private boolean autoHideOnActivity = true;
    private boolean touchReveal = true;
    private int autoHideMs = DEFAULT_AUTO_HIDE_MS;

    private String pkg;
    private String act;
    private long shownAt;
    private long touchRevealUntil;
    private long swipeRevealUntil;
    private long lastTouchAt;
    private long lastSwipeAt;
    private boolean touchHeld;
    private boolean swipeHeld;

    void configure(int nextMode, boolean nextAutoHideOnActivity, boolean nextTouchReveal,
                   int nextAutoHideMs, long now) {
        int nextDelay = Cfg.clamp(nextAutoHideMs, 500, 10000);
        if (mode == nextMode && autoHideOnActivity == nextAutoHideOnActivity
                && touchReveal == nextTouchReveal && autoHideMs == nextDelay) {
            return;
        }
        int previous = mode;
        int previousDelay = autoHideMs;
        mode = nextMode;
        autoHideOnActivity = nextAutoHideOnActivity;
        touchReveal = nextTouchReveal;
        autoHideMs = nextDelay;
        if (previous != mode || previousDelay != nextDelay) {
            shownAt = now;
        }
    }

    void foreground(String nextPkg, String nextAct, long now) {
        boolean appChanged = pkg != null && !pkg.equals(nextPkg);
        boolean actChanged = act != null && !act.equals(nextAct);
        boolean changed = autoHideOnActivity ? (actChanged || appChanged) : appChanged;
        pkg = nextPkg;
        act = nextAct;
        if (changed || shownAt == 0L) {
            shownAt = now;
        }
    }

    void reveal(long now) {
        shownAt = now;
    }

    void touchDown(long now) {
        touchHeld = true;
        lastTouchAt = now;
        touchRevealUntil = now + autoHideMs;
    }

    void touchEvent(long now) {
        if (!touchHeld) {
            return;
        }
        lastTouchAt = now;
        touchRevealUntil = now + autoHideMs;
    }

    void touchUp(long now) {
        if (!touchHeld) {
            return;
        }
        touchHeld = false;
        touchRevealUntil = now + autoHideMs;
    }

    void swipeDown(long now) {
        swipeHeld = true;
        lastSwipeAt = now;
        swipeRevealUntil = now + autoHideMs;
    }

    void swipeEvent(long now) {
        if (!swipeHeld) {
            return;
        }
        lastSwipeAt = now;
        swipeRevealUntil = now + autoHideMs;
    }

    void swipeUp(long now) {
        if (!swipeHeld) {
            return;
        }
        swipeHeld = false;
        swipeRevealUntil = now + autoHideMs;
    }

    private static boolean holdActive(boolean held, long lastAt, long now) {
        return held && now - lastAt < HOLD_STALE_MS;
    }

    boolean touchRevealActive(long now) {
        return holdActive(touchHeld, lastTouchAt, now) || now < touchRevealUntil;
    }

    boolean swipeRevealActive(long now) {
        return holdActive(swipeHeld, lastSwipeAt, now) || now < swipeRevealUntil;
    }

    void clearTouchReveal() {
        touchHeld = false;
        touchRevealUntil = 0L;
        lastTouchAt = 0L;
    }

    void clearSwipeReveal() {
        swipeHeld = false;
        swipeRevealUntil = 0L;
        lastSwipeAt = 0L;
    }

    /** 当前是否需要隐藏。 */
    boolean hidden(long now) {
        if (mode == Cfg.SHOW_HIDE) {
            return true;
        }
        if (mode == Cfg.SHOW_ALWAYS) {
            return false;
        }
        if (touchRevealActive(now) || swipeRevealActive(now)) {
            return false;
        }
        return now - shownAt >= autoHideMs;
    }

    boolean touchRevealEnabled() {
        return touchReveal;
    }

    int mode() {
        return mode;
    }

    String state(long now) {
        String m = mode == Cfg.SHOW_ALWAYS ? "always" : mode == Cfg.SHOW_HIDE ? "hide" : "auto";
        return m + (hidden(now) ? "/hidden" : "/shown")
                + " touch=" + (touchRevealActive(now) ? 1 : 0)
                + " swipe=" + (swipeRevealActive(now) ? 1 : 0);
    }
}
