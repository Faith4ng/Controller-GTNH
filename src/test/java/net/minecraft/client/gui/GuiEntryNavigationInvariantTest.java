package net.minecraft.client.gui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.renderer.Tessellator;

import org.junit.Test;

import com.controllergtnh.client.focus.adapter.VanillaListAdapter;

/** Discovery rules for independently focusable controls embedded inside vanilla list rows. */
public class GuiEntryNavigationInvariantTest {

    private static final class ButtonEntry implements GuiListExtended.IGuiListEntry {

        // Deliberately reverse alphabetical order. Reflection must retain declaration order.
        private final GuiButton zChange = new GuiButton(1, 20, 8, 60, 12, "Change");
        private final GuiButton aReset = new GuiButton(2, 100, 8, 60, 12, "Reset");

        @Override
        public void drawEntry(int index, int x, int y, int listWidth, int slotHeight, Tessellator tessellator,
            int mouseX, int mouseY, boolean selected) {}

        @Override
        public boolean mousePressed(int index, int x, int y, int button, int relativeX, int relativeY) {
            return false;
        }

        @Override
        public void mouseReleased(int index, int x, int y, int button, int relativeX, int relativeY) {}
    }

    private static final class OddOptionsEntry implements GuiListExtended.IGuiListEntry {

        private final GuiButton first = new GuiButton(3, 20, 8, 60, 12, "first");
        private final GuiButton second = null;

        @Override
        public void drawEntry(int index, int x, int y, int listWidth, int slotHeight, Tessellator tessellator,
            int mouseX, int mouseY, boolean selected) {}

        @Override
        public boolean mousePressed(int index, int x, int y, int button, int relativeX, int relativeY) {
            return false;
        }

        @Override
        public void mouseReleased(int index, int x, int y, int button, int relativeX, int relativeY) {}
    }

    private static final class EntryList extends GuiListExtended {

        private final IGuiListEntry entry;

        EntryList(IGuiListEntry entry) {
            super(null, 200, 100, 0, 100, 20);
            this.entry = entry;
        }

        @Override
        protected int getSize() {
            return 1;
        }

        @Override
        public int getListWidth() {
            return 180;
        }

        @Override
        public IGuiListEntry getListEntry(int index) {
            return entry;
        }

        @Override
        protected void elementClicked(int index, boolean doubleClick, int x, int y) {}
    }

    @Test
    public void vanillaKeyAndOptionsRowsExposeTheExpectedButtonShape() {
        assertEquals("a key row owns Change and Reset", 2, buttonFields(GuiKeyBindingList.KeyEntry.class).size());
        assertEquals(
            "a key category is a label and owns no button",
            0,
            buttonFields(GuiKeyBindingList.CategoryEntry.class).size());
        assertEquals(
            "an options row reserves two independently focusable cells",
            2,
            buttonFields(GuiOptionsRowList.Row.class).size());
    }

    @Test
    public void twoEntryButtonsKeepDeclarationOrderAndDropDisabledReset() {
        ButtonEntry entry = new ButtonEntry();
        EntryList list = new EntryList(entry);
        entry.aReset.enabled = false;
        List<GuiButton> found = new ArrayList<GuiButton>();

        assertTrue(VanillaListAdapter.addEntryButtons(list, 0, found));
        assertEquals("disabled Reset must not become a focus target", 1, found.size());
        assertSame(entry.zChange, found.get(0));

        entry.aReset.enabled = true;
        found.clear();
        assertTrue(VanillaListAdapter.addEntryButtons(list, 0, found));
        assertEquals(2, found.size());
        assertSame("Change is declared first even though its field name sorts last", entry.zChange, found.get(0));
        assertSame(entry.aReset, found.get(1));
    }

    @Test
    public void nullSecondOptionsButtonLeavesOnlyTheFirstCell() {
        OddOptionsEntry entry = new OddOptionsEntry();
        List<GuiButton> found = new ArrayList<GuiButton>();

        assertTrue(VanillaListAdapter.addEntryButtons(new EntryList(entry), 0, found));
        assertEquals(1, found.size());
        assertSame(entry.first, found.get(0));
    }

    private static List<Field> buttonFields(Class<?> type) {
        List<Field> buttons = new ArrayList<Field>();
        Field[] declared = type.getDeclaredFields();
        for (int i = 0; i < declared.length; i++) {
            Field field = declared[i];
            if (!Modifier.isStatic(field.getModifiers()) && GuiButton.class.isAssignableFrom(field.getType())) {
                buttons.add(field);
            }
        }
        return buttons;
    }
}
