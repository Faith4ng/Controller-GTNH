package com.controllergtnh.client;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import com.controllergtnh.api.ControllerState;

public class GuiStickDirectionTest {

    private static ControllerState sticks(float leftX, float leftY, float rightX, float rightY) {
        return new ControllerState.Builder().seq(1)
            .sticks(leftX, leftY, rightX, rightY)
            .build();
    }

    @Test
    public void bothSticksBelowThresholdHaveNoDirection() {
        assertEquals(-1, GuiStickDirection.of(sticks(0.54f, -0.54f, -0.4f, 0.4f)));
    }

    @Test
    public void thresholdBoundaryCountsAsADirection() {
        assertEquals(GuiFocus.RIGHT, GuiStickDirection.of(sticks(0f, 0f, 0.55f, 0f)));
    }

    @Test
    public void furtherDeflectedLeftStickWinsInEveryDirection() {
        assertEquals(GuiFocus.RIGHT, GuiStickDirection.of(sticks(0.9f, -0.8f, -0.6f, 0.5f)));
        assertEquals(GuiFocus.LEFT, GuiStickDirection.of(sticks(-0.9f, -0.8f, 0.6f, 0.5f)));
        assertEquals(GuiFocus.UP, GuiStickDirection.of(sticks(0.8f, -0.9f, -0.5f, 0.6f)));
        assertEquals(GuiFocus.DOWN, GuiStickDirection.of(sticks(-0.8f, 0.9f, 0.5f, -0.6f)));
    }

    @Test
    public void horizontalWinsWhenItIsAtLeastAsLargeAsVertical() {
        assertEquals(GuiFocus.RIGHT, GuiStickDirection.of(sticks(0f, 0f, 0.9f, -0.8f)));
        assertEquals(GuiFocus.LEFT, GuiStickDirection.of(sticks(0f, 0f, -0.9f, -0.9f)));
    }

    @Test
    public void negativeStickYMeansUpOnScreen() {
        assertEquals(GuiFocus.UP, GuiStickDirection.of(sticks(0f, 0f, 0f, -0.9f)));
    }
}
