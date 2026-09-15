package net.minecraft.client.gui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.renderer.Tessellator;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import com.controllergtnh.client.focus.adapter.ButtonAdapter;
import com.controllergtnh.client.focus.adapter.VanillaListAdapter;

/** Reflection failures are sticky and all three discovery tables remember negative results. */
public class GuiReflectionLatchInvariantTest {

    private boolean originalEntryBroken;
    private boolean originalSliderWarning;
    private Map<Class<?>, Field[]> originalEntryFields;
    private Map<Class<?>, Field[]> originalListFields;
    private Map<Class<?>, Field> originalSliderFields;

    private static final class ForeignOwner {

        @SuppressWarnings("unused")
        private GuiButton button;
    }

    private static final class FailingEntry implements GuiListExtended.IGuiListEntry {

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

    private static final class UnprobedEntry implements GuiListExtended.IGuiListEntry {

        @SuppressWarnings("unused")
        private final GuiButton control = new GuiButton(1, 20, 8, 50, 12, "control");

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

    private static final class NoButtonEntry implements GuiListExtended.IGuiListEntry {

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
        public IGuiListEntry getListEntry(int index) {
            return entry;
        }

        @Override
        protected void elementClicked(int index, boolean doubleClick, int x, int y) {}
    }

    private static class ParentControls {

        @SuppressWarnings("unused")
        private GuiButton inherited;
    }

    private static final class ChildControls extends ParentControls {

        @SuppressWarnings("unused")
        private GuiButton declared;
    }

    private static final class AmbiguousSlider extends GuiButton {

        @SuppressWarnings("unused")
        private float firstValue;
        @SuppressWarnings("unused")
        private float secondValue;

        AmbiguousSlider() {
            super(1, 0, 0, "ambiguous");
        }
    }

    @Before
    public void preserveGlobalReflectionState() throws Exception {
        originalEntryBroken = booleanField(VanillaListAdapter.class, "entryButtonsBroken").getBoolean(null);
        originalSliderWarning = booleanField(ButtonAdapter.class, "sliderReflectionWarning").getBoolean(null);
        originalEntryFields = new HashMap<Class<?>, Field[]>(entryFields());
        originalListFields = new HashMap<Class<?>, Field[]>(listFields());
        originalSliderFields = new HashMap<Class<?>, Field>(sliderFields());
    }

    @After
    public void restoreGlobalReflectionState() throws Exception {
        booleanField(VanillaListAdapter.class, "entryButtonsBroken").setBoolean(null, originalEntryBroken);
        booleanField(ButtonAdapter.class, "sliderReflectionWarning").setBoolean(null, originalSliderWarning);
        restore(entryFields(), originalEntryFields);
        restore(listFields(), originalListFields);
        restore(sliderFields(), originalSliderFields);
    }

    @Test
    public void oneEntryReadFailureLatchesAndPreventsEveryLaterProbe() throws Exception {
        Field wrongOwner = ForeignOwner.class.getDeclaredField("button");
        wrongOwner.setAccessible(true);
        entryFields().put(FailingEntry.class, new Field[] { wrongOwner });
        booleanField(VanillaListAdapter.class, "entryButtonsBroken").setBoolean(null, false);

        List<GuiButton> found = new ArrayList<GuiButton>();
        assertFalse(VanillaListAdapter.addEntryButtons(new EntryList(new FailingEntry()), 0, found));
        assertTrue(
            "a failed Field.get must permanently disable entry reflection",
            VanillaListAdapter.entryButtonsBroken());
        assertEquals("a partial failed probe must not leak controls", 0, found.size());

        assertFalse(VanillaListAdapter.addEntryButtons(new EntryList(new UnprobedEntry()), 0, found));
        assertFalse(
            "the sticky latch must avoid discovering a new entry class on the second call",
            entryFields().containsKey(UnprobedEntry.class));
    }

    @Test
    public void emptyEntryButtonDiscoveryIsCachedAsTheSameEmptyArray() throws Exception {
        Method discover = privateMethod(VanillaListAdapter.class, "entryButtonFields", Class.class);

        Field[] first = (Field[]) discover.invoke(null, NoButtonEntry.class);
        Field[] second = (Field[]) discover.invoke(null, NoButtonEntry.class);

        assertEquals(0, first.length);
        assertSame("buttonless rows must not be reflected again every tick", first, second);
        assertTrue(entryFields().containsKey(NoButtonEntry.class));
    }

    @Test
    public void listControlDiscoveryIsCachedAcrossTheWholeClassHierarchy() throws Exception {
        Method discover = privateMethod(VanillaListAdapter.class, "listControlFields", Class.class);

        Field[] first = (Field[]) discover.invoke(null, ChildControls.class);
        Field[] second = (Field[]) discover.invoke(null, ChildControls.class);

        assertEquals("one child and one inherited control", 2, first.length);
        assertEquals("subclass controls are searched before parent controls", "declared", first[0].getName());
        assertEquals("inherited", first[1].getName());
        assertSame("held navigation must reuse the discovery result", first, second);
    }

    @Test
    public void ambiguousSliderDiscoveryCachesNullRatherThanTryingAgain() throws Exception {
        Method discover = privateMethod(ButtonAdapter.class, "sliderValueField", Class.class);

        assertNull(discover.invoke(null, AmbiguousSlider.class));
        assertTrue(
            "containsKey distinguishes a cached failure from an unprobed slider",
            sliderFields().containsKey(AmbiguousSlider.class));
        int sizeAfterFirstProbe = sliderFields().size();
        assertNull(discover.invoke(null, AmbiguousSlider.class));
        assertEquals(
            "the second call must keep using the cached negative result",
            sizeAfterFirstProbe,
            sliderFields().size());
    }

    @Test
    public void sliderReflectionWarningIsAGlobalStickyLatch() throws Exception {
        Field warning = booleanField(ButtonAdapter.class, "sliderReflectionWarning");
        warning.setBoolean(null, false);
        Method warn = privateMethod(ButtonAdapter.class, "warnSliderReflectionOnce", Class.class);

        warn.invoke(null, AmbiguousSlider.class);
        assertTrue(warning.getBoolean(null));
        warn.invoke(null, NoButtonEntry.class);
        assertTrue("a later failure cannot reset the once-only warning latch", warning.getBoolean(null));
    }

    private static Method privateMethod(Class<?> owner, String name, Class<?>... parameters) throws Exception {
        Method method = owner.getDeclaredMethod(name, parameters);
        method.setAccessible(true);
        return method;
    }

    private static Field booleanField(Class<?> owner, String name) throws Exception {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    @SuppressWarnings("unchecked")
    private static Map<Class<?>, Field[]> entryFields() throws Exception {
        return (Map<Class<?>, Field[]>) mapField(VanillaListAdapter.class, "ENTRY_BUTTON_FIELDS").get(null);
    }

    @SuppressWarnings("unchecked")
    private static Map<Class<?>, Field[]> listFields() throws Exception {
        return (Map<Class<?>, Field[]>) mapField(VanillaListAdapter.class, "LIST_CONTROL_FIELDS").get(null);
    }

    @SuppressWarnings("unchecked")
    private static Map<Class<?>, Field> sliderFields() throws Exception {
        return (Map<Class<?>, Field>) mapField(ButtonAdapter.class, "SLIDER_VALUE_FIELDS").get(null);
    }

    private static Field mapField(Class<?> owner, String name) throws Exception {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static <K, V> void restore(Map<K, V> actual, Map<K, V> saved) {
        actual.clear();
        actual.putAll(saved);
    }
}
