package com.controllergtnh.client.menu;

/** Turns "held pressed" into "held pressed long enough", with a progress value for the ring. */
final class HoldToExit {

    private final long holdMillis;
    private long startedAtMillis = -1L;
    private boolean completed;

    HoldToExit(long holdMillis) {
        if (holdMillis <= 0L) {
            throw new IllegalArgumentException("holdMillis must be positive");
        }
        this.holdMillis = holdMillis;
    }

    boolean update(boolean pressed, long nowMillis) {
        if (!pressed) {
            startedAtMillis = -1L;
            completed = false;
            return false;
        }
        if (startedAtMillis < 0L) {
            startedAtMillis = nowMillis;
        }
        if (completed) {
            return false;
        }
        if (elapsed(nowMillis) >= holdMillis) {
            completed = true;
            return true;
        }
        return false;
    }

    float progress(long nowMillis) {
        if (startedAtMillis < 0L) {
            return 0f;
        }
        long elapsed = elapsed(nowMillis);
        if (elapsed <= 0L) {
            return 0f;
        }
        if (elapsed >= holdMillis) {
            return 1f;
        }
        return (float) elapsed / (float) holdMillis;
    }

    private long elapsed(long nowMillis) {
        long elapsed = nowMillis - startedAtMillis;
        return elapsed < 0L ? 0L : elapsed;
    }
}
