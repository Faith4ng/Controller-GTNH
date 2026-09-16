package com.controllergtnh.client.menu;

/** Pure-data geometry for the Steam Controller menu panel. */
public final class LayoutGeometry {

    /**
     * The map is a cell-for-cell copy of the drawn controller: one map cell is one source pixel, so
     * the silhouette can be compared against the drawing without any resampling guesswork.
     */
    public static final int MAP_W = 104;
    public static final int MAP_H = 76;
    /** Display pixels per map cell. Smaller cells shrink the whole panel; the cell count never does. */
    public static final int PIXEL_SIZE = 2;
    public static final int PANEL_W = MAP_W * PIXEL_SIZE;
    public static final int PANEL_H = MAP_H * PIXEL_SIZE;

    /**
     * Pixel map, copied cell-for-cell from the controller drawing: '.' is transparent; B/b/d are
     * body (base/light/dark); G/g/h are grip; D is the directional cross, allowed on the left half
     * only. The 'g' rows at the top are the shoulder keys.
     */
    public static final String[] PANEL_MAP = {
        "....................gggggggg................................................gggggggg....................",
        ".................ggggggggggggbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbgggggggggggg.................",
        "...............ggggggggggggggbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbgggggggggggggg...............",
        "..............gggggggggggggggbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbggggggggggggggg..............",
        "..............bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb..............",
        ".............bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb.............",
        "............bbbbDDDDDDDbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb............",
        "...........bbbbbDDDDDDDbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb...........",
        "..........bbbbbbDDDDDDDbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb..........",
        "..........bbbbbbDDDDDDDbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb..........",
        "..........bbbbbbDDDDDDDbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb..........",
        ".........bbDDDDDDDDDDDDDDDDDbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb.........",
        ".........bbDDDDDDDDDDDDDDDDDbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb.........",
        ".........bbDDDDDDDDDDDDDDDDDbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb.........",
        "........BBBDDDDDDDDDDDDDDDDDBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB........",
        "........BBBDDDDDDDDDDDDDDDDDBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB........",
        "........BBBDDDDDDDDDDDDDDDDDBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB........",
        ".......BBBBDDDDDDDDDDDDDDDDDBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB.......",
        ".......BBBBBBBBBDDDDDDDBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB.......",
        ".......BBBBBBBBBDDDDDDDBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB.......",
        "......BBBBBBBBBBDDDDDDDBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB......",
        "......BBBBBBBBBBDDDDDDDBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB......",
        "......BBBBBBBBBBDDDDDDDBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB......",
        "......BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB......",
        ".....BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB.....",
        ".....BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB.....",
        ".....BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB.....",
        "....BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB....",
        "....BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB....",
        "....BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB....",
        "....BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB....",
        "...BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB...",
        "...BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB...",
        "...BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB...",
        "...BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB...",
        "...BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB...",
        "..BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB..",
        "..BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB..",
        "..BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB..",
        "..BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB..",
        "..BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB..",
        ".BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB.",
        ".BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB.",
        ".BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB.",
        ".BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB.",
        ".BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB.",
        ".BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB.",
        ".BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB.",
        "dddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddd",
        "dddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddd",
        "dddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddd",
        "dddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddd",
        "dddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddd",
        "dddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddd",
        "dddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddd",
        "dddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddd",
        "dddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddd",
        "dddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddd",
        "dddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddd",
        "GGGGGGGGGGGGGGGGGGGGGGGGGG....................................................GGGGGGGGGGGGGGGGGGGGGGGGGG",
        "GGGGGGGGGGGGGGGGGGGGGGGGG......................................................GGGGGGGGGGGGGGGGGGGGGGGGG",
        "GGGGGGGGGGGGGGGGGGGGGGGG........................................................GGGGGGGGGGGGGGGGGGGGGGGG",
        "GGGGGGGGGGGGGGGGGGGGGGG..........................................................GGGGGGGGGGGGGGGGGGGGGGG",
        ".GGGGGGGGGGGGGGGGGGGGG............................................................GGGGGGGGGGGGGGGGGGGGG.",
        ".hhhhhhhhhhhhhhhhhhhhh............................................................hhhhhhhhhhhhhhhhhhhhh.",
        ".hhhhhhhhhhhhhhhhhhhhh............................................................hhhhhhhhhhhhhhhhhhhhh.",
        ".hhhhhhhhhhhhhhhhhhhh..............................................................hhhhhhhhhhhhhhhhhhhh.",
        "..hhhhhhhhhhhhhhhhhhh..............................................................hhhhhhhhhhhhhhhhhhh..",
        "..hhhhhhhhhhhhhhhhhhh..............................................................hhhhhhhhhhhhhhhhhhh..",
        "...hhhhhhhhhhhhhhhhh................................................................hhhhhhhhhhhhhhhhh...",
        "...hhhhhhhhhhhhhhhhh................................................................hhhhhhhhhhhhhhhhh...",
        "....hhhhhhhhhhhhhhhh................................................................hhhhhhhhhhhhhhhh....",
        ".....hhhhhhhhhhhhhh..................................................................hhhhhhhhhhhhhh.....",
        "......hhhhhhhhhhhh....................................................................hhhhhhhhhhhh......",
        "........hhhhhhhhh......................................................................hhhhhhhhh........",
        "............hhh..........................................................................hhh............", };

    /** Pads and sticks are measured from the controller drawing, on the map's own cell grid. */
    public static final int PAD_LEFT_X = 20;
    public static final int PAD_RIGHT_X = 60;
    public static final int PAD_Y = 29;
    public static final int PAD_W = 24;
    public static final int PAD_H = 24;

    public static final int EXIT_RING_CENTER_Y_FROM_BOTTOM = 34;
    public static final int EXIT_RING_RADIUS = 10;
    public static final int EXIT_RING_TICKS = 20;
    public static final int EXIT_RING_TICK_SIZE = 2;
    public static final int EXIT_RING_HINT_GAP = 4;

    /** The square the stick caps are drawn in; the stick hits and their caps share it. */
    public static final int STICK_BOX = 12;

    /** A physical button's hit rectangle, in map cells. */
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
     * The trigger legends sit outside the body, one mirrored pair of columns. A column holds the
     * trigger wing on top and the two paddle cards under it, so every input that cannot be pointed
     * at on the body still has a place of its own. These x values are negative on the left and past
     * MAP_W on the right: they are panel coordinates, not map coordinates.
     */
    public static final int TRIGGER_W = 22;
    public static final int TRIGGER_H = 18;
    public static final int TRIGGER_Y = 6;
    public static final int TRIGGER_LEFT_X = -32;
    public static final int TRIGGER_RIGHT_X = MAP_W - TRIGGER_LEFT_X - TRIGGER_W;

    public static final int CARD_W = 16;
    public static final int CARD_H = 16;
    public static final int CARD_1_Y = TRIGGER_Y + TRIGGER_H + 4;
    public static final int CARD_2_Y = CARD_1_Y + CARD_H + 4;
    public static final int CARD_LEFT_X = TRIGGER_LEFT_X + (TRIGGER_W - CARD_W) / 2;
    public static final int CARD_RIGHT_X = MAP_W - CARD_LEFT_X - CARD_W;

    /** Left and right edges of the content drawn outside the body, for centring the whole screen. */
    public static final int CONTENT_LEFT = TRIGGER_LEFT_X;
    public static final int CONTENT_RIGHT = TRIGGER_RIGHT_X + TRIGGER_W;

    /*
     * Hit rectangles live on the same cell grid as the map, so a control's hit area lands exactly
     * on the drawing it represents. Positions come from the controller drawing, mirrored about the
     * body's axis so the left and right halves can never drift apart. The four underside paddles
     * and the two trigger clicks sit outside the body, in the two legend columns.
     */
    public static final Hit[] HITS = { new Hit(PhysicalButton.L1, 14, 0, 15, 4),
        new Hit(PhysicalButton.R1, 75, 0, 15, 4),

        new Hit(PhysicalButton.SELECT, 30, 5, 7, 3), new Hit(PhysicalButton.START, 67, 5, 7, 3),
        new Hit(PhysicalButton.STEAM, 48, 10, 8, 7),

        new Hit(PhysicalButton.DPAD_UP, 16, 6, 7, 5), new Hit(PhysicalButton.DPAD_LEFT, 11, 11, 5, 7),
        new Hit(PhysicalButton.DPAD_RIGHT, 23, 11, 5, 7), new Hit(PhysicalButton.DPAD_DOWN, 16, 18, 7, 5),

        new Hit(PhysicalButton.Y, 82, 5, 6, 6), new Hit(PhysicalButton.X, 76, 11, 6, 6),
        new Hit(PhysicalButton.B, 88, 11, 6, 6), new Hit(PhysicalButton.A, 82, 17, 6, 6),

        new Hit(PhysicalButton.STICK_LEFT_PRESS, 31, 13, STICK_BOX, STICK_BOX),
        new Hit(PhysicalButton.STICK_RIGHT_PRESS, 61, 13, STICK_BOX, STICK_BOX),
        new Hit(PhysicalButton.QAM, 48, 38, 8, 6),

        new Hit(PhysicalButton.CLICK_LEFT_PAD, PAD_LEFT_X, PAD_Y, PAD_W, PAD_H),
        new Hit(PhysicalButton.CLICK_RIGHT_PAD, PAD_RIGHT_X, PAD_Y, PAD_W, PAD_H),

        new Hit(PhysicalButton.CLICK_LEFT_TRIG, TRIGGER_LEFT_X, TRIGGER_Y, TRIGGER_W, TRIGGER_H),
        new Hit(PhysicalButton.CLICK_RIGHT_TRIG, TRIGGER_RIGHT_X, TRIGGER_Y, TRIGGER_W, TRIGGER_H),
        new Hit(PhysicalButton.PADDLE_L4, CARD_LEFT_X, CARD_1_Y, CARD_W, CARD_H),
        new Hit(PhysicalButton.PADDLE_L5, CARD_LEFT_X, CARD_2_Y, CARD_W, CARD_H),
        new Hit(PhysicalButton.PADDLE_R4, CARD_RIGHT_X, CARD_1_Y, CARD_W, CARD_H),
        new Hit(PhysicalButton.PADDLE_R5, CARD_RIGHT_X, CARD_2_Y, CARD_W, CARD_H) };

    /** Anchor is the top-left of the box a control is drawn in, in map cells. */
    public static final int STICK_LEFT_ANCHOR_X = 31;
    public static final int STICK_LEFT_ANCHOR_Y = 13;
    public static final int STICK_RIGHT_ANCHOR_X = 61;
    public static final int STICK_RIGHT_ANCHOR_Y = 13;

    /** The d-pad's four arms meet here; the map's 'D' cells are centred on this point. */
    public static final int DPAD_CENTER_X = 19;
    public static final int DPAD_CENTER_Y = 14;

    /** Classifies a hit as sitting outside the body, in one of the two legend columns. */
    public static boolean isOutsideBody(Hit hit) {
        return hit.x < 0 || hit.x + hit.w > MAP_W;
    }

    private LayoutGeometry() {}
}
