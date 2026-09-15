package com.controllergtnh.triton;

import com.controllergtnh.api.ControllerState;
import com.controllergtnh.api.HidLink;

final class TritonPoller {

    /** How many reports one poll may consume. At ~265 Hz a 50 ms tick is ~14 frames. */
    static final int MAX_FRAMES_PER_POLL = 64;

    private final HidLink link;
    private final TritonConnection connection;
    private final ReportStream stream = new ReportStream();
    /** Reused across polls: the game thread must not allocate every tick. */
    private final byte[] readBuf = new byte[TritonProtocol.REPORT_LEN_STATE * 2];

    private ControllerState state = ControllerState.EMPTY;
    /** Buttons seen anywhere in the current poll, latched onto the snapshot at its end. */
    private int pollButtonOr;
    private int batteryLevel = -1;
    private int batteryChargeState = -1;

    TritonPoller(HidLink link, TritonConnection connection) {
        this.link = link;
        this.connection = connection;
    }

    void poll() {
        if (!connection.open || connection.stalled) {
            return;
        }
        byte[] buf = readBuf;
        pollButtonOr = 0;
        for (int i = 0; i < MAX_FRAMES_PER_POLL; i++) {
            int n;
            try {
                n = link.read(buf, 0);
            } catch (Exception e) {
                connection.stalled = true;
                break; // fall through to the latch: frames already read this tick still count
            }
            if (n == 0) {
                break; // nothing pending; the next tick will pick them up
            }
            if (n < 0) {
                connection.stalled = true;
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

    ControllerState state() {
        return state;
    }

    ReportStream stream() {
        return stream;
    }

    int batteryLevel() {
        return batteryLevel;
    }

    int batteryChargeState() {
        return batteryChargeState;
    }
}
