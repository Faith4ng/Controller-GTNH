package com.controllergtnh.client;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ControllerGtnhGuiBridge;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.ControllerGtnhContainerBridge;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.inventory.Slot;

import org.lwjgl.input.Mouse;

import com.controllergtnh.api.ControllerState;
import com.controllergtnh.config.ControllerSettings;
import com.controllergtnh.triton.TritonProtocol;

final class GuiPointerController {

    /** Below this stick deflection the pointer stays put. */
    private static final float STICK_DEADZONE = 0.25f;

    /**
     * Leaky accumulator over pad movement, which is what separates a drag from a resting thumb.
     *
     * <p>
     * A finger on one of these pads does not sit still: it drifts by a fraction of a percent every
     * tick. A plain threshold cannot tell that from a slow deliberate drag, because given enough ticks
     * the two arrive at the same speed. This can: it charges quickly while the finger is being drawn
     * across the pad and drains at a fixed rate when it is not, so drift settles well below the trigger
     * while a drag passes it in a tick or two.
     */
    private float padTravel;

    private static final float PAD_TRAVEL_TRIGGER = 0.05f;

    /** Fraction of the accumulator that survives each tick, i.e. how fast drift drains away. */
    private static final float PAD_TRAVEL_LEAK = 0.8f;

    /** A pad jump this large is a finger crossing the seam between the pad's halves, not a drag. */
    private static final float PAD_SEAM_JUMP = 0.5f;

    /**
     * Strength of that pull at the very centre of the ring, in GUI pixels per second. The stick
     * moves the cursor at seven hundred, so this is an assist rather than a takeover: a player
     * pushing anywhere can always outrun it.
     */
    private static final float SNAP_STRENGTH = 90f;

    /**
     * Consecutive ticks of "the pointer is not where we left it" before a mouse is believed.
     *
     * <p>
     * Placing the pointer and reading it back are a tick apart, because the position only updates when
     * the backend pumps its events. One tick of disagreement is therefore the normal aftermath of this
     * mod's own placement rather than a player reaching for the mouse, and a latched flag turned that
     * one reading into the arrow staying on screen for the rest of the session.
     */
    private static final int HAND_MOVE_TICKS = 2;

    private static final int PAD_CLAIM_HOLD = 15;

    private final GuiCursor cursor = new GuiCursor();
    private final GuiPointerPlatform platform = new GuiPointerPlatform();

    private boolean padTracked;
    private float lastPadX;
    private float lastPadY;
    private boolean snapped;

    /** The rectangle of whatever is currently pulling the cursor, for the highlight. */
    private float snapLeft;
    private float snapTop;
    private float snapWidth;
    private float snapHeight;

    /**
     * True while the system arrow belongs on screen, which is whenever the pointer was last moved by
     * something that is not the stick.
     *
     * <p>
     * A player on the pad should not have an arrow sitting over the interface; a player who reaches
     * for the mouse or the trackpad should not have to guess where it is. The stick is what makes the
     * pointer this mod's own, so driving it hides the arrow, and every other pointer device -- the
     * mouse, a laptop touchpad, the controller's trackpad -- brings it back.
     */
    private boolean pointerWanted;

    /** Last modality written to the log, so it is a source change that gets reported, not every tick. */
    private boolean pointerLogged;
    private boolean pointerLoggedVisible;

    /** Ticks the pointer has sat away from where this mod put it, i.e. how sure the mouse reading is. */
    private int handMoveTicks;

    /** Ticks left of "the player just used the trackpad", so the arrow lingers after a drag ends. */
    private int padClaimTicks;

    /** Where the focus was when the pointer was last put on it, so it is only chased when it moves. */
    private float pushedFocusX;
    private float pushedFocusY;
    private boolean pushedFocusValid;

    void updatePointer(Minecraft mc, ControllerState s, ControllerSettings cfg, float dtSeconds) {
        GuiScreen current = mc.currentScreen;
        if (current == null) {
            padTracked = false;
            return;
        }
        movePointer(mc, current, s, cfg, dtSeconds);
        // After the input, never before: the pull is an assist on top of the player's own motion,
        // and applying it first would make the cursor fight the hand.
        snapped = pullTowardsNearest(current, cfg, dtSeconds);
    }

    private void movePointer(Minecraft mc, GuiScreen gui, ControllerState s, ControllerSettings cfg, float dtSeconds) {
        if (dragWithPad(mc, gui, s, cfg)) {
            return; // The pad is the pointer this tick, whether or not it moved.
        }
        float stickX = s.stickRightX;
        float stickY = s.stickRightY; // screen-style Y, same as the pad path above
        if (Math.sqrt(stickX * stickX + stickY * stickY) > STICK_DEADZONE) {
            cursor.move(
                stickX * GuiCursor.PIXELS_PER_SECOND * (float) cfg.guiCursorSpeed * dtSeconds,
                stickY * GuiCursor.PIXELS_PER_SECOND * (float) cfg.guiCursorSpeed * dtSeconds,
                gui.width,
                gui.height);
            platform.place(mc, cursor, gui.width, gui.height);
            pointerWanted = false;
            return;
        }
        platform.adopt(mc, gui, cursor);
    }

    /**
     * Drag the pointer with a finger on the right trackpad.
     *
     * <p>
     * A trackpad is a pointer device, so this runs in focus mode as well: touching one shows the arrow
     * and drags it, while the stick keeps driving the focus. Holding a finger still on the pad claims
     * the pointer without moving it and without showing the arrow, which is what the thumbs resting on
     * those pads would otherwise do all session.
     *
     * @return whether a finger is on the pad, i.e. whether the pad rather than the stick is the pointer
     */
    boolean dragWithPad(Minecraft mc, GuiScreen gui, ControllerState s, ControllerSettings cfg) {
        if ((s.buttons & TritonProtocol.BTN_TOUCH_RIGHT_PAD) == 0) {
            padTracked = false;
            return false;
        }
        if (!padTracked) {
            padTracked = true;
            lastPadX = s.padRightX;
            lastPadY = s.padRightY;
            padTravel = 0f;
            return true;
        }
        float padDx = s.padRightX - lastPadX;
        float padDy = s.padRightY - lastPadY;
        lastPadX = s.padRightX;
        lastPadY = s.padRightY;
        float travel = Math.abs(padDx) + Math.abs(padDy);
        if (travel > PAD_SEAM_JUMP) {
            return true; // a finger crossing the seam between the pad's halves, not a drag
        }
        padTravel = padTravel * PAD_TRAVEL_LEAK + travel;
        if (padTravel < PAD_TRAVEL_TRIGGER) {
            return true; // a thumb at rest: its drift charges this too slowly to ever reach the trigger
        }
        padClaimTicks = PAD_CLAIM_HOLD;
        // Relative to the screen, not to a fixed number of GUI pixels: the same constant is half a
        // screen at one GUI scale and two at the next, which is how the trackpad came to feel far
        // faster than the stick it sits next to. guiCursorSpeed still scales both together.
        float gain = gui.width * (float) cfg.guiPadSweeps * (float) cfg.guiCursorSpeed;
        cursor.move(
            padDx * gain,
            // No negation: GuiCursor.move *adds* dy to a screen coordinate, and the pad already reports
            // screen-style Y (larger is further down), so a finger moving up yields the negative dy the
            // cursor needs.
            padDy * gain,
            gui.width,
            gui.height);
        platform.place(mc, cursor, gui.width, gui.height);
        return true;
    }

    /**
     * Finds the closest thing worth aiming at and lets it pull the cursor.
     *
     * <p>
     * Two kinds of target, because they are the two things a pad player has to hit: the buttons a
     * screen puts up, and the slots of a container. Everything else in this game is one or the
     * other, or is a text field where snapping would only be in the way.
     */
    private boolean pullTowardsNearest(GuiScreen gui, ControllerSettings cfg, float dtSeconds) {
        if (!cfg.assistedCursor) {
            return false;
        }
        float radius = (float) cfg.snapRadius;
        if (radius <= 0f) {
            return false;
        }
        float bestX = 0f;
        float bestY = 0f;
        float bestLeft = 0f;
        float bestTop = 0f;
        float bestWidth = 0f;
        float bestHeight = 0f;
        float bestDist = radius;
        boolean found = false;

        List<GuiButton> buttons = ControllerGtnhGuiBridge.buttons(gui);
        if (buttons != null) {
            for (int i = 0; i < buttons.size(); i++) {
                GuiButton button = buttons.get(i);
                if (button == null || !button.visible) {
                    continue;
                }
                float tx = button.xPosition + button.width / 2f;
                float ty = button.yPosition + button.height / 2f;
                float dist = distanceTo(tx, ty);
                if (dist < bestDist) {
                    bestDist = dist;
                    bestX = tx;
                    bestY = ty;
                    bestLeft = button.xPosition;
                    bestTop = button.yPosition;
                    bestWidth = button.width;
                    bestHeight = button.height;
                    found = true;
                }
            }
        }

        if (gui instanceof GuiContainer) {
            GuiContainer container = (GuiContainer) gui;
            int left = ControllerGtnhContainerBridge.left(container);
            int top = ControllerGtnhContainerBridge.top(container);
            List<?> slots = container.inventorySlots.inventorySlots;
            for (int i = 0; i < slots.size(); i++) {
                Object entry = slots.get(i);
                if (!(entry instanceof Slot)) {
                    continue;
                }
                Slot slot = (Slot) entry;
                // A slot is sixteen pixels square, so its centre is eight in from both edges.
                float tx = left + slot.xDisplayPosition + 8f;
                float ty = top + slot.yDisplayPosition + 8f;
                float dist = distanceTo(tx, ty);
                if (dist < bestDist) {
                    bestDist = dist;
                    bestX = tx;
                    bestY = ty;
                    bestLeft = left + slot.xDisplayPosition;
                    bestTop = top + slot.yDisplayPosition;
                    bestWidth = 16f;
                    bestHeight = 16f;
                    found = true;
                }
            }
        }

        if (found) {
            snapLeft = bestLeft;
            snapTop = bestTop;
            snapWidth = bestWidth;
            snapHeight = bestHeight;
        }
        return found && cursor.pullTowards(bestX, bestY, radius, SNAP_STRENGTH, dtSeconds, gui.width, gui.height);
    }

    private float distanceTo(float tx, float ty) {
        float dx = tx - cursor.x();
        float dy = ty - cursor.y();
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    /**
     * Decide whether the arrow belongs on screen, from whichever device moved the pointer last.
     *
     * <p>
     * The stick wins over everything. It is the one device whose whole point is that the player is not
     * using a pointer, and it has to outrank a finger resting on the trackpad -- otherwise a thumb
     * parked on a pad, drifting by a fraction of a percent per tick, keeps the arrow on screen no
     * matter what the stick does. A mouse or a touchpad is detected as a pointer that ended up
     * somewhere this mod did not put it, which needs no cooperation from the device and covers both
     * at once.
     *
     * <p>
     * Called after the input for the tick, so it reads the same state the rest of the tick acted on.
     */
    void trackPointerSource(ControllerState s, ControllerSettings cfg) {
        if (padClaimTicks > 0) {
            padClaimTicks--;
        }
        handMoveTicks = platform.movedByHand() ? handMoveTicks + 1 : 0;
        // Recomputed every tick rather than latched. A latched flag turned one bad reading into a
        // session-long one, and the readings are easy to get wrong: placing the pointer and reading it
        // back are a tick apart, so this mod's own placement looks like a mouse move for one tick.
        if (!cfg.hidePointer) {
            pointerWanted = true;
        } else if (stickOrDpadActive(s)) {
            pointerWanted = false;
        } else {
            pointerWanted = padClaimTicks > 0 || handMoveTicks >= HAND_MOVE_TICKS;
        }
        if (cfg.logDiagnostics && (!pointerLogged || pointerWanted != pointerLoggedVisible)) {
            pointerLogged = true;
            pointerLoggedVisible = pointerWanted;
            logPointerState(s);
        }
    }

    private void logPointerState(ControllerState s) {
        com.controllergtnh.proxy.CommonProxy.log.info(
            "pointer: visible=" + pointerWanted
                + " stick="
                + stickOrDpadActive(s)
                + " padTouch="
                + ((s.buttons & TritonProtocol.BTN_TOUCH_RIGHT_PAD) != 0)
                + " padRaw=("
                + s.padRightX
                + ","
                + s.padRightY
                + ")"
                + " padTravel="
                + padTravel
                + " handTicks="
                + handMoveTicks
                + " padClaim="
                + padClaimTicks);
    }

    /**
     * True when the focus is being driven, by either stick or by the d-pad.
     *
     * <p>
     * Both sticks move the focus, so both have to count here. Asking only about the right one left the
     * arrow on screen for a player navigating with the left, and asking the focus's own question keeps
     * the two from drifting apart again.
     */
    private boolean stickOrDpadActive(ControllerState s) {
        int dpad = TritonProtocol.BTN_DPAD_LEFT | TritonProtocol.BTN_DPAD_RIGHT
            | TritonProtocol.BTN_DPAD_UP
            | TritonProtocol.BTN_DPAD_DOWN;
        if ((s.buttons & dpad) != 0) {
            return true;
        }
        return GuiStickDirection.of(s) != -1;
    }

    /**
     * Puts the pointer on the focus.
     *
     * <p>
     * The pointer is still moved even though it may be hidden, and clicks are still injected with
     * its coordinates. That is the point: everything below this line -- pressing, dragging, releasing
     * -- keeps working exactly as it did with a free pointer, and only the part that decides where
     * the pointer <i>goes</i> changed.
     */
    void syncToFocus(Minecraft mc, GuiScreen gui, boolean focusPlaced, float focusX, float focusY) {
        if (!focusPlaced) {
            pushedFocusValid = false;
            return;
        }
        if (pushedFocusValid && focusX == pushedFocusX && focusY == pushedFocusY) {
            // The focus has not moved, so the pointer is already where it belongs. Pushing it again
            // every tick would drag a real mouse back twenty times a second -- in the main menu as
            // much as in a container -- and the player would have no way to reach anything by hand.
            return;
        }
        cursor.set(focusX, focusY, gui.width, gui.height);
        if (platform.place(mc, cursor, gui.width, gui.height)) {
            pushedFocusX = focusX;
            pushedFocusY = focusY;
            pushedFocusValid = true;
        }
    }

    void forgetCursor() {
        cursor.forget();
    }

    void setArrowHidden(boolean wanted) {
        platform.setArrowHidden(wanted);
    }

    void onScreenEnter(Minecraft mc, GuiScreen current) {
        cursor.centre(current.width, current.height);
        // Every screen opens with the arrow hidden, because the pad is what opened it. The pointer is
        // taken as though it were already ours: otherwise the gap between where it sits and where this
        // mod last put it reads as a mouse move and shows the arrow again on the first tick.
        pointerWanted = false;
        handMoveTicks = 0;
        padClaimTicks = 0;
        if (Mouse.isCreated()) {
            platform.acceptWindowPointer(Mouse.getX(), Mouse.getY());
        }
        platform.place(mc, cursor, current.width, current.height);
    }

    void onReset() {
        padTracked = false;
    }

    boolean pointerWanted() {
        return pointerWanted;
    }

    void clearSnap() {
        snapped = false;
        snapLeft = 0f;
        snapTop = 0f;
        snapWidth = 0f;
        snapHeight = 0f;
    }

    void clearPushedFocus() {
        pushedFocusValid = false;
    }

    GuiCursor cursor() {
        return cursor;
    }

    float x() {
        return cursor.x();
    }

    float y() {
        return cursor.y();
    }

    boolean snapped() {
        return snapped;
    }

    float snapLeft() {
        return snapLeft;
    }

    float snapTop() {
        return snapTop;
    }

    float snapWidth() {
        return snapWidth;
    }

    float snapHeight() {
        return snapHeight;
    }
}
