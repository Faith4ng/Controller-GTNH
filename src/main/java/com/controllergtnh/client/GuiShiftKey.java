package com.controllergtnh.client;

import java.lang.reflect.Field;
import java.nio.ByteBuffer;

import org.lwjgl.input.Keyboard;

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
 * That array is the live one the player is typing into, and nothing refills it on a timer: on
 * lwjgl3ify it is the pointer SDL hands out for its own keyboard state, taken once when the display
 * is created, and only a real key event ever rewrites a byte in it. So a value written here stays
 * written until the player presses that key again. That is why shift is borrowed rather than set:
 * {@link #hold(boolean)} remembers the byte it found and {@link #restore()} writes it back. Clearing
 * shift after every click wrote a zero over the key a player was still holding on the keyboard, and
 * it stayed cleared -- which broke shift-click for the mouse as well as for the pad.
 *
 * <p>
 * All of it fails soft. If the array cannot be found, the warning below says so once and shift does
 * nothing -- rather than the mod refusing to start, or a key getting stuck down.
 */
final class GuiShiftKey {

    /** LWJGL key code for left shift, which is one of the two {@code GuiScreen.isShiftKeyDown} tests. */
    private static final int SHIFT_KEY_CODE = 42;

    /** Private on LWJGL2, public on lwjgl3ify; whichever exists is the one in use. */
    private static final String[] FIELD_NAMES = { "keyDownBuffer", "sdlKeyPressedArray" };

    private static Field arrayField;
    private static int index = -1;
    private static boolean resolved;
    private static boolean unavailable;

    /** Whether this mod currently has a byte of the player's key state overwritten, and what it was. */
    private static boolean holding;
    private static byte heldByte;

    /** Set by a test to stand in for the reflected lookup, which needs a created backend. */
    private static ByteBuffer testTarget;

    private GuiShiftKey() {}

    /**
     * Hold shift for the length of one synthetic click, remembering the player's own value first.
     *
     * <p>
     * A no-op when the pad is not asking for shift: the byte is then left exactly as the player left
     * it, which is the point. Only a trigger that is actually pulled writes anything, and
     * {@link #restore()} puts the old value back before this mod lets go of the tick.
     */
    static void hold(boolean down) {
        if (!down || holding) {
            return;
        }
        if (!resolve()) {
            return;
        }
        try {
            ByteBuffer keys = target();
            heldByte = keys.get(index);
            keys.put(index, (byte) 1);
            holding = true;
        } catch (Throwable failed) {
            unavailable = true;
            com.controllergtnh.proxy.CommonProxy.log
                .warn("Shift-click will not work: the key state could not be written (" + failed + ")");
        }
    }

    /** Put the player's own value back. Does nothing when nothing was borrowed. */
    static void restore() {
        if (!holding) {
            return;
        }
        holding = false;
        try {
            target().put(index, heldByte);
        } catch (Throwable failed) {
            com.controllergtnh.proxy.CommonProxy.log
                .warn("Shift was left as this mod set it: the key state could not be put back (" + failed + ")");
        }
    }

    /** Where the key state lives right now; the field is re-read because the backend can replace it. */
    private static ByteBuffer target() throws IllegalAccessException {
        if (testTarget != null) {
            return testTarget;
        }
        return (ByteBuffer) arrayField.get(null);
    }

    /** @return whether the key state can be written, resolving where it lives on first use. */
    private static boolean resolve() {
        if (testTarget != null) {
            return true;
        }
        if (!resolved) {
            if (!Keyboard.isCreated()) {
                return false; // too early to look; the next click will have what it needs
            }
            resolveTarget();
        }
        return !unavailable;
    }

    private static void resolveTarget() {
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

    /**
     * Point the borrow-and-return at a buffer the caller owns, so a test can watch the byte on both
     * sides of a click without a created backend. Clears any byte still considered borrowed.
     */
    static void useBufferForTest(ByteBuffer keys, int shiftIndex) {
        testTarget = keys;
        index = shiftIndex;
        arrayField = null;
        resolved = true;
        unavailable = false;
        holding = false;
        heldByte = 0;
    }
}
