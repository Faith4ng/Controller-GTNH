package com.controllergtnh.client.menu;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Locks the panel hit rectangles as a bounded, complete, non-overlapping data table. */
public class LayoutGeometryTest {

    @Test
    public void hitsArePresentAndInsideTheTextureSpacePanel() {
        assertTrue("the panel must have hit targets", LayoutGeometry.HITS.length > 0);
        for (LayoutGeometry.Hit hit : LayoutGeometry.HITS) {
            assertTrue(hit.button.panelVisible);
            assertTrue(hit.w > 0);
            assertTrue(hit.h > 0);
            assertTrue(hit.x >= 0);
            assertTrue(hit.y >= 0);
            assertTrue(hit.x + hit.w <= LayoutGeometry.PANEL_W / LayoutGeometry.SCALE);
            assertTrue(hit.y + hit.h <= LayoutGeometry.PANEL_H / LayoutGeometry.SCALE);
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
    public void frontMapIsMirroredAndStripIsSolid() {
        for (String row : LayoutGeometry.PANEL_MAP) {
            for (int x = 0; x < 30; x++) {
                char left = row.charAt(x);
                char right = row.charAt(59 - x);
                // The D-pad cross is painted on the left half only, which is deliberate: it is the
                // one face feature with no counterpart on the right. Everything else -- silhouette
                // and shading included -- still has to mirror.
                if (left == 'D' || right == 'D') {
                    continue;
                }
                assertEquals(left, right);
            }
            for (int x = 30; x < LayoutGeometry.MAP_W; x++) {
                assertTrue("dpad must stay on the left half", row.charAt(x) != 'D');
            }
            for (int x = 60; x < LayoutGeometry.MAP_W; x++) {
                assertEquals('.', row.charAt(x));
            }
        }
    }

    @Test
    public void everyPanelHitCenterLandsOnVisibleMap() {
        int faceWidth = 30 * LayoutGeometry.CELLS_PER_UNIT;
        for (LayoutGeometry.Hit hit : LayoutGeometry.HITS) {
            int centerX = hit.x * LayoutGeometry.CELLS_PER_UNIT + hit.w * LayoutGeometry.CELLS_PER_UNIT / 2;
            int centerY = hit.y * LayoutGeometry.CELLS_PER_UNIT + hit.h * LayoutGeometry.CELLS_PER_UNIT / 2;
            if (centerX >= faceWidth) {
                // The side strip is drawn as widgets on a transparent backdrop, so only the panel
                // bounds are meaningful for those hits.
                assertTrue(
                    hit.button.label + " center is inside the panel",
                    centerX < LayoutGeometry.MAP_W && centerY < LayoutGeometry.MAP_H);
                continue;
            }
            assertTrue(
                hit.button.label + " center is on the panel",
                LayoutGeometry.PANEL_MAP[centerY].charAt(centerX) != '.');
        }
    }

    @Test
    public void panelMapUsesOnlyDefinedPixelCharacters() {
        String legal = ".BbdGghTtPSD";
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
            assertEquals(dpad[i].label + " mirror x", 30 - dpadHit.x - dpadHit.w, abxyHit.x);
            assertEquals(dpad[i].label + " mirror y", dpadHit.y, abxyHit.y);
            assertEquals(dpad[i].label + " mirror width", dpadHit.w, abxyHit.w);
            assertEquals(dpad[i].label + " mirror height", dpadHit.h, abxyHit.h);
        }
    }

    @Test
    public void dpadPixelsAreExactlyTheDirectionHitsAndCenterIntersection() {
        boolean[][] dpadRegion = new boolean[LayoutGeometry.MAP_H][LayoutGeometry.MAP_W];
        PhysicalButton[] directions = { PhysicalButton.DPAD_UP, PhysicalButton.DPAD_LEFT, PhysicalButton.DPAD_RIGHT,
            PhysicalButton.DPAD_DOWN };
        for (PhysicalButton direction : directions) {
            LayoutGeometry.Hit hit = hitFor(direction);
            int firstRow = hit.y * LayoutGeometry.CELLS_PER_UNIT;
            int firstColumn = hit.x * LayoutGeometry.CELLS_PER_UNIT;
            int rowCount = hit.h * LayoutGeometry.CELLS_PER_UNIT;
            int columnCount = hit.w * LayoutGeometry.CELLS_PER_UNIT;
            for (int row = firstRow; row < firstRow + rowCount; row++) {
                for (int column = firstColumn; column < firstColumn + columnCount; column++) {
                    dpadRegion[row][column] = true;
                }
            }
        }
        for (int row = 8; row <= 11; row++) {
            for (int column = 8; column <= 11; column++) {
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

    private static LayoutGeometry.Hit hitFor(PhysicalButton button) {
        for (LayoutGeometry.Hit hit : LayoutGeometry.HITS) {
            if (hit.button == button) {
                return hit;
            }
        }
        throw new AssertionError("missing hit for " + button.label);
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
}
