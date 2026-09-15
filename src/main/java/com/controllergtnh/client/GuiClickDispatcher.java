package com.controllergtnh.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ControllerGtnhGuiBridge;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiSlot;
import net.minecraft.client.gui.inventory.ControllerGtnhCreativeScroll;

import org.lwjgl.input.Keyboard;

import com.controllergtnh.api.ControllerState;
import com.controllergtnh.triton.TritonProtocol;

import cpw.mods.fml.client.GuiScrollingList;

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

    void handleClick(GuiScreen gui, ControllerState s, GuiCursor cursor, Object focusOwner) {
        long now = Minecraft.getSystemTime();
        boolean left = leftButtonDown(s);
        boolean right = (s.buttons & TritonProtocol.BTN_X) != 0;

        // Shift-click is decided inside the container from Keyboard.isKeyDown, not from a key binding,
        // so the only way to make one is to be holding shift as the click goes in. Held for the length
        // of this call and dropped straight after: the backend refills its key state from the native
        // side every frame, and leaving it set is how a key ends up stuck down.
        GuiShiftKey.set(s.triggerLeft > GUI_TRIGGER_PRESS);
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
                if (!pressListRow(now, cursor, focusOwner)) {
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
            GuiShiftKey.set(false);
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
    private boolean pressListRow(long now, GuiCursor cursor, Object focusOwner) {
        boolean sameSpot = Math.abs(cursor.x() - lastClickX) <= 3 && Math.abs(cursor.y() - lastClickY) <= 3;
        boolean quick = now - lastClickMs <= DOUBLE_CLICK_MS;
        if (focusOwner instanceof GuiSlot) {
            GuiSlot list = (GuiSlot) focusOwner;
            if (sameSpot && quick) {
                // Same row, pressed twice: open it. The list loads a world only on a double click, and a
                // player pointing at a row with a stick should not have to press twice in quick
                // succession to get there.
                ControllerGtnhGuiBridge.activateListEntry(list, cursor.x(), cursor.y(), true);
                lastClickMs = 0L; // a third press starts a fresh pair instead of reloading
                return true;
            }
            // The first press selects. Without this nothing happened until the second press, and
            // whatever the screen only shows for a selection was missing when the second one looked.
            ControllerGtnhGuiBridge.activateListEntry(list, cursor.x(), cursor.y(), false);
            lastClickMs = now;
            lastClickX = cursor.x();
            lastClickY = cursor.y();
            return true;
        }
        if (focusOwner instanceof GuiScrollingList && ControllerGtnhGuiBridge.forgeListsReadable()) {
            GuiScrollingList list = (GuiScrollingList) focusOwner;
            if (sameSpot && quick) {
                ControllerGtnhGuiBridge.forgeActivate(list, cursor.x(), cursor.y(), true);
                lastClickMs = 0L; // a third press starts a fresh pair instead of reopening
                return true;
            }
            ControllerGtnhGuiBridge.forgeActivate(list, cursor.x(), cursor.y(), false);
            lastClickMs = now;
            lastClickX = cursor.x();
            lastClickY = cursor.y();
            return true;
        }
        return false;
    }

    /**
     * D-pad scrolls the creative item list. Vanilla only reacts to wheel events, which cannot be
     * synthesised, so this drives the list through its own scroll method instead
     * (see {@link ControllerGtnhCreativeScroll}).
     */
    void handleScroll(GuiScreen gui, ControllerState s) {
        boolean up = (s.buttons & TritonProtocol.BTN_DPAD_UP) != 0;
        boolean down = (s.buttons & TritonProtocol.BTN_DPAD_DOWN) != 0;
        if (!ControllerGtnhCreativeScroll.isScrollable(gui) || up == down) {
            scrollUpWasDown = false;
            scrollDownWasDown = false;
            scrollRepeatCountdown = 0;
            if (ControllerGtnhCreativeScroll.isBroken() && !reportedScrollUnavailable) {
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
            ControllerGtnhCreativeScroll.scroll(gui, down ? 1 : -1);
        } else if (--scrollRepeatCountdown <= 0) {
            scrollRepeatCountdown = SCROLL_REPEAT_TICKS;
            ControllerGtnhCreativeScroll.scroll(gui, down ? 1 : -1);
        }
        scrollUpWasDown = up;
        scrollDownWasDown = down;
    }

    void handleEscape(GuiScreen gui, ControllerState s) {
        // B is "back out of this screen". Menu is deliberately not handled here: one press would
        // otherwise be seen by both this and the world-side toggle, which is what made the pause
        // menu appear and vanish again on a single press. View is unassigned.
        boolean down = (s.buttons & TritonProtocol.BTN_B) != 0;
        if (down && !escapeWasDown) {
            ControllerGtnhGuiBridge.key(gui, CHAR_ESCAPE, Keyboard.KEY_ESCAPE);
        }
        escapeWasDown = down;
    }

    void clear() {
        clickWasDown = false;
        rightWasDown = false;
        escapeWasDown = false;
        heldButton = -1;
    }
}
