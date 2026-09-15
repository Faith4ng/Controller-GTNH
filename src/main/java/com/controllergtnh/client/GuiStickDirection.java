package com.controllergtnh.client;

import com.controllergtnh.api.ControllerState;

final class GuiStickDirection {

    /** Stick travel that counts as "pointing that way" for the focus. */
    private static final float FOCUS_STICK_THRESHOLD = 0.55f;

    private GuiStickDirection() {}

    /**
     * Which way either stick is pointing, as one of four directions, or -1 for "not enough".
     *
     * <p>
     * Both sticks drive the focus. The right one is already under the thumb that moves the free
     * cursor, and in a screen the left one has nothing else to do -- it walks the player only when
     * there is no screen up. Whichever is deflected further wins, so a stick resting off centre
     * cannot drag the other one's direction towards itself.
     *
     * @return one of GuiFocus.LEFT/RIGHT/UP/DOWN, or -1 when neither stick is deflected far enough.
     */
    static int of(ControllerState s) {
        float rx = s.stickRightX;
        float ry = -s.stickRightY; // screen-style Y, so forward is positive
        float lx = s.stickLeftX;
        float ly = -s.stickLeftY;
        float ax = Math.abs(lx) > Math.abs(rx) ? lx : rx;
        float ay = Math.abs(ly) > Math.abs(ry) ? ly : ry;
        if (Math.abs(ax) < FOCUS_STICK_THRESHOLD && Math.abs(ay) < FOCUS_STICK_THRESHOLD) {
            return -1;
        }
        if (Math.abs(ax) >= Math.abs(ay)) {
            return ax > 0f ? GuiFocus.RIGHT : GuiFocus.LEFT;
        }
        return ay > 0f ? GuiFocus.UP : GuiFocus.DOWN;
    }
}
