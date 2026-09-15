package com.controllergtnh.client.menu;

/** Pure-data geometry for the Steam Controller menu panel. */
public final class LayoutGeometry {

    public static final int TEXTURE_W = 38;
    public static final int TEXTURE_H = 22;
    public static final int SCALE = 8;
    /** The pixel map is drawn one step finer than the geometry grid: 2 map cells per texture unit. */
    public static final int CELLS_PER_UNIT = 2;
    public static final int PIXEL_SIZE = SCALE / CELLS_PER_UNIT; // 4 display px per map cell
    public static final int MAP_W = TEXTURE_W * CELLS_PER_UNIT; // 76
    public static final int MAP_H = TEXTURE_H * CELLS_PER_UNIT; // 44
    public static final int PANEL_W = TEXTURE_W * SCALE;
    public static final int PANEL_H = TEXTURE_H * SCALE;

    /**
     * Pixel map: '.' is transparent; B/b/d are body (base/light/dark); G/g/h are grip;
     * T/t are touchpad (unused by the current map); P is sign base; S is strip base;
     * D is the directional cross and is only allowed on the left half.
     */
    public static final String[] PANEL_MAP = {
        "..........gggggggg........................gggggggg..........................",
        ".........gggggggggg......................gggggggggg.........................",
        ".........bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb.........................",
        "........bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb........................",
        ".......bDDDDbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb.......................",
        "......bbDDDDbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb......................",
        "......bbDDDDbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb......................",
        ".....bbbDDDDbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb.....................",
        ".....DDDDDDDDDDDBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB.....................",
        ".....DDDDDDDDDDDBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB.....................",
        "....DDDDDDDDDDDDBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB....................",
        "....DDDDDDDDDDDDBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB....................",
        "....BBBBDDDDBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB....................",
        "....BBBBDDDDBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB....................",
        "...BBBBBDDDDBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB...................",
        "...BBBBBDDDDBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB...................",
        "...BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB...................",
        "..BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB..................",
        "..BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB..................",
        "..BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB..................",
        "..BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB..................",
        "..BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB..................",
        ".BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB.................",
        ".BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB.................",
        ".BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB.................",
        ".BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB.................",
        ".BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB.................",
        "BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB................",
        "dddddddddddddddddddddddddddddddddddddddddddddddddddddddddddd................",
        "dddddddddddddddddddddddddddddddddddddddddddddddddddddddddddd................",
        "dddddddddddddddddddddddddddddddddddddddddddddddddddddddddddd................",
        "dddddddddddddddddddddddddddddddddddddddddddddddddddddddddddd................",
        "dddddddddddddddddddddddddddddddddddddddddddddddddddddddddddd................",
        "dddddddddddddddddddddddddddddddddddddddddddddddddddddddddddd................",
        "ddddddddddddddddddddddd..............ddddddddddddddddddddddd................",
        "ggggggggggggggg..............................ggggggggggggggg................",
        "GGGGGGGGGGGGG..................................GGGGGGGGGGGGG................",
        ".GGGGGGGGGGGG..................................GGGGGGGGGGGG.................",
        ".GGGGGGGGGGG....................................GGGGGGGGGGG.................",
        "..GGGGGGGGGG....................................GGGGGGGGGG..................",
        "..hhhhhhhhh......................................hhhhhhhhh..................",
        "...hhhhhhhh......................................hhhhhhhh...................",
        "...hhhhhhh........................................hhhhhhh...................",
        "....hhhhhh........................................hhhhhh....................", };

    public static final int PAD_X_LEFT = 6;
    public static final int PAD_X_RIGHT = 16;
    public static final int PAD_Y = 9;
    public static final int PAD_W = 8;
    public static final int PAD_H = 8;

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
     * underside paddles and trigger clicks are listed in the strip; pad clicks stay on the pads.
     */
    public static final Hit[] HITS = { new Hit(PhysicalButton.L1, 4, 0, 5, 2), new Hit(PhysicalButton.R1, 21, 0, 5, 2),

        new Hit(PhysicalButton.VIEW, 19, 1, 2, 2), new Hit(PhysicalButton.MENU, 9, 1, 2, 2),
        new Hit(PhysicalButton.STEAM, 14, 3, 2, 2),

        new Hit(PhysicalButton.DPAD_UP, 4, 2, 2, 2), new Hit(PhysicalButton.DPAD_LEFT, 2, 4, 2, 2),
        new Hit(PhysicalButton.DPAD_RIGHT, 6, 4, 2, 2), new Hit(PhysicalButton.DPAD_DOWN, 4, 6, 2, 2),

        new Hit(PhysicalButton.Y, 24, 2, 2, 2), new Hit(PhysicalButton.X, 22, 4, 2, 2),
        new Hit(PhysicalButton.B, 26, 4, 2, 2), new Hit(PhysicalButton.A, 24, 6, 2, 2),

        new Hit(PhysicalButton.STICK_LEFT_PRESS, 9, 4, STICK_BOX, STICK_BOX),
        new Hit(PhysicalButton.STICK_RIGHT_PRESS, 16, 4, STICK_BOX, STICK_BOX),
        new Hit(PhysicalButton.QAM, 14, 11, 2, 2),

        new Hit(PhysicalButton.PADDLE_L4, 30, 8, 4, 4), new Hit(PhysicalButton.PADDLE_R4, 34, 8, 4, 4),
        new Hit(PhysicalButton.PADDLE_L5, 30, 14, 4, 4), new Hit(PhysicalButton.PADDLE_R5, 34, 14, 4, 4),
        new Hit(PhysicalButton.CLICK_LEFT_TRIG, 30, 2, 4, 4), new Hit(PhysicalButton.CLICK_RIGHT_TRIG, 34, 2, 4, 4),
        new Hit(PhysicalButton.CLICK_LEFT_PAD, 8, 11, 4, 4), new Hit(PhysicalButton.CLICK_RIGHT_PAD, 18, 11, 4, 4) };

    /**
     * Trigger and stick anchors are texture-space positions, before multiplying by SCALE. The two
     * trigger bars sit inside the shoulder-button bumps; their x values mirror each other about the
     * face centre (4 and 21, aligned with L1 and R1).
     */
    public static final int TRIGGER_LEFT_ANCHOR_X = 4;
    public static final int TRIGGER_LEFT_ANCHOR_Y = 0;
    public static final int TRIGGER_RIGHT_ANCHOR_X = 21;
    public static final int TRIGGER_RIGHT_ANCHOR_Y = 0;
    public static final int STICK_LEFT_ANCHOR_X = 9;
    public static final int STICK_LEFT_ANCHOR_Y = 4;
    public static final int STICK_RIGHT_ANCHOR_X = 16;
    public static final int STICK_RIGHT_ANCHOR_Y = 4;

    private LayoutGeometry() {}
}
