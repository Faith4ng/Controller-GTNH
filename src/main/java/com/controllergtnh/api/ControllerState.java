package com.controllergtnh.api;

/**
 * An immutable snapshot of one controller, as consumed by the Minecraft side.
 *
 * <p>
 * This is the only representation the game patches ever see: every backend
 * (Triton over raw HID, XInput, hid4java, the CI fake) must reduce its own report
 * format to these fields. Keeping it free of Minecraft types is what lets the logic
 * layer run under plain JUnit without launching the game (docs/DECISIONS.md D7).
 *
 * <p>
 * Units: axes are -1..1 with 0 at centre, triggers and pad pressure are 0..1,
 * pad coordinates are 0..1 in screen-like space (x right, y down), gyro is deg/s and
 * accel is g. Conversions live in {@code com.controllergtnh.triton.TritonProtocol};
 * do not re-derive them here.
 */
public final class ControllerState {

    public static final ControllerState EMPTY = new Builder().build();

    /**
     * Serial number of the frame this snapshot came from, or -1 if none received yet.
     * Used to detect a stalled device (a live Triton link increments every frame).
     */
    public final int seq;

    /** Monotonic device timestamp in microseconds, or -1 when the frame carried none. */
    public final long timestampUs;

    /** Raw button bitmap, using the Triton bit assignments as the common vocabulary. */
    public final int buttons;

    public final float triggerLeft;
    public final float triggerRight;
    /**
     * Both sticks, in one consistent sense: X grows to the right and Y grows downwards, so pushing
     * forward gives a negative Y. That matches how Minecraft's mouse deltas and forward key are
     * signed, which is why consumers can use these directly. The trackpad fields below are the
     * exception -- they are absolute positions with Y growing downwards, the same screen-style
     * convention the sticks use (forward is negative), and they read 0.5,0.5 when untouched.
     */
    public final float stickLeftX;

    public final float stickLeftY;
    public final float stickRightX;
    public final float stickRightY;

    /** Left trackpad contact: 0.5,0.5 with no pressure means "not touched". */
    public final float padLeftX;
    public final float padLeftY;
    public final float padLeftPressure;
    public final float padRightX;
    public final float padRightY;
    public final float padRightPressure;

    public final float gyroX;
    public final float gyroY;
    public final float gyroZ;
    public final float accelX;
    public final float accelY;
    public final float accelZ;

    /**
     * Reserved for a future local-multiplayer feature and deliberately unused in v1
     * (docs/DECISIONS.md N1: no split screen). Present so that adding it later is not
     * a source-and-binary compatible change.
     */
    public final int playerIndex;

    ControllerState(Builder b) {
        this.seq = b.seq;
        this.timestampUs = b.timestampUs;
        this.buttons = b.buttons;
        this.triggerLeft = b.triggerLeft;
        this.triggerRight = b.triggerRight;
        this.stickLeftX = b.stickLeftX;
        this.stickLeftY = b.stickLeftY;
        this.stickRightX = b.stickRightX;
        this.stickRightY = b.stickRightY;
        this.padLeftX = b.padLeftX;
        this.padLeftY = b.padLeftY;
        this.padLeftPressure = b.padLeftPressure;
        this.padRightX = b.padRightX;
        this.padRightY = b.padRightY;
        this.padRightPressure = b.padRightPressure;
        this.gyroX = b.gyroX;
        this.gyroY = b.gyroY;
        this.gyroZ = b.gyroZ;
        this.accelX = b.accelX;
        this.accelY = b.accelY;
        this.accelZ = b.accelZ;
        this.playerIndex = b.playerIndex;
    }

    public Builder toBuilder() {
        Builder b = new Builder();
        b.seq = seq;
        b.timestampUs = timestampUs;
        b.buttons = buttons;
        b.triggerLeft = triggerLeft;
        b.triggerRight = triggerRight;
        b.stickLeftX = stickLeftX;
        b.stickLeftY = stickLeftY;
        b.stickRightX = stickRightX;
        b.stickRightY = stickRightY;
        b.padLeftX = padLeftX;
        b.padLeftY = padLeftY;
        b.padLeftPressure = padLeftPressure;
        b.padRightX = padRightX;
        b.padRightY = padRightY;
        b.padRightPressure = padRightPressure;
        b.gyroX = gyroX;
        b.gyroY = gyroY;
        b.gyroZ = gyroZ;
        b.accelX = accelX;
        b.accelY = accelY;
        b.accelZ = accelZ;
        b.playerIndex = playerIndex;
        return b;
    }

    public static final class Builder {

        private int seq = -1;
        private long timestampUs = -1;
        private int buttons;
        private float triggerLeft, triggerRight;
        private float stickLeftX, stickLeftY, stickRightX, stickRightY;
        private float padLeftX = 0.5f, padLeftY = 0.5f, padLeftPressure;
        private float padRightX = 0.5f, padRightY = 0.5f, padRightPressure;
        private float gyroX, gyroY, gyroZ, accelX, accelY, accelZ;
        private int playerIndex;

        public Builder seq(int v) {
            this.seq = v;
            return this;
        }

        public Builder timestampUs(long v) {
            this.timestampUs = v;
            return this;
        }

        public Builder buttons(int v) {
            this.buttons = v;
            return this;
        }

        public Builder triggers(float left, float right) {
            this.triggerLeft = left;
            this.triggerRight = right;
            return this;
        }

        public Builder sticks(float lx, float ly, float rx, float ry) {
            this.stickLeftX = lx;
            this.stickLeftY = ly;
            this.stickRightX = rx;
            this.stickRightY = ry;
            return this;
        }

        public Builder padLeft(float x, float y, float pressure) {
            this.padLeftX = x;
            this.padLeftY = y;
            this.padLeftPressure = pressure;
            return this;
        }

        public Builder padRight(float x, float y, float pressure) {
            this.padRightX = x;
            this.padRightY = y;
            this.padRightPressure = pressure;
            return this;
        }

        public Builder imu(float gx, float gy, float gz, float ax, float ay, float az) {
            this.gyroX = gx;
            this.gyroY = gy;
            this.gyroZ = gz;
            this.accelX = ax;
            this.accelY = ay;
            this.accelZ = az;
            return this;
        }

        public Builder playerIndex(int v) {
            this.playerIndex = v;
            return this;
        }

        public ControllerState build() {
            return new ControllerState(this);
        }
    }
}
