package com.controllergtnh.client.menu;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;

/** A standard focusable button that draws the controller menu entry without a texture. */
public final class ControllerIconButton extends GuiButton {

    private static final int BUTTON_ID = -22026;

    private final Runnable onPress;

    public ControllerIconButton(int x, int y, Runnable onPress) {
        super(BUTTON_ID, x, y, 20, 20, "");
        this.visible = true;
        this.enabled = true;
        this.onPress = onPress;
    }

    @Override
    public void drawButton(Minecraft minecraft, int mouseX, int mouseY) {
        if (!visible) {
            return;
        }
        boolean hovered = enabled && mouseX >= xPosition
            && mouseY >= yPosition
            && mouseX < xPosition + width
            && mouseY < yPosition + height;
        MenuAtlas.drawEntryIcon(xPosition, yPosition, hovered);
    }

    @Override
    public boolean mousePressed(Minecraft minecraft, int mouseX, int mouseY) {
        boolean pressed = super.mousePressed(minecraft, mouseX, mouseY);
        if (pressed) {
            onPress.run();
        }
        return pressed;
    }
}
