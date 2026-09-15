package com.controllergtnh.client;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

import com.controllergtnh.client.focus.UiNode;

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

    /** Targets in the order and at the coordinates used by vanilla ContainerPlayer. */
    private static final class PlayerTargets {

        final List<Target> all = new ArrayList<Target>();
        final Target output = new Target(144f, 36f, 16f, 16f, "crafting output");
        final Target craftingTopLeft = new Target(88f, 26f, 16f, 16f, "crafting top-left");
        final Target craftingTopRight = new Target(106f, 26f, 16f, 16f, "crafting top-right");
        final Target craftingBottomLeft = new Target(88f, 44f, 16f, 16f, "crafting bottom-left");
        final Target craftingBottomRight = new Target(106f, 44f, 16f, 16f, "crafting bottom-right");
        final Target helmet = new Target(8f, 8f, 16f, 16f, "helmet");
        final Target chestplate = new Target(8f, 26f, 16f, 16f, "chestplate");
        final Target leggings = new Target(8f, 44f, 16f, 16f, "leggings");
        final Target boots = new Target(8f, 62f, 16f, 16f, "boots");
        final Target[] mainTopRow = new Target[9];

        PlayerTargets() {
            all.add(output);
            all.add(craftingTopLeft);
            all.add(craftingTopRight);
            all.add(craftingBottomLeft);
            all.add(craftingBottomRight);
            all.add(helmet);
            all.add(chestplate);
            all.add(leggings);
            all.add(boots);
            for (int column = 0; column < mainTopRow.length; column++) {
                mainTopRow[column] = new Target(8f + 18f * column, 84f, 16f, 16f, "main column " + (column + 1));
                all.add(mainTopRow[column]);
            }
        }
    }

    /** The vertical algorithm used before overlap with the focused rectangle was considered. */
    private static Target oldVerticalChoice(List<Target> targets, Target from, int direction) {
        float nearestForward = Float.MAX_VALUE;
        for (int i = 0; i < targets.size(); i++) {
            Target target = targets.get(i);
            float forward = direction == GuiFocus.UP ? from.centreY() - target.centreY()
                : target.centreY() - from.centreY();
            if (forward >= 12f && forward < nearestForward) {
                nearestForward = forward;
            }
        }

        Target best = null;
        float bestForward = Float.MAX_VALUE;
        float bestScore = Float.MAX_VALUE;
        for (int i = 0; i < targets.size(); i++) {
            Target target = targets.get(i);
            float forward = direction == GuiFocus.UP ? from.centreY() - target.centreY()
                : target.centreY() - from.centreY();
            if (forward < 12f || forward > nearestForward + 22f) {
                continue;
            }
            float score = forward * 2f + Math.abs(target.centreX() - from.centreX());
            if (score < bestScore || (score == bestScore && forward < bestForward)) {
                best = target;
                bestForward = forward;
                bestScore = score;
            }
        }
        return best;
    }

    @Test
    public void workbenchOutputMovesDownToTheClosestBackpackSlot() {
        List<Target> targets = new ArrayList<Target>();
        Target output = new Target(124f, 35f, 16f, 16f, "output");
        targets.add(output);

        Target craftingBottomRight = null;
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 3; column++) {
                Target input = new Target(30f + 18f * column, 17f + 18f * row, 16f, 16f, "crafting input");
                targets.add(input);
                if (row == 2 && column == 2) {
                    craftingBottomRight = input;
                }
            }
        }

        Target closestBackpackSlot = null;
        for (int column = 0; column < 9; column++) {
            Target slot = new Target(8f + 18f * column, 84f, 16f, 16f, "backpack column " + (column + 1));
            targets.add(slot);
            if (column == 6) {
                closestBackpackSlot = slot;
            }
        }

        Target oldChoice = oldVerticalChoice(targets, output, GuiFocus.DOWN);
        assertSame(
            "the old nearest-layer window chose the crafting grid's bottom-right slot",
            craftingBottomRight,
            oldChoice);
        assertTrue("the old rule did not reach the closest backpack slot", oldChoice != closestBackpackSlot);
        assertSame(
            "down from the workbench output goes to the horizontally overlapping backpack slot",
            closestBackpackSlot,
            GuiFocus.next(targets, output.centreX(), output.centreY(), output.width(), GuiFocus.DOWN));
    }

    @Test
    public void furnaceOutputMovesDownToTheClosestBackpackSlot() {
        List<Target> targets = new ArrayList<Target>();
        Target input = new Target(56f, 17f, 16f, 16f, "input");
        Target fuel = new Target(56f, 53f, 16f, 16f, "fuel");
        Target output = new Target(116f, 35f, 16f, 16f, "output");
        targets.add(input);
        targets.add(fuel);
        targets.add(output);

        Target closestBackpackSlot = null;
        for (int column = 0; column < 9; column++) {
            Target slot = new Target(8f + 18f * column, 84f, 16f, 16f, "backpack column " + (column + 1));
            targets.add(slot);
            if (column == 6) {
                closestBackpackSlot = slot;
            }
        }

        Target oldChoice = oldVerticalChoice(targets, output, GuiFocus.DOWN);
        assertSame("the old nearest-layer window chose the fuel slot", fuel, oldChoice);
        assertTrue("the old rule did not reach the closest backpack slot", oldChoice != closestBackpackSlot);
        assertSame(
            "down from the furnace output goes to the horizontally overlapping backpack slot",
            closestBackpackSlot,
            GuiFocus.next(targets, output.centreX(), output.centreY(), output.width(), GuiFocus.DOWN));
    }

    @Test
    public void aNudgeRightPicksTheNextThingOver() {
        List<Target> row = rowOfThree();
        Target from = row.get(0);
        UiNode next = GuiFocus.next(row, from.centreX(), from.centreY(), GuiFocus.RIGHT);
        assertSame("should land on the middle slot, not skip to the last", row.get(1), next);
    }

    @Test
    public void horizontalEscapeKeepsAnAlignedCandidateAheadOfTheFallback() {
        List<Target> targets = new ArrayList<Target>();
        Target here = new Target(10f, 40f, 16f, 16f, "list row");
        Target aligned = new Target(180f, 40f, 40f, 20f, "same-row control");
        Target crossRow = new Target(40f, 100f, 40f, 20f, "closer but lower control");
        targets.add(here);
        targets.add(crossRow);
        targets.add(aligned);

        assertSame(
            "an aligned control must still win, or ordinary grids and two-column screens change",
            aligned,
            GuiFocus.nextHorizontal(targets, here.centreX(), here.centreY(), GuiFocus.RIGHT));
    }

    @Test
    public void horizontalEscapeReachesAControlOnAnotherRow() {
        List<Target> targets = new ArrayList<Target>();
        Target here = new Target(10f, 32f, 100f, 20f, "mod row");
        Target config = new Target(80f, 140f, 80f, 20f, "Config");
        targets.add(here);
        targets.add(config);

        assertNull(
            "the established near-row rule deliberately finds nothing this far below",
            GuiFocus.next(targets, here.centreX(), here.centreY(), GuiFocus.RIGHT));
        assertSame(
            "without the final escape, right from a mod row appears completely broken",
            config,
            GuiFocus.nextHorizontal(targets, here.centreX(), here.centreY(), GuiFocus.RIGHT));
    }

    @Test
    public void containerGridKeepsItsAlignedNeighbourAndRightWall() {
        List<Target> grid = new ArrayList<Target>();
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 3; column++) {
                grid.add(new Target(10f + column * 18f, 20f + row * 18f, 16f, 16f, "slot"));
            }
        }
        Target centre = grid.get(4);
        Target right = grid.get(5);
        assertSame(
            "a 3x3 grid must move to its same-row neighbour before the broad escape is considered",
            right,
            GuiFocus.nextHorizontal(grid, centre.centreX(), centre.centreY(), GuiFocus.RIGHT));
        assertNull(
            "right from the grid's rightmost column must not drift into another slot row",
            GuiFocus.nextHorizontal(grid, right.centreX(), right.centreY(), GuiFocus.RIGHT));
        assertSame(
            "d-pad right at the rightmost column must retain today's same-row wrap",
            grid.get(3),
            GuiFocus.alongRow(grid, right.centreX(), right.centreY(), GuiFocus.RIGHT));
    }

    @Test
    public void soundSliderColumnsRemainAlignedNavigation() {
        List<Target> sliders = new ArrayList<Target>();
        Target left = new Target(10f, 30f, 150f, 20f, "left sound slider");
        Target right = new Target(170f, 30f, 150f, 20f, "right sound slider");
        sliders.add(left);
        sliders.add(right);
        assertSame(
            "same-y sound sliders must retain their direct two-column step",
            right,
            GuiFocus.nextHorizontal(sliders, left.centreX(), left.centreY(), GuiFocus.RIGHT));
    }

    @Test
    public void horizontalEscapeReturnsNullWhenNothingIsOnThatSide() {
        List<Target> targets = new ArrayList<Target>();
        Target here = new Target(100f, 40f, 16f, 16f, "here");
        targets.add(here);
        targets.add(new Target(20f, 120f, 16f, 16f, "left and lower"));
        assertNull(
            "a broad escape must not turn right into an arbitrary jump behind the focus",
            GuiFocus.nextHorizontal(targets, here.centreX(), here.centreY(), GuiFocus.RIGHT));
    }

    @Test
    public void horizontalEscapeOrdersByCrossAxisThenForwardDistance() {
        List<Target> targets = new ArrayList<Target>();
        Target here = new Target(0f, 100f, 10f, 10f, "here");
        Target largerCrossAxis = new Target(20f, 150f, 10f, 10f, "close forward, far cross-axis");
        Target tiedFarForward = new Target(100f, 130f, 10f, 10f, "far forward, small cross-axis");
        Target tiedNearForward = new Target(40f, 70f, 10f, 10f, "near forward, same cross-axis");
        targets.add(here);
        targets.add(largerCrossAxis);
        targets.add(tiedFarForward);
        targets.add(tiedNearForward);

        assertSame(
            "wrong ordering lands on a nearer-x control instead of the least vertically displaced one",
            tiedNearForward,
            GuiFocus.nextHorizontal(targets, here.centreX(), here.centreY(), GuiFocus.RIGHT));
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
    public void pressingUpFromMainInventoryFourthColumnReachesArmor() {
        PlayerTargets targets = new PlayerTargets();
        Target here = targets.mainTopRow[3];
        assertSame(
            "main column 4 must prefer armor over the crafting grid",
            targets.boots,
            GuiFocus.next(targets.all, here.centreX(), here.centreY(), GuiFocus.UP));
    }

    @Test
    public void pressingUpFromMainInventoryFifthColumnReachesCrafting() {
        PlayerTargets targets = new PlayerTargets();
        Target here = targets.mainTopRow[4];
        assertSame(
            "main column 5 must reach the bottom-left crafting input",
            targets.craftingBottomLeft,
            GuiFocus.next(targets.all, here.centreX(), here.centreY(), GuiFocus.UP));
    }

    @Test
    public void craftingOutputIsReachableFromRightCraftingInput() {
        List<Target> targets = new ArrayList<Target>();
        Target rightCraftingInput = new Target(106f, 44f, 16f, 16f, "right crafting input");
        Target output = new Target(144f, 36f, 16f, 16f, "crafting output");
        targets.add(rightCraftingInput);
        targets.add(output);
        assertSame(
            "the crafting output has a natural horizontal path from the input grid",
            output,
            GuiFocus.next(targets, rightCraftingInput.centreX(), rightCraftingInput.centreY(), GuiFocus.RIGHT));
    }

    @Test
    public void everyArmorSlotMovesRightIntoTheMatchingCraftingRow() {
        PlayerTargets targets = new PlayerTargets();
        assertSame(
            "helmet right must reach the top-left crafting input",
            targets.craftingTopLeft,
            GuiFocus.next(targets.all, targets.helmet.centreX(), targets.helmet.centreY(), GuiFocus.RIGHT));
        assertSame(
            "chestplate right must reach the top-left crafting input",
            targets.craftingTopLeft,
            GuiFocus.next(targets.all, targets.chestplate.centreX(), targets.chestplate.centreY(), GuiFocus.RIGHT));
        assertSame(
            "leggings right must reach the bottom-left crafting input",
            targets.craftingBottomLeft,
            GuiFocus.next(targets.all, targets.leggings.centreX(), targets.leggings.centreY(), GuiFocus.RIGHT));
        assertSame(
            "boots right must reach the bottom-left crafting input",
            targets.craftingBottomLeft,
            GuiFocus.next(targets.all, targets.boots.centreX(), targets.boots.centreY(), GuiFocus.RIGHT));
    }

    @Test
    public void craftingOutputDoesNotJumpToInventoryWhenMovingRight() {
        PlayerTargets targets = new PlayerTargets();
        assertNull(
            "crafting output has no target to its right on a nearby row",
            GuiFocus.next(targets.all, targets.output.centreX(), targets.output.centreY(), GuiFocus.RIGHT));
    }

    @Test
    public void armorDoesNotMoveLeft() {
        PlayerTargets targets = new PlayerTargets();
        assertNull(
            "helmet has no target to its left",
            GuiFocus.next(targets.all, targets.helmet.centreX(), targets.helmet.centreY(), GuiFocus.LEFT));
        assertNull(
            "chestplate has no target to its left",
            GuiFocus.next(targets.all, targets.chestplate.centreX(), targets.chestplate.centreY(), GuiFocus.LEFT));
        assertNull(
            "leggings have no target to their left",
            GuiFocus.next(targets.all, targets.leggings.centreX(), targets.leggings.centreY(), GuiFocus.LEFT));
        assertNull(
            "boots have no target to their left",
            GuiFocus.next(targets.all, targets.boots.centreX(), targets.boots.centreY(), GuiFocus.LEFT));
    }

    @Test
    public void pressingDownFromCraftingBottomReturnsToAlignedMainInventoryColumn() {
        PlayerTargets targets = new PlayerTargets();
        assertSame(
            "bottom-left crafting input must reach main column 5 instead of far-left boots",
            targets.mainTopRow[4],
            GuiFocus.next(
                targets.all,
                targets.craftingBottomLeft.centreX(),
                targets.craftingBottomLeft.centreY(),
                GuiFocus.DOWN));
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

    /**
     * The pause menu, at the coordinates vanilla lays it out at for a 300-pixel-high screen.
     *
     * <p>
     * These are the real numbers because the bug this guards against was purely geometric: the
     * exact centre of this screen is empty space, and the nearest button centre to it is Open to
     * LAN. Back to Game is 57 pixels away from the middle, which is why "nearest the centre" never
     * chose it.
     */
    private static List<Target> pauseMenu() {
        List<Target> list = new ArrayList<Target>();
        list.add(new Target(140f, 83f, 200f, 20f, "Back to Game"));
        list.add(new Target(140f, 107f, 98f, 20f, "Achievements"));
        list.add(new Target(242f, 107f, 98f, 20f, "Statistics"));
        list.add(new Target(140f, 131f, 200f, 20f, "Open to LAN"));
        list.add(new Target(140f, 155f, 98f, 20f, "Options"));
        list.add(new Target(242f, 155f, 98f, 20f, "Mod Options"));
        list.add(new Target(140f, 179f, 200f, 20f, "Save and Quit to Title"));
        return list;
    }

    @Test
    public void thePauseMenuOpensOnBackToGame() {
        List<Target> menu = pauseMenu();
        assertSame(
            "the focus opens on the topmost button, not on whatever sits nearest the centre",
            menu.get(0),
            GuiFocus.topmost(menu));
        assertTrue(
            "and nearest-the-centre really would have chosen something else",
            GuiFocus.nearest(menu, 160f, 150f) != menu.get(0));
    }

    @Test
    public void topmostTakesTheLeftmostOfTheTopRow() {
        List<Target> menu = pauseMenu();
        // Achievements and Statistics share a row; Statistics is listed second and is further right,
        // so a rule that only compared Y would be free to return either.
        List<Target> withoutTheTopRow = new ArrayList<Target>(menu.subList(1, menu.size()));
        assertSame("leftmost of the row", withoutTheTopRow.get(0), GuiFocus.topmost(withoutTheTopRow));
    }

    @Test
    public void topmostOfNothingIsNothing() {
        assertNull(GuiFocus.topmost(new ArrayList<Target>()));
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
        assertTrue("the owner comes back untouched", "owner".equals(t.identity()));
    }
}
