package com.controllergtnh.client;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;

import org.lwjgl.LWJGLException;
import org.lwjgl.input.Cursor;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.Display;

final class GuiPointerPlatform {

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

    /** Where the OS pointer was last placed by us, to recognise a real mouse by its absence. */
    private int lastPushedX = Integer.MIN_VALUE;

    private int lastPushedY = Integer.MIN_VALUE;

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
    boolean place(Minecraft mc, GuiCursor cursor, int guiWidth, int guiHeight) {
        if (!Mouse.isCreated() || guiWidth <= 0 || guiHeight <= 0 || !Display.isActive()) {
            return false;
        }
        if (Mouse.isGrabbed()) {
            // Hand the capture back first, or the call below does nothing at all. Minecraft releases
            // the pointer for itself when a screen opens; this covers whatever takes it back.
            Mouse.setGrabbed(false);
        }
        int windowX = GuiCursor.toWindowX(cursor.x(), guiWidth, mc.displayWidth);
        int windowY = GuiCursor.toWindowY(cursor.y(), guiHeight, mc.displayHeight);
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
    void adopt(Minecraft mc, GuiScreen gui, GuiCursor cursor) {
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

    /**
     * True when the OS pointer sits somewhere this mod did not put it, i.e. the player moved it with a
     * mouse or a laptop touchpad. Neither reports what it is, so the position is the only evidence.
     */
    boolean movedByHand() {
        return Mouse.isCreated() && !Mouse.isGrabbed() && (Mouse.getX() != lastPushedX || Mouse.getY() != lastPushedY);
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
    void setArrowHidden(boolean wanted) {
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

    void acceptWindowPointer(int windowX, int windowY) {
        if (Mouse.isCreated()) {
            lastPushedX = windowX;
            lastPushedY = windowY;
        }
    }
}
