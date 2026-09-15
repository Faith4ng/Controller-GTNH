package com.controllergtnh.client;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

import net.minecraft.client.settings.KeyBinding;

/** Isolates the version-sensitive private-field access used to drive a KeyBinding directly. */
final class KeyBindingAccess {

    /**
     * The boolean behind {@link KeyBinding#getIsKeyPressed()}, which is what the game reads for
     * movement, sneak and sprint.
     *
     * <p>
     * {@code KeyBinding.setKeyBindState} resolves the binding through a <b>static map keyed by key
     * code</b>, and any mod that binds the same code overwrites the entry. NotEnoughItems ships
     * A, S and D for its bookmarks, its overlay and the ore-dictionary copy, so every strafe we
     * synthesised landed on a NEI binding and the player could only ever walk forward. That map is
     * global, so it cannot be won back without breaking the other mod: writing the field the game
     * actually reads is the only way through.
     *
     * <p>
     * Found by shape rather than by name, because a reobfuscated runtime calls it
     * {@code field_74537_a}. It is the only non-static boolean on the class.
     */
    private static final Field PRESSED = pressedField();

    /** Resolved on first use: telling it apart from {@code keyCode} needs a binding to compare. */
    private static Field pressTime;
    private static boolean pressTimeProbed;

    private static Field pressedField() {
        for (Field f : KeyBinding.class.getDeclaredFields()) {
            if (f.getType() == boolean.class && !Modifier.isStatic(f.getModifiers())) {
                try {
                    f.setAccessible(true);
                } catch (Throwable denied) {
                    return null;
                }
                return f;
            }
        }
        return null;
    }

    /**
     * The two non-final int fields are {@code keyCode} and {@code pressTime}; the public getter
     * says which is which. Needs a binding whose code is not zero to tell them apart.
     */
    private static Field pressTimeField(KeyBinding sample) {
        if (pressTimeProbed) {
            return pressTime;
        }
        Field keyCode = null;
        Field candidate = null;
        for (Field f : KeyBinding.class.getDeclaredFields()) {
            if (f.getType() != int.class || Modifier.isStatic(f.getModifiers()) || Modifier.isFinal(f.getModifiers())) {
                continue;
            }
            try {
                f.setAccessible(true);
                if (f.getInt(sample) == sample.getKeyCode()) {
                    keyCode = f;
                } else {
                    candidate = f;
                }
            } catch (Throwable denied) {
                return null;
            }
        }
        if (keyCode == null || candidate == null) {
            return null;
        }
        pressTime = candidate;
        pressTimeProbed = true;
        return pressTime;
    }

    /**
     * Drives the state the game reads, without going through the code-keyed map.
     *
     * <p>
     * Falls back to the public call if the field cannot be reached, which keeps the mod working on
     * a runtime that hides it -- worse, because the collision is back, but not broken.
     */
    static void applyPressed(KeyBinding kb, boolean value) {
        if (PRESSED != null) {
            try {
                PRESSED.setBoolean(kb, value);
                return;
            } catch (Throwable ignored) {
                // Fall through to the public path.
            }
        }
        KeyBinding.setKeyBindState(kb.getKeyCode(), value);
    }

    /**
     * Queues one press on the same object {@link #applyPressed} drives, because
     * {@code KeyBinding.onTick} takes the same code-keyed detour and would queue it on whatever mod
     * owns the code instead.
     */
    static void applyRisingEdge(KeyBinding kb) {
        Field f = pressTimeField(kb);
        if (f != null) {
            try {
                f.setInt(kb, f.getInt(kb) + 1);
                return;
            } catch (Throwable ignored) {
                // Fall through to the public path.
            }
        }
        KeyBinding.onTick(kb.getKeyCode());
    }
}
