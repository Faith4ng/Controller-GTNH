package com.controllergtnh.client.menu;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;

/**
 * The sole drawing seam for the menu atlas. The panel is intentionally a small pixel-art map so
 * that its silhouette remains easy to inspect and change without introducing a texture asset.
 */
public final class MenuAtlas {

    public enum State {
        NORMAL,
        ACTIVE,
        HOVERED
    }

    private static final String[] PANEL_PIXELS = {
        "....." + "BBBBB" + "BBBBB" + "BBBBB" + "BBBBB" + "....." + "SSSS" + "SSSS",
        ".." + "BBBBB" + "BBBBB" + "BBBBB" + "BBBBB" + "BBBBB" + "B" + ".." + "SSSS" + "SSSS",
        "." + "BBBBB" + "BBBBB" + "BBBBB" + "BBBBB" + "BBBBB" + "BBB" + "." + "PPPP" + "PPPP",
        "BBBBB" + "BBBBB" + "BBBBB" + "BBBBB" + "BBBBB" + "BBBBB" + "PPPP" + "PPPP",
        "BBBBB" + "BBBBB" + "BBBBB" + "BBBBB" + "BBBBB" + "BBBBB" + "PPPP" + "PPPP",
        "BBBBB" + "BBBBB" + "BBBBB" + "BBBBB" + "BBBBB" + "BBBBB" + "PPPP" + "PPPP",
        "BBBBB" + "BBBBB" + "BBBBB" + "BBBBB" + "BBBBB" + "BBBBB" + "PPPP" + "PPPP",
        "BBBBB" + "BBBBB" + "BBBBB" + "BBBBB" + "BBBBB" + "BBBBB" + "PPPP" + "PPPP",
        "BBBBB" + "BBBBB" + "BBBBB" + "BBBBB" + "BBBBB" + "BBBBB" + "PPPP" + "PPPP",
        "BBBBB" + "BBBBB" + "BBBBB" + "BBBBB" + "BBBBB" + "BBBBB" + "PPPP" + "PPPP",
        "BBBBB" + "BBBBB" + "BBBBB" + "BBBBB" + "BBBBB" + "BBBBB" + "PPPP" + "PPPP",
        "BBBBB" + "BBBBB" + "BBBBB" + "BBBBB" + "BBBBB" + "BBBBB" + "PPPP" + "PPPP",
        "BBBBB" + "BBBBB" + "BBBBB" + "BBBBB" + "BBBBB" + "BBBBB" + "PPPP" + "PPPP",
        "BBBBB" + "BBBBB" + "BBBBB" + "BBBBB" + "BBBBB" + "BBBBB" + "PPPP" + "PPPP",
        "BBTTT" + "TTTTT" + "TBBBB" + "BBBBT" + "TTTTT" + "TTBBB" + "PPPP" + "PPPP",
        "BBTTT" + "TTTTT" + "TBBBB" + "BBBBT" + "TTTTT" + "TTBBB" + "PPPP" + "PPPP",
        ".." + "BB" + "TTTTT" + "TTTT" + "BBBB" + "TTTTT" + "TTTT" + "BB" + ".." + "PPPP" + "PPPP",
        "..." + "GGGGGG" + "............" + "GGGGGG" + "..." + "PPPP" + "PPPP",
        "...." + "GGGGGG" + ".........." + "GGGGGG" + "...." + "SSSS" + "SSSS",
        "....." + "GGGGGG" + "........" + "GGGGGG" + "....." + "SSSS" + "SSSS",
        ".............................." + "SSSS" + "SSSS", ".............................." + "SSSS" + "SSSS" };

    private static final PhysicalButton[] STRIP_BUTTONS = { PhysicalButton.PADDLE_L4, PhysicalButton.PADDLE_R4,
        PhysicalButton.PADDLE_L5, PhysicalButton.PADDLE_R5, PhysicalButton.CLICK_LEFT_TRIG,
        PhysicalButton.CLICK_RIGHT_TRIG, PhysicalButton.CLICK_LEFT_PAD, PhysicalButton.CLICK_RIGHT_PAD };

    private MenuAtlas() {}

    /** Draw the 38 by 22 texture-space pixel map at the supplied display-space origin. */
    public static void drawPanel(int x, int y) {
        for (int row = 0; row < PANEL_PIXELS.length; row++) {
            String pixels = PANEL_PIXELS[row];
            for (int column = 0; column < pixels.length(); column++) {
                Gui.drawRect(
                    x + column * LayoutGeometry.SCALE,
                    y + row * LayoutGeometry.SCALE,
                    x + (column + 1) * LayoutGeometry.SCALE,
                    y + (row + 1) * LayoutGeometry.SCALE,
                    colorForPixel(pixels.charAt(column)));
            }
        }

        // The strip is the visual index for controls that are on the underside or are not
        // reachable by pointing at the front face. Keep labels compact so the 20 px cards fit.
        for (int i = 0; i < STRIP_BUTTONS.length; i++) {
            PhysicalButton button = STRIP_BUTTONS[i];
            int column = i % 2;
            int row = i / 2;
            int labelX = x + (30 + column * 4) * LayoutGeometry.SCALE + 1;
            int labelY = y + (2 + row * 4) * LayoutGeometry.SCALE + 1;
            Minecraft.getMinecraft().fontRenderer.drawString(shortLabel(button), labelX, labelY, 0xFFFFFFFF);
        }
    }

    private static int colorForPixel(char pixel) {
        switch (pixel) {
            case 'B':
                return 0xFF59636D;
            case 'G':
                return 0xFF414A52;
            case 'T':
                return 0xFF30363D;
            case 'P':
                return 0xFF69747E;
            case 'S':
                return 0xFF252A30;
            case '.':
            default:
                return 0xFF171B20;
        }
    }

    private static String shortLabel(PhysicalButton button) {
        String label = button.label;
        if ("TrigL".equals(label)) {
            return "TL";
        }
        if ("TrigR".equals(label)) {
            return "TR";
        }
        if ("PadL".equals(label)) {
            return "PL";
        }
        if ("PadR".equals(label)) {
            return "PR";
        }
        return label;
    }

    /** Draw one icon in its requested state; geometry follows the control's physical position. */
    public static void drawIcon(PhysicalButton button, State state, int x, int y, int w, int h) {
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
        int outline = 0xFF111418;
        int cutout = 0xFF20252A;

        if (button == PhysicalButton.L1 || button == PhysicalButton.R1) {
            Gui.drawRect(x, y, x + w, y + h, outline);
            Gui.drawRect(scale16(x, w, 1), scale16(y, h, 4), scale16(x, w, 15), scale16(y, h, 12), color);
            Gui.drawRect(scale16(x, w, 3), scale16(y, h, 6), scale16(x, w, 13), scale16(y, h, 10), cutout);
            return;
        }
        if (isDpad(button)) {
            Gui.drawRect(x, y, x + w, y + h, outline);
            Gui.drawRect(scale16(x, w, 6), scale16(y, h, 2), scale16(x, w, 10), scale16(y, h, 14), color);
            Gui.drawRect(scale16(x, w, 2), scale16(y, h, 6), scale16(x, w, 14), scale16(y, h, 10), color);
            Gui.drawRect(scale16(x, w, 7), scale16(y, h, 7), scale16(x, w, 9), scale16(y, h, 9), cutout);
            return;
        }
        if (isStripButton(button)) {
            int centerX = x + w / 2;
            int centerY = y + h * 3 / 4;
            int radius = Math.min(w, h) / 4;
            drawDisc(centerX, centerY, radius, outline);
            drawDisc(centerX, centerY, Math.max(1, radius - 1), color);
            drawDisc(centerX, centerY, Math.max(1, radius / 3), cutout);
            return;
        }
        if (isFaceButton(button) || button == PhysicalButton.STICK_LEFT_PRESS
            || button == PhysicalButton.STICK_RIGHT_PRESS) {
            int centerX = x + w / 2;
            int centerY = y + h / 2;
            int radius = Math.min(w, h) / 2;
            drawDisc(centerX, centerY, radius, outline);
            drawDisc(centerX, centerY, Math.max(1, radius - 1), color);
            drawDisc(centerX, centerY, Math.max(1, radius / 3), cutout);
            if (button == PhysicalButton.STICK_LEFT_PRESS || button == PhysicalButton.STICK_RIGHT_PRESS) {
                drawDisc(centerX, centerY, Math.max(1, radius / 5), color);
            }
            return;
        }

        int centerX = x + w / 2;
        int centerY = y + h / 2;
        int radius = Math.min(w, h) / 2;
        drawDisc(centerX, centerY, radius, outline);
        drawDisc(centerX, centerY, Math.max(1, radius - 1), color);
        drawDisc(centerX, centerY, Math.max(1, radius / 3), cutout);
    }

    /** Draws a filled circle one pixel row at a time; no texture is needed for a round shape. */
    private static void drawDisc(int centerX, int centerY, int radius, int color) {
        for (int row = -radius; row < radius; row++) {
            int half = (int) Math.sqrt((double) (radius * radius - row * row));
            Gui.drawRect(centerX - half, centerY + row, centerX + half, centerY + row + 1, color);
        }
    }

    /**
     * Maps a coordinate on a 16-unit design grid onto a box of the given extent. Hit rectangles are
     * 10, 20 and 25 px wide, so shapes have to scale rather than assume one icon size.
     */
    private static int scale16(int origin, int extent, int units) {
        return origin + extent * units / 16;
    }

    private static boolean isDpad(PhysicalButton button) {
        return button == PhysicalButton.DPAD_UP || button == PhysicalButton.DPAD_DOWN
            || button == PhysicalButton.DPAD_LEFT
            || button == PhysicalButton.DPAD_RIGHT;
    }

    private static boolean isFaceButton(PhysicalButton button) {
        return button == PhysicalButton.A || button == PhysicalButton.B
            || button == PhysicalButton.X
            || button == PhysicalButton.Y;
    }

    private static boolean isStripButton(PhysicalButton button) {
        return button == PhysicalButton.PADDLE_L4 || button == PhysicalButton.PADDLE_L5
            || button == PhysicalButton.PADDLE_R4
            || button == PhysicalButton.PADDLE_R5
            || button == PhysicalButton.CLICK_LEFT_TRIG
            || button == PhysicalButton.CLICK_RIGHT_TRIG
            || button == PhysicalButton.CLICK_LEFT_PAD
            || button == PhysicalButton.CLICK_RIGHT_PAD;
    }

    /** Draw a filled analogue trigger bar. */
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

    /** Draw a cap offset by the live stick vector. */
    public static void drawStickCap(boolean left, float dx, float dy, boolean pressed, int x, int y, int size) {
        int offsetX = Math.round(dx * size / 5f);
        int offsetY = Math.round(dy * size / 5f);
        int color = pressed ? 0xFFE6B84C : (left ? 0xFF6FAFE0 : 0xFFD0D5DA);
        int centerX = x + size / 2 + offsetX;
        int centerY = y + size / 2 + offsetY;
        int radius = size / 2;
        drawDisc(centerX, centerY, radius, 0xFF111418);
        drawDisc(centerX, centerY, Math.max(1, radius - 1), color);
        drawDisc(centerX, centerY, Math.max(1, radius / 3), 0xFF20252A);
    }

    /** Draw the small warning exclamation mark. */
    public static void drawMissingMappingMark(int x, int y) {
        Gui.drawRect(x, y, x + 4, y + 15, 0xFFD94A45);
        Gui.drawRect(x + 1, y + 2, x + 3, y + 10, 0xFFFFE6A3);
        Gui.drawRect(x + 1, y + 12, x + 3, y + 14, 0xFFFFE6A3);
    }

    /** Draw the 16 by 16 stick-settings entry glyph. */
    public static void drawWrench(int x, int y, boolean hovered) {
        int color = hovered ? 0xFF6FAFE0 : 0xFFD0D5DA;
        Gui.drawRect(x + 3, y + 2, x + 8, y + 7, color);
        Gui.drawRect(x + 6, y + 5, x + 13, y + 10, color);
        Gui.drawRect(x + 10, y + 8, x + 14, y + 13, color);
        Gui.drawRect(x + 2, y + 11, x + 6, y + 15, color);
        Gui.drawRect(x + 4, y + 12, x + 6, y + 14, 0xFF20252A);
    }

    /** Draw the 16 by 16 delete/解绑 glyph. */
    public static void drawUnbind(int x, int y) {
        int color = 0xFFD94A45;
        Gui.drawRect(x + 3, y + 4, x + 13, y + 6, color);
        Gui.drawRect(x + 5, y + 6, x + 11, y + 14, color);
        Gui.drawRect(x + 6, y + 2, x + 10, y + 4, color);
        Gui.drawRect(x + 7, y + 7, x + 8, y + 12, 0xFF20252A);
        Gui.drawRect(x + 10, y + 7, x + 11, y + 12, 0xFF20252A);
    }

    /** Draw the 20 by 20 controller-menu entry glyph. */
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
