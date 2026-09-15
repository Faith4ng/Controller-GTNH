package com.controllergtnh.client.menu;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiOptions;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.StatCollector;
import net.minecraftforge.client.event.GuiScreenEvent;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** Adds the controller entry to the vanilla options screen without depending on its coordinates. */
public final class MenuEntryInjector {

    private static final int VANILLA_OPTIONS_CONTROLS = 100;

    @SubscribeEvent(receiveCanceled = true)
    public void onInitGui(GuiScreenEvent.InitGuiEvent.Post event) {
        if (!(event.gui instanceof GuiOptions)) {
            return;
        }
        final GuiScreen parent = event.gui;
        injectControllerButton(event.buttonList, StatCollector.translateToLocal("options.controls"), new Runnable() {

            @Override
            public void run() {
                Minecraft.getMinecraft()
                    .displayGuiScreen(new ControllerMenuScreen(parent));
            }
        });
    }

    /** Finds the vanilla controls button by id first, then by the caller-supplied localized label. */
    static GuiButton findControlsButton(List<?> buttons, String expectedLabel) {
        for (Object element : buttons) {
            if (element instanceof GuiButton) {
                GuiButton button = (GuiButton) element;
                if (button.id == VANILLA_OPTIONS_CONTROLS) {
                    return button;
                }
            }
        }
        if (expectedLabel == null) {
            return null;
        }
        for (Object element : buttons) {
            if (element instanceof GuiButton) {
                GuiButton button = (GuiButton) element;
                if (expectedLabel.equals(button.displayString)) {
                    return button;
                }
            }
        }
        return null;
    }

    /**
     * Adds the entry once, returning whether this call changed the list. Keeping this decision
     * separate from the Forge event makes the fragile anchor and duplicate cases pure JVM tests.
     * The raw parameter mirrors Forge 1.7.10's raw InitGuiEvent.buttonList field.
     */
    @SuppressWarnings("rawtypes")
    static boolean injectControllerButton(List buttons, String expectedLabel, Runnable onPress) {
        for (Object element : buttons) {
            if (element instanceof ControllerIconButton) {
                return false;
            }
        }
        GuiButton anchor = findControlsButton(buttons, expectedLabel);
        if (anchor == null) {
            return false;
        }
        buttons.add(new ControllerIconButton(anchor.xPosition + anchor.width + 4, anchor.yPosition, onPress));
        return true;
    }
}
