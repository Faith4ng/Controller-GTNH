package com.controllergtnh.client;

/** Defines the stable action-slot identifiers and their diagnostic names. */
final class InputSlotNames {

    static final int FORWARD = 0;
    static final int BACK = 1;
    static final int STRAFE_LEFT = 2;
    static final int STRAFE_RIGHT = 3;
    static final int JUMP = 4;
    static final int SNEAK = 5;
    static final int ATTACK = 6;
    static final int USE = 7;
    static final int INVENTORY = 8;
    static final int SPRINT = 9;
    static final int SLOT_COUNT = 10;

    static String slotName(int slot) {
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
}
