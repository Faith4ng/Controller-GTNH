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
    private long tick;

    public ButtonGate(int slots) {
        sticky = new boolean[slots];
        applied = new boolean[slots];
        releaseAtTick = new long[slots];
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
        if (on) {
            sticky[slot] = true;
        }
    }

    /** Clear every input, e.g. when the controller vanishes mid-session. */
    public void clearAll() {
        for (int i = 0; i < sticky.length; i++) {
            sticky[i] = false;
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
