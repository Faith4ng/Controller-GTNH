package com.controllergtnh.client;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import net.minecraft.client.settings.KeyBinding;

import org.junit.Test;

/**
 * Locks the rule {@link GameKeyInjector#reassertHeld()} uses to decide whether it may write a
 * cleared key down again.
 *
 * <p>
 * The rule exists so the pad does not fight the keyboard for the same {@code KeyBinding}: the
 * binding is shared state, so re-pressing a key the player is physically holding would read to
 * them as a release. The predicate runs against real {@link KeyBinding} instances, with no game
 * launched.
 */
public class GameKeyInjectorTest {

    @Test
    public void heldControllerWithIdlePlayerReasserts() {
        KeyBinding binding = binding("reassert.idle", 213);
        assertTrue(
            "the controller still holds the slot and the player is not pressing the key",
            GameKeyInjector.shouldReassert(binding, true));
    }

    @Test
    public void playerHoldingTheSameKeyIsLeftAlone() {
        KeyBinding binding = binding("reassert.player", 214);
        KeyBindingAccess.applyPressed(binding, true);
        assertTrue("setup: the player is holding the key", binding.getIsKeyPressed());
        assertFalse("re-pressing would read to the player as a release", GameKeyInjector.shouldReassert(binding, true));
    }

    @Test
    public void unboundKeyIsSkipped() {
        KeyBinding binding = binding("reassert.unbound", 0);
        assertFalse(
            "nothing is bound, so there is no key to synthesise",
            GameKeyInjector.shouldReassert(binding, true));
    }

    @Test
    public void slotTheControllerIsNotHoldingIsNotReasserted() {
        KeyBinding binding = binding("reassert.unheld", 215);
        assertFalse(
            "the gate is not applying this slot, so it is not ours to press",
            GameKeyInjector.shouldReassert(binding, false));
    }

    @Test
    public void missingBindingIsSkipped() {
        assertFalse("no binding was resolved for the slot", GameKeyInjector.shouldReassert(null, true));
    }

    private static KeyBinding binding(String description, int code) {
        return new KeyBinding("key.controllergtnh." + description, code, "key.categories.controllergtnh.test");
    }
}
