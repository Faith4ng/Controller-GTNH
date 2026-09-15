package com.controllergtnh.client.menu;

import net.minecraft.client.gui.Gui;

/**
 * The sole drawing seam for the menu atlas. The placeholder primitives can later be replaced by
 * texture blits without changing any screen or widget call sites.
 */
public final class MenuAtlas {

    public enum State {
        NORMAL,
        ACTIVE,
        HOVERED
    }

    private MenuAtlas() {}

    /** §5.2 hand-held base area: draw the single panel background. */
    public static void drawPanel(int x, int y) {
        Gui.drawRect(x, y, x + 190, y + 120, 0xFF252A30);
        Gui.drawRect(x + 3, y + 3, x + 187, y + 117, 0xFF59636D);
        Gui.drawRect(x + 7, y + 7, x + 183, y + 113, 0xFF30363D);
        Gui.drawRect(x + 45, y + 50, x + 80, y + 95, 0xFF20252A);
        Gui.drawRect(x + 110, y + 50, x + 145, y + 95, 0xFF20252A);
    }

    /** §5.2 three-row panel icon area: draw one button icon in its requested state. */
    public static void drawIcon(PhysicalButton button, State state, int x, int y) {
        int color;
        switch (state) {
            case ACTIVE:
                color = 0xFFE6B84C;
                break;
            case HOVERED:
                color = 0xFF6FAFE0;
                break;
            case NORMAL:
            default:
                color = 0xFFD0D5DA;
                break;
        }
        Gui.drawRect(x, y, x + 16, y + 16, 0xFF111418);
        Gui.drawRect(x + 1, y + 1, x + 15, y + 15, color);
        Gui.drawRect(x + 3, y + 3, x + 13, y + 13, 0xFF20252A);

        String label = button.label;
        if (label.startsWith("Dpad")) {
            Gui.drawRect(x + 6, y + 3, x + 10, y + 13, color);
            Gui.drawRect(x + 3, y + 6, x + 13, y + 10, color);
        } else if (label.startsWith("Trig")) {
            Gui.drawRect(x + 4, y + 4, x + 12, y + 12, color);
            Gui.drawRect(x + 6, y + 6, x + 10, y + 10, 0xFF20252A);
        } else if (label.startsWith("Pad")) {
            Gui.drawRect(x + 4, y + 4, x + 12, y + 12, color);
            Gui.drawRect(x + 6, y + 6, x + 10, y + 10, 0xFF20252A);
            Gui.drawRect(x + 3, y + 7, x + 13, y + 9, color);
        } else if (label.startsWith("L") || label.startsWith("R")) {
            Gui.drawRect(x + 4, y + 4, x + 12, y + 12, color);
            Gui.drawRect(x + 6, y + 6, x + 10, y + 10, 0xFF20252A);
        } else {
            Gui.drawRect(x + 5, y + 5, x + 11, y + 11, color);
            Gui.drawRect(x + 7, y + 7, x + 9, y + 9, 0xFF20252A);
        }
    }

    /** §5.2 trigger-bar area: draw a filled analogue trigger bar. */
    public static void drawTriggerBar(PhysicalAxis axis, float value, int x, int y) {
        float clamped = value;
        if (clamped < 0f) {
            clamped = 0f;
        } else if (clamped > 1f) {
            clamped = 1f;
        }
        int width = 24;
        int filled = (int) ((width - 2) * clamped);
        int color = axis == PhysicalAxis.TRIGGER_LEFT ? 0xFF6FAFE0 : 0xFFE6B84C;
        Gui.drawRect(x, y, x + width, y + 5, 0xFF111418);
        if (filled > 0) {
            Gui.drawRect(x + 1, y + 1, x + 1 + filled, y + 4, color);
        }
    }

    /** §5.2 stick-cap area: draw a cap offset by the live stick vector. */
    public static void drawStickCap(boolean left, float dx, float dy, boolean pressed, int x, int y) {
        int offsetX = Math.round(dx * 5f);
        int offsetY = Math.round(dy * 5f);
        int color = pressed ? 0xFFE6B84C : (left ? 0xFF6FAFE0 : 0xFFD0D5DA);
        int centerX = x + 8 + offsetX;
        int centerY = y + 8 + offsetY;
        Gui.drawRect(centerX - 6, centerY - 6, centerX + 6, centerY + 6, 0xFF111418);
        Gui.drawRect(centerX - 4, centerY - 4, centerX + 4, centerY + 4, color);
        Gui.drawRect(centerX - 1, centerY - 1, centerX + 1, centerY + 1, 0xFF20252A);
    }

    /** §5.2 missing-mapping area: draw the small warning exclamation mark. */
    public static void drawMissingMappingMark(int x, int y) {
        Gui.drawRect(x, y, x + 4, y + 15, 0xFFD94A45);
        Gui.drawRect(x + 1, y + 2, x + 3, y + 10, 0xFFFFE6A3);
        Gui.drawRect(x + 1, y + 12, x + 3, y + 14, 0xFFFFE6A3);
    }

    /** §5.2 wrench area: draw the 16 by 16 stick-settings entry glyph. */
    public static void drawWrench(int x, int y, boolean hovered) {
        int color = hovered ? 0xFF6FAFE0 : 0xFFD0D5DA;
        Gui.drawRect(x + 3, y + 2, x + 8, y + 7, color);
        Gui.drawRect(x + 6, y + 5, x + 13, y + 10, color);
        Gui.drawRect(x + 10, y + 8, x + 14, y + 13, color);
        Gui.drawRect(x + 2, y + 11, x + 6, y + 15, color);
        Gui.drawRect(x + 4, y + 12, x + 6, y + 14, 0xFF20252A);
    }

    /** §5.2 unbind area: draw the 16 by 16 delete/解绑 glyph. */
    public static void drawUnbind(int x, int y) {
        int color = 0xFFD94A45;
        Gui.drawRect(x + 3, y + 4, x + 13, y + 6, color);
        Gui.drawRect(x + 5, y + 6, x + 11, y + 14, color);
        Gui.drawRect(x + 6, y + 2, x + 10, y + 4, color);
        Gui.drawRect(x + 7, y + 7, x + 8, y + 12, 0xFF20252A);
        Gui.drawRect(x + 10, y + 7, x + 11, y + 12, 0xFF20252A);
    }

    /** §5.2 entry-button area: draw the 20 by 20 controller-menu entry glyph. */
    public static void drawEntryIcon(int x, int y, boolean hovered) {
        int frame = hovered ? 0xFF6FAFE0 : 0xFF707070;
        int icon = hovered ? 0xFFFFFFFF : 0xFFD0D0D0;
        Gui.drawRect(x, y, x + 20, y + 20, frame);
        Gui.drawRect(x + 1, y + 1, x + 19, y + 19, 0xFF202020);
        Gui.drawRect(x + 3, y + 7, x + 17, y + 15, icon);
        Gui.drawRect(x + 5, y + 5, x + 15, y + 16, icon);
        Gui.drawRect(x + 6, y + 8, x + 8, y + 13, 0xFF202020);
        Gui.drawRect(x + 4, y + 10, x + 10, y + 12, 0xFF202020);
        Gui.drawRect(x + 13, y + 9, x + 15, y + 11, 0xFF202020);
        Gui.drawRect(x + 11, y + 12, x + 13, y + 14, 0xFF202020);
    }
}
