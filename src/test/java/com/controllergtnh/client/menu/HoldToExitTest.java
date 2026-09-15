package com.controllergtnh.client.menu;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class HoldToExitTest {

    @Test
    public void doesNotCompleteBeforeHoldDuration() {
        HoldToExit hold = new HoldToExit(3000L);

        assertFalse(hold.update(true, 1000L));
        assertFalse(hold.update(true, 3999L));
    }

    @Test
    public void completesAtDurationAndOnlyOnceWhileHeld() {
        HoldToExit hold = new HoldToExit(3000L);

        assertFalse(hold.update(true, 1000L));
        assertTrue(hold.update(true, 4000L));
        assertFalse(hold.update(true, 4500L));
    }

    @Test
    public void releaseStartsAnewHold() {
        HoldToExit hold = new HoldToExit(3000L);

        assertFalse(hold.update(true, 1000L));
        assertTrue(hold.update(true, 4000L));
        assertFalse(hold.update(false, 4001L));
        assertFalse(hold.update(true, 5000L));
        assertFalse(hold.update(true, 7999L));
        assertTrue(hold.update(true, 8000L));
    }

    @Test
    public void progressIsZeroHalfAndOne() {
        HoldToExit hold = new HoldToExit(3000L);

        assertEquals(0f, hold.progress(1000L), 0f);
        assertFalse(hold.update(true, 1000L));
        assertEquals(0f, hold.progress(1000L), 0f);
        assertEquals(0.5f, hold.progress(2500L), 0.0001f);
        assertEquals(1f, hold.progress(4000L), 0f);
        assertFalse(hold.update(false, 4001L));
        assertEquals(0f, hold.progress(4001L), 0f);
    }
}
