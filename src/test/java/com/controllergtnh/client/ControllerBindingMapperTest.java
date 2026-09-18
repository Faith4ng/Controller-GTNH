package com.controllergtnh.client;

import static org.junit.Assert.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

import com.controllergtnh.api.ControllerState;
import com.controllergtnh.config.ControllerSettings;
import com.controllergtnh.triton.TritonProtocol;

/** Locks the controller layout independently of Minecraft's KeyBinding implementation. */
public class ControllerBindingMapperTest {

    private static final class Recorder implements ButtonGate.Sink {

        final List<Integer> pressed = new ArrayList<Integer>();

        @Override
        public void setPressed(int slot, boolean pressed, boolean risingEdge) {
            if (pressed && risingEdge) {
                this.pressed.add(slot);
            }
        }
    }

    private static final class MappingSession {

        final ButtonGate gate = new ButtonGate(GameKeyInjector.SLOT_COUNT);
        final ControllerBindingMapper mapper = new ControllerBindingMapper(gate);
        final Recorder recorder = new Recorder();
        final ControllerSettings settings = settings();

        void sample(ControllerState state, boolean allowMovement) {
            mapper.sample(state, settings, allowMovement, false);
            gate.flush(recorder);
        }
    }

    @Test
    public void leftStickAxesMapToMovementSlots() {
        assertSlots(stateWithLeftStick(0f, -0.75f), GameKeyInjector.FORWARD);
        assertSlots(stateWithLeftStick(0f, 0.75f), GameKeyInjector.BACK);
        assertSlots(stateWithLeftStick(-0.75f, 0f), GameKeyInjector.STRAFE_LEFT);
        assertSlots(stateWithLeftStick(0.75f, 0f), GameKeyInjector.STRAFE_RIGHT);
    }

    @Test
    public void faceAndShoulderButtonsMapToActionSlots() {
        assertSlots(stateWithButtons(TritonProtocol.BTN_A), GameKeyInjector.JUMP);
        assertSlots(stateWithButtons(TritonProtocol.BTN_X), GameKeyInjector.USE);
        assertSlots(stateWithButtons(TritonProtocol.BTN_R1), GameKeyInjector.USE);
        assertSlots(stateWithButtons(TritonProtocol.BTN_Y), GameKeyInjector.INVENTORY);
        assertSlots(stateWithButtons(TritonProtocol.BTN_STICK_LEFT_PRESS), GameKeyInjector.SPRINT);
    }

    @Test
    public void triggersMapToAttackAndSneakSlots() {
        assertSlots(
            new ControllerState.Builder().triggers(0f, 1f)
                .build(),
            GameKeyInjector.ATTACK);
        assertSlots(
            new ControllerState.Builder().triggers(1f, 0f)
                .build(),
            GameKeyInjector.SNEAK);
    }

    @Test
    public void configuredOuterRingAddsSprintToTheMovementSlot() {
        ControllerSettings cfg = settings();
        cfg.sprintOnStickEdge = true;
        cfg.sprintThreshold = 0.90;
        assertSlots(stateWithLeftStick(1f, 0f), cfg, true, GameKeyInjector.STRAFE_RIGHT, GameKeyInjector.SPRINT);
    }

    @Test
    public void deliberatelyUnassignedButtonsStayUnassigned() {
        assertSlots(stateWithButtons(TritonProtocol.BTN_B));
        assertSlots(stateWithButtons(TritonProtocol.BTN_SELECT));
    }

    @Test
    public void aGuiBlocksWorldActionsButKeepsInventoryReachable() {
        ControllerState allMapped = new ControllerState.Builder()
            .buttons(
                TritonProtocol.BTN_A | TritonProtocol.BTN_X
                    | TritonProtocol.BTN_R1
                    | TritonProtocol.BTN_Y
                    | TritonProtocol.BTN_STICK_LEFT_PRESS)
            .triggers(1f, 1f)
            .sticks(1f, -1f, 0f, 0f)
            .build();
        assertSlots(allMapped, settings(), false, GameKeyInjector.INVENTORY);
    }

    @Test
    public void usePressedInGuiWaitsForReleaseBeforeWorldUse() {
        MappingSession session = new MappingSession();
        ControllerState xDown = stateWithButtons(TritonProtocol.BTN_X);

        session.sample(xDown, false);
        session.sample(xDown, true);
        assertEquals(Arrays.<Integer>asList(), session.recorder.pressed);

        session.sample(ControllerState.EMPTY, true);
        session.sample(xDown, true);
        assertEquals(Arrays.asList(GameKeyInjector.USE), session.recorder.pressed);
    }

    @Test
    public void everyUseSourceMustReleaseBeforeTheSharedSlotRearms() {
        MappingSession session = new MappingSession();
        ControllerState xDown = stateWithButtons(TritonProtocol.BTN_X);
        ControllerState r1Down = stateWithButtons(TritonProtocol.BTN_R1);
        ControllerState bothDown = stateWithButtons(TritonProtocol.BTN_X | TritonProtocol.BTN_R1);

        session.sample(r1Down, false);
        session.sample(bothDown, true);
        session.sample(xDown, true);
        session.sample(r1Down, true);
        assertEquals(Arrays.<Integer>asList(), session.recorder.pressed);

        session.sample(ControllerState.EMPTY, true);
        session.sample(r1Down, true);
        assertEquals(Arrays.asList(GameKeyInjector.USE), session.recorder.pressed);
    }

    @Test
    public void attackPressedInGuiWaitsForTriggerReleaseBeforeWorldAttack() {
        MappingSession session = new MappingSession();
        ControllerState triggerDown = new ControllerState.Builder().triggers(0f, 1f)
            .build();

        session.sample(triggerDown, false);
        session.sample(triggerDown, true);
        assertEquals(Arrays.<Integer>asList(), session.recorder.pressed);

        session.sample(ControllerState.EMPTY, true);
        session.sample(triggerDown, true);
        assertEquals(Arrays.asList(GameKeyInjector.ATTACK), session.recorder.pressed);
    }

    @Test
    public void sneakHeldInGuiResumesImmediatelyInWorld() {
        MappingSession session = new MappingSession();
        ControllerState triggerDown = new ControllerState.Builder().triggers(1f, 0f)
            .build();

        session.sample(triggerDown, false);
        session.sample(triggerDown, true);

        assertEquals(Arrays.asList(GameKeyInjector.SNEAK), session.recorder.pressed);
    }

    @Test
    public void inventorySuppressionBlocksInventoryMapping() {
        assertSlots(stateWithButtons(TritonProtocol.BTN_Y), settings(), true, true);
    }

    private static ControllerState stateWithLeftStick(float x, float y) {
        return new ControllerState.Builder().sticks(x, y, 0f, 0f)
            .build();
    }

    private static ControllerState stateWithButtons(int buttons) {
        return new ControllerState.Builder().buttons(buttons)
            .build();
    }

    private static ControllerSettings settings() {
        return new ControllerSettings(null);
    }

    private static void assertSlots(ControllerState state, Integer... expected) {
        assertSlots(state, settings(), true, false, expected);
    }

    private static void assertSlots(ControllerState state, ControllerSettings cfg, boolean allowMovement,
        Integer... expected) {
        assertSlots(state, cfg, allowMovement, false, expected);
    }

    private static void assertSlots(ControllerState state, ControllerSettings cfg, boolean allowMovement,
        boolean inventorySuppressed, Integer... expected) {
        ButtonGate gate = new ButtonGate(GameKeyInjector.SLOT_COUNT);
        ControllerBindingMapper mapper = new ControllerBindingMapper(gate);
        Recorder recorder = new Recorder();
        mapper.sample(state, cfg, allowMovement, inventorySuppressed);
        gate.flush(recorder);
        assertEquals(Arrays.asList(expected), recorder.pressed);
    }
}
