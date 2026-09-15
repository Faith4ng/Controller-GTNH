package com.controllergtnh.client.menu;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;

/** Empty controller hub used as the parent for the later settings, bindings, and layout screens. */
public final class ControllerMenuScreen extends GuiScreen {

    private static final int SETTINGS_BUTTON = 0;
    private static final int BINDINGS_BUTTON = 1;
    private static final int LAYOUT_BUTTON = 2;
    private static final int BACK_BUTTON = 3;

    private final GuiScreen parent;

    public ControllerMenuScreen(GuiScreen parent) {
        this.parent = parent;
    }

    @Override
    public void initGui() {
        addEnabledButton(SETTINGS_BUTTON, width / 2 - 154, height - 32, MenuText.SETTINGS);
        addEnabledButton(BINDINGS_BUTTON, width / 2 - 76, height - 32, MenuText.BINDINGS);
        addEnabledButton(LAYOUT_BUTTON, width / 2 + 4, height - 32, MenuText.LAYOUT);
        addEnabledButton(BACK_BUTTON, width / 2 + 82, height - 32, MenuText.BACK);
    }

    private void addEnabledButton(int id, int x, int y, String label) {
        GuiButton button = new GuiButton(id, x, y, 72, 20, label);
        button.visible = true;
        button.enabled = true;
        buttonList.add(button);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == BACK_BUTTON && button.enabled) {
            Minecraft.getMinecraft()
                .displayGuiScreen(parent);
        } else if (button.id == LAYOUT_BUTTON && button.enabled) {
            Minecraft.getMinecraft()
                .displayGuiScreen(new ControllerLayoutScreen(this));
        }
        // Settings and Bindings stay unwired until their screens exist.
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        drawCenteredString(fontRendererObj, MenuText.TITLE, width / 2, 24, 0xFFFFFF);
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (keyCode == 1) {
            Minecraft.getMinecraft()
                .displayGuiScreen(parent);
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }
}
