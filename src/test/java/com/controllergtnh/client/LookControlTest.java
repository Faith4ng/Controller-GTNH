package com.controllergtnh.client;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import com.controllergtnh.api.ControllerState;
import com.controllergtnh.triton.TritonProtocol;

/**
 * Trackpad-to-camera rules. The interesting part is not the scaling, it is which samples are
 * allowed to move the camera at all.
 */
public class LookControlTest {

    private static ControllerState pad(float x, float y, boolean touched) {
        return new ControllerState.Builder().seq(1)
            .buttons(touched ? TritonProtocol.BTN_TOUCH_RIGHT_PAD : 0)
            .padRight(x, y, touched ? 0.3f : 0f)
            .build();
    }

    private static ControllerState stick(float x, float y) {
        return new ControllerState.Builder().seq(1)
            .sticks(0f, 0f, x, y)
            .build();
    }

    @Test
    public void stickTakesOverWhenNoFingerIsOnThePad() {
        LookControl c = new LookControl();
        // preferPad is on, but nothing is touching the pad: the stick has to work anyway, or a
        // player who prefers the stick simply cannot look around.
        c.update(stick(1f, 0f), true, 0.05f);
        assertEquals(1f * LookControl.STICK_DEGREES_PER_SECOND * 0.05f, c.pending, 0.01f);
    }

    @Test
    public void aFingerOnThePadSilencesTheStick() {
        LookControl c = new LookControl();
        // Both inputs at once: the pad wins, because the hands are on it on purpose.
        ControllerState both = new ControllerState.Builder().seq(1)
            .buttons(TritonProtocol.BTN_TOUCH_RIGHT_PAD)
            .sticks(0f, 0f, 1f, 0f)
            .padRight(0.5f, 0.5f, 0.3f)
            .build();
        c.update(both, true, 0.05f);
        assertEquals("seeding the touch moves nothing, and the stick must not slip through", 0f, c.pending, 0f);
    }

    @Test
    public void movingTheStickBackToCentreStopsTheCamera() {
        LookControl c = new LookControl();
        c.update(stick(0f, 1f), true, 0.05f);
        c.consumePitch();
        c.update(stick(0f, 0.05f), true, 0.05f); // inside the stick deadzone
        assertEquals(0f, c.pendingPitch, 0.001f);
    }

    @Test
    public void theFirmwareReturningToCentreDoesNotSweepTheCameraBack() {
        LookControl c = new LookControl();
        c.update(pad(0.9f, 0.55f, true), true, 0.05f);
        c.update(pad(0.72f, 0.55f, true), true, 0.05f);
        float afterSweep = c.pending;
        assertEquals(
            "the sweep should have moved the camera",
            -0.18f * LookControl.DEGREES_PER_SWEEP,
            afterSweep,
            0.01f);
        // Finger lifts: the pad reports dead centre while the touch bit is still set. Acting on that
        // sweep would drag the camera back to where the gesture started.
        c.update(pad(0.5f, 0.5f, true), true, 0.05f);
        assertEquals("returning to centre must not move the camera", afterSweep, c.pending, 0.001f);
    }

    @Test
    public void fingerNoiseIsIgnored() {
        LookControl c = new LookControl();
        c.update(pad(0.7f, 0.5f, true), true, 0.05f);
        c.update(pad(0.71f, 0.5f, true), true, 0.05f);
        float afterRealMove = c.pending;
        c.update(pad(0.7115f, 0.5f, true), true, 0.05f); // below the noise floor
        assertEquals(afterRealMove, c.pending, 0.0001f);
    }

    @Test
    public void pushingTheStickForwardLooksUp() {
        LookControl c = new LookControl();
        // Screen-style Y: forward is a negative value, the same convention the mouse uses.
        c.update(stick(0f, -0.8f), false, 0.05f);
        assertTrue("forward on the stick must look up", c.pendingPitch > 0f);
    }

    /**
     * The pad and the stick have to agree on which way is up. They did not: the pad path skipped the
     * negation the stick path applies, so one of them was always inverted, and which one depended on
     * the last convention change.
     */
    @Test
    public void pushingThePadForwardLooksUpToo() {
        LookControl c = new LookControl();
        c.update(pad(0.5f, 0.6f, true), true, 0.05f); // seed: finger low on the pad
        c.update(pad(0.5f, 0.5f, true), true, 0.05f); // moved forward
        assertTrue("forward on the pad must look up, like forward on the stick", c.pendingPitch > 0f);
    }

    @Test
    public void bothInputsAgreeOnLeftAndRight() {
        LookControl padLook = new LookControl();
        padLook.update(pad(0.5f, 0.5f, true), true, 0.05f);
        padLook.update(pad(0.6f, 0.5f, true), true, 0.05f);

        LookControl stickLook = new LookControl();
        stickLook.update(stick(0.8f, 0f), false, 0.05f);

        assertTrue("pad right must turn right", padLook.pending > 0f);
        assertTrue("stick right must turn the same way", stickLook.pending > 0f);
    }

    @Test
    public void firstFrameOfAGestureMovesNothing() {
        LookControl c = new LookControl();
        c.update(pad(0.9f, 0.9f, true), true, 0.05f);
        assertEquals("seeding a finger down must not snap the camera", 0f, c.pending, 0f);
    }

    @Test
    public void sweepAccumulatesDegrees() {
        LookControl c = new LookControl();
        c.update(pad(0.5f, 0.5f, true), true, 0.05f);
        c.update(pad(0.6f, 0.5f, true), true, 0.05f);
        assertEquals(0.1f * LookControl.DEGREES_PER_SWEEP, c.pending, 0.01f);
    }

    @Test
    public void liftingAndRetouchingDoesNotSnap() {
        LookControl c = new LookControl();
        c.update(pad(0.1f, 0.5f, true), true, 0.05f);
        c.update(pad(0.2f, 0.5f, true), true, 0.05f);
        float afterSweep = c.pending;
        c.update(pad(0.5f, 0.5f, false), true, 0.05f); // finger up
        c.update(pad(0.95f, 0.2f, true), true, 0.05f); // new touch far away
        assertEquals("the second gesture must start from its own seed", afterSweep, c.pending, 0.001f);
    }

    @Test
    public void implausibleJumpIsDropped() {
        LookControl c = new LookControl();
        c.update(pad(0.05f, 0.5f, true), true, 0.05f);
        c.update(pad(0.95f, 0.5f, true), true, 0.05f); // half a pad in one report
        assertEquals(0f, c.pending, 0f);
    }

    @Test
    public void consumeEmptiesTheBuffer() {
        LookControl c = new LookControl();
        c.update(pad(0.5f, 0.5f, true), true, 0.05f);
        c.update(pad(0.6f, 0.4f, true), true, 0.05f);
        // Moving up the pad is a smaller screen-style Y, and moving up must look up, so the pitch
        // delta is positive. This assertion used to read -28f, which is what the inverted pad path
        // produced -- the test was holding the bug in place.
        assertEquals("pitch tracks the other axis", 28f, c.pendingPitch, 0.01f);
        float yaw = c.consumeYaw();
        assertEquals(0f, c.pending, 0f);
        assertEquals(28f, yaw, 0.01f);
    }

    @Test
    public void stickLookIsVelocityNotPosition() {
        LookControl c = new LookControl();
        ControllerState s = new ControllerState.Builder().seq(1)
            .sticks(0f, 0f, 0.5f, 0f)
            .build();
        c.update(s, false, 0.05f);
        assertEquals(0.5f * LookControl.STICK_DEGREES_PER_SECOND * 0.05f, c.pending, 0.01f);
        c.update(s, false, 0.05f);
        assertEquals(
            "and accumulates across reports",
            2 * 0.5f * LookControl.STICK_DEGREES_PER_SECOND * 0.05f,
            c.pending,
            0.01f);
    }

    @Test
    public void centreStickIsIgnored() {
        LookControl c = new LookControl();
        ControllerState s = new ControllerState.Builder().seq(1)
            .sticks(0f, 0f, 0.1f, -0.1f)
            .build();
        c.update(s, false, 0.05f);
        assertEquals(0f, c.pending, 0f);
    }

    @Test
    public void sensitivityCurveMatchesEntityRenderer() {
        // Copied from EntityRenderer: f = sens*0.6+0.2; f2 = f^3 * 8. Checked at the two
        // ends of the slider so a future edit that "simplifies" this fails here.
        assertEquals(1.0f, LookControl.sensitivityScale(0.5f), 0.001f);
        assertEquals(4.096f, LookControl.sensitivityScale(1.0f), 0.001f);
        assertEquals(0.064f, LookControl.sensitivityScale(0.0f), 0.001f);
    }
}
