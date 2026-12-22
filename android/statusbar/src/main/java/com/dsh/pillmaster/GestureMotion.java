package com.dsh.pillmaster;

/**
 * 滑动跟随的阻尼弹簧，参考 HyperNavBar 的 GestureHandleMotion。
 * 只算绘制偏移，不消费输入、不改布局。
 */
final class GestureMotion {

    private static final float DRAG_STIFFNESS = 150f;
    private static final float DRAG_DAMPING = 25f;
    private static final float RETURN_STIFFNESS = 105f;
    private static final float RETURN_DAMPING = 16f;
    private static final float SETTLED_DISTANCE = 0.15f;
    private static final float SETTLED_SPEED = 2f;

    private float startX;
    private float startY;
    private float x;
    private float y;
    private float velocityX;
    private float velocityY;
    private float targetX;
    private float targetY;
    private float range;
    private long lastFrameAt;
    private long holdUntil;
    private boolean dragging;
    private long holdMs = 260L;
    private float followFactor = 0.5f;
    private float returnScale = 1f;

    void configure(int hold, int followPercent, int returnPercent) {
        holdMs = Cfg.clamp(hold, 0, 2000);
        followFactor = Cfg.clamp(followPercent, 0, 150) / 100f;
        returnScale = Cfg.clamp(returnPercent, 25, 400) / 100f;
    }

    void start(float rawX, float rawY, long now) {
        advance(now);
        startX = rawX;
        startY = rawY;
        targetX = 0f;
        targetY = 0f;
        holdUntil = 0L;
        dragging = true;
        lastFrameAt = now;
    }

    void move(float rawX, float rawY, float maxRange, long now) {
        if (!dragging) {
            return;
        }
        advance(now);
        range = Math.max(0f, maxRange);
        targetX = resisted((rawX - startX) * followFactor);
        targetY = resisted((rawY - startY) * followFactor);
    }

    void release(long now) {
        if (!dragging) {
            return;
        }
        advance(now);
        dragging = false;
        holdUntil = now + holdMs;
    }

    void reset() {
        dragging = false;
        x = 0f;
        y = 0f;
        velocityX = 0f;
        velocityY = 0f;
        targetX = 0f;
        targetY = 0f;
        lastFrameAt = 0L;
        holdUntil = 0L;
    }

    Frame frame(long now) {
        advance(now);
        boolean holding = dragging || now < holdUntil;
        float goalX = holding ? targetX : 0f;
        float goalY = holding ? targetY : 0f;
        // 松手后的 hold 期间即使已经到达目标位置也要继续出帧，
        // 否则会停在这里等系统下一次重绘，看起来像卡一下再弹回。
        boolean waitingHold = !dragging && now < holdUntil;
        boolean running = waitingHold
                || Math.abs(x - goalX) > SETTLED_DISTANCE
                || Math.abs(y - goalY) > SETTLED_DISTANCE
                || Math.abs(velocityX) > SETTLED_SPEED
                || Math.abs(velocityY) > SETTLED_SPEED;
        return new Frame(x, y, running);
    }

    private void advance(long now) {
        if (lastFrameAt == 0L || now <= lastFrameAt) {
            lastFrameAt = now;
            return;
        }
        long cursor = Math.max(lastFrameAt, now - 1000L);
        while (cursor < now) {
            long stepMs = Math.min(16L, now - cursor);
            cursor += stepMs;
            boolean holding = dragging || cursor < holdUntil;
            float stiffness = dragging ? DRAG_STIFFNESS : RETURN_STIFFNESS * returnScale;
            float damping = dragging ? DRAG_DAMPING : (float) (RETURN_DAMPING * Math.sqrt(returnScale));
            float dt = stepMs / 1000f;
            float goalX = holding ? targetX : 0f;
            float goalY = holding ? targetY : 0f;
            velocityX += ((goalX - x) * stiffness - velocityX * damping) * dt;
            velocityY += ((goalY - y) * stiffness - velocityY * damping) * dt;
            x = clamp(x + velocityX * dt, -range, range);
            y = clamp(y + velocityY * dt, -range, range);
        }
        lastFrameAt = now;
        if (!dragging && now >= holdUntil
                && Math.abs(x) < SETTLED_DISTANCE && Math.abs(y) < SETTLED_DISTANCE
                && Math.abs(velocityX) < SETTLED_SPEED && Math.abs(velocityY) < SETTLED_SPEED) {
            x = 0f;
            y = 0f;
            velocityX = 0f;
            velocityY = 0f;
            targetX = 0f;
            targetY = 0f;
        }
    }

    private float resisted(float displacement) {
        if (range <= 0f) {
            return 0f;
        }
        float amount = (float) (range * Math.tanh(Math.abs(displacement) / range));
        return displacement < 0f ? -amount : amount;
    }

    private static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    static final class Frame {
        final float x;
        final float y;
        final boolean running;

        Frame(float x, float y, boolean running) {
            this.x = x;
            this.y = y;
            this.running = running;
        }
    }
}
