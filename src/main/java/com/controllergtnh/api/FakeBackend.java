package com.controllergtnh.api;

import java.util.ArrayList;
import java.util.List;

/**
 * Scripted backend for the logic layer: every behaviour that must be tested without
 * launching Minecraft runs against this instead of hardware (docs/DECISIONS.md D7).
 *
 * <p>
 * Two levels of fake exist on purpose. This one speaks {@link ControllerState}
 * snapshots and is for game-side logic -- dead zones, GUI pointer projection, key
 * binding synthesis. Protocol-level code (report framing, Lizard Mode watchdog,
 * rumble encoding) is tested against a scripted {@link HidLink} replaying raw
 * 54-byte reports, which lives with the Triton code so it can assert on bytes.
 *
 * <p>
 * {@link #advance(int, int)} drives time, because the lizard-mode refresh depends
 * on elapsed time and a test that sleeps is a test that flakes.
 */
public final class FakeBackend implements DeviceBackend {

    private final List<ControllerState> script = new ArrayList<ControllerState>();
    private int index;
    private boolean present = true;
    private boolean open = true;
    private long nowMs;
    private ControllerState state = ControllerState.EMPTY;

    /** Last haptics requested, so a test can assert the game asked for them. */
    public float lastLowFrequency = -1f;
    public float lastHighFrequency = -1f;
    public int guardRefreshes;

    /** Queue one frame. */
    public FakeBackend enqueue(ControllerState frame) {
        script.add(frame);
        return this;
    }

    /** Queue a resting controller with the given button bitmap. */
    public FakeBackend enqueueButtons(int buttons) {
        return enqueue(
            ControllerState.EMPTY.toBuilder()
                .seq(script.size())
                .buttons(buttons)
                .build());
    }

    /** Move time forward by {@code ticks} 50 ms client ticks, delivering one frame per tick. */
    public FakeBackend advance(int ticks, int framesPerTick) {
        for (int t = 0; t < ticks; t++) {
            nowMs += 50L;
            for (int f = 0; f < Math.max(1, framesPerTick); f++) {
                poll();
            }
        }
        return this;
    }

    /** Stop delivering frames: models a link that goes quiet without a clean unplug. */
    public FakeBackend stall() {
        present = false;
        return this;
    }

    public long nowMs() {
        return nowMs;
    }

    @Override
    public String name() {
        return "fake";
    }

    @Override
    public boolean open() {
        return open;
    }

    @Override
    public void close() {
        open = false;
    }

    @Override
    public void poll() {
        if (!present || script.isEmpty()) return;
        index = (index + 1) % script.size();
        state = script.get(index);
    }

    @Override
    public boolean isPresent() {
        return present && open;
    }

    @Override
    public ControllerState state() {
        return state;
    }

    @Override
    public void setHaptics(float lowFrequency, float highFrequency) {
        this.lastLowFrequency = lowFrequency;
        this.lastHighFrequency = highFrequency;
    }

    @Override
    public boolean refreshGuard() {
        guardRefreshes++;
        return true;
    }
}
