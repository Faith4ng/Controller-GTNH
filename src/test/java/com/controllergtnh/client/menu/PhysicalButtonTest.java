package com.controllergtnh.client.menu;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.junit.Test;

import com.controllergtnh.triton.TritonIds;

/** Locks the physical-button table to the wire protocol and its panel visibility split. */
public class PhysicalButtonTest {

    @Test
    public void everyBitIsCopiedFromTritonIds() {
        assertEquals(TritonIds.BTN_A, PhysicalButton.A.bit);
        assertEquals(TritonIds.BTN_B, PhysicalButton.B.bit);
        assertEquals(TritonIds.BTN_X, PhysicalButton.X.bit);
        assertEquals(TritonIds.BTN_Y, PhysicalButton.Y.bit);
        assertEquals(TritonIds.BTN_QAM, PhysicalButton.QAM.bit);
        assertEquals(TritonIds.BTN_STICK_RIGHT_PRESS, PhysicalButton.STICK_RIGHT_PRESS.bit);
        assertEquals(TritonIds.BTN_START, PhysicalButton.START.bit);
        assertEquals(TritonIds.BTN_PADDLE_R4, PhysicalButton.PADDLE_R4.bit);
        assertEquals(TritonIds.BTN_PADDLE_R5, PhysicalButton.PADDLE_R5.bit);
        assertEquals(TritonIds.BTN_R1, PhysicalButton.R1.bit);
        assertEquals(TritonIds.BTN_DPAD_DOWN, PhysicalButton.DPAD_DOWN.bit);
        assertEquals(TritonIds.BTN_DPAD_RIGHT, PhysicalButton.DPAD_RIGHT.bit);
        assertEquals(TritonIds.BTN_DPAD_LEFT, PhysicalButton.DPAD_LEFT.bit);
        assertEquals(TritonIds.BTN_DPAD_UP, PhysicalButton.DPAD_UP.bit);
        assertEquals(TritonIds.BTN_SELECT, PhysicalButton.SELECT.bit);
        assertEquals(TritonIds.BTN_STICK_LEFT_PRESS, PhysicalButton.STICK_LEFT_PRESS.bit);
        assertEquals(TritonIds.BTN_STEAM, PhysicalButton.STEAM.bit);
        assertEquals(TritonIds.BTN_PADDLE_L4, PhysicalButton.PADDLE_L4.bit);
        assertEquals(TritonIds.BTN_PADDLE_L5, PhysicalButton.PADDLE_L5.bit);
        assertEquals(TritonIds.BTN_L1, PhysicalButton.L1.bit);
        assertEquals(TritonIds.BTN_CLICK_RIGHT_PAD, PhysicalButton.CLICK_RIGHT_PAD.bit);
        assertEquals(TritonIds.BTN_CLICK_RIGHT_TRIG, PhysicalButton.CLICK_RIGHT_TRIG.bit);
        assertEquals(TritonIds.BTN_CLICK_LEFT_PAD, PhysicalButton.CLICK_LEFT_PAD.bit);
        assertEquals(TritonIds.BTN_CLICK_LEFT_TRIG, PhysicalButton.CLICK_LEFT_TRIG.bit);
        assertEquals(TritonIds.BTN_TOUCH_RIGHT_STICK, PhysicalButton.TOUCH_RIGHT_STICK.bit);
        assertEquals(TritonIds.BTN_TOUCH_RIGHT_PAD, PhysicalButton.TOUCH_RIGHT_PAD.bit);
        assertEquals(TritonIds.BTN_TOUCH_LEFT_STICK, PhysicalButton.TOUCH_LEFT_STICK.bit);
        assertEquals(TritonIds.BTN_TOUCH_LEFT_PAD, PhysicalButton.TOUCH_LEFT_PAD.bit);
        assertEquals(TritonIds.BTN_GRIP_RIGHT_TOUCH, PhysicalButton.GRIP_RIGHT_TOUCH.bit);
        assertEquals(TritonIds.BTN_GRIP_LEFT_TOUCH, PhysicalButton.GRIP_LEFT_TOUCH.bit);
    }

    @Test
    public void sensorVisibilityIsTheOnlyFalseVisibility() {
        assertFalse(PhysicalButton.TOUCH_RIGHT_STICK.panelVisible);
        assertFalse(PhysicalButton.TOUCH_RIGHT_PAD.panelVisible);
        assertFalse(PhysicalButton.TOUCH_LEFT_STICK.panelVisible);
        assertFalse(PhysicalButton.TOUCH_LEFT_PAD.panelVisible);
        assertFalse(PhysicalButton.GRIP_RIGHT_TOUCH.panelVisible);
        assertFalse(PhysicalButton.GRIP_LEFT_TOUCH.panelVisible);

        for (PhysicalButton button : PhysicalButton.values()) {
            if (button != PhysicalButton.TOUCH_RIGHT_STICK && button != PhysicalButton.TOUCH_RIGHT_PAD
                && button != PhysicalButton.TOUCH_LEFT_STICK
                && button != PhysicalButton.TOUCH_LEFT_PAD
                && button != PhysicalButton.GRIP_RIGHT_TOUCH
                && button != PhysicalButton.GRIP_LEFT_TOUCH) {
                assertTrue(button.name() + " must be panel-visible", button.panelVisible);
            }
        }
    }

    @Test
    public void aliasesAreNotRepeatedAsSeparateEnumConstants() {
        Set<Integer> bits = new HashSet<Integer>();
        for (PhysicalButton button : PhysicalButton.values()) {
            assertTrue("duplicate physical bit for " + button.name(), bits.add(Integer.valueOf(button.bit)));
        }
        assertEquals("24 panel inputs plus 6 external sensors", 30, PhysicalButton.values().length);
    }
}
