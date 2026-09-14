package com.controllergtnh.client;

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
            syncCursorToFocus(mc, current);
        }
        handleClick(current, s);
        handleEscape(current, s);
        if (!cfg.focusNavigation) {
            // The d-pad scrolls the creative list directly in pointer mode. In focus mode the same
            // scroll happens at the edge of the list instead, driven by where the focus went.
            handleScroll(current, s);
        }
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
                    int entryTop = ControllerGtnhGuiBridge.forgeEntryTop(list, i, left + 1);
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
            // First tick on this screen. Start near the middle, which is where the eye already is, and
            // do not move on this tick: a screen that has just opened should not also take a step.
            GuiFocus.Target start = GuiFocus.nearest(targets, gui.width / 2f, gui.height / 2f);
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

    private void moveFocus(int direction, boolean wrap) {
        GuiFocus.Target next = wrap ? GuiFocus.alongRow(targets, focusX, focusY, direction)
            : GuiFocus.next(targets, focusX, focusY, direction);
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
        escapeWasDown = false;
        heldButton = -1;
        clearHighlightState();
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
                    // No negation: GuiCursor.move *adds* dy to a screen coordinate, and the pad already
                    // reports screen-style Y (larger is further down), so a finger moving up
                    // yields the negative dy the cursor needs.
                    dy = padDy * GuiCursor.PIXELS_PER_SWEEP * (float) cfg.guiCursorSpeed;
                }
            }
        } else {
            padTracked = false;
            float stickX = s.stickRightX;
            float stickY = s.stickRightY; // screen-style Y, same as the pad path above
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

    /**
     * Put the OS pointer where our cursor is, so what is drawn is what will be clicked.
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
        int windowX = GuiCursor.toWindowX(cursor.x(), gui.width, mc.displayWidth);
        int windowY = GuiCursor.toWindowY(cursor.y(), gui.height, mc.displayHeight);
        try {
            Mouse.setCursorPosition(windowX, windowY);
            // Remember where the OS pointer was put, so adoptRealPointer can tell our own cursor
            // apart from a real mouse the player moved.
            lastPushedX = windowX;
            lastPushedY = windowY;
            return true;
        } catch (RuntimeException ignored) {
            // Some platforms refuse to place a cursor. The pointer still works, it just is not
            // moved for the player, and that is not worth a log line every tick.
            return false;
        }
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
        boolean down = (s.buttons & (TritonProtocol.BTN_A | TritonProtocol.BTN_CLICK_RIGHT_PAD)) != 0;
        long now = Minecraft.getSystemTime();
        if (down && !clickWasDown) {
            boolean sameSpot = Math.abs(cursor.x() - lastClickX) <= 3 && Math.abs(cursor.y() - lastClickY) <= 3;
            boolean quick = now - lastClickMs <= DOUBLE_CLICK_MS;
            if (focusOwner instanceof GuiSlot) {
                GuiSlot list = (GuiSlot) focusOwner;
                if (sameSpot && quick) {
                    // Same row, pressed twice: open it. The list loads a world only on a double click,
                    // and a player pointing at a row with a stick should not have to press twice in
                    // quick succession to get there.
                    ControllerGtnhGuiBridge.activateListEntry(list, cursor.x(), cursor.y(), true);
                    lastClickMs = 0L; // a third press starts a fresh pair instead of reloading
                    clickWasDown = down;
                    return;
                }
                // The first press selects. Without this nothing happened until the second press -- a
                // GuiSlot listens to its own mouse handling, not to the screen's, so the injected click
                // below never reached it and the rows read as unselectable.
                ControllerGtnhGuiBridge.activateListEntry(list, cursor.x(), cursor.y(), false);
                lastClickMs = now;
                lastClickX = cursor.x();
                lastClickY = cursor.y();
                clickWasDown = down;
                return;
            }
            if (focusOwner instanceof GuiScrollingList && ControllerGtnhGuiBridge.forgeListsReadable()) {
                GuiScrollingList list = (GuiScrollingList) focusOwner;
                if (sameSpot && quick) {
                    ControllerGtnhGuiBridge.forgeActivate(list, cursor.x(), cursor.y(), true);
                    lastClickMs = 0L; // a third press starts a fresh pair instead of reopening
                    clickWasDown = down;
                    return;
                }
                // The first press selects, so whatever the screen only shows for a selection is already
                // there by the time the second press looks for it.
                ControllerGtnhGuiBridge.forgeActivate(list, cursor.x(), cursor.y(), false);
                lastClickMs = now;
                lastClickX = cursor.x();
                lastClickY = cursor.y();
                clickWasDown = down;
                return;
            }
            lastClickMs = now;
            lastClickX = cursor.x();
            lastClickY = cursor.y();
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
