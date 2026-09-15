package com.controllergtnh.triton;

/** Converts Triton primitive values. */
public final class TritonScaling {

    private TritonScaling() {}

    /* --------------------------------------------------------------- scaling */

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

    static int u8(byte[] d, int i) {
        return d[i] & 0xFF;
    }

    static short s16(byte[] d, int i) {
        return (short) (u8(d, i) | (u8(d, i + 1) << 8));
    }

    static int u16(byte[] d, int i) {
        return s16(d, i) & 0xFFFF;
    }

    static long u32(byte[] d, int i) {
        return (u8(d, i) | (u8(d, i + 1) << 8) | (u8(d, i + 2) << 16) | ((long) u8(d, i + 3) << 24)) & 0xFFFFFFFFL;
    }
}
