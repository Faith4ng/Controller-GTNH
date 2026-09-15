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
