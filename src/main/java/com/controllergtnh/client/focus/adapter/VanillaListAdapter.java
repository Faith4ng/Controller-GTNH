package com.controllergtnh.client.focus.adapter;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ControllerGtnhGuiBridge;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiKeyBindingList;
import net.minecraft.client.gui.GuiListExtended;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiSlot;

import com.controllergtnh.client.focus.RectSink;
import com.controllergtnh.client.focus.ScreenAdapter;
import com.controllergtnh.client.focus.UiAction;
import com.controllergtnh.client.focus.UiAdjust;
import com.controllergtnh.client.focus.UiNode;
import com.controllergtnh.client.focus.UiNodeSink;
import com.controllergtnh.client.focus.UiReveal;
import com.controllergtnh.client.focus.UiRole;

import cpw.mods.fml.client.config.GuiConfigEntries;

/**
 * Vanilla {@link GuiSlot} rows and independently focusable controls embedded in extended rows.
 *
 * <p>
 * Scrolling lists are the third kind of thing a pad has to reach, and the easiest to forget: a world
 * in the world list is not a button and not a slot, so without this adapter the only reachable
 * controls on that screen are the buttons underneath it -- and there is no way into a world.
 */
public final class VanillaListAdapter implements ScreenAdapter {

    /**
     * Button fields made readable once per concrete entry type. Extended-list entries hide controls
     * in private fields whose names are not stable after reobfuscation, while their types are. Empty
     * discovery results are cached too, so buttonless rows are not reflected again every tick.
     */
    private static final Map<Class<?>, Field[]> ENTRY_BUTTON_FIELDS = new HashMap<Class<?>, Field[]>();

    /** Controls are rescanned by point because list identity is only an opaque continuity token. */
    private static final Map<Class<?>, Field[]> LIST_CONTROL_FIELDS = new HashMap<Class<?>, Field[]>();

    /** Sticky failure flag: a VM that refuses reflective access will keep refusing it. */
    private static boolean entryButtonsBroken;

    private final List<GuiSlot> lists = new ArrayList<GuiSlot>();
    private final List<GuiButton> entryButtons = new ArrayList<GuiButton>();
    private boolean reportedEntryButtonsUnavailable;

    @Override
    public boolean supports(Object screen) {
        return GuiScreen.class.isInstance(screen);
    }

    @Override
    public void collect(Object screen, UiNodeSink out) {
        discoverLists(screen, lists);
        for (int l = 0; l < lists.size(); l++) {
            GuiSlot list = lists.get(l);
            // Config entries are a GuiSlot subclass, so they stay in this broad collection phase,
            // but their specialised geometry and click protocol belong solely to ForgeConfigAdapter.
            if (GuiConfigEntries.class.isInstance(list)) {
                continue;
            }
            int count = ControllerGtnhGuiBridge.entryCount(list);
            for (int i = 0; i < count; i++) {
                int centreY = entryCentreY(list, i);
                if (centreY < list.top || centreY > list.bottom) {
                    continue;
                }
                entryButtons.clear();
                if (addEntryButtons(list, i, entryButtons)) {
                    for (int b = 0; b < entryButtons.size(); b++) {
                        out.accept(new EmbeddedControlNode(list, i, entryButtons.get(b)));
                    }
                    continue;
                }
                if (entryButtonsBroken && !reportedEntryButtonsUnavailable) {
                    reportedEntryButtonsUnavailable = true;
                    com.controllergtnh.proxy.CommonProxy.log
                        .warn("List-entry controls could not be read; controller focus will use whole rows instead.");
                }
                if (GuiListExtended.class.isInstance(list)) {
                    out.accept(new ExtendedRowNode(GuiListExtended.class.cast(list), i));
                } else {
                    out.accept(new PlainRowNode(list, i));
                }
            }
        }
        // Keep capacity for the next tick without retaining a closed screen's lists or row controls.
        lists.clear();
        entryButtons.clear();
    }

    /** List rows never pull the free pointer; buttons and slots are scanned by their own adapters. */
    @Override
    public void visitSnapCandidates(Object screen, RectSink out) {}

    /**
     * Reflectively discovers lists from subclass to parent and in declaration order.
     *
     * <p>
     * There is no list registry in 1.7.10. Reading values rather than dispatching on declared field
     * types also handles fields declared as a private implementation type. Duplicate aliases are
     * suppressed without changing first-seen order.
     */
    public static void discoverLists(Object screen, List<GuiSlot> found) {
        found.clear();
        for (Class<?> type = screen.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            Field[] fields = type.getDeclaredFields();
            for (int i = 0; i < fields.length; i++) {
                try {
                    fields[i].setAccessible(true);
                    Object value = fields[i].get(screen);
                    if (GuiSlot.class.isInstance(value) && !found.contains(value)) {
                        found.add(GuiSlot.class.cast(value));
                    }
                } catch (Exception ignored) {
                    // A field we cannot read is a list we do not offer; the pointer still works.
                }
            }
        }
    }

    /**
     * Adds the independently clickable buttons belonging to one extended-list entry.
     *
     * <p>
     * An extended row is only a dispatch container: options rows hold two controls, and key-binding
     * rows hold Change and Reset. Treating the container as one node would span labels, blank space
     * and unrelated controls. Field types are used instead of MCP names so reobfuscation cannot
     * invalidate the lookup, while declared-field order preserves equal-distance tie-breaking.
     *
     * <p>
     * Entry drawing assigns button positions. Navigation runs after rendering, so those positions
     * are normally current; geometry outside its row asks the caller to retain the whole-row fallback.
     *
     * @param found reusable output list, avoiding one allocation per row per tick
     * @return true when only controls added to {@code found} represent this row; false for row fallback
     */
    public static boolean addEntryButtons(GuiSlot list, int index, List<GuiButton> found) {
        if (!GuiListExtended.class.isInstance(list) || entryButtonsBroken) {
            return false;
        }
        Object entry = GuiListExtended.class.cast(list)
            .getListEntry(index);
        if (!GuiListExtended.IGuiListEntry.class.isInstance(entry)) {
            return false;
        }

        int originalSize = found.size();
        try {
            Field[] fields = entryButtonFields(entry.getClass());
            if (fields.length == 0) {
                // A key-category row is a label, not a click target. Other buttonless extended
                // entries (notably multiplayer servers) are clickable rows and keep the fallback.
                return GuiKeyBindingList.class.isInstance(list);
            }
            int rowTop = entryCentreY(list, index) - list.slotHeight / 2;
            int rowBottom = rowTop + list.slotHeight;
            for (int i = 0; i < fields.length; i++) {
                Object value = fields[i].get(entry);
                if (!GuiButton.class.isInstance(value)) {
                    continue; // null is the normal second cell of an odd options list
                }
                GuiButton button = GuiButton.class.cast(value);
                if (!button.visible || !button.enabled) {
                    continue;
                }
                if (button.width <= 0 || button.height <= 0
                    || button.yPosition + button.height <= rowTop
                    || button.yPosition >= rowBottom) {
                    removeAddedButtons(found, originalSize);
                    return false;
                }
                found.add(button);
            }
            return true;
        } catch (Exception refused) {
            removeAddedButtons(found, originalSize);
            entryButtonsBroken = true;
            return false;
        }
    }

    /**
     * Adjusts the actual control under a focused extended-list node.
     *
     * <p>
     * Embedded buttons retain their list as {@link UiNode#identity()}, exactly as the old opaque owner
     * did. Identity is not an operation-dispatch key, so the node asks its list which entry lies at
     * the focused point and then searches that entry's controls in declaration order.
     */
    public static UiAdjust adjustListControl(GuiListExtended entries, int guiX, int guiY, int units) {
        if (units == 0) {
            return UiAdjust.UNSUPPORTED;
        }
        int index = entries.func_148124_c(guiX, guiY);
        if (index < 0) {
            return UiAdjust.UNSUPPORTED;
        }
        Object entry = entries.getListEntry(index);
        if (entry == null) {
            return UiAdjust.UNSUPPORTED;
        }
        try {
            Field[] fields = listControlFields(entry.getClass());
            for (int i = 0; i < fields.length; i++) {
                Object value = fields[i].get(entry);
                if (!GuiButton.class.isInstance(value)) {
                    continue;
                }
                GuiButton button = GuiButton.class.cast(value);
                if (guiX >= button.xPosition && guiX < button.xPosition + button.width
                    && guiY >= button.yPosition
                    && guiY < button.yPosition + button.height) {
                    return ButtonAdapter.adjustButton(Minecraft.getMinecraft(), button, units);
                }
            }
        } catch (Exception refused) {
            ButtonAdapter.warnSliderReflectionOnce(entry.getClass());
        }
        return UiAdjust.UNSUPPORTED;
    }

    private static Field[] entryButtonFields(Class<?> entryType) {
        Field[] cached = ENTRY_BUTTON_FIELDS.get(entryType);
        if (cached != null) {
            return cached;
        }
        Field[] declared = entryType.getDeclaredFields();
        int count = 0;
        for (int i = 0; i < declared.length; i++) {
            if (!Modifier.isStatic(declared[i].getModifiers()) && buttonFieldType(declared[i].getType())) {
                count++;
            }
        }
        Field[] buttons = new Field[count];
        int next = 0;
        for (int i = 0; i < declared.length; i++) {
            Field field = declared[i];
            if (!Modifier.isStatic(field.getModifiers()) && buttonFieldType(field.getType())) {
                field.setAccessible(true);
                buttons[next++] = field;
            }
        }
        ENTRY_BUTTON_FIELDS.put(entryType, buttons);
        return buttons;
    }

    private static Field[] listControlFields(Class<?> entryClass) {
        Field[] cached = LIST_CONTROL_FIELDS.get(entryClass);
        if (cached != null) {
            return cached;
        }
        List<Field> found = new ArrayList<Field>();
        try {
            // Subclass controls precede inherited controls, and getDeclaredFields declaration order
            // is deliberately retained because equal-distance navigation keeps the first candidate.
            for (Class<?> type = entryClass; type != null && type != Object.class; type = type.getSuperclass()) {
                Field[] fields = type.getDeclaredFields();
                for (int i = 0; i < fields.length; i++) {
                    Field field = fields[i];
                    if (!Modifier.isStatic(field.getModifiers()) && buttonFieldType(field.getType())) {
                        field.setAccessible(true);
                        found.add(field);
                    }
                }
            }
        } catch (Exception refused) {
            found.clear();
            ButtonAdapter.warnSliderReflectionOnce(entryClass);
        }
        Field[] fields = found.toArray(new Field[found.size()]);
        LIST_CONTROL_FIELDS.put(entryClass, fields);
        return fields;
    }

    private static boolean buttonFieldType(Class<?> type) {
        for (Class<?> cursor = type; cursor != null; cursor = cursor.getSuperclass()) {
            if (cursor == GuiButton.class) {
                return true;
            }
        }
        return false;
    }

    private static void removeAddedButtons(List<GuiButton> found, int originalSize) {
        while (found.size() > originalSize) {
            found.remove(found.size() - 1);
        }
    }

    public static boolean entryButtonsBroken() {
        return entryButtonsBroken;
    }

    /** Inverse of the list's own coordinate-to-entry formula. */
    public static int entryCentreY(GuiSlot list, int index) {
        return list.top + list.headerPadding
            + index * list.slotHeight
            - list.getAmountScrolled()
            + 4
            + list.slotHeight / 2;
    }

    private abstract static class ListNode implements UiNode {

        final GuiSlot list;
        final int index;

        private ListNode(GuiSlot list, int index) {
            this.list = list;
            this.index = index;
        }

        @Override
        public UiRole role() {
            return UiRole.CONTROL;
        }

        @Override
        public boolean focusable() {
            return true;
        }

        @Override
        public boolean snappable() {
            return false;
        }

        @Override
        public UiAdjust adjust(int units) {
            return UiAdjust.UNSUPPORTED;
        }

        @Override
        public int pageSize() {
            int visibleHeight = list.bottom - list.top;
            return Math.max(1, visibleHeight / Math.max(1, list.slotHeight));
        }

        @Override
        public UiReveal reveal(int step) {
            if (step == 0) {
                return UiReveal.UNSUPPORTED;
            }
            // Ask the list at the focused point rather than trusting the retained row index. This is
            // the same coordinate-to-entry decision its mouse path makes, including blank gutters.
            int current = list.func_148124_c((int) centreX(), (int) centreY());
            int adjacent = current + step;
            if (current < 0 || adjacent < 0 || adjacent >= ControllerGtnhGuiBridge.entryCount(list)) {
                return UiReveal.AT_END;
            }
            int adjacentY = entryCentreY(list, adjacent);
            boolean outside = step > 0 ? adjacentY > list.bottom : adjacentY < list.top;
            if (!outside) {
                return UiReveal.UNSUPPORTED;
            }
            int wasScrolled = list.getAmountScrolled();
            list.scrollBy(step * list.slotHeight);
            return list.getAmountScrolled() == wasScrolled ? UiReveal.AT_END : UiReveal.MOVED;
        }

        @Override
        public Object region() {
            return list;
        }

        @Override
        public Object identity() {
            return list;
        }
    }

    private static final class PlainRowNode extends ListNode {

        private PlainRowNode(GuiSlot list, int index) {
            super(list, index);
        }

        @Override
        public float x() {
            return list.left + list.width / 2 - list.getListWidth() / 2;
        }

        @Override
        public float y() {
            return entryCentreY(list, index) - list.slotHeight / 2f;
        }

        @Override
        public float width() {
            return list.getListWidth();
        }

        @Override
        public float height() {
            return list.slotHeight;
        }

        @Override
        public boolean activate(UiAction action) {
            int actual = list.func_148124_c(action.guiX, action.guiY);
            if (actual < 0) {
                return true;
            }
            ControllerGtnhGuiBridge.elementClicked(list, actual, false, action.guiX, action.guiY);
            if (action.doubleClick) {
                ControllerGtnhGuiBridge.elementClicked(list, actual, true, action.guiX, action.guiY);
            }
            return true;
        }
    }

    private static class ExtendedRowNode extends ListNode {

        private final GuiListExtended extended;

        private ExtendedRowNode(GuiListExtended list, int index) {
            super(list, index);
            extended = list;
        }

        @Override
        public float x() {
            return list.left + list.width / 2 - list.getListWidth() / 2;
        }

        @Override
        public float y() {
            return entryCentreY(list, index) - list.slotHeight / 2f;
        }

        @Override
        public float width() {
            return list.getListWidth();
        }

        @Override
        public float height() {
            return list.slotHeight;
        }

        @Override
        public boolean activate(UiAction action) {
            // Blank space between rows was consumed but never dispatched by the old list path.
            if (list.func_148124_c(action.guiX, action.guiY) >= 0) {
                extended.func_148179_a(action.guiX, action.guiY, action.button);
                extended.func_148181_b(action.guiX, action.guiY, action.button);
            }
            return true;
        }
    }

    private static final class EmbeddedControlNode extends ExtendedRowNode {

        private final GuiButton button;
        private final GuiListExtended extended;

        private EmbeddedControlNode(GuiSlot list, int index, GuiButton button) {
            super(GuiListExtended.class.cast(list), index);
            this.extended = GuiListExtended.class.cast(list);
            this.button = button;
        }

        @Override
        public float x() {
            return button.xPosition;
        }

        @Override
        public float y() {
            return button.yPosition;
        }

        @Override
        public float width() {
            return button.width;
        }

        @Override
        public float height() {
            return button.height;
        }

        @Override
        public boolean focusable() {
            return button.visible && button.enabled;
        }

        @Override
        public UiAdjust adjust(int units) {
            // identity remains the list for continuity, so rescan the current entry and point exactly
            // as the old bridge did rather than dispatching from that opaque identity token.
            return adjustListControl(extended, (int) centreX(), (int) centreY(), units);
        }
    }
}
