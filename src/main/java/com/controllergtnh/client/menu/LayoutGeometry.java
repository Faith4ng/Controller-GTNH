package com.controllergtnh.client.menu;

/** Pure-data geometry for the Steam Controller menu panel. */
public final class LayoutGeometry {

    public static final int PANEL_W = 190;
    public static final int PANEL_H = 120;
    public static final int SCALE = 5;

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
     * The panel is a 38 by 24 texture-space grid. The upper row carries the shoulders and
     * centre buttons; the lower rows leave a broad gap between the d-pad, pads, sticks and face
     * buttons, matching the silhouette of a Steam Controller rather than an Xbox pad.
     */
    public static final Hit[] HITS = { new Hit(PhysicalButton.L1, 1, 1, 4, 2), new Hit(PhysicalButton.R1, 33, 1, 4, 2),
        new Hit(PhysicalButton.STEAM, 17, 1, 4, 2), new Hit(PhysicalButton.PADDLE_L4, 1, 4, 3, 2),
        new Hit(PhysicalButton.VIEW, 14, 4, 2, 2), new Hit(PhysicalButton.QAM, 17, 4, 2, 2),
        new Hit(PhysicalButton.MENU, 22, 4, 2, 2), new Hit(PhysicalButton.PADDLE_R4, 34, 4, 3, 2),
        new Hit(PhysicalButton.PADDLE_L5, 1, 7, 3, 2), new Hit(PhysicalButton.PADDLE_R5, 34, 7, 3, 2),

        new Hit(PhysicalButton.DPAD_UP, 5, 10, 3, 2), new Hit(PhysicalButton.Y, 31, 10, 2, 2),
        new Hit(PhysicalButton.DPAD_LEFT, 2, 13, 3, 2), new Hit(PhysicalButton.DPAD_RIGHT, 8, 13, 3, 2),
        new Hit(PhysicalButton.CLICK_LEFT_PAD, 12, 14, 3, 2), new Hit(PhysicalButton.CLICK_RIGHT_PAD, 24, 14, 3, 2),
        new Hit(PhysicalButton.X, 28, 13, 2, 2), new Hit(PhysicalButton.B, 34, 13, 2, 2),
        new Hit(PhysicalButton.DPAD_DOWN, 5, 16, 3, 2), new Hit(PhysicalButton.A, 31, 16, 2, 2),

        new Hit(PhysicalButton.STICK_LEFT_PRESS, 12, 18, 3, 3), new Hit(PhysicalButton.STICK_RIGHT_PRESS, 24, 18, 3, 3),
        new Hit(PhysicalButton.CLICK_LEFT_TRIG, 12, 22, 3, 2), new Hit(PhysicalButton.CLICK_RIGHT_TRIG, 24, 22, 3, 2) };

    /** Trigger and stick anchors are texture-space positions, before multiplying by SCALE. */
    public static final int TRIGGER_LEFT_ANCHOR_X = 12;
    public static final int TRIGGER_LEFT_ANCHOR_Y = 22;
    public static final int TRIGGER_RIGHT_ANCHOR_X = 24;
    public static final int TRIGGER_RIGHT_ANCHOR_Y = 22;
    public static final int STICK_LEFT_ANCHOR_X = 12;
    public static final int STICK_LEFT_ANCHOR_Y = 18;
    public static final int STICK_RIGHT_ANCHOR_X = 24;
    public static final int STICK_RIGHT_ANCHOR_Y = 18;

    private LayoutGeometry() {}
}
