package com.controllergtnh.client;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import com.controllergtnh.api.ControllerState;
import com.controllergtnh.triton.TritonProtocol;

/**
 * Trackpad gesture rules and right-stick camera response. LookControl stays pure math so both paths
 * can be checked without Minecraft classes.
 */
public class LookControlTest {

    private static final double BALANCED_STICK_SPEED = 220.0;
    private static final double BALANCED_STICK_DEADZONE = 0.15;
    private static final double BALANCED_STICK_CURVE = 1.5;
    private static final double BALANCED_VERTICAL_RATIO = 0.85;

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

    private static void update(LookControl control, ControllerState state, boolean preferPad, float seconds) {
        update(
            control,
            state,
            preferPad,
            seconds,
            BALANCED_STICK_SPEED,
            BALANCED_STICK_DEADZONE,
            BALANCED_STICK_CURVE,
            BALANCED_VERTICAL_RATIO);
    }

    private static void update(LookControl control, ControllerState state, boolean preferPad, float seconds,
        double speed, double deadzone, double curve, double verticalRatio) {
        control.update(state, preferPad, seconds, speed, deadzone, curve, verticalRatio);
    }

    @Test
    public void stickTakesOverWhenNoFingerIsOnThePad() {
        LookControl c = new LookControl();
        // preferPad is on, but nothing is touching the pad: the stick has to work anyway.
        update(c, stick(1f, 0f), true, 0.05f);
        assertTrue(c.pending > 0f);
    }

    @Test
    public void aFingerOnThePadSilencesTheStick() {
        LookControl c = new LookControl();
        ControllerState both = new ControllerState.Builder().seq(1)
            .buttons(TritonProtocol.BTN_TOUCH_RIGHT_PAD)
            .sticks(0f, 0f, 1f, 0f)
            .padRight(0.5f, 0.5f, 0.3f)
            .build();
        update(c, both, true, 0.05f);
        assertEquals("seeding the touch moves nothing, and the stick must not slip through", 0f, c.pending, 0f);
    }

    @Test
    public void stickDeadzoneIncludesItsBoundary() {
        LookControl c = new LookControl();
        update(c, stick(0.1f, -0.1f), false, 1f); // magnitude is inside 0.15
        assertEquals(0f, c.consumeYaw(), 0f);
        assertEquals(0f, c.consumePitch(), 0f);

        update(c, stick((float) BALANCED_STICK_DEADZONE, 0f), false, 1f);
        assertEquals("exactly at the deadzone must remain still", 0f, c.consumeYaw(), 0f);
        assertEquals(0f, c.consumePitch(), 0f);
    }

    @Test
    public void stickResponseStartsSmoothlyOutsideDeadzone() {
        LookControl c = new LookControl();
        update(c, stick(0.1501f, 0f), false, 1f);
        float effectiveDegrees = c.consumeYaw() * LookControl.ENTITY_ANGLE_SCALE;
        assertTrue("movement just outside the deadzone must be non-zero", effectiveDegrees > 0f);
        assertTrue("scaled remapping must avoid a raw 0.15-speed jump", effectiveDegrees < 0.01f);
    }

    @Test
    public void fullHorizontalStickProducesConfiguredEffectiveSpeed() {
        LookControl c = new LookControl();
        update(c, stick(1f, 0f), false, 1f);
        float inputUnits = c.consumeYaw();
        assertEquals(220f / LookControl.ENTITY_ANGLE_SCALE, inputUnits, 0.01f);
        assertEquals(220f, inputUnits * LookControl.ENTITY_ANGLE_SCALE, 0.01f);
    }

    @Test
    public void fullVerticalStickUsesVerticalRatio() {
        LookControl c = new LookControl();
        update(c, stick(0f, -1f), false, 1f);
        float effectiveDegrees = c.consumePitch() * LookControl.ENTITY_ANGLE_SCALE;
        assertEquals(220f * 0.85f, effectiveDegrees, 0.01f);
    }

    @Test
    public void diagonalStickIsNormalisedBeforeSpeedIsApplied() {
        LookControl c = new LookControl();
        float diagonal = 0.70710677f;
        // Triton Y is screen-style, so negative Y means the positive pitch direction.
        update(c, stick(diagonal, -diagonal), false, 1f);
        double effectiveYaw = c.consumeYaw() * LookControl.ENTITY_ANGLE_SCALE;
        double effectivePitch = c.consumePitch() * LookControl.ENTITY_ANGLE_SCALE;
        double combinedSpeed = Math.sqrt(effectiveYaw * effectiveYaw + effectivePitch * effectivePitch);
        assertTrue("diagonal input must not gain sqrt(2) speed", combinedSpeed <= 220.01);
    }

    @Test
    public void halfStickUsesScaledRadialCurve() {
        LookControl c = new LookControl();
        update(c, stick(0.5f, 0f), false, 1f);
        double scaled = (0.5 - BALANCED_STICK_DEADZONE) / (1.0 - BALANCED_STICK_DEADZONE);
        double expectedDegrees = Math.pow(scaled, BALANCED_STICK_CURVE) * BALANCED_STICK_SPEED;
        assertEquals(expectedDegrees, c.consumeYaw() * LookControl.ENTITY_ANGLE_SCALE, 0.01);
    }

    @Test
    public void movingTheStickBackToCentreStopsTheCamera() {
        LookControl c = new LookControl();
        update(c, stick(0f, 1f), true, 0.05f);
        c.consumePitch();
        update(c, stick(0f, 0.05f), true, 0.05f);
        assertEquals(0f, c.pendingPitch, 0.001f);
    }

    @Test
    public void theFirmwareReturningToCentreDoesNotSweepTheCameraBack() {
        LookControl c = new LookControl();
        update(c, pad(0.9f, 0.55f, true), true, 0.05f);
        update(c, pad(0.72f, 0.55f, true), true, 0.05f);
        float afterSweep = c.pending;
        assertEquals(-0.18f * LookControl.DEGREES_PER_SWEEP, afterSweep, 0.01f);
        update(c, pad(0.5f, 0.5f, true), true, 0.05f);
        assertEquals("returning to centre must not move the camera", afterSweep, c.pending, 0.001f);
    }

    @Test
    public void fingerNoiseIsIgnored() {
        LookControl c = new LookControl();
        update(c, pad(0.7f, 0.5f, true), true, 0.05f);
        update(c, pad(0.71f, 0.5f, true), true, 0.05f);
        float afterRealMove = c.pending;
        update(c, pad(0.7115f, 0.5f, true), true, 0.05f);
        assertEquals(afterRealMove, c.pending, 0.0001f);
    }

    @Test
    public void pushingTheStickForwardLooksUp() {
        LookControl c = new LookControl();
        update(c, stick(0f, -0.8f), false, 0.05f);
        assertTrue("forward on the stick must look up", c.pendingPitch > 0f);
    }

    @Test
    public void pushingThePadForwardLooksUpToo() {
        LookControl c = new LookControl();
        update(c, pad(0.5f, 0.6f, true), true, 0.05f);
        update(c, pad(0.5f, 0.5f, true), true, 0.05f);
        assertTrue("forward on the pad must look up, like forward on the stick", c.pendingPitch > 0f);
    }

    @Test
    public void bothInputsAgreeOnLeftAndRight() {
        LookControl padLook = new LookControl();
        update(padLook, pad(0.5f, 0.5f, true), true, 0.05f);
        update(padLook, pad(0.6f, 0.5f, true), true, 0.05f);

        LookControl stickLook = new LookControl();
        update(stickLook, stick(0.8f, 0f), false, 0.05f);

        assertTrue("pad right must turn right", padLook.pending > 0f);
        assertTrue("stick right must turn the same way", stickLook.pending > 0f);
    }

    @Test
    public void firstFrameOfAGestureMovesNothing() {
        LookControl c = new LookControl();
        update(c, pad(0.9f, 0.9f, true), true, 0.05f);
        assertEquals("seeding a finger down must not snap the camera", 0f, c.pending, 0f);
    }

    @Test
    public void sweepAccumulatesSameInputUnitsRegardlessOfStickSettings() {
        LookControl c = new LookControl();
        update(c, pad(0.5f, 0.5f, true), true, 0.05f, 30.0, 0.5, 3.0, 0.25);
        update(c, pad(0.6f, 0.5f, true), true, 0.05f, 600.0, 0.0, 1.0, 1.5);
        assertEquals(0.1f * LookControl.DEGREES_PER_SWEEP, c.pending, 0.01f);
    }

    @Test
    public void liftingAndRetouchingDoesNotSnap() {
        LookControl c = new LookControl();
        update(c, pad(0.1f, 0.5f, true), true, 0.05f);
        update(c, pad(0.2f, 0.5f, true), true, 0.05f);
        float afterSweep = c.pending;
        update(c, pad(0.5f, 0.5f, false), true, 0.05f);
        update(c, pad(0.95f, 0.2f, true), true, 0.05f);
        assertEquals("the second gesture must start from its own seed", afterSweep, c.pending, 0.001f);
    }

    @Test
    public void implausibleJumpIsDropped() {
        LookControl c = new LookControl();
        update(c, pad(0.05f, 0.5f, true), true, 0.05f);
        update(c, pad(0.95f, 0.5f, true), true, 0.05f);
        assertEquals(0f, c.pending, 0f);
    }

    @Test
    public void consumeEmptiesTheBuffer() {
        LookControl c = new LookControl();
        update(c, pad(0.5f, 0.5f, true), true, 0.05f);
        update(c, pad(0.6f, 0.4f, true), true, 0.05f);
        assertEquals("pitch tracks the other axis", 28f, c.pendingPitch, 0.01f);
        float yaw = c.consumeYaw();
        assertEquals(0f, c.pending, 0f);
        assertEquals(28f, yaw, 0.01f);
    }

    @Test
    public void stickLookIsIndependentOfFrameDuration() {
        LookControl oneFrame = new LookControl();
        update(oneFrame, stick(0.5f, 0f), false, 1f);

        LookControl tenFrames = new LookControl();
        for (int i = 0; i < 10; i++) {
            update(tenFrames, stick(0.5f, 0f), false, 0.1f);
        }

        assertEquals(oneFrame.consumeYaw(), tenFrames.consumeYaw(), 0.02f);
    }

    @Test
    public void centreStickIsIgnored() {
        LookControl c = new LookControl();
        update(c, stick(0.1f, -0.1f), false, 0.05f);
        assertEquals(0f, c.pending, 0f);
        assertEquals(0f, c.pendingPitch, 0f);
    }

    @Test
    public void sensitivityCurveMatchesEntityRenderer() {
        assertEquals(1.0f, LookControl.sensitivityScale(0.5f), 0.001f);
        assertEquals(4.096f, LookControl.sensitivityScale(1.0f), 0.001f);
        assertEquals(0.064f, LookControl.sensitivityScale(0.0f), 0.001f);
    }
}
