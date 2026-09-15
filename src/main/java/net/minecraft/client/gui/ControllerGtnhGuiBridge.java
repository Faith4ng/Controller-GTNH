package net.minecraft.client.gui;

import java.util.List;

/**
 * The small same-package bridge for controller GUI input.
 *
 * <p>
 * Only members whose Java access rules require this package remain here: {@code buttonList}; the
 * four protected {@link GuiScreen} input methods; and {@link GuiSlot#getSize()} plus
 * {@link GuiSlot#elementClicked(int, boolean, int, int)}. Geometry, reflection, adapter selection and
 * node behaviour belong to the adapter that understands them.
 *
 * <p>
 * Package access avoids an access transformer, mixin or reflective member name. These compile-time
 * calls are remapped to SRG names by reobfuscation, so they work both in development and for players.
 * The press, drag and release methods mirror {@code GuiScreen.handleMouseInput}'s own lifecycle.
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

    /** Sends a key press through the screen's own protected handling path. */
    public static void key(GuiScreen screen, char typedChar, int keyCode) {
        screen.keyTyped(typedChar, keyCode);
    }

    /** Returned as-is: copying the protected button list would allocate once per scan. */
    @SuppressWarnings("unchecked")
    public static List<GuiButton> buttons(GuiScreen screen) {
        return screen.buttonList;
    }

    /** How many logical rows the list owns, including rows outside its viewport. */
    public static int entryCount(GuiSlot list) {
        return list.getSize();
    }

    /** Calls the protected plain-list selection hook. */
    public static void elementClicked(GuiSlot list, int index, boolean doubleClick, int x, int y) {
        list.elementClicked(index, doubleClick, x, y);
    }
}
