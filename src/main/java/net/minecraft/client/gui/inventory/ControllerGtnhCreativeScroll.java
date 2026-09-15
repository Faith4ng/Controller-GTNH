package net.minecraft.client.gui.inventory;

/**
 * Same-package bridge to the creative inventory's package-private container implementation.
 *
 * <p>
 * {@code GuiContainerCreative.ContainerCreative} and its {@code scrollTo} method cannot be named by
 * the adapter package. Everything else -- screen recognition, private-field reflection, clamping and
 * sticky failure state -- remains with {@code CreativeScreenAdapter}, which owns the behaviour.
 */
public final class ControllerGtnhCreativeScroll {

    private ControllerGtnhCreativeScroll() {}

    /** Whether this creative screen currently owns the item-list container that can be scrolled. */
    public static boolean hasScrollableContainer(Object screen) {
        if (!GuiContainerCreative.class.isInstance(screen)) {
            return false;
        }
        GuiContainerCreative gui = GuiContainerCreative.class.cast(screen);
        return GuiContainerCreative.ContainerCreative.class.isInstance(gui.inventorySlots);
    }

    /** Calls the package-private creative item-list operation after {@link #hasScrollableContainer}. */
    public static void scrollTo(Object screen, float position) {
        GuiContainerCreative gui = GuiContainerCreative.class.cast(screen);
        GuiContainerCreative.ContainerCreative.class.cast(gui.inventorySlots)
            .scrollTo(position);
    }
}
