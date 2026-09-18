package com.controllergtnh.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ControllerGtnhGuiBridge;
import net.minecraft.client.gui.GuiScreen;

import com.controllergtnh.api.ControllerState;
import com.controllergtnh.client.focus.UiRole;
import com.controllergtnh.config.ControllerSettings;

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

    private final GuiTargetCollector collector = new GuiTargetCollector();
    private final GuiFocusController focus = new GuiFocusController(collector);
    private final GuiPointerController pointer = new GuiPointerController(collector);
    private final GuiClickDispatcher clicks = new GuiClickDispatcher();

    private GuiScreen screen;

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
            enter(mc, current, s);
        }
        if (cfg.focusNavigation) {
            collector.rebuild(current);
            focus.update(current, s);
            // Before the focus sync, so a focus that did not move leaves the drag where it is: the
            // sync only places the pointer when the focus itself moved.
            pointer.dragWithPad(mc, current, s, cfg);
            pointer.syncToFocus(mc, current, focus.placed(), focus.x(), focus.y());
        }
        clicks.handleClick(current, s, pointer.cursor(), focus.node());
        clicks.handleEscape(current, s);
        if (!cfg.focusNavigation) {
            // The d-pad scrolls the creative list directly in pointer mode. In focus mode the same
            // scroll happens at the edge of the list instead, driven by where the focus went.
            clicks.handleScroll(current, s);
        }
        // Last, so a pad drag this tick has already had its say and the stick can still overrule it.
        pointer.trackPointerSource(s, cfg);
        pointer.setArrowHidden(cfg.hidePointer && !pointer.pointerWanted());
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
        // A screen can open between two ticks: this runs on the render tick, and the tick that would
        // notice the change has not happened yet. Without this the first frame of a new screen would
        // be driven with the previous screen's gesture state and pointer placement.
        GuiScreen current = mc.currentScreen;
        if (current != null && current != screen) {
            enter(mc, current, s);
        }
        pointer.updatePointer(mc, s, cfg, dtSeconds);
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
        if (focus.placed()) {
            if (focus.role() == UiRole.SLOT) {
                GuiHighlightRenderer.drawSlotFocus(focus.x(), focus.y(), focus.width(), focus.height());
            } else {
                GuiHighlightRenderer.drawButtonFocus(focus.x(), focus.y(), focus.width(), focus.height());
            }
            return;
        }
        if (!pointer.snapped() || !pointer.cursor()
            .isPlaced()) {
            return;
        }
        GuiHighlightRenderer.drawSnap(pointer.snapLeft(), pointer.snapTop(), pointer.snapWidth(), pointer.snapHeight());
    }

    /** Put the default arrow back, e.g. when the mod is switched off with a screen still open. */
    public void releasePointerCursor() {
        pointer.setArrowHidden(false);
    }

    private void enter(Minecraft mc, GuiScreen current, ControllerState s) {
        screen = current;
        pointer.onScreenEnter(mc, current);
        // Re-seed the click edges before the frame that follows can act on them. X opens a container
        // from the world, so the button is normally still held on the tick the screen appears; a
        // tracker that read that as a fresh press would right-click the slot nearest the middle,
        // which is the half-stack pickup.
        clicks.onScreenEnter(s);
        clearHighlightState();
        focus.resetRepeat();
    }

    private void clearHighlightState() {
        focus.clear();
        pointer.clearSnap();
        collector.clear();
        pointer.clearPushedFocus();
    }

    /**
     * Keeps the gesture state in step with the pad without letting any of it act, for a screen that
     * drives the controller itself. Used instead of {@link #reset()} while such a screen is open.
     */
    public void trackOnly(ControllerState s) {
        clicks.trackOnly(s);
        pointer.onReset();
        clearHighlightState();
        pointer.forgetCursor();
        pointer.setArrowHidden(false);
    }

    /** Forget the gesture and any held button, e.g. when the GUI closes or the pad disconnects. */
    public void reset() {
        screen = null;
        pointer.onReset();
        clicks.clear();
        clearHighlightState();
        pointer.forgetCursor();
        pointer.setArrowHidden(false);
    }
}
