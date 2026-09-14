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
 * Both inputs carry screen-style Y (down is larger, forward is negative), matching what the
 * backend hands us, so each path negates it once on the way to a "look up is positive" delta.
 *
 * <p>
 * Pure math with no Minecraft types, so the gesture rules are unit-testable.
 */
public final class LookControl {

    /** Degrees for one full trackpad sweep, before the vanilla sensitivity curve is applied. */
    public static final float DEGREES_PER_SWEEP = 280f;

    /**
     * Degrees per second at full right-stick deflection, used when the pad is not preferred.
     *
     * <p>
     * Raised from 220 on request, so the camera keeps pace as the pointer gets slower. The two are
     * unrelated settings that happen to be tuned in the same session: this one is steering a view
     * that the player is already looking at, where overshoot is cheap, and the other is aiming at a
     * sixteen pixel slot, where it is not.
     */
    public static final float STICK_DEGREES_PER_SECOND = 330f;

    /** Pad positions live in 0..1 with the centre at 0.5. */
    private static final float PAD_CENTRE = 0.5f;
    /** Inside this radius of the centre, a sample is treated as "the pad has let go". */
    private static final float PAD_RELEASE_RADIUS = 0.08f;
    /**
     * A jump this large that ends near the centre is the firmware letting go, not a hand: a real
     * sweep moves a little at a time.
     */
    private static final float PAD_CENTRE_JUMP = 0.12f;
    /** Deltas below this are finger noise or firmware jitter, not movement. */
    private static final float PAD_NOISE = 0.004f;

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
     * @param preferPad             true to steer with the right trackpad whenever a finger is on it, and fall
     *                              back to the right stick the rest of the time; false to always use the stick
     * @param secondsSinceLastFrame only used by the stick path
     */
    public void update(ControllerState s, boolean preferPad, float secondsSinceLastFrame) {
        boolean touched = (s.buttons & TritonProtocol.BTN_TOUCH_RIGHT_PAD) != 0;
        if (preferPad && touched) {
            updateFromPad(s);
        } else {
            // Not "pad or stick" but "pad, otherwise stick": a player who never touches the pad
            // should still be able to look around, and the hand-off has to be free of a camera
            // snap at the moment the finger lands or lifts.
            updateFromStick(s, secondsSinceLastFrame);
        }
    }

    private void updateFromPad(ControllerState s) {
        if (!tracking) {
            tracking = true;
            lastX = s.padRightX;
            lastY = s.padRightY;
            return; // seed the gesture; a delta from here would be a camera snap
        }
        float dx = s.padRightX - lastX;
        // Screen-style Y, like the stick's: the pad reports a larger value further down, and the
        // stick path below negates the same convention. Without this the pad looked upside down
        // while the stick was correct.
        float dy = -(s.padRightY - lastY);
        boolean nowCentred = Math.abs(s.padRightX - PAD_CENTRE) < PAD_RELEASE_RADIUS
            && Math.abs(s.padRightY - PAD_CENTRE) < PAD_RELEASE_RADIUS;
        boolean jumped = Math.abs(dx) > PAD_CENTRE_JUMP || Math.abs(dy) > PAD_CENTRE_JUMP;
        lastX = s.padRightX;
        lastY = s.padRightY;
        // The firmware returns the pad to the middle when the finger leaves, and that return can
        // arrive while the touch bit still reads as pressed. Left alone it sweeps the camera back
        // to wherever it started, which is the "it snaps back after I move" report. A real hand
        // does not teleport from the edge to the exact centre, so treat that as a release.
        if (nowCentred && jumped) {
            tracking = false;
            return;
        }
        // A pad coordinate can jump by close to a full sweep when the finger crosses the
        // seam between the sensor's two halves; treat anything implausible as a new touch.
        if (Math.abs(dx) > 0.5f || Math.abs(dy) > 0.5f) {
            return;
        }
        if (Math.abs(dx) < PAD_NOISE && Math.abs(dy) < PAD_NOISE) {
            return;
        }
        pending += dx * DEGREES_PER_SWEEP;
        pendingPitch += dy * DEGREES_PER_SWEEP;
    }

    private void updateFromStick(ControllerState s, float secondsSinceLastFrame) {
        // Leaving the pad ends its gesture, so the next touch seeds instead of snapping the camera
        // to wherever the finger has since moved to.
        tracking = false;

        float mx = s.stickRightX;
        float my = -s.stickRightY;
        float mag = (float) Math.sqrt(mx * mx + my * my);
        if (mag < 0.15f) {
            return;
        }
        pending += mx * STICK_DEGREES_PER_SECOND * secondsSinceLastFrame;
        pendingPitch += my * STICK_DEGREES_PER_SECOND * secondsSinceLastFrame;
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
