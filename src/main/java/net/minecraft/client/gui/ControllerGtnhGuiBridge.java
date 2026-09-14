package net.minecraft.client.gui;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;

import cpw.mods.fml.client.GuiScrollingList;
import cpw.mods.fml.client.config.GuiConfigEntries;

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
     * The names below were read out of the shipped class file rather than guessed. {@code top} and
     * {@code listWidth} are deliberately absent: those two are remapped inside the jar, so naming
     * them would work in development and fail for players.
     */
    private static final Field FORGE_LEFT = forgeField("left");

    private static final Field FORGE_BOTTOM = forgeField("bottom");

    private static final Field FORGE_SLOT_HEIGHT = forgeField("slotHeight");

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

    public static int forgeLeft(GuiScrollingList list) {
        return forgeInt(FORGE_LEFT, list);
    }

    public static int forgeBottom(GuiScrollingList list) {
        return forgeInt(FORGE_BOTTOM, list);
    }

    public static int forgeSlotHeight(GuiScrollingList list) {
        return forgeInt(FORGE_SLOT_HEIGHT, list);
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
     * Worked out by bisection through the list's own public coordinate-to-entry function, because the
     * two fields that function is built on are the remapped ones. The search stops at the list's
     * bottom edge: above it the function answers -1, and below it it answers -1 again, so a search
     * crossing that boundary would not be searching anything monotonic.
     */
    public static int forgeEntryTop(GuiScrollingList list, int index, int probeX) {
        int low = 0;
        int high = forgeBottom(list);
        while (low < high) {
            int mid = (low + high) / 2;
            if (list.func_27256_c(probeX, mid) < index) {
                low = mid + 1;
            } else {
                high = mid;
            }
        }
        return list.func_27256_c(probeX, low) == index ? low : -1;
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
