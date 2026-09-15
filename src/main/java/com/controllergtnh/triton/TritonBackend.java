package com.controllergtnh.triton;

import com.controllergtnh.api.ControllerState;
import com.controllergtnh.api.DeviceBackend;
import com.controllergtnh.api.HidLink;

/**
 * The Triton backend: raw vendor HID, no Steam in the loop.
 *
 * <p>
 * Everything game-facing comes through {@link DeviceBackend}; this class owns protocol
 * sequencing and firmware timing, and knows nothing about Minecraft.
 *
 * <p>
 * Two clocks drive it, both injected so tests never sleep:
 * <ul>
 * <li><b>Lizard Mode guard.</b> Firmware re-enables the boot-mouse emulation about 8 s
 * after the last refresh, which turns the controller into a mouse and stops the state
 * reports dead. We re-send every {@link TritonProtocol#LIZARD_REFRESH_MS} like SDL does
 * rather than cutting it close to the watchdog.</li>
 * <li><b>Haptics.</b> A rumble report decays unless re-sent every
 * {@link TritonProtocol#RUMBLE_RESEND_MS}, so going silent has to be an explicit
 * all-zero send, not "stop sending".</li>
 * </ul>
 */
public final class TritonBackend implements DeviceBackend {

    static final int MAX_FRAMES_PER_POLL = TritonPoller.MAX_FRAMES_PER_POLL;

    public interface Clock {

        long nowMs();
    }

    public static final Clock SYSTEM_CLOCK = new Clock() {

        @Override
        public long nowMs() {
            return System.currentTimeMillis();
        }
    };

    private final TritonConnection connection;
    private final TritonPoller poller;
    private final HapticScheduler haptics;

    public TritonBackend(HidLink link, HidLink.Target target, Clock clock) {
        connection = new TritonConnection(link, target, clock);
        poller = new TritonPoller(link, connection);
        haptics = new HapticScheduler(link, clock, connection);
    }

    @Override
    public String name() {
        return connection.name();
    }

    @Override
    public boolean open() {
        return connection.open();
    }

    static boolean featureAccepted(int rc) {
        return TritonConnection.featureAccepted(rc);
    }

    @Override
    public void close() {
        connection.close();
    }

    @Override
    public void poll() {
        poller.poll();
    }

    @Override
    public boolean isPresent() {
        return connection.isPresent();
    }

    @Override
    public ControllerState state() {
        return poller.state();
    }

    @Override
    public void setHaptics(float lowFrequency, float highFrequency) {
        haptics.setHaptics(lowFrequency, highFrequency);
    }

    @Override
    public boolean refreshGuard() {
        return connection.refreshGuard();
    }

    /* ------------------------------------------------------------ diagnostics */

    public ReportStream stream() {
        return poller.stream();
    }

    /** Why the last {@link #open()} returned false, for slot probing and for the log. */
    public String lastOpenFailure() {
        return connection.lastOpenFailure();
    }

    public boolean isImuEnabled() {
        return connection.isImuEnabled();
    }

    public int batteryLevel() {
        return poller.batteryLevel();
    }

    public int batteryChargeState() {
        return poller.batteryChargeState();
    }

    /** Last rumble amplitudes actually put on the wire, for tests and for the debug HUD. */
    public int lastLowSent() {
        return haptics.lastLowSent();
    }

    public int lastHighSent() {
        return haptics.lastHighSent();
    }
}
