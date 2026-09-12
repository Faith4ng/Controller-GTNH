package com.controllergtnh.triton;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Framing tests. Each one exists because of something the live link actually did.
 */
public class ReportStreamTest {

    /** The captured frame with a new seq byte. */
    private static byte[] state(int seq) {
        byte[] b = ScriptedHidLink.fromHex(TritonProtocolTest.REAL_STATE_FRAME);
        b[1] = (byte) seq;
        return b;
    }

    private static byte[] concat(byte[] a, byte[] b) {
        byte[] out = new byte[a.length + b.length];
        System.arraycopy(a, 0, out, 0, a.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }

    private static final class Counter implements ReportStream.Sink {

        int frames;
        int stateFrames;
        int undecodable;

        @Override
        public void onReport(TritonProtocol.Frame f) {
            frames++;
            if (f.isState()) {
                stateFrames++;
            }
            if (f.isUndecodable()) {
                undecodable++;
            }
        }
    }

    @Test
    public void plainReportsPassThrough() {
        ReportStream s = new ReportStream();
        Counter c = new Counter();
        s.accept(state(10), 54, true, c);
        s.accept(state(11), 54, true, c);
        s.accept(state(12), 54, true, c);
        assertEquals(3, c.stateFrames);
        assertTrue(s.isWellFramed());
        assertEquals(0, s.seqJumps());
    }

    @Test
    public void coalescedDoubleReportIsSplit() {
        // Measured once in ~5400 reads: one read handing over two state reports.
        ReportStream s = new ReportStream();
        Counter c = new Counter();
        byte[] both = concat(state(20), state(21));
        assertEquals(108, both.length);
        s.accept(both, both.length, true, c);
        assertEquals(2, c.stateFrames);
        assertEquals(1, s.coalescedSplits());
        assertTrue("split frames must stay seq-continuous", s.isWellFramed());
    }

    @Test
    public void unknownReportsNeverBecomeStateFrames() {
        // The regression this guards is subtle and was real: re-tagging an unrecognised
        // report with the previous id produced a frame whose seq was pinned to 0x7B, and it
        // cost two seq jumps each time -- which is exactly the 2:1 ratio found in the logs.
        byte[] mystery = ScriptedHidLink
            .fromHex("7B F6 01 83 00 06 00 06 00 D3 00 06 02 01 C8 FE FC 03 00 00 00 00 00 00");
        ReportStream s = new ReportStream();
        Counter c = new Counter();
        s.accept(state(30), 54, true, c);
        s.accept(mystery, mystery.length, true, c);
        s.accept(state(31), 54, true, c);
        assertEquals(2, c.stateFrames);
        assertEquals(1, c.undecodable);
        assertEquals("unknown id must not break monotonicity", 0, s.seqJumps());
        assertTrue(s.isWellFramed());
        assertEquals(
            Integer.valueOf(1),
            s.unknownIds()
                .get(0x7B));
    }

    @Test
    public void aRealGapIsReportedAsASkip() {
        ReportStream s = new ReportStream();
        Counter c = new Counter();
        s.accept(state(40), 54, true, c);
        s.accept(state(45), 54, true, c); // four frames lost
        assertEquals(1, s.seqJumps());
        assertFalse(s.isWellFramed());
    }

    @Test
    public void seqWrapsAtEightBitsWithoutLookingLikeAGap() {
        ReportStream s = new ReportStream();
        Counter c = new Counter();
        s.accept(state(255), 54, true, c);
        s.accept(state(0), 54, true, c);
        assertEquals(0, s.seqJumps());
    }

    @Test
    public void bufferWithoutIdsIsCountedNotGuessed() {
        ReportStream s = new ReportStream();
        Counter c = new Counter();
        s.accept(state(50), 53, false, c);
        assertEquals(0, c.frames);
        assertEquals(
            Integer.valueOf(1),
            s.unknownIds()
                .get(-1));
    }
}
