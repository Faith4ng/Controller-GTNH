package com.controllergtnh.client;

import com.controllergtnh.api.ControllerState;
import com.controllergtnh.api.DeviceBackend;
import com.controllergtnh.triton.TritonProtocol;

/**
 * A synthetic signal generator that speaks {@link DeviceBackend}, for proving the
 * Minecraft-side path without a controller, a driver, or a USB port.
 *
 * <p>
 * It sweeps the right trackpad like a thumb would and taps A every 40 frames, so a
 * player walking in a slow circle and jumping on beat means the wiring is intact from report
 * to key binding. Selected by {@code debug.fakeBackend=true} and nothing else.
 */
public final class DevSignalBackend implements DeviceBackend {

    private static final int PERIOD = 240;

    private boolean open;
    private int frame;
    private ControllerState state = ControllerState.EMPTY;

    @Override
    public String name() {
        return "dev-signal";
    }

    @Override
    public boolean open() {
        open = true;
        return true;
    }

    @Override
    public void close() {
        open = false;
    }

    @Override
    public void poll() {
        if (!open) {
            return;
        }
        frame++;
        int f = frame % PERIOD;
        // Forward for the first third, then a strafe, then rest, so each action is separable.
        float stickY = f < 80 ? -0.9f : (f < 120 ? 0.0f : 0.0f);
        float stickX = f < 160 ? 0.0f : 0.9f;
        // Pad sweep: a full left-to-right travel every period, finger down the whole time.
        float padX = f / (float) PERIOD;
        int buttons = TritonProtocol.BTN_TOUCH_RIGHT_PAD;
        if (f % 40 == 0) {
            buttons |= TritonProtocol.BTN_A;
        }
        state = new ControllerState.Builder().seq(frame & 0xFF)
            .timestampUs(frame * 3774L)
            .buttons(buttons)
            .triggers(0f, 0f)
            .sticks(stickX, stickY, 0f, 0f)
            .padLeft(0.5f, 0.5f, 0f)
            .padRight(padX, 0.5f, 0.4f)
            .imu(0f, 0f, 0f, 0f, 0f, 1f)
            .build();
    }

    @Override
    public boolean isPresent() {
        return open;
    }

    @Override
    public ControllerState state() {
        return state;
    }

    @Override
    public void setHaptics(float lowFrequency, float highFrequency) {
        // no hardware to feel it
    }

    @Override
    public boolean refreshGuard() {
        return true;
    }
}
