package net.minecraft.client.gui;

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
    public static void key(GuiScreen screen, char typedChar, int keyCode) {
        screen.keyTyped(typedChar, keyCode);
    }
}
