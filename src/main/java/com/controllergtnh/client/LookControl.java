package com.controllergtnh.client;

import com.controllergtnh.api.ControllerState;
import com.controllergtnh.triton.TritonProtocol;

/**
 * Turns absolute trackpad or stick positions into camera deltas.
 *
 * <p>
 * Trackpad coordinates are absolute, so the camera moves by the <i>difference</i> between
 * samples. That only works while the finger is down: the moment it lifts, the pad stops
 * reporting a position and the next touch reports an unrelated one, which would snap the
 * camera. So the touch bits are load-bearing here -- the first frame of a touch seeds the
 * reference instead of producing a delta, and lifting ends the gesture.
 *
 * <p>
 * Pure math with no Minecraft types, so the gesture rules are unit-testable.
 */
public final class LookControl {

    /** Degrees for one full trackpad sweep, before the vanilla sensitivity curve is applied. */
    public static final float DEGREES_PER_SWEEP = 280f;

    /** Degrees per second at full right-stick deflection, used when the pad is not preferred. */
    public static final float STICK_DEGREES_PER_SECOND = 220f;

    private boolean tracking;
    private float lastX;
    private float lastY;

    /** Accumulated degrees since the last {@link #consume()}, in mouse-delta units. */
    public float pending;

    /** Pending vertical movement, positive = look up. */
    public float pendingPitch;

    public void reset() {
        tracking = false;
        pending = 0f;
        pendingPitch = 0f;
    }

    /**
     * Feed one report.
     *
     * @param usePad                true to read the right trackpad, false to drive the camera from the
     *                              right stick as a velocity
     * @param secondsSinceLastFrame only used by the stick path
     */
    public void update(ControllerState s, boolean usePad, float secondsSinceLastFrame) {
        if (usePad) {
            boolean touched = (s.buttons & TritonProtocol.BTN_TOUCH_RIGHT_PAD) != 0;
            if (!touched) {
                tracking = false;
                return;
            }
            if (!tracking) {
                tracking = true;
                lastX = s.padRightX;
                lastY = s.padRightY;
                return; // seed the gesture; a delta from here would be a camera snap
            }
            float dx = s.padRightX - lastX;
            float dy = s.padRightY - lastY;
            lastX = s.padRightX;
            lastY = s.padRightY;
            // A pad coordinate can jump by close to a full sweep when the finger crosses the
            // seam between the sensor's two halves; treat anything implausible as a new touch.
            if (Math.abs(dx) > 0.5f || Math.abs(dy) > 0.5f) {
                return;
            }
            pending += dx * DEGREES_PER_SWEEP;
            pendingPitch += dy * DEGREES_PER_SWEEP;
        } else {
            float mx = s.stickRightX;
            float my = -s.stickRightY;
            float mag = (float) Math.sqrt(mx * mx + my * my);
            if (mag < 0.15f) {
                return;
            }
            pending += mx * STICK_DEGREES_PER_SECOND * secondsSinceLastFrame;
            pendingPitch += my * STICK_DEGREES_PER_SECOND * secondsSinceLastFrame;
        }
    }

    /** The vanilla sensitivity curve, copied from EntityRenderer so pad look feels like mouse. */
    public static float sensitivityScale(float mouseSensitivity) {
        float f = mouseSensitivity * 0.6F + 0.2F;
        return f * f * f * 8.0F;
    }

    public float consumeYaw() {
        float v = pending;
        pending = 0f;
        return v;
    }

    public float consumePitch() {
        float v = pendingPitch;
        pendingPitch = 0f;
        return v;
    }
}
