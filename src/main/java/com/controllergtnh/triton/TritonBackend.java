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

    /** How many reports one poll may consume. At ~265 Hz a 50 ms tick is ~14 frames. */
    static final int MAX_FRAMES_PER_POLL = 64;

    public interface Clock {

        long nowMs();
    }

    public static final Clock SYSTEM_CLOCK = new Clock() {

        @Override
        public long nowMs() {
            return System.currentTimeMillis();
        }
    };

    private final HidLink link;
    private final HidLink.Target target;
    private final Clock clock;
    private final ReportStream stream = new ReportStream();
    /** Reused across polls: the game thread must not allocate every tick. */
    private final byte[] readBuf = new byte[TritonProtocol.REPORT_LEN_STATE * 2];

    private boolean open;
    private boolean stalled;
    private boolean imuEnabled;
    private ControllerState state = ControllerState.EMPTY;
    private long lastGuardMs = Long.MIN_VALUE;
    private long lastHapticSendMs;
    private int lastLowSent = -1;
    private int lastHighSent = -1;
    private int pendingLow;
    private int pendingHigh;
    /** Buttons seen anywhere in the current poll, latched onto the snapshot at its end. */
    private int pollButtonOr;
    private int batteryLevel = -1;
    private int batteryChargeState = -1;
    private String lastOpenFailure;

    public TritonBackend(HidLink link, HidLink.Target target, Clock clock) {
        this.link = link;
        this.target = target;
        this.clock = clock;
    }

    @Override
    public String name() {
        return "triton/" + link.name();
    }

    /**
     * Open the collection and take it out of Lizard Mode.
     *
     * <p>
     * On a Puck, four of the five collections belong to empty slots: they open fine but
     * reject the feature report with Windows error 31. That is the signal to give up on this
     * slot and try the next, not a reason to log an error, so it is reported as a plain
     * false here.
     */
    @Override
    public boolean open() {
        if (open) {
            return true;
        }
        try {
            link.open(target);
            int rc = link.sendFeatureReport(TritonProtocol.disableLizardMode());
            if (!featureAccepted(rc)) {
                lastOpenFailure = "lizard-off rejected, rc=" + rc;
                close();
                return false;
            }
        } catch (Exception e) {
            lastOpenFailure = isEmptySlot(e.getMessage()) ? "empty slot (gle=31)" : e.getMessage();
            close();
            return false;
        }
        lastGuardMs = clock.nowMs();
        open = true;
        lastOpenFailure = null;
        try {
            imuEnabled = link.sendFeatureReport(TritonProtocol.enableImu()) == TritonProtocol.FEATURE_REPORT_BYTES;
        } catch (Exception e) {
            imuEnabled = false; // IMU is a bonus, never a reason to fail the open
        }
        return true;
    }

    /**
     * Whether a feature-report write counts as accepted.
     *
     * <p>
     * Deliberately not "rc == 64". Measured via HidP_GetCaps on the Puck:
     * FeatureReportByteLength=64 and Windows pads every feature report to that and returns
     * 64; a hidapi/hidraw implementation on Linux is free to report a different count for the
     * same write. Treating one platform's byte count as the success signal would make the
     * controller look absent on the other one. Negative means the driver refused, and the
     * exception path handles empty Puck slots (gle=31).
     */
    static boolean featureAccepted(int rc) {
        return rc >= 0;
    }

    private static boolean isEmptySlot(String message) {
        return message != null && (message.contains("gle=31") || message.contains("error 31"));
    }

    @Override
    public void close() {
        if (open) {
            try {
                link.sendOutputReport(TritonProtocol.rumble(0, 0));
            } catch (Exception ignored) {
                // device already gone
            }
            try {
                link.close();
            } catch (Exception ignored) {
                // ditto
            }
        }
        open = false;
    }

    @Override
    public void poll() {
        if (!open || stalled) {
            return;
        }
        byte[] buf = readBuf;
        pollButtonOr = 0;
        for (int i = 0; i < MAX_FRAMES_PER_POLL; i++) {
            int n;
            try {
                n = link.read(buf, 0);
            } catch (Exception e) {
                stalled = true;
                break; // fall through to the latch: frames already read this tick still count
            }
            if (n == 0) {
                break; // nothing pending; the next tick will pick them up
            }
            if (n < 0) {
                stalled = true;
                break;
            }
            stream.accept(buf, n, !link.reportIdStrippedByOs(), new ReportStream.Sink() {

                @Override
                public void onReport(TritonProtocol.Frame f) {
                    if (f.isState()) {
                        state = f.toState();
                        pollButtonOr |= f.buttons;
                    } else if (f.kind == TritonProtocol.Kind.BATTERY) {
                        batteryChargeState = f.batteryChargeState;
                        batteryLevel = f.batteryLevel;
                    }
                }
            });
        }
        if (pollButtonOr != 0) {
            // The link runs at ~265 Hz and the client ticks at 20, so a tap can open and
            // close entirely inside one poll. Latching "seen down during this poll" onto the
            // snapshot is what stops those taps from vanishing; the price is that a release
            // can be delayed by one tick, which is far less visible than a lost press.
            state = state.toBuilder()
                .buttons(state.buttons | pollButtonOr)
                .build();
        }
        // If we filled the budget there is probably more queued; that is fine, the next
        // tick catches up. Losing tail frames is deliberate: the game thread never drains
        // an unbounded queue.
    }

    @Override
    public boolean isPresent() {
        return open && !stalled;
    }

    @Override
    public ControllerState state() {
        return state;
    }

    @Override
    public void setHaptics(float lowFrequency, float highFrequency) {
        if (!open) {
            return;
        }
        pendingLow = TritonProtocol.scaleHaptic(lowFrequency);
        pendingHigh = TritonProtocol.scaleHaptic(highFrequency);
        long now = clock.nowMs();
        if (pendingLow == 0 && pendingHigh == 0) {
            // Idle: send one explicit stop only if something was actually running, since a
            // rumble report decays on its own and a stream of zero frames is just chatter.
            if (lastLowSent <= 0 && lastHighSent <= 0) {
                return;
            }
            sendHaptics(0, 0);
            lastHapticSendMs = now;
            return;
        }
        boolean changed = pendingLow != lastLowSent || pendingHigh != lastHighSent;
        boolean cadence = now - lastHapticSendMs >= TritonProtocol.RUMBLE_RESEND_MS;
        if (changed || cadence) {
            sendHaptics(pendingLow, pendingHigh);
            lastHapticSendMs = now;
        }
    }

    private void sendHaptics(int low, int high) {
        try {
            link.sendOutputReport(TritonProtocol.rumble(low, high));
            lastLowSent = low;
            lastHighSent = high;
        } catch (Exception e) {
            stalled = true;
        }
    }

    @Override
    public boolean refreshGuard() {
        if (!open) {
            return false;
        }
        long now = clock.nowMs();
        if (now - lastGuardMs < TritonProtocol.LIZARD_REFRESH_MS) {
            return true;
        }
        try {
            int rc = link.sendFeatureReport(TritonProtocol.disableLizardMode());
            if (!featureAccepted(rc)) {
                return false;
            }
            lastGuardMs = now;
            return true;
        } catch (Exception e) {
            stalled = true;
            return false;
        }
    }

    /* ------------------------------------------------------------ diagnostics */

    public ReportStream stream() {
        return stream;
    }

    /** Why the last {@link #open()} returned false, for slot probing and for the log. */
    public String lastOpenFailure() {
        return lastOpenFailure;
    }

    public boolean isImuEnabled() {
        return imuEnabled;
    }

    public int batteryLevel() {
        return batteryLevel;
    }

    public int batteryChargeState() {
        return batteryChargeState;
    }

    /** Last rumble amplitudes actually put on the wire, for tests and for the debug HUD. */
    public int lastLowSent() {
        return lastLowSent;
    }

    public int lastHighSent() {
        return lastHighSent;
    }
}
