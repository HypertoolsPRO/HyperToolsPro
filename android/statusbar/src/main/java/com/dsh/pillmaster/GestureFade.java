package com.dsh.pillmaster;

/** 提示线显隐透明度动画：默认 220ms，触摸/滑动快速显示 90ms。 */
final class GestureFade {

    static final long DURATION_MS = 220L;
    static final long QUICK_MS = 90L;

    private float from;
    private float target;
    private long startedAt;
    private long duration = DURATION_MS;

    GestureFade(boolean hidden) {
        from = hidden ? 0f : 1f;
        target = from;
    }

    float alpha(boolean hidden, long now, boolean quickReveal) {
        float next = hidden ? 0f : 1f;
        float current = value(now);
        if (next != target) {
            from = current;
            target = next;
            startedAt = now;
            duration = (!hidden && quickReveal) ? QUICK_MS : DURATION_MS;
        }
        return current;
    }

    boolean running(long now) {
        return from != target && now - startedAt < duration;
    }

    private float value(long now) {
        float progress = ((now - startedAt) / (float) duration);
        if (progress < 0f) {
            progress = 0f;
        } else if (progress > 1f) {
            progress = 1f;
        }
        float eased = progress * progress * (3f - 2f * progress);
        return from + (target - from) * eased;
    }
}
