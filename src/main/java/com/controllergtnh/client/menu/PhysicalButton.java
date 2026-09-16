package com.controllergtnh.client.menu;

import com.controllergtnh.triton.TritonIds;

/** Identifies a digital input reported by the controller. */
public enum PhysicalButton {

    A(TritonIds.BTN_A, true, true, "A"),
    B(TritonIds.BTN_B, true, true, "B"),
    X(TritonIds.BTN_X, true, true, "X"),
    Y(TritonIds.BTN_Y, true, true, "Y"),
    QAM(TritonIds.BTN_QAM, true, false, "QAM"),
    STICK_RIGHT_PRESS(TritonIds.BTN_STICK_RIGHT_PRESS, true, false, "StickR"),
    START(TritonIds.BTN_START, true, true, "Start"),
    PADDLE_R4(TritonIds.BTN_PADDLE_R4, true, false, "R4"),
    PADDLE_R5(TritonIds.BTN_PADDLE_R5, true, false, "R5"),
    R1(TritonIds.BTN_R1, true, true, "R1"),
    DPAD_DOWN(TritonIds.BTN_DPAD_DOWN, true, true, "DpadDown"),
    DPAD_RIGHT(TritonIds.BTN_DPAD_RIGHT, true, true, "DpadRight"),
    DPAD_LEFT(TritonIds.BTN_DPAD_LEFT, true, true, "DpadLeft"),
    DPAD_UP(TritonIds.BTN_DPAD_UP, true, true, "DpadUp"),
    SELECT(TritonIds.BTN_SELECT, true, false, "Select"),
    STICK_LEFT_PRESS(TritonIds.BTN_STICK_LEFT_PRESS, true, true, "StickL"),
    STEAM(TritonIds.BTN_STEAM, true, false, "Steam"),
    PADDLE_L4(TritonIds.BTN_PADDLE_L4, true, false, "L4"),
    PADDLE_L5(TritonIds.BTN_PADDLE_L5, true, false, "L5"),
    L1(TritonIds.BTN_L1, true, true, "L1"),
    CLICK_RIGHT_PAD(TritonIds.BTN_CLICK_RIGHT_PAD, true, true, "PadR"),
    CLICK_RIGHT_TRIG(TritonIds.BTN_CLICK_RIGHT_TRIG, true, false, "TrigR"),
    CLICK_LEFT_PAD(TritonIds.BTN_CLICK_LEFT_PAD, true, false, "PadL"),
    CLICK_LEFT_TRIG(TritonIds.BTN_CLICK_LEFT_TRIG, true, false, "TrigL"),

    TOUCH_RIGHT_STICK(TritonIds.BTN_TOUCH_RIGHT_STICK, false, false, "TouchStickR"),
    TOUCH_RIGHT_PAD(TritonIds.BTN_TOUCH_RIGHT_PAD, false, true, "TouchPadR"),
    TOUCH_LEFT_STICK(TritonIds.BTN_TOUCH_LEFT_STICK, false, false, "TouchStickL"),
    TOUCH_LEFT_PAD(TritonIds.BTN_TOUCH_LEFT_PAD, false, false, "TouchPadL"),
    GRIP_RIGHT_TOUCH(TritonIds.BTN_GRIP_RIGHT_TOUCH, false, false, "GripR"),
    GRIP_LEFT_TOUCH(TritonIds.BTN_GRIP_LEFT_TOUCH, false, false, "GripL");

    public final int bit;
    public final boolean panelVisible;
    /** True while some hardcoded mapping or GUI path reads this input; the layout screen only reports it. */
    public final boolean mapped;
    public final String label;

    PhysicalButton(int bit, boolean panelVisible, boolean mapped, String label) {
        this.bit = bit;
        this.panelVisible = panelVisible;
        this.mapped = mapped;
        this.label = label;
    }
}
