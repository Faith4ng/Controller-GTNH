package com.controllergtnh.client.focus.adapter;

import java.lang.reflect.Field;

import net.minecraft.client.gui.inventory.ControllerGtnhCreativeScroll;
import net.minecraft.client.gui.inventory.GuiContainerCreative;

import com.controllergtnh.client.focus.RectSink;
import com.controllergtnh.client.focus.ScreenAdapter;
import com.controllergtnh.client.focus.UiNodeSink;

/** Screen-level creative-inventory reveal; it is not a capability of any individual slot. */
public final class CreativeScreenAdapter implements ScreenAdapter {

    /** Fraction of the list per press; sixteen presses cover a tab. */
    public static final float STEP = 1f / 16f;

    private static Field currentScroll;
    private static boolean broken;

    @Override
    public boolean supports(Object screen) {
        return GuiContainerCreative.class.isInstance(screen);
    }

    @Override
    public void collect(Object screen, UiNodeSink out) {}

    @Override
    public void visitSnapCandidates(Object screen, RectSink out) {}

    /** True once the reflective lookup has been tried and failed; the caller logs this once. */
    public static boolean isBroken() {
        return broken;
    }

    @Override
    public boolean revealScreen(Object screen, int step) {
        if (!supports(screen) || step == 0 || !ControllerGtnhCreativeScroll.hasScrollableContainer(screen)) {
            return false;
        }
        Field field = currentScrollField();
        if (field == null) {
            return false;
        }
        try {
            GuiContainerCreative gui = GuiContainerCreative.class.cast(screen);
            float current = field.getFloat(gui);
            float next = clamp(current + step * STEP);
            if (next == current) {
                return false;
            }
            field.setFloat(gui, next);
            ControllerGtnhCreativeScroll.scrollTo(screen, next);
            return true;
        } catch (IllegalAccessException refused) {
            broken = true;
            return false;
        }
    }

    public static float clamp(float scroll) {
        return scroll < 0f ? 0f : (scroll > 1f ? 1f : scroll);
    }

    /**
     * Finds the creative screen's private scroll fraction under either development or runtime name.
     * A failed lookup is sticky: another frame on the same VM will not make access start working.
     */
    private static Field currentScrollField() {
        if (currentScroll != null || broken) {
            return currentScroll;
        }
        String[] names = { "currentScroll", "field_147067_x" };
        for (int i = 0; i < names.length; i++) {
            try {
                Field field = GuiContainerCreative.class.getDeclaredField(names[i]);
                field.setAccessible(true);
                currentScroll = field;
                return field;
            } catch (NoSuchFieldException notThisName) {
                // try the next naming scheme
            } catch (RuntimeException refused) {
                break;
            }
        }
        broken = true;
        return null;
    }
}
