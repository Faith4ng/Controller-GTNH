package net.minecraft.client.gui;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.SoundCategory;
import net.minecraft.client.settings.GameSettings;

import cpw.mods.fml.client.GuiScrollingList;
import cpw.mods.fml.client.config.GuiConfigEntries;
import cpw.mods.fml.client.config.GuiSlider;

/**
 * Drives a {@link GuiScreen}'s input handling from the controller.
 *
 * <p>
 * This class sits in a vanilla package for one reason: {@code mouseClicked}, {@code mouseMovedOrUp},
 * {@code mouseClickMove} and {@code keyTyped} are {@code protected}, and protected access includes
 * package access. Staying in the same package means no access transformer, no mixin, and no
 * reflection -- and, unlike a reflective string, these call sites are remapped to their SRG names by
 * reobfuscation, so the same code works in development and for players.
 *
 * <p>
 * The call pattern mirrors what {@code GuiScreen.handleMouseInput} itself does for real mouse
 * events: press, then drag while held, then release.
 */
public final class ControllerGtnhGuiBridge {

    private ControllerGtnhGuiBridge() {}

    /** Equivalent to a mouse button going down at the given GUI coordinates. */
    public static void press(GuiScreen screen, int guiX, int guiY, int button) {
        screen.mouseClicked(guiX, guiY, button);
    }

    /** Equivalent to a mouse button coming up. */
    public static void release(GuiScreen screen, int guiX, int guiY, int button) {
        screen.mouseMovedOrUp(guiX, guiY, button);
    }

    /** Equivalent to moving while a button is held: this is what drags items around. */
    public static void drag(GuiScreen screen, int guiX, int guiY, int button, long elapsedMs) {
        screen.mouseClickMove(guiX, guiY, button, elapsedMs);
    }

    /**
     * Sends a key press the way {@code GuiScreen.handleKeyboardInput} does, so the screen's own
     * handling runs -- escape closing a screen that asks to confirm, for example, rather than us
     * closing it behind its back.
     */
    /**
     * Closes the open screen the way the game's own inventory key does.
     *
     * <p>
     * GuiContainer closes itself on the inventory key, but only inside {@code keyTyped}, which needs
     * a real keyboard event. An injected key binding never produces one, so pressing the pad's
     * inventory button while a screen was open did nothing: the screen could be opened with that
     * button but not closed again.
     */
    /**
     * The buttons a screen is showing.
     *
     * <p>
     * {@code buttonList} is protected, and a protected member is reachable from its own package --
     * which is the entire reason this class sits in a vanilla package. Returned as-is rather than
     * copied: the list is read once per frame and copying it would be a per-frame allocation.
     */
    @SuppressWarnings("unchecked")
    public static List<GuiButton> buttons(GuiScreen screen) {
        return screen.buttonList;
    }

    /**
     * Every scrolling list this screen holds.
     *
     * <p>
     * There is no registry to ask: 1.7.10 predates the list abstraction that would make one
     * possible, so each screen keeps its own {@link GuiSlot} in its own private field. Walking the
     * fields for anything that <i>is</i> a GuiSlot finds them without caring what they are called --
     * and this matters because a name-based lookup would need one rule per screen, then break
     * silently whenever a screen was added. The world list, the server list, the resource pack list
     * and the language list are all found this way.
     */
    public static List<GuiSlot> slotLists(GuiScreen screen) {
        List<GuiSlot> found = new ArrayList<GuiSlot>();
        for (Class<?> type = screen.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            Field[] fields = type.getDeclaredFields();
            for (int i = 0; i < fields.length; i++) {
                Field field = fields[i];
                if (!GuiSlot.class.isAssignableFrom(field.getType())) {
                    continue;
                }
                try {
                    field.setAccessible(true);
                    Object value = field.get(screen);
                    if (value instanceof GuiSlot && !found.contains(value)) {
                        found.add((GuiSlot) value);
                    }
                } catch (Exception ignored) {
                    // A field we cannot read is a list we do not offer; the screen still works with
                    // the pointer, so there is nothing worth breaking the frame over.
                }
            }
        }
        return found;
    }

    /**
     * Every Forge scrolling list this screen holds.
     *
     * <p>
     * Forge's own lists, including those in {@code GuiModList} and {@code GuiIngameModOptions}, use
     * {@link GuiScrollingList}, which is not a {@link GuiSlot} and therefore cannot be found by
     * {@link #slotLists}. Without the mod-list entries, no mod can be selected and controls that
     * depend on that selection, such as Config, remain hidden forever.
     */
    public static List<GuiScrollingList> scrollingLists(GuiScreen screen) {
        List<GuiScrollingList> found = new ArrayList<GuiScrollingList>();
        for (Class<?> type = screen.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            Field[] fields = type.getDeclaredFields();
            for (int i = 0; i < fields.length; i++) {
                Field field = fields[i];
                if (!GuiScrollingList.class.isAssignableFrom(field.getType())) {
                    continue;
                }
                try {
                    field.setAccessible(true);
                    Object value = field.get(screen);
                    if (value instanceof GuiScrollingList && !found.contains(value)) {
                        found.add((GuiScrollingList) value);
                    }
                } catch (Exception ignored) {
                    // A field we cannot read is a list we do not offer; the screen still works with
                    // the pointer, so there is nothing worth breaking the frame over.
                }
            }
        }
        return found;
    }

    /**
     * Reflection handles on the protected members of Forge's lists.
     *
     * <p>
     * A bridge class cannot be dropped into {@code cpw.mods.fml.client} the way
     * {@code ControllerGtnhGuiBridge} is dropped into a vanilla package: Forge ships its jar signed,
     * and the JVM refuses to load an unsigned class into a package that already holds signed ones.
     * That is a hard failure at class load, not something to fall back from -- it was observed as a
     * crash before this comment existed.
     *
     * <p>
     * The names below were read out of the shipped class file rather than guessed. {@code listWidth}
     * is deliberately absent: it is remapped inside the jar, so naming it would work in development
     * and fail for players.
     */
    private static final Field FORGE_LEFT = forgeField("left");

    private static final Field FORGE_TOP = forgeField("top");

    private static final Field FORGE_HEADER_PADDING = forgeField("field_27261_r");

    private static final Field FORGE_BOTTOM = forgeField("bottom");

    private static final Field FORGE_SLOT_HEIGHT = forgeField("slotHeight");

    private static final Field FORGE_SCROLL_DISTANCE = forgeField("scrollDistance");

    private static final Method FORGE_APPLY_SCROLL_LIMITS = forgeMethod("applyScrollLimits");

    private static final Method FORGE_GET_SIZE = forgeMethod("getSize");

    private static final Method FORGE_ELEMENT_CLICKED = forgeMethod("elementClicked", int.class, boolean.class);

    private static Field forgeField(String name) {
        try {
            Field field = GuiScrollingList.class.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (Exception absent) {
            return null; // a Forge laid out differently: this list kind is skipped, nothing else breaks
        }
    }

    private static Method forgeMethod(String name, Class<?>... parameters) {
        try {
            Method method = GuiScrollingList.class.getDeclaredMethod(name, parameters);
            method.setAccessible(true);
            return method;
        } catch (Exception absent) {
            return null;
        }
    }

    /** Whether Forge's list internals could be resolved here. False disables that support alone. */
    public static boolean forgeListsReadable() {
        return FORGE_LEFT != null && FORGE_BOTTOM != null
            && FORGE_SLOT_HEIGHT != null
            && FORGE_GET_SIZE != null
            && FORGE_ELEMENT_CLICKED != null;
    }

    /**
     * Whether a Forge list can be moved a row at a time.
     *
     * <p>
     * Deliberately separate from {@link #forgeListsReadable}: those two names are read out of the
     * shipped class file like the others, but if a build ever renames them the right outcome is to
     * stop scrolling Forge lists, not to lose the mod list itself along with them.
     */
    public static boolean forgeScrollable() {
        return FORGE_SCROLL_DISTANCE != null && FORGE_APPLY_SCROLL_LIMITS != null;
    }

    public static int forgeLeft(GuiScrollingList list) {
        return forgeInt(FORGE_LEFT, list);
    }

    /** Top edge of the list itself, which is also the top edge of what it draws. */
    public static int forgeTop(GuiScrollingList list) {
        return forgeInt(FORGE_TOP, list);
    }

    public static int forgeBottom(GuiScrollingList list) {
        return forgeInt(FORGE_BOTTOM, list);
    }

    public static int forgeSlotHeight(GuiScrollingList list) {
        return forgeInt(FORGE_SLOT_HEIGHT, list);
    }

    /**
     * Moves a Forge list by one row without duplicating its private clamping rules.
     *
     * @return false when this Forge build or VM does not expose the required internals
     */
    public static boolean forgeScrollByRow(GuiScrollingList list, int direction) {
        if (!forgeScrollable()) {
            return false;
        }
        float previous = 0f;
        boolean changed = false;
        try {
            previous = FORGE_SCROLL_DISTANCE.getFloat(list);
            FORGE_SCROLL_DISTANCE.setFloat(list, previous + direction * FORGE_SLOT_HEIGHT.getInt(list));
            changed = true;
            FORGE_APPLY_SCROLL_LIMITS.invoke(list);
            // The limit may clamp the request away entirely, and the caller has to know: a consumed
            // press that moved nothing is a direction the player pressed for no reason at all.
            return FORGE_SCROLL_DISTANCE.getFloat(list) != previous;
        } catch (Exception refused) {
            if (changed) {
                try {
                    FORGE_SCROLL_DISTANCE.setFloat(list, previous);
                } catch (Exception ignored) {
                    // The pointer remains usable even if a hostile VM refuses the best-effort rollback.
                }
            }
            return false;
        }
    }

    private static int forgeInt(Field field, GuiScrollingList list) {
        try {
            return field.getInt(list);
        } catch (Exception ignored) {
            return 0;
        }
    }

    /** How many entries a Forge list holds, including the ones scrolled out of view. */
    public static int forgeEntryCount(GuiScrollingList list) {
        try {
            return (Integer) FORGE_GET_SIZE.invoke(list);
        } catch (Exception ignored) {
            return 0;
        }
    }

    /**
     * Top edge of one entry, or {@code -1} when it is scrolled out of view.
     *
     * <p>
     * Arithmetic on the list's own numbers, not a search through {@code func_27256_c}. That function
     * answers with a row for any y at or below the first row, so a search has to be clamped to the
     * list's top edge -- and a value clamped that way is no longer the entry's own top. A marker put
     * there is shifted into the <i>next</i> row's band, so the focus reads back as the row below the
     * one it is drawn on: pressing up then tests the row it is drawn on, finds it on screen, refuses
     * to scroll, and has nothing to move to. The press does nothing at all. The entry is returned
     * where the list really draws it instead.
     *
     * <p>
     * An entry counts as on screen when the middle of its slot is inside the list's band, which is the
     * rule the vanilla lists use as well: half an entry at an edge is not something to point at, and
     * the entry past it is what the next press scrolls to. The list's edge decides, not the draw call,
     * because Forge paints a partly visible row and then covers the part outside the band.
     */
    public static int forgeEntryTop(GuiScrollingList list, int index) {
        int rowTop = forgeEntryRowTop(list, index);
        int centre = rowTop + forgeSlotHeight(list) / 2;
        if (centre < forgeTop(list) || centre > forgeBottom(list)) {
            return -1;
        }
        return rowTop;
    }

    /** Middle of one entry's slot, in screen coordinates, whether or not the entry is on screen. */
    public static int forgeEntryCentreY(GuiScrollingList list, int index) {
        return forgeEntryRowTop(list, index) + forgeSlotHeight(list) / 2;
    }

    /**
     * Where the list draws one entry, before any question of whether it is on screen.
     *
     * <p>
     * The inverse of {@code func_27256_c}: that function turns a screen y back into an entry index,
     * and this is the y the list draws that entry at.
     */
    private static int forgeEntryRowTop(GuiScrollingList list, int index) {
        return forgeTop(list) + forgeHeaderPadding(list)
            + index * forgeSlotHeight(list)
            - (int) forgeScrollDistance(list)
            + 4;
    }

    /** How far a Forge list is scrolled, in pixels. */
    public static float forgeScrollDistance(GuiScrollingList list) {
        try {
            return FORGE_SCROLL_DISTANCE.getFloat(list);
        } catch (Exception ignored) {
            return 0f;
        }
    }

    /** Height a Forge list reserves above its first entry, zero for the lists that have no header. */
    public static int forgeHeaderPadding(GuiScrollingList list) {
        return forgeInt(FORGE_HEADER_PADDING, list);
    }

    /**
     * Right edge of the entries, found by asking the same function where it stops accepting a point.
     *
     * <p>
     * {@code listWidth} is the other remapped field, and the edge it describes is what the highlight
     * has to line up with anyway.
     */
    public static int forgeEntryRight(GuiScrollingList list, int probeY, int left) {
        int low = left;
        int high = left + 1024;
        while (low < high) {
            int mid = (low + high + 1) / 2;
            if (list.func_27256_c(mid, probeY) >= 0) {
                low = mid;
            } else {
                high = mid - 1;
            }
        }
        return low;
    }

    /** Selects the entry a Forge list reports under a point, and optionally opens it as well. */
    public static void forgeActivate(GuiScrollingList list, int guiX, int guiY, boolean open) {
        int index = list.func_27256_c(guiX, guiY);
        if (index < 0) {
            return; // blank space is not an entry
        }
        forgeElementClicked(list, index, false);
        if (open) {
            forgeElementClicked(list, index, true);
        }
    }

    private static void forgeElementClicked(GuiScrollingList list, int index, boolean doubleClick) {
        try {
            FORGE_ELEMENT_CLICKED.invoke(list, index, doubleClick);
        } catch (Exception ignored) {
            // A list that refuses the call simply does not respond; the pointer still works.
        }
    }

    /** How many entries a list holds, including the ones scrolled out of view. */
    public static int entryCount(GuiSlot list) {
        return list.getSize();
    }

    /**
     * Button fields already made readable, keyed by the concrete entry type that declared them.
     *
     * <p>
     * Extended-list entries hide their controls in private fields. Their names are not stable after
     * reobfuscation, while their types are, so the fields are discovered by type once and reused on
     * every tick after that.
     */
    private static final Map<Class<?>, Field[]> ENTRY_BUTTON_FIELDS = new HashMap<Class<?>, Field[]>();

    /** Sticky failure flag: a VM that refuses reflective access will keep refusing it. */
    private static boolean entryButtonsBroken;

    /**
     * Adds the independently clickable buttons belonging to one extended-list entry.
     *
     * <p>
     * A {@link GuiListExtended} row is only a dispatch container: options rows hold two controls, and
     * key-binding rows hold the binding and Reset controls. Treating that container as one target
     * makes the focus span labels, blank space, and unrelated controls. Field types are used instead
     * of MCP names so reobfuscation cannot invalidate the lookup.
     *
     * <p>
     * Entry drawing assigns button positions. Navigation runs on the tick after rendering, so those
     * positions are normally current; geometry that does not overlap its row is treated as not drawn
     * yet and asks the caller to retain the safe whole-row fallback.
     *
     * @param found reusable output list, to avoid allocating one for every row on every tick
     * @return true when this row should be represented only by the controls added to {@code found};
     *         false when the caller must use its existing row rectangle
     */
    public static boolean addEntryButtons(GuiSlot list, int index, List<GuiButton> found) {
        if (list instanceof GuiConfigEntries || !(list instanceof GuiListExtended) || entryButtonsBroken) {
            return false;
        }
        Object entry = ((GuiListExtended) list).getListEntry(index);
        if (!(entry instanceof GuiListExtended.IGuiListEntry)) {
            return false;
        }

        int originalSize = found.size();
        try {
            Field[] fields = entryButtonFields(entry.getClass());
            if (fields.length == 0) {
                // A key-category row is a label, not a click target. Other buttonless extended
                // entries (notably multiplayer servers) are clickable rows and keep the old target.
                return list instanceof GuiKeyBindingList;
            }
            int rowTop = entryCentreY(list, index) - list.slotHeight / 2;
            int rowBottom = rowTop + list.slotHeight;
            for (int i = 0; i < fields.length; i++) {
                Object value = fields[i].get(entry);
                if (!(value instanceof GuiButton)) {
                    continue; // null is the normal second cell of an odd options list
                }
                GuiButton button = (GuiButton) value;
                if (!button.visible || !button.enabled) {
                    continue;
                }
                if (button.width <= 0 || button.height <= 0
                    || button.yPosition + button.height <= rowTop
                    || button.yPosition >= rowBottom) {
                    removeAddedButtons(found, originalSize);
                    return false; // drawEntry has not assigned usable coordinates yet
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

    private static Field[] entryButtonFields(Class<?> entryType) {
        Field[] cached = ENTRY_BUTTON_FIELDS.get(entryType);
        if (cached != null) {
            return cached;
        }
        Field[] declared = entryType.getDeclaredFields();
        int count = 0;
        for (int i = 0; i < declared.length; i++) {
            Field field = declared[i];
            if (!Modifier.isStatic(field.getModifiers()) && GuiButton.class.isAssignableFrom(field.getType())) {
                count++;
            }
        }
        Field[] buttons = new Field[count];
        int next = 0;
        for (int i = 0; i < declared.length; i++) {
            Field field = declared[i];
            if (!Modifier.isStatic(field.getModifiers()) && GuiButton.class.isAssignableFrom(field.getType())) {
                field.setAccessible(true);
                buttons[next++] = field;
            }
        }
        ENTRY_BUTTON_FIELDS.put(entryType, buttons);
        return buttons;
    }

    private static void removeAddedButtons(List<GuiButton> found, int originalSize) {
        while (found.size() > originalSize) {
            found.remove(found.size() - 1);
        }
    }

    /** Whether private extended-entry controls could not be read on this VM. */
    public static boolean entryButtonsBroken() {
        return entryButtonsBroken;
    }

    /** Reflection is cached because focus navigation asks this on every held-direction repeat. */
    private static final Map<Class<?>, Field> SLIDER_VALUE_FIELDS = new HashMap<Class<?>, Field>();

    /** Extended-list entries own their controls instead of adding them to the screen's button list. */
    private static final Map<Class<?>, Field[]> LIST_CONTROL_FIELDS = new HashMap<Class<?>, Field[]>();

    private static boolean sliderReflectionWarning;

    /** One percent: what sound sliders display, and the floor for continuous options. */
    private static final float MIN_SLIDER_STEP = 0.01f;

    /** Step used for option sliders whose id is not an option ordinal. */
    private static final float LEGACY_SLIDER_STEP = 0.05f;

    private static final float[] STEP_PROBES = { 1f / 1024f, 1f / 512f, 1f / 256f, 1f / 128f, 1f / 64f, 1f / 32f,
        1f / 16f, 1f / 8f, 1f / 4f, 1f / 2f };

    /**
     * Adjusts a focused slider through the same path as a mouse click, by whole minimum units.
     *
     * <p>
     * Vanilla's option and sound sliders perform their own settings writes and label refreshes in
     * {@link GuiButton#mousePressed}; synthesizing a click avoids maintaining a second, incomplete
     * copy of those side effects. Forge's slider exposes the corresponding update operation itself.
     *
     * <p>
     * The unit is the slider's own smallest step -- one degree of FOV, one chunk of render distance,
     * one percent of a sound level, one displayed decimal of a Forge config slider -- and not a
     * fraction of its travel: a fixed fraction of the range moved FOV four degrees a press.
     *
     * @param units signed number of whole steps to move; negative moves towards the slider's minimum
     * @return true only when the focused owner was recognized <i>and</i> its value actually moved;
     *         a slider already at the end of its range lets the press through so the focus can still
     *         leave it, which would otherwise be impossible from the outermost control of a row
     */
    public static boolean adjustSlider(Minecraft mc, Object owner, int guiX, int guiY, int units) {
        if (owner instanceof GuiButton) {
            return adjustSlider(mc, (GuiButton) owner, units);
        }
        if (!(owner instanceof GuiListExtended) || units == 0) {
            return false;
        }
        GuiListExtended entries = (GuiListExtended) owner;
        int index = entries.func_148124_c(guiX, guiY);
        if (index < 0) {
            return false;
        }
        Object entry = entries.getListEntry(index);
        if (entry == null) {
            return false;
        }
        try {
            Field[] fields = listControlFields(entry.getClass());
            for (int i = 0; i < fields.length; i++) {
                Object value = fields[i].get(entry);
                if (value instanceof GuiButton) {
                    GuiButton button = (GuiButton) value;
                    if (guiX >= button.xPosition && guiX < button.xPosition + button.width
                        && guiY >= button.yPosition
                        && guiY < button.yPosition + button.height
                        && adjustSlider(mc, button, units)) {
                        return true;
                    }
                }
            }
        } catch (Exception refused) {
            warnSliderReflectionOnce(entry.getClass());
        }
        return false;
    }

    private static boolean adjustSlider(Minecraft mc, GuiButton button, int units) {
        if (units == 0 || !button.enabled || !button.visible) {
            return false;
        }
        if (button instanceof GuiSlider) {
            return adjustGuiSlider((GuiSlider) button, units);
        }
        if (button instanceof GuiOptionSlider) {
            Field valueField = sliderValueField(button.getClass());
            if (valueField == null) {
                warnSliderReflectionOnce(button.getClass());
                return false;
            }
            try {
                float from = valueField.getFloat(button);
                GameSettings.Options option = GameSettings.Options.getEnumOptions(button.id);
                float step = option == null ? LEGACY_SLIDER_STEP : optionStep(option, from, units < 0 ? -1 : 1);
                return nudgeSlider(mc, button, from, step, units);
            } catch (Exception refused) {
                warnSliderReflectionOnce(button.getClass());
                return false;
            }
        }
        if (isSoundSlider(mc, button)) {
            Field valueField = sliderValueField(button.getClass());
            if (valueField == null) {
                warnSliderReflectionOnce(button.getClass());
                return false;
            }
            try {
                return nudgeSlider(mc, button, valueField.getFloat(button), MIN_SLIDER_STEP, units);
            } catch (Exception refused) {
                warnSliderReflectionOnce(button.getClass());
                return false;
            }
        }
        return false;
    }

    /** Moves a vanilla slider by whole steps, through the click vanilla itself applies. */
    private static boolean nudgeSlider(Minecraft mc, GuiButton button, float from, float step, int units) {
        float target = clamp01(from + units * step);
        if (target == from) {
            return false; // at the end of its range: let the press move the focus off it
        }
        // Rounding preserves up to one pixel of travel that truncation would lose, which can be the
        // entire one-unit step on a 150-pixel slider.
        int x = button.xPosition + 4 + Math.round(target * (button.width - 8));
        int y = button.yPosition + button.height / 2;
        button.mousePressed(mc, x, y);
        button.mouseReleased(x, y);
        return true;
    }

    /**
     * One minimum step of a vanilla option, as a fraction of the slider's travel.
     *
     * <p>
     * The step lives in the option's own units -- one degree of FOV, one chunk of render distance,
     * one level of mipmapping -- and the option snaps every value to it, so it cannot be read out.
     * It is measured instead: the option is asked what value a fraction more or less travel would
     * give, smallest fractions first, and the first fraction that changes the value is a step. That
     * follows the odd snapping rules for free, anisotropic filtering's round-up-to-a-power-of-two
     * included.
     *
     * @param direction +1 towards the option's maximum, -1 towards its minimum
     */
    static float optionStep(GameSettings.Options option, float from, int direction) {
        float current = option.denormalizeValue(from);
        for (int i = 0; i < STEP_PROBES.length; i++) {
            float probe = clamp01(from + direction * STEP_PROBES[i]);
            if (probe != from && option.denormalizeValue(probe) != current) {
                return Math.max(STEP_PROBES[i], MIN_SLIDER_STEP);
            }
        }
        // Nothing that way, or an option that does not snap at all: one percent, which is the step
        // the percentage-labelled options display. The end of the range is caught by the clamp.
        return MIN_SLIDER_STEP;
    }

    private static boolean adjustGuiSlider(GuiSlider slider, int units) {
        float step = forgeSliderStep(slider);
        double next = clamp01(slider.sliderValue + units * step);
        if (next == slider.sliderValue) {
            return false; // at the end of its range: let the press move the focus off it
        }
        slider.sliderValue = next;
        slider.updateSlider(); // refreshes the label and tells the config entry, as a drag does
        return true;
    }

    /** One minimum step of a Forge slider, as a fraction of its travel. */
    static float forgeSliderStep(GuiSlider slider) {
        double range = slider.maxValue - slider.minValue;
        if (!(range > 0d)) {
            return MIN_SLIDER_STEP;
        }
        double display = slider.showDecimal ? Math.pow(10d, -Math.max(0, Math.min(4, slider.precision))) : 1d;
        return (float) Math.max(display / range, (double) MIN_SLIDER_STEP);
    }

    /**
     * Whether this button is one of the sound screen's own sliders.
     *
     * <p>
     * Only that screen has buttons whose id is a sound category, and asking the screen keeps this
     * independent of the InnerClasses attribute the old check relied on.
     */
    private static boolean isSoundSlider(Minecraft mc, GuiButton button) {
        if (mc == null || !(mc.currentScreen instanceof GuiScreenOptionsSounds)) {
            return false;
        }
        SoundCategory[] categories = SoundCategory.values();
        for (int i = 0; i < categories.length; i++) {
            if (categories[i].getCategoryId() == button.id) {
                return true;
            }
        }
        return false;
    }

    private static Field[] listControlFields(Class<?> entryClass) {
        Field[] cached = LIST_CONTROL_FIELDS.get(entryClass);
        if (cached != null) {
            return cached;
        }
        List<Field> found = new ArrayList<Field>();
        try {
            for (Class<?> type = entryClass; type != null && type != Object.class; type = type.getSuperclass()) {
                Field[] fields = type.getDeclaredFields();
                for (int i = 0; i < fields.length; i++) {
                    Field field = fields[i];
                    if (!Modifier.isStatic(field.getModifiers()) && GuiButton.class.isAssignableFrom(field.getType())) {
                        field.setAccessible(true);
                        found.add(field);
                    }
                }
            }
        } catch (Exception refused) {
            found.clear();
            warnSliderReflectionOnce(entryClass);
        }
        Field[] fields = found.toArray(new Field[found.size()]);
        LIST_CONTROL_FIELDS.put(entryClass, fields);
        return fields;
    }

    /** Finds the one mutable float declared by either vanilla slider implementation. */
    private static Field sliderValueField(Class<?> sliderClass) {
        if (SLIDER_VALUE_FIELDS.containsKey(sliderClass)) {
            return SLIDER_VALUE_FIELDS.get(sliderClass);
        }
        Field value = null;
        Field[] fields = sliderClass.getDeclaredFields();
        for (int i = 0; i < fields.length; i++) {
            Field field = fields[i];
            int modifiers = field.getModifiers();
            if (field.getType() == Float.TYPE && !Modifier.isStatic(modifiers) && !Modifier.isFinal(modifiers)) {
                if (value != null) {
                    value = null; // Ambiguous is safer than writing an unrelated float.
                    break;
                }
                value = field;
            }
        }
        try {
            if (value != null) {
                value.setAccessible(true);
            }
        } catch (Exception refused) {
            value = null;
        }
        SLIDER_VALUE_FIELDS.put(sliderClass, value);
        return value;
    }

    private static float clamp01(float value) {
        return Math.max(0f, Math.min(1f, value));
    }

    private static double clamp01(double value) {
        return Math.max(0d, Math.min(1d, value));
    }

    private static void warnSliderReflectionOnce(Class<?> sliderClass) {
        if (!sliderReflectionWarning) {
            sliderReflectionWarning = true;
            com.controllergtnh.proxy.CommonProxy.log
                .warn("Could not read " + sliderClass.getName() + "; controller left/right will navigate past it.");
        }
    }

    public static int listWidth(GuiSlot list) {
        return list.getListWidth();
    }

    /**
     * Centre of one entry, in screen coordinates.
     *
     * <p>
     * The arithmetic is the inverse of {@code func_148124_c}, which turns a coordinate back into an
     * entry index -- the same formula the list itself uses to decide what the mouse is over, so a
     * click aimed at this point is guaranteed to land on the entry it was aimed at.
     */
    public static int entryCentreY(GuiSlot list, int index) {
        return list.top + list.headerPadding
            + index * list.slotHeight
            - list.getAmountScrolled()
            + 4
            + list.slotHeight / 2;
    }

    public static int entryCentreX(GuiSlot list) {
        return list.left + list.width / 2;
    }

    /** Left edge of the entry's primary controller target. */
    public static int entryTargetLeft(GuiSlot list, int index) {
        if (list instanceof GuiConfigEntries) {
            GuiConfigEntries entries = (GuiConfigEntries) list;
            if (entries.getListEntry(index) instanceof GuiConfigEntries.CategoryEntry) {
                return entries.getListWidth() / 2 - 150;
            }
            return entries.controlX;
        }
        return entryCentreX(list) - list.getListWidth() / 2;
    }

    /** Width of the entry's primary controller target. */
    public static int entryTargetWidth(GuiSlot list, int index) {
        if (list instanceof GuiConfigEntries) {
            GuiConfigEntries entries = (GuiConfigEntries) list;
            if (entries.getListEntry(index) instanceof GuiConfigEntries.CategoryEntry) {
                return 300;
            }
            return Math.max(1, entries.controlWidth);
        }
        return list.getListWidth();
    }

    /** Height of the entry's primary controller target. */
    public static int entryTargetHeight(GuiSlot list, int index) {
        return list instanceof GuiConfigEntries ? 18 : list.slotHeight;
    }

    /**
     * Selects the entry of a scrolling list that sits at a point, and optionally opens it as well.
     *
     * <p>
     * Plain lists distinguish a single click from a double one, and do different things with them:
     * the world list selects a world on one click and <i>loads</i> it on two. Extended lists instead
     * dispatch a real press and release to their entry exactly once; treating {@code open} as a
     * second press would immediately undo toggles such as Forge's boolean config entry.
     *
     * <p>
     * The index comes from the list itself, using the same coordinate-to-entry function it uses to
     * decide what the mouse is over, so this cannot disagree with what is drawn. Blank space between
     * rows is not an entry and produces no activation.
     */
    public static void activateListEntry(GuiSlot list, int x, int y, boolean open) {
        int index = list.func_148124_c(x, y);
        if (index < 0) {
            return;
        }
        if (list instanceof GuiListExtended) {
            GuiListExtended extended = (GuiListExtended) list;
            extended.func_148179_a(x, y, 0);
            if (list instanceof GuiConfigEntries) {
                ((GuiConfigEntries) list).mouseClicked(x, y, 0);
            }
            extended.func_148181_b(x, y, 0);
            return;
        }
        list.elementClicked(index, false, x, y);
        if (open) {
            list.elementClicked(index, true, x, y);
        }
    }

    public static void close(Minecraft mc) {
        if (mc.currentScreen != null && mc.thePlayer != null) {
            mc.thePlayer.closeScreen();
        }
    }

    public static void key(GuiScreen screen, char typedChar, int keyCode) {
        screen.keyTyped(typedChar, keyCode);
    }
}
