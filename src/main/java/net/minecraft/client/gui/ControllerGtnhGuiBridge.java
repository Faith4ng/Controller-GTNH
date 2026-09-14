package net.minecraft.client.gui;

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

    public static void close(Minecraft mc) {
        if (mc.currentScreen != null && mc.thePlayer != null) {
            mc.thePlayer.closeScreen();
        }
    }

    public static void key(GuiScreen screen, char typedChar, int keyCode) {
        screen.keyTyped(typedChar, keyCode);
    }
}
