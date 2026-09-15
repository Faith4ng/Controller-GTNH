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

        @Override
        protected void keyTyped(char typedChar, int keyCode) {
            escapeCalls++;
            lastTypedChar = typedChar;
            lastKeyCode = keyCode;
        }

        @Override
        protected void mouseClicked(int mouseX, int mouseY, int button) {
            mousePresses++;
        }
    }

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
