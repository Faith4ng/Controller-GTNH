package net.minecraft.client.gui.inventory;

import java.lang.reflect.Field;

/**
 * Scrolls the creative item list from the controller.
 *
 * <p>
 * This class lives in a vanilla package because {@code GuiContainerCreative.ContainerCreative} is
 * package-private: from here {@code inventorySlots} and {@code scrollTo} are ordinary compile-time
 * references, which reobfuscation remaps to SRG names for players. Only {@code currentScroll} is out
 * of reach -- it is private -- so that one field is read reflectively, trying both its development
 * and its obfuscated name, because a reflective string is not remapped by the build.
 */
public final class ControllerGtnhCreativeScroll {

    /** Fraction of the list per press; sixteen presses cover a tab. */
    public static final float STEP = 1f / 16f;

    private static Field currentScroll;
    private static boolean broken;

    private ControllerGtnhCreativeScroll() {}

    /** Whether this screen has an item list worth scrolling. */
    public static boolean isScrollable(Object screen) {
        return screen instanceof GuiContainerCreative;
    }

    /** True once the reflective lookup has been tried and failed; the caller logs this once. */
    public static boolean isBroken() {
        return broken;
    }

    /**
     * @param notches positive reveals later items (a wheel-down equivalent), negative goes back
     * @return whether the list actually moved
     */
    public static boolean scroll(Object screen, int notches) {
        if (!(screen instanceof GuiContainerCreative) || notches == 0) {
            return false;
        }
        GuiContainerCreative gui = (GuiContainerCreative) screen;
        if (!(gui.inventorySlots instanceof GuiContainerCreative.ContainerCreative)) {
            return false;
        }
        Field field = currentScrollField();
        if (field == null) {
            return false;
        }
        try {
            float current = field.getFloat(gui);
            float next = clamp(current + notches * STEP);
            if (next == current) {
                return false;
            }
            field.setFloat(gui, next);
            ((GuiContainerCreative.ContainerCreative) gui.inventorySlots).scrollTo(next);
            return true;
        } catch (IllegalAccessException e) {
            broken = true;
            return false;
        }
    }

    public static float clamp(float scroll) {
        return scroll < 0f ? 0f : (scroll > 1f ? 1f : scroll);
    }

    private static Field currentScrollField() {
        if (currentScroll != null || broken) {
            return currentScroll;
        }
        String[] names = { "currentScroll", "field_147067_x" };
        for (String name : names) {
            try {
                Field f = GuiContainerCreative.class.getDeclaredField(name);
                f.setAccessible(true);
                currentScroll = f;
                return f;
            } catch (NoSuchFieldException notThisName) {
                // try the next naming scheme
            } catch (RuntimeException e) {
                break;
            }
        }
        broken = true;
        return null;
    }
}
