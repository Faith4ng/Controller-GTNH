package net.minecraft.client.gui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.settings.GameSettings;

import org.junit.Test;

import cpw.mods.fml.client.GuiScrollingList;
import cpw.mods.fml.client.config.GuiSlider;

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

    @Test
    public void optionStepMovesExactlyOneOptionUnit() {
        assertOptionStep(GameSettings.Options.FOV, 0.5f, 1f);
        assertOptionStep(GameSettings.Options.RENDER_DISTANCE, 0.5f, 1f);
        assertOptionStep(GameSettings.Options.FRAMERATE_LIMIT, 0.5f, 10f);
        assertOptionStep(GameSettings.Options.MIPMAP_LEVELS, 0.5f, 1f);
        assertEquals(0.01f, ControllerGtnhGuiBridge.optionStep(GameSettings.Options.GAMMA, 0.5f, 1), 0f);
    }

    private static void assertOptionStep(GameSettings.Options option, float from, float expectedDelta) {
        float step = ControllerGtnhGuiBridge.optionStep(option, from, 1);
        assertEquals(expectedDelta, option.denormalizeValue(from + step) - option.denormalizeValue(from), 0.0001f);
    }

    @Test
    public void forgeEntryTopRejectsARowScrolledAboveTheViewport() {
        FakeScrollingList list = new FakeScrollingList();

        while (ControllerGtnhGuiBridge.forgeScrollByRow(list, 1)) {
            // scroll to the end: the entry the top edge cuts off is the interesting one
        }

        int topmost = -1;
        for (int i = 0; i < 13 && topmost < 0; i++) {
            if (ControllerGtnhGuiBridge.forgeEntryTop(list, i) >= 0) {
                topmost = i;
            }
        }
        assertTrue("no entry is on screen", topmost > 0);
        assertEquals(
            "the entry above the topmost one is off screen, or pressing up refuses to scroll",
            -1,
            ControllerGtnhGuiBridge.forgeEntryTop(list, topmost - 1));
        assertEquals(
            "the marker must sit on the entry it is drawn for, not on the next one",
            topmost,
            list.func_27256_c(1, ControllerGtnhGuiBridge.forgeEntryCentreY(list, topmost)));
        assertTrue("the list must be able to scroll back up", ControllerGtnhGuiBridge.forgeScrollByRow(list, -1));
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

    @Test
    public void forgeSliderStepUsesItsDisplayedPrecision() {
        GuiSlider integerSlider = new GuiSlider(0, 0, 0, 100, 20, "", "", 0d, 100d, 50d, false, false);
        GuiSlider decimalSlider = new GuiSlider(0, 0, 0, 100, 20, "", "", 0d, 1d, 0.55d, true, false);

        assertEquals(2, decimalSlider.precision);
        assertEquals(0.01f, ControllerGtnhGuiBridge.forgeSliderStep(integerSlider), 0f);
        assertEquals(0.01f, ControllerGtnhGuiBridge.forgeSliderStep(decimalSlider), 0f);
    }
}
