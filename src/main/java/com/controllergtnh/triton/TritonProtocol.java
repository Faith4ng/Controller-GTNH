package com.controllergtnh.triton;

import com.controllergtnh.api.ControllerState;

/**
 * Triton (Valve Steam Controller 2026) raw HID protocol, pure Java 8.
 *
 * <p>
 * Transcribed from {@code experiments/triton-probe}, which was itself transcribed from
 * SDL3's {@code src/joystick/hidapi/steam/controller_structs.h} and
 * {@code SDL_hidapi_steam_triton.c}, and then <b>confirmed field by field against a live
 * Puck link on Windows</b> (docs/findings-E2.md). Where upstream and hardware disagreed,
 * the hardware won: the wire format is the 54-byte {@code TritonMTUFull_t} including the
 * fused quaternion, which SDL itself parses past -- it gates on {@code NoQuat} and drops
 * the last 8 bytes.
 *
 * <p>
 * Two rules in this class are load-bearing and were each earned from a measured bug:
 * <ul>
 * <li><b>Never classify a report by its length.</b> Windows pads every input report to
 * {@code InputReportByteLength} (54 here), Linux hidraw returns the true length, so
 * the same 0x7B report is 54 bytes on one OS and 13 on another.</li>
 * <li><b>Never invent a report id.</b> An unrecognised leading byte means an unrecognised
 * report, full stop. The probe used to re-tag such buffers with the previous id and
 * shifted them right, which fabricated frames whose seq was pinned to 123 (0x7B) and
 * whose gyro read over a thousand deg/s. See docs/findings-E2.md S3.2.</li>
 * </ul>
 */
public final class TritonProtocol {

    private TritonProtocol() {}

    /* ------------------------------------------------------------------ USB */

    public static final int VID = 0x28DE;
    public static final int PID_WIRED = 0x1302;
    public static final int PID_BLE = 0x1303;
    /** "Proteus" dongle: exposes up to four controller slots plus a status interface. */
    public static final int PID_PUCK = 0x1304;
    public static final int PID_BOOTLOADER = 0x1005;

    /* ------------------------------------------------------------ report ids */

    public static final int RPT_BOOT_MOUSE = 0x40;
    public static final int RPT_BOOT_KEYBOARD = 0x41;
    public static final int RPT_STATE = 0x42;
    public static final int RPT_BATTERY = 0x43;
    public static final int RPT_STATE_BLE = 0x45;
    public static final int RPT_WIRELESS_STATUS_X = 0x46;
    /** Timestamped state variant (upstream {@code ID_TRITON_CONTROLLER_STATE_TIMESTAMP}). */
    public static final int RPT_STATE_TIMESTAMP = 0x47;
    public static final int RPT_WIRELESS_STATUS = 0x79;

    /**
     * Observed on hardware but <b>not defined anywhere upstream</b>: not in SDL's
     * {@code ETritonReportIDTypes}, and its switch has no branch for it. Arrives as 54
     * padded bytes at roughly 2 Hz with a negative s16 in the -291..-354 range that looks
     * like RSSI in quarter-dBm units. Deliberately left undecoded -- we skip it.
     */
    public static final int RPT_UNNAMED_7B = 0x7B;
    /**
     * Also observed on hardware and unnamed. Roughly 16 Hz. Its non-zero prefix resembles
     * the link-status family. Skipped, like 7B.
     */
    public static final int RPT_UNNAMED_44 = 0x44;

    public static final int OUT_HAPTIC_RUMBLE = 0x80;

    /** Feature reports all travel under this one id (SDL: buffer[0] = 1). */
    public static final int FEATURE_REPORT_ID = 0x01;
    public static final int FEATURE_REPORT_BYTES = 64;
    public static final int RUMBLE_REPORT_BYTES = 10;

    /** {@code FeatureReportMessageIDs} value we use. */
    public static final int MSG_SET_SETTINGS_VALUES = 0x87;

    /* ------------------------------------------------------- controller settings */

    public static final int SETTING_LIZARD_MODE = 9;
    public static final int SETTING_IMU_MODE = 48;

    public static final int LIZARD_MODE_OFF = 0;
    public static final int LIZARD_MODE_ON = 1;

    public static final int GYRO_MODE_OFF = 0x0000;
    public static final int GYRO_MODE_SEND_RAW_ACCEL = 0x0008;
    public static final int GYRO_MODE_SEND_RAW_GYRO = 0x0010;
    public static final int GYRO_MODE_RAW = GYRO_MODE_SEND_RAW_ACCEL | GYRO_MODE_SEND_RAW_GYRO;

    /** Firmware watchdog re-enables Lizard Mode after this long without a refresh. */
    public static final long LIZARD_WATCHDOG_MS = 8000L;
    /** What SDL uses as its refresh period; we match it rather than trust the watchdog. */
    public static final long LIZARD_REFRESH_MS = 3000L;
    /** Haptics decay unless re-sent at this cadence (SDL: TRITON_RUMBLE_RESEND_INTERVAL). */
    public static final long RUMBLE_RESEND_MS = 40L;

    /* ------------------------------------------------------------ button bits */

    public static final int BTN_A = 0x00000001;
    public static final int BTN_B = 0x00000002;
    public static final int BTN_X = 0x00000004;
    public static final int BTN_Y = 0x00000008;
    public static final int BTN_QAM = 0x00000010;
    public static final int BTN_STICK_RIGHT_PRESS = 0x00000020;
    public static final int BTN_VIEW = 0x00000040;
    public static final int BTN_PADDLE_R4 = 0x00000080;
    public static final int BTN_PADDLE_R5 = 0x00000100;
    public static final int BTN_R1 = 0x00000200;
    public static final int BTN_DPAD_DOWN = 0x00000400;
    public static final int BTN_DPAD_RIGHT = 0x00000800;
    public static final int BTN_DPAD_LEFT = 0x00001000;
    public static final int BTN_DPAD_UP = 0x00002000;
    public static final int BTN_MENU = 0x00004000;
    public static final int BTN_STICK_LEFT_PRESS = 0x00008000;
    public static final int BTN_STEAM = 0x00010000;
    public static final int BTN_PADDLE_L4 = 0x00020000;
    public static final int BTN_PADDLE_L5 = 0x00040000;
    public static final int BTN_L1 = 0x00080000;
    public static final int BTN_TOUCH_RIGHT_STICK = 0x00100000;
    public static final int BTN_TOUCH_RIGHT_PAD = 0x00200000;
    public static final int BTN_CLICK_RIGHT_PAD = 0x00400000;
    public static final int BTN_CLICK_RIGHT_TRIG = 0x00800000;
    public static final int BTN_TOUCH_LEFT_STICK = 0x01000000;
    public static final int BTN_TOUCH_LEFT_PAD = 0x02000000;
    public static final int BTN_CLICK_LEFT_PAD = 0x04000000;
    public static final int BTN_CLICK_LEFT_TRIG = 0x08000000;
    /** Capacitive grip sensors; both were seen live while the controller was held. */
    public static final int BTN_GRIP_RIGHT_TOUCH = 0x10000000;

    /*
     * ------------------------------------------------- physical names
     * Aliases that say where a button is, for the two whose protocol names turned out to be
     * misleading on real hardware. These have to come after every bit above, because the aliases
     * reference them.
     */
    /**
     * The small button above the right stick.
     *
     * <p>
     * Measured, and it contradicts the labels: SDL calls this bit {@code View} and the other one
     * {@code Menu}, which is the Steam Deck arrangement -- View on the left, Menu on the right.
     * This controller is the other way round. The owner pressed the button above the right stick,
     * found nothing bound to it, and reported it as broken; that button is this bit. Code about
     * this controller should say where a button <i>is</i>, because the label was wrong once
     * already and a wrong label survives every review.
     */
    public static final int BTN_RIGHT_SMALL = BTN_VIEW;
    /** The small button above the left stick. Unassigned. */
    public static final int BTN_LEFT_SMALL = BTN_MENU;
    public static final int BTN_GRIP_LEFT_TOUCH = 0x20000000;

    /* ------------------------------------------------------- payload sizes */

    /** TritonMTUNoQuat_t: seq 1 + buttons 4 + triggers 4 + sticks 8 + pads 12 + imu 16. */
    public static final int PAYLOAD_LEN_STATE = 45;
    /** TritonMTUNoQuat32TS_t: same, plus a 16 bit trackpad timestamp, IMU ts 32 -> 16. */
    public static final int PAYLOAD_LEN_STATE_TS = 47;
    /** TritonMTUFull_t: what the wire actually carries (NoQuat + 8 byte quaternion). */
    public static final int PAYLOAD_LEN_STATE_FULL = 53;
    /** Total report length on the wire for a state frame, id byte included. */
    public static final int REPORT_LEN_STATE = PAYLOAD_LEN_STATE_FULL + 1;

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

    /* -------------------------------------------------------------- decoding */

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

    /**
     * Decode one report whose first byte is the report id.
     *
     * <p>
     * The buffer is never modified: a caller that has to retry or hand the bytes to a
     * second consumer must not see a shifted frame.
     */
    public static Frame parse(byte[] buf, int len) {
        if (buf == null || len < 1) {
            return new Frame(-1, Kind.UNDECODABLE, 0);
        }
        int id = u8(buf, 0);
        int payload = len - 1;
        switch (id) {
            case RPT_STATE:
            case RPT_STATE_BLE:
                if (payload < PAYLOAD_LEN_STATE) {
                    return new Frame(id, Kind.UNDECODABLE, payload);
                }
                return parseState(buf, id, payload, false);
            case RPT_STATE_TIMESTAMP:
                if (payload < PAYLOAD_LEN_STATE_TS) {
                    return new Frame(id, Kind.UNDECODABLE, payload);
                }
                return parseState(buf, id, payload, true);
            case RPT_BATTERY: {
                Frame f = new Frame(id, Kind.BATTERY, payload);
                if (payload >= 2) {
                    f.batteryChargeState = u8(buf, 1);
                    f.batteryLevel = u8(buf, 2);
                }
                return f;
            }
            case RPT_WIRELESS_STATUS:
            case RPT_WIRELESS_STATUS_X:
                return new Frame(id, Kind.WIRELESS, payload);
            default:
                // Includes 0x44 and 0x7B: real reports, unnamed, safely ignored.
                return new Frame(id, Kind.UNDECODABLE, payload);
        }
    }

    private static Frame parseState(byte[] d, int id, int payloadLen, boolean tsVariant) {
        Frame f = new Frame(id, tsVariant ? Kind.STATE_TIMESTAMP : Kind.STATE, payloadLen);

        // The 0x47 variant inserts a 16 bit trackpad timestamp before the pads and shrinks
        // the IMU timestamp from 32 to 16 bits in units of 32us; everything before offset
        // 18 and between the pads is shared with the plain variant.
        int p = 1;
        f.seq = u8(d, p);
        p += 1;
        f.buttons = (int) u32(d, p);
        p += 4;
        f.triggerLeftRaw = s16(d, p);
        p += 2;
        f.triggerRightRaw = s16(d, p);
        p += 2;
        f.stickLeftXRaw = s16(d, p);
        p += 2;
        f.stickLeftYRaw = s16(d, p);
        p += 2;
        f.stickRightXRaw = s16(d, p);
        p += 2;
        f.stickRightYRaw = s16(d, p);
        p += 2;

        if (tsVariant) {
            p += 2; // trackpad timestamp, unused for now
        }
        f.padLeftXRaw = s16(d, p);
        p += 2;
        f.padLeftYRaw = s16(d, p);
        p += 2;
        f.padLeftPressureRaw = u16(d, p);
        p += 2;
        f.padRightXRaw = s16(d, p);
        p += 2;
        f.padRightYRaw = s16(d, p);
        p += 2;
        f.padRightPressureRaw = u16(d, p);
        p += 2;

        if (tsVariant) {
            f.timestampUs = u16(d, p) * 32L;
            p += 2;
        } else {
            f.timestampUs = u32(d, p);
            p += 4;
        }

        int remaining = payloadLen + 1 - p;
        if (remaining >= 12) {
            f.accelXRaw = s16(d, p);
            p += 2;
            f.accelYRaw = s16(d, p);
            p += 2;
            f.accelZRaw = s16(d, p);
            p += 2;
            f.gyroXRaw = s16(d, p);
            p += 2;
            f.gyroYRaw = s16(d, p);
            p += 2;
            f.gyroZRaw = s16(d, p);
            p += 2;
            f.hasImu = true;
        }
        if (payloadLen + 1 - p >= 8) {
            f.quatWRaw = s16(d, p);
            p += 2;
            f.quatXRaw = s16(d, p);
            p += 2;
            f.quatYRaw = s16(d, p);
            p += 2;
            f.quatZRaw = s16(d, p);
            f.hasQuat = true;
        }
        return f;
    }

    /* --------------------------------------------------------------- scaling */

    /** Whether this id is one we can decode. Unknown ids are counted, never parsed. */
    public static boolean isDecodableReport(int id) {
        switch (id) {
            case RPT_STATE:
            case RPT_STATE_BLE:
            case RPT_STATE_TIMESTAMP:
            case RPT_BATTERY:
            case RPT_WIRELESS_STATUS:
            case RPT_WIRELESS_STATUS_X:
                return true;
            default:
                return false;
        }
    }

    public static float padX(short raw) {
        return raw / 65536f + 0.5f;
    }

    public static float padY(short raw) {
        return -raw / 65536f + 0.5f;
    }

    public static float pressure(int raw) {
        return raw / 32768f;
    }

    public static float stick(short raw) {
        return raw / 32768f;
    }

    /**
     * Stick Y axis, where <b>forward is negative</b>.
     *
     * <p>
     * The controller reports forward/up as a positive number (the XInput convention), while this
     * mod follows the sense Minecraft's own mouse and forward key use, so the sign is flipped once,
     * here. Measured rather than assumed: with the raw sign kept, pushing the left stick forward
     * walked backwards, which is what {@code AxisCheck} exists to pin down.
     */
    public static float stickY(short raw) {
        return -raw / 32768f;
    }

    /**
     * Trigger position, 0 = released, 1 = fully pulled.
     *
     * <p>
     * Confirmed on hardware: at rest the raw value is 0, not mid-scale, so triggers are
     * not centred axes. Derived from SDL's {@code raw * 2 - 32768} axis mapping and then
     * measured (docs/findings-E2.md S1.8).
     */
    public static float trigger(short raw) {
        float v = (raw * 2 - 32768) / 65535f + 0.5f;
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }

    public static float gyroDps(short raw) {
        return raw / 32768f * 2000f;
    }

    public static float accelG(short raw) {
        return raw / 32768f * 2f;
    }

    /** Quaternion component, Q15. Identity on the wire is W = 0x7FFF, measured at rest. */
    public static float quatUnit(short raw) {
        return raw / 32768f;
    }

    public static int scaleHaptic(float amplitude) {
        float v = amplitude < 0f ? 0f : (amplitude > 1f ? 1f : amplitude);
        return (int) (v * 32767f);
    }

    /* ------------------------------------------------------- little endian reads */

    private static int u8(byte[] d, int i) {
        return d[i] & 0xFF;
    }

    private static short s16(byte[] d, int i) {
        return (short) (u8(d, i) | (u8(d, i + 1) << 8));
    }

    private static int u16(byte[] d, int i) {
        return s16(d, i) & 0xFFFF;
    }

    private static long u32(byte[] d, int i) {
        return (u8(d, i) | (u8(d, i + 1) << 8) | (u8(d, i + 2) << 16) | ((long) u8(d, i + 3) << 24)) & 0xFFFFFFFFL;
    }
}
