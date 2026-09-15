package com.controllergtnh.client;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Field;

import net.minecraft.client.settings.KeyBinding;

import org.junit.Before;
import org.junit.Test;

/** Locks the reflective KeyBinding access against the real 1.7.10 class shape. */
public class KeyBindingAccessTest {

    @Before
    public void resetPressTimeProbe() throws Exception {
        field("pressTime").set(null, null);
        field("pressTimeProbed").setBoolean(null, false);
    }

    @Test
    public void pressedLevelAndRisingEdgeQueueAreIndependent() {
        KeyBinding binding = binding("round.trip", 211);

        KeyBindingAccess.applyPressed(binding, true);
        assertTrue("the private pressed level is what getIsKeyPressed reads", binding.getIsKeyPressed());
        KeyBindingAccess.applyRisingEdge(binding);
        KeyBindingAccess.applyPressed(binding, false);

        assertFalse("release clears the held level", binding.getIsKeyPressed());
        assertTrue("release does not recall the already queued pressTime", binding.isPressed());
        assertFalse("one rising edge adds exactly one queued press", binding.isPressed());
    }

    @Test
    public void duplicateKeyCodeDoesNotRedirectTheWriteToAnotherBinding() {
        KeyBinding target = binding("collision.target", 212);
        KeyBinding otherMod = binding("collision.other", 212);

        KeyBindingAccess.applyPressed(target, true);
        KeyBindingAccess.applyRisingEdge(target);

        assertTrue("the requested object receives the held state", target.getIsKeyPressed());
        assertFalse("the code-map owner must not receive the held state", otherMod.getIsKeyPressed());
        assertTrue("the requested object receives the rising-edge queue", target.isPressed());
        assertFalse("the code-map owner must not receive the rising-edge queue", otherMod.isPressed());
    }

    @Test
    public void failedPressTimeProbeIsNotCachedAndFallsBack() throws Exception {
        // With keyCode and pressTime both zero, their values cannot tell the two int fields apart.
        KeyBinding zeroCode = binding("probe.failure", 0);

        KeyBindingAccess.applyRisingEdge(zeroCode);

        assertFalse(
            "an ambiguous sample must not be cached as a successful probe",
            field("pressTimeProbed").getBoolean(null));
        // The fallback is KeyBinding.onTick(0), and vanilla guards that with `if (keyCode != 0)`,
        // so nothing is queued. What this locks is that the probe declined instead of caching the
        // wrong int field; a queued press on code 0 would mean the reflection path ran anyway.
        assertFalse("the guarded public fallback queues nothing for code 0", zeroCode.isPressed());
    }

    private static KeyBinding binding(String description, int code) {
        return new KeyBinding("key.controllergtnh." + description, code, "key.categories.controllergtnh.test");
    }

    private static Field field(String name) throws Exception {
        Field field = KeyBindingAccess.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }
}
