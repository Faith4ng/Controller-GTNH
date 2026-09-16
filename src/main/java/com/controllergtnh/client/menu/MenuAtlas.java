package com.controllergtnh.client.menu;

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
    /**
     * Face-button letters, one cell per glyph pixel. Seven rows keeps a letter readable inside a
     * 12 px circle; the older three-column set was too thin at this size to read as a letter.
     */
    private static final String[] FACE_A = { ".###.", "#...#", "#...#", "#####", "#...#", "#...#", "#...#" };
    private static final String[] FACE_B = { "####.", "#...#", "#...#", "####.", "#...#", "#...#", "####." };
    private static final String[] FACE_X = { "#...#", "#...#", ".#.#.", "..#..", ".#.#.", "#...#", "#...#" };
    private static final String[] FACE_Y = { "#...#", "#...#", ".#.#.", "..#..", "..#..", "..#..", "..#.." };

    /**
     * The Steam mark, area-averaged straight down from the official artwork. It spans the same 83 percent of
     * the disc as the original, which lands on exactly 12 by 9 pixels inside this key, so no strokes are redrawn
     * by hand.
     */
    private static final String[] STEAM_MARK = { "........###.", ".......#####", ".......#####", "......######",
        "##...######.", "#########...", "########....", "...####.....", "....##......" };

    /**
     * The two small front buttons' marks, taken cell for cell from the artwork drawn over the hand-over sheet.
     * Start is three horizontal bars; Select is a hollow rectangle overlapping a filled one. Each is exactly as
     * wide and as tall as the pill face it was drawn in, so it is placed at the face origin rather than centred.
     */
    private static final String[] START_MARK = { "...........", "..#######..", "...........", "..#######..",
        "...........", "..#######.." };
    private static final String[] SELECT_MARK = { "...........", ".#####.....", ".#...#####.", ".#########.",
        ".....#####.", "..........." };

    /**
     * Drawn size of the two small front buttons. Their marks span six rows, which needs the six-row face this
     * size produces; a pill matching the hit rectangle exactly would leave four rows and clip them.
     */
    private static final int SMALL_BUTTON_W = 13;
    private static final int SMALL_BUTTON_H = 8;

    /** A one-pixel drop shadow under a raised part, so keys read as standing off the face. */
    private static final int SHADOW = 0xFF2A3138;

    private MenuAtlas() {}

    /** Draw the 104 by 76 cell map at the supplied display-space origin. */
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
                        y + row * pixelSize + pixelSize,
                        PANEL_OUTLINE);
                }
                if (isPanelBackground(row + 1, column)) {
                    Gui.drawRect(
                        x + column * pixelSize,
                        y + (row + 1) * pixelSize - pixelSize,
                        x + (column + 1) * pixelSize,
                        y + (row + 1) * pixelSize,
                        PANEL_OUTLINE);
                }
                if (isPanelBackground(row, column - 1)) {
                    Gui.drawRect(
                        x + column * pixelSize,
                        y + row * pixelSize,
                        x + column * pixelSize + pixelSize,
                        y + (row + 1) * pixelSize,
                        PANEL_OUTLINE);
                }
                if (isPanelBackground(row, column + 1)) {
                    Gui.drawRect(
                        x + (column + 1) * pixelSize - pixelSize,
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

    private static void drawStickGroove(int panelX, int panelY, int anchorX, int anchorY) {
        int pixelSize = LayoutGeometry.PIXEL_SIZE;
        int centerX = panelX + anchorX * pixelSize + LayoutGeometry.STICK_BOX * pixelSize / 2;
        int centerY = panelY + anchorY * pixelSize + LayoutGeometry.STICK_BOX * pixelSize / 2;
        drawDisc(centerX, centerY, LayoutGeometry.STICK_BOX * pixelSize / 2 + 3, 0xFF111418);
        drawDisc(centerX, centerY, LayoutGeometry.STICK_BOX * pixelSize / 2 + 1, 0xFF20252A);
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
            case '.':
            default:
                return 0xFF171B20;
        }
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
        if (isLegendButton(button)) {
            int cardInset = LayoutGeometry.PIXEL_SIZE;
            int cardLeft = x + cardInset;
            int cardTop = y + cardInset;
            int cardRight = x + w - cardInset;
            int cardBottom = y + h - cardInset;
            drawRoundedRect(cardLeft, cardTop, cardRight, cardBottom, outline);
            drawRoundedRect(
                cardLeft + cardInset,
                cardTop + cardInset,
                cardRight - cardInset,
                cardBottom - cardInset,
                0xFF6A757F);
            int centerX = x + w / 2;
            int centerY = y + h * 2 / 3;
            int radius = Math.min(w, h) / 4;
            drawDisc(centerX, centerY, radius, outline);
            drawDisc(centerX, centerY, Math.max(1, radius - 1), color);
            return;
        }
        if (button == PhysicalButton.START || button == PhysicalButton.SELECT) {
            int centerX = x + w / 2;
            int centerY = y + h / 2;
            drawPill(centerX, centerY, SMALL_BUTTON_W, SMALL_BUTTON_H, outline);
            drawPill(centerX, centerY, SMALL_BUTTON_W - 2, SMALL_BUTTON_H - 2, color);
            drawSmallButtonMark(button, centerX, centerY);
            return;
        }
        if (button == PhysicalButton.QAM) {
            int centerX = x + w / 2;
            int centerY = y + h / 2;
            drawPill(centerX, centerY, 18, 10, outline);
            drawPill(centerX, centerY, 16, 8, color);
            return;
        }
        if (button == PhysicalButton.STEAM) {
            int centerX = x + w / 2;
            int centerY = y + h / 2;
            int radius = Math.min(w, h) / 2;
            drawDisc(centerX, centerY, radius, outline);
            drawDisc(centerX, centerY, Math.max(1, radius - 1), color);
            drawSteamMark(x, y, w, h);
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
        int pixelSize = LayoutGeometry.PIXEL_SIZE;
        int padX = button == PhysicalButton.CLICK_LEFT_PAD ? LayoutGeometry.PAD_LEFT_X : LayoutGeometry.PAD_RIGHT_X;
        int padLeft = panelX + padX * pixelSize;
        int padTop = panelY + LayoutGeometry.PAD_Y * pixelSize;
        int padRight = padLeft + LayoutGeometry.PAD_W * pixelSize;
        int padBottom = padTop + LayoutGeometry.PAD_H * pixelSize;
        int edgeInset = pixelSize;
        int rimInset = edgeInset;
        int faceInset = edgeInset * 2;
        int innerInset = faceInset + 2 * pixelSize;
        drawRoundedRect(padLeft, padTop, padRight, padBottom, 0xFF111418);
        drawRoundedRect(padLeft + rimInset, padTop + rimInset, padRight - rimInset, padBottom - rimInset, color);
        drawRoundedRect(
            padLeft + faceInset,
            padTop + faceInset,
            padRight - faceInset,
            padBottom - faceInset,
            0xFF2C3138);
        drawRoundedRect(
            padLeft + innerInset,
            padTop + innerInset,
            padRight - innerInset,
            padBottom - innerInset,
            0xFF3D454D);
    }

    private static void drawRoundedRect(int left, int top, int right, int bottom, int color) {
        int corner = LayoutGeometry.PIXEL_SIZE;
        Gui.drawRect(left + corner, top, right - corner, bottom, color);
        Gui.drawRect(left, top + corner, right, bottom - corner, color);
    }

    /**
     * Draws the right-and-below shading that makes a raised key read as standing proud of the face.
     * Only cells that are part of the body are shaded, so the shadow can never spill past the
     * controller's own silhouette, and cells belonging to the key itself are left alone.
     */
    public static void drawKeyShadows(int panelX, int panelY) {
        for (int row = 0; row < LayoutGeometry.MAP_H; row++) {
            String mapRow = LayoutGeometry.PANEL_MAP[row];
            for (int column = 0; column < LayoutGeometry.MAP_W; column++) {
                char pixel = mapRow.charAt(column);
                if (pixel != 'D' && pixel != 'g') {
                    continue;
                }
                drawShadowCell(panelX, panelY, row, column + 1, pixel);
                drawShadowCell(panelX, panelY, row + 1, column, pixel);
            }
        }
    }

    private static void drawShadowCell(int panelX, int panelY, int row, int column, char key) {
        if (row < 0 || row >= LayoutGeometry.MAP_H || column < 0 || column >= LayoutGeometry.MAP_W) {
            return;
        }
        char here = LayoutGeometry.PANEL_MAP[row].charAt(column);
        if (here == '.' || here == key) {
            return;
        }
        int pixelSize = LayoutGeometry.PIXEL_SIZE;
        Gui.drawRect(
            panelX + column * pixelSize,
            panelY + row * pixelSize,
            panelX + (column + 1) * pixelSize,
            panelY + (row + 1) * pixelSize,
            SHADOW);
    }

    private static void drawFaceLetter(PhysicalButton button, int x, int y, int w, int h) {
        String[] glyph = faceGlyph(button);
        int scale = Math.max(1, Math.min(w, h) / 10);
        int glyphW = glyph[0].length() * scale;
        int glyphH = glyph.length * scale;
        // Round instead of truncating: with an even remainder a truncated division leaves the glyph
        // half a pixel up and to the left, which is plainly visible on a 12 px button.
        int startX = x + Math.round((w - glyphW) / 2.0f);
        int startY = y + Math.round((h - glyphH) / 2.0f);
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

    /** Draws the Steam mark centred in the button, one glyph cell per two pixels. */
    private static void drawSteamMark(int x, int y, int w, int h) {
        int glyphW = STEAM_MARK[0].length();
        int scale = Math.max(1, Math.round(Math.min(w, h) * 0.833f / glyphW));
        int scaledW = glyphW * scale;
        int scaledH = STEAM_MARK.length * scale;
        int startX = x + Math.round((w - scaledW) / 2.0f);
        int startY = y + Math.round((h - scaledH) / 2.0f);
        for (int row = 0; row < STEAM_MARK.length; row++) {
            for (int column = 0; column < STEAM_MARK[row].length(); column++) {
                if (STEAM_MARK[row].charAt(column) == '#') {
                    int pixelX = startX + column * scale;
                    int pixelY = startY + row * scale;
                    Gui.drawRect(pixelX, pixelY, pixelX + scale, pixelY + scale, 0xFF1A1E22);
                }
            }
        }
    }

    /** Draws the Start or Select mark on its pill face, one glyph cell per drawn pixel. */
    private static void drawSmallButtonMark(PhysicalButton button, int centerX, int centerY) {
        String[] glyph = button == PhysicalButton.START ? START_MARK : SELECT_MARK;
        int faceLeft = centerX - (SMALL_BUTTON_W - 2) / 2;
        int faceTop = centerY - (SMALL_BUTTON_H - 2) / 2;
        for (int row = 0; row < glyph.length; row++) {
            for (int column = 0; column < glyph[row].length(); column++) {
                if (glyph[row].charAt(column) == '#') {
                    Gui.drawRect(faceLeft + column, faceTop + row, faceLeft + column + 1, faceTop + row + 1, SHADOW);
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

    /** Draw a filled stadium: a rectangle capped by a semicircle at each end. */
    public static void drawPill(int cx, int cy, int width, int height, int color) {
        int radius = height / 2;
        int left = cx - width / 2;
        int top = cy - height / 2;
        for (int row = 0; row < height; row++) {
            double dy = row + 0.5 - height / 2.0;
            int bulge = (int) Math.round(Math.sqrt(Math.max(0.0, (double) radius * radius - dy * dy)));
            Gui.drawRect(left + radius - bulge, top + row, left + width - radius + bulge, top + row + 1, color);
        }
    }

    private static void drawDisc(int centerX, int centerY, int radius, int color) {
        for (int row = 0; row < radius * 2; row++) {
            double dy = row - radius + 0.5;
            int half = (int) Math.sqrt(Math.max(0.0, (double) radius * radius - dy * dy));
            Gui.drawRect(centerX - half, centerY - radius + row, centerX + half, centerY - radius + row + 1, color);
        }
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

    private static boolean isLegendButton(PhysicalButton button) {
        return button == PhysicalButton.PADDLE_L4 || button == PhysicalButton.PADDLE_L5
            || button == PhysicalButton.PADDLE_R4
            || button == PhysicalButton.PADDLE_R5
            || button == PhysicalButton.CLICK_LEFT_TRIG
            || button == PhysicalButton.CLICK_RIGHT_TRIG;
    }

    /** Draw a trigger wing and its value slot in the supplied rectangle. */
    public static void drawTriggerWing(PhysicalAxis axis, float value, int x, int y, int w, int h) {
        int tier0Width = Math.round(w * 1.00f);
        int tier1Width = Math.round(w * 0.73f);
        int tier2Width = Math.round(w * 0.45f);
        int tier0Height = Math.round(h * 0.60f);
        int tier1Height = Math.round(h * 0.20f);
        int tier2Height = h - tier0Height - tier1Height;
        int light = 0xFF6D7883;
        int dark = 0xFF4A525B;

        int tier0Left = x + (w - tier0Width) / 2;
        int tier1Left = x + (w - tier1Width) / 2;
        int tier2Left = x + (w - tier2Width) / 2;
        int tier0Top = y;
        int tier1Top = tier0Top + tier0Height;
        int tier2Top = tier1Top + tier1Height;
        Gui.drawRect(tier0Left, tier0Top, tier0Left + tier0Width, tier1Top, light);
        Gui.drawRect(tier1Left, tier1Top, tier1Left + tier1Width, tier2Top, light);
        Gui.drawRect(tier2Left, tier2Top, tier2Left + tier2Width, tier2Top + tier2Height, light);

        int tier0DarkTop = tier1Top - tier1Height;
        Gui.drawRect(tier0Left, tier0DarkTop, tier1Left, tier1Top, dark);
        Gui.drawRect(tier1Left + tier1Width, tier0DarkTop, tier0Left + tier0Width, tier1Top, dark);
        int tier1DarkTop = tier2Top - tier2Height;
        Gui.drawRect(tier1Left, tier1DarkTop, tier2Left, tier2Top, dark);
        Gui.drawRect(tier2Left + tier2Width, tier1DarkTop, tier1Left + tier1Width, tier2Top, dark);
        Gui.drawRect(tier2Left, tier2Top, tier2Left + tier2Width, tier2Top + tier2Height, dark);

        int slotHeight = Math.max(2, Math.round(h * 0.20f));
        int slotWidth = Math.max(4, Math.round(w * 0.50f));
        int slotLeft = x + (w - slotWidth) / 2;
        int slotTop = y + Math.round(h * 0.25f);
        int slotRight = slotLeft + slotWidth;
        int slotBottom = slotTop + slotHeight;
        Gui.drawRect(slotLeft, slotTop, slotRight, slotBottom, 0xFF59636D);
        int innerLeft = slotLeft + 1;
        int innerTop = slotTop + 1;
        int innerRight = slotRight - 1;
        int innerBottom = slotBottom - 1;
        float clamped = value;
        if (clamped < 0f) {
            clamped = 0f;
        } else if (clamped > 1f) {
            clamped = 1f;
        }
        int filled = Math.round((innerRight - innerLeft) * clamped);
        if (filled > 0) {
            int progressColor = axis == PhysicalAxis.TRIGGER_LEFT ? 0xFF6FAFE0 : 0xFFE6B84C;
            Gui.drawRect(innerLeft, innerTop, innerLeft + filled, innerBottom, progressColor);
        }
    }

    /** Draw a cap offset by the live stick vector. */
    public static void drawStickCap(float dx, float dy, boolean pressed, int x, int y, int size) {
        int offsetX = Math.round(dx * size / 5f);
        int offsetY = Math.round(dy * size / 5f);
        int color = pressed ? 0xFFE6B84C : 0xFF98A0A8;
        int centerX = x + size / 2 + offsetX;
        int centerY = y + size / 2 + offsetY;
        int radius = size / 2;
        drawDisc(centerX, centerY, radius, 0xFF111418);
        drawDisc(centerX, centerY, Math.max(1, radius - 1), color);
        drawDisc(centerX, centerY, Math.max(2, radius / 3), 0xFF20252A);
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
