package com.controllergtnh.transport.hid4java;

import com.controllergtnh.api.HidLink;
import com.controllergtnh.api.HidLinkFactory;

/**
 * Entry point TransportClassLoader looks for by name.
 *
 * <p>
 * It implements {@link HidLinkFactory} from the mod jar rather than anything from this jar, which
 * is what makes the seam work: the loader can cast what this returns to its own interface type
 * without reflection afterwards.
 */
public final class Hid4JavaLinkFactory implements HidLinkFactory {

    @Override
    public HidLink create() {
        return new Hid4JavaLink();
    }

    @Override
    public String transportName() {
        return "hid4java-0.8.0";
    }
}
