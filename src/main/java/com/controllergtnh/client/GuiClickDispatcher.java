package com.controllergtnh.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ControllerGtnhGuiBridge;
import net.minecraft.client.gui.GuiScreen;

import org.lwjgl.input.Keyboard;

import com.controllergtnh.api.ControllerState;
import com.controllergtnh.client.focus.UiAction;
import com.controllergtnh.client.focus.UiNode;
import com.controllergtnh.client.focus.adapter.CreativeScreenAdapter;
import com.controllergtnh.triton.TritonProtocol;

final class GuiClickDispatcher {

    /** Left mouse button, as Minecraft numbers them. */
    private static final int BUTTON_LEFT = 0;
    private static final int BUTTON_RIGHT = 1;

    /**
     * Trigger travel that counts as R2 in a screen, matching the attack threshold the world uses: the
     * same pull should do the same thing whether or not a screen happens to be open.
     */
    private static final float GUI_TRIGGER_PRESS = 0.85f;

    /** Escape, as a character; this is what Minecraft's own keyboard path hands to a screen. */
    private static final char CHAR_ESCAPE = '\u001b';

    /** How long after a click another one on the same spot counts as a double click. */
    private static final long DOUBLE_CLICK_MS = 600L;

    /** D-pad scrolling repeats while held: first after a pause, then steadily. */
    private static final int SCROLL_REPEAT_DELAY_TICKS = 5;
    private static final int SCROLL_REPEAT_TICKS = 3;

    private boolean clickWasDown;
    /** Previous state of the right button, to catch the edge that starts its own press. */
    private boolean rightWasDown;
    private int heldButton = -1;
    private long heldSinceMs;
    private long lastClickMs;
    private int lastClickX = Integer.MIN_VALUE;
    private int lastClickY = Integer.MIN_VALUE;
    private boolean escapeWasDown;
    private boolean scrollUpWasDown;
    private boolean scrollDownWasDown;
    private int scrollRepeatCountdown;
    private boolean reportedScrollUnavailable;
    private final CreativeScreenAdapter creative = new CreativeScreenAdapter();

    void handleClick(GuiScreen gui, ControllerState s, GuiCursor cursor, UiNode focusedNode) {
        handleClick(gui, s, cursor, focusedNode, Minecraft.getSystemTime());
    }

    /**
     * The click handler with the clock passed in. Tests drive this overload: reading the real clock
     * goes through LWJGL, which a headless test cannot load.
     */
    void handleClick(GuiScreen gui, ControllerState s, GuiCursor cursor, UiNode focusedNode, long now) {
        boolean left = leftButtonDown(s);
        boolean right = (s.buttons & TritonProtocol.BTN_X) != 0;

        // Shift-click is decided inside the container from Keyboard.isKeyDown, not from a key binding,
        // so the only way to make one is to be holding shift as the click goes in. Borrowed for the
        // length of this call and handed straight back: that byte is the one the player is typing
        // into, and nothing outside a real key event ever rewrites it, so a value left here would
        // stay here. Writing a flat false after every click cleared the key a player was still
        // holding, which broke shift-click with the mouse as well as with the pad.
        boolean shift = s.triggerLeft > GUI_TRIGGER_PRESS;
        GuiShiftKey.hold(shift);
        try {
            if (heldButton >= 0) {
                // Held and possibly moving: this is what drags a stack between slots. Whichever button
                // started the press keeps it until it is let go, so the other one cannot turn a drag into
                // a different operation halfway through.
                if (heldButton == BUTTON_LEFT ? left : right) {
                    ControllerGtnhGuiBridge.drag(gui, cursor.x(), cursor.y(), heldButton, now - heldSinceMs);
                } else {
                    ControllerGtnhGuiBridge.release(gui, cursor.x(), cursor.y(), heldButton);
                    heldButton = -1;
                }
            } else if (left && !clickWasDown) {
                if (!activateFocusedNode(gui, now, cursor, focusedNode)) {
                    lastClickMs = now;
                    lastClickX = cursor.x();
                    lastClickY = cursor.y();
                    heldButton = BUTTON_LEFT;
                    heldSinceMs = now;
                    ControllerGtnhGuiBridge.press(gui, cursor.x(), cursor.y(), heldButton);
                }
            } else if (right && !rightWasDown) {
                heldButton = BUTTON_RIGHT;
                heldSinceMs = now;
                ControllerGtnhGuiBridge.press(gui, cursor.x(), cursor.y(), heldButton);
            }
            clickWasDown = left;
            rightWasDown = right;
        } finally {
            GuiShiftKey.restore();
        }
    }

    /**
     * The left mouse button, as the pad sees it: A, a click of the right trackpad, or R2 pulled past the
     * travel that attacks out in the world.
     */
    private static boolean leftButtonDown(ControllerState s) {
        return (s.buttons & (TritonProtocol.BTN_A | TritonProtocol.BTN_CLICK_RIGHT_PAD)) != 0
            || s.triggerRight > GUI_TRIGGER_PRESS;
    }

    /**
     * Presses a row of whatever scrolling list has the focus, and reports whether it did.
     *
     * <p>
     * Rows listen to their own mouse handling rather than to the screen's, so the injected click never
     * reached them and they read as unselectable; the list is asked directly instead. A row consumes the
     * press either way, so the caller must not also send it a plain click.
     */
    private boolean activateFocusedNode(GuiScreen gui, long now, GuiCursor cursor, UiNode focusedNode) {
        if (focusedNode == null) {
            return false;
        }
        boolean sameSpot = Math.abs(cursor.x() - lastClickX) <= 3 && Math.abs(cursor.y() - lastClickY) <= 3;
        boolean quick = now - lastClickMs <= DOUBLE_CLICK_MS;
        boolean doubleClick = sameSpot && quick;
        UiAction action = new UiAction(gui, cursor.x(), cursor.y(), BUTTON_LEFT, 0L, doubleClick);
        if (!focusedNode.activate(action)) {
            return false;
        }
        if (doubleClick) {
            // A third press starts a fresh pair instead of reopening or reloading the same row.
            lastClickMs = 0L;
        } else {
            // The first press selects immediately, so controls exposed only after selection exist for
            // the next press. List nodes own their specialised dispatch; ordinary mouse lifecycle stays here.
            lastClickMs = now;
            lastClickX = cursor.x();
            lastClickY = cursor.y();
        }
        return true;
    }

    /**
     * D-pad scrolls the creative item list. Vanilla only reacts to wheel events, which cannot be
     * synthesised, so this drives the list through its screen adapter instead.
     */
    void handleScroll(GuiScreen gui, ControllerState s) {
        boolean up = (s.buttons & TritonProtocol.BTN_DPAD_UP) != 0;
        boolean down = (s.buttons & TritonProtocol.BTN_DPAD_DOWN) != 0;
        if (!creative.supports(gui) || up == down) {
            scrollUpWasDown = false;
            scrollDownWasDown = false;
            scrollRepeatCountdown = 0;
            if (CreativeScreenAdapter.isBroken() && !reportedScrollUnavailable) {
                reportedScrollUnavailable = true;
                com.controllergtnh.proxy.CommonProxy.log.warn(
                    "Creative list scrolling is unavailable: the item list field could not be reached. "
                        + "Everything else in the inventory still works.");
            }
            return;
        }
        boolean freshPress = (up && !scrollUpWasDown) || (down && !scrollDownWasDown);
        if (freshPress) {
            scrollRepeatCountdown = SCROLL_REPEAT_DELAY_TICKS;
            creative.revealScreen(gui, down ? 1 : -1);
        } else if (--scrollRepeatCountdown <= 0) {
            scrollRepeatCountdown = SCROLL_REPEAT_TICKS;
            creative.revealScreen(gui, down ? 1 : -1);
        }
        scrollUpWasDown = up;
        scrollDownWasDown = down;
    }

    void handleEscape(GuiScreen gui, ControllerState s) {
        // B is "back out of this screen". Start is deliberately not handled here: one press would
        // otherwise be seen by both this and the world-side toggle, which is what made the pause
        // menu appear and vanish again on a single press. Select is unassigned.
        boolean down = (s.buttons & TritonProtocol.BTN_B) != 0;
        if (down && !escapeWasDown) {
            ControllerGtnhGuiBridge.key(gui, CHAR_ESCAPE, Keyboard.KEY_ESCAPE);
        }
        escapeWasDown = down;
    }

    /**
     * Remembers which buttons are down without acting on them. A screen that owns the pad must not
     * leave a press unrecorded: the next screen would read the still-held button as a fresh press
     * and act on it, which is how holding B to leave one screen backed out of the next one too.
     */
    void trackOnly(ControllerState s) {
        seedFrom(s);
        heldButton = -1;
    }

    /**
     * Re-seed the edge trackers from the state a screen is opening into.
     *
     * <p>
     * A screen can open while a button is still held: X opens a crafting table from the world, and
     * that same physical press is still down on the tick the container appears. Clearing the
     * trackers here would read the held button as a fresh press, and the new screen would receive a
     * click the player never made. Where it lands is the slot nearest the screen's middle, because
     * that is where an opening container puts its focus, and a right-click there is the half-stack
     * pickup.
     *
     * <p>
     * Adopting the state instead means a press that opened a screen belongs to the world it was made
     * in -- the same rule {@link #trackOnly(ControllerState)} applies to a screen that owns the pad.
     */
    void onScreenEnter(ControllerState s) {
        seedFrom(s);
        heldButton = -1;
        scrollRepeatCountdown = 0;
    }

    /** What the pad reports as down right now, with no edge remembered. */
    private void seedFrom(ControllerState s) {
        clickWasDown = leftButtonDown(s);
        rightWasDown = (s.buttons & TritonProtocol.BTN_X) != 0;
        escapeWasDown = (s.buttons & TritonProtocol.BTN_B) != 0;
        scrollUpWasDown = (s.buttons & TritonProtocol.BTN_DPAD_UP) != 0;
        scrollDownWasDown = (s.buttons & TritonProtocol.BTN_DPAD_DOWN) != 0;
    }

    void clear() {
        clickWasDown = false;
        rightWasDown = false;
        escapeWasDown = false;
        heldButton = -1;
    }
}
