package com.controllergtnh.triton;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Test;

import com.controllergtnh.api.ControllerState;

/**
 * Backend sequencing: what gets sent, when, and what happens when the device is not there.
 * Time is injected, so none of these tests sleep or flake.
 */
public class TritonBackendTest {

    /** The captured frame with a given button bitmap and a shifted seq. */
    private static String hex(int buttons) {
        byte[] b = ScriptedHidLink.fromHex(TritonProtocolTest.REAL_STATE_FRAME);
        b[1] = (byte) (b[1] + 1);
        b[2] = (byte) (buttons & 0xFF);
        b[3] = (byte) ((buttons >> 8) & 0xFF);
        b[4] = (byte) ((buttons >> 16) & 0xFF);
        b[5] = (byte) ((buttons >> 24) & 0xFF);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < b.length; i++) {
            sb.append(String.format("%02X ", b[i] & 0xFF));
        }
        return sb.toString();
    }

    private static final class FakeClock implements TritonBackend.Clock {

        long now = 1000L;

        @Override
        public long nowMs() {
            return now;
        }

        void advance(long ms) {
            now += ms;
        }
    }

    private ScriptedHidLink link;
    private FakeClock clock;
    private TritonBackend backend;

    @Before
    public void setUp() {
        link = new ScriptedHidLink();
        clock = new FakeClock();
        backend = new TritonBackend(
            link,
            new com.controllergtnh.api.HidLink.Target(
                TritonProtocol.VID,
                TritonProtocol.PID_PUCK,
                "mi_02&col03",
                "slot 1"),
            clock);
    }

    @Test
    public void openTurnsLizardModeOffAndEnablesTheImu() {
        assertTrue(backend.open());
        assertEquals(2, link.featureReports.size());
        assertEquals(TritonProtocol.SETTING_LIZARD_MODE, link.featureReports.get(0)[3] & 0xFF);
        assertEquals(0, link.featureReports.get(0)[4] & 0xFF);
        assertEquals(TritonProtocol.SETTING_IMU_MODE, link.featureReports.get(1)[3] & 0xFF);
        assertTrue(backend.isPresent());
        assertTrue(backend.isImuEnabled());
    }

    @Test
    public void stateIsEmptyUntilTheFirstFrame() {
        backend.open();
        ControllerState s = backend.state();
        assertNotNull(s);
        assertEquals(-1, s.seq);
        backend.poll();
        assertEquals(-1, backend.state().seq); // nothing was queued, nothing invented
    }

    @Test
    public void pollDeliversTheLatestFrame() {
        backend.open();
        link.give(TritonProtocolTest.REAL_STATE_FRAME);
        backend.poll();
        ControllerState s = backend.state();
        assertEquals(204, s.seq);
        assertEquals(0.013f, s.stickLeftX, 0.001f);
        assertEquals(16152 / 32768f * 2f, s.accelZ, 0.0001f);
    }

    @Test
    public void pollIsBoundedSoTheGameThreadCannotStarve() {
        backend.open();
        for (int i = 0; i < TritonBackend.MAX_FRAMES_PER_POLL + 50; i++) {
            link.give(TritonProtocolTest.REAL_STATE_FRAME);
        }
        backend.poll();
        assertTrue("one tick must not drain an unbounded queue", link.queuedReads() > 0);
        assertEquals(
            TritonBackend.MAX_FRAMES_PER_POLL,
            backend.stream()
                .frames());
    }

    @Test
    public void lizardGuardRefreshesOnTheThreeSecondCadence() {
        backend.open();
        int afterOpen = link.featureReports.size();
        clock.advance(TritonProtocol.LIZARD_REFRESH_MS - 1);
        assertTrue(backend.refreshGuard());
        assertEquals("must not chatter just below the interval", afterOpen, link.featureReports.size());
        clock.advance(1);
        assertTrue(backend.refreshGuard());
        assertEquals(afterOpen + 1, link.featureReports.size());
    }

    @Test
    public void hapticsSendImmediatelyThenOnlyOnTheResendCadence() {
        backend.open();
        assertEquals(0, link.outputReports.size());
        backend.setHaptics(0.5f, 0.5f);
        assertEquals(1, link.outputReports.size());
        assertEquals(16383, backend.lastLowSent());

        backend.setHaptics(0.5f, 0.5f);
        assertEquals("same amplitude inside 40 ms must not re-send", 1, link.outputReports.size());

        clock.advance(TritonProtocol.RUMBLE_RESEND_MS);
        backend.setHaptics(0.5f, 0.5f);
        assertEquals("a rumble report decays, so it must be kept alive", 2, link.outputReports.size());
    }

    @Test
    public void stoppingHapticsSendsOneExplicitZero() {
        backend.open();
        backend.setHaptics(1f, 1f);
        assertEquals(32767, link.outputReports.get(0)[4] & 0xFF | ((link.outputReports.get(0)[5] & 0xFF) << 8));
        backend.setHaptics(0f, 0f);
        assertEquals(2, link.outputReports.size());
        byte[] stop = link.outputReports.get(1);
        assertEquals(0x80, stop[0] & 0xFF);
        assertEquals(0, (stop[4] & 0xFF) | ((stop[5] & 0xFF) << 8));
        assertEquals(0, (stop[7] & 0xFF) | ((stop[8] & 0xFF) << 8));
        // Once silent, staying silent must not keep writing frames.
        for (int i = 0; i < 5; i++) {
            clock.advance(100);
            backend.setHaptics(0f, 0f);
        }
        assertEquals(2, link.outputReports.size());
    }

    @Test
    public void emptyPuckSlotIsDetectedFromTheFeatureReportFailure() {
        // Measured: on a Puck the empty slots open fine and reject the feature report with
        // Windows error 31. The caller has to be able to try the next slot quietly.
        link.failFeatureAt = 0;
        assertFalse(backend.open());
        assertTrue(
            String.valueOf(backend.lastOpenFailure())
                .contains("gle=31"));
        assertFalse(backend.isPresent());
    }

    @Test
    public void aNegativeFeatureResultIsAFailure() {
        link.rejectFeatureWith = -1;
        assertFalse(backend.open());
        assertTrue(
            String.valueOf(backend.lastOpenFailure())
                .contains("rc=-1"));
    }

    @Test
    public void successDoesNotDependOnWindowsPaddingLength() {
        // HidP_GetCaps says FeatureReportByteLength=64, so Windows always reports 64 written.
        // hidapi on Linux may report something else for the same successful write, and the
        // controller must not look absent just for that.
        assertTrue(TritonBackend.featureAccepted(64));
        assertTrue(TritonBackend.featureAccepted(63));
        assertTrue(TritonBackend.featureAccepted(0));
        assertFalse(TritonBackend.featureAccepted(-1));
        link.rejectFeatureWith = 63;
        assertTrue(backend.open());
    }

    @Test
    public void aDeadLinkMarksTheBackendAbsent() {
        backend.open();
        link.readResultOverride = -1;
        backend.poll();
        assertFalse(backend.isPresent());
        backend.poll(); // must not throw or resurrect itself
        assertFalse(backend.isPresent());
    }

    @Test
    public void imuFailureDoesNotBlockTheController() {
        link.failFeatureAt = 1; // lizard-off ok, IMU refused
        assertTrue(backend.open());
        assertFalse(backend.isImuEnabled());
        assertTrue(backend.isPresent());
    }

    @Test
    public void aTapInsideOnePollIsLatchedOntoTheSnapshot() {
        // 265 Hz reports against a 20 Hz tick: a button that goes down and up between two
        // polls must still be visible, or fast taps simply vanish.
        backend.open();
        link.give(hex(TritonProtocol.BTN_A));
        link.give(hex(0));
        backend.poll();
        assertEquals(TritonProtocol.BTN_A, backend.state().buttons & TritonProtocol.BTN_A);
        link.give(hex(0));
        backend.poll();
        assertEquals("and it must not latch forever", 0, backend.state().buttons & TritonProtocol.BTN_A);
    }

    @Test
    public void batteryReportIsLandedWithoutDisturbingState() {
        backend.open();
        link.give("43 01 30 00");
        link.give(TritonProtocolTest.REAL_STATE_FRAME);
        backend.poll();
        assertEquals(0x30, backend.batteryLevel());
        assertEquals(1, backend.batteryChargeState());
        assertEquals("a battery report must not overwrite the input snapshot", 204, backend.state().seq);
    }
}
