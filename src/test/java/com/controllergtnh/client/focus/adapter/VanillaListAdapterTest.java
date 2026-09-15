package com.controllergtnh.client.focus.adapter;

import static org.junit.Assert.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import net.minecraft.client.gui.GuiListExtended;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiSlot;
import net.minecraft.client.renderer.Tessellator;

import org.junit.Test;

import com.controllergtnh.client.focus.UiAction;
import com.controllergtnh.client.focus.UiNode;
import com.controllergtnh.client.focus.UiNodeSink;

/** Activation invariants moved with vanilla-list behaviour out of the same-package bridge. */
public class VanillaListAdapterTest {

    private static final int WIDTH = 220;
    private static final int HEIGHT = 100;
    private static final int TOP = 0;
    private static final int BOTTOM = 100;
    private static final int SLOT_HEIGHT = 20;
    private static final int ENTRY_X = 110;
    private static final int ENTRY_Y = 14;

    private static final class RecordingEntry implements GuiListExtended.IGuiListEntry {

        int pressCount;
        int releaseCount;

        @Override
        public void drawEntry(int index, int x, int y, int listWidth, int slotHeight, Tessellator tessellator,
            int mouseX, int mouseY, boolean selected) {}

        @Override
        public boolean mousePressed(int index, int x, int y, int button, int relativeX, int relativeY) {
            pressCount++;
            return true;
        }

        @Override
        public void mouseReleased(int index, int x, int y, int button, int relativeX, int relativeY) {
            releaseCount++;
        }
    }

    private static final class RecordingExtendedList extends GuiListExtended {

        final RecordingEntry entry = new RecordingEntry();
        int elementClickedCount;

        RecordingExtendedList() {
            super(null, WIDTH, HEIGHT, TOP, BOTTOM, SLOT_HEIGHT);
        }

        @Override
        protected int getSize() {
            return 1;
        }

        @Override
        public int getListWidth() {
            return 100;
        }

        @Override
        public IGuiListEntry getListEntry(int index) {
            return entry;
        }

        @Override
        protected void elementClicked(int index, boolean doubleClick, int x, int y) {
            elementClickedCount++;
        }
    }

    private static final class RecordingSlot extends GuiSlot {

        final List<Boolean> clicks = new ArrayList<Boolean>();

        RecordingSlot() {
            super(null, WIDTH, HEIGHT, TOP, BOTTOM, SLOT_HEIGHT);
        }

        @Override
        protected int getSize() {
            return 1;
        }

        @Override
        public int getListWidth() {
            return 100;
        }

        @Override
        protected void elementClicked(int index, boolean doubleClick, int x, int y) {
            clicks.add(doubleClick);
        }

        @Override
        protected boolean isSelected(int index) {
            return false;
        }

        @Override
        protected void drawBackground() {}

        @Override
        protected void drawSlot(int index, int x, int y, int height, Tessellator tessellator, int mouseX, int mouseY) {}
    }

    private static final class ListScreen extends GuiScreen {

        private final GuiSlot list;

        private ListScreen(GuiSlot list) {
            this.list = list;
        }
    }

    @Test
    public void extendedListOpenPressesAndReleasesOnlyOnce() {
        RecordingExtendedList list = new RecordingExtendedList();

        nodeFor(list).activate(new UiAction(null, ENTRY_X, ENTRY_Y, 0, 0L, true));

        assertEquals(1, list.entry.pressCount);
        assertEquals(1, list.entry.releaseCount);
        assertEquals(0, list.elementClickedCount);
    }

    @Test
    public void pureSlotOpenPreservesSingleThenDoubleClickSemantics() {
        RecordingSlot list = new RecordingSlot();

        nodeFor(list).activate(new UiAction(null, ENTRY_X, ENTRY_Y, 0, 0L, true));

        assertEquals(Arrays.asList(Boolean.FALSE, Boolean.TRUE), list.clicks);
    }

    @Test
    public void pureSlotSelectUsesOnlyASingleClick() {
        RecordingSlot list = new RecordingSlot();

        nodeFor(list).activate(new UiAction(null, ENTRY_X, ENTRY_Y, 0, 0L, false));

        assertEquals(Arrays.asList(Boolean.FALSE), list.clicks);
    }

    private static UiNode nodeFor(GuiSlot list) {
        final List<UiNode> nodes = new ArrayList<UiNode>();
        new VanillaListAdapter().collect(new ListScreen(list), new UiNodeSink() {

            @Override
            public void accept(UiNode node) {
                nodes.add(node);
            }
        });
        assertEquals(1, nodes.size());
        return nodes.get(0);
    }
}
