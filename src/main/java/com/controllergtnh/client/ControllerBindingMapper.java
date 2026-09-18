package com.controllergtnh.client;

import static com.controllergtnh.client.InputSlotNames.ATTACK;
import static com.controllergtnh.client.InputSlotNames.BACK;
import static com.controllergtnh.client.InputSlotNames.FORWARD;
import static com.controllergtnh.client.InputSlotNames.INVENTORY;
import static com.controllergtnh.client.InputSlotNames.JUMP;
import static com.controllergtnh.client.InputSlotNames.SNEAK;
import static com.controllergtnh.client.InputSlotNames.SPRINT;
import static com.controllergtnh.client.InputSlotNames.STRAFE_LEFT;
import static com.controllergtnh.client.InputSlotNames.STRAFE_RIGHT;
import static com.controllergtnh.client.InputSlotNames.USE;

import com.controllergtnh.api.ControllerState;
import com.controllergtnh.config.ControllerSettings;
import com.controllergtnh.triton.TritonProtocol;

/**
 * Maps controller state to action slots.
 *
 * <p>
 * Default mapping, chosen to match what an Xbox-style player already expects rather than
 * what is cheapest to implement. Paddles and QAM are intentionally unassigned here; the D-pad,
 * shoulders and face buttons also have GUI navigation paths outside this mapper.
 *
 * <pre>
 *   left stick       walk / strafe        (Y negated: SDL reports stick Y down-positive)
 *   A                jump                 B        back / escape in GUIs
 *   X / R1           use / place          R2       attack (by trigger travel)
 *   L2               sneak                Y        inventory, opens and closes
 *   L3 or outer ring sprint               right small button  pause menu (handled outside this class)
 * </pre>
 */
final class ControllerBindingMapper {

    /** Analog trigger travel that counts as a full press. */
    private static final float TRIGGER_PRESS = 0.85f;

    private final ButtonGate gate;

    ControllerBindingMapper(ButtonGate gate) {
        this.gate = gate;
    }

    /**
     * Read one report. Called for every frame, up to ~265 Hz, so it must not touch
     * Minecraft state; {@link GameKeyInjector#commit()} is what talks to the game, once per tick.
     *
     * @param allowMovement false while a GUI is open, so the sticks cannot walk the player
     *                      blind behind an inventory screen
     */
    void sample(ControllerState s, ControllerSettings cfg, boolean allowMovement, boolean inventorySuppressed) {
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
        // finger from firing a tool. B and Select are deliberately unassigned now: both were reported
        // as still bound after the layout change, and "unbound" has to mean unbound.
        boolean attackHeld = s.triggerRight > TRIGGER_PRESS;
        boolean useHeld = held(s, TritonProtocol.BTN_X) || held(s, TritonProtocol.BTN_R1);
        boolean attack = allowMovement && attackHeld;
        boolean use = allowMovement && useHeld;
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
        if (!allowMovement && attackHeld) {
            gate.suppressUntilReleased(ATTACK);
        }
        gate.sample(USE, use);
        if (!allowMovement && useHeld) {
            gate.suppressUntilReleased(USE);
        }
        // Inventory stays reachable with a GUI open -- closing it is the same key.
        gate.sample(INVENTORY, !inventorySuppressed && held(s, TritonProtocol.BTN_Y));
        // Sprint either from the stick click, or -- if the player asked for it -- from pushing the
        // left stick past the outer threshold, which is one axis instead of a separate click.
        boolean outerRing = cfg.sprintOnStickEdge && allowMovement && mag > cfg.sprintThreshold;
        gate.sample(SPRINT, allowMovement && (held(s, TritonProtocol.BTN_STICK_LEFT_PRESS) || outerRing));
    }

    private static boolean held(ControllerState s, int bit) {
        return (s.buttons & bit) != 0;
    }
}
