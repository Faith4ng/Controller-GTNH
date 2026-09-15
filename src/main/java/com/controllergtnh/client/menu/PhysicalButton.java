package com.controllergtnh.client.menu;

import com.controllergtnh.triton.TritonIds;

/** Identifies a digital input reported by the controller. */
public enum PhysicalButton {

    A(TritonIds.BTN_A, true, "A"),
    B(TritonIds.BTN_B, true, "B"),
    X(TritonIds.BTN_X, true, "X"),
    Y(TritonIds.BTN_Y, true, "Y"),
    QAM(TritonIds.BTN_QAM, true, "QAM"),
    STICK_RIGHT_PRESS(TritonIds.BTN_STICK_RIGHT_PRESS, true, "StickR"),
    VIEW(TritonIds.BTN_VIEW, true, "View"),
    PADDLE_R4(TritonIds.BTN_PADDLE_R4, true, "R4"),
    PADDLE_R5(TritonIds.BTN_PADDLE_R5, true, "R5"),
    R1(TritonIds.BTN_R1, true, "R1"),
    DPAD_DOWN(TritonIds.BTN_DPAD_DOWN, true, "DpadDown"),
    DPAD_RIGHT(TritonIds.BTN_DPAD_RIGHT, true, "DpadRight"),
    DPAD_LEFT(TritonIds.BTN_DPAD_LEFT, true, "DpadLeft"),
    DPAD_UP(TritonIds.BTN_DPAD_UP, true, "DpadUp"),
    MENU(TritonIds.BTN_MENU, true, "Menu"),
    STICK_LEFT_PRESS(TritonIds.BTN_STICK_LEFT_PRESS, true, "StickL"),
    STEAM(TritonIds.BTN_STEAM, true, "Steam"),
    PADDLE_L4(TritonIds.BTN_PADDLE_L4, true, "L4"),
    PADDLE_L5(TritonIds.BTN_PADDLE_L5, true, "L5"),
    L1(TritonIds.BTN_L1, true, "L1"),
    CLICK_RIGHT_PAD(TritonIds.BTN_CLICK_RIGHT_PAD, true, "PadR"),
    CLICK_RIGHT_TRIG(TritonIds.BTN_CLICK_RIGHT_TRIG, true, "TrigR"),
    CLICK_LEFT_PAD(TritonIds.BTN_CLICK_LEFT_PAD, true, "PadL"),
    CLICK_LEFT_TRIG(TritonIds.BTN_CLICK_LEFT_TRIG, true, "TrigL"),

    TOUCH_RIGHT_STICK(TritonIds.BTN_TOUCH_RIGHT_STICK, false, "TouchStickR"),
    TOUCH_RIGHT_PAD(TritonIds.BTN_TOUCH_RIGHT_PAD, false, "TouchPadR"),
    TOUCH_LEFT_STICK(TritonIds.BTN_TOUCH_LEFT_STICK, false, "TouchStickL"),
    TOUCH_LEFT_PAD(TritonIds.BTN_TOUCH_LEFT_PAD, false, "TouchPadL"),
    GRIP_RIGHT_TOUCH(TritonIds.BTN_GRIP_RIGHT_TOUCH, false, "GripR"),
    GRIP_LEFT_TOUCH(TritonIds.BTN_GRIP_LEFT_TOUCH, false, "GripL");

    public final int bit;
    public final boolean panelVisible;
    public final String label;

    PhysicalButton(int bit, boolean panelVisible, String label) {
        this.bit = bit;
        this.panelVisible = panelVisible;
        this.label = label;
    }
}
