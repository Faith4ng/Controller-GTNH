package com.controllergtnh.triton;

import com.controllergtnh.api.HidLink;

final class HapticScheduler {

    private final HidLink link;
    private final TritonBackend.Clock clock;
    private final TritonConnection connection;

    private long lastHapticSendMs;
    private int lastLowSent = -1;
    private int lastHighSent = -1;
    private int pendingLow;
    private int pendingHigh;

    HapticScheduler(HidLink link, TritonBackend.Clock clock, TritonConnection connection) {
        this.link = link;
        this.clock = clock;
        this.connection = connection;
    }

    void setHaptics(float lowFrequency, float highFrequency) {
        if (!connection.open) {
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
            connection.stalled = true;
        }
    }

    int lastLowSent() {
        return lastLowSent;
    }

    int lastHighSent() {
        return lastHighSent;
    }
}
