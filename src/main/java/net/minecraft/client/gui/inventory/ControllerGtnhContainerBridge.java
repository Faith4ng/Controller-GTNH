package net.minecraft.client.gui.inventory;

/**
 * Reads the protected geometry of a container screen.
 *
 * <p>
 * {@code guiLeft} and {@code guiTop} are {@code protected}, and a protected member is reachable
 * only from its own package. {@link GuiContainer} lives in this one, so this class does too -- the
 * same trick {@link ControllerGtnhGuiBridge} uses for {@code GuiScreen}, kept separate because a
 * screen and a container screen are in different packages and one class cannot sit in both.
 *
 * <p>
 * The alternative was to recompute the origin from {@code xSize} and {@code ySize}, which are also
 * protected, or to reflect on the fields, whose names change under reobfuscation and would leave
 * every player with a silently misplaced cursor.
 */
public final class ControllerGtnhContainerBridge {

    private ControllerGtnhContainerBridge() {}

    /** Screen coordinate of the container's left edge, i.e. where slot x=0 starts. */
    public static int left(GuiContainer screen) {
        return screen.guiLeft;
    }

    /** Screen coordinate of the container's top edge, i.e. where slot y=0 starts. */
    public static int top(GuiContainer screen) {
        return screen.guiTop;
    }
}
