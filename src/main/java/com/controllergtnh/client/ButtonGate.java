package com.controllergtnh.client;

/**
 * Turns many controller frames per game tick into key presses the game can actually see.
 *
 * <p>
 * The reason this is not just {@code setKeyBindState(code, held)} is the rate mismatch: a
 * Triton link delivers roughly <b>265 frames per second</b> while the client ticks at 20. A
 * tap can therefore open and close inside a single tick, and if we mirrored the level
 * straight onto the key the game would never observe it pressed. So a press is held for at
 * least one full tick before it is allowed to release, and the rising edge is reported
 * separately because {@link net.minecraft.client.settings.KeyBinding#onTick(int)} is what
 * makes a "press" behave like a press rather than a level.
 *
 * <p>
 * Pure Java: no Minecraft classes, which is what makes the timing rules testable without
 * launching a game.
 */
public final class ButtonGate {

    public interface Sink {

        void setPressed(int slot, boolean pressed, boolean risingEdge);
    }

    /** Any press seen since the last flush. A level would lose a tap that ends in one tick. */
    private final boolean[] sticky;
    private final boolean[] applied;
    /** Tick at which a pending release becomes allowed; -1 when nothing is pending. */
    private final long[] releaseAtTick;
    /**
     * Slots whose held press belongs to something that has gone away, and so may not act until the
     * button is let go and pressed again. See {@link #suppressUntilReleased(int)}.
     */
    private final boolean[] suppressed;
    private long tick;

    public ButtonGate(int slots) {
        sticky = new boolean[slots];
        applied = new boolean[slots];
        releaseAtTick = new long[slots];
        suppressed = new boolean[slots];
        for (int i = 0; i < slots; i++) {
            releaseAtTick[i] = -1L;
        }
    }

    /**
     * Record one controller frame. Only the rising edge is carried: a press anywhere in the
     * window makes the action pressed for this tick, and the absence of presses in the next
     * window is what releases it. Sampling a level here would silently drop any tap that
     * opens and closes between two ticks.
     */
    public void sample(int slot, boolean on) {
        if (!on) {
            // The button came up, so whatever press was suppressed has been spent.
            suppressed[slot] = false;
            return;
        }
        if (!suppressed[slot]) {
            sticky[slot] = true;
        }
    }

    /**
     * Ignore this slot until the button is released, for a press that belongs to a context that is
     * over by the time it would be acted on.
     *
     * <p>
     * The case it exists for: A confirms a menu button, that runs
     * {@code displayGuiScreen(null)}, and the very next tick is the world with A still held -- so
     * the same physical press both confirms Back to Game and jumps. Call this on the tick the
     * screen is still open, and the press is spent there rather than in the world.
     *
     * <p>
     * Anything already sampled for this slot is dropped as well, because that is the press being
     * spent: the screen's click path has already acted on it, and leaving it queued would fire it
     * on the next flush anyway.
     */
    public void suppressUntilReleased(int slot) {
        suppressed[slot] = true;
        sticky[slot] = false;
    }

    /** Clear every input, e.g. when the controller vanishes mid-session. */
    public void clearAll() {
        for (int i = 0; i < sticky.length; i++) {
            sticky[i] = false;
            suppressed[i] = false;
        }
    }

    /**
     * Called once per client tick, after all frames for that tick have been sampled.
     */
    public void flush(Sink sink) {
        tick++;
        for (int i = 0; i < sticky.length; i++) {
            boolean want = sticky[i];
            sticky[i] = false;
            if (want && !applied[i]) {
                applied[i] = true;
                releaseAtTick[i] = -1L;
                sink.setPressed(i, true, true);
            } else if (!want && applied[i]) {
                if (releaseAtTick[i] < 0) {
                    // Hold the key for one more tick than it was asked for, so the game is
                    // certain to observe a tick in which it was down.
                    releaseAtTick[i] = tick;
                } else if (tick > releaseAtTick[i]) {
                    applied[i] = false;
                    releaseAtTick[i] = -1L;
                    sink.setPressed(i, false, false);
                }
            }
        }
    }

    public boolean isApplied(int slot) {
        return applied[slot];
    }

    public long tick() {
        return tick;
    }
}
