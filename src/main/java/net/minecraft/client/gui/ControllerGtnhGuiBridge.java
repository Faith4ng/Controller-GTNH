package net.minecraft.client.gui;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;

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

    /**
     * Opens the entry of a scrolling list that sits at a point.
     *
     * <p>
     * The list's own click handler distinguishes a single click from a double one, and does different
     * things with them: the world list selects a world on one click and <i>loads</i> it on two. Aiming
     * a controller at a world and pressing the button is the double click as far as a player is
     * concerned, so that is what gets delivered -- after the single click, so the selection and the
     * buttons that depend on it stay consistent.
     *
     * <p>
     * The index comes from the list itself, using the same coordinate-to-entry function it uses to
     * decide what the mouse is over, so this cannot disagree with what is drawn.
     */
    public static void activateListEntry(GuiSlot list, int x, int y) {
        int index = list.func_148124_c(x, y);
        if (index >= 0) {
            list.elementClicked(index, false, x, y);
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
