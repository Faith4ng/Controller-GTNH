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
        /** Whether shift read as held at the moment the injected press landed. */
        Boolean shiftAtPress;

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
            shiftAtPress = shiftBuffer.get(SHIFT_INDEX) != 0;
        }
    }

    /**
     * Stands in for the backend's key-state array, which a headless test cannot create.
     *
     * <p>
     * One byte is shift; the rest stay zero. Borrowing and returning are invisible from the outside,
     * and that is exactly what these tests watch: a click that leaves the byte changed is the bug,
     * because that array is the one the player is typing into.
     */
    private static final java.nio.ByteBuffer shiftBuffer;

    private static final int SHIFT_INDEX = 0;

    static {
        shiftBuffer = java.nio.ByteBuffer.allocate(64);
        GuiShiftKey.useBufferForTest(shiftBuffer, SHIFT_INDEX);
    }

    /**
     * A pad state with L2 either pulled past its threshold or resting, and A held to produce the
     * click: L2 is only the shift modifier, so on its own it presses nothing.
     */
    private static ControllerState withTriggerLeft(float travel) {
        return new ControllerState.Builder().triggers(travel, 0f)
            .buttons(TritonProtocol.BTN_A)
            .build();
    }

    /**
     * The player's own shift must survive a click that never asked for one.
     *
     * <p>
     * The click path used to end by writing shift up unconditionally, on the belief that the backend
     * refilled the array from the native side every frame. On lwjgl3ify it does not: that array is
     * lwjgl3ify's own copy of SDL's keyboard state, taken once when the display is created, and only
     * a real key event ever rewrites a byte in it. The write therefore cleared the key a
     * mouse-and-keyboard player was still holding, and it stayed cleared -- shift-click stopped
     * working for the mouse, not just for the pad.
     */
    @Test
    public void aClickThatDidNotAskForShiftLeavesThePlayersShiftAlone() {
        GuiClickDispatcher dispatcher = new GuiClickDispatcher();
        RecordingScreen screen = new RecordingScreen();
        shiftBuffer.put(SHIFT_INDEX, (byte) 1);

        // L2 is resting: this is the player on mouse and keyboard, mid shift-click.
        dispatcher.handleClick(screen, withTriggerLeft(0f), new GuiCursor(), null, 1000L);

        assertEquals("a click must not clear the shift the player is holding", 1, shiftBuffer.get(SHIFT_INDEX) & 0xFF);
    }

    @Test
    public void aClickWithL2PulledShowsShiftToTheContainerAndHandsItBack() {
        GuiClickDispatcher dispatcher = new GuiClickDispatcher();
        RecordingScreen screen = new RecordingScreen();
        shiftBuffer.put(SHIFT_INDEX, (byte) 0);

        dispatcher.handleClick(screen, withTriggerLeft(1f), new GuiCursor(), null, 1000L);

        assertEquals("the container must see shift held for its click", Boolean.TRUE, screen.shiftAtPress);
        assertEquals("the borrowed byte must be put back as it was found", 0, shiftBuffer.get(SHIFT_INDEX) & 0xFF);
    }

    @Test
    public void l2LeavesAPlayerAlreadyHoldingShiftHoldingItStill() {
        GuiClickDispatcher dispatcher = new GuiClickDispatcher();
        RecordingScreen screen = new RecordingScreen();
        shiftBuffer.put(SHIFT_INDEX, (byte) 1);

        dispatcher.handleClick(screen, withTriggerLeft(1f), new GuiCursor(), null, 1000L);

        assertEquals("a borrowed shift that was already held must stay held", 1, shiftBuffer.get(SHIFT_INDEX) & 0xFF);
    }

    @Test
    public void padActivityThatDoesNotPullL2LeavesShiftAlone() {
        GuiClickDispatcher dispatcher = new GuiClickDispatcher();
        RecordingScreen screen = new RecordingScreen();
        shiftBuffer.put(SHIFT_INDEX, (byte) 1);
        ControllerState xHeld = buttons(TritonProtocol.BTN_X);

        dispatcher.onScreenEnter(xHeld);
        dispatcher.handleClick(screen, xHeld, new GuiCursor(), null, 1000L);
        dispatcher.handleEscape(screen, xHeld);

        assertEquals("other pad activity must not touch the player's shift", 1, shiftBuffer.get(SHIFT_INDEX) & 0xFF);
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
