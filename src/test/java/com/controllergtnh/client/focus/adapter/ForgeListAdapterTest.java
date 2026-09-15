package com.controllergtnh.client.focus.adapter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import net.minecraft.client.renderer.Tessellator;

import org.junit.Test;

import cpw.mods.fml.client.GuiScrollingList;

/** Forge-list geometry invariant moved with its reflective adapter out of the vanilla bridge. */
public class ForgeListAdapterTest {

    @Test
    public void forgeEntryTopRejectsARowScrolledAboveTheViewport() {
        FakeScrollingList list = new FakeScrollingList();

        while (ForgeListAdapter.scrollByRow(list, 1)) {
            // scroll to the end: the entry the top edge cuts off is the interesting one
        }

        int topmost = -1;
        for (int i = 0; i < 13 && topmost < 0; i++) {
            if (ForgeListAdapter.entryTop(list, i) >= 0) {
                topmost = i;
            }
        }
        assertTrue("no entry is on screen", topmost > 0);
        assertEquals(
            "the entry above the topmost one is off screen, or pressing up refuses to scroll",
            -1,
            ForgeListAdapter.entryTop(list, topmost - 1));
        assertEquals(
            "the marker must sit on the entry it is drawn for, not on the next one",
            topmost,
            list.func_27256_c(1, ForgeListAdapter.entryCentreY(list, topmost)));
        assertTrue("the list must be able to scroll back up", ForgeListAdapter.scrollByRow(list, -1));
    }

    /** The mod list's own geometry: thirteen 35-pixel entries, the top one cut off by the edge. */
    private static final class FakeScrollingList extends GuiScrollingList {

        FakeScrollingList() {
            super(null, 115, 300, 32, 212, 0, 35);
        }

        @Override
        protected int getSize() {
            return 13;
        }

        @Override
        protected void elementClicked(int index, boolean doubleClick) {}

        @Override
        protected boolean isSelected(int index) {
            return false;
        }

        @Override
        protected void drawBackground() {}

        @Override
        protected void drawSlot(int index, int x, int y, int height, Tessellator tessellator) {}
    }
}
