package com.controllergtnh.client.menu;

/** Pure-data geometry for the Steam Controller menu panel. */
public final class LayoutGeometry {

    public static final int TEXTURE_W = 38;
    public static final int TEXTURE_H = 22;
    public static final int SCALE = 6;
    public static final int PANEL_W = TEXTURE_W * SCALE;
    public static final int PANEL_H = TEXTURE_H * SCALE;

    public static final int EXIT_RING_CENTER_Y_FROM_BOTTOM = 34;
    public static final int EXIT_RING_RADIUS = 10;
    public static final int EXIT_RING_TICKS = 20;
    public static final int EXIT_RING_TICK_SIZE = 2;
    public static final int EXIT_RING_HINT_GAP = 4;

    /** The square the stick caps are drawn in; the stick hits and their caps share it. */
    public static final int STICK_BOX = 5;

    /** A physical button's non-overlapping hit rectangle in texture space. */
    public static final class Hit {

        public final PhysicalButton button;
        public final int x;
        public final int y;
        public final int w;
        public final int h;

        public Hit(PhysicalButton button, int x, int y, int w, int h) {
            this.button = button;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
        }
    }

    /*
     * The texture-space panel is 38 by 22. The controller face occupies x=0..29 and is
     * symmetric; x=30..37 is deliberately reserved for the underside/control-click strip.
     * Only controls that can be pointed at on the face are placed on the face. The four
     * underside paddles, trigger clicks, and pad clicks are listed in the strip instead.
     */
    public static final Hit[] HITS = { new Hit(PhysicalButton.L1, 2, 1, 5, 2), new Hit(PhysicalButton.R1, 23, 1, 5, 2),

        new Hit(PhysicalButton.STEAM, 14, 3, 2, 2), new Hit(PhysicalButton.VIEW, 11, 3, 2, 2),
        new Hit(PhysicalButton.MENU, 16, 3, 2, 2), new Hit(PhysicalButton.QAM, 19, 3, 2, 2),

        new Hit(PhysicalButton.DPAD_UP, 5, 5, 2, 2), new Hit(PhysicalButton.DPAD_LEFT, 2, 7, 2, 2),
        new Hit(PhysicalButton.DPAD_RIGHT, 8, 7, 2, 2), new Hit(PhysicalButton.DPAD_DOWN, 5, 9, 2, 2),

        new Hit(PhysicalButton.X, 24, 5, 2, 2), new Hit(PhysicalButton.Y, 21, 7, 2, 2),
        new Hit(PhysicalButton.B, 27, 7, 2, 2), new Hit(PhysicalButton.A, 24, 9, 2, 2),

        new Hit(PhysicalButton.STICK_LEFT_PRESS, 8, 10, STICK_BOX, STICK_BOX),
        new Hit(PhysicalButton.STICK_RIGHT_PRESS, 17, 10, STICK_BOX, STICK_BOX),

        new Hit(PhysicalButton.PADDLE_L4, 30, 2, 4, 4), new Hit(PhysicalButton.PADDLE_R4, 34, 2, 4, 4),
        new Hit(PhysicalButton.PADDLE_L5, 30, 6, 4, 4), new Hit(PhysicalButton.PADDLE_R5, 34, 6, 4, 4),
        new Hit(PhysicalButton.CLICK_LEFT_TRIG, 30, 10, 4, 4), new Hit(PhysicalButton.CLICK_RIGHT_TRIG, 34, 10, 4, 4),
        new Hit(PhysicalButton.CLICK_LEFT_PAD, 30, 14, 4, 4), new Hit(PhysicalButton.CLICK_RIGHT_PAD, 34, 14, 4, 4) };

    /**
     * Trigger and stick anchors are texture-space positions, before multiplying by SCALE. The two
     * trigger bars sit above the shoulder buttons, which is where the triggers physically are; their
     * x values mirror each other about the face centre (2 and 23, like L1 and R1).
     */
    public static final int TRIGGER_LEFT_ANCHOR_X = 2;
    public static final int TRIGGER_LEFT_ANCHOR_Y = 0;
    public static final int TRIGGER_RIGHT_ANCHOR_X = 23;
    public static final int TRIGGER_RIGHT_ANCHOR_Y = 0;
    public static final int STICK_LEFT_ANCHOR_X = 8;
    public static final int STICK_LEFT_ANCHOR_Y = 10;
    public static final int STICK_RIGHT_ANCHOR_X = 17;
    public static final int STICK_RIGHT_ANCHOR_Y = 10;

    private LayoutGeometry() {}
}
