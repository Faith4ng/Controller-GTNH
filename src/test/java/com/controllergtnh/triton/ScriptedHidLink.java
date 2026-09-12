package com.controllergtnh.triton;

import java.util.ArrayList;
import java.util.List;

import com.controllergtnh.api.HidLink;

/**
 * A {@link HidLink} that replays scripted buffers and records everything the backend sends.
 * Lets the protocol, framing and firmware-timing rules run under plain JUnit.
 */
public final class ScriptedHidLink implements HidLink {

    /** Reads queued for the next calls, one entry per read() return. */
    private final List<byte[]> pending = new ArrayList<byte[]>();

    public final List<byte[]> featureReports = new ArrayList<byte[]>();
    public final List<byte[]> outputReports = new ArrayList<byte[]>();
    /** Index into featureReports that the next send should fail at, or -1 for none. */
    public int failFeatureAt = -1;
    public int failOpenAt = -1;
    public String openFailureMessage = "CreateFile failed, gle=31";
    public int readResultOverride = 0; // 0 = off, otherwise returned from every read
    /** If non-zero, feature sends "succeed" with this byte count instead of the real one. */
    public int rejectFeatureWith = 0;
    private int sends, opens;
    private boolean opened;

    @Override
    public String name() {
        return "scripted";
    }

    @Override
    public List<Target> enumerate(int vendorId) {
        List<Target> out = new ArrayList<Target>();
        out.add(new Target(vendorId, TritonProtocol.PID_PUCK, "mi_02&col03", "slot 1"));
        return out;
    }

    @Override
    public void open(Target target) throws Exception {
        if (failOpenAt >= 0 && opens == failOpenAt) {
            opens++;
            throw new Exception(openFailureMessage);
        }
        opens++;
        opened = true;
    }

    @Override
    public void close() {
        opened = false;
    }

    public boolean isOpened() {
        return opened;
    }

    @Override
    public int sendFeatureReport(byte[] buf) throws Exception {
        if (failFeatureAt >= 0 && sends == failFeatureAt) {
            sends++;
            throw new Exception("HidD_SetFeature failed, gle=31");
        }
        sends++;
        featureReports.add(copy(buf));
        return rejectFeatureWith != 0 ? rejectFeatureWith : buf.length;
    }

    @Override
    public int sendOutputReport(byte[] buf) throws Exception {
        outputReports.add(copy(buf));
        return buf.length;
    }

    @Override
    public int read(byte[] buf, int timeoutMs) throws Exception {
        if (readResultOverride != 0) {
            return readResultOverride;
        }
        if (pending.isEmpty()) {
            return 0;
        }
        byte[] next = pending.remove(0);
        System.arraycopy(next, 0, buf, 0, next.length);
        return next.length;
    }

    /** Queue one report exactly as the OS would hand it over. */
    public ScriptedHidLink give(String hexReport) {
        pending.add(fromHex(hexReport));
        return this;
    }

    public int queuedReads() {
        return pending.size();
    }

    private static byte[] copy(byte[] b) {
        byte[] out = new byte[b.length];
        System.arraycopy(b, 0, out, 0, b.length);
        return out;
    }

    public static byte[] fromHex(String hex) {
        String[] parts = hex.trim()
            .split("\\s+");
        byte[] out = new byte[parts.length];
        for (int i = 0; i < parts.length; i++) {
            out[i] = (byte) Integer.parseInt(parts[i], 16);
        }
        return out;
    }
}
