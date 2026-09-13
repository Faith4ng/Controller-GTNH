package com.controllergtnh.client;

import com.controllergtnh.api.ControllerState;
import com.controllergtnh.api.DeviceBackend;
import com.controllergtnh.triton.TritonProtocol;

/**
 * A synthetic signal generator that speaks {@link DeviceBackend}, for proving the Minecraft-side
 * path without a controller, a driver, or a USB port.
 *
 * <p>
 * One run lasts {@value #RUN_TICKS} ticks and moves forward, stops, strafes, sweeps the trackpad and
 * taps A every couple of seconds; a player walking, jumping and turning means the wiring is intact
 * from report to key binding.
 *
 * <p>
 * It runs <b>once</b> and then holds still. A loop keeps operating the game long after there is
 * anything left to look at, and its A taps arrive through the GUI navigator as clicks wherever the
 * pointer happens to be -- a ghost clicking buttons on the player's behalf, including the one that
 * would turn this off. {@code ControllerInputHandler} decides when a run starts and suspends it
 * whenever a screen is open.
 *
 * <p>
 * Selected by {@code debug.fakeBackend=true} and nothing else.
 */
public final class DevSignalBackend implements DeviceBackend {

    /** One run: about twelve seconds at twenty ticks a second. */
    private static final int RUN_TICKS = 240;

    /** A tap every two seconds, far enough apart to see each one land. */
    private static final int TAP_INTERVAL_TICKS = 40;

    private boolean open;
    private boolean running;
    private int frame;
    private ControllerState state = ControllerState.EMPTY;

    /** Start one run. Before this is called, and after the run ends, the output stays still. */
    public void restart() {
        frame = 0;
        running = open;
    }

    /** Go quiet now and let everything go. Not resumable by itself; call {@link #restart()} again. */
    public void stop() {
        running = false;
        state = ControllerState.EMPTY;
    }

    public boolean isRunning() {
        return running;
    }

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
        stop();
    }

    @Override
    public void poll() {
        if (!open || !running) {
            return;
        }
        frame++;
        if (frame > RUN_TICKS) {
            // Releasing matters: a key held on the last frame would stay held, and a stick left off
            // centre would keep the player walking long after the script was meant to be done.
            stop();
            return;
        }
        // Forward for the first third, then a strafe, so each action is separable by eye.
        float stickY = frame < 80 ? -0.9f : 0.0f;
        float stickX = frame < 160 ? 0.0f : 0.9f;
        // Pad sweep: one left-to-right travel per run, finger down the whole time.
        float padX = frame / (float) RUN_TICKS;
        int buttons = TritonProtocol.BTN_TOUCH_RIGHT_PAD;
        if (frame % TAP_INTERVAL_TICKS == 0) {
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
