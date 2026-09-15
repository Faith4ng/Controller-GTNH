package com.controllergtnh.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ControllerGtnhGuiBridge;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiSlot;
import net.minecraft.client.gui.inventory.ControllerGtnhCreativeScroll;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.inventory.Slot;

import com.controllergtnh.api.ControllerState;
import com.controllergtnh.triton.TritonProtocol;

import cpw.mods.fml.client.GuiScrollingList;

final class GuiFocusController {

    /** Ticks a direction must be held before it starts repeating, and then between repeats. */
    private static final int FOCUS_REPEAT_DELAY = 9;
    private static final int FOCUS_REPEAT_RATE = 4;

    /** How many of a slider's own steps one press moves, and how long a direction has been held for. */
    private static final int SLIDER_RAMP_PRESSES = 2;
    private static final int SLIDER_RAMP_MAX_UNITS = 8;

    private final GuiTargetCollector collector;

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

    /** Which way the focus's slider was last nudged, for which slider, and for how many presses. */
    private int sliderAdjustDirection = -1;
    private Object sliderAdjustOwner;
    private int sliderAdjustPresses;

    GuiFocusController(GuiTargetCollector collector) {
        this.collector = collector;
    }

    void update(GuiScreen gui, ControllerState s) {
        if (collector.targets()
            .isEmpty()) {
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
                ? GuiFocus.nearest(collector.targets(), gui.width / 2f, gui.height / 2f)
                : GuiFocus.topmost(collector.targets());
            if (start != null) {
                adopt(start);
            }
            return;
        }
        // The target list is rebuilt every tick and its entries are new objects each time, so the
        // focus cannot be held as a reference to one of them. It is held as a rectangle and re-anchored
        // to whatever is nearest: normally itself, and after a list scrolls, whatever it scrolled to.
        GuiFocus.Target at = GuiFocus.nearest(collector.targets(), focusX, focusY);
        if (at == null) {
            focusPlaced = false;
            return;
        }
        adopt(at);
        // The d-pad's left and right take priority over the stick, and wrap around the row.
        if ((s.buttons & TritonProtocol.BTN_DPAD_LEFT) != 0) {
            repeat(gui, GuiFocus.LEFT, true);
        } else if ((s.buttons & TritonProtocol.BTN_DPAD_RIGHT) != 0) {
            repeat(gui, GuiFocus.RIGHT, true);
        } else {
            repeat(gui, GuiStickDirection.of(s), false);
        }
    }

    private void repeat(GuiScreen gui, int direction, boolean wrap) {
        if (direction < 0) {
            lastFocusDirection = -1;
            focusRepeatCountdown = 0;
            forgetSliderHold();
            return;
        }
        if (direction != lastFocusDirection) {
            lastFocusDirection = direction;
            focusRepeatCountdown = FOCUS_REPEAT_DELAY;
            moveFocus(gui, direction, wrap);
            return;
        }
        if (--focusRepeatCountdown <= 0) {
            focusRepeatCountdown = FOCUS_REPEAT_RATE;
            moveFocus(gui, direction, wrap);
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

    private void moveFocus(GuiScreen gui, int direction, boolean wrap) {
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
        if (!wrap && gui != null && scrollFocusedList(gui, direction)) {
            return;
        }
        GuiFocus.Target next = wrap ? GuiFocus.alongRow(collector.targets(), focusX, focusY, direction)
            : GuiFocus.next(collector.targets(), focusX, focusY, focusWidth, direction);
        if (next != null) {
            adopt(next);
            return;
        }
        if (wrap || gui == null) {
            return;
        }
        // Nothing that way. In the creative list that can simply mean "not on screen yet": the
        // container only creates slots for the rows currently visible, so running out downwards is
        // how the focus asks the view to move on.
        if (direction == GuiFocus.UP) {
            ControllerGtnhCreativeScroll.scroll(gui, -1);
        } else if (direction == GuiFocus.DOWN) {
            ControllerGtnhCreativeScroll.scroll(gui, 1);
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
    private boolean scrollFocusedList(GuiScreen gui, int direction) {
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
            collector.rebuild(gui);
            selectAfterListScroll(gui, ControllerGtnhGuiBridge.entryCentreY(list, current), direction);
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
            collector.rebuild(gui);
            // Where the focused entry has just moved to, so the ordinary rules pick up the entry that
            // scrolled into view rather than one beyond the list.
            selectAfterListScroll(gui, ControllerGtnhGuiBridge.forgeEntryCentreY(list, current), direction);
            return true;
        }
        return false;
    }

    private void selectAfterListScroll(GuiScreen gui, float currentY, int direction) {
        GuiFocus.Target next = GuiFocus.next(collector.targets(), focusX, currentY, focusWidth, direction);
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

    void clear() {
        focusPlaced = false;
        focusOwner = null;
        focusIsSlot = false;
        focusX = 0f;
        focusY = 0f;
        focusWidth = 0f;
        focusHeight = 0f;
    }

    void resetRepeat() {
        lastFocusDirection = -1;
        focusRepeatCountdown = 0;
    }

    boolean placed() {
        return focusPlaced;
    }

    float x() {
        return focusX;
    }

    float y() {
        return focusY;
    }

    float width() {
        return focusWidth;
    }

    float height() {
        return focusHeight;
    }

    Object owner() {
        return focusOwner;
    }

    boolean isSlot() {
        return focusIsSlot;
    }
}
