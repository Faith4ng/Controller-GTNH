package com.controllergtnh.triton;

import com.controllergtnh.api.ControllerState;

/** Triton report data model and compatibility facade. */
public final class TritonProtocol {

    private TritonProtocol() {}

    public static final int VID = TritonIds.VID;
    public static final int PID_WIRED = TritonIds.PID_WIRED;
    public static final int PID_BLE = TritonIds.PID_BLE;
    public static final int PID_PUCK = TritonIds.PID_PUCK;
    public static final int PID_BOOTLOADER = TritonIds.PID_BOOTLOADER;

    public static final int RPT_BOOT_MOUSE = TritonIds.RPT_BOOT_MOUSE;
    public static final int RPT_BOOT_KEYBOARD = TritonIds.RPT_BOOT_KEYBOARD;
    public static final int RPT_STATE = TritonIds.RPT_STATE;
    public static final int RPT_BATTERY = TritonIds.RPT_BATTERY;
    public static final int RPT_STATE_BLE = TritonIds.RPT_STATE_BLE;
    public static final int RPT_WIRELESS_STATUS_X = TritonIds.RPT_WIRELESS_STATUS_X;
    public static final int RPT_STATE_TIMESTAMP = TritonIds.RPT_STATE_TIMESTAMP;
    public static final int RPT_WIRELESS_STATUS = TritonIds.RPT_WIRELESS_STATUS;
    public static final int RPT_UNNAMED_7B = TritonIds.RPT_UNNAMED_7B;
    public static final int RPT_UNNAMED_44 = TritonIds.RPT_UNNAMED_44;

    public static final int OUT_HAPTIC_RUMBLE = TritonIds.OUT_HAPTIC_RUMBLE;
    public static final int FEATURE_REPORT_ID = TritonIds.FEATURE_REPORT_ID;
    public static final int FEATURE_REPORT_BYTES = TritonIds.FEATURE_REPORT_BYTES;
    public static final int RUMBLE_REPORT_BYTES = TritonIds.RUMBLE_REPORT_BYTES;
    public static final int MSG_SET_SETTINGS_VALUES = TritonIds.MSG_SET_SETTINGS_VALUES;

    public static final int SETTING_LIZARD_MODE = TritonIds.SETTING_LIZARD_MODE;
    public static final int SETTING_IMU_MODE = TritonIds.SETTING_IMU_MODE;
    public static final int LIZARD_MODE_OFF = TritonIds.LIZARD_MODE_OFF;
    public static final int LIZARD_MODE_ON = TritonIds.LIZARD_MODE_ON;
    public static final int GYRO_MODE_OFF = TritonIds.GYRO_MODE_OFF;
    public static final int GYRO_MODE_SEND_RAW_ACCEL = TritonIds.GYRO_MODE_SEND_RAW_ACCEL;
    public static final int GYRO_MODE_SEND_RAW_GYRO = TritonIds.GYRO_MODE_SEND_RAW_GYRO;
    public static final int GYRO_MODE_RAW = TritonIds.GYRO_MODE_RAW;
    public static final long LIZARD_WATCHDOG_MS = TritonIds.LIZARD_WATCHDOG_MS;
    public static final long LIZARD_REFRESH_MS = TritonIds.LIZARD_REFRESH_MS;
    public static final long RUMBLE_RESEND_MS = TritonIds.RUMBLE_RESEND_MS;

    public static final int BTN_A = TritonIds.BTN_A;
    public static final int BTN_B = TritonIds.BTN_B;
    public static final int BTN_X = TritonIds.BTN_X;
    public static final int BTN_Y = TritonIds.BTN_Y;
    public static final int BTN_QAM = TritonIds.BTN_QAM;
    public static final int BTN_STICK_RIGHT_PRESS = TritonIds.BTN_STICK_RIGHT_PRESS;
    public static final int BTN_VIEW = TritonIds.BTN_VIEW;
    public static final int BTN_PADDLE_R4 = TritonIds.BTN_PADDLE_R4;
    public static final int BTN_PADDLE_R5 = TritonIds.BTN_PADDLE_R5;
    public static final int BTN_R1 = TritonIds.BTN_R1;
    public static final int BTN_DPAD_DOWN = TritonIds.BTN_DPAD_DOWN;
    public static final int BTN_DPAD_RIGHT = TritonIds.BTN_DPAD_RIGHT;
    public static final int BTN_DPAD_LEFT = TritonIds.BTN_DPAD_LEFT;
    public static final int BTN_DPAD_UP = TritonIds.BTN_DPAD_UP;
    public static final int BTN_MENU = TritonIds.BTN_MENU;
    public static final int BTN_STICK_LEFT_PRESS = TritonIds.BTN_STICK_LEFT_PRESS;
    public static final int BTN_STEAM = TritonIds.BTN_STEAM;
    public static final int BTN_PADDLE_L4 = TritonIds.BTN_PADDLE_L4;
    public static final int BTN_PADDLE_L5 = TritonIds.BTN_PADDLE_L5;
    public static final int BTN_L1 = TritonIds.BTN_L1;
    public static final int BTN_TOUCH_RIGHT_STICK = TritonIds.BTN_TOUCH_RIGHT_STICK;
    public static final int BTN_TOUCH_RIGHT_PAD = TritonIds.BTN_TOUCH_RIGHT_PAD;
    public static final int BTN_CLICK_RIGHT_PAD = TritonIds.BTN_CLICK_RIGHT_PAD;
    public static final int BTN_CLICK_RIGHT_TRIG = TritonIds.BTN_CLICK_RIGHT_TRIG;
    public static final int BTN_TOUCH_LEFT_STICK = TritonIds.BTN_TOUCH_LEFT_STICK;
    public static final int BTN_TOUCH_LEFT_PAD = TritonIds.BTN_TOUCH_LEFT_PAD;
    public static final int BTN_CLICK_LEFT_PAD = TritonIds.BTN_CLICK_LEFT_PAD;
    public static final int BTN_CLICK_LEFT_TRIG = TritonIds.BTN_CLICK_LEFT_TRIG;
    public static final int BTN_GRIP_RIGHT_TOUCH = TritonIds.BTN_GRIP_RIGHT_TOUCH;
    public static final int BTN_RIGHT_SMALL = TritonIds.BTN_RIGHT_SMALL;
    public static final int BTN_LEFT_SMALL = TritonIds.BTN_LEFT_SMALL;
    public static final int BTN_GRIP_LEFT_TOUCH = TritonIds.BTN_GRIP_LEFT_TOUCH;

    public static final int PAYLOAD_LEN_STATE = TritonIds.PAYLOAD_LEN_STATE;
    public static final int PAYLOAD_LEN_STATE_TS = TritonIds.PAYLOAD_LEN_STATE_TS;
    public static final int PAYLOAD_LEN_STATE_FULL = TritonIds.PAYLOAD_LEN_STATE_FULL;
    public static final int REPORT_LEN_STATE = TritonIds.REPORT_LEN_STATE;

    public static byte[] setSetting(int settingNum, int value) {
        return TritonReportBuilder.setSetting(settingNum, value);
    }

    public static byte[] lizardMode(boolean on) {
        return TritonReportBuilder.lizardMode(on);
    }

    public static byte[] disableLizardMode() {
        return TritonReportBuilder.disableLizardMode();
    }

    public static byte[] enableImu() {
        return TritonReportBuilder.enableImu();
    }

    public static byte[] disableImu() {
        return TritonReportBuilder.disableImu();
    }

    public static byte[] rumble(int lowFrequencySpeed, int highFrequencySpeed) {
        return TritonReportBuilder.rumble(lowFrequencySpeed, highFrequencySpeed);
    }

    public enum Kind {
        STATE,
        STATE_TIMESTAMP,
        BATTERY,
        WIRELESS,
        /** Recognised as a report but not decoded: too short, or an id we cannot name. */
        UNDECODABLE
    }

    /** One decoded report. Fields not present in this report's variant stay at zero. */
    public static final class Frame {

        public final int reportId;
        public final Kind kind;
        public final int payloadLength;

        public int seq = -1;
        public long timestampUs = -1;
        public int buttons;
        public short triggerLeftRaw;
        public short triggerRightRaw;
        public short stickLeftXRaw;
        public short stickLeftYRaw;
        public short stickRightXRaw;
        public short stickRightYRaw;
        public short padLeftXRaw;
        public short padLeftYRaw;
        public int padLeftPressureRaw;
        public short padRightXRaw;
        public short padRightYRaw;
        public int padRightPressureRaw;
        public boolean hasImu;
        public short accelXRaw;
        public short accelYRaw;
        public short accelZRaw;
        public short gyroXRaw;
        public short gyroYRaw;
        public short gyroZRaw;
        public boolean hasQuat;
        public short quatWRaw;
        public short quatXRaw;
        public short quatYRaw;
        public short quatZRaw;

        /** Battery report fields. */
        public int batteryChargeState = -1;
        public int batteryLevel = -1;

        Frame(int reportId, Kind kind, int payloadLength) {
            this.reportId = reportId;
            this.kind = kind;
            this.payloadLength = payloadLength;
        }

        public boolean isState() {
            return kind == Kind.STATE || kind == Kind.STATE_TIMESTAMP;
        }

        /** True for the ids we deliberately do not decode (0x44, 0x7B, boot mouse/keyboard). */
        public boolean isUndecodable() {
            return kind == Kind.UNDECODABLE;
        }

        /**
         * Convert to the game-facing snapshot. The state report carries every field
         * ControllerState needs, so one frame is one complete snapshot.
         */
        public ControllerState toState() {
            return new ControllerState.Builder().seq(seq)
                .timestampUs(timestampUs)
                .buttons(buttons)
                .triggers(trigger(triggerLeftRaw), trigger(triggerRightRaw))
                .sticks(stick(stickLeftXRaw), stickY(stickLeftYRaw), stick(stickRightXRaw), stickY(stickRightYRaw))
                .padLeft(padX(padLeftXRaw), padY(padLeftYRaw), pressure(padLeftPressureRaw))
                .padRight(padX(padRightXRaw), padY(padRightYRaw), pressure(padRightPressureRaw))
                .imu(
                    gyroDps(gyroXRaw),
                    gyroDps(gyroYRaw),
                    gyroDps(gyroZRaw),
                    accelG(accelXRaw),
                    accelG(accelYRaw),
                    accelG(accelZRaw))
                .build();
        }
    }

    public static Frame parse(byte[] buf, int len) {
        return TritonDecoder.parse(buf, len);
    }

    public static boolean isDecodableReport(int id) {
        return TritonDecoder.isDecodableReport(id);
    }

    public static float padX(short raw) {
        return TritonScaling.padX(raw);
    }

    public static float padY(short raw) {
        return TritonScaling.padY(raw);
    }

    public static float pressure(int raw) {
        return TritonScaling.pressure(raw);
    }

    public static float stick(short raw) {
        return TritonScaling.stick(raw);
    }

    public static float stickY(short raw) {
        return TritonScaling.stickY(raw);
    }

    public static float trigger(short raw) {
        return TritonScaling.trigger(raw);
    }

    public static float gyroDps(short raw) {
        return TritonScaling.gyroDps(raw);
    }

    public static float accelG(short raw) {
        return TritonScaling.accelG(raw);
    }

    public static float quatUnit(short raw) {
        return TritonScaling.quatUnit(raw);
    }

    public static int scaleHaptic(float amplitude) {
        return TritonScaling.scaleHaptic(amplitude);
    }
}
