package net.minecraft.client.gui;

import static org.junit.Assert.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import net.minecraft.client.renderer.Tessellator;

import org.junit.Test;

public class ControllerGtnhGuiBridgeTest {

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

    @Test
    public void extendedListOpenPressesAndReleasesOnlyOnce() {
        RecordingExtendedList list = new RecordingExtendedList();

        ControllerGtnhGuiBridge.activateListEntry(list, ENTRY_X, ENTRY_Y, true);

        assertEquals(1, list.entry.pressCount);
        assertEquals(1, list.entry.releaseCount);
        assertEquals(0, list.elementClickedCount);
    }

    @Test
    public void pureSlotOpenPreservesSingleThenDoubleClickSemantics() {
        RecordingSlot list = new RecordingSlot();

        ControllerGtnhGuiBridge.activateListEntry(list, ENTRY_X, ENTRY_Y, true);

        assertEquals(Arrays.asList(Boolean.FALSE, Boolean.TRUE), list.clicks);
    }

    @Test
    public void pureSlotSelectUsesOnlyASingleClick() {
        RecordingSlot list = new RecordingSlot();

        ControllerGtnhGuiBridge.activateListEntry(list, ENTRY_X, ENTRY_Y, false);

        assertEquals(Arrays.asList(Boolean.FALSE), list.clicks);
    }
}
