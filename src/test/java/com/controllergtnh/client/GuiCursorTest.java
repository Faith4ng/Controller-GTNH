package com.controllergtnh.client;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * The pointer's arithmetic, including the conversions that keep "where it is drawn" and "where a
 * click lands" the same point. The inverse pair is worth pinning: getting one of them wrong makes
 * the controller click somewhere the player is not looking, which reads as a broken mod rather than
 * as an off-by-one.
 */
public class GuiCursorTest {

    @Test
    public void aNearbyTargetPullsTheCursorTowardsIt() {
        GuiCursor c = new GuiCursor();
        c.centre(200, 100);
        int before = c.x();
        // Close enough that one frame of pull moves it a whole pixel: at the edge of the ring the
        // pull is deliberately near zero, so a distant target would round away to no movement at
        // all and this would pass for the wrong reason.
        assertTrue("target should be in range", c.pullTowards(105f, 50f, 26f, 90f, 0.05f, 200, 100));
        assertTrue("a target to the right pulls the cursor right", c.x() > before);
    }

    @Test
    public void aDistantTargetIsIgnored() {
        GuiCursor c = new GuiCursor();
        c.centre(200, 100);
        int before = c.x();
        assertFalse(c.pullTowards(500f, 50f, 26f, 90f, 0.05f, 200, 100));
        assertEquals("the cursor must not move on its own", before, c.x());
    }

    /**
     * The pull has to be an assist rather than a takeover: at point blank range, with absurd strength
     * and a whole second of time, the cursor lands exactly on the target instead of sailing past it
     * and oscillating around it.
     */
    @Test
    public void thePullNeverOvershootsTheTarget() {
        GuiCursor c = new GuiCursor();
        c.centre(200, 100);
        c.pullTowards(101.5f, 49.5f, 26f, 100000f, 1f, 200, 100);
        assertEquals(102, c.x());
        assertEquals(50, c.y());
    }

    @Test
    public void thePullStopsAtTheCentreInsteadOfJittering() {
        GuiCursor c = new GuiCursor();
        c.centre(200, 100);
        c.set(100f, 50f, 200, 100);
        assertFalse(
            "already on the target, so there is nothing to pull",
            c.pullTowards(100f, 50f, 26f, 90f, 0.05f, 200, 100));
    }

    @Test
    public void centringLandsInTheMiddle() {
        GuiCursor c = new GuiCursor();
        c.centre(320, 240);
        assertEquals(160, c.x());
        assertEquals(120, c.y());
        assertTrue(c.isPlaced());
    }

    @Test
    public void movementIsClampedToTheScreen() {
        GuiCursor c = new GuiCursor();
        c.centre(320, 240);
        c.move(-1000f, -1000f, 320, 240);
        assertEquals(0, c.x());
        assertEquals(0, c.y());
        c.move(1000f, 1000f, 320, 240);
        assertEquals(319, c.x());
        assertEquals(239, c.y());
    }

    @Test
    public void forgetMeansNotYetPlaced() {
        GuiCursor c = new GuiCursor();
        assertFalse(c.isPlaced());
        c.centre(100, 100);
        c.forget();
        assertFalse(c.isPlaced());
    }

    @Test
    public void windowAndGuiCoordinatesAreInverses() {
        // 320x240 GUI inside a 1280x720 window, the same 4x scale Minecraft uses at that size.
        assertEquals(640, GuiCursor.toWindowX(160, 320, 1280));
        assertEquals(357, GuiCursor.toWindowY(120, 240, 720));
        assertEquals(160f, GuiCursor.fromWindowX(640, 320, 1280), 0.001f);
        assertEquals(120f, GuiCursor.fromWindowY(357, 240, 720), 0.001f);
    }

    @Test
    public void windowYIsFlippedBecauseWindowCoordinatesGrowUpwards() {
        // 240 GUI rows inside 720 window pixels: 3 px per row. GUI row 0 is the top of the screen,
        // i.e. the large window y; GUI row 239 is the bottom, i.e. window y 0.
        assertEquals(717, GuiCursor.toWindowY(0, 240, 720));
        assertEquals(0, GuiCursor.toWindowY(239, 240, 720));
        assertEquals(0f, GuiCursor.fromWindowY(717, 240, 720), 0.001f);
        assertEquals(239f, GuiCursor.fromWindowY(0, 240, 720), 0.001f);
    }

    @Test
    public void theConversionItselfDoesNotClampSoTheCallerMustDecide() {
        // Window y 719 is the very top pixel, half a GUI row above row 0, so the raw inverse is
        // slightly negative. GuiCursor.set clamps, which is what the navigator relies on when it
        // adopts the real mouse position.
        assertTrue(GuiCursor.fromWindowY(719, 240, 720) < 0f);
        GuiCursor c = new GuiCursor();
        c.set(GuiCursor.fromWindowX(0, 320, 1280), GuiCursor.fromWindowY(719, 240, 720), 320, 240);
        assertEquals(0, c.y());
    }

    @Test
    public void degenerateSizesDoNotDivideByZero() {
        // Called before the window has a size, e.g. during startup, these must not throw.
        assertEquals(0, GuiCursor.toWindowX(10, 0, 0));
        assertEquals(0, GuiCursor.toWindowY(10, 0, 0));
        assertEquals(0f, GuiCursor.fromWindowX(10, 0, 0), 0f);
        assertEquals(0f, GuiCursor.fromWindowY(10, 0, 0), 0f);
    }

    @Test
    public void adoptedPointerIsClampedToo() {
        GuiCursor c = new GuiCursor();
        c.set(-50f, 9999f, 320, 240);
        assertEquals(0, c.x());
        assertEquals(239, c.y());
    }
}
