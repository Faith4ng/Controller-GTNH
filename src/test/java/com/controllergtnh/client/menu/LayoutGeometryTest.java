package com.controllergtnh.client.menu;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Locks the panel hit rectangles as a bounded, complete, non-overlapping data table. */
public class LayoutGeometryTest {

    @Test
    public void hitsArePresentAndHavePositiveSize() {
        assertTrue("the panel must have hit targets", LayoutGeometry.HITS.length > 0);
        for (LayoutGeometry.Hit hit : LayoutGeometry.HITS) {
            assertTrue(hit.button.panelVisible);
            assertTrue(hit.w > 0);
            assertTrue(hit.h > 0);
            assertTrue(hit.x >= LayoutGeometry.CONTENT_LEFT);
            assertTrue(hit.x + hit.w <= LayoutGeometry.CONTENT_RIGHT);
        }
    }

    @Test
    public void hitsDoNotOverlap() {
        for (int i = 0; i < LayoutGeometry.HITS.length; i++) {
            LayoutGeometry.Hit first = LayoutGeometry.HITS[i];
            for (int j = i + 1; j < LayoutGeometry.HITS.length; j++) {
                LayoutGeometry.Hit second = LayoutGeometry.HITS[j];
                boolean separated = first.x + first.w <= second.x || second.x + second.w <= first.x
                    || first.y + first.h <= second.y
                    || second.y + second.h <= first.y;
                assertTrue(first.button.label + " overlaps " + second.button.label, separated);
            }
        }
    }

    @Test
    public void panelMapHasExpectedDimensions() {
        assertEquals(LayoutGeometry.MAP_H, LayoutGeometry.PANEL_MAP.length);
        for (String row : LayoutGeometry.PANEL_MAP) {
            assertEquals(LayoutGeometry.MAP_W, row.length());
        }
    }

    @Test
    public void frontMapIsMirrored() {
        for (String row : LayoutGeometry.PANEL_MAP) {
            for (int x = 0; x < LayoutGeometry.MAP_W / 2; x++) {
                char left = row.charAt(x);
                char right = row.charAt(LayoutGeometry.MAP_W - 1 - x);
                if (left == 'D' || right == 'D') {
                    continue;
                }
                assertEquals(left, right);
            }
            for (int x = LayoutGeometry.MAP_W / 2; x < LayoutGeometry.MAP_W; x++) {
                assertTrue("dpad must stay on the left half", row.charAt(x) != 'D');
            }
        }
    }

    @Test
    public void everyPanelHitCenterLandsOnVisibleMap() {
        for (LayoutGeometry.Hit hit : LayoutGeometry.HITS) {
            int centerX = hit.x + hit.w / 2;
            int centerY = hit.y + hit.h / 2;
            if (LayoutGeometry.isOutsideBody(hit)) {
                assertTrue(hit.button.label + " starts inside the map vertically", hit.y >= 0);
                assertTrue(hit.button.label + " ends inside the map vertically", hit.y + hit.h <= LayoutGeometry.MAP_H);
            } else {
                assertTrue(
                    hit.button.label + " center is on the panel",
                    LayoutGeometry.PANEL_MAP[centerY].charAt(centerX) != '.');
            }
        }
    }

    @Test
    public void panelMapUsesOnlyDefinedPixelCharacters() {
        String legal = ".BbdGghTtD";
        for (String row : LayoutGeometry.PANEL_MAP) {
            for (int x = 0; x < row.length(); x++) {
                assertTrue("illegal panel pixel: " + row.charAt(x), legal.indexOf(row.charAt(x)) >= 0);
            }
        }
    }

    @Test
    public void dpadAndAbxyAreMirrorImages() {
        PhysicalButton[] dpad = { PhysicalButton.DPAD_UP, PhysicalButton.DPAD_LEFT, PhysicalButton.DPAD_RIGHT,
            PhysicalButton.DPAD_DOWN };
        PhysicalButton[] abxy = { PhysicalButton.Y, PhysicalButton.B, PhysicalButton.X, PhysicalButton.A };
        for (int i = 0; i < dpad.length; i++) {
            LayoutGeometry.Hit dpadHit = hitFor(dpad[i]);
            LayoutGeometry.Hit abxyHit = hitFor(abxy[i]);
            assertTrue(
                dpad[i].label + " and " + abxy[i].label + " mirror horizontally",
                Math.abs((dpadHit.x * 2 + dpadHit.w) + (abxyHit.x * 2 + abxyHit.w) - 208) <= 2);
            assertTrue(
                dpad[i].label + " and " + abxy[i].label + " share a row",
                Math.abs((dpadHit.y * 2 + dpadHit.h) - (abxyHit.y * 2 + abxyHit.h)) <= 2);
        }

        assertEquals(
            LayoutGeometry.MAP_W - LayoutGeometry.PAD_LEFT_X - LayoutGeometry.PAD_W,
            LayoutGeometry.PAD_RIGHT_X);
        assertEquals(
            LayoutGeometry.MAP_W - LayoutGeometry.STICK_LEFT_ANCHOR_X - LayoutGeometry.STICK_BOX,
            LayoutGeometry.STICK_RIGHT_ANCHOR_X);
        assertEquals(LayoutGeometry.MAP_W - LayoutGeometry.CONTENT_LEFT, LayoutGeometry.CONTENT_RIGHT);
        assertEquals(
            LayoutGeometry.MAP_W - LayoutGeometry.CARD_LEFT_X - LayoutGeometry.CARD_W,
            LayoutGeometry.CARD_RIGHT_X);
    }

    @Test
    public void dpadPixelsAreExactlyTheDirectionHitsAndCenterIntersection() {
        boolean[][] dpadRegion = new boolean[LayoutGeometry.MAP_H][LayoutGeometry.MAP_W];
        PhysicalButton[] directions = { PhysicalButton.DPAD_UP, PhysicalButton.DPAD_LEFT, PhysicalButton.DPAD_RIGHT,
            PhysicalButton.DPAD_DOWN };
        for (PhysicalButton direction : directions) {
            LayoutGeometry.Hit hit = hitFor(direction);
            for (int row = hit.y; row < hit.y + hit.h; row++) {
                for (int column = hit.x; column < hit.x + hit.w; column++) {
                    dpadRegion[row][column] = true;
                }
            }
        }
        for (int row = 11; row <= 17; row++) {
            for (int column = 16; column <= 22; column++) {
                dpadRegion[row][column] = true;
            }
        }

        for (int row = 0; row < LayoutGeometry.MAP_H; row++) {
            for (int column = 0; column < LayoutGeometry.MAP_W; column++) {
                boolean onBody = LayoutGeometry.PANEL_MAP[row].charAt(column) != '.';
                boolean expectedDpadPixel = dpadRegion[row][column] && onBody;
                assertEquals(
                    "unexpected d-pad pixel at " + column + "," + row,
                    expectedDpadPixel,
                    LayoutGeometry.PANEL_MAP[row].charAt(column) == 'D');
            }
        }
    }

    @Test
    public void everyPanelButtonOccursExactlyOnceAndSensorsNeverOccur() {
        for (PhysicalButton button : PhysicalButton.values()) {
            int occurrences = 0;
            for (LayoutGeometry.Hit hit : LayoutGeometry.HITS) {
                if (hit.button == button) {
                    occurrences++;
                }
            }
            if (button.panelVisible) {
                assertEquals(button.label + " must have one hit rectangle", 1, occurrences);
            } else {
                assertEquals(button.label + " is an external sensor", 0, occurrences);
                assertFalse(button.panelVisible);
            }
        }
        int panelVisibleCount = 0;
        for (PhysicalButton button : PhysicalButton.values()) {
            if (button.panelVisible) {
                panelVisibleCount++;
            }
        }
        assertEquals("one hit per panel-visible enum", panelVisibleCount, LayoutGeometry.HITS.length);
    }

    @Test
    public void outsideBodyHitsSitInTheTwoLegendColumns() {
        PhysicalButton[] outsideButtons = { PhysicalButton.CLICK_LEFT_TRIG, PhysicalButton.CLICK_RIGHT_TRIG,
            PhysicalButton.PADDLE_L4, PhysicalButton.PADDLE_R4, PhysicalButton.PADDLE_L5, PhysicalButton.PADDLE_R5 };
        for (PhysicalButton button : outsideButtons) {
            assertTrue(button.label + " must be outside the body", LayoutGeometry.isOutsideBody(hitFor(button)));
        }
        for (LayoutGeometry.Hit hit : LayoutGeometry.HITS) {
            if (LayoutGeometry.isOutsideBody(hit)) {
                assertTrue(
                    hit.button.label + " must be wholly in one legend column",
                    hit.x + hit.w <= 0 || hit.x >= LayoutGeometry.MAP_W);
                assertTrue(isExpectedOutsideButton(hit.button));
            } else {
                assertFalse(isExpectedOutsideButton(hit.button));
            }
        }
    }

    @Test
    public void panelMapIsSquarePixelGrid() {
        assertEquals(LayoutGeometry.MAP_W * LayoutGeometry.PIXEL_SIZE, LayoutGeometry.PANEL_W);
        assertEquals(LayoutGeometry.MAP_H * LayoutGeometry.PIXEL_SIZE, LayoutGeometry.PANEL_H);
    }

    @Test
    public void selectIsLeftOfCentreAndStartIsRightOfCentre() {
        // These two were drawn on the wrong sides once, so the sides are asserted rather than only the
        // mirror relationship: the pair is mirrored like every other control, which on its own would
        // accept both orders.
        LayoutGeometry.Hit select = hitFor(PhysicalButton.SELECT);
        LayoutGeometry.Hit start = hitFor(PhysicalButton.START);
        assertTrue("Select sits above the left stick", select.x + select.w <= LayoutGeometry.MAP_W / 2);
        assertTrue("Start sits above the right stick", start.x >= LayoutGeometry.MAP_W / 2);
        assertTrue("Start is the right-hand one", start.x > select.x);
        assertEquals("the pair mirrors", LayoutGeometry.MAP_W - select.x - select.w, start.x);
    }

    private static boolean isExpectedOutsideButton(PhysicalButton button) {
        return button == PhysicalButton.CLICK_LEFT_TRIG || button == PhysicalButton.CLICK_RIGHT_TRIG
            || button == PhysicalButton.PADDLE_L4
            || button == PhysicalButton.PADDLE_R4
            || button == PhysicalButton.PADDLE_L5
            || button == PhysicalButton.PADDLE_R5;
    }

    private static LayoutGeometry.Hit hitFor(PhysicalButton button) {
        for (LayoutGeometry.Hit hit : LayoutGeometry.HITS) {
            if (hit.button == button) {
                return hit;
            }
        }
        throw new AssertionError("missing hit for " + button.label);
    }
}
