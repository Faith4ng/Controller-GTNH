package com.controllergtnh.client;

import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;

import com.controllergtnh.api.ControllerState;
import com.controllergtnh.config.ControllerSettings;

/**
 * Pushes controller input through the player's own vanilla key bindings.
 *
 * <p>
 * No key code is invented and no binding is added: every action resolves to
 * {@code gameSettings.keyBindXxx.getKeyCode()}, so whatever the player configured in the
 * vanilla controls screen is what gets synthesised. A rebind in the vanilla menu moves the
 * pad with it, and this mod never claims to own the keyboard (docs/DECISIONS.md N4).
 */
public final class GameKeyInjector implements ButtonGate.Sink {

    public static final int FORWARD = InputSlotNames.FORWARD;
    public static final int BACK = InputSlotNames.BACK;
    public static final int STRAFE_LEFT = InputSlotNames.STRAFE_LEFT;
    public static final int STRAFE_RIGHT = InputSlotNames.STRAFE_RIGHT;
    public static final int JUMP = InputSlotNames.JUMP;
    public static final int SNEAK = InputSlotNames.SNEAK;
    public static final int ATTACK = InputSlotNames.ATTACK;
    public static final int USE = InputSlotNames.USE;
    public static final int INVENTORY = InputSlotNames.INVENTORY;
    public static final int SPRINT = InputSlotNames.SPRINT;
    public static final int SLOT_COUNT = InputSlotNames.SLOT_COUNT;

    private final KeyBinding[] bindings = new KeyBinding[SLOT_COUNT];
    private final ButtonGate gate = new ButtonGate(SLOT_COUNT);
    private final ControllerBindingMapper mapper = new ControllerBindingMapper(gate);

    /**
     * Mirrors the debug config so one session can record exactly which keys this mod drives and
     * with which codes. Set from the tick handler.
     */
    public boolean logInjections;

    /**
     * Set while the inventory key is being used to <i>close</i> a screen, until the player lets the
     * button go. Minecraft polls {@code keyBindInventory.isPressed()} in the same tick our close
     * runs in, so a key that still reads as held reopens the screen we just dismissed and the
     * button looks like it can only ever open things.
     */
    private boolean inventorySuppressed;

    public GameKeyInjector(GameSettings gs) {
        bindings[FORWARD] = gs.keyBindForward;
        bindings[BACK] = gs.keyBindBack;
        bindings[STRAFE_LEFT] = gs.keyBindLeft;
        bindings[STRAFE_RIGHT] = gs.keyBindRight;
        bindings[JUMP] = gs.keyBindJump;
        bindings[SNEAK] = gs.keyBindSneak;
        bindings[ATTACK] = gs.keyBindAttack;
        bindings[USE] = gs.keyBindUseItem;
        bindings[INVENTORY] = gs.keyBindInventory;
        bindings[SPRINT] = gs.keyBindSprint;
    }

    /**
     * Read one report. Called for every frame, up to ~265 Hz, so it must not touch
     * Minecraft state; {@link #commit()} is what talks to the game, once per tick.
     *
     * @param allowMovement false while a GUI is open, so the sticks cannot walk the player
     *                      blind behind an inventory screen
     */
    public void sample(ControllerState s, ControllerSettings cfg, boolean allowMovement) {
        mapper.sample(s, cfg, allowMovement, inventorySuppressed);
    }

    /** Apply everything sampled since the last commit. Call once per client tick. */
    public void commit() {
        gate.flush(this);
        reassertHeld();
    }

    /**
     * Re-press anything this mod is holding that something else has cleared.
     *
     * <p>
     * {@code KeyBinding.unPressAllKeys()} runs whenever the game leaves in-game focus -- opening a
     * screen does it, and so does alt-tabbing -- and a keyboard event clears whichever key it names.
     * The gate only writes on an edge, so without this a direction held across one of those reads as
     * released for as long as the stick stays deflected: the stick looks dead until the player lets
     * go and pushes again.
     */
    private void reassertHeld() {
        for (int i = 0; i < SLOT_COUNT; i++) {
            KeyBinding kb = bindings[i];
            if (!shouldReassert(kb, gate.isApplied(i))) {
                continue;
            }
            int code = kb.getKeyCode();
            KeyBindingAccess.applyPressed(kb, true);
            if (logInjections) {
                logInjection(i, true, code, true);
            }
        }
    }

    /**
     * Whether {@link #reassertHeld()} should write this binding down again: the gate is still
     * holding the slot, the binding exists, the player has bound it to a key, and the player is
     * not already holding that key themselves.
     *
     * <p>
     * The last clause is what keeps the keyboard and the pad from fighting: {@code KeyBinding} is
     * shared state, so re-pressing a key the player is physically holding would read to them as a
     * release.
     *
     * @param kb               the binding for the slot, possibly {@code null}
     * @param heldByController whether the gate is still applying this slot
     */
    static boolean shouldReassert(KeyBinding kb, boolean heldByController) {
        if (!heldByController || kb == null) {
            return false;
        }
        int code = kb.getKeyCode();
        return code != 0 && !kb.getIsKeyPressed();
    }

    public void setInventorySuppressed(boolean suppressed) {
        this.inventorySuppressed = suppressed;
    }

    /**
     * Let one action go right now, without waiting for the next sample to notice.
     *
     * <p>
     * Note what this cannot do: {@code KeyBinding.pressTime} feeds the queue that Minecraft's
     * {@code isPressed()} loops drain, so a press that was already queued cannot be recalled from
     * here. The handler therefore decides to close a screen <i>before</i> sampling, so no press is
     * queued in that tick at all, rather than trying to undo one afterwards.
     */
    public void release(int slot) {
        gate.sample(slot, false);
        KeyBinding kb = bindings[slot];
        if (kb != null && kb.getKeyCode() != 0) {
            KeyBindingAccess.applyPressed(kb, false);
        }
    }

    /** Drop everything: controller vanished, or the window lost focus. */
    public void releaseAll() {
        gate.clearAll();
        for (int i = 0; i < SLOT_COUNT; i++) {
            KeyBinding kb = bindings[i];
            if (kb != null && kb.getKeyCode() != 0) {
                KeyBindingAccess.applyPressed(kb, false);
            }
        }
    }

    @Override
    public void setPressed(int slot, boolean pressed, boolean risingEdge) {
        KeyBinding kb = bindings[slot];
        if (kb == null) {
            return;
        }
        int code = kb.getKeyCode();
        if (code == 0) {
            return; // the player unbound this action; there is nothing to synthesise
        }
        KeyBindingAccess.applyPressed(kb, pressed);
        if (pressed && risingEdge) {
            KeyBindingAccess.applyRisingEdge(kb);
        }
        if (logInjections) {
            logInjection(slot, pressed, code, false);
        }
    }

    private static void logInjection(int slot, boolean pressed, int code, boolean reasserted) {
        com.controllergtnh.proxy.CommonProxy.log.info(
            "inject: " + InputSlotNames
                .slotName(slot) + " pressed=" + pressed + " code=" + code + (reasserted ? " (reasserted)" : ""));
    }

    public ButtonGate gate() {
        return gate;
    }
}
