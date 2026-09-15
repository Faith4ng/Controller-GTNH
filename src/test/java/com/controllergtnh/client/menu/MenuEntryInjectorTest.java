package com.controllergtnh.client.menu;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.GuiButton;

import org.junit.Test;

/** Pure JVM coverage for the fragile vanilla-anchor and duplicate-entry decisions. */
public class MenuEntryInjectorTest {

    @Test
    public void findsControlsButtonByVanillaIdBeforeLookingAtText() {
        GuiButton controls = new GuiButton(100, 120, 70, 150, 20, "translated controls");
        List<GuiButton> buttons = new ArrayList<GuiButton>();
        buttons.add(controls);

        assertSame(controls, MenuEntryInjector.findControlsButton(buttons, "a different label"));
    }

    @Test
    public void fallsBackToExpectedLabelWhenTheIdIsNotPresent() {
        GuiButton controls = new GuiButton(7, 120, 70, 150, 20, "Controls…");
        List<GuiButton> buttons = new ArrayList<GuiButton>();
        buttons.add(controls);

        assertSame(controls, MenuEntryInjector.findControlsButton(buttons, "Controls…"));
    }

    @Test
    public void returnsNullWhenNeitherAnchorFormMatches() {
        List<GuiButton> buttons = new ArrayList<GuiButton>();
        buttons.add(new GuiButton(7, 120, 70, 150, 20, "Video Settings…"));

        assertNull(MenuEntryInjector.findControlsButton(buttons, "Controls…"));
    }

    @Test
    public void doesNotAddAnotherEntryWhenTheListAlreadyContainsOne() {
        List<GuiButton> buttons = new ArrayList<GuiButton>();
        buttons.add(new GuiButton(100, 120, 70, 150, 20, "Controls…"));
        ControllerIconButton existing = new ControllerIconButton(274, 70, new Runnable() {

            @Override
            public void run() {}
        });
        buttons.add(existing);

        assertFalse(MenuEntryInjector.injectControllerButton(buttons, "Controls…", new Runnable() {

            @Override
            public void run() {}
        }));
        assertEquals(2, buttons.size());
        assertTrue(buttons.contains(existing));
    }
}
