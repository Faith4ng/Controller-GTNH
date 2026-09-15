package com.controllergtnh.client;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.junit.Test;

import com.controllergtnh.client.focus.UiAction;
import com.controllergtnh.client.focus.UiAdjust;
import com.controllergtnh.client.focus.UiNode;
import com.controllergtnh.client.focus.UiReveal;
import com.controllergtnh.client.focus.UiRole;

/**
 * The extracted focus strategies, exercised directly with fake nodes.
 *
 * <p>
 * Each test names the branch it pins. None of them opens a screen or goes through {@link GuiFocus},
 * which is the point of pulling the rules out of the traversal facade.
 */
public class FocusStrategiesTest {

    private static List<FakeNode> nodes(FakeNode... nodes) {
        return Arrays.asList(nodes);
    }

    private static final class FakeNode implements UiNode {

        private final float x;
        private final float y;
        private final float width;
        private final float height;
        private final Object identity;

        FakeNode(float x, float y, float width, float height, Object identity) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.identity = identity;
        }

        @Override
        public float x() {
            return x;
        }

        @Override
        public float y() {
            return y;
        }

        @Override
        public float width() {
            return width;
        }

        @Override
        public float height() {
            return height;
        }

        @Override
        public UiRole role() {
            return UiRole.CONTROL;
        }

        @Override
        public boolean focusable() {
            return true;
        }

        @Override
        public boolean snappable() {
            return false;
        }

        @Override
        public boolean activate(UiAction action) {
            return false;
        }

        @Override
        public UiAdjust adjust(int units) {
            return UiAdjust.UNSUPPORTED;
        }

        @Override
        public UiReveal reveal(int step) {
            return UiReveal.UNSUPPORTED;
        }

        @Override
        public Object identity() {
            return identity;
        }
    }

    // ------------------------------------------------------------- FocusGeometry

    @Test
    public void forwardMeasuresAlongThePressedDirection() {
        FakeNode node = new FakeNode(10f, 20f, 20f, 20f, "node");
        assertEquals(30f, FocusGeometry.forward(node, 50f, 50f, GuiFocus.LEFT), 0.001f);
        assertEquals(-30f, FocusGeometry.forward(node, 50f, 50f, GuiFocus.RIGHT), 0.001f);
        assertEquals(20f, FocusGeometry.forward(node, 50f, 50f, GuiFocus.UP), 0.001f);
        assertEquals(-20f, FocusGeometry.forward(node, 50f, 50f, GuiFocus.DOWN), 0.001f);
    }

    @Test
    public void sidewaysMeasuresAcrossThePressedDirection() {
        FakeNode node = new FakeNode(10f, 20f, 20f, 20f, "node");
        assertEquals(-20f, FocusGeometry.sideways(node, 50f, 50f, GuiFocus.LEFT), 0.001f);
        assertEquals(-20f, FocusGeometry.sideways(node, 50f, 50f, GuiFocus.RIGHT), 0.001f);
        assertEquals(-30f, FocusGeometry.sideways(node, 50f, 50f, GuiFocus.UP), 0.001f);
        assertEquals(-30f, FocusGeometry.sideways(node, 50f, 50f, GuiFocus.DOWN), 0.001f);
    }

    @Test
    public void overlapCountsATouchedEdge() {
        FakeNode node = new FakeNode(10f, 20f, 20f, 20f, "node");
        assertTrue(FocusGeometry.overlapsHorizontally(node, 0f, 25f));
        assertTrue(
            "a source span ending exactly on the node's edge still overlaps",
            FocusGeometry.overlapsHorizontally(node, 30f, 40f));
        assertFalse(
            "a source span starting past the node's right edge does not overlap",
            FocusGeometry.overlapsHorizontally(node, 31f, 40f));
    }

    @Test
    public void thePublicDirectionConstantsKeepTheirValues() {
        assertEquals(0, GuiFocus.LEFT);
        assertEquals(1, GuiFocus.RIGHT);
        assertEquals(2, GuiFocus.UP);
        assertEquals(3, GuiFocus.DOWN);
        assertEquals(GuiFocus.LEFT, FocusGeometry.LEFT);
        assertEquals(GuiFocus.RIGHT, FocusGeometry.RIGHT);
        assertEquals(GuiFocus.UP, FocusGeometry.UP);
        assertEquals(GuiFocus.DOWN, FocusGeometry.DOWN);
    }

    // ------------------------------------------------------------- VerticalFocus

    @Test
    public void wideButtonPrefersTheOverlappingPairOnTheNextRow() {
        FakeNode narrowLeft = new FakeNode(0f, 24f, 98f, 20f, "options");
        FakeNode narrowRight = new FakeNode(102f, 24f, 98f, 20f, "stats");
        FakeNode wideBottom = new FakeNode(0f, 48f, 200f, 20f, "quit");
        assertSame(
            "the pair below, not the wide button below that",
            narrowLeft,
            VerticalFocus.next(nodes(narrowLeft, narrowRight, wideBottom), 100f, 0f, 200f, GuiFocus.DOWN));
    }

    @Test
    public void verticalScoreTieKeepsCollectionOrder() {
        FakeNode left = new FakeNode(40f, 20f, 16f, 16f, "left");
        FakeNode right = new FakeNode(144f, 20f, 16f, 16f, "right");
        assertSame(
            "equal scores leave the first node standing",
            left,
            VerticalFocus.next(nodes(left, right), 100f, 0f, 0f, GuiFocus.DOWN));
    }

    @Test
    public void nothingBeyondTheRowGapReturnsNull() {
        FakeNode behind = new FakeNode(90f, 0f, 20f, 20f, "behind");
        assertNull(VerticalFocus.next(nodes(behind), 100f, 50f, 0f, GuiFocus.DOWN));
    }

    @Test
    public void verticalSlackReachesAnAlignedAdjacentLayer() {
        // A sparse node two "rows" down and far off-axis is nearer than an aligned node one layer
        // further; the slack window is what lets the aligned one be considered at all.
        FakeNode sparseFarOffAxis = new FakeNode(-200f, 20f, 400f, 20f, "sparse far off-axis");
        FakeNode alignedLayer = new FakeNode(90f, 40f, 20f, 20f, "aligned layer");
        assertSame(
            "the aligned adjacent layer beats the nearer sparse node",
            alignedLayer,
            VerticalFocus.next(nodes(sparseFarOffAxis, alignedLayer), 100f, 0f, 0f, GuiFocus.DOWN));
    }

    // ----------------------------------------------------------- HorizontalFocus

    @Test
    public void alignedOnLinePrefersTheSameLineOverANearerDiagonal() {
        FakeNode diagonal = new FakeNode(40f, 90f, 20f, 20f, "diagonal");
        FakeNode sameLine = new FakeNode(180f, 30f, 40f, 20f, "same line");
        assertSame(
            "the far same-line node wins over the nearer diagonal",
            sameLine,
            HorizontalFocus.alignedOnLine(nodes(diagonal, sameLine), 10f, 40f, GuiFocus.RIGHT));
    }

    @Test
    public void alignedOnLineIgnoresEverythingOffTheLine() {
        FakeNode diagonal = new FakeNode(40f, 90f, 20f, 20f, "diagonal");
        assertNull(HorizontalFocus.alignedOnLine(nodes(diagonal), 10f, 40f, GuiFocus.RIGHT));
    }

    @Test
    public void withinNearRowAcceptsJustOutsideTheAlignedBand() {
        FakeNode justOffLine = new FakeNode(40f, 44f, 20f, 20f, "just off line");
        assertNull(
            "the node is outside the aligned band",
            HorizontalFocus.alignedOnLine(nodes(justOffLine), 10f, 40f, GuiFocus.RIGHT));
        assertSame(
            "but still inside the near-row band",
            justOffLine,
            HorizontalFocus.withinNearRow(nodes(justOffLine), 10f, 40f, GuiFocus.RIGHT));
    }

    @Test
    public void withinNearRowRejectsEverythingBeyondItsBand() {
        FakeNode farBelow = new FakeNode(40f, 90f, 20f, 20f, "far below");
        assertNull(HorizontalFocus.withinNearRow(nodes(farBelow), 10f, 40f, GuiFocus.RIGHT));
    }

    @Test
    public void horizontalNextGivesTheAlignedCandidateFirstRefusal() {
        FakeNode sameLine = new FakeNode(300f, 30f, 40f, 20f, "aligned but far");
        FakeNode nearRow = new FakeNode(40f, 44f, 20f, 20f, "near row and closer");
        List<FakeNode> targets = nodes(sameLine, nearRow);
        assertSame(
            "the aligned rule runs before the near-row band",
            sameLine,
            HorizontalFocus.next(targets, 10f, 40f, GuiFocus.RIGHT));
        assertSame(
            "and the near-row rule would have chosen the nearer node",
            nearRow,
            HorizontalFocus.withinNearRow(targets, 10f, 40f, GuiFocus.RIGHT));
    }

    @Test
    public void horizontalNextFallsBackToTheNearRowBand() {
        FakeNode justOffLine = new FakeNode(40f, 44f, 20f, 20f, "just off line");
        assertSame(
            "with nothing aligned, the near-row band supplies the target",
            justOffLine,
            HorizontalFocus.next(nodes(justOffLine), 10f, 40f, GuiFocus.RIGHT));
    }

    // ---------------------------------------------------------- HorizontalEscape

    @Test
    public void horizontalEscapeOrdersByCrossAxisThenForwardDistance() {
        FakeNode largerCrossAxis = new FakeNode(20f, 150f, 10f, 10f, "far cross-axis");
        FakeNode tiedFarForward = new FakeNode(100f, 120f, 10f, 10f, "far forward");
        FakeNode tiedNearForward = new FakeNode(40f, 70f, 10f, 10f, "near forward");
        assertSame(
            "the least displaced node wins even when it is not the nearest in x",
            tiedNearForward,
            HorizontalEscape.next(nodes(largerCrossAxis, tiedFarForward, tiedNearForward), 0f, 100f, GuiFocus.RIGHT));
    }

    @Test
    public void horizontalEscapeRefusesNodesBehindThePress() {
        FakeNode behind = new FakeNode(20f, 120f, 10f, 10f, "behind");
        assertNull(HorizontalEscape.next(nodes(behind), 100f, 40f, GuiFocus.RIGHT));
    }

    @Test
    public void horizontalEscapeReachesWhatNoNearRowRuleFinds() {
        FakeNode here = new FakeNode(10f, 32f, 100f, 20f, "mod row");
        FakeNode config = new FakeNode(80f, 140f, 80f, 20f, "Config");
        List<FakeNode> targets = nodes(here, config);
        assertNull(
            "the near-row rule deliberately finds nothing this far below",
            HorizontalFocus.next(targets, here.centreX(), here.centreY(), GuiFocus.RIGHT));
        assertSame(
            "the last-resort escape still reaches it",
            config,
            HorizontalEscape.next(targets, here.centreX(), here.centreY(), GuiFocus.RIGHT));
    }

    // ------------------------------------------------------------------ RowWrap

    @Test
    public void rowWrapTakesTheNextNodeInThePressedDirection() {
        FakeNode a = new FakeNode(10f, 20f, 16f, 16f, "a");
        FakeNode b = new FakeNode(28f, 20f, 16f, 16f, "b");
        FakeNode c = new FakeNode(46f, 20f, 16f, 16f, "c");
        assertSame(b, RowWrap.next(nodes(a, b, c), a.centreX(), a.centreY(), GuiFocus.RIGHT));
    }

    @Test
    public void rowWrapWrapsToTheFarEnd() {
        FakeNode a = new FakeNode(10f, 20f, 16f, 16f, "a");
        FakeNode b = new FakeNode(28f, 20f, 16f, 16f, "b");
        FakeNode c = new FakeNode(46f, 20f, 16f, 16f, "c");
        assertSame(a, RowWrap.next(nodes(a, b, c), c.centreX(), c.centreY(), GuiFocus.RIGHT));
    }

    @Test
    public void rowWrapWrapsBackwards() {
        FakeNode a = new FakeNode(10f, 20f, 16f, 16f, "a");
        FakeNode b = new FakeNode(28f, 20f, 16f, 16f, "b");
        FakeNode c = new FakeNode(46f, 20f, 16f, 16f, "c");
        assertSame(c, RowWrap.next(nodes(a, b, c), a.centreX(), a.centreY(), GuiFocus.LEFT));
    }

    @Test
    public void rowWrapOfOneNodeHasNowhereToGo() {
        FakeNode only = new FakeNode(10f, 20f, 16f, 16f, "only");
        assertNull(RowWrap.next(nodes(only), only.centreX(), only.centreY(), GuiFocus.RIGHT));
    }

    @Test
    public void rowWrapOfNothingIsNothing() {
        assertNull(RowWrap.next(nodes(), 10f, 28f, GuiFocus.RIGHT));
    }
}
