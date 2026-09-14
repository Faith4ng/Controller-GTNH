package com.controllergtnh.client;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

import com.controllergtnh.client.GuiFocus.Target;

/**
 * The rules that decide where focus goes. Worth testing directly: every one of these is a rule a
 * player will feel the moment it is wrong, and none of them can be checked by looking at a screen
 * once.
 */
public class GuiFocusTest {

    /** A row of three sixteen-pixel slots starting at (10, 20), the way a container lays them out. */
    private static List<Target> rowOfThree() {
        List<Target> list = new ArrayList<Target>();
        list.add(new Target(10f, 20f, 16f, 16f, "a"));
        list.add(new Target(28f, 20f, 16f, 16f, "b"));
        list.add(new Target(46f, 20f, 16f, 16f, "c"));
        return list;
    }

    @Test
    public void aNudgeRightPicksTheNextThingOver() {
        List<Target> row = rowOfThree();
        Target from = row.get(0);
        Target next = GuiFocus.next(row, from.centreX(), from.centreY(), GuiFocus.RIGHT);
        assertSame("should land on the middle slot, not skip to the last", row.get(1), next);
    }

    @Test
    public void aNudgeUpDoesNotJumpSideways() {
        List<Target> targets = new ArrayList<Target>();
        Target here = new Target(10f, 60f, 16f, 16f, "here");
        Target above = new Target(10f, 20f, 16f, 16f, "above");
        Target beside = new Target(200f, 58f, 16f, 16f, "beside");
        targets.add(here);
        targets.add(above);
        targets.add(beside);
        // "beside" is nearly level with us and therefore closer in raw distance, but it is not above.
        assertSame("up must mean up", above, GuiFocus.next(targets, here.centreX(), here.centreY(), GuiFocus.UP));
    }

    @Test
    public void aTargetFarOffTheAxisIsNotTheNextOneOver() {
        List<Target> targets = new ArrayList<Target>();
        Target here = new Target(10f, 100f, 16f, 16f, "here");
        Target nearDiagonal = new Target(30f, 180f, 16f, 16f, "far below and slightly right");
        Target straightRight = new Target(200f, 100f, 16f, 16f, "straight right");
        targets.add(here);
        targets.add(nearDiagonal);
        targets.add(straightRight);
        assertSame(
            "a press to the right belongs to the thing on the same line",
            straightRight,
            GuiFocus.next(targets, here.centreX(), here.centreY(), GuiFocus.RIGHT));
    }

    /**
     * A menu like the in-game one: wide button, then a row of two narrow ones, then wide again.
     *
     * <p>
     * Pressing down from the wide button has to reach the pair below it, not the next wide button.
     * This is the case a single scoring formula gets wrong, and it was reported from the screen.
     */
    @Test
    public void pressingDownFromAWideButtonReachesTheNarrowPairBelow() {
        List<Target> targets = new ArrayList<Target>();
        Target wideTop = new Target(0f, 0f, 200f, 20f, "resume");
        Target narrowLeft = new Target(0f, 24f, 98f, 20f, "options");
        Target narrowRight = new Target(102f, 24f, 98f, 20f, "stats");
        Target wideBottom = new Target(0f, 48f, 200f, 20f, "quit");
        targets.add(wideTop);
        targets.add(narrowLeft);
        targets.add(narrowRight);
        targets.add(wideBottom);
        assertSame(
            "the pair directly below, not the wide button below that",
            narrowLeft,
            GuiFocus.next(targets, wideTop.centreX(), wideTop.centreY(), GuiFocus.DOWN));
    }

    @Test
    public void theLeftOfAPairIsPreferredWhenEquallyClose() {
        List<Target> targets = new ArrayList<Target>();
        Target wide = new Target(0f, 0f, 200f, 20f, "wide");
        // Two narrow buttons whose centres are equidistant from the wide one's centre.
        Target left = new Target(50f, 24f, 60f, 20f, "left");
        Target right = new Target(90f, 24f, 60f, 20f, "right");
        targets.add(wide);
        targets.add(left);
        targets.add(right);
        assertSame("ties go left", left, GuiFocus.next(targets, wide.centreX(), wide.centreY(), GuiFocus.DOWN));
    }

    @Test
    public void nothingThatWayReturnsNull() {
        List<Target> row = rowOfThree();
        Target last = row.get(2);
        assertNull(GuiFocus.next(row, last.centreX(), last.centreY(), GuiFocus.RIGHT));
    }

    @Test
    public void rowSteppingStaysInTheRow() {
        List<Target> targets = new ArrayList<Target>();
        Target left = new Target(10f, 20f, 16f, 16f, "left");
        Target right = new Target(28f, 20f, 16f, 16f, "right");
        Target below = new Target(10f, 60f, 16f, 16f, "below");
        targets.add(left);
        targets.add(right);
        targets.add(below);
        assertSame(
            "the d-pad steps along the row, never down to a nearer neighbour",
            right,
            GuiFocus.alongRow(targets, left.centreX(), left.centreY(), GuiFocus.RIGHT));
    }

    @Test
    public void rowSteppingWrapsAroundAtTheEnd() {
        List<Target> row = rowOfThree();
        Target last = row.get(2);
        assertSame(
            "running off the right end comes back on the left, rather than stopping",
            row.get(0),
            GuiFocus.alongRow(row, last.centreX(), last.centreY(), GuiFocus.RIGHT));
    }

    @Test
    public void rowSteppingWrapsBackwardsToo() {
        List<Target> row = rowOfThree();
        Target first = row.get(0);
        assertSame(
            "and the other way round",
            row.get(2),
            GuiFocus.alongRow(row, first.centreX(), first.centreY(), GuiFocus.LEFT));
    }

    @Test
    public void aRowOfOneWrapsToItself() {
        List<Target> single = new ArrayList<Target>();
        Target only = new Target(10f, 20f, 16f, 16f, "only");
        single.add(only);
        assertNull("nothing else to reach", GuiFocus.alongRow(single, only.centreX(), only.centreY(), GuiFocus.RIGHT));
    }

    @Test
    public void nearestPlacesTheFocusOnScreenOpen() {
        List<Target> targets = new ArrayList<Target>();
        Target corner = new Target(0f, 0f, 16f, 16f, "corner");
        Target middle = new Target(150f, 110f, 16f, 16f, "middle");
        targets.add(corner);
        targets.add(middle);
        assertSame("the focus starts near the middle of the screen", middle, GuiFocus.nearest(targets, 160f, 120f));
    }

    @Test
    public void anEmptyScreenHasNowhereToGo() {
        List<Target> empty = new ArrayList<Target>();
        assertNull(GuiFocus.next(empty, 10f, 10f, GuiFocus.RIGHT));
        assertNull(GuiFocus.alongRow(empty, 10f, 10f, GuiFocus.RIGHT));
        assertNull(GuiFocus.nearest(empty, 10f, 10f));
    }

    @Test
    public void theTargetsOwnRectangleIsCarriedThrough() {
        Target t = new Target(100f, 50f, 16f, 16f, "owner");
        assertEquals(108f, t.centreX(), 0.001f);
        assertEquals(58f, t.centreY(), 0.001f);
        assertTrue("the owner comes back untouched", "owner".equals(t.owner));
    }
}
