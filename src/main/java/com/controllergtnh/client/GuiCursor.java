package com.controllergtnh.client;

/**
 * Where the controller's virtual pointer is, in GUI coordinates.
 *
 * <p>
 * Pure maths on purpose: the pointer's feel is the part worth testing, and it can be tested
 * without a game. The conversions below are the same ones Minecraft uses when it turns a mouse
 * position into GUI coordinates, only inverted, so the pointer we click with is always the
 * pointer that is drawn.
 */
public final class GuiCursor {

    /** GUI pixels travelled for one full trackpad sweep. */
    public static final float PIXELS_PER_SWEEP = 900f;

    /** GUI pixels per second at full stick deflection. */
    public static final float PIXELS_PER_SECOND = 700f;

    private float x;
    private float y;
    private boolean placed;

    /** Put the pointer in the middle of a screen, as a predictable starting point. */
    public void centre(int width, int height) {
        x = (width - 1) / 2f;
        y = (height - 1) / 2f;
        placed = true;
    }

    public void move(float dx, float dy, int width, int height) {
        x = clamp(x + dx, 0f, width - 1f);
        y = clamp(y + dy, 0f, height - 1f);
        placed = true;
    }

    /** Adopt a position that came from somewhere else, e.g. the real mouse. */
    public void set(float newX, float newY, int width, int height) {
        x = clamp(newX, 0f, width - 1f);
        y = clamp(newY, 0f, height - 1f);
        placed = true;
    }

    public int x() {
        return Math.round(x);
    }

    public int y() {
        return Math.round(y);
    }

    public boolean isPlaced() {
        return placed;
    }

    public void forget() {
        placed = false;
    }

    /** GUI x to window x, for the OS pointer. */
    public static int toWindowX(int guiX, int guiWidth, int displayWidth) {
        return guiWidth <= 0 ? 0 : guiX * displayWidth / guiWidth;
    }

    /** GUI y to window y, remembering that window coordinates grow upwards. */
    public static int toWindowY(int guiY, int guiHeight, int displayHeight) {
        return guiHeight <= 0 ? 0 : (guiHeight - guiY - 1) * displayHeight / guiHeight;
    }

    /** Window x back to GUI x, i.e. the conversion Minecraft itself applies to the mouse. */
    public static float fromWindowX(int windowX, int guiWidth, int displayWidth) {
        return displayWidth <= 0 ? 0f : (float) windowX * guiWidth / displayWidth;
    }

    /** Window y back to GUI y, the inverse of {@link #toWindowY}. */
    public static float fromWindowY(int windowY, int guiHeight, int displayHeight) {
        return displayHeight <= 0 ? 0f : guiHeight - (float) windowY * guiHeight / displayHeight - 1f;
    }

    private static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }
}
