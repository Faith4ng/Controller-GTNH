package com.controllergtnh.triton;

/** Defines Triton wire constants. */
public final class TritonIds {

    private TritonIds() {}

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
}
