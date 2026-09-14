package com.controllergtnh.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ControllerGtnhGuiBridge;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.ControllerGtnhCreativeScroll;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import com.controllergtnh.api.ControllerState;
import com.controllergtnh.config.ControllerSettings;
import com.controllergtnh.triton.TritonProtocol;

/**
 * A pointer for GUIs, driven by the controller.
 *
 * <p>
 * The pointer is the real one. Rather than drawing our own and hoping the clicks line up, this
 * moves the OS pointer -- Minecraft draws the cursor from {@code Mouse.getX()/getY()} -- and calls
 * the screen's own input handlers through {@link ControllerGtnhGuiBridge}. Hovering, tooltips,
 * button highlighting and click targets are therefore the game's own behaviour, not a parallel
 * implementation that can drift away from it.
 *
 * <p>
 * It also co-operates with a human: when the controller is not asking for anything, the pointer
 * position is read back from the mouse, so someone using both is never fighting a ghost cursor.
 */
public final class GuiNavigator {

    /** Below this stick deflection the pointer stays put. */
    private static final float STICK_DEADZONE = 0.25f;

    /** Left mouse button, as Minecraft numbers them. */
    private static final int BUTTON_LEFT = 0;

    /** Escape, as a character; this is what Minecraft's own keyboard path hands to a screen. */
    private static final char CHAR_ESCAPE = '\u001b';

    private final GuiCursor cursor = new GuiCursor();

    private GuiScreen screen;
    private boolean padTracked;
    private float lastPadX;
    private float lastPadY;
    private boolean clickWasDown;
    private boolean escapeWasDown;
    private int heldButton = -1;
    private long heldSinceMs;

    /** D-pad scrolling repeats while held: first after a pause, then steadily. */
    private static final int SCROLL_REPEAT_DELAY_TICKS = 5;
    private static final int SCROLL_REPEAT_TICKS = 3;

    private boolean scrollUpWasDown;
    private boolean scrollDownWasDown;
    private int scrollRepeatCountdown;
    private boolean reportedScrollUnavailable;

    /**
     * @param dtSeconds how much time this tick covers, so stick-driven movement does not depend on
     *                  frame rate
     */
    public void update(Minecraft mc, ControllerState s, ControllerSettings cfg, float dtSeconds) {
        GuiScreen current = mc.currentScreen;
        if (current == null) {
            reset();
            return;
        }
        if (current != screen) {
            screen = current;
            cursor.centre(current.width, current.height);
            pushPointerToWindow(mc, current);
        }

        movePointer(mc, current, s, cfg, dtSeconds);
        handleClick(current, s);
        handleEscape(current, s);
        handleScroll(current, s);
    }

    /** Forget the gesture and any held button, e.g. when the GUI closes or the pad disconnects. */
    public void reset() {
        screen = null;
        padTracked = false;
        clickWasDown = false;
        escapeWasDown = false;
        heldButton = -1;
        cursor.forget();
    }

    private void movePointer(Minecraft mc, GuiScreen gui, ControllerState s, ControllerSettings cfg, float dtSeconds) {
        boolean touchingPad = (s.buttons & TritonProtocol.BTN_TOUCH_RIGHT_PAD) != 0;
        float dx = 0f;
        float dy = 0f;

        if (touchingPad) {
            if (!padTracked) {
                padTracked = true;
                lastPadX = s.padRightX;
                lastPadY = s.padRightY;
            } else {
                float padDx = s.padRightX - lastPadX;
                float padDy = s.padRightY - lastPadY;
                lastPadX = s.padRightX;
                lastPadY = s.padRightY;
                // The pad reports absolute positions that jump when a finger crosses the seam
                // between its halves; read a jump as "not a drag" rather than a teleport.
                if (Math.abs(padDx) <= 0.5f && Math.abs(padDy) <= 0.5f) {
                    dx = padDx * GuiCursor.PIXELS_PER_SWEEP * (float) cfg.guiCursorSpeed;
                    dy = -padDy * GuiCursor.PIXELS_PER_SWEEP * (float) cfg.guiCursorSpeed;
                }
            }
        } else {
            padTracked = false;
            float stickX = s.stickRightX;
            float stickY = -s.stickRightY;
            if (Math.sqrt(stickX * stickX + stickY * stickY) > STICK_DEADZONE) {
                dx = stickX * GuiCursor.PIXELS_PER_SECOND * (float) cfg.guiCursorSpeed * dtSeconds;
                dy = stickY * GuiCursor.PIXELS_PER_SECOND * (float) cfg.guiCursorSpeed * dtSeconds;
            }
        }

        if (dx != 0f || dy != 0f) {
            cursor.move(dx, dy, gui.width, gui.height);
            pushPointerToWindow(mc, gui);
        } else {
            adoptRealPointer(mc, gui);
        }
    }

    /** Put the OS pointer where our cursor is, so what is drawn is what will be clicked. */
    private void pushPointerToWindow(Minecraft mc, GuiScreen gui) {
        if (!Mouse.isCreated() || gui.width <= 0 || gui.height <= 0) {
            return;
        }
        int windowX = GuiCursor.toWindowX(cursor.x(), gui.width, mc.displayWidth);
        int windowY = GuiCursor.toWindowY(cursor.y(), gui.height, mc.displayHeight);
        try {
            Mouse.setCursorPosition(windowX, windowY);
        } catch (RuntimeException ignored) {
            // Some platforms refuse to place a cursor. The pointer still works, it just is not
            // moved for the player, and that is not worth a log line every tick.
        }
    }

    /** Someone may be using the mouse: follow it instead of clicking where we last left off. */
    private void adoptRealPointer(Minecraft mc, GuiScreen gui) {
        if (!Mouse.isCreated() || Mouse.isGrabbed() || gui.width <= 0 || gui.height <= 0) {
            return;
        }
        float guiX = GuiCursor.fromWindowX(Mouse.getX(), gui.width, mc.displayWidth);
        float guiY = GuiCursor.fromWindowY(Mouse.getY(), gui.height, mc.displayHeight);
        cursor.set(guiX, guiY, gui.width, gui.height);
    }

    private void handleClick(GuiScreen gui, ControllerState s) {
        boolean down = (s.buttons & (TritonProtocol.BTN_A | TritonProtocol.BTN_CLICK_RIGHT_PAD)) != 0;
        long now = Minecraft.getSystemTime();
        if (down && !clickWasDown) {
            heldButton = BUTTON_LEFT;
            heldSinceMs = now;
            ControllerGtnhGuiBridge.press(gui, cursor.x(), cursor.y(), heldButton);
        } else if (down && heldButton >= 0) {
            // Held and possibly moving: this is what drags a stack between slots.
            ControllerGtnhGuiBridge.drag(gui, cursor.x(), cursor.y(), heldButton, now - heldSinceMs);
        } else if (!down && clickWasDown && heldButton >= 0) {
            ControllerGtnhGuiBridge.release(gui, cursor.x(), cursor.y(), heldButton);
            heldButton = -1;
        }
        clickWasDown = down;
    }

    /**
     * D-pad scrolls the creative item list. Vanilla only reacts to wheel events, which cannot be
     * synthesised, so this drives the list through its own scroll method instead
     * (see {@link ControllerGtnhCreativeScroll}).
     */
    private void handleScroll(GuiScreen gui, ControllerState s) {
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

    private void handleEscape(GuiScreen gui, ControllerState s) {
        // B is "back out of this screen", and Menu does what it does in the world, so one button
        // both opens and closes the pause menu. View is unassigned.
        boolean down = (s.buttons & (TritonProtocol.BTN_B | TritonProtocol.BTN_MENU)) != 0;
        if (down && !escapeWasDown) {
            ControllerGtnhGuiBridge.key(gui, CHAR_ESCAPE, Keyboard.KEY_ESCAPE);
        }
        escapeWasDown = down;
    }
}
