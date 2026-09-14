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

    /**
     * GUI pixels per second at full stick deflection.
     *
     * <p>
     * Halved after the first session with the assisted cursor: at seven hundred the pointer crossed
     * a whole screen in a fifth of a second, which is far too fast to feel the pull on a target, let
     * alone stop on it. The trackpad constant above is untouched -- that one is an absolute position,
     * not a speed, so it never had this problem.
     */
    public static final float PIXELS_PER_SECOND = 350f;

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

    /**
     * Nudge the cursor towards a point, the way a magnet pulls a compass needle.
     *
     * <p>
     * The pull grows as the cursor gets closer and is capped so it can never exceed the remaining
     * distance, which makes the centre of the ring a fixed point rather than somewhere to
     * overshoot. Strength is deliberately a small fraction of what the stick can produce, so this
     * assists the player instead of steering for them.
     *
     * @return true if a target was close enough to pull towards
     */
    public boolean pullTowards(float targetX, float targetY, float radius, float strength, float dtSeconds, int width,
        int height) {
        float dx = targetX - x;
        float dy = targetY - y;
        float dist = (float) Math.sqrt(dx * dx + dy * dy);
        if (dist >= radius || dist < 0.01f) {
            return false;
        }
        float pull = Math.min(strength * dtSeconds * (1f - dist / radius), dist);
        x = clamp(x + dx / dist * pull, 0f, width - 1f);
        y = clamp(y + dy / dist * pull, 0f, height - 1f);
        placed = true;
        return true;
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
