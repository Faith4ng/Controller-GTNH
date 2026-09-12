package controllergtnh.probe;

/**
 * Triton (Valve Steam Controller 2026) raw HID protocol.
 *
 * <p>Single source of truth: SDL3
 * {@code src/joystick/hidapi/SDL_hidapi_steam_triton.c},
 * {@code .../steam/controller_structs.h}, {@code .../steam/controller_constants.h}
 * (fetched 2026-09-13, upstream {@code main}). Every constant below was transcribed
 * from those files, not inferred. If upstream changes, re-transcribe -- do not guess.
 *
 * <p><b>Java 8 source level only.</b> This class must compile with {@code --release 8}
 * because it is the shared protocol layer for both runtime baselines (see
 * docs/DECISIONS.md D5).
 */
public final class Triton {

    private Triton() {}

    /* ------------------------------------------------------------------ USB */

    public static final int VID = 0x28DE;
    public static final int PID_WIRED      = 0x1302;
    public static final int PID_BLE        = 0x1303;
    public static final int PID_PUCK       = 0x1304; // "Proteus" dongle, up to 4 pads
    public static final int PID_NEREID     = 0x1305; // future Steam Machine receiver
    public static final int PID_BOOTLOADER = 0x1005;

    public static String pidName(int pid) {
        switch (pid) {
            case PID_WIRED: return "wired";
            case PID_BLE: return "BLE";
            case PID_PUCK: return "Puck/Proteus dongle";
            case PID_NEREID: return "Nereid dongle";
            case PID_BOOTLOADER: return "BOOTLOADER (firmware update in progress?)";
            default: return "unknown";
        }
    }

    /* ------------------------------------------------------- report ids */

    public static final int RPT_STATE            = 0x42; // ETritonReportIDTypes
    public static final int RPT_BATTERY          = 0x43;
    public static final int RPT_STATE_BLE        = 0x45;
    public static final int RPT_WIRELESS_STATUS_X = 0x46;
    public static final int RPT_STATE_TIMESTAMP  = 0x47;
    public static final int RPT_WIRELESS_STATUS   = 0x79;

    public static final int OUT_HAPTIC_RUMBLE      = 0x80;
    public static final int OUT_HAPTIC_PULSE       = 0x81;
    public static final int OUT_HAPTIC_COMMAND     = 0x82;
    public static final int OUT_HAPTIC_LFO_TONE    = 0x83;
    public static final int OUT_HAPTIC_LOG_SWEEP   = 0x84;
    public static final int OUT_HAPTIC_SCRIPT      = 0x85;

    /** Feature reports all travel under this single report id (SDL: buffer[0] = 1). */
    public static final int FEATURE_REPORT_ID    = 0x01;
    public static final int FEATURE_REPORT_BYTES = 64;   // HID_FEATURE_REPORT_BYTES, incl. id byte
    public static final int RUMBLE_REPORT_BYTES  = 10;  // HID_RUMBLE_OUTPUT_REPORT_BYTES, incl. id byte

    /** FeatureReportHeader.type values we use. */
    public static final int MSG_SET_SETTINGS_VALUES = 0x87; // ID_SET_SETTINGS_VALUES

    /* ------------------------------- controller settings (enum EControllerSetting)
     * Values counted from controller_constants.h; the "never change the order"
     * comment upstream means these are stable per protocol generation. */

    public static final int SETTING_LIZARD_MODE = 9;   // 10th entry
    public static final int SETTING_IMU_MODE    = 48;  // 49th entry

    public static final int LIZARD_MODE_OFF = 0;
    public static final int LIZARD_MODE_ON  = 1;

    /** SettingGyroMode bitmask. */
    public static final int GYRO_MODE_OFF          = 0x0000;
    public static final int GYRO_MODE_SEND_RAW_ACCEL = 0x0008;
    public static final int GYRO_MODE_SEND_RAW_GYRO  = 0x0010;
    /** What SDL sends to get IMU data flowing. */
    public static final int GYRO_MODE_RAW = GYRO_MODE_SEND_RAW_ACCEL | GYRO_MODE_SEND_RAW_GYRO;

    /* ---------------------------------------------------------- button bits */

    public static final int BTN_A                 = 0x00000001;
    public static final int BTN_B                 = 0x00000002;
    public static final int BTN_X                 = 0x00000004;
    public static final int BTN_Y                 = 0x00000008;
    public static final int BTN_QAM               = 0x00000010; // quick access menu (back)
    public static final int BTN_STICK_RIGHT_PRESS = 0x00000020;
    public static final int BTN_VIEW              = 0x00000040;
    public static final int BTN_PADDLE_R4         = 0x00000080;
    public static final int BTN_PADDLE_R5         = 0x00000100;
    public static final int BTN_R1                = 0x00000200; // right shoulder
    public static final int BTN_DPAD_DOWN         = 0x00000400;
    public static final int BTN_DPAD_RIGHT        = 0x00000800;
    public static final int BTN_DPAD_LEFT         = 0x00001000;
    public static final int BTN_DPAD_UP           = 0x00002000;
    public static final int BTN_MENU              = 0x00004000;
    public static final int BTN_STICK_LEFT_PRESS  = 0x00008000;
    public static final int BTN_STEAM             = 0x00010000;
    public static final int BTN_PADDLE_L4         = 0x00020000;
    public static final int BTN_PADDLE_L5         = 0x00040000;
    public static final int BTN_L1                = 0x00080000; // left shoulder
    public static final int BTN_TOUCH_RIGHT_STICK = 0x00100000;
    public static final int BTN_TOUCH_RIGHT_PAD   = 0x00200000;
    public static final int BTN_CLICK_RIGHT_PAD   = 0x00400000;
    public static final int BTN_CLICK_RIGHT_TRIG  = 0x00800000;
    public static final int BTN_TOUCH_LEFT_STICK  = 0x01000000;
    public static final int BTN_TOUCH_LEFT_PAD    = 0x02000000;
    public static final int BTN_CLICK_LEFT_PAD    = 0x04000000;
    public static final int BTN_CLICK_LEFT_TRIG   = 0x08000000;
    public static final int BTN_GRIP_RIGHT_TOUCH  = 0x10000000;
    public static final int BTN_GRIP_LEFT_TOUCH   = 0x20000000;

    /* ------------------------------------------------- report payload sizes
     * SDL checks {@code r >= 1 + sizeof(struct)} after stripping the id byte. */

    /** TritonMTUNoQuat_t: seq(1) buttons(4) trig(4) sticks(8) pads(12) imuNoQuat(16) */
    public static final int PAYLOAD_LEN_STATE   = 45;
    /** TritonMTUNoQuat32TS_t: same, +16 bit trackpad timestamp, imu ts shrinks 32->16 bit. */
    public static final int PAYLOAD_LEN_STATE_TS = 47;

    /* ------------------------------------------------------- builders */

    /**
     * Feature report setting a single value. Layout (all offsets absolute in the
     * 64 byte buffer):
     * <pre>
     *   [0]  report id (0x01)
     *   [1]  FeatureReportHeader.type   = 0x87 (ID_SET_SETTINGS_VALUES)
     *   [2]  FeatureReportHeader.length = 3   (one ControllerSetting: u8 num + u16 value)
     *   [3]  settingNum
     *   [4..5] settingValue (u16 little endian)
     * </pre>
     */
    public static byte[] setSetting(int settingNum, int value) {
        byte[] buf = new byte[FEATURE_REPORT_BYTES];
        buf[0] = (byte) FEATURE_REPORT_ID;
        buf[1] = (byte) MSG_SET_SETTINGS_VALUES;
        buf[2] = 3;                       // sizeof(ControllerSetting) == 3, packed(1)
        buf[3] = (byte) settingNum;
        buf[4] = (byte) (value & 0xFF);
        buf[5] = (byte) ((value >> 8) & 0xFF);
        return buf;
    }

    public static byte[] disableLizardMode() {
        return setSetting(SETTING_LIZARD_MODE, LIZARD_MODE_OFF);
    }

    public static byte[] enableImu() {
        return setSetting(SETTING_IMU_MODE, GYRO_MODE_RAW);
    }

    public static byte[] disableImu() {
        return setSetting(SETTING_IMU_MODE, GYRO_MODE_OFF);
    }

    /**
     * SDL's RumbleJoystick(): report id 0x80, then MsgHapticRumble
     * { type(u8)=0, intensity(u16)=0, left{speed u16, gain i8}, right{speed u16, gain i8} }.
     * SDL maps low_frequency_rumble -&gt; left.speed, high_frequency_rumble -&gt; right.speed.
     * Must be re-sent every TRITON_RUMBLE_RESEND_INTERVAL_MS (40) to keep going.
     */
    public static byte[] rumble(int leftSpeed, int rightSpeed) {
        byte[] buf = new byte[RUMBLE_REPORT_BYTES];
        buf[0] = (byte) OUT_HAPTIC_RUMBLE;
        buf[1] = 0;                       // type
        buf[2] = 0; buf[3] = 0;           // intensity
        buf[4] = (byte) (leftSpeed & 0xFF);
        buf[5] = (byte) ((leftSpeed >> 8) & 0xFF);
        buf[6] = 0;                       // left gain
        buf[7] = (byte) (rightSpeed & 0xFF);
        buf[8] = (byte) ((rightSpeed >> 8) & 0xFF);
        buf[9] = 0;                       // right gain
        return buf;
    }

    /* ------------------------------------------------------- parsing */

    private static int u8(byte[] d, int i) { return d[i] & 0xFF; }
    private static short s16(byte[] d, int i) { return (short) (u8(d, i) | (u8(d, i + 1) << 8)); }
    private static int u16(byte[] d, int i) { return s16(d, i) & 0xFFFF; }
    private static long u32(byte[] d, int i) {
        return (u8(d, i) | (u8(d, i + 1) << 8) | (u8(d, i + 2) << 16) | ((long) u8(d, i + 3) << 24)) & 0xFFFFFFFFL;
    }

    /**
     * Parse a report that has the report id as its first byte (SDL's normalised form).
     *
     * @return a {@link Frame} for state reports, or a raw {@link Frame} with {@link Frame#kind}
     *         set to battery/wireless/unknown; {@code null} if the buffer is too short.
     */
    public static Frame parse(byte[] d, int len) {
        if (d == null || len < 1) return null;
        int id = u8(d, 0);
        int n = len - 1; // payload length

        switch (id) {
            case RPT_STATE:
            case RPT_STATE_BLE:
                if (n < PAYLOAD_LEN_STATE) return Frame.shortReport(id, n, len, d);
                return parseState(d, id, false, n);
            case RPT_STATE_TIMESTAMP:
                if (n < PAYLOAD_LEN_STATE_TS) return Frame.shortReport(id, n, len, d);
                return parseState(d, id, true, n);
            case RPT_BATTERY: {
                Frame f = new Frame(id);
                f.kind = "battery";
                f.batteryChargeState = u8(d, 1);
                f.batteryLevel = u8(d, 2);
                return f;
            }
            case RPT_WIRELESS_STATUS:
            case RPT_WIRELESS_STATUS_X: {
                Frame f = new Frame(id);
                f.kind = "wireless";
                f.wirelessState = u8(d, 1);
                return f;
            }
            default: {
                Frame f = new Frame(id);
                f.kind = "unknown";
                f.raw = firstBytes(d, len, 16);
                return f;
            }
        }
    }

    private static Frame parseState(byte[] d, int id, boolean tsVariant, int payloadLen) {
        Frame f = new Frame(id);
        f.kind = tsVariant ? "state(ts)" : "state";

        // Payload offsets shift by +2 after the stick block: the 0x47 MTU inserts a
        // 16 bit trackpad timestamp before the pads and shrinks the IMU timestamp.
        int p = 1;                        // skip report id
        f.seq = u8(d, p); p += 1;
        long buttons = u32(d, p); p += 4;
        f.buttons = (int) buttons;
        f.triggerLeft = s16(d, p); p += 2;
        f.triggerRight = s16(d, p); p += 2;
        f.stickLeftX = s16(d, p); p += 2;
        f.stickLeftY = s16(d, p); p += 2;
        f.stickRightX = s16(d, p); p += 2;
        f.stickRightY = s16(d, p); p += 2;

        int tsPad = 0;
        if (tsVariant) { f.trackpadTimestamp16 = u16(d, p); p += 2; }

        f.padLeftX = s16(d, p); p += 2;
        f.padLeftY = s16(d, p); p += 2;
        f.padLeftPressure = u16(d, p); p += 2;
        f.padRightX = s16(d, p); p += 2;
        f.padRightY = s16(d, p); p += 2;
        f.padRightPressure = u16(d, p); p += 2;

        if (tsVariant) {
            f.imuTimestamp = u16(d, p) * 32L;  // units of 32us per SDL
            p += 2;
        } else {
            f.imuTimestamp = u32(d, p);        // microseconds
            p += 4;
        }
        boolean imuPresent = (payloadLen + 1 - p) >= 12;
        if (imuPresent) {
            f.accelX = s16(d, p); p += 2;
            f.accelY = s16(d, p); p += 2;
            f.accelZ = s16(d, p); p += 2;
            f.gyroX = s16(d, p); p += 2;
            f.gyroY = s16(d, p); p += 2;
            f.gyroZ = s16(d, p); p += 2;
            f.hasImu = true;
        }
        // TritonMTUFull_t appends the fused quaternion (4 x s16) after the raw IMU block.
        // Hardware observation (2026-09-13, Puck link): reports arrive 54 bytes total
        // (id + 53 payload), i.e. the *Full* MTU, so this branch is the normal case.
        if ((payloadLen + 1 - p) >= 8) {
            f.quatW = s16(d, p); p += 2;
            f.quatX = s16(d, p); p += 2;
            f.quatY = s16(d, p); p += 2;
            f.quatZ = s16(d, p);
            f.hasQuat = true;
        }
        return f;
    }

    public static String firstBytes(byte[] d, int len, int max) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(len, max); i++) {
            if (i > 0) sb.append(' ');
            sb.append(String.format("%02X", d[i] & 0xFF));
        }
        return sb.toString();
    }

    /* ------------------------------------------------------- scaling (SDL) */

    /** SDL: x = sPadX / 65536 + 0.5, y = -sPadY / 65536 + 0.5 -> normalised 0..1. */
    public static float padX(short raw) { return raw / 65536f + 0.5f; }
    public static float padY(short raw) { return -raw / 65536f + 0.5f; }
    public static float pressure(int raw) { return raw / 32768f; }
    public static float stick(short raw) { return raw / 32768f; }
    /**
     * SDL sends the axis as {@code raw * 2 - 32768}, which only spans SDL's
     * [-32768, 32767] range if the firmware resting value is 0. So raw 0 = fully
     * released, raw ~32767 = fully pulled -- triggers are NOT centred.
     * E2 must confirm this on hardware; it is derived from SDL's mapping, not measured.
     */
    public static float trigger(short raw) { return Math.max(0f, Math.min(1f, (raw * 2 - 32768) / 65535f + 0.5f)); }
    /** (raw/32768) * 2000 deg/s */
    public static float gyroDps(short raw) { return raw / 32768f * 2000f; }
    /** (raw/32768) * 2 g */
    public static float accelG(short raw) { return raw / 32768f * 2f; }

    /**
     * Fused quaternion component -> unit scale.
     *
     * Measured 2026-09-13: at rest the report carries W=0x7FFF, X=Y=Z=0, i.e. the identity
     * quaternion, so the components are Q15 (1.0 == 32768). The SC1-era "14 bit" scale
     * floating around the community would print an identity rotation as 2.0 -- wrong by 2x.
     */
    public static float quatUnit(short raw) { return raw / 32768f; }
}
