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

    private static final int PANEL_OUTLINE = 0xFF10141A;
    private static final String[] FACE_A = { ".#.", "#.#", "###", "#.#", "#.#" };
    private static final String[] FACE_B = { "##.", "#.#", "##.", "#.#", "##." };
    private static final String[] FACE_X = { "#.#", "#.#", ".#.", "#.#", "#.#" };
    private static final String[] FACE_Y = { "#.#", "#.#", ".#.", ".#.", ".#." };

    private MenuAtlas() {}

    /** Draw the 76 by 44 pixel map at the supplied display-space origin. */
    public static void drawPanel(int x, int y) {
        for (int row = 0; row < LayoutGeometry.MAP_H; row++) {
            String pixels = LayoutGeometry.PANEL_MAP[row];
            int column = 0;
            while (column < LayoutGeometry.MAP_W) {
                char pixel = pixels.charAt(column);
                int start = column;
                while (column + 1 < LayoutGeometry.MAP_W && pixels.charAt(column + 1) == pixel) {
                    column++;
                }
                if (pixel != '.') {
                    Gui.drawRect(
                        x + start * LayoutGeometry.PIXEL_SIZE,
                        y + row * LayoutGeometry.PIXEL_SIZE,
                        x + (column + 1) * LayoutGeometry.PIXEL_SIZE,
                        y + (row + 1) * LayoutGeometry.PIXEL_SIZE,
                        colorForPixel(pixel));
                }
                column++;
            }
        }
        drawPanelOutline(x, y);
        drawStickGroove(x, y, LayoutGeometry.STICK_LEFT_ANCHOR_X, LayoutGeometry.STICK_LEFT_ANCHOR_Y);
        drawStickGroove(x, y, LayoutGeometry.STICK_RIGHT_ANCHOR_X, LayoutGeometry.STICK_RIGHT_ANCHOR_Y);

        for (int i = 0; i < LayoutGeometry.HITS.length; i++) {
            LayoutGeometry.Hit hit = LayoutGeometry.HITS[i];
            if (isStripButton(hit.button)) {
                drawStripCard(x, y, hit);
            }
        }

        // The strip is the visual index for controls that are on the underside or are not
        // reachable by pointing at the front face. Derive each label from its hit rectangle.
        for (int i = 0; i < LayoutGeometry.HITS.length; i++) {
            LayoutGeometry.Hit hit = LayoutGeometry.HITS[i];
            if (!isStripButton(hit.button)) {
                continue;
            }
            String label = shortLabel(hit.button);
            int cardWidth = hit.w * LayoutGeometry.SCALE;
            int labelX = x + hit.x * LayoutGeometry.SCALE
                + (cardWidth - Minecraft.getMinecraft().fontRenderer.getStringWidth(label)) / 2;
            int labelY = y + hit.y * LayoutGeometry.SCALE + 3;
            Minecraft.getMinecraft().fontRenderer.drawString(label, labelX, labelY, 0xFFFFFFFF);
        }
    }

    private static void drawPanelOutline(int x, int y) {
        int pixelSize = LayoutGeometry.PIXEL_SIZE;
        for (int row = 0; row < LayoutGeometry.MAP_H; row++) {
            String pixels = LayoutGeometry.PANEL_MAP[row];
            for (int column = 0; column < LayoutGeometry.MAP_W; column++) {
                if (pixels.charAt(column) == '.') {
                    continue;
                }
                if (isPanelBackground(row - 1, column)) {
                    Gui.drawRect(
                        x + column * pixelSize,
                        y + row * pixelSize,
                        x + (column + 1) * pixelSize,
                        y + row * pixelSize + 2,
                        PANEL_OUTLINE);
                }
                if (isPanelBackground(row + 1, column)) {
                    Gui.drawRect(
                        x + column * pixelSize,
                        y + (row + 1) * pixelSize - 2,
                        x + (column + 1) * pixelSize,
                        y + (row + 1) * pixelSize,
                        PANEL_OUTLINE);
                }
                if (isPanelBackground(row, column - 1)) {
                    Gui.drawRect(
                        x + column * pixelSize,
                        y + row * pixelSize,
                        x + column * pixelSize + 2,
                        y + (row + 1) * pixelSize,
                        PANEL_OUTLINE);
                }
                if (isPanelBackground(row, column + 1)) {
                    Gui.drawRect(
                        x + (column + 1) * pixelSize - 2,
                        y + row * pixelSize,
                        x + (column + 1) * pixelSize,
                        y + (row + 1) * pixelSize,
                        PANEL_OUTLINE);
                }
            }
        }
    }

    private static boolean isPanelBackground(int row, int column) {
        return row < 0 || row >= LayoutGeometry.MAP_H
            || column < 0
            || column >= LayoutGeometry.MAP_W
            || LayoutGeometry.PANEL_MAP[row].charAt(column) == '.';
    }

    private static void drawStripCard(int panelX, int panelY, LayoutGeometry.Hit hit) {
        int cardX = panelX + hit.x * LayoutGeometry.SCALE + 2;
        int cardY = panelY + hit.y * LayoutGeometry.SCALE + 2;
        int cardW = hit.w * LayoutGeometry.SCALE - 4;
        int cardH = hit.h * LayoutGeometry.SCALE - 4;
        Gui.drawRect(cardX + 2, cardY, cardX + cardW - 2, cardY + cardH, PANEL_OUTLINE);
        Gui.drawRect(cardX, cardY + 2, cardX + cardW, cardY + cardH - 2, PANEL_OUTLINE);
        Gui.drawRect(cardX + 2, cardY + 1, cardX + cardW - 2, cardY + cardH - 1, 0xFF6A757F);
        Gui.drawRect(cardX + 1, cardY + 2, cardX + cardW - 1, cardY + cardH - 2, 0xFF6A757F);
    }

    private static void drawStickGroove(int panelX, int panelY, int anchorX, int anchorY) {
        int centerX = panelX + anchorX * LayoutGeometry.SCALE + LayoutGeometry.STICK_BOX * LayoutGeometry.SCALE / 2;
        int centerY = panelY + anchorY * LayoutGeometry.SCALE + LayoutGeometry.STICK_BOX * LayoutGeometry.SCALE / 2;
        drawDisc(centerX, centerY, LayoutGeometry.STICK_BOX * LayoutGeometry.SCALE / 2 + 3, PANEL_OUTLINE);
        drawDisc(centerX, centerY, LayoutGeometry.STICK_BOX * LayoutGeometry.SCALE / 2 + 1, 0xFF20252A);
    }

    private static int colorForPixel(char pixel) {
        switch (pixel) {
            case 'B':
                return 0xFF59636D;
            case 'D':
                return 0xFF3C444D;
            case 'b':
                return 0xFF6D7883;
            case 'd':
                return 0xFF4A525B;
            case 'G':
                return 0xFF414A52;
            case 'g':
                return 0xFF4F5860;
            case 'h':
                return 0xFF363D44;
            case 'T':
                return 0xFF2C3138;
            case 't':
                return 0xFF3D454D;
            case 'P':
                return 0xFF6A757F;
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
    public static void drawIcon(PhysicalButton button, State state, int x, int y, int w, int h, int panelX,
        int panelY) {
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

        if (button == PhysicalButton.L1 || button == PhysicalButton.R1) {
            Gui.drawRect(x, y, x + w, y + h, outline);
            Gui.drawRect(scale16(x, w, 1), scale16(y, h, 4), scale16(x, w, 15), scale16(y, h, 12), color);
            Gui.drawRect(scale16(x, w, 1), scale16(y, h, 11), scale16(x, w, 15), scale16(y, h, 12), outline);
            return;
        }
        if (isDpad(button)) {
            if (state == State.NORMAL) {
                return;
            }
            Gui.drawRect(x, y, x + w, y + h, color);
            return;
        }
        if (button == PhysicalButton.CLICK_LEFT_PAD || button == PhysicalButton.CLICK_RIGHT_PAD) {
            int touchPadColor = state == State.ACTIVE ? 0xFFE6B84C : (state == State.HOVERED ? 0xFF6FAFE0 : 0xFFF2F4F6);
            drawTouchPadClickIcon(button, touchPadColor, outline, panelX, panelY);
            return;
        }
        if (isStripButton(button)) {
            int centerX = x + w / 2;
            // Sit in the lower part of the card but keep a margin under the disc so it does not
            // touch the card border.
            int centerY = y + h * 2 / 3;
            int radius = Math.min(w, h) / 4;
            drawDisc(centerX, centerY, radius, outline);
            drawDisc(centerX, centerY, Math.max(1, radius - 1), color);
            return;
        }
        if (button == PhysicalButton.VIEW || button == PhysicalButton.MENU) {
            int centerX = x + w / 2;
            int centerY = y + h / 2;
            drawOval(centerX, centerY, 6, 4, outline);
            drawOval(centerX, centerY, 5, 3, color);
            return;
        }
        if (button == PhysicalButton.QAM) {
            int centerX = x + w / 2;
            int centerY = y + h / 2;
            drawOvalPixels(centerX, centerY, 18, 10, outline);
            drawOvalPixels(centerX, centerY, 16, 8, color);
            return;
        }
        if (isFaceButton(button) || button == PhysicalButton.STICK_LEFT_PRESS
            || button == PhysicalButton.STICK_RIGHT_PRESS) {
            int centerX = x + w / 2;
            int centerY = y + h / 2;
            int radius = Math.min(w, h) / 2;
            drawDisc(centerX, centerY, radius, outline);
            drawDisc(centerX, centerY, Math.max(1, radius - 1), color);
            if (isFaceButton(button)) {
                if (w < 10 || h < 10) {
                    return;
                }
                drawFaceLetter(button, x, y, w, h);
            }
            return;
        }

        int centerX = x + w / 2;
        int centerY = y + h / 2;
        int radius = Math.min(w, h) / 2;
        drawDisc(centerX, centerY, radius, outline);
        drawDisc(centerX, centerY, Math.max(1, radius - 1), color);
    }

    private static void drawTouchPadClickIcon(PhysicalButton button, int color, int outline, int panelX, int panelY) {
        int padX = button == PhysicalButton.CLICK_LEFT_PAD ? LayoutGeometry.PAD_X_LEFT : LayoutGeometry.PAD_X_RIGHT;
        int padLeft = panelX + padX * LayoutGeometry.SCALE;
        int padTop = panelY + LayoutGeometry.PAD_Y * LayoutGeometry.SCALE;
        int padRight = padLeft + LayoutGeometry.PAD_W * LayoutGeometry.SCALE;
        int padBottom = padTop + LayoutGeometry.PAD_H * LayoutGeometry.SCALE;
        int frameLeft = padLeft + LayoutGeometry.SCALE;
        int frameTop = padTop + LayoutGeometry.SCALE;
        int frameRight = padRight - LayoutGeometry.SCALE;
        int frameBottom = padBottom - LayoutGeometry.SCALE;
        int innerLeft = frameLeft + 2;
        int innerTop = frameTop + 2;
        int innerRight = frameRight - 2;
        int innerBottom = frameBottom - 2;
        drawRoundedRect(frameLeft, frameTop, frameRight, frameBottom, outline);
        drawRoundedRect(innerLeft, innerTop, innerRight, innerBottom, color);
        drawRoundedRect(innerLeft + 3, innerTop + 3, innerRight - 3, innerBottom - 3, 0xFF4A525B);
    }

    private static void drawRoundedRect(int left, int top, int right, int bottom, int color) {
        Gui.drawRect(left + 2, top, right - 2, bottom, color);
        Gui.drawRect(left, top + 2, right, bottom - 2, color);
    }

    private static void drawFaceLetter(PhysicalButton button, int x, int y, int w, int h) {
        String[] glyph = faceGlyph(button);
        int scale = Math.max(1, Math.min(w, h) / 8);
        int glyphW = glyph[0].length() * scale;
        int glyphH = glyph.length * scale;
        int startX = x + (w - glyphW) / 2;
        int startY = y + (h - glyphH) / 2;
        for (int row = 0; row < glyph.length; row++) {
            for (int column = 0; column < glyph[row].length(); column++) {
                if (glyph[row].charAt(column) == '#') {
                    int pixelX = startX + column * scale;
                    int pixelY = startY + row * scale;
                    Gui.drawRect(pixelX, pixelY, pixelX + scale, pixelY + scale, 0xFF1A1E22);
                }
            }
        }
    }

    private static String[] faceGlyph(PhysicalButton button) {
        switch (button) {
            case A:
                return FACE_A;
            case B:
                return FACE_B;
            case X:
                return FACE_X;
            case Y:
                return FACE_Y;
            default:
                return FACE_A;
        }
    }

    /** Draw a filled ellipse of the supplied radii in GUI pixels. */
    public static void drawOval(int cx, int cy, int rx, int ry, int color) {
        if (rx <= 1 || ry <= 1) {
            Gui.drawRect(cx - rx, cy - ry, cx + rx + 1, cy + ry + 1, color);
            return;
        }
        long rySquared = (long) ry * ry;
        long rxSquared = (long) rx * rx;
        for (int row = -ry; row < ry; row++) {
            long dy = row;
            long numerator = rxSquared * (rySquared - dy * dy);
            int halfWidth = (int) Math.sqrt((double) numerator / rySquared);
            Gui.drawRect(cx - halfWidth, cy + row, cx + halfWidth + 1, cy + row + 1, color);
        }
    }

    private static void drawOvalPixels(int cx, int cy, int width, int height, int color) {
        int left = cx - width / 2;
        int top = cy - height / 2;
        int ellipseCenterX = left + width / 2;
        for (int row = 0; row < height; row++) {
            double normalizedY = (2.0 * row + 1.0 - height) / height;
            double vertical = Math.max(0.0, 1.0 - normalizedY * normalizedY);
            int halfWidth = (int) Math.ceil(width * Math.sqrt(vertical) / 2.0);
            Gui.drawRect(ellipseCenterX - halfWidth, top + row, ellipseCenterX + halfWidth, top + row + 1, color);
        }
    }

    private static void drawDisc(int centerX, int centerY, int radius, int color) {
        for (int row = 0; row < radius * 2; row++) {
            double dy = row - radius + 0.5;
            int half = (int) Math.sqrt(Math.max(0.0, (double) radius * radius - dy * dy));
            Gui.drawRect(centerX - half, centerY - radius + row, centerX + half, centerY - radius + row + 1, color);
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
            || button == PhysicalButton.CLICK_RIGHT_TRIG;
    }

    /** Draw a filled analogue trigger bar. */
    public static void drawTriggerBar(PhysicalAxis axis, float value, int x, int y) {
        float clamped = value;
        if (clamped < 0f) {
            clamped = 0f;
        } else if (clamped > 1f) {
            clamped = 1f;
        }
        int width = 5 * LayoutGeometry.SCALE;
        int filled = (int) ((width - 2) * clamped);
        int color = axis == PhysicalAxis.TRIGGER_LEFT ? 0xFF6FAFE0 : 0xFFE6B84C;
        Gui.drawRect(x, y, x + width, y + 5, 0xFF111418);
        if (filled > 0) {
            Gui.drawRect(x + 1, y + 1, x + 1 + filled, y + 4, color);
        }
    }

    /** Draw a cap offset by the live stick vector. */
    public static void drawStickCap(float dx, float dy, boolean pressed, int x, int y, int size) {
        int offsetX = Math.round(dx * size / 5f);
        int offsetY = Math.round(dy * size / 5f);
        int color = pressed ? 0xFFE6B84C : 0xFFD0D5DA;
        int centerX = x + size / 2 + offsetX;
        int centerY = y + size / 2 + offsetY;
        int radius = size / 2;
        drawDisc(centerX, centerY, radius, 0xFF111418);
        drawDisc(centerX, centerY, Math.max(1, radius - 1), color);
        drawDisc(centerX, centerY, Math.max(1, radius / 3), 0xFF20252A);
    }

    /** Draw the small warning exclamation mark. */
    public static void drawMissingMappingMark(int x, int y) {
        Gui.drawRect(x, y, x + 3, y + 10, 0xFFD94A45);
        Gui.drawRect(x + 1, y + 1, x + 2, y + 7, 0xFFFFE6A3);
        Gui.drawRect(x + 1, y + 8, x + 2, y + 10, 0xFFFFE6A3);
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
