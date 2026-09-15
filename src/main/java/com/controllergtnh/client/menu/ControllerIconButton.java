package com.controllergtnh.client.menu;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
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
        int frame = hovered ? 0xFF6FAFE0 : 0xFF707070;
        int icon = hovered ? 0xFFFFFFFF : 0xFFD0D0D0;

        // Programmatic placeholder; replace with the §5.2 atlas in a later phase.
        Gui.drawRect(xPosition, yPosition, xPosition + width, yPosition + height, frame);
        Gui.drawRect(xPosition + 1, yPosition + 1, xPosition + width - 1, yPosition + height - 1, 0xFF202020);
        Gui.drawRect(xPosition + 3, yPosition + 7, xPosition + 17, yPosition + 15, icon);
        Gui.drawRect(xPosition + 5, yPosition + 5, xPosition + 15, yPosition + 16, icon);
        Gui.drawRect(xPosition + 6, yPosition + 8, xPosition + 8, yPosition + 13, 0xFF202020);
        Gui.drawRect(xPosition + 4, yPosition + 10, xPosition + 10, yPosition + 12, 0xFF202020);
        Gui.drawRect(xPosition + 13, yPosition + 9, xPosition + 15, yPosition + 11, 0xFF202020);
        Gui.drawRect(xPosition + 11, yPosition + 12, xPosition + 13, yPosition + 14, 0xFF202020);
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
