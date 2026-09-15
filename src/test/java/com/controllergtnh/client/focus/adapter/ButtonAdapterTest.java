package com.controllergtnh.client.focus.adapter;

import static org.junit.Assert.assertEquals;

import net.minecraft.client.settings.GameSettings;

import org.junit.Test;

import cpw.mods.fml.client.config.GuiSlider;

/** Slider-step invariants moved with button behaviour out of the same-package bridge. */
public class ButtonAdapterTest {

    @Test
    public void optionStepMovesExactlyOneOptionUnit() {
        assertOptionStep(GameSettings.Options.FOV, 0.5f, 1f);
        assertOptionStep(GameSettings.Options.RENDER_DISTANCE, 0.5f, 1f);
        assertOptionStep(GameSettings.Options.FRAMERATE_LIMIT, 0.5f, 10f);
        assertOptionStep(GameSettings.Options.MIPMAP_LEVELS, 0.5f, 1f);
        assertEquals(0.01f, ButtonAdapter.optionStep(GameSettings.Options.GAMMA, 0.5f, 1), 0f);
    }

    private static void assertOptionStep(GameSettings.Options option, float from, float expectedDelta) {
        float step = ButtonAdapter.optionStep(option, from, 1);
        assertEquals(expectedDelta, option.denormalizeValue(from + step) - option.denormalizeValue(from), 0.0001f);
    }

    @Test
    public void forgeSliderStepUsesItsDisplayedPrecision() {
        GuiSlider integerSlider = new GuiSlider(0, 0, 0, 100, 20, "", "", 0d, 100d, 50d, false, false);
        GuiSlider decimalSlider = new GuiSlider(0, 0, 0, 100, 20, "", "", 0d, 1d, 0.55d, true, false);

        assertEquals(2, decimalSlider.precision);
        assertEquals(0.01f, ButtonAdapter.forgeSliderStep(integerSlider), 0f);
        assertEquals(0.01f, ButtonAdapter.forgeSliderStep(decimalSlider), 0f);
    }
}
