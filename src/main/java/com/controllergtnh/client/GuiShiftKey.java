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

    private GuiShiftKey() {}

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
