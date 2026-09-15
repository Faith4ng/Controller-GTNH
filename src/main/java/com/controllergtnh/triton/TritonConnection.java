package com.controllergtnh.triton;

import com.controllergtnh.api.HidLink;

final class TritonConnection {

    private final HidLink link;
    private final HidLink.Target target;
    private final TritonBackend.Clock clock;

    boolean open;
    boolean stalled;
    private boolean imuEnabled;
    private long lastGuardMs = Long.MIN_VALUE;
    private String lastOpenFailure;

    TritonConnection(HidLink link, HidLink.Target target, TritonBackend.Clock clock) {
        this.link = link;
        this.target = target;
        this.clock = clock;
    }

    String name() {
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
    boolean open() {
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

    void close() {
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

    boolean isPresent() {
        return open && !stalled;
    }

    boolean refreshGuard() {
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

    String lastOpenFailure() {
        return lastOpenFailure;
    }

    boolean isImuEnabled() {
        return imuEnabled;
    }
}
