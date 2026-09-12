package com.controllergtnh.triton;

import java.util.Map;
import java.util.TreeMap;

/**
 * Turns raw HID reads into individual reports.
 *
 * <p>
 * It exists for two measured quirks of the Puck link, and it is the one place allowed to
 * reason about framing:
 * <ul>
 * <li><b>Coalescing.</b> A single read has been observed returning 108 bytes, i.e. two
 * 54 byte state reports back to back. Rare (one in roughly 5400 reads) but silently
 * lossy if ignored.</li>
 * <li><b>Unknown ids.</b> The link streams ids we cannot name (0x44, 0x7B). They are
 * counted and dropped. They are never re-tagged with the last known id -- that is how
 * the probe generated frames whose seq was pinned at 123 and whose gyro read over a
 * thousand deg/s (docs/findings-E2.md S3.2).</li>
 * </ul>
 *
 * <p>
 * Not thread safe; a backend owns exactly one instance and drives it from its poll loop.
 */
public final class ReportStream {

    /** Callback for each decoded report. */
    public interface Sink {

        void onReport(TritonProtocol.Frame frame);
    }

    private static final int STATE_REPORT_LEN = TritonProtocol.REPORT_LEN_STATE;

    private final byte[] scratch = new byte[STATE_REPORT_LEN];

    private long totalReads;
    private long coalescedSplits;
    private long frames;
    private long seqInOrder;
    private long seqDuplicate;
    private long seqJump;
    private int lastSeq = -1;
    private final Map<Integer, Integer> unknownIds = new TreeMap<Integer, Integer>();
    private final Map<Integer, Integer> readLengths = new TreeMap<Integer, Integer>();

    /**
     * Feed one buffer as returned by {@code HidLink.read}.
     *
     * @param reportIdIncluded whether the buffer starts with a report id; when false the
     *                         chunk is skipped rather than guessed at, because this device's collections
     *                         carry the id and inventing one corrupts the frame.
     */
    public void accept(byte[] buf, int len, boolean reportIdIncluded, Sink sink) {
        if (len <= 0) {
            return;
        }
        totalReads++;
        readLengths.merge(len, 1, Integer::sum);
        if (!reportIdIncluded) {
            // No id and no safe way to recover it on this link: count and drop.
            unknownIds.merge(-1, 1, Integer::sum);
            return;
        }
        boolean split = len > STATE_REPORT_LEN && len % STATE_REPORT_LEN == 0;
        if (split) {
            coalescedSplits++;
        }
        int stride = split ? STATE_REPORT_LEN : len;
        for (int off = 0; off + stride <= len; off += stride) {
            byte[] b;
            if (split) {
                System.arraycopy(buf, off, scratch, 0, stride);
                b = scratch;
            } else {
                b = buf;
            }
            TritonProtocol.Frame f = TritonProtocol.parse(b, stride);
            frames++;
            if (f.kind == TritonProtocol.Kind.UNDECODABLE) {
                unknownIds.merge(f.reportId, 1, Integer::sum);
            }
            if (f.isState()) {
                trackSeq(f.seq);
            }
            if (sink != null) {
                sink.onReport(f);
            }
        }
    }

    private void trackSeq(int seq) {
        if (seq < 0) {
            return;
        }
        if (lastSeq >= 0) {
            int delta = (seq - lastSeq) & 0xFF;
            if (delta == 1) {
                seqInOrder++;
            } else if (delta == 0) {
                seqDuplicate++;
            } else {
                seqJump++;
            }
        }
        lastSeq = seq;
    }

    /**
     * A live Triton link increments seq by exactly one per state frame, so a non-zero jump
     * count means we are mis-framing, not that the controller is odd. The Puck measures
     * around 265 Hz, so a stalled read count is also worth surfacing.
     */
    public boolean isWellFramed() {
        return seqJump == 0;
    }

    public long frames() {
        return frames;
    }

    public long coalescedSplits() {
        return coalescedSplits;
    }

    public Map<Integer, Integer> unknownIds() {
        return unknownIds;
    }

    public long seqJumps() {
        return seqJump;
    }

    public String diagnostics() {
        return "reads=" + totalReads
            + " frames="
            + frames
            + " coalesced="
            + coalescedSplits
            + " seq(+1/dup/jump)="
            + seqInOrder
            + "/"
            + seqDuplicate
            + "/"
            + seqJump
            + " unknown="
            + unknownIds
            + " lengths="
            + readLengths;
    }
}
