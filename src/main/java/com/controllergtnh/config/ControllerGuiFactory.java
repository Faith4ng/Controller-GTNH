package com.controllergtnh.config;

import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;

import cpw.mods.fml.client.IModGuiFactory;

/**
 * Exists so the mod list's Config button is not greyed out.
 *
 * <p>
 * Forge only enables that button for mods that declare a {@code guiFactory}, which is why editing
 * the file was the only way in until now. Nothing needs setting up here: the settings object and its
 * Configuration both exist by the time a screen is opened.
 */
public class ControllerGuiFactory implements IModGuiFactory {

    @Override
    public void initialize(Minecraft minecraftInstance) {}

    @Override
    public Class<? extends GuiScreen> mainConfigGuiClass() {
        return ControllerConfigGui.class;
    }

    /** No on-demand runtime options; everything lives in the one screen. */
    @Override
    public Set<RuntimeOptionCategoryElement> runtimeGuiCategories() {
        return null;
    }

    @Override
    public RuntimeOptionGuiHandler getHandlerFor(RuntimeOptionCategoryElement element) {
        return null;
    }
}
