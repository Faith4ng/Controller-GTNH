package com.controllergtnh.transport.fixtures;

import java.util.Collections;
import java.util.List;

import com.controllergtnh.api.HidLink;

/** See {@link FakeFactory}: shipped into a jar at test time, never on the main classpath. */
public final class FakeLink implements HidLink {

    @Override
    public String name() {
        return "fake-nested";
    }

    @Override
    public List<Target> enumerate(int vendorId) {
        return Collections.emptyList();
    }

    @Override
    public void open(Target target) {}

    @Override
    public void close() {}

    @Override
    public int read(byte[] buf, int timeoutMs) {
        return 0;
    }

    @Override
    public int sendFeatureReport(byte[] buf) {
        return buf.length;
    }

    @Override
    public int sendOutputReport(byte[] buf) {
        return buf.length;
    }
}
