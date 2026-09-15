package com.controllergtnh.client;

import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ControllerGtnhGuiBridge;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiSlot;
import net.minecraft.client.gui.inventory.ControllerGtnhContainerBridge;
import net.minecraft.client.gui.inventory.ControllerGtnhCreativeScroll;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.inventory.Slot;

import org.lwjgl.LWJGLException;
import org.lwjgl.input.Cursor;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.GL11;

import com.controllergtnh.api.ControllerState;
import com.controllergtnh.config.ControllerSettings;
import com.controllergtnh.triton.TritonProtocol;

import cpw.mods.fml.client.GuiScrollingList;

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

    /** Left mouse button, as Minecraft numbers them. */
    private static final int BUTTON_LEFT = 0;
    private static final int BUTTON_RIGHT = 1;

    /**
     * Trigger travel that counts as R2 in a screen, matching the attack threshold the world uses: the
     * same pull should do the same thing whether or not a screen happens to be open.
     */
    private static final float GUI_TRIGGER_PRESS = 0.85f;

    /** LWJGL key code for left shift, which is one of the two {@code GuiScreen.isShiftKeyDown} tests. */
    private static final int SHIFT_KEY_CODE = 42;

    /** Escape, as a character; this is what Minecraft's own keyboard path hands to a screen. */
    private static final char CHAR_ESCAPE = '\u001b';

    private final GuiCursor cursor = new GuiCursor();

    private GuiScreen screen;
    private boolean padTracked;
    private float lastPadX;
    private float lastPadY;
    private boolean clickWasDown;
    /** Previous state of the right button, to catch the edge that starts its own press. */
    private boolean rightWasDown;

    /** How long after a click another one on the same spot counts as a double click. */
    private static final long DOUBLE_CLICK_MS = 600L;

    private long lastClickMs;

    private int lastClickX = Integer.MIN_VALUE;

    private int lastClickY = Integer.MIN_VALUE;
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
    /** Buttons, clicks and escape. Called once per tick, like the actions they stand for. */
    public void update(Minecraft mc, ControllerState s, ControllerSettings cfg) {
        GuiScreen current = mc.currentScreen;
        if (current == null) {
            reset();
            return;
        }
        if (current != screen) {
            enter(mc, current);
        }
        if (cfg.focusNavigation) {
            buildTargets(current);
            updateFocus(current, s);
            // Before the focus sync, so a focus that did not move leaves the drag where it is: the
            // sync only places the pointer when the focus itself moved.
            dragWithPad(mc, current, s, cfg);
            syncCursorToFocus(mc, current);
        }
        handleClick(current, s);
        handleEscape(current, s);
        if (!cfg.focusNavigation) {
            // The d-pad scrolls the creative list directly in pointer mode. In focus mode the same
            // scroll happens at the edge of the list instead, driven by where the focus went.
            handleScroll(current, s);
        }
        // Last, so a pad drag this tick has already had its say and the stick can still overrule it.
        trackPointerSource(s, cfg);
        applyPointerHidden(cfg.hidePointer && !pointerWanted);
    }

    /**
     * Collects everything on this screen the focus can land on.
     *
     * <p>
     * Rebuilt every tick rather than cached: the creative item list rebuilds its slots as the view
     * scrolls, the item the player is holding changes what the slots contain, and a screen can add
     * or remove buttons while it is open. A stale list is a focus that lands on something invisible.
     */
    private void buildTargets(GuiScreen gui) {
        targets.clear();
        List<GuiButton> buttons = ControllerGtnhGuiBridge.buttons(gui);
        if (buttons != null) {
            for (int i = 0; i < buttons.size(); i++) {
                GuiButton button = buttons.get(i);
                if (button != null && button.visible && button.enabled) {
                    targets.add(
                        new GuiFocus.Target(button.xPosition, button.yPosition, button.width, button.height, button));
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
                if (entry instanceof Slot) {
                    Slot slot = (Slot) entry;
                    targets.add(
                        new GuiFocus.Target(left + slot.xDisplayPosition, top + slot.yDisplayPosition, 16f, 16f, slot));
                }
            }
        }
        // Scrolling lists are the third kind of thing a pad has to reach, and the easiest to forget:
        // a world in the world list is not a button and not a slot, so without this the only reachable
        // controls on that screen are the buttons underneath it -- and there is no way into a world.
        List<GuiSlot> lists = ControllerGtnhGuiBridge.slotLists(gui);
        for (int l = 0; l < lists.size(); l++) {
            GuiSlot list = lists.get(l);
            int count = ControllerGtnhGuiBridge.entryCount(list);
            for (int i = 0; i < count; i++) {
                int centreY = ControllerGtnhGuiBridge.entryCentreY(list, i);
                if (centreY < list.top || centreY > list.bottom) {
                    continue; // scrolled out of view: there is nothing on screen to point at
                }
                listEntryButtons.clear();
                if (ControllerGtnhGuiBridge.addEntryButtons(list, i, listEntryButtons)) {
                    for (int b = 0; b < listEntryButtons.size(); b++) {
                        GuiButton button = listEntryButtons.get(b);
                        // Keep the list as owner: these private entry buttons are clicked through the
                        // GuiListExtended dispatch path, not through GuiScreen.buttonList.
                        targets.add(
                            new GuiFocus.Target(button.xPosition, button.yPosition, button.width, button.height, list));
                    }
                    continue;
                }
                if (ControllerGtnhGuiBridge.entryButtonsBroken() && !reportedEntryButtonsUnavailable) {
                    reportedEntryButtonsUnavailable = true;
                    com.controllergtnh.proxy.CommonProxy.log
                        .warn("List-entry controls could not be read; controller focus will use whole rows instead.");
                }
                int targetLeft = ControllerGtnhGuiBridge.entryTargetLeft(list, i);
                int targetWidth = ControllerGtnhGuiBridge.entryTargetWidth(list, i);
                int targetHeight = ControllerGtnhGuiBridge.entryTargetHeight(list, i);
                float entryTop = centreY - list.slotHeight / 2f;
                targets.add(new GuiFocus.Target(targetLeft, entryTop, targetWidth, targetHeight, list));
            }
        }
        if (ControllerGtnhGuiBridge.forgeListsReadable()) {
            // Forge's own lists (the mod list, the in-game mod options) are GuiScrollingList, and that is
            // not a GuiSlot: without this their entries are not targets at all, and a screen whose
            // buttons only appear once something is selected -- the Config button on the mod list --
            // cannot be reached no matter where the focus goes.
            List<GuiScrollingList> scrolling = ControllerGtnhGuiBridge.scrollingLists(gui);
            for (int l = 0; l < scrolling.size(); l++) {
                GuiScrollingList list = scrolling.get(l);
                int count = ControllerGtnhGuiBridge.forgeEntryCount(list);
                int left = ControllerGtnhGuiBridge.forgeLeft(list);
                int height = ControllerGtnhGuiBridge.forgeSlotHeight(list);
                int right = left;
                for (int i = 0; i < count; i++) {
                    int entryTop = ControllerGtnhGuiBridge.forgeEntryTop(list, i);
                    if (entryTop < 0) {
                        continue; // scrolled out of view: there is nothing on screen to point at
                    }
                    if (right <= left) {
                        // Once is enough: every entry spans the same columns.
                        right = ControllerGtnhGuiBridge.forgeEntryRight(list, entryTop + height / 2, left);
                    }
                    targets.add(new GuiFocus.Target(left, entryTop, right - left, height, list));
                }
            }
        }
    }

    private void updateFocus(GuiScreen gui, ControllerState s) {
        if (targets.isEmpty()) {
            focusPlaced = false;
            return;
        }
        if (!focusPlaced) {
            // First tick on this screen, and the focus does not move on this tick: a screen that has
            // just opened should not also take a step.
            //
            // A menu opens on its topmost control, which is where the eye already is -- Back to Game
            // on the pause menu, Singleplayer on the title screen. "Nearest the middle" was the rule
            // before, and it put the pause menu's focus on Open to LAN, because the exact centre of
            // that screen is empty space and Open to LAN is the closest row to it.
            //
            // Containers have no top to read from -- a chest's slots are a grid, not a list -- so they
            // keep the old rule and start in the middle.
            GuiFocus.Target start = gui instanceof GuiContainer
                ? GuiFocus.nearest(targets, gui.width / 2f, gui.height / 2f)
                : GuiFocus.topmost(targets);
            if (start != null) {
                adopt(start);
            }
            return;
        }
        // The target list is rebuilt every tick and its entries are new objects each time, so the
        // focus cannot be held as a reference to one of them. It is held as a rectangle and re-anchored
        // to whatever is nearest: normally itself, and after a list scrolls, whatever it scrolled to.
        GuiFocus.Target at = GuiFocus.nearest(targets, focusX, focusY);
        if (at == null) {
            focusPlaced = false;
            return;
        }
        adopt(at);
        // The d-pad's left and right take priority over the stick, and wrap around the row.
        if ((s.buttons & TritonProtocol.BTN_DPAD_LEFT) != 0) {
            repeat(GuiFocus.LEFT, true);
        } else if ((s.buttons & TritonProtocol.BTN_DPAD_RIGHT) != 0) {
            repeat(GuiFocus.RIGHT, true);
        } else {
            repeat(stickDirection(s), false);
        }
    }

    /**
     * Which way either stick is pointing, as one of four directions, or -1 for "not enough".
     *
     * <p>
     * Both sticks drive the focus. The right one is already under the thumb that moves the free
     * cursor, and in a screen the left one has nothing else to do -- it walks the player only when
     * there is no screen up. Whichever is deflected further wins, so a stick resting off centre
     * cannot drag the other one's direction towards itself.
     */
    private int stickDirection(ControllerState s) {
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

    private void repeat(int direction, boolean wrap) {
        if (direction < 0) {
            lastFocusDirection = -1;
            focusRepeatCountdown = 0;
            forgetSliderHold();
            return;
        }
        if (direction != lastFocusDirection) {
            lastFocusDirection = direction;
            focusRepeatCountdown = FOCUS_REPEAT_DELAY;
            moveFocus(direction, wrap);
            return;
        }
        if (--focusRepeatCountdown <= 0) {
            focusRepeatCountdown = FOCUS_REPEAT_RATE;
            moveFocus(direction, wrap);
        }
    }

    /**
     * How many of the slider's own units one press moves.
     *
     * <p>
     * A single press must move the smallest step the slider has, or a long range takes a hundred
     * presses to cross; a held direction has to leave that step behind, so the step grows with the
     * number of presses already spent on the same direction.
     */
    private static int sliderUnits(int presses) {
        return Math.min(1 + presses / SLIDER_RAMP_PRESSES, SLIDER_RAMP_MAX_UNITS);
    }

    /** Letting go, or moving off the slider, starts the next hold from the minimum step again. */
    private void forgetSliderHold() {
        sliderAdjustDirection = -1;
        sliderAdjustOwner = null;
        sliderAdjustPresses = 0;
    }

    private void moveFocus(int direction, boolean wrap) {
        // This precedes row wrapping so d-pad left/right adjusts the value just like either stick.
        if (direction == GuiFocus.LEFT || direction == GuiFocus.RIGHT) {
            int units = sliderUnits(
                sliderAdjustDirection == direction && sliderAdjustOwner == focusOwner ? sliderAdjustPresses : 0);
            if (ControllerGtnhGuiBridge.adjustSlider(
                Minecraft.getMinecraft(),
                focusOwner,
                (int) focusX,
                (int) focusY,
                direction == GuiFocus.RIGHT ? units : -units)) {
                sliderAdjustDirection = direction;
                sliderAdjustOwner = focusOwner;
                sliderAdjustPresses++;
                return;
            }
            forgetSliderHold();
        }
        // A control below a list must not win merely because the next list row has not been made into
        // a target yet. Only consume the direction when the list itself confirms that adjacent row.
        if (!wrap && screen != null && scrollFocusedList(direction)) {
            return;
        }
        GuiFocus.Target next = wrap ? GuiFocus.alongRow(targets, focusX, focusY, direction)
            : GuiFocus.next(targets, focusX, focusY, focusWidth, direction);
        if (next != null) {
            adopt(next);
            return;
        }
        if (wrap || screen == null) {
            return;
        }
        // Nothing that way. In the creative list that can simply mean "not on screen yet": the
        // container only creates slots for the rows currently visible, so running out downwards is
        // how the focus asks the view to move on.
        if (direction == GuiFocus.UP) {
            ControllerGtnhCreativeScroll.scroll(screen, -1);
        } else if (direction == GuiFocus.DOWN) {
            ControllerGtnhCreativeScroll.scroll(screen, 1);
        }
    }

    /**
     * Scrolls only when the focused list has an adjacent logical row outside its viewport.
     *
     * <p>
     * Rebuilding immediately matters because list targets carry screen geometry, not row identity.
     * Selection then starts at the current row's post-scroll position, so the ordinary focus rule
     * chooses the newly revealed adjacent row rather than a button beyond the list.
     */
    private boolean scrollFocusedList(int direction) {
        if (direction != GuiFocus.UP && direction != GuiFocus.DOWN) {
            return false;
        }
        int step = direction == GuiFocus.DOWN ? 1 : -1;
        if (focusOwner instanceof GuiSlot) {
            GuiSlot list = (GuiSlot) focusOwner;
            int current = list.func_148124_c((int) focusX, (int) focusY);
            int adjacent = current + step;
            if (current < 0 || adjacent < 0 || adjacent >= ControllerGtnhGuiBridge.entryCount(list)) {
                return false;
            }
            int adjacentY = ControllerGtnhGuiBridge.entryCentreY(list, adjacent);
            boolean outside = direction == GuiFocus.DOWN ? adjacentY > list.bottom : adjacentY < list.top;
            if (!outside) {
                return false;
            }
            int wasScrolled = list.getAmountScrolled();
            list.scrollBy(step * list.slotHeight);
            if (list.getAmountScrolled() == wasScrolled) {
                // Already at the end of the content: the press belongs to the ordinary rules, or it
                // would be a direction that visibly does nothing at all.
                return false;
            }
            buildTargets(screen);
            selectAfterListScroll(ControllerGtnhGuiBridge.entryCentreY(list, current), direction);
            return true;
        }
        if (focusOwner instanceof GuiScrollingList && ControllerGtnhGuiBridge.forgeListsReadable()) {
            GuiScrollingList list = (GuiScrollingList) focusOwner;
            int current = list.func_27256_c((int) focusX, (int) focusY);
            int adjacent = current + step;
            if (current < 0 || adjacent < 0 || adjacent >= ControllerGtnhGuiBridge.forgeEntryCount(list)) {
                return false;
            }
            if (ControllerGtnhGuiBridge.forgeEntryTop(list, adjacent) >= 0
                || !ControllerGtnhGuiBridge.forgeScrollByRow(list, step)) {
                return false;
            }
            buildTargets(screen);
            // Where the focused entry has just moved to, so the ordinary rules pick up the entry that
            // scrolled into view rather than one beyond the list.
            selectAfterListScroll(ControllerGtnhGuiBridge.forgeEntryCentreY(list, current), direction);
            return true;
        }
        return false;
    }

    private void selectAfterListScroll(float currentY, int direction) {
        GuiFocus.Target next = GuiFocus.next(targets, focusX, currentY, focusWidth, direction);
        if (next != null) {
            adopt(next);
        }
    }

    /** Makes a target the focus, remembering only where it is. */
    private void adopt(GuiFocus.Target target) {
        focusOwner = target.owner;
        focusIsSlot = target.owner instanceof Slot;
        focusX = target.centreX();
        focusY = target.centreY();
        focusWidth = target.width;
        focusHeight = target.height;
        focusPlaced = true;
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
    private void syncCursorToFocus(Minecraft mc, GuiScreen gui) {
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
        if (pushPointerToWindow(mc, gui)) {
            pushedFocusX = focusX;
            pushedFocusY = focusY;
            pushedFocusValid = true;
        }
    }

    /**
     * The pointer, called once per rendered frame.
     *
     * <p>
     * Splitting this out is the point: a pointer that moves twenty times a second while the mouse
     * glides at sixty reads as broken, even though the controller reports at 250 Hz. Buttons stay
     * on the tick, because the scroll repeat timers below count ticks.
     */
    public void updatePointer(Minecraft mc, ControllerState s, ControllerSettings cfg, float dtSeconds) {
        if (cfg.focusNavigation) {
            return; // the pointer follows the focus, and update() has already placed it
        }
        GuiScreen current = mc.currentScreen;
        if (current == null) {
            padTracked = false;
            return;
        }
        if (current != screen) {
            enter(mc, current);
        }
        movePointer(mc, current, s, cfg, dtSeconds);
        // After the input, never before: the pull is an assist on top of the player's own motion,
        // and applying it first would make the cursor fight the hand.
        snapped = pullTowardsNearest(current, cfg, dtSeconds);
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
     * Draws a box around whatever the cursor is being pulled towards.
     *
     * <p>
     * A highlight on the target rather than a ring around the pointer, because the OS pointer cannot
     * be hidden: a ring around it reads as two cursors stacked on each other, while a box around the
     * button says the same thing in the game's own vocabulary -- it is how Minecraft already marks
     * what the mouse is over.
     *
     * <p>
     * Called from the post-draw event, so it lands on top of the screen rather than under it. This is
     * raw GL, because GlStateManager does not exist before 1.8, and raw GL means every piece of state
     * has to be restored by hand: a highlight that left texture mapping off would corrupt every
     * screen drawn after it, which is a far worse bug than a missing box.
     */
    public void drawHighlight(GuiScreen drawnScreen) {
        if (drawnScreen == null || drawnScreen != screen) {
            return;
        }
        if (focusPlaced) {
            if (focusIsSlot) {
                // Slots get detached inset crop marks; everything else keeps the box.
                drawBrackets(focusX - focusWidth / 2f, focusY - focusHeight / 2f, focusWidth, focusHeight);
            } else {
                // Drawn a little outside the target and thicker than a hairline: a one-pixel box around a
                // button competes with the button's own border instead of standing out from it.
                float pad = 1.5f;
                drawBox(
                    focusX - focusWidth / 2f - pad,
                    focusY - focusHeight / 2f - pad,
                    focusWidth + pad * 2f,
                    focusHeight + pad * 2f);
            }
            return;
        }
        if (!snapped || !cursor.isPlaced()) {
            return;
        }
        drawBox(snapLeft, snapTop, snapWidth, snapHeight);
    }

    /**
     * Draws the focus box used for buttons: a solid edge, a dark halo just outside it, and nothing
     * inside.
     *
     * <p>
     * Deliberately hollow. An earlier version tinted the whole rectangle the way the hotbar tints the
     * selected slot, but over a button that already has its own backdrop the tint only muddied the
     * label underneath -- and a player is reading the edge, not the fill.
     *
     * <p>
     * The edge is four quads rather than a thick line. {@code glLineWidth} is clamped to one pixel by
     * enough drivers that it is not something to build the one piece of UI that has to be visible out
     * of.
     */
    private void drawBox(float left, float top, float width, float height) {
        float pad = 1f;
        float x = left - pad;
        float y = top - pad;
        float w = width + pad * 2f;
        float h = height + pad * 2f;
        float e = FOCUS_EDGE;

        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        // GuiContainer tooltips leave standard item lighting enabled. Without this, OpenGL lights
        // these screen-space quads at the light model's 0.4 ambient level (#666666 for white).
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_FOG);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawingQuads();
        // A dark halo just outside the edge: a white box on its own disappears against the light grey
        // of a stone button, and the halo gives the edge something to sit on.
        float s = FOCUS_SHADOW_SIZE;
        rect(tessellator, x - s, y - s, w + s * 2f, s, FOCUS_SHADOW);
        rect(tessellator, x - s, y + h, w + s * 2f, s, FOCUS_SHADOW);
        rect(tessellator, x - s, y, s, h, FOCUS_SHADOW);
        rect(tessellator, x + w, y, s, h, FOCUS_SHADOW);
        rect(tessellator, x, y, w, e, FOCUS_EDGE_COLOUR);
        rect(tessellator, x, y + h - e, w, e, FOCUS_EDGE_COLOUR);
        rect(tessellator, x, y + e, e, h - e * 2f, FOCUS_EDGE_COLOUR);
        rect(tessellator, x + w - e, y + e, e, h - e * 2f, FOCUS_EDGE_COLOUR);
        tessellator.draw();
        GL11.glPopAttrib();
    }

    /** Draws detached inset crop marks with a subtle one-pixel down-right shadow. */
    private void drawBrackets(float x, float y, float w, float h) {
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        // A hovered slot can leave standard item lighting enabled after drawing its tooltip. Lighting
        // and fog must stay off or their colour modulation turns opaque white into grey again.
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_FOG);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawingQuads();
        focusMarks(tessellator, x, y, w, h, 1f, 1f, FOCUS_BRACKET_SHADOW);
        focusMarks(tessellator, x, y, w, h, 0f, 0f, FOCUS_BRACKET_COLOUR);
        tessellator.draw();
        GL11.glPopAttrib();
    }

    /** Queues the eight detached inset crop marks into an open tessellator. */
    private static void focusMarks(Tessellator tessellator, float x, float y, float w, float h, float dx, float dy,
        int colour) {
        float i = FOCUS_MARK_INSET;
        float g = FOCUS_MARK_GAP;
        float a = FOCUS_MARK_LENGTH;
        float e = FOCUS_MARK_THICKNESS;
        rect(tessellator, x + i + g + dx, y + i + dy, a, e, colour);
        rect(tessellator, x + i + dx, y + i + g + dy, e, a, colour);
        rect(tessellator, x + w - i - g - a + dx, y + i + dy, a, e, colour);
        rect(tessellator, x + w - i - e + dx, y + i + g + dy, e, a, colour);
        rect(tessellator, x + i + g + dx, y + h - i - e + dy, a, e, colour);
        rect(tessellator, x + i + dx, y + h - i - g - a + dy, e, a, colour);
        rect(tessellator, x + w - i - g - a + dx, y + h - i - e + dy, a, e, colour);
        rect(tessellator, x + w - i - e + dx, y + h - i - g - a + dy, e, a, colour);
    }

    /** Queues one flat rectangle into an open tessellator. */
    private static void rect(Tessellator tessellator, float x, float y, float width, float height, int argb) {
        tessellator.setColorRGBA_F(
            ((argb >> 16) & 0xFF) / 255f,
            ((argb >> 8) & 0xFF) / 255f,
            (argb & 0xFF) / 255f,
            ((argb >>> 24) & 0xFF) / 255f);
        tessellator.addVertex(x, y + height, 0.0);
        tessellator.addVertex(x + width, y + height, 0.0);
        tessellator.addVertex(x + width, y, 0.0);
        tessellator.addVertex(x, y, 0.0);
    }

    /**
     * Strength of that pull at the very centre of the ring, in GUI pixels per second. The stick
     * moves the cursor at seven hundred, so this is an assist rather than a takeover: a player
     * pushing anywhere can always outrun it.
     */
    private static final float SNAP_STRENGTH = 90f;
    /** Ticks a direction must be held before it starts repeating, and then between repeats. */
    private static final int FOCUS_REPEAT_DELAY = 9;

    private static final int FOCUS_REPEAT_RATE = 4;

    /** Stick travel that counts as "pointing that way" for the focus. */
    private static final float FOCUS_STICK_THRESHOLD = 0.55f;

    /** Colour of the focus box around a button: near opaque, since it is what carries at a glance. */
    private static final int FOCUS_EDGE_COLOUR = 0xE6FFFFFF;

    /** Opaque white used by the slot's detached inset crop marks. */
    private static final int FOCUS_BRACKET_COLOUR = 0xFFFFFFFF;

    /** Subtle black drop shadow shifted one pixel down and right from the slot marks. */
    private static final int FOCUS_BRACKET_SHADOW = 0x40000000;

    /** Dark halo drawn outside the box, so its edge still reads on light screens. */
    private static final int FOCUS_SHADOW = 0x90000000;

    /** Thickness of that halo, in GUI pixels. */
    private static final float FOCUS_SHADOW_SIZE = 1f;

    /** Thickness of every focus mark, in GUI pixels. Drawn as quads, so it is honoured. */
    private static final float FOCUS_EDGE = 2f;

    /** Distance between each slot edge and its inset focus marks, in GUI pixels. */
    private static final float FOCUS_MARK_INSET = 1f;

    /** Empty corner pixel separating each horizontal and vertical mark. */
    private static final float FOCUS_MARK_GAP = 1f;

    /** Length of each detached slot mark, in GUI pixels. */
    private static final float FOCUS_MARK_LENGTH = 3f;

    /** Thickness of each detached slot mark, in GUI pixels. */
    private static final float FOCUS_MARK_THICKNESS = 1f;

    private boolean snapped;

    /** Everything the focus can land on in the current screen, rebuilt every tick. */
    private final List<GuiFocus.Target> targets = new ArrayList<GuiFocus.Target>();

    /** Reused while reflecting controls out of list entries; allocating this per row would be per-tick churn. */
    private final List<GuiButton> listEntryButtons = new ArrayList<GuiButton>();

    /** Reflection denial is permanent, but useful to report only once. */
    private boolean reportedEntryButtonsUnavailable;

    private boolean focusPlaced;

    private float focusX;

    private float focusY;

    private float focusWidth;

    private float focusHeight;

    /** What the focus is on, so a click can be routed to it rather than to a bare coordinate. */
    private Object focusOwner;

    /** Whether the focus is on a container slot, which is marked differently from a button. */
    private boolean focusIsSlot;

    private int focusRepeatCountdown;

    private int lastFocusDirection = -1;

    /** How many of a slider's own steps one press moves, and how long a direction has been held for. */
    private static final int SLIDER_RAMP_PRESSES = 2;
    private static final int SLIDER_RAMP_MAX_UNITS = 8;

    /** Which way the focus's slider was last nudged, for which slider, and for how many presses. */
    private int sliderAdjustDirection = -1;
    private Object sliderAdjustOwner;
    private int sliderAdjustPresses;

    /** The rectangle of whatever is currently pulling the cursor, for the highlight. */
    private float snapLeft;

    private float snapTop;

    private float snapWidth;

    private float snapHeight;

    /** Where the OS pointer was last placed by us, to recognise a real mouse by its absence. */
    private int lastPushedX = Integer.MIN_VALUE;

    private int lastPushedY = Integer.MIN_VALUE;

    /** Where the focus was when the pointer was last put on it, so it is only chased when it moves. */
    private float pushedFocusX;

    private float pushedFocusY;

    private boolean pushedFocusValid;

    private void enter(Minecraft mc, GuiScreen current) {
        screen = current;
        cursor.centre(current.width, current.height);
        // Every screen opens with the arrow hidden, because the pad is what opened it. The pointer is
        // taken as though it were already ours: otherwise the gap between where it sits and where this
        // mod last put it reads as a mouse move and shows the arrow again on the first tick.
        pointerWanted = false;
        handMoveTicks = 0;
        padClaimTicks = 0;
        if (Mouse.isCreated()) {
            lastPushedX = Mouse.getX();
            lastPushedY = Mouse.getY();
        }
        pushPointerToWindow(mc, current);
        clearHighlightState();
        lastFocusDirection = -1;
        focusRepeatCountdown = 0;
    }

    private void clearHighlightState() {
        focusPlaced = false;
        focusOwner = null;
        focusIsSlot = false;
        focusX = 0f;
        focusY = 0f;
        focusWidth = 0f;
        focusHeight = 0f;
        snapped = false;
        snapLeft = 0f;
        snapTop = 0f;
        snapWidth = 0f;
        snapHeight = 0f;
        targets.clear();
        pushedFocusValid = false;
    }

    /** Forget the gesture and any held button, e.g. when the GUI closes or the pad disconnects. */
    public void reset() {
        screen = null;
        padTracked = false;
        clickWasDown = false;
        rightWasDown = false;
        escapeWasDown = false;
        heldButton = -1;
        clearHighlightState();
        cursor.forget();
        applyPointerHidden(false);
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
            pushPointerToWindow(mc, gui);
            pointerWanted = false;
            return;
        }
        adoptRealPointer(mc, gui);
    }

    /**
     * Whether the y handed to {@link Mouse#setCursorPosition} counts from the top of the window.
     *
     * <p>
     * LWJGL2 documents the argument as "OpenGL coordinates relative to the window origin", i.e. from
     * the bottom, which is the space {@link GuiCursor#toWindowY} works in. lwjgl3ify passes it
     * straight to
     * {@code SDL_WarpMouseInWindow}, which counts from the top, and its own read path converts the
     * other way -- so on that backend every placement lands mirrored, putting the focus highlight and
     * the carried stack on the opposite half of the screen from the slot the player is on. Detected
     * rather than configured, because one jar has to be right on both backends.
     */
    private static final boolean CURSOR_Y_FROM_TOP = lwjgl3ifyBackend();

    private static boolean lwjgl3ifyBackend() {
        try {
            Class.forName("org.lwjglx.input.Mouse");
            return true;
        } catch (ClassNotFoundException plainLwjgl2) {
            return false;
        }
    }

    /** Side of the transparent cursor bound while the arrow is hidden. Larger than anything clicked. */
    private static final int BLANK_CURSOR_SIZE = 32;

    /** Built once and kept: it is bound and unbound as screens come and go. */
    private static Cursor blankCursor;

    /** Sticky, because a platform that refuses will refuse every time and a log line each tick helps nobody. */
    private static boolean pointerHideUnavailable;

    /** Whether the transparent cursor is the one currently bound. */
    private boolean pointerHidden;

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

    /** Ticks left of "the player just used the trackpad", so the arrow lingers after a drag ends. */
    private int padClaimTicks;

    private static final int PAD_CLAIM_HOLD = 15;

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
    private void trackPointerSource(ControllerState s, ControllerSettings cfg) {
        if (padClaimTicks > 0) {
            padClaimTicks--;
        }
        handMoveTicks = pointerMovedByHand() ? handMoveTicks + 1 : 0;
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
     * True when the OS pointer sits somewhere this mod did not put it, i.e. the player moved it with a
     * mouse or a laptop touchpad. Neither reports what it is, so the position is the only evidence.
     */
    private boolean pointerMovedByHand() {
        return Mouse.isCreated() && !Mouse.isGrabbed() && (Mouse.getX() != lastPushedX || Mouse.getY() != lastPushedY);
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
        return stickDirection(s) != -1;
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
    private boolean dragWithPad(Minecraft mc, GuiScreen gui, ControllerState s, ControllerSettings cfg) {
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
        pushPointerToWindow(mc, gui);
        return true;
    }

    /**
     * Hide the arrow without capturing the pointer.
     *
     * <p>
     * Capturing is the obvious way to do this and the wrong one: a captured pointer cannot be placed,
     * and 1.7.10 draws the slot highlight, the tooltip and any stack carried on the cursor from
     * {@code Mouse.getX()}/{@code getY()} alone, so hiding the arrow that way left the game believing
     * the pointer was wherever the physical mouse had last been. A transparent native cursor hides
     * the arrow and leaves the pointer free to be placed, which is the only arrangement where both
     * work at once.
     *
     * <p>
     * Never on this mod's own config screen. That screen is how a player turns this option off, and an
     * invisible arrow over it would be a player with a pad that has stopped working and no way back.
     */
    private void applyPointerHidden(boolean wanted) {
        if (wanted == pointerHidden || pointerHideUnavailable) {
            return;
        }
        if (!Mouse.isCreated()) {
            return; // Too early to know what the platform supports; the next tick will decide.
        }
        try {
            Mouse.setNativeCursor(wanted ? blankCursor() : null);
            pointerHidden = wanted;
        } catch (LWJGLException | RuntimeException refused) {
            pointerHideUnavailable = true;
            com.controllergtnh.proxy.CommonProxy.log
                .warn("This platform will not take a transparent cursor, so the arrow stays visible: " + refused);
        }
    }

    /**
     * A fully transparent cursor, which is what hides the arrow without touching the pointer.
     *
     * <p>
     * The image is all zeros rather than a chosen colour: zero is transparent in every channel order,
     * so the same buffer is correct whether the backend reads ARGB or BGRA. The size is clamped to
     * whatever the platform reports, because one of them puts a floor under it.
     */
    private static Cursor blankCursor() throws LWJGLException {
        if (blankCursor == null) {
            int size = BLANK_CURSOR_SIZE;
            try {
                size = Math.max(Cursor.getMinCursorSize(), Math.min(size, Cursor.getMaxCursorSize()));
            } catch (RuntimeException noCapabilityQuery) {
                // Nothing to clamp against, and 32 is inside every range LWJGL2 ships a backend for.
            }
            IntBuffer pixels = ByteBuffer.allocateDirect(size * size * 4)
                .order(ByteOrder.nativeOrder())
                .asIntBuffer();
            blankCursor = new Cursor(size, size, 0, 0, 1, pixels, null);
        }
        return blankCursor;
    }

    /** Put the default arrow back, e.g. when the mod is switched off with a screen still open. */
    public void releasePointerCursor() {
        applyPointerHidden(false);
    }

    /** Reported once a session: which backend this is decides whether a mirrored pointer is expected. */
    private boolean loggedPointerConvention;

    /**
     * Put the OS pointer where our cursor is, so what is drawn is what will be clicked.
     *
     * <p>
     * This is not a nicety. 1.7.10 takes the screen's pointer position from {@code Mouse.getX()} and
     * {@code getY()} and from nothing else -- {@code EntityRenderer} turns the pair into the
     * coordinates it hands to {@code GuiScreen.drawScreen} -- so the slot highlight, the tooltip and
     * any stack carried on the cursor are all drawn here rather than at the focus. Nothing may hold
     * the pointer captured while a screen is open, because a captured pointer cannot be placed:
     * lwjgl3ify's {@code setCursorPosition} returns early while grabbed, without throwing, and the two
     * then disagree in silence. That is exactly how a focus highlight came to sit one slot away from
     * the slot the player was actually on, and how a stack picked up with A ended up dropped when the
     * screen closed.
     *
     * <p>
     * Never while another application has focus: the player is using the mouse over there, and
     * dragging a cursor they are not looking at is at best pointless and at worst a mouse they
     * cannot use anywhere on the desktop.
     *
     * @return whether the pointer was actually moved
     */
    private boolean pushPointerToWindow(Minecraft mc, GuiScreen gui) {
        if (!Mouse.isCreated() || gui.width <= 0 || gui.height <= 0 || !Display.isActive()) {
            return false;
        }
        if (Mouse.isGrabbed()) {
            // Hand the capture back first, or the call below does nothing at all. Minecraft releases
            // the pointer for itself when a screen opens; this covers whatever takes it back.
            Mouse.setGrabbed(false);
        }
        int windowX = GuiCursor.toWindowX(cursor.x(), gui.width, mc.displayWidth);
        int windowY = GuiCursor.toWindowY(cursor.y(), gui.height, mc.displayHeight);
        if (!loggedPointerConvention) {
            loggedPointerConvention = true;
            com.controllergtnh.proxy.CommonProxy.log
                .info("Pointer placement: y counted from the top = " + CURSOR_Y_FROM_TOP);
        }
        try {
            // The mirror is exact on purpose: it undoes the backend's own flip on the way out, so the
            // position the game reads back is the one asked for and the highlight lands on the focus.
            Mouse.setCursorPosition(windowX, CURSOR_Y_FROM_TOP ? mc.displayHeight - windowY : windowY);
        } catch (RuntimeException refused) {
            // Some platforms refuse to place a cursor. The pointer still works, it just is not moved
            // for the player, and that is not worth a log line every tick.
            return false;
        }
        // Remember where the OS pointer was put, so adoptRealPointer can tell our own cursor apart
        // from a real mouse the player moved. Recorded in this class's own space, because that is the
        // space Mouse.getX()/getY() report once the backend has converted them back.
        lastPushedX = windowX;
        lastPushedY = windowY;
        return true;
    }

    /** Someone may be using the mouse: follow it instead of clicking where we last left off. */
    private void adoptRealPointer(Minecraft mc, GuiScreen gui) {
        if (!Mouse.isCreated() || Mouse.isGrabbed() || gui.width <= 0 || gui.height <= 0) {
            return;
        }
        int windowX = Mouse.getX();
        int windowY = Mouse.getY();
        // Only a pointer that is somewhere we did not put it counts as the player reaching for the
        // mouse. Without this test the pointer snapped back to the middle of the screen every time
        // the stick or the pad was released: this method runs exactly when there is no controller
        // motion, and a pad-only player never moves the OS pointer, so it was still sitting wherever
        // the game left it when the mouse was last grabbed -- the centre of the window.
        if (windowX == lastPushedX && windowY == lastPushedY) {
            return;
        }
        cursor.set(
            GuiCursor.fromWindowX(windowX, gui.width, mc.displayWidth),
            GuiCursor.fromWindowY(windowY, gui.height, mc.displayHeight),
            gui.width,
            gui.height);
        lastPushedX = windowX;
        lastPushedY = windowY;
    }

    private void handleClick(GuiScreen gui, ControllerState s) {
        long now = Minecraft.getSystemTime();
        boolean left = leftButtonDown(s);
        boolean right = (s.buttons & TritonProtocol.BTN_X) != 0;

        // Shift-click is decided inside the container from Keyboard.isKeyDown, not from a key binding,
        // so the only way to make one is to be holding shift as the click goes in. Held for the length
        // of this call and dropped straight after: the backend refills its key state from the native
        // side every frame, and leaving it set is how a key ends up stuck down.
        ShiftKey.set(s.triggerLeft > GUI_TRIGGER_PRESS);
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
                if (!pressListRow(now)) {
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
            ShiftKey.set(false);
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
     * The input backend's own key state, which is what a shift-click is really decided from.
     *
     * <p>
     * {@code GuiContainer} tests {@code Keyboard.isKeyDown(42)} directly rather than a key binding, so no
     * binding can reach it and the state itself has to be written. That state is a byte array inside the
     * backend: private on LWJGL2, public on lwjgl3ify, and indexed differently on each -- by LWJGL key
     * code on one and by SDL scancode on the other. The field is therefore found by name, which is safe
     * because these are library classes that MCP never renames, and the index is found by setting one
     * byte at a time and asking the backend whether {@code isKeyDown(42)} flipped. Neither lookup needs
     * either backend's classes, which matters because this mod compiles against LWJGL2 alone.
     *
     * <p>
     * All of it fails soft. If the array cannot be found, the warning below says so once and shift does
     * nothing -- rather than the mod refusing to start, or a key getting stuck down.
     */
    private static final class ShiftKey {

        /** Private on LWJGL2, public on lwjgl3ify; whichever exists is the one in use. */
        private static final String[] FIELD_NAMES = { "keyDownBuffer", "sdlKeyPressedArray" };

        private static Field arrayField;
        private static int index = -1;
        private static boolean resolved;
        private static boolean unavailable;

        private ShiftKey() {}

        static void set(boolean down) {
            if (!resolved) {
                if (!Keyboard.isCreated()) {
                    return; // too early to look; the next click will have what it needs
                }
                resolve();
            }
            if (unavailable) {
                return;
            }
            try {
                ((ByteBuffer) arrayField.get(null)).put(index, (byte) (down ? 1 : 0));
            } catch (Throwable failed) {
                unavailable = true;
                com.controllergtnh.proxy.CommonProxy.log
                    .warn("Shift-click will not work: the key state could not be written (" + failed + ")");
            }
        }

        private static void resolve() {
            resolved = true;
            for (String name : FIELD_NAMES) {
                try {
                    Field candidate = Keyboard.class.getDeclaredField(name);
                    candidate.setAccessible(true);
                    ByteBuffer keys = (ByteBuffer) candidate.get(null);
                    if (keys == null) {
                        continue;
                    }
                    int found = findIndex(keys);
                    if (found >= 0) {
                        arrayField = candidate;
                        index = found;
                        return;
                    }
                } catch (Throwable notThisBackend) {
                    // The other backend's name, or a backend that refuses access. Try the next one.
                }
            }
            unavailable = true;
            com.controllergtnh.proxy.CommonProxy.log
                .warn("Shift-click will not work: this input backend keeps its key state somewhere else.");
        }

        /** The byte that makes {@code isKeyDown(42)} true, set one at a time and put straight back. */
        private static int findIndex(ByteBuffer keys) {
            for (int i = 0; i < keys.limit(); i++) {
                byte was = keys.get(i);
                keys.put(i, (byte) 1);
                boolean now = Keyboard.isKeyDown(SHIFT_KEY_CODE);
                keys.put(i, was);
                if (now) {
                    return i;
                }
            }
            return -1;
        }
    }

    /**
     * Presses a row of whatever scrolling list has the focus, and reports whether it did.
     *
     * <p>
     * Rows listen to their own mouse handling rather than to the screen's, so the injected click never
     * reached them and they read as unselectable; the list is asked directly instead. A row consumes the
     * press either way, so the caller must not also send it a plain click.
     */
    private boolean pressListRow(long now) {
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
        // B is "back out of this screen". Menu is deliberately not handled here: one press would
        // otherwise be seen by both this and the world-side toggle, which is what made the pause
        // menu appear and vanish again on a single press. View is unassigned.
        boolean down = (s.buttons & TritonProtocol.BTN_B) != 0;
        if (down && !escapeWasDown) {
            ControllerGtnhGuiBridge.key(gui, CHAR_ESCAPE, Keyboard.KEY_ESCAPE);
        }
        escapeWasDown = down;
    }
}
