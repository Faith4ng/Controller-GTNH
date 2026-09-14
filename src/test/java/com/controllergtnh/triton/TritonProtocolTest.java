package com.controllergtnh.triton;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Protocol decode/encode tests. The state frame used here is a byte-for-byte capture from a
 * live Puck link on Windows (docs/findings-E2.md), not a synthetic frame, so these
 * assertions are what stand between a refactor and a silently shifted field.
 */
public class TritonProtocolTest {

    /** Captured resting frame: 0x42, seq 204, sticks a hair off centre, quaternion identity. */
    static final String REAL_STATE_FRAME = "42 CC 00 00 00 00 00 00 00 00 AA 01 3B 02 0F 02 11 04"
        + " 00 00 00 00 00 00 00 00 00 00 00 00"
        + " 12 84 5E 1D 42 0D BE 00 18 3F FC FF FF FF 00 00 FF 7F 00 00 00 00 00 00";

    private static TritonProtocol.Frame realFrame() {
        byte[] b = ScriptedHidLink.fromHex(REAL_STATE_FRAME);
        assertEquals("capture must be the measured 54 byte Full MTU", 54, b.length);
        TritonProtocol.Frame f = TritonProtocol.parse(b, b.length);
        assertNotNull(f);
        return f;
    }

    @Test
    public void realFrameDecodesEveryField() {
        TritonProtocol.Frame f = realFrame();
        assertEquals(TritonProtocol.Kind.STATE, f.kind);
        assertEquals(204, f.seq);
        assertEquals(0, f.buttons);
        assertEquals(0, f.triggerLeftRaw);
        assertEquals(426, f.stickLeftXRaw);
        assertEquals(571, f.stickLeftYRaw);
        assertEquals(527, f.stickRightXRaw);
        assertEquals(1041, f.stickRightYRaw);
        assertEquals(492733458L, f.timestampUs);
        assertTrue("Full MTU carries the IMU block", f.hasImu);
        assertEquals(3394, f.accelXRaw);
        assertEquals(190, f.accelYRaw);
        assertEquals(16152, f.accelZRaw);
        assertEquals((short) -4, f.gyroXRaw);
        assertTrue("and the fused quaternion", f.hasQuat);
        assertEquals(32767, f.quatWRaw);
        assertEquals(0, f.quatXRaw);
    }

    @Test
    public void scalingMatchesSdlAndTheMeasuredRestingValues() {
        TritonProtocol.Frame f = realFrame();
        // A resting controller reads about a third of a percent of stick travel and 1 g on Z.
        assertEquals(0.013f, f.toState().stickLeftX, 0.0005f);
        assertEquals(0.9858f, f.toState().accelZ, 0.0005f);
        assertEquals(0.2072f, f.toState().accelX, 0.0005f);
        assertEquals(-0.244f, f.toState().gyroX, 0.002f);
        // Untouched pads land dead centre because the raw value is zero, not because of bias.
        assertEquals(0.5f, f.toState().padLeftX, 0f);
        assertEquals(0.5f, f.toState().padRightY, 0f);
        assertEquals(0f, f.toState().padLeftPressure, 0f);
    }

    @Test
    public void stickYIsNegativeWhenPushedForward() {
        // The controller reports forward as a positive raw value (XInput's sense), while everything
        // in this mod follows the mouse-like sense where forward is negative.
        assertEquals(-1f, TritonProtocol.stickY((short) 0x7FFF), 0.001f);
        assertEquals(1f, TritonProtocol.stickY((short) 0x8000), 0.001f);

        // Testing the helper alone would have missed the first attempt at this fix, where the
        // helper was added and the call site was not. So drive it through a real frame too.
        byte[] pushedForward = ScriptedHidLink.fromHex(REAL_STATE_FRAME);
        pushedForward[12] = (byte) 0xFF;
        pushedForward[13] = 0x7F; // stickLeftY := 0x7FFF, full forward
        TritonProtocol.Frame f = TritonProtocol.parse(pushedForward, pushedForward.length);
        assertNotNull(f);
        assertEquals(-1f, f.toState().stickLeftY, 0.001f);
        assertEquals("X is untouched by the Y flip", 0.013f, f.toState().stickLeftX, 0.0005f);
    }

    @Test
    public void quaternionIsQ15NotTheCommunityFourteenBitScale() {
        // Measured: identity rotation arrives as W = 0x7FFF. Under a 14-bit scale that would
        // be 2.0, which is not a unit quaternion.
        assertEquals(1.0f, TritonProtocol.quatUnit((short) 0x7FFF), 0.001f);
    }

    @Test
    public void triggersAreNotCentred() {
        assertEquals(0f, TritonProtocol.trigger((short) 0), 0f);
        assertEquals(0.5f, TritonProtocol.trigger((short) 16384), 0.001f);
        assertEquals(1f, TritonProtocol.trigger((short) 32767), 0.001f);
    }

    @Test
    public void padScaling() {
        assertEquals(0.5f, TritonProtocol.padX((short) 0), 0f);
        assertEquals(1f, TritonProtocol.padY((short) -32768), 0f);
        assertEquals(-1f, TritonProtocol.stick((short) -32768), 0f);
    }

    @Test
    public void noQuatVariantIsTheSameFrameTruncated() {
        // TritonMTUFull_t extends TritonMTUNoQuat_t, so cutting the capture to 46 bytes is a
        // valid NoQuat report: every shared field must decode identically.
        byte[] full = ScriptedHidLink.fromHex(REAL_STATE_FRAME);
        byte[] noQuat = new byte[1 + TritonProtocol.PAYLOAD_LEN_STATE];
        System.arraycopy(full, 0, noQuat, 0, noQuat.length);
        TritonProtocol.Frame f = TritonProtocol.parse(noQuat, noQuat.length);
        assertEquals(204, f.seq);
        assertEquals(492733458L, f.timestampUs);
        assertEquals(16152, f.accelZRaw);
        assertFalse("and no quaternion is invented from missing bytes", f.hasQuat);
    }

    @Test
    public void timestampVariantShiftsPadsByTwoBytes() {
        // 0x47 inserts a 16 bit trackpad timestamp before the pads and shrinks the IMU
        // timestamp to 16 bits of 32us. Build one and check the pads still land in the pads.
        byte[] b = new byte[1 + TritonProtocol.PAYLOAD_LEN_STATE_TS];
        b[0] = (byte) TritonProtocol.RPT_STATE_TIMESTAMP;
        b[1] = 7; // seq
        b[2] = 0;
        b[6] = 0;
        b[8] = 0;
        b[10] = 0x00;
        b[11] = 0x40; // stickLeftX = 16384
        b[12] = 0;
        b[18] = 0x11;
        b[19] = 0x22; // trackpad timestamp, must be skipped
        b[20] = (byte) 0xAA;
        b[21] = 0x01; // padLeftX = 426
        b[22] = 0;
        b[23] = 0;
        b[24] = 0;
        b[25] = 0; // padLeft pressure, untouched
        b[32] = 0x20;
        b[33] = 0x4E; // imu ts = 20000 units of 32us
        TritonProtocol.Frame f = TritonProtocol.parse(b, b.length);
        assertEquals(TritonProtocol.Kind.STATE_TIMESTAMP, f.kind);
        assertEquals(7, f.seq);
        assertEquals(16384, f.stickLeftXRaw);
        assertEquals(426, f.padLeftXRaw);
        assertEquals(20000L * 32L, f.timestampUs);
    }

    @Test
    public void batteryReport() {
        byte[] b = ScriptedHidLink.fromHex("43 01 31 00");
        TritonProtocol.Frame f = TritonProtocol.parse(b, b.length);
        assertEquals(TritonProtocol.Kind.BATTERY, f.kind);
        assertEquals(1, f.batteryChargeState); // discharging, as measured
        assertEquals(0x31, f.batteryLevel); // 49 %, as measured
    }

    @Test
    public void unnamedReportsAreUndecodableRatherThanGuessed() {
        // Both of these are real traffic on the Puck link that upstream SDL does not define.
        byte[] s7b = ScriptedHidLink.fromHex("7B F6 01 83 00 06 00 06 00 D3 00 06 02 01 C8 FE FC 03 00 00 00 00 00 00");
        byte[] s44 = ScriptedHidLink.fromHex("44 01 02 00 00 00 00 00 00 00 70 01 90 02 75 FE D3 01 08 5E 28 2F 00 00");
        assertEquals(TritonProtocol.Kind.UNDECODABLE, TritonProtocol.parse(s7b, s7b.length).kind);
        assertEquals(TritonProtocol.Kind.UNDECODABLE, TritonProtocol.parse(s44, s44.length).kind);
        assertFalse(TritonProtocol.isDecodableReport(0x7B));
        assertFalse(TritonProtocol.isDecodableReport(0x44));
    }

    @Test
    public void truncatedAndEmptyBuffersDoNotThrow() {
        byte[] tiny = new byte[] { 0x42, 0x01, 0x02 };
        assertEquals(TritonProtocol.Kind.UNDECODABLE, TritonProtocol.parse(tiny, tiny.length).kind);
        assertEquals(TritonProtocol.Kind.UNDECODABLE, TritonProtocol.parse(new byte[0], 0).kind);
        assertEquals(TritonProtocol.Kind.UNDECODABLE, TritonProtocol.parse(null, 0).kind);
    }

    @Test
    public void parseNeverMutatesTheBuffer() {
        byte[] b = ScriptedHidLink.fromHex(REAL_STATE_FRAME);
        byte[] before = b.clone();
        TritonProtocol.Frame f = TritonProtocol.parse(b, b.length);
        assertEquals("payload excludes the id byte", 53, f.payloadLength);
        for (int i = 0; i < b.length; i++) {
            assertEquals("byte " + i + " must be untouched", before[i], b[i]);
        }
    }

    @Test
    public void lizardModeFeatureReportLayout() {
        byte[] b = TritonProtocol.disableLizardMode();
        assertEquals(64, b.length);
        assertEquals(0x01, b[0] & 0xFF);
        assertEquals(0x87, b[1] & 0xFF);
        assertEquals(3, b[2] & 0xFF);
        assertEquals(TritonProtocol.SETTING_LIZARD_MODE, b[3] & 0xFF);
        assertEquals(0, b[4] & 0xFF);
        // IMU needs its own setting: lizard-off alone does not start the stream.
        byte[] imu = TritonProtocol.enableImu();
        assertEquals(TritonProtocol.SETTING_IMU_MODE, imu[3] & 0xFF);
        assertEquals(0x18, (imu[4] & 0xFF) | ((imu[5] & 0xFF) << 8));
    }

    @Test
    public void rumbleReportLayout() {
        byte[] b = TritonProtocol.rumble(0x1234, 0x5678);
        assertEquals(10, b.length);
        assertEquals(0x80, b[0] & 0xFF);
        assertEquals(0, b[1] & 0xFF);
        assertEquals(0x1234, (b[4] & 0xFF) | ((b[5] & 0xFF) << 8));
        assertEquals(0x5678, (b[7] & 0xFF) | ((b[8] & 0xFF) << 8));
        assertEquals(0, b[6]);
        assertEquals(0, b[9]);
    }

    @Test
    public void hapticAmplitudesClampIntoRange() {
        assertEquals(32767, TritonProtocol.scaleHaptic(1f));
        assertEquals(0, TritonProtocol.scaleHaptic(0f));
        assertEquals(0, TritonProtocol.scaleHaptic(-5f));
        assertEquals(32767, TritonProtocol.scaleHaptic(9f));
        assertEquals(16383, TritonProtocol.scaleHaptic(0.5f));
    }
}
