package com.controllergtnh.client;

import com.controllergtnh.api.ControllerState;
import com.controllergtnh.api.DeviceBackend;
import com.controllergtnh.triton.TritonBackend;

/** Records controller input diagnostics for periodic logging. */
final class InputDiagnostics {

    private static final int DIAGNOSTIC_TICKS = 100;

    private int diagnosticCountdown;

    /**
     * Buttons seen since the last diagnostic line; a press between two samples is otherwise
     * invisible, and "the log shows nothing" would be mistaken for "the controller sent nothing".
     */
    private int buttonsSinceLastLog;

    /**
     * Rising edges per button bit since the last diagnostic line, plus the previous sample's bits
     * to detect them. A count answers "did my press arrive, and how many times", which a bitmask OR
     * could not: three presses and one held press look identical to it.
     */
    private final int[] buttonPresses = new int[32];

    private int previousButtons;

    void record(ControllerState s) {
        buttonsSinceLastLog |= s.buttons;
        int rising = s.buttons & ~previousButtons;
        for (int bit = 0; bit < 32; bit++) {
            if ((rising & (1 << bit)) != 0) {
                buttonPresses[bit]++;
            }
        }
        previousButtons = s.buttons;
    }

    /** Names for the diagnostic line, so press counts read without a bitmask table to hand. */
    private static String buttonName(int bit) {
        switch (1 << bit) {
            case 0x1:
                return "A";
            case 0x2:
                return "B";
            case 0x4:
                return "X";
            case 0x8:
                return "Y";
            case 0x10:
                return "QAM";
            case 0x20:
                return "R3";
            case 0x40:
                return "Start";
            case 0x80:
                return "R4";
            case 0x100:
                return "R5";
            case 0x200:
                return "R1";
            case 0x400:
                return "DpadDown";
            case 0x800:
                return "DpadRight";
            case 0x1000:
                return "DpadLeft";
            case 0x2000:
                return "DpadUp";
            case 0x4000:
                return "Select";
            case 0x8000:
                return "L3";
            case 0x10000:
                return "Steam";
            case 0x20000:
                return "L4";
            case 0x40000:
                return "L5";
            case 0x80000:
                return "L1";
            case 0x100000:
                return "StickRTouch";
            case 0x200000:
                return "PadTouch";
            case 0x400000:
                return "PadClick";
            case 0x800000:
                return "R2click";
            case 0x1000000:
                return "StickLTouch";
            case 0x2000000:
                return "PadLTouch";
            case 0x4000000:
                return "PadLClick";
            case 0x8000000:
                return "L2click";
            case 0x10000000:
                return "GripR";
            case 0x20000000:
                return "GripL";
            default:
                return "bit" + bit;
        }
    }

    private static String round(float v) {
        return String.format(java.util.Locale.ROOT, "%.3f", v);
    }

    void maybeLogDiagnostics(ControllerState s, DeviceBackend backend, boolean logDiagnostics) {
        if (!logDiagnostics) {
            return;
        }
        if (--diagnosticCountdown > 0) {
            return;
        }
        diagnosticCountdown = DIAGNOSTIC_TICKS;
        StringBuilder presses = new StringBuilder();
        for (int bit = 0; bit < 32; bit++) {
            if (buttonPresses[bit] > 0) {
                presses.append(' ')
                    .append(buttonName(bit))
                    .append('=')
                    .append(buttonPresses[bit]);
                buttonPresses[bit] = 0;
            }
        }
        com.controllergtnh.proxy.CommonProxy.log.info(
            "input: presses=[" + presses
                + " ] held=0x"
                + Integer.toHexString(buttonsSinceLastLog)
                + " stickL=("
                + round(s.stickLeftX)
                + ","
                + round(s.stickLeftY)
                + ")"
                + " stickR=("
                + round(s.stickRightX)
                + ","
                + round(s.stickRightY)
                + ")"
                + " trg=("
                + round(s.triggerLeft)
                + ","
                + round(s.triggerRight)
                + ")"
                + " padR=("
                + round(s.padRightX)
                + ","
                + round(s.padRightY)
                + ","
                + round(s.padRightPressure)
                + ")");
        buttonsSinceLastLog = 0;
        if (backend instanceof TritonBackend) {
            TritonBackend t = (TritonBackend) backend;
            com.controllergtnh.proxy.CommonProxy.log.info(
                "triton: " + t.stream()
                    .diagnostics() + " battery=" + t.batteryLevel() + "% imu=" + t.isImuEnabled());
        } else {
            com.controllergtnh.proxy.CommonProxy.log.info("backend: " + backend.name());
        }
    }
}
