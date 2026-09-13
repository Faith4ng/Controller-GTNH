package com.controllergtnh.transport.fixtures;

import com.controllergtnh.api.HidLink;
import com.controllergtnh.api.HidLinkFactory;

/**
 * Stands in for a real transport's entry point.
 *
 * <p>
 * Not dead code and not a mock of the loader: the test writes this class's bytecode into a jar
 * at run time and loads it through {@code TransportClassLoader}, which is the only way to prove
 * that a class from the nested loader still satisfies the parent's {@link HidLinkFactory} and
 * can hand back a parent's {@link HidLink}.
 */
public final class FakeFactory implements HidLinkFactory {

    @Override
    public HidLink create() {
        return new FakeLink();
    }

    @Override
    public String transportName() {
        return "fake-nested";
    }
}
