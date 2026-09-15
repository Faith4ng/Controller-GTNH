package com.controllergtnh.client;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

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
 *   X / R1          use / place          R2       attack (by trigger travel)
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
     * Mirrors the debug config so one session can record exactly which keys this mod drives and
     * with which codes. Set from the tick handler.
     */
    public boolean logInjections;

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
        // R2 -> attack, X / R1 -> use, L2 -> sneak, Y -> inventory
        // Triggers are analogue and only act when pulled past the threshold, which keeps a resting
        // finger from firing a tool. B and View are deliberately unassigned now: both were reported
        // as still bound after the layout change, and "unbound" has to mean unbound.
        boolean attack = allowMovement && s.triggerRight > TRIGGER_PRESS;
        boolean use = allowMovement && (held(s, TritonProtocol.BTN_X) || held(s, TritonProtocol.BTN_R1));
        boolean sneak = allowMovement && s.triggerLeft > TRIGGER_PRESS;

        // A press that was already down when a screen closed belongs to that screen, not to the
        // world: confirming Back to Game with A would otherwise jump as the world comes back.
        // Suppressing on the tick the screen is still open is what spends it there.
        gate.sample(JUMP, allowMovement && held(s, TritonProtocol.BTN_A));
        if (!allowMovement && held(s, TritonProtocol.BTN_A)) {
            gate.suppressUntilReleased(JUMP);
        }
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
            if (!gate.isApplied(i)) {
                continue;
            }
            KeyBinding kb = bindings[i];
            if (kb == null) {
                continue;
            }
            int code = kb.getKeyCode();
            if (code != 0 && !kb.getIsKeyPressed()) {
                applyPressed(kb, true);
                if (logInjections) {
                    logInjection(i, true, code, true);
                }
            }
        }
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
            applyPressed(kb, false);
        }
    }

    /** Drop everything: controller vanished, or the window lost focus. */
    public void releaseAll() {
        gate.clearAll();
        for (int i = 0; i < SLOT_COUNT; i++) {
            KeyBinding kb = bindings[i];
            if (kb != null && kb.getKeyCode() != 0) {
                applyPressed(kb, false);
            }
        }
    }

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
    private static void applyPressed(KeyBinding kb, boolean value) {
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
    private static void applyRisingEdge(KeyBinding kb) {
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
        applyPressed(kb, pressed);
        if (pressed && risingEdge) {
            applyRisingEdge(kb);
        }
        if (logInjections) {
            logInjection(slot, pressed, code, false);
        }
    }

    private static void logInjection(int slot, boolean pressed, int code, boolean reasserted) {
        com.controllergtnh.proxy.CommonProxy.log.info(
            "inject: " + slotName(
                slot) + " pressed=" + pressed + " code=" + code + (reasserted ? " (reasserted)" : ""));
    }

    private static String slotName(int slot) {
        switch (slot) {
            case FORWARD:
                return "forward";
            case BACK:
                return "back";
            case STRAFE_LEFT:
                return "left";
            case STRAFE_RIGHT:
                return "right";
            case JUMP:
                return "jump";
            case SNEAK:
                return "sneak";
            case ATTACK:
                return "attack";
            case USE:
                return "use";
            case INVENTORY:
                return "inventory";
            case SPRINT:
                return "sprint";
            default:
                return Integer.toString(slot);
        }
    }

    public ButtonGate gate() {
        return gate;
    }

    private static boolean held(ControllerState s, int bit) {
        return (s.buttons & bit) != 0;
    }
}
