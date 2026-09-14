package com.controllergtnh.client;

import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;

import com.controllergtnh.api.ControllerState;
import com.controllergtnh.config.ControllerSettings;
import com.controllergtnh.triton.TritonProtocol;

/**
 * Pushes controller input through the player's own vanilla key bindings.
 *
 * <p>
 * No key code is invented and no binding is added: every action resolves to
 * {@code gameSettings.keyBindXxx.getKeyCode()}, so whatever the player configured in the
 * vanilla controls screen is what gets synthesised. A rebind in the vanilla menu moves the
 * pad with it, and this mod never claims to own the keyboard (docs/DECISIONS.md N4).
 *
 * <p>
 * Default mapping, chosen to match what an Xbox-style player already expects rather than
 * what is cheapest to implement. Paddles, D-pad and QAM are intentionally unassigned here:
 * they belong to the remap layer and to GUI navigation.
 *
 * <pre>
 *   left stick      walk / strafe        (Y negated: SDL reports stick Y down-positive)
 *   A               jump                 B  (unassigned; B used to sneak)
 *   X / R1          use / place          R2 / L1  attack (R2 by trigger travel)
 *   L2              sneak                Y  inventory, opens and closes
 *   L3 or outer ring  sprint             Menu  pause menu (handled outside this class)
 * </pre>
 */
public final class GameKeyInjector implements ButtonGate.Sink {

    public static final int FORWARD = 0;
    public static final int BACK = 1;
    public static final int STRAFE_LEFT = 2;
    public static final int STRAFE_RIGHT = 3;
    public static final int JUMP = 4;
    public static final int SNEAK = 5;
    public static final int ATTACK = 6;
    public static final int USE = 7;
    public static final int INVENTORY = 8;
    public static final int SPRINT = 9;
    public static final int SLOT_COUNT = 10;

    /** Analog trigger travel that counts as a full press. */
    private static final float TRIGGER_PRESS = 0.85f;

    private final KeyBinding[] bindings = new KeyBinding[SLOT_COUNT];
    private final ButtonGate gate = new ButtonGate(SLOT_COUNT);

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
        // ControllerState signs the sticks the way Minecraft does, i.e. forward is negative, so
        // this flips Y once to treat "how far forward" as a positive amount.
        double fx = s.stickLeftX;
        double fy = -s.stickLeftY;
        double mag = Math.sqrt(fx * fx + fy * fy);
        double act = cfg.stickActivation * 0.5;
        boolean committed = mag > cfg.stickDeadzone;
        if (allowMovement) {
            gate.sample(FORWARD, committed && fy > act);
            gate.sample(BACK, committed && fy < -act);
            gate.sample(STRAFE_LEFT, committed && fx < -act);
            gate.sample(STRAFE_RIGHT, committed && fx > act);
        } else {
            gate.sample(FORWARD, false);
            gate.sample(BACK, false);
            gate.sample(STRAFE_LEFT, false);
            gate.sample(STRAFE_RIGHT, false);
        }

        // Layout requested after the first hands-on session (docs/CONTROLS.md):
        // R2 / L1 -> attack, X / R1 -> use, L2 -> sneak, Y -> inventory
        // Triggers are analogue and only act when pulled past the threshold, which keeps a resting
        // finger from firing a tool. B and View are deliberately unassigned now: both were reported
        // as still bound after the layout change, and "unbound" has to mean unbound.
        boolean attack = allowMovement && (held(s, TritonProtocol.BTN_L1) || s.triggerRight > TRIGGER_PRESS);
        boolean use = allowMovement && (held(s, TritonProtocol.BTN_X) || held(s, TritonProtocol.BTN_R1));
        boolean sneak = allowMovement && s.triggerLeft > TRIGGER_PRESS;

        gate.sample(JUMP, allowMovement && held(s, TritonProtocol.BTN_A));
        gate.sample(SNEAK, sneak);
        gate.sample(ATTACK, attack);
        gate.sample(USE, use);
        // Inventory stays reachable with a GUI open -- closing it is the same key.
        gate.sample(INVENTORY, !inventorySuppressed && held(s, TritonProtocol.BTN_Y));
        // Sprint either from the stick click, or -- if the player asked for it -- from pushing the
        // left stick past the outer threshold, which is one axis instead of a separate click.
        boolean outerRing = cfg.sprintOnStickEdge && allowMovement && mag > cfg.sprintThreshold;
        gate.sample(SPRINT, allowMovement && (held(s, TritonProtocol.BTN_STICK_LEFT_PRESS) || outerRing));
    }

    /** Apply everything sampled since the last commit. Call once per client tick. */
    public void commit() {
        gate.flush(this);
    }

    public void setInventorySuppressed(boolean suppressed) {
        this.inventorySuppressed = suppressed;
    }

    /**
     * Let one action go right now, without waiting for the next sample to notice.
     *
     * <p>
     * Note what this cannot do: {@code KeyBinding.pressTime} is private and feeds the queue that
     * Minecraft's {@code isPressed()} loops drain, so a press that was already queued cannot be
     * recalled from here. The handler therefore decides to close a screen <i>before</i> sampling,
     * so no press is queued in that tick at all, rather than trying to undo one afterwards.
     */
    public void release(int slot) {
        gate.sample(slot, false);
        KeyBinding kb = bindings[slot];
        if (kb != null && kb.getKeyCode() != 0) {
            KeyBinding.setKeyBindState(kb.getKeyCode(), false);
        }
    }

    /** Drop everything: controller vanished, or the window lost focus. */
    public void releaseAll() {
        gate.clearAll();
        for (int i = 0; i < SLOT_COUNT; i++) {
            KeyBinding kb = bindings[i];
            if (kb != null && kb.getKeyCode() != 0) {
                KeyBinding.setKeyBindState(kb.getKeyCode(), false);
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
        KeyBinding.setKeyBindState(code, pressed);
        if (pressed && risingEdge) {
            KeyBinding.onTick(code);
        }
    }

    public ButtonGate gate() {
        return gate;
    }

    private static boolean held(ControllerState s, int bit) {
        return (s.buttons & bit) != 0;
    }
}
