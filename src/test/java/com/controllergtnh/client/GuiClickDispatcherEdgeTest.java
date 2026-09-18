package com.controllergtnh.client;

import static org.junit.Assert.assertEquals;

import net.minecraft.client.gui.GuiScreen;

import org.junit.Test;

import com.controllergtnh.api.ControllerState;
import com.controllergtnh.triton.TritonProtocol;

/**
 * Locks the edge state that prevents a held controller button from acting on the next screen.
 * This covers the user-visible bug where holding B to leave the Layout screen also backed out of HUD.
 */
public class GuiClickDispatcherEdgeTest {

    private static final class RecordingScreen extends GuiScreen {

        int escapeCalls;
        char lastTypedChar;
        int lastKeyCode;
        int mousePresses;
        int lastMouseButton = -1;

        @Override
        protected void keyTyped(char typedChar, int keyCode) {
            escapeCalls++;
            lastTypedChar = typedChar;
            lastKeyCode = keyCode;
        }

        @Override
        protected void mouseClicked(int mouseX, int mouseY, int button) {
            mousePresses++;
            lastMouseButton = button;
        }
    }

    /** Left mouse button, as Minecraft numbers them; kept local so the assertion reads plainly. */
    private static final int BUTTON_RIGHT = 1;

    @Test
    public void trackingHeldBDoesNotSendEscapeToTheNextScreen() {
        GuiClickDispatcher dispatcher = new GuiClickDispatcher();
        RecordingScreen screen = new RecordingScreen();
        ControllerState pressed = buttons(TritonProtocol.BTN_B);

        dispatcher.trackOnly(pressed);
        dispatcher.handleEscape(screen, pressed);

        assertEquals("a held B must not be treated as a fresh escape press", 0, screen.escapeCalls);
    }

    @Test
    public void releasingThenPressingBAgainSendsExactlyOneEscape() {
        GuiClickDispatcher dispatcher = new GuiClickDispatcher();
        RecordingScreen screen = new RecordingScreen();
        ControllerState pressed = buttons(TritonProtocol.BTN_B);

        dispatcher.trackOnly(pressed);
        dispatcher.handleEscape(screen, pressed);
        dispatcher.trackOnly(ControllerState.EMPTY);
        dispatcher.handleEscape(screen, ControllerState.EMPTY);
        dispatcher.handleEscape(screen, pressed);
        dispatcher.handleEscape(screen, pressed);

        assertEquals("a new B press after release must send one escape", 1, screen.escapeCalls);
        assertEquals('\u001b', screen.lastTypedChar);
        assertEquals(org.lwjgl.input.Keyboard.KEY_ESCAPE, screen.lastKeyCode);
    }

    @Test
    public void trackingHeldClickButtonsDoesNotStartApress() {
        assertNoPressFor("A", buttons(TritonProtocol.BTN_A));
        assertNoPressFor("X", buttons(TritonProtocol.BTN_X));
        assertNoPressFor(
            "R2",
            new ControllerState.Builder().triggers(0f, 1f)
                .build());
    }

    /**
     * The screen-opening press belongs to the world, not to the screen that appeared.
     *
     * <p>
     * X opens a crafting table from the world. The button is normally still held on the tick the
     * container is built, and the container puts its focus on the slot nearest its middle -- first
     * row, fifth column of the player inventory. A tracker that read the held button as a fresh
     * press right-clicked that slot, which picks up half a stack the player never asked for.
     */
    @Test
    public void screenOpeningWithXHeldDoesNotRightClickTheContainerItOpened() {
        GuiClickDispatcher dispatcher = new GuiClickDispatcher();
        RecordingScreen screen = new RecordingScreen();
        ControllerState xHeld = buttons(TritonProtocol.BTN_X);

        dispatcher.onScreenEnter(xHeld);
        dispatcher.handleClick(screen, xHeld, new GuiCursor(), null, 1000L);

        assertEquals("the press that opened the screen must not click in it", 0, screen.mousePresses);
    }

    @Test
    public void releasingXAndPressingItAgainInTheNewScreenDoesRightClick() {
        GuiClickDispatcher dispatcher = new GuiClickDispatcher();
        RecordingScreen screen = new RecordingScreen();
        ControllerState xHeld = buttons(TritonProtocol.BTN_X);

        dispatcher.onScreenEnter(xHeld);
        dispatcher.handleClick(screen, xHeld, new GuiCursor(), null, 1000L);
        dispatcher.handleClick(screen, ControllerState.EMPTY, new GuiCursor(), null, 1010L);
        dispatcher.handleClick(screen, xHeld, new GuiCursor(), null, 1020L);

        assertEquals("a deliberate press in the new screen must still act", 1, screen.mousePresses);
        assertEquals(BUTTON_RIGHT, screen.lastMouseButton);
    }

    /**
     * A screen opening while B is held must not immediately back out of itself.
     *
     * <p>
     * Same defect, the escape edge instead of the click one: 'escapeWasDown' cleared on a screen
     * change reads the held B as a fresh press and sends ESC into the screen that just opened.
     */
    @Test
    public void screenOpeningWithBHeldDoesNotBackOutOfItself() {
        GuiClickDispatcher dispatcher = new GuiClickDispatcher();
        RecordingScreen screen = new RecordingScreen();
        ControllerState bHeld = buttons(TritonProtocol.BTN_B);

        dispatcher.onScreenEnter(bHeld);
        dispatcher.handleEscape(screen, bHeld);

        assertEquals("the press that opened the screen must not escape out of it", 0, screen.escapeCalls);
    }

    private static void assertNoPressFor(String buttonName, ControllerState pressed) {
        GuiClickDispatcher dispatcher = new GuiClickDispatcher();
        RecordingScreen screen = new RecordingScreen();

        dispatcher.trackOnly(pressed);
        dispatcher.handleClick(screen, pressed, new GuiCursor(), null, 1000L);

        assertEquals(buttonName + " held during exclusive input must not start a press", 0, screen.mousePresses);
    }

    private static ControllerState buttons(int bitmap) {
        return new ControllerState.Builder().buttons(bitmap)
            .build();
    }
}
