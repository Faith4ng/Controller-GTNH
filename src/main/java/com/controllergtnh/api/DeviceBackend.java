package com.controllergtnh.api;

/**
 * One controller backend: a thing that can be polled into a {@link ControllerState} and
 * that can accept haptics. Chosen at runtime, never at compile time (docs/DECISIONS.md D5).
 *
 * <p>Contract, all of it load-bearing for the logic layer's tests:
 * <ul>
 *   <li>{@link #poll()} is non-blocking and cheap; it drains whatever the link has
 *       already delivered and updates the internal snapshot. Called from the client tick.</li>
 *   <li>{@link #state()} never returns null; before the first frame it returns a snapshot
 *       whose {@link ControllerState#seq} is -1.</li>
 *   <li>{@link #isPresent()} must go false on unplug within roughly one poll interval, so
 *       the game can drop back to keyboard without the mod holding a dead handle.</li>
 *   <li>{@link #setHaptics(float, float)} takes 0..1 amplitudes; the backend decides how to
 *       map that onto its own actuator channels and must be safe to call every tick.</li>
 *   <li>Implementations must not touch Minecraft classes. That keeps this layer testable
 *       without a game launch and reusable across the 1.7.10 and lwjgl3ify baselines.</li>
 * </ul>
 */
public interface DeviceBackend {

    /** Stable identifier for logs and config: "triton", "xinput", "hid4java", "fake". */
    String name();

    /** Open the device. Returns false if it is absent or busy; never throws for expected conditions. */
    boolean open();

    void close();

    /** Drain the link and refresh the snapshot. */
    void poll();

    /** Whether a device is currently attached and readable. */
    boolean isPresent();

    /** Latest snapshot; never null. */
    ControllerState state();

    /** Low-frequency (rumble) and high-frequency (haptic) amplitudes, 0..1. */
    void setHaptics(float lowFrequency, float highFrequency);

    /**
     * Keep the device in its raw-report mode. Triton's firmware re-enables Lizard Mode
     * after ~8 s unless refreshed, so the game loop must call this regularly; backends
     * with no equivalent watchdog can implement it as a no-op.
     *
     * @return false if the refresh failed, which the caller should surface rather than
     *         retry silently -- a stuck lizard mode looks exactly like "mod not working".
     */
    boolean refreshGuard();
}
