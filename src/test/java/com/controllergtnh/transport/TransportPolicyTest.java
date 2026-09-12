package com.controllergtnh.transport;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Pins the loader policy that docs/findings-JNA.md measured. If someone later "simplifies"
 * the delegation order by making JNA child-first, this is where the regression shows up.
 */
public class TransportPolicyTest {

    @Test
    public void contractTypesAlwaysComeFromTheParent() {
        // Otherwise ControllerState from the transport would not be a ControllerState to the
        // game layer, and every instanceof / field read across the seam breaks.
        for (boolean parentHasJna : new boolean[] { true, false }) {
            assertTrue(TransportPolicy.delegateToParent("com.controllergtnh.api.ControllerState", parentHasJna));
            assertTrue(TransportPolicy.delegateToParent("java.lang.String", parentHasJna));
        }
    }

    @Test
    public void jnaIsSharedWhenTheEnvironmentHasOneAndOursOnlyWhenItDoesNot() {
        assertTrue(TransportPolicy.delegateToParent("com.sun.jna.Native", true));
        assertFalse(TransportPolicy.delegateToParent("com.sun.jna.Native", false));
        assertTrue(TransportPolicy.delegateToParent("com.sun.jna.platform.win32.Hid", true));
    }

    @Test
    public void hid4javaIsAlwaysIsolated() {
        for (boolean parentHasJna : new boolean[] { true, false }) {
            assertFalse(TransportPolicy.delegateToParent("org.hid4java.jna.HidApi", parentHasJna));
            assertFalse(TransportPolicy.delegateToParent("org.hid4java.HidServices", parentHasJna));
        }
    }

    @Test
    public void versionFloorMatchesHid4javaPom() {
        // hid4java 0.8.0 declares net.java.dev.jna:jna [5.8.0,)
        assertFalse(TransportPolicy.jnaVersionAcceptable("5.7.0"));
        assertFalse(TransportPolicy.jnaVersionAcceptable("4.5.2"));
        assertTrue(TransportPolicy.jnaVersionAcceptable("5.8.0"));
        assertTrue(TransportPolicy.jnaVersionAcceptable("5.13.0"));
        assertTrue(TransportPolicy.jnaVersionAcceptable("5.16.0"));
        assertTrue(TransportPolicy.jnaVersionAcceptable("10.0.0"));
    }

    @Test
    public void unparsableVersionsAreRejectedRatherThanGuessed() {
        assertFalse(TransportPolicy.jnaVersionAcceptable(null));
        assertFalse(TransportPolicy.jnaVersionAcceptable(""));
        assertFalse(TransportPolicy.jnaVersionAcceptable("5.13.0-SNAPSHOT"));
        assertFalse(TransportPolicy.jnaVersionAcceptable("unknown"));
    }

    @Test
    public void compareHandlesDifferentLengths() {
        assertEquals(0, TransportPolicy.compare("5.13", "5.13.0"));
        assertEquals(1, TransportPolicy.compare("5.13.1", "5.13"));
        assertEquals(-1, TransportPolicy.compare("5.9.0", "5.13.0"));
    }
}
