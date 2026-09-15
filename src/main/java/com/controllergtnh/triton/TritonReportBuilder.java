package com.controllergtnh.triton;

import static com.controllergtnh.triton.TritonIds.*;

/** Builds Triton feature and haptic output reports. */
public final class TritonReportBuilder {

    private TritonReportBuilder() {}

    /* ------------------------------------------------------------- builders */

    /**
     * A single setting write, absolute offsets inside the 64 byte buffer:
     *
     * <pre>
     *   [0]      report id (0x01)
     *   [1]      header.type   = 0x87 ID_SET_SETTINGS_VALUES
     *   [2]      header.length = 3      (one packed ControllerSetting)
     *   [3]      settingNum
     *   [4..5]   settingValue  u16 LE
     * </pre>
     */
    public static byte[] setSetting(int settingNum, int value) {
        byte[] buf = new byte[FEATURE_REPORT_BYTES];
        buf[0] = (byte) FEATURE_REPORT_ID;
        buf[1] = (byte) MSG_SET_SETTINGS_VALUES;
        buf[2] = 3;
        buf[3] = (byte) settingNum;
        buf[4] = (byte) (value & 0xFF);
        buf[5] = (byte) ((value >> 8) & 0xFF);
        return buf;
    }

    public static byte[] lizardMode(boolean on) {
        return setSetting(SETTING_LIZARD_MODE, on ? LIZARD_MODE_ON : LIZARD_MODE_OFF);
    }

    public static byte[] disableLizardMode() {
        return lizardMode(false);
    }

    public static byte[] enableImu() {
        return setSetting(SETTING_IMU_MODE, GYRO_MODE_RAW);
    }

    public static byte[] disableImu() {
        return setSetting(SETTING_IMU_MODE, GYRO_MODE_OFF);
    }

    /**
     * Haptic rumble output report: id 0x80 then
     * {@code {type u8 = 0, intensity u16 = 0, left{speed u16, gain i8}, right{speed u16, gain i8}}}.
     *
     * <p>
     * Both channels were confirmed to move real actuators by measuring the controller's
     * own accelerometer while driving them one at a time (docs/findings-E2.md S12): low
     * frequency produced roughly 1.7x the vibration amplitude of high frequency, and the
     * silent baseline was an order of magnitude below either.
     */
    public static byte[] rumble(int lowFrequencySpeed, int highFrequencySpeed) {
        byte[] buf = new byte[RUMBLE_REPORT_BYTES];
        buf[0] = (byte) OUT_HAPTIC_RUMBLE;
        buf[1] = 0;
        buf[2] = 0;
        buf[3] = 0;
        buf[4] = (byte) (lowFrequencySpeed & 0xFF);
        buf[5] = (byte) ((lowFrequencySpeed >> 8) & 0xFF);
        buf[6] = 0;
        buf[7] = (byte) (highFrequencySpeed & 0xFF);
        buf[8] = (byte) ((highFrequencySpeed >> 8) & 0xFF);
        buf[9] = 0;
        return buf;
    }
}
